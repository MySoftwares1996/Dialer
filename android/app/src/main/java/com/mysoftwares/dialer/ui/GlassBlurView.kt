package com.mysoftwares.dialer.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.Outline
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import com.facebook.react.bridge.ReactContext
import eightbitlab.com.blurview.BlurView
import java.lang.ref.WeakReference
import kotlin.math.max
import kotlin.math.min

/**
 * Real background blur for the glass surfaces.
 *
 * The React children live inside this view, so they are drawn on top of the blur and are never captured
 * into it (BlurView skips itself and its children while it reads the screen), and they stay touchable.
 * What gets blurred is chosen each time the view is attached, from the window it is really in: its own
 * activity's content, or, inside an overlay window (a Modal), the content of the activity that owns that
 * window. Nothing is read at creation time, so a view made while another activity is in front, or while no
 * activity is resumed, cannot blur the wrong screen or crash; it shows a tinted fill until it is attached.
 */
@SuppressLint("ViewConstructor")
class GlassBlurView(context: Context) : BlurView(context) {
    private var radiusPx = 0f
    private var blurRadius = 20f
    private var overlay = Color.TRANSPARENT
    private var fallback = Color.TRANSPARENT
    private var target: WeakReference<ViewGroup>? = null
    private var live = false

    init {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val r = min(radiusPx, min(view.width, view.height) / 2f)
                outline.setRoundRect(0, 0, view.width, view.height, max(0f, r))
            }
        }
        showFallback()
    }

    fun setCornerRadius(px: Float) {
        if (px == radiusPx) return
        radiusPx = px
        invalidateOutline()
    }

    fun setBlur(radius: Float) {
        blurRadius = radius.coerceIn(1f, 25f)
        if (live) setBlurRadius(blurRadius)
    }

    fun setTint(color: Int) {
        overlay = color
        if (live) setOverlayColor(color) else showFallback()
    }

    /** A colour asked for as the view's background goes under the blur's tint only when there is no blur. */
    fun setBase(color: Int) {
        fallback = color
        if (!live) showFallback()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val root = runCatching { blurRoot() }.getOrNull()
        if (root == null) {
            live = false
            showFallback()
            return
        }
        if (target?.get() !== root || !live) {
            target = WeakReference(root)
            setupWith(root).setFrameClearDrawable(root.rootView?.background)
        }
        live = true
        background = null
        setBlurRadius(blurRadius)
        setOverlayColor(overlay)
        setBlurAutoUpdate(true)
        setBlurEnabled(true)
    }

    // React Native places the children itself; the frame layout must not move or re-measure them.
    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {}

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))
    }

    private fun showFallback() {
        val base = if (Color.alpha(fallback) > 0) fallback else overlay
        // Without blur the tint alone would look like a hole, so it is made close to solid.
        val a = max(Color.alpha(base), 0xE6)
        setBackgroundColor(Color.argb(a, Color.red(base), Color.green(base), Color.blue(base)))
    }

    private fun blurRoot(): ViewGroup? {
        val window = rootView as? ViewGroup ?: return null
        val params = window.layoutParams as? WindowManager.LayoutParams
        if (params == null || params.type == WindowManager.LayoutParams.TYPE_BASE_APPLICATION) {
            return window.findViewById(android.R.id.content) ?: window
        }
        // An overlay window: blur the activity it belongs to.
        val owner = activityOf(window.context) ?: (context as? ReactContext)?.currentActivity ?: return null
        if (owner.isFinishing || owner.isDestroyed) return null
        return owner.window?.decorView?.findViewById(android.R.id.content)
    }

    private fun activityOf(start: Context?): Activity? {
        var c = start
        var guard = 0
        while (c is ContextWrapper && guard++ < 20) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }
}
