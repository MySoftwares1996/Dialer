package com.mysoftwares.dialer.ui

import android.graphics.Color
import com.facebook.react.uimanager.PixelUtil
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.ViewGroupManager
import com.facebook.react.uimanager.annotations.ReactProp

/** `<GlassBlurView>`: a view whose children sit on a real blur of what is behind it. */
class GlassBlurManager : ViewGroupManager<GlassBlurView>() {
    override fun getName() = NAME

    override fun createViewInstance(reactContext: ThemedReactContext) = GlassBlurView(reactContext)

    @ReactProp(name = "blurRadius", defaultFloat = 20f)
    fun setBlurRadius(view: GlassBlurView, radius: Float) = view.setBlur(radius)

    @ReactProp(name = "overlayColor", customType = "Color", defaultInt = Color.TRANSPARENT)
    fun setOverlayColor(view: GlassBlurView, color: Int) = view.setTint(color)

    @ReactProp(name = "borderRadius", defaultFloat = 0f)
    override fun setBorderRadius(view: GlassBlurView, radius: Float) = view.setCornerRadius(PixelUtil.toPixelFromDIP(radius))

    // A background colour would be painted over the blur, so it is only used when there is no blur.
    override fun setBackgroundColor(view: GlassBlurView, backgroundColor: Int) = view.setBase(backgroundColor)

    companion object {
        const val NAME = "GlassBlurView"
    }
}
