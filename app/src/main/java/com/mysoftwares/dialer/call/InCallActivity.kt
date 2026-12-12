package com.mysoftwares.dialer.call

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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

private val Green = Color(0xFF1B8A4B)
private val Red = Color(0xFFD32F2F)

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

    val ringing = current.state == Call.STATE_RINGING
    val status = when (current.state) {
        Call.STATE_RINGING -> "Incoming call"
        Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling…"
        Call.STATE_HOLDING -> "On hold"
        Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> "Call ended"
        else -> if (current.connectTimeMs > 0) formatElapsed((now - current.connectTimeMs) / 1000) else "Connected"
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(48.dp))
            Text(
                current.name ?: DialUtils.format(current.number).ifBlank { "Unknown" },
                fontSize = 32.sp, textAlign = TextAlign.Center,
            )
            if (current.name != null) Text(DialUtils.format(current.number), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 18.sp)
            current.heldLabel?.let { held ->
                Spacer(Modifier.height(24.dp))
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("On hold: $held", Modifier.weight(1f))
                        TextButton(onClick = { CallManager.swap() }) { Text("Swap") }
                    }
                }
            }
            Spacer(Modifier.weight(1f))

            if (showKeypad && !ringing) {
                DtmfPad()
                Spacer(Modifier.height(16.dp))
            }

            if (ringing) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RoundButton(Icons.Filled.CallEnd, "Decline", Red) { CallManager.hangUp() }
                    RoundButton(Icons.Filled.Call, "Answer", Green) { CallManager.answer() }
                }
            } else {
                val muted = audio?.isMuted == true
                val speaker = audio?.route == CallAudioState.ROUTE_SPEAKER
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    ToggleButton(if (muted) Icons.Filled.MicOff else Icons.Filled.Mic, "Mute", muted) {
                        CallManager.setMuted(!muted)
                    }
                    ToggleButton(Icons.Filled.Dialpad, "Keypad", showKeypad) { showKeypad = !showKeypad }
                    ToggleButton(Icons.AutoMirrored.Filled.VolumeUp, "Speaker", speaker) { CallManager.setSpeaker(!speaker) }
                    ToggleButton(Icons.Filled.FiberManualRecord, if (recording) "Stop" else "Record", recording) {
                        when {
                            recording -> CallRecorder.stop()
                            prefs.getBoolean("consent", false) -> beginRecording()
                            else -> askConsent = true
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    ToggleButton(Icons.Filled.PersonAdd, "Add call", false) {
                        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    ToggleButton(Icons.Filled.Pause, "Hold", current.state == Call.STATE_HOLDING) { CallManager.toggleHold() }
                    ToggleButton(Icons.Filled.CallMerge, "Merge", false, enabled = current.canMerge) { CallManager.merge() }
                    // Keeps the four-column grid aligned.
                    Spacer(Modifier.size(60.dp))
                }
                Spacer(Modifier.height(32.dp))
                RoundButton(Icons.Filled.CallEnd, "Hang up", Red) { CallManager.hangUp() }
            }
            Spacer(Modifier.height(24.dp))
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
private fun RoundButton(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconButton(
            onClick = onClick,
            modifier = Modifier.size(72.dp),
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = color, contentColor = Color.White),
        ) { Icon(icon, label, Modifier.size(32.dp)) }
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 12.sp)
    }
}

@Composable
private fun ToggleButton(icon: ImageVector, label: String, active: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconToggleButton(checked = active, onCheckedChange = { onClick() }, enabled = enabled, modifier = Modifier.size(60.dp)) {
            Icon(icon, label)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 12.sp)
    }
}

@Composable
private fun DtmfPad() {
    val rows = listOf("123", "456", "789", "*0#")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { ch ->
                    FilledTonalButton(onClick = { CallManager.sendDtmf(ch) }, modifier = Modifier.size(64.dp), shape = CircleShape,
                        contentPadding = PaddingValues(0.dp)) { Text(ch.toString(), fontSize = 22.sp) }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun formatElapsed(totalSec: Long): String {
    val s = totalSec.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}
