package com.rammonitor.data.ram

import com.rammonitor.data.prefs.UserPrefs
import java.io.File

data class ExtendedMemoryRaw(
    val memTotalKb: Long?,
    val memAvailableKb: Long?,
    val swapTotalKb: Long?,
    val swapFreeKb: Long?,
    val swapsSummary: String?,
    val zramDisksizeBytes: Long?,
    val zramMemUsedBytes: Long?,
    val zteWbSizeProp: String?,
)

class ExtendedRamReader {

    fun readWarm(prefs: UserPrefs, forceAll: Boolean = false): ExtendedMemoryRaw {
        val tryMeminfo = forceAll || prefs.probeMeminfoReadable != false
        val trySwaps = forceAll || prefs.probeSwapsReadable != false
        val tryZramDisk = forceAll || prefs.probeZramDisksizeReadable != false
        val tryZramMem = forceAll || prefs.probeZramMemUsedReadable != false
        val tryZte = forceAll || prefs.probeZtePropReadable != false

        val meminfo = if (tryMeminfo) parseMeminfo() else MeminfoParse(null, null, null, null)
        val swaps = if (trySwaps) readTextFile("/proc/swaps") else null
        val zramDisk = if (tryZramDisk) readLongFile("/sys/block/zram0/disksize") else null
        val zramMem = if (tryZramMem) {
            readLongFile("/sys/block/zram0/mem_used_total")
                ?: readLongFile("/sys/block/zram0/mm_stat")?.let { null }
        } else null
        val zte = if (tryZte) readSystemProperty("persist.zte.mindsync.zram.wb_size") else null

        return ExtendedMemoryRaw(
            memTotalKb = meminfo.memTotalKb,
            memAvailableKb = meminfo.memAvailableKb,
            swapTotalKb = meminfo.swapTotalKb,
            swapFreeKb = meminfo.swapFreeKb,
            swapsSummary = swaps?.lineSequence()?.take(4)?.joinToString(" | "),
            zramDisksizeBytes = zramDisk,
            zramMemUsedBytes = zramMem,
            zteWbSizeProp = zte,
        )
    }

    fun runColdDiagnostics(activity: ActivityMemoryInfo): ProbeDiagnostics {
        val meminfoText = readTextFile("/proc/meminfo")
        val meminfo = parseMeminfo(meminfoText)
        val swaps = readTextFile("/proc/swaps")
        val zramDisk = readLongFile("/sys/block/zram0/disksize")
        val zramMem = readLongFile("/sys/block/zram0/mem_used_total")
        val zte = readSystemProperty("persist.zte.mindsync.zram.wb_size")

        val meminfoOk = meminfo.memAvailableKb != null
        val swapsOk = swaps != null
        val zramDiskOk = zramDisk != null
        val zramMemOk = zramMem != null
        val zteOk = zte != null

        val rows = listOf(
            probe("availMem", "ActivityManager.availMem", activity.availMem.toString()),
            probe("totalMem", "ActivityManager.totalMem", activity.totalMem.toString()),
            probe("MemAvailable", "MemAvailable (kB)", meminfo.memAvailableKb?.toString()),
            probe("SwapTotal", "SwapTotal (kB)", meminfo.swapTotalKb?.toString()),
            probe("SwapFree", "SwapFree (kB)", meminfo.swapFreeKb?.toString()),
            probe("swapsSummary", "/proc/swaps", swaps?.lineSequence()?.drop(1)?.firstOrNull()),
            probe("zramDisksize", "zram0/disksize", zramDisk?.toString()),
            probe("zramMemUsed", "zram0/mem_used_total", zramMem?.toString()),
            probe("zteWbSize", "persist.zte.mindsync.zram.wb_size", zte),
        )

        return ProbeDiagnostics(
            rows = rows,
            meminfoReadable = meminfoOk,
            swapsReadable = swapsOk,
            zramDisksizeReadable = zramDiskOk,
            zramMemUsedReadable = zramMemOk,
            ztePropReadable = zteOk,
        )
    }

    private fun probe(id: String, label: String, raw: String?): ProbeRow =
        ProbeRow(id = id, label = label, value = raw?.takeIf { it.isNotBlank() } ?: "N/A")

    private data class MeminfoParse(
        val memTotalKb: Long?,
        val memAvailableKb: Long?,
        val swapTotalKb: Long?,
        val swapFreeKb: Long?,
    )

    private fun parseMeminfo(): MeminfoParse = parseMeminfo(readTextFile("/proc/meminfo"))

    private fun parseMeminfo(text: String?): MeminfoParse {
        if (text.isNullOrBlank()) return MeminfoParse(null, null, null, null)
        fun longFor(key: String): Long? =
            text.lineSequence()
                .firstOrNull { it.startsWith(key) }
                ?.substringAfter(':')
                ?.trim()
                ?.substringBefore(' ')
                ?.toLongOrNull()
        return MeminfoParse(
            memTotalKb = longFor("MemTotal"),
            memAvailableKb = longFor("MemAvailable"),
            swapTotalKb = longFor("SwapTotal"),
            swapFreeKb = longFor("SwapFree"),
        )
    }

    private fun readTextFile(path: String): String? = try {
        File(path).takeIf { it.canRead() }?.readText()
    } catch (_: Exception) {
        null
    }

    private fun readLongFile(path: String): Long? = try {
        File(path).takeIf { it.canRead() }?.readText()?.trim()?.toLongOrNull()
    } catch (_: Exception) {
        null
    }

    private fun readSystemProperty(name: String): String? = try {
        val process = Runtime.getRuntime().exec(arrayOf("getprop", name))
        process.inputStream.bufferedReader().readText().trim().ifBlank { null }
    } catch (_: Exception) {
        null
    }
}