package com.rammonitor.data.ram

data class MeminfoCategorySnapshot(
    val memAvailableKb: Long?,
    val anonPagesKb: Long?,
    val cachedKb: Long?,
    val buffersKb: Long?,
    val sReclaimableKb: Long?,
    val slabKb: Long?,
    val shmemKb: Long?,
    val swapCachedKb: Long?,
    val timestampMillis: Long = System.currentTimeMillis(),
) {
    fun kbToBytes(kb: Long?): Long? = kb?.times(1024)
}

enum class MeminfoCategoryId(val meminfoKey: String, val label: String) {
    MemAvailable("MemAvailable", "MemAvailable"),
    AnonPages("AnonPages", "AnonPages"),
    Cached("Cached", "Cached"),
    Buffers("Buffers", "Buffers"),
    SReclaimable("SReclaimable", "SReclaimable"),
    Slab("Slab", "Slab"),
    Shmem("Shmem", "Shmem"),
    SwapCached("SwapCached", "SwapCached"),
}

fun MeminfoCategorySnapshot.valueKb(id: MeminfoCategoryId): Long? = when (id) {
    MeminfoCategoryId.MemAvailable -> memAvailableKb
    MeminfoCategoryId.AnonPages -> anonPagesKb
    MeminfoCategoryId.Cached -> cachedKb
    MeminfoCategoryId.Buffers -> buffersKb
    MeminfoCategoryId.SReclaimable -> sReclaimableKb
    MeminfoCategoryId.Slab -> slabKb
    MeminfoCategoryId.Shmem -> shmemKb
    MeminfoCategoryId.SwapCached -> swapCachedKb
}