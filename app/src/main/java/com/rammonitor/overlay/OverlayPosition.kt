package com.rammonitor.overlay

import android.content.Context
import android.content.res.Configuration
import com.rammonitor.data.prefs.UserPrefs
import kotlin.math.max
import kotlin.math.min

data class OverlayLayoutSpec(
    val screenWidthPx: Int,
    val screenHeightPx: Int,
    val statusBarHeightPx: Int,
    val overlayWidthPx: Int,
    val overlayHeightPx: Int,
    val isLandscape: Boolean,
)

object OverlayPosition {

    fun offsetsFor(prefs: UserPrefs, isLandscape: Boolean): Pair<Int, Int> {
        return if (isLandscape && prefs.useLandscapeOffsets) {
            prefs.landscapeOffsetX to prefs.landscapeOffsetY
        } else {
            prefs.offsetX to prefs.offsetY
        }
    }

    fun computePosition(
        spec: OverlayLayoutSpec,
        offsetX: Int,
        offsetY: Int,
    ): Pair<Int, Int> {
        val baseX = (spec.screenWidthPx - spec.overlayWidthPx) / 2
        val baseY = max(0, (spec.statusBarHeightPx - spec.overlayHeightPx) / 2)
        var x = baseX + offsetX
        var y = baseY + offsetY
        val maxX = max(0, spec.screenWidthPx - spec.overlayWidthPx)
        val maxY = max(0, spec.screenHeightPx - spec.overlayHeightPx)
        x = x.coerceIn(0, maxX)
        y = y.coerceIn(0, maxY)
        return x to y
    }

    fun maxOffsetDelta(spec: OverlayLayoutSpec): Pair<Int, Int> {
        val maxX = spec.screenWidthPx / 2 + spec.overlayWidthPx
        val maxY = spec.statusBarHeightPx + spec.overlayHeightPx
        return maxX to maxY
    }

    fun statusBarHeightPx(context: Context): Int {
        val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else 0
    }

    fun isLandscape(context: Context): Boolean =
        context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
}