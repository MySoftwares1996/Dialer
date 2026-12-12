package com.mysoftwares.dialer.ui

import android.app.role.RoleManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.mysoftwares.dialer.R

fun isDefaultDialer(ctx: Context): Boolean =
    runCatching { ctx.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_DIALER) }.getOrDefault(false)

/**
 * Some actions (blocking numbers, editing the call log) only work for the default phone app.
 * Call the returned function with the action to run: if Dialer is not the default yet it explains why,
 * offers "Make default", and runs the action once the user accepts.
 */
@Composable
fun rememberNeedsDefaultDialer(): (action: () -> Unit) -> Unit {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var show by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val action = pending
        pending = null
        show = false
        if (action != null && isDefaultDialer(ctx)) action()
    }
    if (show) {
        AlertDialog(
            onDismissRequest = { show = false; pending = null },
            title = { Text(stringResource(R.string.default_phone_app)) },
            text = { Text(stringResource(R.string.block_needs_default)) },
            confirmButton = {
                TextButton(onClick = {
                    val rm = ctx.getSystemService(RoleManager::class.java)
                    if (rm.isRoleAvailable(RoleManager.ROLE_DIALER)) launcher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER))
                    else { show = false; pending = null }
                }) { Text(stringResource(R.string.make_default)) }
            },
            dismissButton = { TextButton(onClick = { show = false; pending = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    return { action ->
        if (isDefaultDialer(ctx)) action() else { pending = action; show = true }
    }
}
