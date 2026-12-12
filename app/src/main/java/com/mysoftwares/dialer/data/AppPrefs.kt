package com.mysoftwares.dialer.data

import android.content.Context

/** Small typed wrapper over SharedPreferences for user settings. */
object AppPrefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun autoUpdate(ctx: Context) = p(ctx).getBoolean("auto_update", true)
    fun setAutoUpdate(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("auto_update", v).apply()

    fun updateOnMobile(ctx: Context) = p(ctx).getBoolean("update_mobile", false)
    fun setUpdateOnMobile(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("update_mobile", v).apply()

    /** When false the recording warning is shown only the first time. */
    fun askBeforeEveryRecording(ctx: Context) = p(ctx).getBoolean("ask_record", false)
    fun setAskBeforeEveryRecording(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("ask_record", v).apply()

    fun recordingConsentGiven(ctx: Context) = p(ctx).getBoolean("consent", false)
    fun setRecordingConsentGiven(ctx: Context) = p(ctx).edit().putBoolean("consent", true).apply()

    fun lastUpdateError(ctx: Context): String? = p(ctx).getString("update_error", null)
    fun setLastUpdateError(ctx: Context, msg: String?) = p(ctx).edit().putString("update_error", msg).apply()

    fun defaultSimId(ctx: Context): String? = p(ctx).getString("default_sim", null)
    fun setDefaultSimId(ctx: Context, id: String?) = p(ctx).edit().putString("default_sim", id).apply()

    /** Dial-pad feedback. */
    fun dialTones(ctx: Context) = p(ctx).getBoolean("dial_tones", true)
    fun setDialTones(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("dial_tones", v).apply()

    fun dialVibrate(ctx: Context) = p(ctx).getBoolean("dial_vibrate", true)
    fun setDialVibrate(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("dial_vibrate", v).apply()

    /** 0 = follow system, 1 = dark, 2 = light. */
    fun themeMode(ctx: Context) = p(ctx).getInt("theme_mode", 0)
    fun setThemeMode(ctx: Context, v: Int) = p(ctx).edit().putInt("theme_mode", v).apply()

    /** A release the user chose not to be notified about. */
    fun skippedVersion(ctx: Context): String? = p(ctx).getString("skipped_version", null)
    fun setSkippedVersion(ctx: Context, v: String?) = p(ctx).edit().putString("skipped_version", v).apply()
}
