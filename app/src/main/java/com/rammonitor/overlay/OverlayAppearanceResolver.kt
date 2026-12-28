package com.rammonitor.overlay

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.util.TypedValue
import com.rammonitor.data.prefs.UserPrefs

data class ResolvedOverlayAppearance(
    val textSizeSp: Float,
    val textColorArgb: Int,
    val outlineEnabled: Boolean,
    val shadowColorArgb: Int,
    val shadowRadius: Float,
)

object OverlayAppearanceResolver {

    private const val BASE_TEXT_SP = 12f

    fun resolve(context: Context, prefs: UserPrefs): ResolvedOverlayAppearance {
        if (prefs.useSystemOverlayAppearance) {
            return resolveFromSystem(context)
        }
        return ResolvedOverlayAppearance(
            textSizeSp = prefs.fontSizeSp.toFloat(),
            textColorArgb = prefs.fontColorArgb,
            outlineEnabled = prefs.textOutlineEnabled,
            shadowColorArgb = contrastShadowFor(prefs.fontColorArgb),
            shadowRadius = if (prefs.textOutlineEnabled) 3f else 0f,
        )
    }

    private fun resolveFromSystem(context: Context): ResolvedOverlayAppearance {
        val configuration = context.resources.configuration
        val fontScale = configuration.fontScale.coerceIn(0.85f, 1.3f)
        val textSizeSp = (BASE_TEXT_SP * fontScale).coerceIn(8f, 24f)

        val textColor = resolveThemeColor(
            context,
            android.R.attr.textColorPrimary,
            fallback = if (configuration.isNightMode()) Color.WHITE else Color.BLACK,
        )

        val outlineEnabled = true
        val shadowColor = contrastShadowFor(textColor)

        return ResolvedOverlayAppearance(
            textSizeSp = textSizeSp,
            textColorArgb = textColor,
            outlineEnabled = outlineEnabled,
            shadowColorArgb = shadowColor,
            shadowRadius = 3f,
        )
    }

    private fun resolveThemeColor(context: Context, attr: Int, fallback: Int): Int {
        val typed = TypedValue()
        val theme = context.theme
        return if (theme.resolveAttribute(attr, typed, true)) {
            typed.data
        } else {
            fallback
        }
    }

    private fun contrastShadowFor(textColor: Int): Int {
        val luminance = Color.luminance(textColor)
        return if (luminance > 0.5f) {
            0xFF000000.toInt()
        } else {
            0xFFFFFFFF.toInt()
        }
    }

    private fun Configuration.isNightMode(): Boolean =
        (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
}