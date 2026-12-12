package com.mysoftwares.dialer.ui

import com.mysoftwares.dialer.R
import androidx.compose.ui.res.stringResource
import android.provider.CallLog
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mysoftwares.dialer.DialUtils
import com.mysoftwares.dialer.data.CallEntry
import com.mysoftwares.dialer.data.ContactEntry
import com.mysoftwares.dialer.data.ContactIndex
import com.mysoftwares.dialer.data.BlockedNumbers
import com.mysoftwares.dialer.data.ContactPerson
import com.mysoftwares.dialer.data.NumberTools
import com.mysoftwares.dialer.data.groupCalls
import com.mysoftwares.dialer.data.has
import com.mysoftwares.dialer.data.sameCaller
import com.mysoftwares.dialer.data.toPeople
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A missing-permission explanation with a one-tap action (grant, or open settings if blocked). */
class PermissionPrompt(val title: String, val body: String, val button: String, val onClick: () -> Unit)

@Composable
fun PermissionCard(p: PermissionPrompt) {
    Card(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(p.title, style = MaterialTheme.typography.titleMedium)
            Text(p.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = p.onClick) { Text(p.button) }
        }
    }
}

/** Dark capsule with a bright pill on the selected option (matches the bottom bar). */
@Composable
private fun PillTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(28.dp), color = AppColors.Navy, shadowElevation = 4.dp) {
            Row(Modifier.padding(5.dp)) {
                options.forEachIndexed { i, label ->
                    val sel = i == selected
                    Box(
                        Modifier.clip(RoundedCornerShape(24.dp))
                            .background(if (sel) AppColors.Accent else Color.Transparent)
                            .clickable { onSelect(i) }
                            .padding(horizontal = 28.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label, fontSize = 15.sp,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (sel) AppColors.OnNavy else AppColors.NavyMuted,
                        )
                    }
                }
            }
        }
    }
}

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

@Composable
private fun TypeIcon(type: Int, size: Dp = 24.dp) {
    val m = Modifier.size(size)
    when (type) {
        CallLog.Calls.OUTGOING_TYPE -> Icon(Icons.AutoMirrored.Filled.CallMade, "Outgoing", m)
        CallLog.Calls.INCOMING_TYPE -> Icon(Icons.AutoMirrored.Filled.CallReceived, "Incoming", m)
        else -> Icon(Icons.AutoMirrored.Filled.CallMissed, "Missed", m, tint = AppColors.Missed)
    }
}

private class Who(val title: String, val name: String?, val photo: String?)

