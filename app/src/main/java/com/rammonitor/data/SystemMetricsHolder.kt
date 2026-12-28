package com.rammonitor.data

import com.rammonitor.data.system.SystemMetricsSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object SystemMetricsHolder {
    private val _snapshot = MutableStateFlow<SystemMetricsSnapshot?>(null)
    val snapshot: StateFlow<SystemMetricsSnapshot?> = _snapshot.asStateFlow()

    fun publish(value: SystemMetricsSnapshot) {
        _snapshot.value = value
    }
}