package com.rammonitor.service

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.rammonitor.data.prefs.UserPrefsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

object MonitorController {

    fun startIfNeeded(context: Context, prefsRepo: UserPrefsRepository) {
        runBlocking {
            withContext(Dispatchers.IO) {
                val prefs = prefsRepo.getSnapshot()
                if (!prefs.monitorEnabled) return@withContext
                if (!isInteractive(context)) return@withContext
                resumeMonitoring(context)
            }
        }
    }

    fun startService(context: Context) {
        val intent = Intent(context, RamMonitorService::class.java)
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (_: IllegalStateException) {
            context.startService(intent)
        }
    }

    fun resumeMonitoring(context: Context) {
        val intent = Intent(context, RamMonitorService::class.java).apply {
            action = RamMonitorService.ACTION_RESUME
        }
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (_: IllegalStateException) {
            context.startService(intent)
        }
    }

    fun stopService(context: Context) {
        context.stopService(Intent(context, RamMonitorService::class.java))
    }

    fun isInteractive(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isInteractive
    }
}