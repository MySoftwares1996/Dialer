package com.mysoftwares.dialer.call

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.telecom.Call
import androidx.core.app.NotificationCompat
import com.mysoftwares.dialer.DialUtils
import com.mysoftwares.dialer.R

object CallNotifier {
    private const val CH_INCOMING = "incoming_call"
    private const val CH_ONGOING = "ongoing_call"
    private const val ID = 1

    /** True while the call screen is on show: the ringing notification then stays quiet instead of popping a banner over it. */
    @Volatile var screenShowing = false

    const val ACTION_ANSWER = "com.mysoftwares.dialer.ANSWER"
    const val ACTION_HANGUP = "com.mysoftwares.dialer.HANGUP"
    const val ACTION_SPEAKER = "com.mysoftwares.dialer.SPEAKER"
    const val ACTION_MUTE = "com.mysoftwares.dialer.MUTE"

    fun update(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val ui = CallManager.ui.value
        CallOverlay.update(ctx)
        CallAnnouncer.update(ctx, ui)
        if (ui == null) { nm.cancel(ID); return }

        // Telecom plays the ringtone itself, so the incoming channel must be silent.
        nm.createNotificationChannel(
            NotificationChannel(CH_INCOMING, ctx.getString(R.string.incoming_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null); enableVibration(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ONGOING, ctx.getString(R.string.ongoing_channel), NotificationManager.IMPORTANCE_LOW)
        )

        val title = ui.name ?: DialUtils.format(ui.number).ifBlank { ctx.getString(R.string.private_number) }
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, InCallActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val ringing = ui.state == Call.STATE_RINGING
        val loud = ringing && !screenShowing && !CallOverlay.incomingShown
        fun builder() = NotificationCompat.Builder(ctx, if (loud) CH_INCOMING else CH_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(title)
            .setContentText(ctx.getString(if (ringing) R.string.incoming_call else R.string.ongoing_call))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setContentIntent(open)
            .setPriority(if (loud) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
        val hangup = action(ctx, ACTION_HANGUP, 1)
        val answerIntent = PendingIntent.getActivity(
            ctx, 2,
            Intent(ctx, InCallActivity::class.java)
                .putExtra(InCallActivity.EXTRA_ANSWER, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun fill(b: NotificationCompat.Builder, styled: Boolean): NotificationCompat.Builder {
          if (styled) {
            // Android's own call notification: the green call chip in the status bar and proper Answer / Decline / Hang up buttons.
            val person = androidx.core.app.Person.Builder().setName(title).setImportant(true).build()
            b.setStyle(
                if (ringing) NotificationCompat.CallStyle.forIncomingCall(person, hangup, answerIntent)
                else NotificationCompat.CallStyle.forOngoingCall(person, hangup),
            )
          }
          if (ringing) {
            if (loud) b.setFullScreenIntent(open, true)
            if (!styled) {
                b.addAction(0, ctx.getString(R.string.decline), hangup)
                b.addAction(0, ctx.getString(R.string.answer), answerIntent)
            }
          } else {
            // Live timer once connected.
            if (ui.state == Call.STATE_ACTIVE && ui.connectTimeMs > 0) {
                b.setUsesChronometer(true).setWhen(ui.connectTimeMs).setShowWhen(true)
            }
            if (!styled) b.addAction(0, ctx.getString(R.string.hang_up), hangup)
            b.addAction(0, ctx.getString(R.string.speaker), action(ctx, ACTION_SPEAKER, 3))
            b.addAction(0, ctx.getString(R.string.mute), action(ctx, ACTION_MUTE, 4))
          }
          return b
        }
        // The call-style notification needs Android to accept it (a call in progress, or a full-screen intent); if it
        // refuses, post the plain one so the call is never left without a notification.
        val styled = runCatching { nm.notify(ID, fill(builder(), true).build()) }
        if (styled.isFailure) {
            com.mysoftwares.dialer.diag.AppLog.log("call", "call-style notification refused, using the plain one: ${styled.exceptionOrNull()?.message}")
            runCatching { nm.notify(ID, fill(builder(), false).build()) } // POST_NOTIFICATIONS may be denied
        }
    }

    private fun action(ctx: Context, action: String, req: Int) = PendingIntent.getBroadcast(
        ctx, req,
        Intent(ctx, CallActionReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
