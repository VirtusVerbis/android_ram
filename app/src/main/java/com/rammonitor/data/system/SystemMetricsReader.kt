package com.rammonitor.data.system

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.CpuUsageInfo
import android.os.HardwarePropertiesManager
import com.rammonitor.data.ram.ProbeRow
import java.io.File
import java.util.Locale
import java.util.regex.Pattern

class SystemMetricsReader(private val context: Context) {

    fun resetCpuUtilSampling() {
        resetCpuUtilSamplingStatic()
    }

    fun primeCpuUtilizationSample() {
        readCpuUtilizationPercent()
        try {
            Thread.sleep(PROBE_CPU_DELTA_MS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        readCpuUtilizationPercent()
    }

    fun runColdDiagnostics(): SystemProbeDiagnostics {
        val rows = mutableListOf<ProbeRow>()
        val battTenths = readBatteryTenthsC()
        rows += probe("batteryTemp", "BatteryManager.EXTRA_TEMPERATURE (0.1°C)", battTenths?.toString())

        val zones = enumerateThermalZones()
        rows += probe("thermalZones", "/sys/class/thermal zone count", zones.size.takeIf { it > 0 }?.toString())
        zones.take(16).forEach { z ->
            rows += probe(
                "thermal_${z.zoneName}",
                "thermal/${z.zoneName} (${z.type})",
                z.tempRaw,
            )
        }

        val cpuTemp = readCpuTempC()
        rows += probe(
            "cpuTempPicked",
            "CPU temp (resolved)",
            cpuTemp?.let { String.format(Locale.US, "%.1f°C", it) },
        )

        val gpuTemp = readGpuTempC()
        rows += probe(
            "gpuTempPicked",
            "GPU temp (resolved)",
            gpuTemp?.let { String.format(Locale.US, "%.1f°C", it) },
        )

        rows += probe(
            "kgslTemp",
            "/sys/class/kgsl/kgsl-3d0/temp",
            readTextFile(File("/sys/class/kgsl/kgsl-3d0/temp"))?.trim(),
        )

        val statLine = readProcStatCpuLine()
        rows += probe("procStat", "/proc/stat aggregate cpu line", statLine?.take(48))

        rows += probe("hpmCpuUsages", "HardwarePropertiesManager.getCpuUsages()", formatHpmCpuUsagesRaw())

        primeCpuUtilizationSample()
        val cpuUtilProc = lastCpuUtilPercent
        rows += probe(
            "cpuUtilProc",
            "CPU utilization (Δ /proc/stat)",
            cpuUtilProc?.let { String.format(Locale.US, "%.1f", it) },
        )

        val cpuUtil = readCpuUtilizationPercent()
        rows += probe(
            "cpuUtil",
            "CPU utilization (resolved)",
            cpuUtil?.let { String.format(Locale.US, "%.1f", it) },
        )

        val loadAvg = readLoadAverage1Min()
        rows += probe(
            "loadavg",
            "/proc/loadavg (1m)",
            loadAvg?.let { String.format(Locale.US, "%.2f", it) },
        )
        rows += probe(
            "loadavgRaw",
            "/proc/loadavg line",
            readTextFile(File("/proc/loadavg"))?.trim(),
        )

        rows += probe(
            "kgslBusyPct",
            "kgsl gpu_busy_percentage",
            readTextFile(File("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage"))?.trim(),
        )
        rows += probe(
            "kgslGpubusy",
            "kgsl gpubusy",
            readTextFile(File("/sys/class/kgsl/kgsl-3d0/gpubusy"))?.trim(),
        )
        rows += probe(
            "kernelGpuBusy",
            "/sys/kernel/gpu/gpu_busy",
            readTextFile(File("/sys/kernel/gpu/gpu_busy"))?.trim(),
        )
        rows += probe(
            "maliUtil",
            "mali.0/utilization",
            readTextFile(File("/sys/devices/platform/mali.0/utilization"))?.trim(),
        )

        val gpuUtil = readGpuUtilizationPercent()
        rows += probe(
            "gpuUtilPicked",
            "GPU utilization (resolved)",
            gpuUtil?.let { String.format(Locale.US, "%.1f", it) },
        )

        val snapshot = SystemMetricsSnapshot(
            batteryTempC = battTenths?.div(10f),
            cpuTempC = cpuTemp,
            gpuTempC = gpuTemp,
            cpuUtilizationPercent = cpuUtil,
            gpuUtilizationPercent = gpuUtil,
            loadAverage1Min = loadAvg,
        )

        return SystemProbeDiagnostics(
            rows = rows,
            snapshot = snapshot,
            batteryTempReadable = battTenths != null,
            cpuTempReadable = cpuTemp != null,
            gpuTempReadable = gpuTemp != null,
            cpuUtilReadable = cpuUtil != null,
            gpuUtilReadable = gpuUtil != null,
        )
    }

    fun read(): SystemMetricsSnapshot =
        SystemMetricsSnapshot(
            batteryTempC = readBatteryTempC(),
            cpuTempC = readCpuTempC(),
            gpuTempC = readGpuTempC(),
            cpuUtilizationPercent = readCpuUtilizationPercent(),
            gpuUtilizationPercent = readGpuUtilizationPercent(),
            loadAverage1Min = readLoadAverage1Min(),
        )

    private fun readLoadAverage1Min(): Float? {
        val line = readTextFile(File("/proc/loadavg"))?.trim() ?: return null
        return line.split(Regex("\\s+")).firstOrNull()?.toFloatOrNull()
    }

    private fun readBatteryTempC(): Float? = readBatteryTenthsC()?.let { it / 10f }

    private fun readBatteryTenthsC(): Int? {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        @Suppress("DEPRECATION")
        val intent = context.registerReceiver(null, filter) ?: return null
        val tenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        if (tenths == Int.MIN_VALUE) return null
        return tenths
    }

    private fun enumerateThermalZones(): List<ThermalZoneProbe> {
        val root = File("/sys/class/thermal")
        return root.listFiles()?.sortedBy { it.name }?.mapNotNull { zone ->
            val type = readTextFile(File(zone, "type"))?.trim() ?: return@mapNotNull null
            val tempRaw = readTextFile(File(zone, "temp"))?.trim() ?: return@mapNotNull null
            ThermalZoneProbe(zone.name, type, tempRaw)
        } ?: emptyList()
    }

    private fun probe(id: String, label: String, raw: String?): ProbeRow =
        ProbeRow(id = id, label = label, value = raw?.takeIf { it.isNotBlank() } ?: "N/A")

    private fun readCpuTempC(): Float? =
        readThermalCelsius(
            typeContains = listOf("cpu", "soc", "tsens", "ap", "cluster", "little", "big", "pack"),
            typeExact = listOf("soc_thermal", "cpu-thermal", "cpu0-thermal"),
        )

    private fun readGpuTempC(): Float? =
        readThermalCelsius(
            typeContains = listOf("gpu", "gpll", "kgsl", "mali"),
            typeExact = listOf("gpuss-0-usr", "gpu-thermal"),
        ) ?: readLongFileAsMilliC("/sys/class/kgsl/kgsl-3d0/temp")?.let { it / 1000f }

    private fun readThermalCelsius(
        typeContains: List<String>,
        typeExact: List<String>,
    ): Float? {
        val root = File("/sys/class/thermal")
        val zones = root.listFiles()?.sortedBy { it.name } ?: return null
        var fallback: Float? = null
        for (zone in zones) {
            val type = readTextFile(File(zone, "type"))?.lowercase() ?: continue
            val temp = readTempFromZone(zone) ?: continue
            if (typeExact.any { type == it }) return temp
            if (typeContains.any { type.contains(it) }) {
                if (fallback == null) fallback = temp
            }
        }
        return fallback
    }

    private fun readTempFromZone(zone: File): Float? {
        val raw = readTextFile(File(zone, "temp"))?.trim()?.toLongOrNull() ?: return null
        return when {
            raw > 1000 -> raw / 1000f
            raw > 200 -> raw / 10f
            else -> raw.toFloat()
        }
    }

    private fun readCpuUtilizationPercent(): Float? {
        readCpuUtilFromProcStatDelta()?.let { pct ->
            lastCpuUtilPercent = pct
            return pct
        }
        readCpuUtilFromHardwareProperties()?.let { pct ->
            lastCpuUtilPercent = pct
            return pct
        }
        return lastCpuUtilPercent
    }

    private fun readCpuUtilFromProcStatDelta(): Float? {
        val sample = readProcStatJiffies() ?: return null
        val prev = lastCpuStat
        lastCpuStat = sample
        if (prev == null) return null
        val totalDelta = sample.total - prev.total
        val idleDelta = sample.idle - prev.idle
        if (totalDelta <= 0) return null
        val used = (totalDelta - idleDelta).toFloat() / totalDelta.toFloat() * 100f
        return used.coerceIn(0f, 100f)
    }

    private fun readProcStatJiffies(): CpuStatSample? {
        val lines = readProcStatHeadLines() ?: return null
        val aggLine = lines.firstOrNull { PROC_AGG_CPU.matcher(it.trim()).matches() }
        if (aggLine != null) {
            return parseProcStatCpuLine(aggLine)?.let { (total, idle) ->
                CpuStatSample(total = total, idle = idle)
            }
        }
        var totalSum = 0L
        var idleSum = 0L
        var any = false
        for (line in lines) {
            if (!PROC_PER_CPU.matcher(line.trim()).matches()) continue
            val parsed = parseProcStatCpuLine(line) ?: continue
            totalSum += parsed.first
            idleSum += parsed.second
            any = true
        }
        if (!any) return null
        return CpuStatSample(total = totalSum, idle = idleSum)
    }

    private fun parseProcStatCpuLine(line: String): Pair<Long, Long>? {
        val parts = line.trim().split(Regex("\\s+"))
        if (parts.size < 5) return null
        val numbers = parts.drop(1).mapNotNull { it.toLongOrNull() }
        if (numbers.size < 4) return null
        val idle = numbers[3] + numbers.getOrElse(4) { 0L }
        val total = numbers.sum()
        return total to idle
    }

    private fun readProcStatCpuLine(): String? =
        readProcStatHeadLines()?.firstOrNull { PROC_AGG_CPU.matcher(it.trim()).matches() }?.trim()

    private fun readProcStatHeadLines(): List<String>? = try {
        File("/proc/stat").bufferedReader().use { reader ->
            buildList {
                while (size < 32) {
                    val line = reader.readLine() ?: break
                    add(line)
                }
            }.takeIf { it.isNotEmpty() }
        }
    } catch (_: Exception) {
        readTextFile(File("/proc/stat"))?.lines()?.take(32)?.takeIf { it.isNotEmpty() }
    }

    private fun readCpuUtilFromHardwareProperties(): Float? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return null
        return try {
            val hpm = context.getSystemService(HardwarePropertiesManager::class.java) ?: return null
            val infos = hpm.getCpuUsages()
            if (infos.isEmpty()) return null

            val prev = lastHpmCpuSamples
            val next = arrayOfNulls<HpmCpuSample>(infos.size)
            var activeDeltaSum = 0L
            var totalDeltaSum = 0L
            for (i in infos.indices) {
                val current = infos[i] ?: continue
                next[i] = HpmCpuSample(current.active, current.total)
                val previous = prev?.getOrNull(i) ?: continue
                val activeDelta = current.active - previous.active
                val totalDelta = current.total - previous.total
                if (totalDelta <= 0) continue
                activeDeltaSum += activeDelta
                totalDeltaSum += totalDelta
            }
            lastHpmCpuSamples = next

            if (prev == null || totalDeltaSum <= 0) return lastCpuUtilPercent
            val pct = (activeDeltaSum.toFloat() / totalDeltaSum.toFloat() * 100f).coerceIn(0f, 100f)
            lastCpuUtilPercent = pct
            pct
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun formatHpmCpuUsagesRaw(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return null
        return try {
            val hpm = context.getSystemService(HardwarePropertiesManager::class.java) ?: return null
            val infos = hpm.getCpuUsages()
            if (infos.isEmpty()) return "[]"
            infos.mapIndexed { index, info ->
                formatCpuUsageInfoProbe(index, info)
            }.joinToString(separator = "; ")
        } catch (e: SecurityException) {
            "SecurityException"
        } catch (e: Exception) {
            e.javaClass.simpleName
        }
    }

    private fun formatCpuUsageInfoProbe(index: Int, info: CpuUsageInfo?): String =
        if (info == null) {
            "c$index=null"
        } else {
            String.format(
                Locale.US,
                "c%d:active=%d,total=%d",
                index,
                info.active,
                info.total,
            )
        }

    private fun readGpuUtilizationPercent(): Float? {
        readTextFile(File("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage"))?.trim()?.toFloatOrNull()
            ?.let { return it.coerceIn(0f, 100f) }
        readTextFile(File("/sys/class/kgsl/kgsl-3d0/gpubusy"))?.trim()?.let { busy ->
            val parts = busy.split(Regex("\\s+"))
            if (parts.size >= 2) {
                val b = parts[0].toLongOrNull() ?: return@let
                val t = parts[1].toLongOrNull() ?: return@let
                if (t > 0) return (b.toFloat() / t.toFloat() * 100f).coerceIn(0f, 100f)
            }
        }
        readTextFile(File("/sys/kernel/gpu/gpu_busy"))?.trim()?.toFloatOrNull()
            ?.let { return it.coerceIn(0f, 100f) }
        readTextFile(File("/sys/devices/platform/mali.0/utilization"))?.trim()?.toFloatOrNull()
            ?.let { return it.coerceIn(0f, 100f) }
        return null
    }

    private fun readLongFileAsMilliC(path: String): Long? =
        readTextFile(File(path))?.trim()?.toLongOrNull()

    private fun readTextFile(file: File): String? = try {
        // /proc and sysfs often report canRead() == false while read() still works.
        file.readText()
    } catch (_: Exception) {
        null
    }

    private data class CpuStatSample(val total: Long, val idle: Long)

    private data class HpmCpuSample(val active: Long, val total: Long)

    private data class ThermalZoneProbe(
        val zoneName: String,
        val type: String,
        val tempRaw: String,
    )

    companion object {
        private const val PROBE_CPU_DELTA_MS = 300L

        private val PROC_AGG_CPU = Pattern.compile("cpu\\s+\\d+.*")
        private val PROC_PER_CPU = Pattern.compile("cpu\\d+\\s+\\d+.*")

        @Volatile
        private var lastCpuStat: CpuStatSample? = null

        @Volatile
        private var lastCpuUtilPercent: Float? = null

        @Volatile
        private var lastHpmCpuSamples: Array<HpmCpuSample?>? = null

        fun resetCpuUtilSamplingStatic() {
            lastCpuStat = null
            lastCpuUtilPercent = null
            lastHpmCpuSamples = null
        }
    }
}