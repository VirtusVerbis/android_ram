package com.rammonitor.widget

import android.content.Context
import com.rammonitor.data.prefs.UserPrefs
import com.rammonitor.overlay.OverlayAppearanceResolver

object WidgetAppearance {

    fun textColor(context: Context, prefs: UserPrefs): Int {
        if (prefs.useCustomWidgetColor) {
            return prefs.widgetFontColorArgb
        }
        return if (prefs.useSystemOverlayAppearance) {
            // Widget chrome is always a dark semi-transparent plate — not status-bar colors.
            OverlayAppearanceResolver.WIDGET_ON_DARK_SURFACE_COLOR
        } else {
            prefs.fontColorArgb
        }
    }
}