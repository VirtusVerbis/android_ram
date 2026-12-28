package com.rammonitor.data.ram

import android.app.ActivityManager
import android.content.Context

data class ActivityMemoryInfo(
    val availMem: Long,
    val totalMem: Long,
    val lowMemory: Boolean,
    val threshold: Long,
)

class ActivityRamReader(context: Context) {
    private val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

    fun read(): ActivityMemoryInfo {
        val info = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(info)
        return ActivityMemoryInfo(
            availMem = info.availMem,
            totalMem = info.totalMem,
            lowMemory = info.lowMemory,
            threshold = info.threshold,
        )
    }
}