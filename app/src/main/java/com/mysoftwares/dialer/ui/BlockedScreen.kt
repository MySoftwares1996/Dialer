package com.mysoftwares.dialer.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.mysoftwares.dialer.DialUtils
import com.mysoftwares.dialer.R
import com.mysoftwares.dialer.data.BlockedNumbers

/** Numbers Telecom rejects automatically. Only works while Dialer is the default phone app. */
@Composable
fun BlockedScreen(modifier: Modifier) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }
    val allowed = remember(version) { BlockedNumbers.available(ctx) }
    val list = remember(version) { BlockedNumbers.list(ctx) }
    var adding by remember { mutableStateOf(false) }
    val needsDefault = rememberNeedsDefaultDialer()

    Column(modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.blocked_numbers_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        if (!allowed) {
            Card(Modifier.fillMaxWidth().padding(16.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.blocked_needs_default_body))
                    Button(onClick = { needsDefault { version++ } }) { Text(stringResource(R.string.make_default)) }
                }
            }
        } else {
            Button(onClick = { adding = true }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(stringResource(R.string.block_a_number))
            }
            if (list.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.no_blocked_numbers), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(list, key = { it.id }) { e ->
                        ListItem(
                            headlineContent = { Text(DialUtils.format(e.number).ifBlank { e.number }) },
                            trailingContent = {
                                TextButton(onClick = { BlockedNumbers.unblock(ctx, e.number); version++ }) {
                                    Text(stringResource(R.string.unblock))
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (adding) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(stringResource(R.string.block_a_number)) },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.filter { c -> c.isDigit() || c == '+' }.take(20) },
                    singleLine = true, label = { Text(stringResource(R.string.phone_number)) },
                )
            },
            confirmButton = {
                TextButton(enabled = text.isNotBlank(), onClick = {
                    val ok = BlockedNumbers.block(ctx, text)
                    if (!ok) Toast.makeText(ctx, R.string.block_failed, Toast.LENGTH_SHORT).show()
                    adding = false
                    version++
                }) { Text(stringResource(R.string.block)) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
