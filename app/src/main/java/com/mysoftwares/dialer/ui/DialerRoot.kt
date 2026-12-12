package com.mysoftwares.dialer.ui

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.net.Uri
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mysoftwares.dialer.DialUtils
import com.mysoftwares.dialer.call.CallManager
import com.mysoftwares.dialer.call.InCallActivity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.mysoftwares.dialer.MainActivity
import com.mysoftwares.dialer.data.CallEntry
import com.mysoftwares.dialer.data.ContactEntry
import com.mysoftwares.dialer.data.Repository
import com.mysoftwares.dialer.data.has

/** Place a call through Telecom (works for emergency numbers too). */
fun placeCall(ctx: Context, number: String) {
    if (number.isBlank()) return
    if (!ctx.has(Manifest.permission.CALL_PHONE)) {
        Toast.makeText(ctx, "Phone permission is required to place calls", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        ctx.getSystemService(TelecomManager::class.java)
            .placeCall(Uri.fromParts("tel", number, null), Bundle())
    } catch (e: SecurityException) {
        Toast.makeText(ctx, "Unable to place call", Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialerRoot(dialNumber: String, onDialNumberChange: (String) -> Unit, requestedTab: Int) {
    val ctx = LocalContext.current
    var tab by rememberSaveable(requestedTab) { mutableIntStateOf(requestedTab) }

    // Bumped whenever permissions change so lists reload.
    var permVersion by remember { mutableIntStateOf(0) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permVersion++
    }
    LaunchedEffect(Unit) {
        val wanted = buildList {
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.READ_CALL_LOG)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filterNot { ctx.has(it) }
        if (wanted.isNotEmpty()) permLauncher.launch(wanted.toTypedArray())
    }

    var recents by remember { mutableStateOf<List<CallEntry>>(emptyList()) }
    var contacts by remember { mutableStateOf<List<ContactEntry>>(emptyList()) }
    LaunchedEffect(permVersion, tab) {
        recents = Repository.recents(ctx)
        contacts = Repository.contacts(ctx)
    }

    Scaffold(
        topBar = {
            val callUi by CallManager.ui.collectAsStateWithLifecycle()
            callUi?.let { c ->
                Surface(
                    color = Color(0xFF1B8A4B), contentColor = Color.White,
                    modifier = Modifier.fillMaxWidth().clickable {
                        ctx.startActivity(Intent(ctx, InCallActivity::class.java))
                    },
                ) {
                    Text(
                        "Return to call · ${c.name ?: DialUtils.format(c.number).ifBlank { "Unknown" }}",
                        modifier = Modifier.statusBarsPadding().padding(12.dp),
                    )
                }
            }
        },
        bottomBar = {
            NavigationBar {
                val items = listOf(
                    Triple("Keypad", Icons.Filled.Dialpad, MainActivity.TAB_KEYPAD),
                    Triple("Recents", Icons.Filled.History, MainActivity.TAB_RECENTS),
                    Triple("Contacts", Icons.Filled.Contacts, MainActivity.TAB_CONTACTS),
                    Triple("Settings", Icons.Filled.Settings, MainActivity.TAB_SETTINGS),
                )
                items.forEach { (label, icon, idx) ->
                    NavigationBarItem(
                        selected = tab == idx, onClick = { tab = idx },
                        icon = { Icon(icon, label) }, label = { Text(label) },
                    )
                }
            }
        },
    ) { padding ->
        val mod = Modifier.padding(padding)
        when (tab) {
            MainActivity.TAB_KEYPAD -> KeypadScreen(mod, dialNumber, onDialNumberChange, contacts) { placeCall(ctx, it) }
            MainActivity.TAB_RECENTS -> RecentsScreen(mod, recents) { placeCall(ctx, it) }
            MainActivity.TAB_CONTACTS -> ContactsScreen(mod, contacts) { placeCall(ctx, it) }
            else -> SettingsScreen(mod)
        }
    }
}
