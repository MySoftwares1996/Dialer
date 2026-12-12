package com.mysoftwares.dialer.ui

import com.mysoftwares.dialer.R
import androidx.compose.ui.res.stringResource
import android.provider.CallLog
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.Message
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
import com.mysoftwares.dialer.data.AppPrefs
import com.mysoftwares.dialer.data.BlockedNumbers
import com.mysoftwares.dialer.data.CallGroup
import com.mysoftwares.dialer.data.ContactPerson
import com.mysoftwares.dialer.data.DateBuckets
import com.mysoftwares.dialer.data.DayBucket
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

internal fun isMissed(type: Int) = type == CallLog.Calls.MISSED_TYPE || type == CallLog.Calls.REJECTED_TYPE

internal fun typeLabel(type: Int) = when (type) {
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
    var query by remember { mutableStateOf("") }
    val groups = remember(recents, missedOnly, query, index) {
        val base = groupCalls(if (missedOnly) recents.filter { isMissed(it.type) } else recents)
        val q = query.trim()
        if (q.isEmpty()) base
        else {
            val digits = DialUtils.digitsOnly(q)
            base.filter { g ->
                val who = resolve(g.latest, index)
                who.name?.contains(q, ignoreCase = true) == true ||
                    (digits.isNotEmpty() && DialUtils.digitsOnly(g.latest.number).contains(digits))
            }
        }
    }
    // Rows = date headings interleaved with call groups.
    val rows = remember(groups) {
        val now = System.currentTimeMillis()
        val out = ArrayList<Any>()
        var last: DayBucket? = null
        for (g in groups) {
            val b = DateBuckets.bucket(g.latest.date, now)
            if (b != last) { out += b; last = b }
            out += g
        }
        out
    }

    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            placeholder = { Text(stringResource(R.string.search_calls)) },
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )
        PillTabs(listOf("All", "Missed"), selected = if (missedOnly) 1 else 0) { missedOnly = it == 1 }
        when {
            prompt != null -> PermissionCard(prompt)
            groups.isEmpty() -> EmptyState(
                Modifier,
                if (query.isNotBlank()) stringResource(R.string.no_matches)
                else if (missedOnly) "No missed calls" else "No recent calls",
            )
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(rows, key = { if (it is CallGroup) it.latest.id else (it as DayBucket).name }) { row ->
                    if (row is DayBucket) {
                        Text(
                            stringResource(
                                when (row) {
                                    DayBucket.TODAY -> R.string.day_today
                                    DayBucket.YESTERDAY -> R.string.day_yesterday
                                    DayBucket.EARLIER -> R.string.day_earlier
                                }
                            ),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp),
                        )
                    } else {
                        val g = row as CallGroup
                        CallRow(g, resolve(g.latest, index), onOpen = { selected = g.latest }, onCall = onCall, onMessage = { NumberTools.sendMessage(ctx, it) })
                    }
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
                        SheetAction(Icons.AutoMirrored.Filled.Message, stringResource(R.string.send_message)) { NumberTools.sendMessage(ctx, rep.number) }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CallRow(g: CallGroup, who: Who, onOpen: () -> Unit, onCall: (String) -> Unit, onMessage: (String) -> Unit) {
    val c = g.latest
    val missed = isMissed(c.type)
    val hasNumber = !DialUtils.isBlankNumber(c.number)
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        // Act, then always snap back so the row never disappears.
        when (v) {
            SwipeToDismissBoxValue.StartToEnd -> if (hasNumber) onCall(c.number)
            SwipeToDismissBoxValue.EndToStart -> if (hasNumber) onMessage(c.number)
            else -> {}
        }
        false
    })
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = hasNumber,
        enableDismissFromEndToStart = hasNumber,
        backgroundContent = {
            val toCall = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(
                Modifier.fillMaxSize().background(if (toCall) AppColors.Green else MaterialTheme.colorScheme.primary).padding(horizontal = 24.dp),
                contentAlignment = if (toCall) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(if (toCall) Icons.Filled.Call else Icons.AutoMirrored.Filled.Message, null, tint = Color.White)
            }
        },
    ) {
        ListItem(
            modifier = Modifier.clickable(onClick = onOpen),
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
                if (hasNumber) IconButton(onClick = { onCall(c.number) }) { Icon(Icons.Filled.Call, "Call") }
            },
        )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavouritesScreen(
    modifier: Modifier,
    contacts: List<ContactEntry>,
    recents: List<CallEntry>,
    prompt: PermissionPrompt?,
    onCall: (String) -> Unit,
    onAdd: () -> Unit,
) {
    val ctx = LocalContext.current
    var openId by remember { mutableStateOf<Long?>(null) }
    var menuFor by remember { mutableStateOf<ContactPerson?>(null) }
    var sdVersion by remember { mutableIntStateOf(0) }
    val favourites = remember(contacts) { contacts.toPeople().filter { it.starred } }
    // Which speed-dial digit (2..9) points at each favourite.
    val badges = remember(favourites, sdVersion) {
        favourites.associate { p ->
            p.contactId to ('2'..'9').map { it.toString() }.firstOrNull { d ->
                AppPrefs.speedDial(ctx, d)?.let { n -> p.numbers.any { DialUtils.sameNumber(it, n) } } == true
            }
        }
    }
    when {
        prompt != null -> Box(modifier.fillMaxSize()) { PermissionCard(prompt) }
        else -> LazyVerticalGrid(
            columns = GridCells.Fixed(2), modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(favourites, key = { it.contactId }) { p ->
                val hue = (p.name.hashCode().toUInt() % 360u).toFloat()
                Box(
                    Modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(20.dp))
                        .background(Color.hsv(hue, 0.45f, 0.55f))
                        .combinedClickable(onClick = { onCall(p.numbers.first()) }, onLongClick = { menuFor = p })
                        .padding(12.dp),
                ) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Avatar(p.name, p.photoUri, 56.dp)
                    }
                    Text(p.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.align(Alignment.BottomStart))
                    badges[p.contactId]?.let { d ->
                        Text(
                            d, color = Color.White, fontSize = 12.sp,
                            modifier = Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(10.dp)).background(Color(0x66000000)).padding(horizontal = 8.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            item(key = "add") {
                Box(
                    Modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onAdd),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Add, stringResource(R.string.favourites_empty), Modifier.size(36.dp)) }
            }
            if (favourites.isEmpty()) {
                item(span = { GridItemSpan(2) }, key = "hint") {
                    Text(stringResource(R.string.favourites_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    menuFor?.let { p ->
        AlertDialog(
            onDismissRequest = { menuFor = null },
            title = { Text(p.name) },
            text = {
                Column {
                    TextButton(onClick = { openId = p.contactId; menuFor = null }) { Text(stringResource(R.string.details)) }
                    Text(stringResource(R.string.assign_speed_dial), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                    listOf("2345", "6789").forEach { rowDigits ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowDigits.forEach { ch ->
                                val d = ch.toString()
                                FilterChip(
                                    selected = AppPrefs.speedDial(ctx, d)?.let { n -> p.numbers.any { DialUtils.sameNumber(it, n) } } == true,
                                    onClick = {
                                        AppPrefs.setSpeedDial(ctx, d, p.numbers.first()); sdVersion++; menuFor = null
                                        Toast.makeText(ctx, ctx.getString(R.string.speed_dial_assigned, d), Toast.LENGTH_SHORT).show()
                                    },
                                    label = { Text(d) },
                                )
                            }
                        }
                    }
                    TextButton(onClick = {
                        ('2'..'9').map { it.toString() }.forEach { d ->
                            if (AppPrefs.speedDial(ctx, d)?.let { n -> p.numbers.any { DialUtils.sameNumber(it, n) } } == true) AppPrefs.setSpeedDial(ctx, d, null)
                        }
                        sdVersion++; menuFor = null
                        Toast.makeText(ctx, R.string.speed_dial_removed, Toast.LENGTH_SHORT).show()
                    }) { Text(stringResource(R.string.remove_speed_dial)) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { menuFor = null }) { Text(stringResource(R.string.cancel)) } },
        )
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
