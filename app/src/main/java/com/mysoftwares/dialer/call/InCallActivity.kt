package com.mysoftwares.dialer.call

import android.Manifest
import android.content.Intent
import android.os.Bundle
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mysoftwares.dialer.DialUtils
import com.mysoftwares.dialer.MainActivity
import com.mysoftwares.dialer.data.has
import com.mysoftwares.dialer.recording.CallRecorder
import com.mysoftwares.dialer.ui.DialerTheme
import kotlinx.coroutines.delay

class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()
        setContent { DialerTheme { InCallScreen(onFinish = { finish() }) } }
    }
}

private val EndRed = Color(0xFFFF3B30)
private val AcceptGreen = Color(0xFF30D158)
private val ButtonGrey = Color(0xFF333333)
private val Dim = Color(0xFF9A9A9F)

@Suppress("DEPRECATION")
@Composable
private fun InCallScreen(onFinish: () -> Unit) {
    val ui by CallManager.ui.collectAsStateWithLifecycle()
    val audio by CallManager.audio.collectAsStateWithLifecycle()
    val current = ui

    LaunchedEffect(current == null) { if (current == null) onFinish() }
    if (current == null) return

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(current.connectTimeMs) {
        while (true) { now = System.currentTimeMillis(); delay(1000) }
    }
    var showKeypad by remember { mutableStateOf(false) }

    val ctx = LocalContext.current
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
    val prefs = remember { ctx.getSharedPreferences("recording", 0) }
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
    val speaker = audio?.route == CallAudioState.ROUTE_SPEAKER

    Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(40.dp))
            Text(
                current.name ?: DialUtils.format(current.number).ifBlank { "Unknown" },
                fontSize = 44.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.Center, maxLines = 2,
            )
            if (current.name != null && current.number.isNotBlank()) {
                Text(DialUtils.format(current.number), color = Dim, fontSize = 16.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text(status, color = Dim, fontSize = 24.sp, fontWeight = FontWeight.Light)

            current.heldLabel?.let { held ->
                Spacer(Modifier.height(20.dp))
                Row(
                    Modifier.fillMaxWidth().clip(CircleShape).background(ButtonGrey).padding(start = 20.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("On hold: $held", Modifier.weight(1f), maxLines = 1)
                    TextButton(onClick = { CallManager.swap() }) { Text("Swap") }
                }
            }
            Spacer(Modifier.weight(1f))

            when {
                ringing -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    CircleAction(Icons.Filled.CallEnd, "Decline", EndRed, 88.dp) { CallManager.hangUp() }
                    CircleAction(Icons.Filled.Call, "Accept", AcceptGreen, 88.dp) { CallManager.answer() }
                }

                showKeypad -> {
                    DtmfPad()
                    TextButton(onClick = { showKeypad = false }) { Text("hide", fontSize = 18.sp) }
                }

                else -> {
                    ButtonRow {
                        CallButton(if (muted) Icons.Filled.MicOff else Icons.Filled.Mic, "mute", muted) { CallManager.setMuted(!muted) }
                        CallButton(Icons.Filled.Dialpad, "keypad", false) { showKeypad = true }
                        CallButton(Icons.AutoMirrored.Filled.VolumeUp, "speaker", speaker) { CallManager.setSpeaker(!speaker) }
                    }
                    Spacer(Modifier.height(16.dp))
                    ButtonRow {
                        CallButton(Icons.Filled.Pause, "hold", current.state == Call.STATE_HOLDING) { CallManager.toggleHold() }
                        CallButton(Icons.Filled.PersonAdd, "add call", false) { openMain(MainActivity.TAB_KEYPAD) }
                        CallButton(Icons.Filled.CallMerge, "merge", false, enabled = current.canMerge) { CallManager.merge() }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.weight(0.5f))
                        Cell {
                            CallButton(Icons.Filled.FiberManualRecord, if (recording) "stop" else "record", recording) {
                                when {
                                    recording -> CallRecorder.stop()
                                    prefs.getBoolean("consent", false) -> beginRecording()
                                    else -> askConsent = true
                                }
                            }
                        }
                        Cell { CallButton(Icons.Filled.People, "contacts", false) { openMain(MainActivity.TAB_CONTACTS) } }
                        Spacer(Modifier.weight(0.5f))
                    }
                }
            }

            if (!ringing) {
                Spacer(Modifier.height(28.dp))
                CircleAction(Icons.Filled.CallEnd, "End call", EndRed, 80.dp) { CallManager.hangUp() }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (askConsent) {
        AlertDialog(
            onDismissRequest = { askConsent = false },
            title = { Text("Record this call?") },
            text = {
                Text(
                    "Laws on recording calls vary; many places require every party's consent, so tell the other person. " +
                        "Android only lets apps record the microphone, so the other side is captured only on speaker. " +
                        "Files are saved to Music/CallRecordings."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    prefs.edit().putBoolean("consent", true).apply()
                    askConsent = false
                    beginRecording()
                }) { Text("I understand, record") }
            },
            dismissButton = { TextButton(onClick = { askConsent = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RowScope.Cell(content: @Composable () -> Unit) {
    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun ButtonRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        // Each button gets an equal-width cell so rows stay aligned.
        content()
    }
}

/** Large grey circle with a lowercase caption; turns white when active. */
@Composable
private fun RowScope.CallButton(icon: ImageVector, label: String, active: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Cell {
        Column(Modifier.alpha(if (enabled) 1f else 0.35f), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(76.dp).clip(CircleShape)
                    .background(if (active) Color.White else ButtonGrey)
                    .clickable(enabled = enabled, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, label, tint = if (active) Color.Black else Color.White, modifier = Modifier.size(34.dp)) }
            Spacer(Modifier.height(6.dp))
            Text(label, fontSize = 17.sp)
        }
    }
}

@Composable
private fun CircleAction(icon: ImageVector, label: String, color: Color, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(size).clip(CircleShape).background(color).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(size * 0.45f)) }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 18.sp)
    }
}

@Composable
private fun DtmfPad() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        listOf("123", "456", "789", "*0#").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEach { ch ->
                    Box(
                        Modifier.padding(vertical = 6.dp).size(68.dp).clip(CircleShape).background(ButtonGrey)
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
