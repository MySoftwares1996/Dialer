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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.mysoftwares.dialer.data.ContactPerson
import com.mysoftwares.dialer.data.NumberTools
import com.mysoftwares.dialer.data.toPeople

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
    var pickDigit by remember { mutableStateOf<String?>(null) }

    val suggestionList: @Composable (Modifier) -> Unit = { m ->
        LazyColumn(m.fillMaxWidth()) {
            items(suggestions, key = { it.id }) { c ->
                ListItem(
                    headlineContent = { Text(c.name) },
                    supportingContent = { Text(c.number) },
                    modifier = Modifier.clickable { onChange(DialUtils.digitsOnly(c.number)) },
                )
            }
        }
    }
    val display: @Composable () -> Unit = {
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
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        // Shrink keys on short screens so the pad (4 rows + call button) always fits.
        val keySize = (if (landscape) (maxHeight - 96.dp) / 4 else (maxHeight - 250.dp) / 4).coerceIn(44.dp, 76.dp)
        val pad: @Composable ColumnScope.() -> Unit = {
            KEYS.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { (digit, letters) ->
                        val sub = if (digit == "1") stringResource(R.string.voicemail) else letters
                        Key(digit, sub, keySize,
                            onClick = { feedback(digit); onChange(number + digit) },
                            onLongClick = when (digit) {
                                "0" -> ({ feedback(digit); onChange("$number+") })
                                // Long-press 1 dials voicemail from an empty pad; otherwise it is just a "1".
                                "1" -> ({ if (number.isEmpty()) onVoicemail() else { feedback(digit); onChange(number + digit) } })
                                "2", "3", "4", "5", "6", "7", "8", "9" -> ({
                                    val sd = AppPrefs.speedDial(ctx, digit)
                                    when {
                                        number.isNotEmpty() -> { feedback(digit); onChange(number + digit) }
                                        sd != null -> onCall(sd)
                                        else -> pickDigit = digit
                                    }
                                })
                                else -> null
                            })
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                FilledIconButton(
                    onClick = { onCall(number) }, enabled = number.isNotEmpty(),
                    modifier = Modifier.size(if (keySize < 60.dp) 56.dp else 72.dp), shape = CircleShape,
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
        if (landscape) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    suggestionList(Modifier.weight(1f))
                    display()
                    Spacer(Modifier.height(8.dp))
                }
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { pad() }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                suggestionList(Modifier.weight(1f))
                display()
                Spacer(Modifier.height(8.dp))
                pad()
            }
        }
    }

    pickDigit?.let { d ->
        SpeedDialPicker(d, contacts, onDismiss = { pickDigit = null }) { person ->
            AppPrefs.setSpeedDial(ctx, d, person.numbers.first())
            Toast.makeText(ctx, ctx.getString(R.string.speed_dial_assigned, d), Toast.LENGTH_SHORT).show()
            pickDigit = null
        }
    }
}

@Composable
private fun SpeedDialPicker(digit: String, contacts: List<ContactEntry>, onDismiss: () -> Unit, onPick: (ContactPerson) -> Unit) {
    var q by remember { mutableStateOf("") }
    val people = remember(contacts) { contacts.toPeople() }
    val shown = remember(q, people) { if (q.isBlank()) people else people.filter { it.name.contains(q, ignoreCase = true) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.speed_dial_pick, digit)) },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text(stringResource(R.string.search_contacts)) })
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(shown, key = { it.contactId }) { p ->
                        ListItem(headlineContent = { Text(p.name) }, supportingContent = { Text(p.numbers.first()) }, modifier = Modifier.clickable { onPick(p) })
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Key(digit: String, letters: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    Box(
        Modifier.padding(4.dp).size(size).clip(CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(digit, fontSize = if (size < 60.dp) 22.sp else 28.sp)
            if (letters.isNotEmpty()) Text(letters, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun toneOf(digit: String): Int = when (digit) {
    "*" -> ToneGenerator.TONE_DTMF_S
    "#" -> ToneGenerator.TONE_DTMF_P
    else -> ToneGenerator.TONE_DTMF_0 + (digit.toIntOrNull() ?: 0)
}
