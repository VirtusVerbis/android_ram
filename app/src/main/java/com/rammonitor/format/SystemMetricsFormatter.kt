package com.rammonitor.format

import com.rammonitor.data.ram.RamSnapshot
import com.rammonitor.data.system.SystemMetricsSnapshot
import java.util.Locale
import kotlin.math.roundToInt

object SystemMetricsFormatter {

    fun formatTemp(celsius: Float?, useFahrenheit: Boolean): String {
        if (celsius == null) return "N/A"
        val value = if (useFahrenheit) celsius * 9f / 5f + 32f else celsius
        val unit = if (useFahrenheit) "°F" else "°C"
        return String.format(Locale.US, "%.0f%s", value, unit)
    }

    fun formatPercent(value: Float?): String {
        if (value == null) return "N/A"
        return String.format(Locale.US, "%.0f%%", value)
    }

    fun formatLoadAverage1Min(value: Float?): String {
        if (value == null) return "N/A"
        return String.format(Locale.US, "%.2f", value)
    }

    /** Lock screen / FGS: free RAM + battery temp; CPU % only when resolved. */
    fun formatFgsCompact(
        ram: RamSnapshot,
        system: SystemMetricsSnapshot?,
        useFahrenheit: Boolean,
    ): String {
        val free = RamFormatter.formatConsolidatedOverlay(ram)
        if (system == null) return "$free free"
        val batt = formatTempCompact(system.batteryTempC, useFahrenheit)
        val base = "$free free · Batt $batt"
        val cpu = system.cpuUtilizationPercent
        return if (cpu != null) {
            "$base · CPU ${formatPercentCompact(cpu)}"
        } else {
            base
        }
    }

    private fun formatTempCompact(celsius: Float?, useFahrenheit: Boolean): String {
        if (celsius == null) return "—"
        val value = if (useFahrenheit) celsius * 9f / 5f + 32f else celsius
        val unit = if (useFahrenheit) "°F" else "°C"
        return String.format(Locale.US, "%.0f%s", value, unit)
    }

    private fun formatPercentCompact(value: Float): String =
        String.format(Locale.US, "%.0f%%", value)

    fun widgetLineTemps(snapshot: SystemMetricsSnapshot, useFahrenheit: Boolean): String =
        "Batt ${formatTemp(snapshot.batteryTempC, useFahrenheit)} · " +
            "CPU ${formatTemp(snapshot.cpuTempC, useFahrenheit)} · " +
            "GPU ${formatTemp(snapshot.gpuTempC, useFahrenheit)}"

    /** Utilization and optional load line; null if nothing to show. */
    fun widgetLineUtil(snapshot: SystemMetricsSnapshot): String? {
        val parts = mutableListOf<String>()
        snapshot.cpuUtilizationPercent?.let { parts.add("CPU ${formatPercent(it)}") }
        snapshot.gpuUtilizationPercent?.let { parts.add("GPU ${formatPercent(it)}") }
        snapshot.loadAverage1Min?.let {
            parts.add("Load 1m ${formatLoadAverage1Min(it)}")
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(separator = " · ")
    }

    fun widgetCompact(snapshot: SystemMetricsSnapshot, useFahrenheit: Boolean): String {
        val parts = mutableListOf<String>()
        snapshot.batteryTempC?.roundToInt()?.let { t ->
            val unit = if (useFahrenheit) "F" else "C"
            parts.add("Batt $t°$unit")
        }
        snapshot.cpuUtilizationPercent?.roundToInt()?.let { parts.add("CPU $it%") }
        snapshot.loadAverage1Min?.let { parts.add("Load ${formatLoadAverage1Min(it)}") }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(separator = " · ") ?: "—"
    }
}