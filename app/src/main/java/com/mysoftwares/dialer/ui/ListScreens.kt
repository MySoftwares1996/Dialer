package com.mysoftwares.dialer.ui

import android.provider.CallLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.text.format.DateUtils
import androidx.compose.foundation.clickable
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
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !missedOnly, onClick = { missedOnly = false }, label = { Text("All") })
            FilterChip(selected = missedOnly, onClick = { missedOnly = true }, label = { Text("Missed") })
        }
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
fun ContactsScreen(modifier: Modifier, contacts: List<ContactEntry>, onCall: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, contacts) {
        val digits = DialUtils.digitsOnly(query)
        if (query.isBlank()) contacts
        else contacts.filter {
            it.name.contains(query, ignoreCase = true) ||
                (digits.isNotEmpty() && DialUtils.digitsOnly(it.number).contains(digits))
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
            LazyColumn {
                items(filtered, key = { it.id }) { c ->
                    ListItem(
                        modifier = Modifier.clickable { onCall(c.number) },
                        headlineContent = { Text(c.name) },
                        supportingContent = { Text(c.number) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(modifier: Modifier, text: String) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun FavouritesScreen(modifier: Modifier, contacts: List<ContactEntry>, onCall: (String) -> Unit) {
    val favourites = remember(contacts) { contacts.filter { it.starred } }
    if (favourites.isEmpty()) {
        EmptyState(modifier, "No favourites yet. Star a contact in your contacts to see it here.")
        return
    }
    LazyColumn(modifier.fillMaxSize()) {
        items(favourites, key = { it.id }) { c ->
            ListItem(
                modifier = Modifier.clickable { onCall(c.number) },
                headlineContent = { Text(c.name) },
                supportingContent = { Text(c.number) },
            )
        }
    }
}
