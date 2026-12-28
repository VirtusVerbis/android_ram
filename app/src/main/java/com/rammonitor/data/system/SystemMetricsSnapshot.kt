package com.rammonitor.data.system

data class SystemMetricsSnapshot(
    val batteryTempC: Float?,
    val cpuTempC: Float?,
    val gpuTempC: Float?,
    val cpuUtilizationPercent: Float?,
    val gpuUtilizationPercent: Float?,
    /** First field from `/proc/loadavg` — system load, not CPU percent. */
    val loadAverage1Min: Float? = null,
    val readAtMillis: Long = System.currentTimeMillis(),
)