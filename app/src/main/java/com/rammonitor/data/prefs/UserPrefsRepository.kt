package com.rammonitor.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_prefs")

data class UserPrefs(
    val monitorEnabled: Boolean = false,
    val pollIntervalSeconds: Int = 10,
    val overlayEnabled: Boolean = true,
    val offsetX: Int = 0,
    val offsetY: Int = 0,
    val landscapeOffsetX: Int = 0,
    val landscapeOffsetY: Int = 0,
    val useLandscapeOffsets: Boolean = false,
    val useSystemOverlayAppearance: Boolean = true,
    val fontSizeSp: Int = 12,
    val fontColorArgb: Int = 0xFFFFFFFF.toInt(),
    val overlaySemiTransparentBackground: Boolean = true,
    val useCustomWidgetColor: Boolean = false,
    val widgetFontColorArgb: Int = 0xFFFFFFFF.toInt(),
    val startOnBoot: Boolean = false,
    val useFahrenheitForTemps: Boolean = false,
    val probeMeminfoReadable: Boolean? = null,
    val probeSwapsReadable: Boolean? = null,
    val probeZramDisksizeReadable: Boolean? = null,
    val probeZramMemUsedReadable: Boolean? = null,
    val probeZtePropReadable: Boolean? = null,
)

class UserPrefsRepository(private val context: Context) {

    val prefsFlow: Flow<UserPrefs> = context.dataStore.data.map { p ->
        UserPrefs(
            monitorEnabled = p[Keys.MONITOR_ENABLED] ?: false,
            pollIntervalSeconds = (p[Keys.POLL_INTERVAL_SEC] ?: 10).coerceIn(1, 60),
            overlayEnabled = p[Keys.OVERLAY_ENABLED] ?: true,
            offsetX = p[Keys.OFFSET_X] ?: 0,
            offsetY = p[Keys.OFFSET_Y] ?: 0,
            landscapeOffsetX = p[Keys.LANDSCAPE_OFFSET_X] ?: 0,
            landscapeOffsetY = p[Keys.LANDSCAPE_OFFSET_Y] ?: 0,
            useLandscapeOffsets = p[Keys.USE_LANDSCAPE_OFFSETS] ?: false,
            useSystemOverlayAppearance = p[Keys.USE_SYSTEM_OVERLAY_APPEARANCE] ?: true,
            fontSizeSp = (p[Keys.FONT_SIZE_SP] ?: 12).coerceIn(8, 24),
            fontColorArgb = p[Keys.FONT_COLOR] ?: 0xFFFFFFFF.toInt(),
            overlaySemiTransparentBackground = p[Keys.OVERLAY_SEMI_TRANSPARENT_BG]
                ?: p[Keys.TEXT_OUTLINE]
                ?: true,
            useCustomWidgetColor = p[Keys.USE_CUSTOM_WIDGET_COLOR] ?: false,
            widgetFontColorArgb = p[Keys.WIDGET_FONT_COLOR] ?: 0xFFFFFFFF.toInt(),
            startOnBoot = p[Keys.START_ON_BOOT] ?: false,
            useFahrenheitForTemps = p[Keys.USE_FAHRENHEIT_TEMPS] ?: false,
            probeMeminfoReadable = p[Keys.PROBE_MEMINFO],
            probeSwapsReadable = p[Keys.PROBE_SWAPS],
            probeZramDisksizeReadable = p[Keys.PROBE_ZRAM_DISK],
            probeZramMemUsedReadable = p[Keys.PROBE_ZRAM_MEM],
            probeZtePropReadable = p[Keys.PROBE_ZTE_PROP],
        )
    }

