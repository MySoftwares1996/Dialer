package com.mysoftwares.dialer.call

import com.mysoftwares.dialer.R
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import android.speech.tts.TextToSpeech
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mysoftwares.dialer.DialUtils
import com.mysoftwares.dialer.MainActivity
import com.mysoftwares.dialer.data.AppPrefs
import com.mysoftwares.dialer.data.NumberTools
import com.mysoftwares.dialer.data.has
import com.mysoftwares.dialer.recording.CallRecorder
import com.mysoftwares.dialer.ui.AppColors
import com.mysoftwares.dialer.ui.DialerTheme
import com.mysoftwares.dialer.ui.placeCall
import kotlinx.coroutines.delay

class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()
        handleAnswer(intent)
        setContent { DialerTheme { InCallScreen(onFinish = { finish() }) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAnswer(intent)
    }

    /** "Answer" on the incoming-call notification lands here so the call screen opens too. */
    private fun handleAnswer(i: Intent?) {
        if (i?.getBooleanExtra(EXTRA_ANSWER, false) == true) {
            i.removeExtra(EXTRA_ANSWER)
            CallManager.answer()
        }
    }

    companion object { const val EXTRA_ANSWER = "answer" }
}

private data class RouteOption(val route: Int, val label: String, val icon: ImageVector)

