package com.mysoftwares.dialer.ui

import com.mysoftwares.dialer.R
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.widget.Toast
import androidx.annotation.StringRes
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mysoftwares.dialer.DialUtils
import com.mysoftwares.dialer.MainActivity
import com.mysoftwares.dialer.call.CallManager
import com.mysoftwares.dialer.call.InCallActivity
import com.mysoftwares.dialer.data.AppPrefs
import com.mysoftwares.dialer.data.CallEntry
import com.mysoftwares.dialer.data.ContactEntry
import com.mysoftwares.dialer.data.Repository
import com.mysoftwares.dialer.data.SimAccount
import com.mysoftwares.dialer.data.Sims
import com.mysoftwares.dialer.data.has
import kotlinx.coroutines.delay

/** Place a call through Telecom (works for emergency numbers too), optionally on a specific SIM. */
fun placeCall(ctx: Context, number: String, account: PhoneAccountHandle? = null) {
    if (number.isBlank()) return
    if (!ctx.has(Manifest.permission.CALL_PHONE)) {
        Toast.makeText(ctx, "Phone permission is required to place calls", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val extras = Bundle().apply {
            if (account != null) putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
        }
        ctx.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", number, null), extras)
    } catch (e: SecurityException) {
        Toast.makeText(ctx, "Unable to place call", Toast.LENGTH_SHORT).show()
    }
}

/** Dial the SIM's voicemail box. */
fun placeVoicemail(ctx: Context) {
    if (!ctx.has(Manifest.permission.CALL_PHONE)) {
        Toast.makeText(ctx, "Phone permission is required to place calls", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        ctx.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("voicemail", "", null), Bundle())
    } catch (e: SecurityException) {
        Toast.makeText(ctx, "Unable to place call", Toast.LENGTH_SHORT).show()
    }
}

@Suppress("DEPRECATION")
private fun isEmergency(n: String) = PhoneNumberUtils.isEmergencyNumber(n)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private data class NavItem(@StringRes val label: Int, val icon: ImageVector, val tab: Int)

private val NAV = listOf(
    NavItem(R.string.nav_favourites, Icons.Filled.StarBorder, MainActivity.TAB_FAVOURITES),
    NavItem(R.string.nav_recents, Icons.Filled.AccessTime, MainActivity.TAB_RECENTS),
    NavItem(R.string.nav_contacts, Icons.Filled.AccountCircle, MainActivity.TAB_CONTACTS),
    NavItem(R.string.nav_keypad, Icons.Filled.Dialpad, MainActivity.TAB_KEYPAD),
)

@Composable
fun DialerRoot(dialNumber: String, onDialNumberChange: (String) -> Unit, requestedTab: Int, tabNonce: Int) {
    val ctx = LocalContext.current
    var tab by rememberSaveable(requestedTab, tabNonce) { mutableIntStateOf(requestedTab) }
    BackHandler(enabled = tab == MainActivity.TAB_SETTINGS) { tab = MainActivity.TAB_RECENTS }
    BackHandler(enabled = tab == MainActivity.TAB_BLOCKED) { tab = MainActivity.TAB_SETTINGS }

    // Bumped whenever permissions or data may have changed so lists reload.
    var version by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }
    LaunchedEffect(Unit) { Repository.changes(ctx).collect { version++ } }

    val askedPrefs = remember { ctx.getSharedPreferences("perm_asked", Context.MODE_PRIVATE) }
    val multiLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { version++ }
    val singleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { version++ }
    LaunchedEffect(Unit) {
        val wanted = buildList {
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.READ_CALL_LOG)
            add(Manifest.permission.WRITE_CALL_LOG)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filterNot { ctx.has(it) }
        if (wanted.isNotEmpty()) {
            askedPrefs.edit().apply { wanted.forEach { putBoolean(it, true) } }.apply()
            multiLauncher.launch(wanted.toTypedArray())
        }
    }

    /** Denied twice (or "don't ask again"): the system dialog won't show, so send the user to settings. */
    fun isBlocked(perm: String): Boolean {
        val act = ctx.findActivity() ?: return false
        return !ctx.has(perm) && askedPrefs.getBoolean(perm, false) && !act.shouldShowRequestPermissionRationale(perm)
    }
    fun prompt(perm: String, title: String, body: String): PermissionPrompt? {
        if (ctx.has(perm)) return null
        val blocked = isBlocked(perm)
        return PermissionPrompt(title, body, if (blocked) "Open app settings" else "Allow access") {
            if (blocked) {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } else {
                askedPrefs.edit().putBoolean(perm, true).apply()
                singleLauncher.launch(perm)
            }
        }
    }
    val callLogPrompt = remember(version) {
        prompt(Manifest.permission.READ_CALL_LOG, "Allow call-log access",
            "Dialer needs permission to show your recent calls. It never leaves your phone.")
    }
    val contactsPrompt = remember(version) {
        prompt(Manifest.permission.READ_CONTACTS, "Allow contacts access",
            "Dialer needs permission to show names and photos for your contacts. It never leaves your phone.")
    }

    var recents by remember { mutableStateOf<List<CallEntry>>(emptyList()) }
    var contacts by remember { mutableStateOf<List<ContactEntry>>(emptyList()) }
    val callActive = CallManager.ui.collectAsStateWithLifecycle().value != null
    LaunchedEffect(version, callActive) {
        // Debounce bursts of change notifications; after a call ends give the system a moment to log it.
        delay(if (callActive) 0 else 400)
        recents = Repository.recents(ctx)
        contacts = Repository.contacts(ctx)
    }

    // Dual-SIM: ask which SIM unless a default is saved (never for emergency numbers).
    var pendingNumber by remember { mutableStateOf<String?>(null) }
    val startCall: (String) -> Unit = { n ->
        val sims = Sims.list(ctx)
        if (isEmergency(n) || sims.size < 2) placeCall(ctx, n)
        else {
            val d = Sims.default(ctx, sims)
            if (d != null) placeCall(ctx, n, d.handle) else pendingNumber = n
        }
    }

    Scaffold(
        topBar = {
            val callUi by CallManager.ui.collectAsStateWithLifecycle()
            callUi?.let { c ->
                Surface(
                    color = AppColors.Green, contentColor = Color.White,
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
            val title = stringResource(
                when (tab) {
                    MainActivity.TAB_SETTINGS -> R.string.settings_title
                    MainActivity.TAB_BLOCKED -> R.string.blocked_numbers
                    else -> NAV.first { it.tab == tab }.label
                }
            )
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 30.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = { tab = MainActivity.TAB_SETTINGS }) { Icon(Icons.Filled.Settings, "Settings") }
            }
            val mod = Modifier.weight(1f)
            when (tab) {
                MainActivity.TAB_FAVOURITES -> FavouritesScreen(mod, contacts, recents, contactsPrompt, startCall) { tab = MainActivity.TAB_CONTACTS }
                MainActivity.TAB_RECENTS -> RecentsScreen(mod, recents, contacts, callLogPrompt, startCall)
                MainActivity.TAB_CONTACTS -> ContactsScreen(mod, contacts, recents, contactsPrompt, startCall)
                MainActivity.TAB_KEYPAD -> KeypadScreen(mod, dialNumber, onDialNumberChange, contacts, startCall) { placeVoicemail(ctx) }
                MainActivity.TAB_BLOCKED -> BlockedScreen(mod)
                else -> SettingsScreen(mod, onOpenBlocked = { tab = MainActivity.TAB_BLOCKED })
            }
        }
    }

    pendingNumber?.let { n ->
        SimPickerDialog(
            sims = remember(n) { Sims.list(ctx) },
            onPick = { sim, always ->
                if (always) AppPrefs.setDefaultSimId(ctx, sim.id)
                placeCall(ctx, n, sim.handle)
                pendingNumber = null
            },
            onDismiss = { pendingNumber = null },
        )
    }
}