private fun resolve(c: CallEntry, index: ContactIndex): Who {
    val contact = if (DialUtils.isBlankNumber(c.number)) null else index.find(c.number)
    val name = c.name ?: contact?.name
    val title = name ?: if (DialUtils.isBlankNumber(c.number)) "Private number" else DialUtils.format(c.number)
    return Who(title, name, contact?.photoUri)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentsScreen(
    modifier: Modifier,
    recents: List<CallEntry>,
    contacts: List<ContactEntry>,
    prompt: PermissionPrompt?,
    onCall: (String) -> Unit,
) {
    var missedOnly by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<CallEntry?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val needsDefault = rememberNeedsDefaultDialer()
    var pendingDeleteIds by remember { mutableStateOf<List<Long>?>(null) }
    fun doDelete(ids: List<Long>) {
        val ok = NumberTools.deleteFromHistory(ctx, ids)
        Toast.makeText(ctx, if (ok) R.string.history_deleted else R.string.history_delete_failed, Toast.LENGTH_SHORT).show()
        if (ok) selected = null
    }
    val writeLog = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val ids = pendingDeleteIds
        pendingDeleteIds = null
        if (ids != null) {
            if (granted) doDelete(ids)
            // Still refused: as the default phone app Dialer is allowed, so offer that.
            else needsDefault { doDelete(ids) }
        }
    }
    val index = remember(contacts) { ContactIndex(contacts) }
    val groups = remember(recents, missedOnly) {
        groupCalls(if (missedOnly) recents.filter { isMissed(it.type) } else recents)
    }

    Column(modifier.fillMaxSize()) {
        PillTabs(listOf("All", "Missed"), selected = if (missedOnly) 1 else 0) { missedOnly = it == 1 }
        when {
            prompt != null -> PermissionCard(prompt)
            groups.isEmpty() -> EmptyState(Modifier, if (missedOnly) "No missed calls" else "No recent calls")
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(groups, key = { it.latest.id }) { g ->
                    val c = g.latest
                    val who = resolve(c, index)
                    val missed = isMissed(c.type)
                    ListItem(
                        modifier = Modifier.clickable { selected = c },
                        leadingContent = { Avatar(who.name ?: "?", who.photo, 44.dp) },
                        headlineContent = {
                            Text(
                                who.title + if (g.count > 1) " (${g.count})" else "",
                                color = if (missed) AppColors.Missed else Color.Unspecified,
                            )
                        },
                        supportingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TypeIcon(c.type, 14.dp)
                                Spacer(Modifier.width(4.dp))
                                Text(DateUtils.getRelativeTimeSpanString(c.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString())
                            }
                        },
                        trailingContent = {
                            if (!DialUtils.isBlankNumber(c.number)) {
                                IconButton(onClick = { onCall(c.number) }) { Icon(Icons.Filled.Call, "Call") }
                            }
                        },
                    )
                }
            }
        }
    }

    selected?.let { rep ->
        val history = remember(recents, rep) { recents.filter { sameCaller(it, rep) } }
        val who = remember(rep, index) { resolve(rep, index) }
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(who.name ?: "?", who.photo, 48.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(who.title, style = MaterialTheme.typography.titleLarge)
                        if (who.name != null && !DialUtils.isBlankNumber(rep.number)) {
                            Text(DialUtils.format(rep.number), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${history.size} call${if (history.size == 1) "" else "s"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!DialUtils.isBlankNumber(rep.number)) {
                        Button(onClick = { onCall(rep.number) }) { Text(stringResource(R.string.call)) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                val hasNumber = !DialUtils.isBlankNumber(rep.number)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    if (hasNumber && who.name == null) {
                        SheetAction(Icons.Filled.PersonAdd, stringResource(R.string.add_to_contacts)) { NumberTools.addToContacts(ctx, rep.number) }
                    }
                    if (hasNumber) {
                        SheetAction(Icons.Filled.Message, stringResource(R.string.send_message)) { NumberTools.sendMessage(ctx, rep.number) }
                        SheetAction(Icons.Filled.Block, stringResource(R.string.block_number)) {
                            needsDefault {
                                val ok = BlockedNumbers.block(ctx, rep.number)
                                Toast.makeText(ctx, if (ok) R.string.number_blocked else R.string.block_failed, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    SheetAction(Icons.Filled.Delete, stringResource(R.string.delete_from_history)) { confirmDelete = true }
                }
                Spacer(Modifier.height(8.dp))
                val fmt = remember { SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()) }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(history, key = { it.id }) { h ->
                        ListItem(
                            leadingContent = { TypeIcon(h.type) },
                            headlineContent = { Text(typeLabel(h.type), color = if (isMissed(h.type)) AppColors.Missed else Color.Unspecified) },
                            supportingContent = { Text(fmt.format(Date(h.date))) },
                            trailingContent = { Text(formatDuration(h.durationSec), color = MaterialTheme.colorScheme.onSurfaceVariant) },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text(stringResource(R.string.delete_history_title)) },
                    text = { Text(stringResource(R.string.delete_history_body)) },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmDelete = false
                            val ids = history.map { it.id }
                            if (ctx.has(android.Manifest.permission.WRITE_CALL_LOG)) doDelete(ids)
                            else { pendingDeleteIds = ids; writeLog.launch(android.Manifest.permission.WRITE_CALL_LOG) }
                        }) { Text(stringResource(R.string.delete)) }
                    },
                    dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
                )
            }
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp).widthIn(max = 84.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 12.sp, maxLines = 2, lineHeight = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun ContactsScreen(
    modifier: Modifier,
    contacts: List<ContactEntry>,
    recents: List<CallEntry>,
    prompt: PermissionPrompt?,
    onCall: (String) -> Unit,
) {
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
            leadingIcon = { Icon(Icons.Filled.Search, null) }, placeholder = { Text(stringResource(R.string.search_contacts)) },
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        )
        when {
            prompt != null -> PermissionCard(prompt)
            filtered.isEmpty() -> EmptyState(Modifier, "No contacts found")
            else -> PeopleList(filtered, onOpen = { openId = it }, onCall = onCall)
        }
    }
    openId?.let { ContactDetailsSheet(it, recents, onCall) { openId = null } }
}

@Composable
fun FavouritesScreen(
    modifier: Modifier,
    contacts: List<ContactEntry>,
    recents: List<CallEntry>,
    prompt: PermissionPrompt?,
    onCall: (String) -> Unit,
) {
    var openId by remember { mutableStateOf<Long?>(null) }
    val favourites = remember(contacts) { contacts.toPeople().filter { it.starred } }
    when {
        prompt != null -> Box(modifier.fillMaxSize()) { PermissionCard(prompt) }
        favourites.isEmpty() -> EmptyState(modifier, "No favourites yet. Star a contact in your contacts to see it here.")
        else -> Box(modifier.fillMaxSize()) { PeopleList(favourites, onOpen = { openId = it }, onCall = onCall) }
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
