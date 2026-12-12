package com.mysoftwares.dialer.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mysoftwares.dialer.DialUtils
import com.mysoftwares.dialer.MainActivity
import com.mysoftwares.dialer.call.CallManager
import com.mysoftwares.dialer.call.InCallActivity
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

private data class NavItem(val label: String, val icon: ImageVector, val tab: Int)

private val NAV = listOf(
    NavItem("Favourites", Icons.Filled.StarBorder, MainActivity.TAB_FAVOURITES),
    NavItem("Recents", Icons.Filled.AccessTime, MainActivity.TAB_RECENTS),
    NavItem("Contacts", Icons.Filled.AccountCircle, MainActivity.TAB_CONTACTS),
    NavItem("Keypad", Icons.Filled.Dialpad, MainActivity.TAB_KEYPAD),
)

@Composable
fun DialerRoot(dialNumber: String, onDialNumberChange: (String) -> Unit, requestedTab: Int, tabNonce: Int) {
    val ctx = LocalContext.current
    var tab by rememberSaveable(requestedTab, tabNonce) { mutableIntStateOf(requestedTab) }
    BackHandler(enabled = tab == MainActivity.TAB_SETTINGS) { tab = MainActivity.TAB_RECENTS }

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
    val callActive = CallManager.ui.collectAsStateWithLifecycle().value != null
    LaunchedEffect(permVersion, tab, callActive) {
        if (!callActive) kotlinx.coroutines.delay(500) // let the system write the finished call to the log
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
        bottomBar = { FloatingNav(selected = tab, onSelect = { tab = it }) },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            val title = if (tab == MainActivity.TAB_SETTINGS) "Settings"
            else NAV.first { it.tab == tab }.label
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 30.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = { tab = MainActivity.TAB_SETTINGS }) { Icon(Icons.Filled.Settings, "Settings") }
            }
            val mod = Modifier.weight(1f)
            when (tab) {
                MainActivity.TAB_FAVOURITES -> FavouritesScreen(mod, contacts, recents) { placeCall(ctx, it) }
                MainActivity.TAB_RECENTS -> RecentsScreen(mod, recents) { placeCall(ctx, it) }
                MainActivity.TAB_CONTACTS -> ContactsScreen(mod, contacts, recents) { placeCall(ctx, it) }
                MainActivity.TAB_KEYPAD -> KeypadScreen(mod, dialNumber, onDialNumberChange, contacts) { placeCall(ctx, it) }
                else -> SettingsScreen(mod)
            }
        }
    }
}

/** Flat edge-to-edge bar attached to the bottom; the selected item keeps a soft highlight. */
@Composable
private fun FloatingNav(selected: Int, onSelect: (Int) -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 3.dp,
    ) {
        Column {
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            // Insets inside the surface so the bar colour extends under the gesture area.
            Row(Modifier.navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp)) {
                NAV.forEach { item ->
                    val isSel = selected == item.tab
                    val tint = if (isSel) primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                            .background(if (isSel) primary.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable { onSelect(item.tab) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(item.icon, item.label, tint = tint, modifier = Modifier.size(26.dp))
                        Text(item.label, color = tint, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
