package com.mysoftwares.dialer.call

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.telecom.Call
import android.telecom.CallAudioState
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Chronometer
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.mysoftwares.dialer.DialUtils
import com.mysoftwares.dialer.R
import com.mysoftwares.dialer.data.CallPrefs

/**
 * Floating call UI drawn over other apps (needs "Display over other apps"):
 *  - the call pill: a small dark pill with the name and timer during a call; tap to return, hold to expand into
 *    Mute / Speaker / Keypad / End; drag to move it.
 *  - the incoming pop-up: a compact card with Answer, Decline and quick replies instead of taking over the screen.
 * All of it runs on the main thread (it is driven from CallNotifier.update).
 */
object CallOverlay {
    private val handler = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var signature = ""
    private var expanded = false
    private var posY = -1
    private var sigLogged = ""

    /** True while the incoming pop-up is on screen, so the notification stays quiet and the call screen isn't also opened. */
    @Volatile var incomingShown = false

    fun allowed(ctx: Context) = Settings.canDrawOverlays(ctx)

    private fun locked(ctx: Context) = ctx.getSystemService(KeyguardManager::class.java).isKeyguardLocked
    private fun interactive(ctx: Context) = ctx.getSystemService(PowerManager::class.java).isInteractive

    fun popupWanted(ctx: Context) =
        CallExtrasLogic.popupWanted(CallPrefs.popup(ctx), allowed(ctx), CallNotifier.screenShowing, locked(ctx), interactive(ctx))

    private fun pillWanted(ctx: Context) =
        CallExtrasLogic.pillWanted(CallPrefs.pill(ctx), allowed(ctx), CallNotifier.screenShowing, locked(ctx), interactive(ctx))

    fun update(ctx: Context) {
        val ui = CallManager.ui.value
        val kind = when {
            ui == null -> 0
            ui.state == Call.STATE_RINGING -> if (popupWanted(ctx)) 3 else 0
            ui.state == Call.STATE_DISCONNECTED || ui.state == Call.STATE_DISCONNECTING -> 0
            else -> if (pillWanted(ctx)) (if (expanded) 2 else 1) else 0
        }
        if (ui != null && sigLogged != "${ui.state}|$kind") {
            sigLogged = "${ui.state}|$kind"
            com.mysoftwares.dialer.diag.AppLog.log("overlay", "state=${ui.state} kind=$kind allowed=${allowed(ctx)} locked=${locked(ctx)} interactive=${interactive(ctx)} showing=${CallNotifier.screenShowing}")
        }
        if (kind == 0 || ui == null) {
            expanded = false
            remove(ctx)
            return
        }
        val audio = CallManager.audio.value
        val sig = "$kind|${ui.state}|${ui.name}|${ui.number}|${ui.connectTimeMs}|${audio?.isMuted}|${audio?.route}"
        if (sig == signature && view != null) return
        remove(ctx)
        val v = runCatching { build(ctx, kind, ui, audio) }.getOrNull() ?: return
        val shown = runCatching {
            ctx.getSystemService(WindowManager::class.java).addView(v, params(ctx, kind))
        }.isSuccess
        com.mysoftwares.dialer.diag.AppLog.log("overlay", "addView kind=$kind ok=$shown")
        if (shown) {
            view = v
            signature = sig
            incomingShown = kind == 3
        } else {
            com.mysoftwares.dialer.diag.AppLog.log("call", "could not draw the call overlay")
        }
    }

    private fun remove(ctx: Context) {
        view?.let { v -> runCatching { ctx.getSystemService(WindowManager::class.java).removeViewImmediate(v) } }
        view = null
        signature = ""
        incomingShown = false
    }

