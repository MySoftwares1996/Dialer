package com.mysoftwares.dialer.ui

import android.provider.CallLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mysoftwares.dialer.DialUtils
import com.mysoftwares.dialer.data.CallEntry
import com.mysoftwares.dialer.data.ContactEntry
import com.mysoftwares.dialer.data.ContactPerson
import com.mysoftwares.dialer.data.toPeople

/** Dark capsule with a bright pill on the selected option (matches the bottom bar). */
@Composable
private fun PillTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(28.dp), color = Color(0xFF14172F), shadowElevation = 4.dp) {
            Row(Modifier.padding(5.dp)) {
                options.forEachIndexed { i, label ->
                    val sel = i == selected
                    Box(
                        Modifier.clip(RoundedCornerShape(24.dp))
                            .background(if (sel) Color(0xFF5AC8FA) else Color.Transparent)
                            .clickable { onSelect(i) }
                            .padding(horizontal = 28.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label, fontSize = 15.sp,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (sel) Color(0xFF0B1030) else Color(0xFFAEB3D6),
                        )
                    }
                }
            }
        }
    }
}

private fun numberKey(n: String) = DialUtils.digitsOnly(n).takeLast(10)

private fun isMissed(type: Int) = type == CallLog.Calls.MISSED_TYPE || type == CallLog.Calls.REJECTED_TYPE

private fun typeLabel(type: Int) = when (type) {
    CallLog.Calls.INCOMING_TYPE -> "Incoming"
    CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
    CallLog.Calls.MISSED_TYPE -> "Missed"
    CallLog.Calls.REJECTED_TYPE -> "Declined"
    CallLog.Calls.VOICEMAIL_TYPE -> "Voicemail"
    CallLog.Calls.BLOCKED_TYPE -> "Blocked"
    else -> "Call"
}

private fun formatDuration(sec: Long): String = when {
    sec <= 0 -> "Not connected"
    sec < 60 -> "${sec}s"
    sec < 3600 -> "%dm %02ds".format(sec / 60, sec % 60)
    else -> "%dh %02dm".format(sec / 3600, (sec % 3600) / 60)
}

private class CallGroup(val latest: CallEntry, val count: Int)

/** Collapses consecutive calls with the same number ("Deepika (3)"). */
private fun group(list: List<CallEntry>): List<CallGroup> {
    val out = ArrayList<CallGroup>()
    var i = 0
    while (i < list.size) {
        val k = numberKey(list[i].number)
        var j = i + 1
        while (j < list.size && numberKey(list[j].number) == k) j++
        out += CallGroup(list[i], j - i)
        i = j
    }
    return out
}

