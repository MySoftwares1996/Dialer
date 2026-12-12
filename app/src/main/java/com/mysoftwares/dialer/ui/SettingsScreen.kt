package com.mysoftwares.dialer.ui

import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mysoftwares.dialer.BuildConfig

@Composable
fun SettingsScreen(modifier: Modifier, vm: UpdateViewModel = viewModel()) {
    val ctx = LocalContext.current
    val roleManager = remember { ctx.getSystemService(RoleManager::class.java) }
    var isDefault by remember { mutableStateOf(roleManager.isRoleHeld(RoleManager.ROLE_DIALER)) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
    }
    val state by vm.state.collectAsStateWithLifecycle()

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Default phone app", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (isDefault) "Dialer is your default phone app."
                    else "Set Dialer as default to handle incoming and outgoing calls.",
                )
                if (!isDefault && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                    Button(onClick = { roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)) }) {
                        Text("Make default")
                    }
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("App updates", style = MaterialTheme.typography.titleMedium)
                Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                when (val s = state) {
                    UpdateState.Idle -> Text("Updates are delivered over the air from GitHub Releases.")
                    UpdateState.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    UpdateState.UpToDate -> Text("You're on the latest version.")
                    is UpdateState.Available -> {
                        Text("Version ${s.info.version} is available", style = MaterialTheme.typography.titleSmall)
                        if (s.info.notes.isNotBlank()) Text(s.info.notes, style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {
                            if (!ctx.packageManager.canRequestPackageInstalls()) {
                                // One-time grant: "Install unknown apps" for this app.
                                ctx.startActivity(
                                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                                )
                            } else vm.install(s.info)
                        }) { Text("Download & install") }
                    }
                    is UpdateState.Downloading -> {
                        Text("Downloading… ${(s.progress * 100).toInt()}%")
                        LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
                    }
                    UpdateState.Installing -> Text("Installing… follow the system prompt.")
                    is UpdateState.Error -> Text(s.message, color = MaterialTheme.colorScheme.error)
                }
                val busy = state is UpdateState.Checking || state is UpdateState.Downloading || state == UpdateState.Installing
                OutlinedButton(onClick = vm::check, enabled = !busy) { Text("Check for updates") }
            }
        }
    }
}
