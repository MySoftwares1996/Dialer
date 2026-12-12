package com.mysoftwares.dialer.ui

import android.provider.CallLog
import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import com.mysoftwares.dialer.DialUtils
import com.mysoftwares.dialer.data.CallEntry
import com.mysoftwares.dialer.data.ContactEntry

@Composable
fun RecentsScreen(modifier: Modifier, recents: List<CallEntry>, onCall: (String) -> Unit) {
    if (recents.isEmpty()) {
        EmptyState(modifier, "No recent calls (or call-log permission not granted)")
        return
    }
    var historyOf by remember { mutableStateOf<CallEntry?>(null) }
    historyOf?.let { target ->
        CallHistorySheet(target, recents) { historyOf = null }
    }
    LazyColumn(modifier.fillMaxSize()) {
        items(recents, key = { it.id }) { c ->
            val missed = c.type == CallLog.Calls.MISSED_TYPE || c.type == CallLog.Calls.REJECTED_TYPE
            ListItem(
                modifier = Modifier.clickable { onCall(c.number) },
                leadingContent = {
                    when (c.type) {
                        CallLog.Calls.OUTGOING_TYPE -> Icon(Icons.AutoMirrored.Filled.CallMade, "Outgoing")
                        CallLog.Calls.INCOMING_TYPE -> Icon(Icons.AutoMirrored.Filled.CallReceived, "Incoming")
                        else -> Icon(Icons.AutoMirrored.Filled.CallMissed, "Missed", tint = Color(0xFFD32F2F))
                    }
                },
                headlineContent = {
                    Text(
                        c.name ?: DialUtils.format(c.number).ifBlank { "Unknown" },
                        color = if (missed) Color(0xFFD32F2F) else Color.Unspecified,
                    )
                },
                supportingContent = {
                    Text(DateUtils.getRelativeTimeSpanString(c.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString())
                },
                trailingContent = {
                    IconButton(onClick = { historyOf = c }) { Icon(Icons.Filled.Info, "Call history") }
                },
            )
        }
    }
}

private fun sameNumber(a: String, b: String): Boolean {
    val x = DialUtils.digitsOnly(a).takeLast(10)
    val y = DialUtils.digitsOnly(b).takeLast(10)
    return x.isNotEmpty() && x == y
}

private fun formatDuration(sec: Long): String = when {
    sec <= 0 -> "0s"
    sec < 60 -> "${sec}s"
    sec < 3600 -> "${sec / 60}m ${sec % 60}s"
    else -> "${sec / 3600}h ${(sec % 3600) / 60}m ${sec % 60}s"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CallHistorySheet(target: CallEntry, all: List<CallEntry>, onDismiss: () -> Unit) {
    val history = remember(target, all) { all.filter { sameNumber(it.number, target.number) } }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            target.name ?: DialUtils.format(target.number).ifBlank { "Unknown" },
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Text(
            "${history.size} call${if (history.size == 1) "" else "s"}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
        LazyColumn(Modifier.padding(bottom = 24.dp)) {
            items(history, key = { it.id }) { c ->
                val label = when (c.type) {
                    CallLog.Calls.OUTGOING_TYPE -> if (c.durationSec > 0) "Outgoing" else "Outgoing, not answered"
                    CallLog.Calls.INCOMING_TYPE -> "Incoming"
                    CallLog.Calls.MISSED_TYPE -> "Missed"
                    CallLog.Calls.REJECTED_TYPE -> "Declined"
                    CallLog.Calls.VOICEMAIL_TYPE -> "Voicemail"
                    CallLog.Calls.BLOCKED_TYPE -> "Blocked"
                    else -> "Call"
                }
                val missed = c.type == CallLog.Calls.MISSED_TYPE || c.type == CallLog.Calls.REJECTED_TYPE
                ListItem(
                    leadingContent = {
                        when (c.type) {
                            CallLog.Calls.OUTGOING_TYPE -> Icon(Icons.AutoMirrored.Filled.CallMade, label)
                            CallLog.Calls.INCOMING_TYPE -> Icon(Icons.AutoMirrored.Filled.CallReceived, label)
                            else -> Icon(Icons.AutoMirrored.Filled.CallMissed, label, tint = Color(0xFFD32F2F))
                        }
                    },
                    headlineContent = { Text(label, color = if (missed) Color(0xFFD32F2F) else Color.Unspecified) },
                    supportingContent = { Text(fmt.format(Date(c.date))) },
                    trailingContent = { if (c.durationSec > 0) Text(formatDuration(c.durationSec)) },
                )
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
