package com.rammonitor.data.ram

data class RamSnapshot(
    val consolidatedFreeBytes: Long,
    val physicalTotalBytes: Long,
    val physicalAvailableBytes: Long?,
    val extendedTotalBytes: Long?,
    val extendedFreeBytes: Long?,
    val breakdownReliable: Boolean,
    val timestampMillis: Long = System.currentTimeMillis(),
)

data class ProbeRow(
    val id: String,
    val label: String,
    val value: String,
)

data class ProbeDiagnostics(
    val rows: List<ProbeRow>,
    val meminfoReadable: Boolean,
    val swapsReadable: Boolean,
    val zramDisksizeReadable: Boolean,
    val zramMemUsedReadable: Boolean,
    val ztePropReadable: Boolean,
)