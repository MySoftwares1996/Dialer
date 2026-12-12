package com.mysoftwares.dialer.update

import android.content.pm.PackageInstaller

/** Human-readable reasons for PackageInstaller failure codes. */
object InstallFailure {
    fun message(status: Int, raw: String?): String = when (status) {
        PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough storage. Free up some space and try again."
        PackageInstaller.STATUS_FAILURE_CONFLICT ->
            "The update conflicts with the installed app (it may have been signed with a different key)."
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "This update isn't compatible with your device."
        PackageInstaller.STATUS_FAILURE_INVALID -> "The downloaded update file is invalid."
        PackageInstaller.STATUS_FAILURE_ABORTED -> "Update cancelled."
        PackageInstaller.STATUS_FAILURE_BLOCKED -> "The update was blocked by your device settings."
        else -> raw?.takeIf { it.isNotBlank() } ?: "Update failed (code $status)."
    }
}
