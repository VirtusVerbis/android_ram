package com.rammonitor.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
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
    val textOutlineEnabled: Boolean = true,
    val startOnBoot: Boolean = false,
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
            textOutlineEnabled = p[Keys.TEXT_OUTLINE] ?: true,
            startOnBoot = p[Keys.START_ON_BOOT] ?: false,
            probeMeminfoReadable = probeFlag(p, Keys.PROBE_MEMINFO, Keys.PROBE_MEMINFO_FAIL),
            probeSwapsReadable = probeFlag(p, Keys.PROBE_SWAPS, Keys.PROBE_SWAPS_FAIL),
            probeZramDisksizeReadable = probeFlag(p, Keys.PROBE_ZRAM_DISK, Keys.PROBE_ZRAM_DISK_FAIL),
            probeZramMemUsedReadable = probeFlag(p, Keys.PROBE_ZRAM_MEM, Keys.PROBE_ZRAM_MEM_FAIL),
            probeZtePropReadable = probeFlag(p, Keys.PROBE_ZTE_PROP, Keys.PROBE_ZTE_PROP_FAIL),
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
            p[Keys.TEXT_OUTLINE] = next.textOutlineEnabled
            p[Keys.START_ON_BOOT] = next.startOnBoot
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
            fun setSuccess(okKey: Preferences.Key<Long>, failKey: Preferences.Key<Long>, ok: Boolean?) {
                if (ok == null) return
                if (ok) {
                    p[okKey] = 1L
                    p.remove(failKey)
                } else {
                    p[failKey] = 1L
                    p.remove(okKey)
                }
            }
            setSuccess(Keys.PROBE_MEMINFO, Keys.PROBE_MEMINFO_FAIL, meminfo)
            setSuccess(Keys.PROBE_SWAPS, Keys.PROBE_SWAPS_FAIL, swaps)
            setSuccess(Keys.PROBE_ZRAM_DISK, Keys.PROBE_ZRAM_DISK_FAIL, zramDisk)
            setSuccess(Keys.PROBE_ZRAM_MEM, Keys.PROBE_ZRAM_MEM_FAIL, zramMem)
            setSuccess(Keys.PROBE_ZTE_PROP, Keys.PROBE_ZTE_PROP_FAIL, zteProp)
        }
    }

    suspend fun getSnapshot(): UserPrefs = prefsFlow.first()

    private fun probeFlag(
        p: Preferences,
        okKey: Preferences.Key<Long>,
        failKey: Preferences.Key<Long>,
    ): Boolean? = when {
        p[okKey] == 1L -> true
        p[failKey] == 1L -> false
        else -> null
    }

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
        val START_ON_BOOT = booleanPreferencesKey("start_on_boot")
        val PROBE_MEMINFO = longPreferencesKey("probe_meminfo_ok")
        val PROBE_MEMINFO_FAIL = longPreferencesKey("probe_meminfo_fail")
        val PROBE_SWAPS = longPreferencesKey("probe_swaps_ok")
        val PROBE_SWAPS_FAIL = longPreferencesKey("probe_swaps_fail")
        val PROBE_ZRAM_DISK = longPreferencesKey("probe_zram_disk_ok")
        val PROBE_ZRAM_DISK_FAIL = longPreferencesKey("probe_zram_disk_fail")
        val PROBE_ZRAM_MEM = longPreferencesKey("probe_zram_mem_ok")
        val PROBE_ZRAM_MEM_FAIL = longPreferencesKey("probe_zram_mem_fail")
        val PROBE_ZTE_PROP = longPreferencesKey("probe_zte_prop_ok")
        val PROBE_ZTE_PROP_FAIL = longPreferencesKey("probe_zte_prop_fail")
    }
}