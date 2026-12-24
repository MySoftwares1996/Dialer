package com.mysoftwares.dialer.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.Visualizer
import androidx.core.content.ContextCompat
import com.mysoftwares.dialer.bridge.BridgeEvents
import com.mysoftwares.dialer.diag.AppLog
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A live loudness reading (0..1) for the call screen's voice bars, about 14 times a second.
 *
 * Android gives a third-party phone app no direct access to the other person's call audio, so this listens to
 * what the phone itself can hear: the microphone (your voice, and the other person too when the call is on
 * speaker) and, where the phone allows it, the output mix. The louder of the two drives the bars.
 */
object CallLevel {
    @Volatile private var thread: Thread? = null

    fun start(ctx: Context): Boolean {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        if (thread?.isAlive == true) return true
        val t = Thread({ run() }, "call-level")
        t.isDaemon = true
        thread = t
        t.start()
        return true
    }

    fun stop() {
        thread?.interrupt()
        thread = null
    }

    private fun run() {
        val rate = 16000
        val frame = rate / 14
        var rec: AudioRecord? = null
        var vis: Visualizer? = null
        try {
            rec = runCatching {
                val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min, frame * 4))
                    .also { if (it.state == AudioRecord.STATE_INITIALIZED) it.startRecording() else { it.release(); return@runCatching null } }
            }.getOrNull()
            vis = runCatching { Visualizer(0).also { it.captureSize = Visualizer.getCaptureSizeRange()[0]; it.enabled = true } }.getOrNull()
            if (rec == null && vis == null) AppLog.log("call", "Voice bars: no audio level available on this phone")
            val pcm = ShortArray(frame)
            val wave = ByteArray(vis?.captureSize ?: 0)
            var smooth = 0f
            while (!Thread.currentThread().isInterrupted) {
                var level = 0f
                if (rec != null) {
                    val n = rec.read(pcm, 0, frame)
                    if (n > 0) {
                        var sum = 0.0
                        for (i in 0 until n) sum += pcm[i] * pcm[i].toDouble()
                        level = gate(sqrt(sum / n).toFloat() / 32768f, 7f)
                    }
                } else Thread.sleep(70)
                if (vis != null && vis.getWaveForm(wave) == Visualizer.SUCCESS) {
                    var sum = 0.0
                    for (b in wave) { val s = (b.toInt() and 0xFF) - 128; sum += s * s }
                    level = max(level, gate(sqrt(sum / wave.size).toFloat() / 128f, 4f))
                }
                // Rise fast, fall slowly, like a level meter.
                smooth = if (level > smooth) level else smooth * 0.8f + level * 0.2f
                BridgeEvents.emit("callLevel", String.format(java.util.Locale.US, "%.3f", min(1f, smooth)))
            }
        } catch (_: InterruptedException) {
        } catch (e: Exception) {
            AppLog.log("call", "Voice bars stopped: ${e.message}")
        } finally {
            runCatching { rec?.stop() }
            runCatching { rec?.release() }
            runCatching { vis?.enabled = false }
            runCatching { vis?.release() }
        }
    }

    /** Ignores room noise, then scales speech to fill the bars. */
    private fun gate(rms: Float, gain: Float): Float = if (rms < 0.008f) 0f else min(1f, (rms - 0.008f) * gain)
}