    private fun dp(ctx: Context, v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()

    private fun params(ctx: Context, kind: Int): WindowManager.LayoutParams {
        val dm = ctx.resources.displayMetrics
        val wide = kind != 1
        val p = WindowManager.LayoutParams(
            if (wide) dm.widthPixels - dp(ctx, 28) else WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        p.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        val statusBar = ctx.resources.getIdentifier("status_bar_height", "dimen", "android").let { if (it > 0) ctx.resources.getDimensionPixelSize(it) else dp(ctx, 24) }
        p.y = if (kind == 1 && posY >= 0) posY else statusBar + dp(ctx, 6)
        return p
    }

    private fun bg(ctx: Context, radiusDp: Int, color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(ctx, radiusDp).toFloat()
    }

    private fun text(ctx: Context, s: String, sp: Float, color: Int = Color.WHITE, bold: Boolean = false) = TextView(ctx).apply {
        text = s
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun title(ctx: Context, ui: CallUi) = ui.name ?: DialUtils.format(ui.number).ifBlank { ctx.getString(R.string.private_number) }

    private fun openCall(ctx: Context) {
        runCatching {
            ctx.startActivity(
                Intent(ctx, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
    }

    private fun timer(ctx: Context, ui: CallUi, sp: Float): View =
        if (ui.state == Call.STATE_ACTIVE && ui.connectTimeMs > 0) {
            Chronometer(ctx).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
                typeface = Typeface.DEFAULT_BOLD
                base = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - ui.connectTimeMs).coerceAtLeast(0)
                start()
            }
        } else text(ctx, if (ui.state == Call.STATE_HOLDING) "On hold" else "Calling…", sp, Color.WHITE, true)

    private fun button(ctx: Context, label: String, fill: Int, textColor: Int, onClick: () -> Unit) = text(ctx, label, 14f, textColor, true).apply {
        gravity = Gravity.CENTER
        background = bg(ctx, 24, fill)
        setPadding(dp(ctx, 8), dp(ctx, 12), dp(ctx, 8), dp(ctx, 12))
        setOnClickListener { onClick() }
    }

    private fun build(ctx: Context, kind: Int, ui: CallUi, audio: CallAudioState?): View = when (kind) {
        1 -> pill(ctx, ui)
        2 -> card(ctx, ui, audio, incoming = false)
        else -> card(ctx, ui, audio, incoming = true)
    }

    private fun pill(ctx: Context, ui: CallUi): View {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg(ctx, 22, 0xF20B0B12.toInt())
            setPadding(dp(ctx, 14), dp(ctx, 9), dp(ctx, 16), dp(ctx, 9))
            elevation = dp(ctx, 6).toFloat()
        }
        row.addView(View(ctx).apply { background = bg(ctx, 5, 0xFF34C759.toInt()) }, LinearLayout.LayoutParams(dp(ctx, 9), dp(ctx, 9)).apply { rightMargin = dp(ctx, 8) })
        row.addView(text(ctx, title(ctx, ui), 13f, Color.WHITE, true).apply { maxWidth = dp(ctx, 130) })
        row.addView(View(ctx), LinearLayout.LayoutParams(dp(ctx, 8), 1))
        row.addView(timer(ctx, ui, 13f))
        dragAndTap(ctx, row, onTap = { openCall(ctx) }, onHold = { expanded = true; update(ctx) }, movable = true)
        return row
    }

    private fun card(ctx: Context, ui: CallUi, audio: CallAudioState?, incoming: Boolean): View {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = bg(ctx, 28, 0xF50B0B12.toInt())
            setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 16), dp(ctx, 14))
            elevation = dp(ctx, 8).toFloat()
        }
        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val initial = title(ctx, ui).firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"
        head.addView(
            text(ctx, initial, 18f, 0xFF06220F.toInt(), true).apply { gravity = Gravity.CENTER; background = bg(ctx, 22, 0xFF5AE6A0.toInt()) },
            LinearLayout.LayoutParams(dp(ctx, 44), dp(ctx, 44)).apply { rightMargin = dp(ctx, 12) },
        )
        val names = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        names.addView(text(ctx, title(ctx, ui), 17f, Color.WHITE, true))
        if (incoming) names.addView(text(ctx, ctx.getString(R.string.incoming_call), 13f, 0xFFB4B8C8.toInt()))
        else names.addView(timer(ctx, ui, 13f))
        head.addView(names, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (!incoming) head.addView(text(ctx, "Hide", 13f, 0xFFB4B8C8.toInt(), true).apply {
            setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 4), dp(ctx, 8))
            setOnClickListener { expanded = false; update(ctx) }
        })
        head.setOnClickListener { openCall(ctx) }
        col.addView(head)

        val gap = dp(ctx, 8)
        val buttons = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        fun add(b: View) = buttons.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = gap / 2; rightMargin = gap / 2 })
        if (incoming) {
            add(button(ctx, ctx.getString(R.string.decline), 0xFFFF3B30.toInt(), Color.WHITE) { CallManager.hangUp() })
            add(button(ctx, ctx.getString(R.string.answer), 0xFF34C759.toInt(), Color.WHITE) { CallManager.answer() })
        } else {
            val muted = audio?.isMuted == true
            val speaker = audio?.route == CallAudioState.ROUTE_SPEAKER
            add(button(ctx, ctx.getString(R.string.mute), if (muted) Color.WHITE else 0x33FFFFFF, if (muted) Color.BLACK else Color.WHITE) { CallManager.setMuted(!muted) })
            add(button(ctx, ctx.getString(R.string.speaker), if (speaker) Color.WHITE else 0x33FFFFFF, if (speaker) Color.BLACK else Color.WHITE) {
                CallManager.setRoute(if (speaker) CallAudioState.ROUTE_EARPIECE else CallAudioState.ROUTE_SPEAKER)
            })
            add(button(ctx, "Keypad", 0x33FFFFFF, Color.WHITE) { openCall(ctx) })
            add(button(ctx, "End", 0xFFFF3B30.toInt(), Color.WHITE) { CallManager.hangUp() })
        }
        col.addView(buttons, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(ctx, 14) })

        if (incoming) {
            val chips = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            CallPrefs.quickReplies(ctx).forEach { reply ->
                chips.addView(
                    text(ctx, reply, 13f).apply {
                        background = bg(ctx, 16, 0x26FFFFFF)
                        setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
                        maxWidth = dp(ctx, 220)
                        setOnClickListener { CallManager.rejectWithMessage(ctx, reply) }
                    },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(ctx, 8) },
                )
            }
            col.addView(
                HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false; addView(chips) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(ctx, 12) },
            )
        }
        return col
    }

    /** Tap, long-press and drag on one view (the pill). Dragging moves the window up and down; the pill stays centred. */
    private fun dragAndTap(ctx: Context, v: View, onTap: () -> Unit, onHold: () -> Unit, movable: Boolean) {
        val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        var downY = 0f
        var startY = 0
        var moved = false
        var held = false
        val hold = Runnable { held = true; onHold() }
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = e.rawY
                    startY = (view?.layoutParams as? WindowManager.LayoutParams)?.y ?: 0
                    moved = false
                    held = false
                    handler.postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = e.rawY - downY
                    if (movable && (moved || kotlin.math.abs(dy) > slop)) {
                        moved = true
                        handler.removeCallbacks(hold)
                        val lp = view?.layoutParams as? WindowManager.LayoutParams
                        if (lp != null) {
                            lp.y = (startY + dy.toInt()).coerceIn(0, ctx.resources.displayMetrics.heightPixels - dp(ctx, 80))
                            posY = lp.y
                            runCatching { ctx.getSystemService(WindowManager::class.java).updateViewLayout(view, lp) }
                        }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(hold)
                    if (!moved && !held) onTap()
                }
                MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(hold)
            }
            true
        }
    }
}
