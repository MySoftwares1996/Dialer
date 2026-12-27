package com.mysoftwares.dialer.call

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import com.mysoftwares.dialer.data.CallPrefs

/** True when audio would go to headphones, a headset, hearing aids or a Bluetooth device instead of the phone's speaker. */
object Headphones {
    fun connected(ctx: Context): Boolean = runCatching {
        ctx.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { CallExtrasLogic.isHeadsetType(it.type) }
    }.getOrDefault(false)
}

/** Says who is calling while the phone rings (Settings → Calls → Announce callers). */
object CallAnnouncer {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null
    private var announced = false

    fun update(ctx: Context, ui: CallUi?) {
        val ringing = ui != null && ui.state == android.telecom.Call.STATE_RINGING
        if (!ringing) {
            if (announced || tts != null) stop()
            return
        }
        if (announced) return
        if (!CallExtrasLogic.shouldAnnounce(CallPrefs.announceMode(ctx), Headphones.connected(ctx))) return
        announced = true
        speak(ctx.applicationContext, CallExtrasLogic.announceText(ui!!.name, ui.number))
    }

    private fun speak(ctx: Context, text: String) {
        val t = tts
        if (t != null && ready) {
            t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "caller")
            return
        }
        pending = text
        if (t != null) return
        tts = TextToSpeech(ctx) { status ->
            if (status == TextToSpeech.SUCCESS && tts != null) {
                ready = true
                tts?.setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                )
                pending?.let { tts?.speak(it, TextToSpeech.QUEUE_FLUSH, null, "caller") }
                pending = null
            }
        }
    }

    private fun stop() {
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        ready = false
        pending = null
        announced = false
    }
}
