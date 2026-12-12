package com.mysoftwares.dialer.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.mysoftwares.dialer.BuildConfig
import com.mysoftwares.dialer.R
import com.mysoftwares.dialer.data.AppPrefs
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
