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
import androidx.compose.animation.animateContentSize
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
import androidx.compose.ui.text.font.FontWeight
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

/** Dark floating capsule; only the selected tab expands to show its label in a bright pill. */
@Composable
private fun FloatingNav(selected: Int, onSelect: (Int) -> Unit) {
    val accent = Color(0xFF5AC8FA)
    val onAccent = Color(0xFF0B1030)
    Surface(
        modifier = Modifier.navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = Color(0xFF14172F),
        shadowElevation = 8.dp,
    ) {
        Row(
            Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NAV.forEach { item ->
                val isSel = selected == item.tab
                Row(
                    Modifier.clip(RoundedCornerShape(24.dp))
                        .background(if (isSel) accent else Color.Transparent)
                        .clickable { onSelect(item.tab) }
                        .animateContentSize()
                        .padding(horizontal = if (isSel) 16.dp else 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(item.icon, item.label, tint = if (isSel) onAccent else Color(0xFFAEB3D6), modifier = Modifier.size(26.dp))
                    if (isSel) {
                        Spacer(Modifier.width(6.dp))
                        Text(item.label, color = onAccent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
