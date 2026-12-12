package com.mysoftwares.dialer.ui

import android.content.ClipboardManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mysoftwares.dialer.DialUtils
import com.mysoftwares.dialer.R
import com.mysoftwares.dialer.data.AppPrefs
import com.mysoftwares.dialer.data.ContactEntry
import com.mysoftwares.dialer.data.NumberTools

private val KEYS = listOf(
    "1" to "", "2" to "ABC", "3" to "DEF",
    "4" to "GHI", "5" to "JKL", "6" to "MNO",
    "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
    "*" to "", "0" to "+", "#" to "",
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KeypadScreen(
    modifier: Modifier,
    number: String,
    onChange: (String) -> Unit,
    contacts: List<ContactEntry>,
    onCall: (String) -> Unit,
    onVoicemail: () -> Unit,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val tones = remember { runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 70) }.getOrNull() }
    DisposableEffect(Unit) { onDispose { tones?.release() } }
    /** Tone + tick for a key press, honouring the Settings toggles. */
    fun feedback(digit: String) {
        if (AppPrefs.dialTones(ctx)) tones?.startTone(toneOf(digit), 120)
        if (AppPrefs.dialVibrate(ctx)) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
    val suggestions = remember(number, contacts) {
        if (number.isEmpty()) emptyList()
        else contacts.filter { DialUtils.matches(number, it.name, it.number) }.take(3)
    }
    Column(modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(suggestions, key = { it.id }) { c ->
                ListItem(
                    headlineContent = { Text(c.name) },
                    supportingContent = { Text(c.number) },
                    modifier = Modifier.clickable { onChange(DialUtils.digitsOnly(c.number)) },
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.Center) {
            if (number.isEmpty()) {
                AssistChip(onClick = {
                    val clip = ctx.getSystemService(ClipboardManager::class.java).primaryClip
                    val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString().orEmpty()
                    val cleaned = text.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
                    if (cleaned.isEmpty()) Toast.makeText(ctx, R.string.nothing_to_paste, Toast.LENGTH_SHORT).show()
                    else onChange(cleaned.take(32))
                }, label = { Text(stringResource(R.string.paste)) })
            } else if (suggestions.isEmpty() && number.length >= 3) {
                AssistChip(onClick = { NumberTools.addToContacts(ctx, number) }, label = { Text(stringResource(R.string.add_to_contacts)) })
            }
        }
        Text(
            if (number.isEmpty()) " " else DialUtils.format(number),
            fontSize = 34.sp, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        KEYS.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { (digit, letters) ->
                    val sub = if (digit == "1") stringResource(R.string.voicemail) else letters
                    Key(digit, sub,
                        onClick = { feedback(digit); onChange(number + digit) },
                        onLongClick = when (digit) {
                            "0" -> ({ feedback(digit); onChange("$number+") })
                            // Long-press 1 dials voicemail from an empty pad; otherwise it is just a "1".
                            "1" -> ({ if (number.isEmpty()) onVoicemail() else { feedback(digit); onChange(number + digit) } })
                            else -> null
                        })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            FilledIconButton(
                onClick = { onCall(number) }, enabled = number.isNotEmpty(),
                modifier = Modifier.size(72.dp), shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = AppColors.Green, contentColor = Color.White),
            ) { Icon(Icons.Filled.Call, "Call", Modifier.size(32.dp)) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (number.isNotEmpty()) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape)
                            .combinedClickable(onClick = { onChange(number.dropLast(1)) }, onLongClick = { onChange("") }),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.AutoMirrored.Filled.Backspace, "Delete") }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Key(digit: String, letters: String, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    Box(
        Modifier.padding(6.dp).size(76.dp).clip(CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(digit, fontSize = 28.sp)
            if (letters.isNotEmpty()) Text(letters, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun toneOf(digit: String): Int = when (digit) {
    "*" -> ToneGenerator.TONE_DTMF_S
    "#" -> ToneGenerator.TONE_DTMF_P
    else -> ToneGenerator.TONE_DTMF_0 + (digit.toIntOrNull() ?: 0)
}
