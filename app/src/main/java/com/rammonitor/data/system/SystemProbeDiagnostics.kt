package com.rammonitor.data.system

import com.rammonitor.data.ram.ProbeRow

data class SystemProbeDiagnostics(
    val rows: List<ProbeRow>,
    val snapshot: SystemMetricsSnapshot,
    val batteryTempReadable: Boolean,
    val cpuTempReadable: Boolean,
    val gpuTempReadable: Boolean,
    val cpuUtilReadable: Boolean,
    val gpuUtilReadable: Boolean,
)