@Composable
private fun SimPickerDialog(sims: List<SimAccount>, onPick: (SimAccount, Boolean) -> Unit, onDismiss: () -> Unit) {
    var always by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.call_with)) },
        text = {
            Column {
                sims.forEachIndexed { i, sim ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(sim, always) }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(if (i == 0) AppColors.Green else AppColors.Accent),
                            contentAlignment = Alignment.Center,
                        ) { Text("${i + 1}", color = Color.White, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("SIM ${i + 1} · ${sim.label}")
                            val masked = Sims.mask(sim.number)
                            if (masked.isNotEmpty()) Text(masked, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().clickable { always = !always }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = always, onCheckedChange = { always = it })
                    Text(stringResource(R.string.always_use_this_sim))
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Dark floating capsule; only the selected tab expands to show its label in a bright pill. */
@Composable
private fun FloatingNav(selected: Int, onSelect: (Int) -> Unit) {
    Surface(
        modifier = Modifier.navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = AppColors.Navy,
        shadowElevation = 8.dp,
    ) {
        Row(
            Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NAV.forEach { item ->
                val isSel = selected == item.tab
                val itemLabel = stringResource(item.label)
                Row(
                    Modifier.clip(RoundedCornerShape(24.dp))
                        .background(if (isSel) AppColors.Accent else Color.Transparent)
                        .clickable { onSelect(item.tab) }
                        .animateContentSize()
                        .padding(horizontal = if (isSel) 16.dp else 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(item.icon, itemLabel, tint = if (isSel) AppColors.OnNavy else AppColors.NavyMuted, modifier = Modifier.size(26.dp))
                    if (isSel) {
                        Spacer(Modifier.width(6.dp))
                        Text(itemLabel, color = AppColors.OnNavy, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
