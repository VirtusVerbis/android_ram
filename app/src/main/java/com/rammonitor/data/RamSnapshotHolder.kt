package com.rammonitor.data

import com.rammonitor.data.ram.RamSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object RamSnapshotHolder {
    private val _snapshot = MutableStateFlow<RamSnapshot?>(null)
    val snapshot: StateFlow<RamSnapshot?> = _snapshot.asStateFlow()

    fun publish(value: RamSnapshot) {
        _snapshot.value = value
    }
}