@Composable
private fun TypeIcon(type: Int) = when (type) {
    CallLog.Calls.OUTGOING_TYPE -> Icon(Icons.AutoMirrored.Filled.CallMade, "Outgoing")
    CallLog.Calls.INCOMING_TYPE -> Icon(Icons.AutoMirrored.Filled.CallReceived, "Incoming")
    else -> Icon(Icons.AutoMirrored.Filled.CallMissed, "Missed", tint = Color(0xFFD32F2F))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentsScreen(modifier: Modifier, recents: List<CallEntry>, onCall: (String) -> Unit) {
    var missedOnly by remember { mutableStateOf(false) }
    var selectedKey by remember { mutableStateOf<String?>(null) }
    val groups = remember(recents, missedOnly) {
        group(if (missedOnly) recents.filter { isMissed(it.type) } else recents)
    }

    Column(modifier.fillMaxSize()) {
        PillTabs(listOf("All", "Missed"), selected = if (missedOnly) 1 else 0) { missedOnly = it == 1 }
        if (groups.isEmpty()) {
            EmptyState(Modifier, if (missedOnly) "No missed calls" else "No recent calls (or call-log permission not granted)")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(groups, key = { it.latest.id }) { g ->
                    val c = g.latest
                    val missed = isMissed(c.type)
                    val title = (c.name ?: DialUtils.format(c.number).ifBlank { "Unknown" }) +
                        if (g.count > 1) " (${g.count})" else ""
                    ListItem(
                        modifier = Modifier.clickable { selectedKey = numberKey(c.number) },
                        leadingContent = { TypeIcon(c.type) },
                        headlineContent = { Text(title, color = if (missed) Color(0xFFD32F2F) else Color.Unspecified) },
                        supportingContent = {
                            Text(DateUtils.getRelativeTimeSpanString(c.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString())
                        },
                        trailingContent = {
                            IconButton(onClick = { onCall(c.number) }) { Icon(Icons.Filled.Call, "Call") }
                        },
                    )
                }
            }
        }
    }

    selectedKey?.let { key ->
        val history = remember(recents, key) { recents.filter { numberKey(it.number) == key } }
        val first = history.firstOrNull()
        ModalBottomSheet(onDismissRequest = { selectedKey = null }) {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(first?.name ?: DialUtils.format(first?.number.orEmpty()).ifBlank { "Unknown" }, style = MaterialTheme.typography.titleLarge)
                        if (first?.name != null) Text(DialUtils.format(first.number), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${history.size} call${if (history.size == 1) "" else "s"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(onClick = { first?.let { onCall(it.number) } }) { Text("Call") }
                }
                Spacer(Modifier.height(8.dp))
                val fmt = remember { SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()) }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(history, key = { it.id }) { h ->
                        ListItem(
                            leadingContent = { TypeIcon(h.type) },
                            headlineContent = { Text(typeLabel(h.type), color = if (isMissed(h.type)) Color(0xFFD32F2F) else Color.Unspecified) },
                            supportingContent = { Text(fmt.format(Date(h.date))) },
                            trailingContent = { Text(formatDuration(h.durationSec), color = MaterialTheme.colorScheme.onSurfaceVariant) },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
fun ContactsScreen(modifier: Modifier, contacts: List<ContactEntry>, recents: List<CallEntry>, onCall: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var openId by remember { mutableStateOf<Long?>(null) }
    val people = remember(contacts) { contacts.toPeople() }
    val filtered = remember(query, people) {
        val digits = DialUtils.digitsOnly(query)
        if (query.isBlank()) people
        else people.filter { p ->
            p.name.contains(query, ignoreCase = true) ||
                (digits.isNotEmpty() && p.numbers.any { DialUtils.digitsOnly(it).contains(digits) })
        }
    }
    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) }, placeholder = { Text("Search contacts") },
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        )
        if (filtered.isEmpty()) {
            EmptyState(Modifier, "No contacts (or contacts permission not granted)")
        } else {
            PeopleList(filtered, onOpen = { openId = it }, onCall = onCall)
        }
    }
    openId?.let { ContactDetailsSheet(it, recents, onCall) { openId = null } }
}

@Composable
fun FavouritesScreen(modifier: Modifier, contacts: List<ContactEntry>, recents: List<CallEntry>, onCall: (String) -> Unit) {
    var openId by remember { mutableStateOf<Long?>(null) }
    val favourites = remember(contacts) { contacts.toPeople().filter { it.starred } }
    if (favourites.isEmpty()) {
        EmptyState(modifier, "No favourites yet. Star a contact in your contacts to see it here.")
    } else {
        Box(modifier.fillMaxSize()) { PeopleList(favourites, onOpen = { openId = it }, onCall = onCall) }
    }
    openId?.let { ContactDetailsSheet(it, recents, onCall) { openId = null } }
}

@Composable
private fun PeopleList(people: List<ContactPerson>, onOpen: (Long) -> Unit, onCall: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(people, key = { it.contactId }) { p ->
            ListItem(
                modifier = Modifier.clickable { onOpen(p.contactId) },
                leadingContent = { Avatar(p.name, p.photoUri, 44.dp) },
                headlineContent = { Text(p.name) },
                supportingContent = {
                    Text(p.numbers.first() + if (p.numbers.size > 1) "  +${p.numbers.size - 1} more" else "")
                },
                trailingContent = {
                    IconButton(onClick = { onCall(p.numbers.first()) }) { Icon(Icons.Filled.Call, "Call") }
                },
            )
        }
    }
}

@Composable
private fun EmptyState(modifier: Modifier, text: String) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
