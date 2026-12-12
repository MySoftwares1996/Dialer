package com.mysoftwares.dialer.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import java.io.File
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.core.content.FileProvider
import com.mysoftwares.dialer.BuildConfig
import com.mysoftwares.dialer.R
import com.mysoftwares.dialer.data.AppPrefs
import com.mysoftwares.dialer.data.CallExport
import com.mysoftwares.dialer.data.ContactIndex
import com.mysoftwares.dialer.data.Repository
import com.mysoftwares.dialer.data.has
import com.mysoftwares.dialer.recording.RecordingRetention
import com.mysoftwares.dialer.recording.RecordingService
import com.mysoftwares.dialer.diag.CrashLog

@Composable
fun AppearanceCard() {
    val ctx = LocalContext.current
    var mode by remember { mutableIntStateOf(AppPrefs.themeMode(ctx)) }
    var tones by remember { mutableStateOf(AppPrefs.dialTones(ctx)) }
    var vibrate by remember { mutableStateOf(AppPrefs.dialVibrate(ctx)) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.appearance), style = MaterialTheme.typography.titleMedium)
            listOf(R.string.theme_system, R.string.theme_dark, R.string.theme_light).forEachIndexed { i, label ->
                SimRow(stringResource(label), mode == i) {
                    mode = i; AppPrefs.setThemeMode(ctx, i); ThemeState.mode = i
                }
            }
            Spacer(Modifier.height(8.dp))
            SwitchRow(stringResource(R.string.dial_pad_tones), tones) { tones = it; AppPrefs.setDialTones(ctx, it) }
            SwitchRow(stringResource(R.string.dial_pad_vibrate), vibrate) { vibrate = it; AppPrefs.setDialVibrate(ctx, it) }
        }
    }
}

@Composable
fun AboutCard() {
    val ctx = LocalContext.current
    var licences by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.about), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.version_fmt, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
            Row {
                TextButton(onClick = {
                    try {
                        ctx.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.UPDATE_REPO}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (_: ActivityNotFoundException) { }
                }) { Text(stringResource(R.string.view_on_github)) }
                TextButton(onClick = { licences = true }) { Text(stringResource(R.string.open_source_licences)) }
            }
        }
    }
    if (licences) {
        AlertDialog(
            onDismissRequest = { licences = false },
            title = { Text(stringResource(R.string.open_source_licences)) },
            text = { Text(stringResource(R.string.licences_body)) },
            confirmButton = { TextButton(onClick = { licences = false }) { Text(stringResource(R.string.close)) } },
        )
    }
}

@Composable
fun DiagnosticsCard() {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val crash = remember(version) { CrashLog.last(ctx) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.diagnostics), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.diagnostics_hint),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (crash == null) {
                Text(stringResource(R.string.no_crash_recorded))
            } else {
                Text(stringResource(R.string.last_crash), style = MaterialTheme.typography.titleSmall)
                Text(crash.lineSequence().take(4).joinToString("\n"), style = MaterialTheme.typography.bodySmall, maxLines = 4)
                Row {
                    TextButton(onClick = {
                        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", CrashLog.file(ctx))
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) { Text(stringResource(R.string.share_crash_log)) }
                    TextButton(onClick = { CrashLog.clear(ctx); version++ }) { Text(stringResource(R.string.clear)) }
                }
            }
        }
    }
}

@Composable
fun CallsCard() {
    val ctx = LocalContext.current
    var flash by remember { mutableStateOf(AppPrefs.flashOnRing(ctx)) }
    var flip by remember { mutableStateOf(AppPrefs.flipToSilence(ctx)) }
    var keepOn by remember { mutableStateOf(AppPrefs.keepScreenOn(ctx)) }
    var big by remember { mutableStateOf(AppPrefs.bigButtons(ctx)) }
    var speak by remember { mutableStateOf(AppPrefs.speakCaller(ctx)) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.calls_settings), style = MaterialTheme.typography.titleMedium)
            SwitchRow(stringResource(R.string.flash_on_ring), flash) { flash = it; AppPrefs.setFlashOnRing(ctx, it) }
            SwitchRow(stringResource(R.string.flip_to_silence), flip) { flip = it; AppPrefs.setFlipToSilence(ctx, it) }
            SwitchRow(stringResource(R.string.keep_screen_on), keepOn) { keepOn = it; AppPrefs.setKeepScreenOn(ctx, it) }
            Row(
                Modifier.fillMaxWidth().clickable {
                    try {
                        ctx.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: ActivityNotFoundException) { }
                }.padding(vertical = 12.dp),
            ) {
                Text(stringResource(R.string.ringtone), Modifier.weight(1f))
                Text(stringResource(R.string.ringtone_open), color = MaterialTheme.colorScheme.primary)
            }
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.accessibility), style = MaterialTheme.typography.titleMedium)
            SwitchRow(stringResource(R.string.larger_buttons), big) { big = it; AppPrefs.setBigButtons(ctx, it) }
            SwitchRow(stringResource(R.string.speak_caller), speak) { speak = it; AppPrefs.setSpeakCaller(ctx, it) }
        }
    }
}

/** Recordings storage meter + auto-delete + CSV export of the call history. */
@Composable
fun StorageExportCard(recordingsVersion: Int, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var days by remember { mutableIntStateOf(AppPrefs.recordingRetentionDays(ctx)) }
    val files = remember(recordingsVersion, days) {
        RecordingService.dir(ctx).listFiles { f -> f.extension == "m4a" }?.toList().orEmpty()
    }
    val bytes = files.sumOf { it.length() }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.storage_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.storage_summary, files.size, Formatter.formatShortFileSize(ctx, bytes)))
            LinearProgressIndicator(progress = { (bytes / 524_288_000f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.auto_delete_after), Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecordingRetention.OPTIONS.forEach { d ->
                    FilterChip(
                        selected = days == d,
                        onClick = {
                            days = d; AppPrefs.setRecordingRetentionDays(ctx, d)
                            scope.launch { withContext(Dispatchers.IO) { RecordingRetention.purge(ctx) }; onChanged() }
                        },
                        label = { Text(if (d == 0) stringResource(R.string.retention_never) else stringResource(R.string.retention_days, d)) },
                    )
                }
            }
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.export_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.export_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = {
                if (!ctx.has(Manifest.permission.READ_CALL_LOG)) {
                    Toast.makeText(ctx, R.string.export_no_permission, Toast.LENGTH_SHORT).show(); return@Button
                }
                scope.launch {
                    val file = withContext(Dispatchers.IO) {
                        runCatching {
                            val calls = Repository.recents(ctx)
                            val index = ContactIndex(Repository.contacts(ctx))
                            val csv = CallExport.toCsv(calls, { c -> c.name ?: index.find(c.number)?.name })
                            File(ctx.cacheDir, "exports").apply { mkdirs() }.let { File(it, "call-history.csv").apply { writeText(csv) } }
                        }.getOrNull()
                    }
                    if (file == null) Toast.makeText(ctx, R.string.export_failed, Toast.LENGTH_SHORT).show()
                    else {
                        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
                        val send = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }) { Text(stringResource(R.string.export_button)) }
        }
    }
}
