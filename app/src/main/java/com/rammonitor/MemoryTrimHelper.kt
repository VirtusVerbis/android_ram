package com.rammonitor

import android.content.ComponentCallbacks2

/**
 * Central hook for releasing optional in-process caches when the system or the
 * monitor service asks for a lighter footprint. Does not clear user prefs or holders.
 */
object MemoryTrimHelper {

    private val clearUiDiagnosticsListeners = mutableListOf<() -> Unit>()

    fun registerClearUiDiagnosticsListener(listener: () -> Unit) {
        clearUiDiagnosticsListeners.add(listener)
    }

    fun unregisterClearUiDiagnosticsListener(listener: () -> Unit) {
        clearUiDiagnosticsListeners.remove(listener)
    }

    fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            notifyClearUiDiagnostics()
        }
    }

    fun trimWhenScreenOff() {
        notifyClearUiDiagnostics()
    }

    private fun notifyClearUiDiagnostics() {
        val copy = clearUiDiagnosticsListeners.toList()
        copy.forEach { it.invoke() }
    }
}