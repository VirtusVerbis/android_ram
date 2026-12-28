package com.rammonitor.data.ram

import java.io.File

class MeminfoCategoryReader {

    fun readCategories(): MeminfoCategorySnapshot? {
        val text = readTextFile("/proc/meminfo") ?: return null
        return parseCategories(text)
    }

    fun parseCategories(text: String?): MeminfoCategorySnapshot? {
        if (text.isNullOrBlank()) return null
        fun longFor(key: String): Long? =
            text.lineSequence()
                .firstOrNull { it.startsWith(key) }
                ?.substringAfter(':')
                ?.trim()
                ?.substringBefore(' ')
                ?.toLongOrNull()
        val memAvailable = longFor("MemAvailable")
        if (memAvailable == null) return null
        return MeminfoCategorySnapshot(
            memAvailableKb = memAvailable,
            anonPagesKb = longFor("AnonPages"),
            cachedKb = longFor("Cached"),
            buffersKb = longFor("Buffers"),
            sReclaimableKb = longFor("SReclaimable"),
            slabKb = longFor("Slab"),
            shmemKb = longFor("Shmem"),
            swapCachedKb = longFor("SwapCached"),
        )
    }

    private fun readTextFile(path: String): String? = try {
        File(path).takeIf { it.canRead() }?.readText()
    } catch (_: Exception) {
        null
    }
}