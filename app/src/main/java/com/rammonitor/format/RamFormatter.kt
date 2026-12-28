package com.rammonitor.format

import com.rammonitor.data.ram.RamSnapshot
import kotlin.math.pow

object RamFormatter {

    fun formatBytes(bytes: Long, decimals: Int = 1): String {
        if (bytes < 0) return "—"
        val gb = bytes / 1024.0.pow(3.0)
        return if (gb >= 1.0) {
            "%.${decimals}f GB".format(gb)
        } else {
            val mb = bytes / 1024.0.pow(2.0)
            "%.${decimals}f MB".format(mb)
        }
    }

    fun formatConsolidatedOverlay(snapshot: RamSnapshot): String =
        formatBytes(snapshot.consolidatedFreeBytes, decimals = 1)
            .replace(" ", "")
            .let { compact ->
                if (compact.endsWith("GB")) compact.replace("GB", "G") else compact.replace("MB", "M")
            }

    fun formatConsolidatedFull(snapshot: RamSnapshot): String =
        "${formatBytes(snapshot.consolidatedFreeBytes)} free"

    fun formatNotification(snapshot: RamSnapshot): String =
        "Free ${formatBytes(snapshot.consolidatedFreeBytes)}"
}