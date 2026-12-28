package com.rammonitor.overlay

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import com.rammonitor.data.prefs.UserPrefs

data class ResolvedOverlayAppearance(
    val textSizeSp: Float,
    val textColorArgb: Int,
    val semiTransparentBackground: Boolean,
    val backgroundColorArgb: Int,
)

object OverlayAppearanceResolver {

    private const val BASE_TEXT_SP = 12f

    /** Light text for widget surface (always on semi-transparent dark background). */
    const val WIDGET_ON_DARK_SURFACE_COLOR = 0xFFFFFFFF.toInt()

    /** Dark mode overlay plate — black, ~90% opaque. Works with any typical font color. */
    private const val PLATE_DARK_MODE = 0xE6000000.toInt()

    /** Light mode overlay plate — light grey, ~85% opaque; independent of font color. */
    private const val PLATE_LIGHT_MODE = 0xD9E8E8E8.toInt()

    fun resolve(context: Context, prefs: UserPrefs): ResolvedOverlayAppearance {
        val appContext = context.applicationContext
        val textSizeSp: Float
        val textColor: Int
        if (prefs.useSystemOverlayAppearance) {
            val configuration = appContext.resources.configuration
            val fontScale = configuration.fontScale.coerceIn(0.85f, 1.3f)
            textSizeSp = (BASE_TEXT_SP * fontScale).coerceIn(8f, 24f)
            textColor = systemStatusBarTextColor(appContext)
        } else {
            textSizeSp = prefs.fontSizeSp.toFloat()
            textColor = prefs.fontColorArgb
        }
        val plateOn = prefs.overlaySemiTransparentBackground
        return ResolvedOverlayAppearance(
            textSizeSp = textSizeSp,
            textColorArgb = textColor,
            semiTransparentBackground = plateOn,
            backgroundColorArgb = if (plateOn) {
                overlayPlateForUiMode(appContext)
            } else {
                Color.TRANSPARENT
            },
        )
    }

    fun systemStatusBarTextColor(context: Context): Int {
        val night = context.resources.configuration.isNightMode()
        return if (night) Color.WHITE else Color.BLACK
    }

    /**
     * Plate follows **system light/dark**, not font color.
     * Dark UI → black plate; light UI → light grey plate.
     */
    fun overlayPlateForUiMode(context: Context): Int {
        return if (context.resources.configuration.isNightMode()) {
            PLATE_DARK_MODE
        } else {
            PLATE_LIGHT_MODE
        }
    }

    private fun Configuration.isNightMode(): Boolean =
        (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
}