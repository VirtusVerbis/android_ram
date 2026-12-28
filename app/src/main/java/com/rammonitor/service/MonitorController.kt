package com.rammonitor.service

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.rammonitor.data.prefs.UserPrefsRepository

object MonitorController {

    fun startIfNeeded(context: Context, prefsRepo: UserPrefsRepository) {
        kotlinx.coroutines.runBlocking {
            val prefs = prefsRepo.getSnapshot()
            if (!prefs.monitorEnabled) return@runBlocking
            if (!isInteractive(context)) return@runBlocking
            startService(context)
        }
    }

    fun startService(context: Context) {
        val intent = Intent(context, RamMonitorService::class.java)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopService(context: Context) {
        context.stopService(Intent(context, RamMonitorService::class.java))
    }

    fun isInteractive(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isInteractive
    }
}