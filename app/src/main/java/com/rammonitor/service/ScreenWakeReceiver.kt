package com.rammonitor.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.rammonitor.RamMonitorApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScreenWakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_SCREEN_ON) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = RamMonitorApp.from(context.applicationContext as android.app.Application).userPrefs
                val snapshot = prefs.getSnapshot()
                if (snapshot.monitorEnabled) {
                    MonitorController.startService(context.applicationContext)
                }
            } finally {
                pending.finish()
            }
        }
    }
}