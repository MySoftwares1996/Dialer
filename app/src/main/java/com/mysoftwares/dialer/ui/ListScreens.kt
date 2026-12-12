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

@Composable
fun RecentsScreen(modifier: Modifier, recents: List<CallEntry>, onCall: (String) -> Unit) {
    if (recents.isEmpty()) {
        EmptyState(modifier, "No recent calls (or call-log permission not granted)")
        return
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
            )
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