    suspend fun update(block: (UserPrefs) -> UserPrefs) {
        val next = block(prefsFlow.first())
        context.dataStore.edit { p ->
            p[Keys.MONITOR_ENABLED] = next.monitorEnabled
            p[Keys.POLL_INTERVAL_SEC] = next.pollIntervalSeconds
            p[Keys.OVERLAY_ENABLED] = next.overlayEnabled
            p[Keys.OFFSET_X] = next.offsetX
            p[Keys.OFFSET_Y] = next.offsetY
            p[Keys.LANDSCAPE_OFFSET_X] = next.landscapeOffsetX
            p[Keys.LANDSCAPE_OFFSET_Y] = next.landscapeOffsetY
            p[Keys.USE_LANDSCAPE_OFFSETS] = next.useLandscapeOffsets
            p[Keys.USE_SYSTEM_OVERLAY_APPEARANCE] = next.useSystemOverlayAppearance
            p[Keys.FONT_SIZE_SP] = next.fontSizeSp
            p[Keys.FONT_COLOR] = next.fontColorArgb
            p[Keys.OVERLAY_SEMI_TRANSPARENT_BG] = next.overlaySemiTransparentBackground
            p[Keys.USE_CUSTOM_WIDGET_COLOR] = next.useCustomWidgetColor
            p[Keys.WIDGET_FONT_COLOR] = next.widgetFontColorArgb
            p[Keys.START_ON_BOOT] = next.startOnBoot
            p[Keys.USE_FAHRENHEIT_TEMPS] = next.useFahrenheitForTemps
        }
    }

    suspend fun setMonitorEnabled(enabled: Boolean) = update { it.copy(monitorEnabled = enabled) }

    suspend fun setProbeCache(
        meminfo: Boolean?,
        swaps: Boolean?,
        zramDisk: Boolean?,
        zramMem: Boolean?,
        zteProp: Boolean?,
    ) {
        context.dataStore.edit { p ->
            fun setProbe(key: Preferences.Key<Boolean>, readable: Boolean?) {
                if (readable == null) return
                p[key] = readable
            }
            setProbe(Keys.PROBE_MEMINFO, meminfo)
            setProbe(Keys.PROBE_SWAPS, swaps)
            setProbe(Keys.PROBE_ZRAM_DISK, zramDisk)
            setProbe(Keys.PROBE_ZRAM_MEM, zramMem)
            setProbe(Keys.PROBE_ZTE_PROP, zteProp)
        }
    }

    suspend fun getSnapshot(): UserPrefs = prefsFlow.first()

    private object Keys {
        val MONITOR_ENABLED = booleanPreferencesKey("monitor_enabled")
        val POLL_INTERVAL_SEC = intPreferencesKey("poll_interval_sec")
        val OVERLAY_ENABLED = booleanPreferencesKey("overlay_enabled")
        val OFFSET_X = intPreferencesKey("offset_x")
        val OFFSET_Y = intPreferencesKey("offset_y")
        val LANDSCAPE_OFFSET_X = intPreferencesKey("landscape_offset_x")
        val LANDSCAPE_OFFSET_Y = intPreferencesKey("landscape_offset_y")
        val USE_LANDSCAPE_OFFSETS = booleanPreferencesKey("use_landscape_offsets")
        val USE_SYSTEM_OVERLAY_APPEARANCE = booleanPreferencesKey("use_system_overlay_appearance")
        val FONT_SIZE_SP = intPreferencesKey("font_size_sp")
        val FONT_COLOR = intPreferencesKey("font_color_argb")
        val TEXT_OUTLINE = booleanPreferencesKey("text_outline")
        val OVERLAY_SEMI_TRANSPARENT_BG = booleanPreferencesKey("overlay_semi_transparent_bg")
        val USE_CUSTOM_WIDGET_COLOR = booleanPreferencesKey("use_custom_widget_color")
        val WIDGET_FONT_COLOR = intPreferencesKey("widget_font_color_argb")
        val START_ON_BOOT = booleanPreferencesKey("start_on_boot")
        val USE_FAHRENHEIT_TEMPS = booleanPreferencesKey("use_fahrenheit_temps")
        val PROBE_MEMINFO = booleanPreferencesKey("probe_meminfo_readable")
        val PROBE_SWAPS = booleanPreferencesKey("probe_swaps_readable")
        val PROBE_ZRAM_DISK = booleanPreferencesKey("probe_zram_disksize_readable")
        val PROBE_ZRAM_MEM = booleanPreferencesKey("probe_zram_mem_readable")
        val PROBE_ZTE_PROP = booleanPreferencesKey("probe_zte_prop_readable")
    }
}