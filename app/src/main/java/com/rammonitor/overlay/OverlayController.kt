package com.rammonitor.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import com.rammonitor.data.prefs.UserPrefs
import com.rammonitor.format.RamFormatter
import com.rammonitor.data.ram.RamSnapshot

class OverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var textView: TextView? = null
    private var lastText: String = ""
    private var lastParams: WindowManager.LayoutParams? = null

    fun showOrUpdate(prefs: UserPrefs, snapshot: RamSnapshot) {
        if (!prefs.overlayEnabled) {
            hide()
            return
        }
        if (!android.provider.Settings.canDrawOverlays(context)) {
            hide()
            return
        }

        val text = RamFormatter.formatConsolidatedOverlay(snapshot)
        val tv = textView ?: createView(prefs).also {
            textView = it
            val params = buildParams(prefs, it, text)
            lastParams = params
            windowManager.addView(it, params)
        }

        applyAppearance(tv, prefs, text)
        updateLayout(prefs, tv, text)
    }

    /** Recreate the window — helps after keyguard dismiss when the system dropped the overlay surface. */
    fun reattach(prefs: UserPrefs, snapshot: RamSnapshot) {
        hide()
        showOrUpdate(prefs, snapshot)
    }

    fun updateAppearanceOnly(prefs: UserPrefs) {
        val tv = textView ?: return
        applyAppearance(tv, prefs, lastText.ifBlank { "—" })
        updateLayout(prefs, tv, lastText.ifBlank { "—" })
    }

    fun hide() {
        val tv = textView ?: return
        try {
            windowManager.removeView(tv)
        } catch (_: Exception) {
        }
        textView = null
        lastParams = null
    }

    private fun createView(prefs: UserPrefs): TextView =
        TextView(context).apply {
            applyAppearance(this, prefs, "…")
        }

    private fun applyAppearance(tv: TextView, prefs: UserPrefs, text: String) {
        lastText = text
        tv.text = text
        val appearance = OverlayAppearanceResolver.resolve(context, prefs)
        tv.textSize = appearance.textSizeSp
        tv.setTextColor(appearance.textColorArgb)
        tv.setShadowLayer(0f, 0f, 0f, 0)
        val density = context.resources.displayMetrics.density
        val padH = (6 * density).toInt()
        val padV = (2 * density).toInt()
        if (appearance.semiTransparentBackground) {
            val bg = GradientDrawable().apply {
                cornerRadius = 6f * density
                setColor(appearance.backgroundColorArgb)
            }
            tv.background = bg
            tv.setPadding(padH, padV, padH, padV)
        } else {
            tv.background = null
            tv.setPadding((4 * density).toInt(), 0, (4 * density).toInt(), 0)
        }
    }

    private fun updateLayout(prefs: UserPrefs, tv: TextView, text: String) {
        tv.text = text
        tv.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED),
            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED),
        )
        val spec = layoutSpec(tv.measuredWidth, tv.measuredHeight)
        val (ox, oy) = OverlayPosition.offsetsFor(prefs, spec.isLandscape)
        val (x, y) = OverlayPosition.computePosition(spec, ox, oy)
        val params = lastParams ?: buildParams(prefs, tv, text)
        params.x = x
        params.y = y
        applyOverlayLayoutFlags(params)
        if (textView != null) {
            windowManager.updateViewLayout(tv, params)
        }
        lastParams = params
    }

    private fun layoutSpec(overlayW: Int, overlayH: Int): OverlayLayoutSpec {
        val metrics = context.resources.displayMetrics
        val isLandscape = OverlayPosition.isLandscape(context)
        return OverlayLayoutSpec(
            screenWidthPx = metrics.widthPixels,
            screenHeightPx = metrics.heightPixels,
            statusBarHeightPx = OverlayPosition.statusBarHeightPx(context),
            overlayWidthPx = overlayW,
            overlayHeightPx = overlayH,
            isLandscape = isLandscape,
        )
    }

    private fun buildParams(prefs: UserPrefs, tv: TextView, text: String): WindowManager.LayoutParams {
        tv.text = text
        tv.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED),
            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED),
        )
        val spec = layoutSpec(tv.measuredWidth, tv.measuredHeight)
        val (ox, oy) = OverlayPosition.offsetsFor(prefs, spec.isLandscape)
        val (x, y) = OverlayPosition.computePosition(spec, ox, oy)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            0,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
            applyOverlayLayoutFlags(this)
        }
    }

    private fun applyOverlayLayoutFlags(params: WindowManager.LayoutParams) {
        params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
    }
}