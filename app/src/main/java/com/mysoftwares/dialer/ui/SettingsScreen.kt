package com.mysoftwares.dialer.ui

import com.mysoftwares.dialer.R
import androidx.compose.ui.res.stringResource
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mysoftwares.dialer.BuildConfig
import com.mysoftwares.dialer.data.AppPrefs
import com.mysoftwares.dialer.data.Sims
import com.mysoftwares.dialer.recording.RecordingService
import com.mysoftwares.dialer.update.ReleaseNotes
import com.mysoftwares.dialer.update.UpdateScheduler
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(modifier: Modifier, onOpenBlocked: () -> Unit, vm: UpdateViewModel = viewModel()) {
    val ctx = LocalContext.current
    val roleManager = remember { ctx.getSystemService(RoleManager::class.java) }
    var isDefault by remember { mutableStateOf(roleManager.isRoleHeld(RoleManager.ROLE_DIALER)) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val sims = remember { Sims.list(ctx) }
    var defaultSim by remember { mutableStateOf(AppPrefs.defaultSimId(ctx)) }
    var autoUpdate by remember { mutableStateOf(AppPrefs.autoUpdate(ctx)) }
    var onMobile by remember { mutableStateOf(AppPrefs.updateOnMobile(ctx)) }
    var askEvery by remember { mutableStateOf(AppPrefs.askBeforeEveryRecording(ctx)) }
    var recordingsVersion by remember { mutableIntStateOf(0) }
    var deleteTarget by remember { mutableStateOf<File?>(null) }
    val lastError = remember(state) { AppPrefs.lastUpdateError(ctx) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.default_phone_app), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (isDefault) "Dialer is your default phone app."
                    else "Set Dialer as default to handle incoming and outgoing calls.",
                )
                if (!isDefault && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                    Button(onClick = { roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)) }) {
                        Text(stringResource(R.string.make_default))
                    }
                }
            }
        }

        Card(Modifier.fillMaxWidth().clickable(onClick = onOpenBlocked)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Block, null)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.open_blocked_numbers), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            }
        }

        if (sims.size >= 2) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.default_sim_for_calls), style = MaterialTheme.typography.titleMedium)
                    SimRow("Ask every time", defaultSim == null || sims.none { it.id == defaultSim }) {
                        defaultSim = null; AppPrefs.setDefaultSimId(ctx, null)
                    }
                    sims.forEachIndexed { i, sim ->
                        SimRow("SIM ${i + 1} · ${sim.label} ${Sims.mask(sim.number)}", defaultSim == sim.id) {
                            defaultSim = sim.id; AppPrefs.setDefaultSimId(ctx, sim.id)
                        }
                    }
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.app_updates), style = MaterialTheme.typography.titleMedium)
                Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                when (val s = state) {
                    UpdateState.Idle -> {
                        if (lastError != null) {
                            Text("Update failed: $lastError", color = MaterialTheme.colorScheme.error)
                            Button(onClick = vm::check) { Text(stringResource(R.string.retry)) }
                        } else Text(stringResource(R.string.updates_are_delivered_over_the_air_f))
                    }
                    UpdateState.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    UpdateState.UpToDate -> Text(stringResource(R.string.you_re_on_the_latest_version))
                    is UpdateState.Available -> {
                        Text(stringResource(R.string.version_available, s.info.version), style = MaterialTheme.typography.titleSmall)
                        val notes = remember(s.info) { ReleaseNotes.clean(s.info.notes) }
                        if (notes.isNotBlank()) {
                            Text(stringResource(R.string.whats_new), style = MaterialTheme.typography.labelLarge)
                            Text(notes, style = MaterialTheme.typography.bodySmall)
                        }
                        Button(onClick = {
                            if (!ctx.packageManager.canRequestPackageInstalls()) {
                                // One-time grant: "Install unknown apps" for this app.
                                ctx.startActivity(
                                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                                )
                            } else vm.install(s.info)
                        }) { Text(stringResource(R.string.download_install)) }
                        TextButton(onClick = { vm.skip(s.info) }) { Text(stringResource(R.string.skip_this_version)) }
                    }
                    is UpdateState.Downloading -> {
                        Text("Downloading… ${(s.progress * 100).toInt()}%")
                        LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                    }
                    UpdateState.Installing -> Text(stringResource(R.string.installing_follow_the_system_prompt))
                    is UpdateState.Error -> {
                        Text(s.message, color = MaterialTheme.colorScheme.error)
                        Button(onClick = vm::retry) { Text(stringResource(R.string.retry)) }
                    }
                }
                val busy = state is UpdateState.Checking || state is UpdateState.Downloading || state == UpdateState.Installing
                OutlinedButton(onClick = vm::check, enabled = !busy) { Text(stringResource(R.string.check_for_updates)) }

                SwitchRow("Check for updates automatically", autoUpdate) {
                    autoUpdate = it; AppPrefs.setAutoUpdate(ctx, it); UpdateScheduler.schedule(ctx)
                }
                SwitchRow("Also use mobile data", onMobile, enabled = autoUpdate) {
                    onMobile = it; AppPrefs.setUpdateOnMobile(ctx, it); UpdateScheduler.schedule(ctx)
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.call_recordings), style = MaterialTheme.typography.titleMedium)
                Text(
                    "Saved privately inside Dialer, so other apps can't read them.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SwitchRow("Ask before every recording", askEvery) { askEvery = it; AppPrefs.setAskBeforeEveryRecording(ctx, it) }
                val files = remember(recordingsVersion) {
                    RecordingService.dir(ctx).listFiles { f -> f.extension == "m4a" }?.sortedByDescending { it.lastModified() }.orEmpty()
                }
                if (files.isEmpty()) Text(stringResource(R.string.no_recordings_yet), color = MaterialTheme.colorScheme.onSurfaceVariant)
                val fmt = remember { SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()) }
                files.forEach { f ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(fmt.format(Date(f.lastModified())))
                            Text("%.1f MB".format(f.length() / 1_048_576.0), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { openRecording(ctx, f, share = false) }) { Icon(Icons.Filled.PlayArrow, "Play") }
                        IconButton(onClick = { openRecording(ctx, f, share = true) }) { Icon(Icons.Filled.Share, "Share") }
                        IconButton(onClick = { deleteTarget = f }) { Icon(Icons.Filled.Delete, "Delete") }
                    }
                }
            }
        }

        StorageExportCard(recordingsVersion) { recordingsVersion++ }
        CallsCard()
        AppearanceCard()
        DiagnosticsCard()
        AboutCard()
    }

    deleteTarget?.let { f ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.delete_recording)) },
            text = { Text(stringResource(R.string.this_can_t_be_undone)) },
            confirmButton = { TextButton(onClick = { f.delete(); deleteTarget = null; recordingsVersion++ }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
internal fun SimRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
    }
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

private fun openRecording(ctx: android.content.Context, file: File, share: Boolean) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
    val intent = if (share) {
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("audio/mp4").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            null,
        )
    } else {
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, "audio/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "No app available to play this recording", Toast.LENGTH_SHORT).show()
    }
}
