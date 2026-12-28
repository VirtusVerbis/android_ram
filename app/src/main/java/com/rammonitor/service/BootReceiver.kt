package com.rammonitor.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.rammonitor.RamMonitorApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as android.app.Application
                val prefs = RamMonitorApp.from(app).userPrefs.getSnapshot()
                if (prefs.monitorEnabled && prefs.startOnBoot && MonitorController.isInteractive(context)) {
                    MonitorController.startService(context.applicationContext)
                }
            } finally {
                pending.finish()
            }
        }
    }
}