@Suppress("DEPRECATION")
@Composable
private fun InCallScreen(onFinish: () -> Unit) {
    val ui by CallManager.ui.collectAsStateWithLifecycle()
    val audio by CallManager.audio.collectAsStateWithLifecycle()
    val ended by CallManager.ended.collectAsStateWithLifecycle()
    val current = ui

    // Nothing to show: close, unless a call just ended and we are showing its summary.
    LaunchedEffect(current == null && ended == null) { if (current == null && ended == null) onFinish() }
    if (current == null) {
        ended?.let { e -> EndedScreen(e) { CallManager.clearEnded(); onFinish() } }
        return
    }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(current.connectTimeMs) {
        while (true) { now = System.currentTimeMillis(); delay(1000) }
    }
    var showKeypad by rememberSaveable { mutableStateOf(false) }
    var showRoutes by remember { mutableStateOf(false) }
    var showReplies by remember { mutableStateOf(false) }

    val ctx = LocalContext.current
    var pendingReply by remember { mutableStateOf<String?>(null) }
    // SEND_SMS lets us send the reply ourselves and report failures; without it Telecom's own path is used.
    val smsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingReply?.let { CallManager.rejectWithMessage(ctx, it) }
        pendingReply = null
    }
    val recording by CallRecorder.isRecording.collectAsStateWithLifecycle()
    var askConsent by remember { mutableStateOf(false) }
    val label = current.name ?: current.number
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) CallRecorder.start(ctx, label)
    }
    fun beginRecording() {
        if (ctx.has(Manifest.permission.RECORD_AUDIO)) CallRecorder.start(ctx, label)
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }
    fun openMain(tab: Int) = ctx.startActivity(
        Intent(ctx, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_TAB, tab)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )

    val ringing = current.state == Call.STATE_RINGING
    val status = when (current.state) {
        Call.STATE_RINGING -> "Incoming call"
        Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling…"
        Call.STATE_HOLDING -> "On hold"
        Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> "Call ended"
        else -> if (current.connectTimeMs > 0) formatElapsed((now - current.connectTimeMs) / 1000) else "Connected"
    }
    val muted = audio?.isMuted == true
    val route = audio?.route ?: CallAudioState.ROUTE_EARPIECE
    val mask = audio?.supportedRouteMask ?: 0
    val routes = buildList {
        if (mask and CallAudioState.ROUTE_EARPIECE != 0) add(RouteOption(CallAudioState.ROUTE_EARPIECE, "Phone", Icons.Filled.PhoneInTalk))
        if (mask and CallAudioState.ROUTE_WIRED_HEADSET != 0) add(RouteOption(CallAudioState.ROUTE_WIRED_HEADSET, "Wired headset", Icons.Filled.Headset))
        if (mask and CallAudioState.ROUTE_BLUETOOTH != 0) add(RouteOption(CallAudioState.ROUTE_BLUETOOTH, "Bluetooth", Icons.Filled.Bluetooth))
        if (mask and CallAudioState.ROUTE_SPEAKER != 0) add(RouteOption(CallAudioState.ROUTE_SPEAKER, "Speaker", Icons.AutoMirrored.Filled.VolumeUp))
    }
    val audioIcon = routes.firstOrNull { it.route == route }?.icon ?: Icons.AutoMirrored.Filled.VolumeUp

    val bigButtons = remember { AppPrefs.bigButtons(ctx) }
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = AppPrefs.keepScreenOn(ctx)
        onDispose { view.keepScreenOn = false }
    }
    val speakCaller = remember { AppPrefs.speakCaller(ctx) }
    val spokenName = current.name ?: DialUtils.format(current.number).ifBlank { stringResource(R.string.private_number) }
    DisposableEffect(ringing && speakCaller) {
        var tts: TextToSpeech? = null
        if (ringing && speakCaller) {
            tts = TextToSpeech(ctx) { st -> if (st == TextToSpeech.SUCCESS) tts?.speak(spokenName, TextToSpeech.QUEUE_FLUSH, null, "caller") }
        }
        onDispose { tts?.stop(); tts?.shutdown() }
    }

    // Blank the screen against your ear (earpiece route only) so cheeks can't press buttons.
    val pm = remember { ctx.getSystemService(PowerManager::class.java) }
    val wantProximity = route == CallAudioState.ROUTE_EARPIECE &&
        (current.state == Call.STATE_ACTIVE || current.state == Call.STATE_DIALING || current.state == Call.STATE_CONNECTING)
    DisposableEffect(wantProximity) {
        var lock: PowerManager.WakeLock? = null
        if (wantProximity && pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
            lock = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "dialer:proximity").apply {
                setReferenceCounted(false)
                acquire(2 * 60 * 60 * 1000L)
            }
        }
        onDispose { lock?.takeIf { it.isHeld }?.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY) }
    }

    Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            val compact = landscape || maxHeight < 660.dp
            val scale = if (bigButtons) 1.2f else 1f
            val bs = (if (landscape) ((maxHeight - 130.dp) / 3).coerceIn(40.dp, 76.dp) else if (compact) 58.dp else 76.dp) * scale
            val dtmfSize = if (landscape) ((maxHeight - 100.dp) / 4).coerceIn(36.dp, 68.dp) else 68.dp
            val header: @Composable ColumnScope.() -> Unit = {
                Text(
                    current.name ?: DialUtils.format(current.number).ifBlank { stringResource(R.string.private_number) },
                    fontSize = if (compact) 34.sp else 44.sp, fontWeight = FontWeight.Light,
                    textAlign = TextAlign.Center, maxLines = 2,
                )
                if (current.name != null && current.number.isNotBlank()) {
                    Text(DialUtils.format(current.number), color = AppColors.Dim, fontSize = 16.sp)
                }
                Spacer(Modifier.height(8.dp))
                Text(status, color = AppColors.Dim, fontSize = 24.sp, fontWeight = FontWeight.Light)
                current.simLabel?.let { Text(it, color = AppColors.Dim, fontSize = 15.sp) }

                if (current.isConference && current.participants.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    ParticipantList(current.participants, compact)
                }

                current.heldLabel?.let { held ->
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(CircleShape).background(AppColors.ButtonGrey).padding(start = 20.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("On hold: $held", Modifier.weight(1f), maxLines = 1)
                        TextButton(onClick = { CallManager.swap() }) { Text(stringResource(R.string.swap)) }
                    }
                }
            }
            val controls: @Composable ColumnScope.() -> Unit = {
                when {
                    ringing -> {
                        if (current.number.isNotBlank()) {
                            TextButton(onClick = { showReplies = true }) {
                                Icon(Icons.AutoMirrored.Filled.Message, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.decline_with_message), fontSize = 17.sp)
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            CircleAction(Icons.Filled.CallEnd, "Decline", AppColors.EndRed, 88.dp) { CallManager.hangUp() }
                            CircleAction(Icons.Filled.Call, "Accept", AppColors.AcceptGreen, 88.dp) { CallManager.answer() }
                        }
                    }

                    showKeypad -> {
                        DtmfPad(dtmfSize)
                        TextButton(onClick = { showKeypad = false }) { Text(stringResource(R.string.hide), fontSize = 18.sp) }
                    }

                    else -> {
                        ButtonRow {
                            CallButton(if (muted) Icons.Filled.MicOff else Icons.Filled.Mic, "mute", muted, size = bs) { CallManager.setMuted(!muted) }
                            CallButton(Icons.Filled.Dialpad, "keypad", false, size = bs) { showKeypad = true }
                            CallButton(audioIcon, "audio", route == CallAudioState.ROUTE_SPEAKER || route == CallAudioState.ROUTE_BLUETOOTH, size = bs) {
                                if (routes.size > 2) showRoutes = true
                                else {
                                    // Phone <-> Speaker toggle when there is nothing else to pick.
                                    val back = routes.firstOrNull { it.route != CallAudioState.ROUTE_SPEAKER }?.route ?: CallAudioState.ROUTE_EARPIECE
                                    CallManager.setRoute(if (route == CallAudioState.ROUTE_SPEAKER) back else CallAudioState.ROUTE_SPEAKER)
                                }
                            }
                        }
                        Spacer(Modifier.height(if (compact) 10.dp else 16.dp))
                        ButtonRow {
                            CallButton(Icons.Filled.Pause, "hold", current.state == Call.STATE_HOLDING, enabled = current.canHold, size = bs) { CallManager.toggleHold() }
                            CallButton(Icons.Filled.PersonAdd, "add call", false, size = bs) { openMain(MainActivity.TAB_KEYPAD) }
                            CallButton(Icons.Filled.CallMerge, "merge", false, enabled = current.canMerge, size = bs) { CallManager.merge() }
                        }
                        Spacer(Modifier.height(if (compact) 10.dp else 16.dp))
                        Row(Modifier.fillMaxWidth()) {
                            Spacer(Modifier.weight(0.5f))
                            Cell {
                                CallButton(Icons.Filled.FiberManualRecord, if (recording) "stop" else "record", recording, size = bs) {
                                    when {
                                        recording -> CallRecorder.stop()
                                        AppPrefs.askBeforeEveryRecording(ctx) || !AppPrefs.recordingConsentGiven(ctx) -> askConsent = true
                                        else -> beginRecording()
                                    }
                                }
                            }
                            Cell { CallButton(Icons.Filled.People, "contacts", false, size = bs) { openMain(MainActivity.TAB_CONTACTS) } }
                            Spacer(Modifier.weight(0.5f))
                        }
                    }
                }

            }
            val endButton: @Composable ColumnScope.() -> Unit = {
                if (!ringing) {
                    CircleAction(Icons.Filled.CallEnd, "End call", AppColors.EndRed, if (compact) 68.dp else 80.dp) { CallManager.hangUp() }
                }
            }
            if (landscape) {
                Row(
                    Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(8.dp))
                        header()
                        Spacer(Modifier.weight(1f))
                        if (!ringing) endButton()
                    }
                    Column(Modifier.weight(1.2f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        controls()
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(if (compact) 16.dp else 40.dp))
                    header()
                    Spacer(Modifier.weight(1f))
                    controls()
                    if (!ringing) {
                        Spacer(Modifier.height(if (compact) 14.dp else 28.dp))
                        endButton()
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    if (showReplies && ringing) {
        QuickReplySheet(
            onSend = { text ->
                showReplies = false
                if (ctx.has(Manifest.permission.SEND_SMS)) CallManager.rejectWithMessage(ctx, text)
                else { pendingReply = text; smsPermission.launch(Manifest.permission.SEND_SMS) }
            },
            onDismiss = { showReplies = false },
        )
    }

    if (showRoutes) {
        AlertDialog(
            onDismissRequest = { showRoutes = false },
            title = { Text(stringResource(R.string.audio_output)) },
            text = {
                Column {
                    routes.forEach { opt ->
                        Row(
                            Modifier.fillMaxWidth().clickable { CallManager.setRoute(opt.route); showRoutes = false }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(opt.icon, null)
                            Spacer(Modifier.width(12.dp))
                            Text(opt.label, Modifier.weight(1f))
                            if (route == opt.route) Icon(Icons.Filled.Check, "Selected")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showRoutes = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (askConsent) {
        AlertDialog(
            onDismissRequest = { askConsent = false },
            title = { Text(stringResource(R.string.record_this_call)) },
            text = {
                Text(
                    "Laws on recording calls vary; many places require every party's consent, so tell the other person. " +
                        "Android only lets apps record the microphone, so the other side is captured only on speaker. " +
                        "Recordings are kept privately inside Dialer (Settings > Recordings)."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    AppPrefs.setRecordingConsentGiven(ctx)
                    askConsent = false
                    beginRecording()
                }) { Text(stringResource(R.string.i_understand_record)) }
            },
            dismissButton = { TextButton(onClick = { askConsent = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ParticipantList(people: List<Participant>, compact: Boolean) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(AppColors.ButtonGrey).padding(vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${stringResource(R.string.participants)} (${people.size})", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { CallManager.hangUp() }) { Text(stringResource(R.string.end_all), color = AppColors.EndRed) }
        }
        LazyColumn(Modifier.heightIn(max = if (compact) 120.dp else 220.dp)) {
            items(people, key = { it.key }) { p ->
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p.label ?: stringResource(R.string.participant), Modifier.weight(1f), maxLines = 1)
                    if (p.canSplit) TextButton(onClick = { CallManager.splitParticipant(p.key) }) { Text(stringResource(R.string.make_private)) }
                    // Always offered: not every carrier advertises the capability, but disconnecting a leg is harmless to try.
                    IconButton(onClick = { CallManager.dropParticipant(p.key) }) {
                        Icon(Icons.Filled.Close, stringResource(R.string.remove))
                    }
                }
            }
        }
    }
}

/** Shown for a few seconds after a conversation ends: duration plus call back / message / add contact. */
@Composable
private fun EndedScreen(info: EndedCall, onClose: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(info) { delay(5000); onClose() }
    val hasNumber = info.number.isNotBlank()
    Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Text(
                info.name ?: DialUtils.format(info.number).ifBlank { stringResource(R.string.private_number) },
                fontSize = 36.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.Center, maxLines = 2,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.call_ended_duration, formatElapsed(info.durationSec)),
                color = AppColors.Dim, fontSize = 22.sp, fontWeight = FontWeight.Light,
            )
            if (hasNumber) {
                Spacer(Modifier.height(40.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    CircleAction(Icons.Filled.Call, stringResource(R.string.call_back), AppColors.AcceptGreen, 64.dp) {
                        placeCall(ctx, info.number, info.account)
                    }
                    CircleAction(Icons.AutoMirrored.Filled.Message, stringResource(R.string.message), AppColors.ButtonGrey, 64.dp) {
                        NumberTools.sendMessage(ctx, info.number); onClose()
                    }
                    if (info.name == null) {
                        CircleAction(Icons.Filled.PersonAdd, stringResource(R.string.add_contact), AppColors.ButtonGrey, 64.dp) {
                            NumberTools.addToContacts(ctx, info.number); onClose()
                        }
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
            TextButton(onClick = onClose) { Text(stringResource(R.string.close), color = AppColors.Dim, fontSize = 18.sp) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickReplySheet(onSend: (String) -> Unit, onDismiss: () -> Unit) {
    var custom by remember { mutableStateOf(false) }
    val replies = listOf(R.string.reply_busy, R.string.reply_call_back, R.string.reply_meeting).map { stringResource(it) }
    if (custom) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.custom_message)) },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(160) },
                    placeholder = { Text(stringResource(R.string.type_your_message)) },
                )
            },
            confirmButton = {
                TextButton(enabled = text.isNotBlank(), onClick = { onSend(text.trim()) }) { Text(stringResource(R.string.send)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        )
    } else {
        ModalBottomSheet(onDismissRequest = onDismiss) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                Text(stringResource(R.string.decline_with_message), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                replies.forEach { r ->
                    ListItem(headlineContent = { Text(r) }, modifier = Modifier.clickable { onSend(r) })
                }
                ListItem(
                    headlineContent = { Text(stringResource(R.string.custom_message), color = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier.clickable { custom = true },
                )
            }
        }
    }
}

@Composable
private fun RowScope.Cell(content: @Composable () -> Unit) {
    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun ButtonRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) { content() }
}

/** Large grey circle with a lowercase caption; turns white when active. */
@Composable
private fun RowScope.CallButton(
    icon: ImageVector, label: String, active: Boolean,
    enabled: Boolean = true, size: Dp = 76.dp, onClick: () -> Unit,
) {
    Cell {
        Column(Modifier.alpha(if (enabled) 1f else 0.35f), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(size).clip(CircleShape)
                    .background(if (active) Color.White else AppColors.ButtonGrey)
                    .clickable(enabled = enabled, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = if (active) Color.Black else Color.White, modifier = Modifier.size(size * 0.45f)) }
            Spacer(Modifier.height(6.dp))
            Text(label, fontSize = 17.sp)
        }
    }
}

@Composable
private fun CircleAction(icon: ImageVector, label: String, color: Color, size: Dp, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(size).clip(CircleShape).background(color).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.45f)) }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 18.sp)
    }
}

@Composable
private fun DtmfPad(size: Dp = 68.dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        listOf("123", "456", "789", "*0#").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEach { ch ->
                    Box(
                        Modifier.padding(vertical = if (size < 50.dp) 2.dp else 6.dp).size(size).clip(CircleShape).background(AppColors.ButtonGrey)
                            .clickable { CallManager.sendDtmf(ch) },
                        contentAlignment = Alignment.Center,
                    ) { Text(ch.toString(), fontSize = 26.sp) }
                }
            }
        }
    }
}

/** m:ss, or h:mm:ss for long calls (e.g. 0:11). */
private fun formatElapsed(totalSec: Long): String {
    val s = totalSec.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
