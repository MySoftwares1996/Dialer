package com.mysoftwares.dialer.recording

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.mysoftwares.dialer.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Foreground (microphone) service so recording keeps working if the user leaves the call screen. */
class RecordingService : Service() {
    private var recorder: MediaRecorder? = null
    private var pfd: ParcelFileDescriptor? = null
    private var uri: Uri? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Call recording", NotificationManager.IMPORTANCE_LOW))
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle("Recording call")
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, notification, type)

        val label = intent?.getStringExtra(EXTRA_LABEL).orEmpty().filter { it.isLetterOrDigit() || it == '+' }.take(24)
        if (!startRecording(label)) finish()
        return START_NOT_STICKY
    }

    private fun startRecording(label: String): Boolean {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, "Call_${stamp}_$label.m4a")
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/CallRecordings")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        return try {
            val target = contentResolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
                ?: return false
            uri = target
            val fd = contentResolver.openFileDescriptor(target, "w") ?: return false
            pfd = fd
            @Suppress("DEPRECATION")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(96_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(fd.fileDescriptor)
            r.prepare()
            r.start()
            recorder = r
            CallRecorder._isRecording.value = true
            true
        } catch (e: Exception) {
            Log.e(TAG, "Unable to start recording", e)
            Toast.makeText(this, "Couldn't start recording", Toast.LENGTH_SHORT).show()
            discard()
            false
        }
    }

    /** Stop, finalize the file and shut the service down. Safe to call more than once. */
    fun finish() {
        val saved = recorder != null
        recorder?.let {
            try { it.stop() } catch (e: RuntimeException) { discard(); }  // stop() throws if nothing was captured
            it.release()
        }
        recorder = null
        pfd?.close(); pfd = null
        uri?.let { u ->
            contentResolver.update(u, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
        }
        if (saved && uri != null) Toast.makeText(this, "Recording saved to Music/CallRecordings", Toast.LENGTH_SHORT).show()
        uri = null
        CallRecorder._isRecording.value = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun discard() {
        pfd?.close(); pfd = null
        uri?.let { runCatching { contentResolver.delete(it, null, null) } }
        uri = null
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        CallRecorder._isRecording.value = false
        super.onDestroy()
    }

    companion object {
        const val EXTRA_LABEL = "label"
        private const val CHANNEL = "recording"
        private const val NOTIF_ID = 7
        private const val TAG = "RecordingService"
        @Volatile var instance: RecordingService? = null
    }
}
