package com.rammonitor.data.ram

class RamAggregator {

    fun aggregate(activity: ActivityMemoryInfo, extended: ExtendedMemoryRaw): RamSnapshot {
        val physicalTotal = activity.totalMem
        val physicalAvailableKb = extended.memAvailableKb
        val physicalAvailable = physicalAvailableKb?.times(1024)

        val extendedTotalKb = extended.swapTotalKb
        val extendedFreeKb = extended.swapFreeKb
        var extendedTotal = extendedTotalKb?.takeIf { it > 0 }?.times(1024)
        var extendedFree = extendedFreeKb?.times(1024)
        if (extendedTotal == null && extended.zramDisksizeBytes != null && extended.zramDisksizeBytes > 0) {
            extendedTotal = extended.zramDisksizeBytes
            val used = extended.zramMemUsedBytes ?: 0L
            extendedFree = (extended.zramDisksizeBytes - used).coerceAtLeast(0L)
        }

        val breakdownReliable = physicalAvailable != null &&
            extendedFree != null &&
            (extendedTotal != null && extendedTotal > 0)

        val consolidated = if (breakdownReliable) {
            physicalAvailable!! + extendedFree!!
        } else {
            activity.availMem
        }

        return RamSnapshot(
            consolidatedFreeBytes = consolidated,
            physicalTotalBytes = physicalTotal,
            physicalAvailableBytes = physicalAvailable,
            extendedTotalBytes = extendedTotal,
            extendedFreeBytes = extendedFree,
            breakdownReliable = breakdownReliable,
        )
    }
}