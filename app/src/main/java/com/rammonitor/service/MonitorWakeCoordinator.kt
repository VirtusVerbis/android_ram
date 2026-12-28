package com.rammonitor.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import com.rammonitor.RamMonitorApp
import com.rammonitor.data.prefs.UserPrefsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps screen-on/unlock hooks active while the monitor is enabled so [RamMonitorService]
 * can resume after display off (service stays foreground but paused — avoids background FGS start limits).
 */
class MonitorWakeCoordinator(
    private val app: RamMonitorApp,
    private val prefsRepo: UserPrefsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var screenReceiver: BroadcastReceiver? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private var observing = false

    fun start() {
        if (observing) return
        observing = true
        scope.launch {
            prefsRepo.prefsFlow
                .map { it.monitorEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    if (enabled) {
                        registerWakeHooks()
                        // Defer until after the launching activity attaches (avoids background FGS start kill).
                        mainHandler.post {
                            if (MonitorController.isInteractive(app)) {
                                MonitorController.startService(app)
                            }
                        }
                    } else {
                        unregisterWakeHooks()
                    }
                }
        }
    }

    fun onScreenInteractive() {
        scope.launch {
            if (prefsRepo.getSnapshot().monitorEnabled) {
                registerWakeHooks()
                MonitorController.resumeMonitoring(app)
            }
        }
    }

    private fun registerWakeHooks() {
        registerScreenReceiver()
        registerDisplayListener()
    }

    private fun unregisterWakeHooks() {
        unregisterScreenReceiver()
        unregisterDisplayListener()
    }

    private fun registerScreenReceiver() {
        if (screenReceiver != null) return
        screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_ON,
                    Intent.ACTION_USER_PRESENT,
                    -> MonitorController.resumeMonitoring(app)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            app.registerReceiver(screenReceiver, filter)
        }
    }

    private fun unregisterScreenReceiver() {
        screenReceiver?.let {
            try {
                app.unregisterReceiver(it)
            } catch (_: IllegalArgumentException) {
            }
        }
        screenReceiver = null
    }

    private fun registerDisplayListener() {
        if (displayListener != null) return
        val dm = app.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayChanged(displayId: Int) {
                if (displayId != Display.DEFAULT_DISPLAY) return
                val state = dm.getDisplay(displayId)?.state ?: return
                if (state == Display.STATE_ON) {
                    mainHandler.postDelayed({
                        if (MonitorController.isInteractive(app)) {
                            MonitorController.resumeMonitoring(app)
                        }
                    }, 250)
                }
            }

            override fun onDisplayAdded(displayId: Int) = Unit

            override fun onDisplayRemoved(displayId: Int) = Unit
        }
        dm.registerDisplayListener(displayListener, mainHandler)
    }

    private fun unregisterDisplayListener() {
        displayListener?.let {
            val dm = app.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            dm.unregisterDisplayListener(it)
        }
        displayListener = null
    }
}