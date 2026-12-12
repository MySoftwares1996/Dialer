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
}
