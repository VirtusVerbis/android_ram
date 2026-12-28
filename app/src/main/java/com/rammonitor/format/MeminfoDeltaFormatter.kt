package com.rammonitor.format

import com.rammonitor.data.ram.MeminfoCategoryId
import com.rammonitor.data.ram.MeminfoCategorySnapshot
import com.rammonitor.data.ram.valueKb
import kotlin.math.absoluteValue

object MeminfoDeltaFormatter {

    fun formatRow(
        id: MeminfoCategoryId,
        current: MeminfoCategorySnapshot?,
        baseline: MeminfoCategorySnapshot?,
    ): String {
        val currentKb = current?.valueKb(id)
        if (currentKb == null) {
            return "${id.label}: —"
        }
        val currentBytes = currentKb * 1024
        val valuePart = "${id.label}: ${RamFormatter.formatBytes(currentBytes)}"
        val baselineKb = baseline?.valueKb(id)
        if (baselineKb == null) {
            return valuePart
        }
        val deltaBytes = (currentKb - baselineKb) * 1024
        if (deltaBytes == 0L) {
            return "$valuePart (no change since baseline)"
        }
        val sign = if (deltaBytes > 0) "+" else "-"
        val deltaMag = RamFormatter.formatBytes(deltaBytes.absoluteValue)
        return "$valuePart ($sign$deltaMag since baseline)"
    }
}