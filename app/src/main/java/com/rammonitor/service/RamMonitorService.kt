package com.rammonitor.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.rammonitor.RamMonitorApp
import com.rammonitor.data.RamSnapshotHolder
import com.rammonitor.data.prefs.UserPrefs
import com.rammonitor.data.ram.ActivityRamReader
import com.rammonitor.data.ram.ExtendedRamReader
import com.rammonitor.data.ram.RamAggregator
import com.rammonitor.notification.NotificationController
import com.rammonitor.overlay.OverlayController
import com.rammonitor.widget.WidgetUpdater
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class RamMonitorService : LifecycleService() {

    private lateinit var prefsRepo: com.rammonitor.data.prefs.UserPrefsRepository
    private val activityReader by lazy { ActivityRamReader(this) }
    private val extendedReader = ExtendedRamReader()
    private val aggregator = RamAggregator()
    private lateinit var notificationController: NotificationController
    private lateinit var overlayController: OverlayController
    private var pollJob: Job? = null
    private var screenReceiver: BroadcastReceiver? = null

    override fun onCreate() {
        super.onCreate()
        prefsRepo = RamMonitorApp.from(application).userPrefs
        notificationController = NotificationController(this)
        overlayController = OverlayController(this)
        registerScreenOffReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_SCREEN_OFF) {
            shutdown()
            return START_NOT_STICKY
        }
        lifecycleScope.launch {
            val prefs = prefsRepo.getSnapshot()
            if (!prefs.monitorEnabled) {
                shutdown()
                return@launch
            }
            val initial = readSnapshot(prefs)
            startForeground(
                NotificationController.NOTIFICATION_ID,
                notificationController.buildForegroundNotification(initial),
            )
            initial?.let { publish(it, prefs) }
            restartPollLoop()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent): IBinder? = super.onBind(intent)

    override fun onDestroy() {
        unregisterScreenOffReceiver()
        pollJob?.cancel()
        overlayController.hide()
        super.onDestroy()
    }

    private fun registerScreenOffReceiver() {
        if (screenReceiver != null) return
        screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                    shutdown()
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
    }

    private fun unregisterScreenOffReceiver() {
        screenReceiver?.let { unregisterReceiver(it) }
        screenReceiver = null
    }

    private fun restartPollLoop() {
        pollJob?.cancel()
        pollJob = lifecycleScope.launch {
            while (isActive) {
                val prefs = prefsRepo.getSnapshot()
                if (!prefs.monitorEnabled) {
                    shutdown()
                    break
                }
                val snapshot = readSnapshot(prefs)
                if (snapshot != null) {
                    publish(snapshot, prefs)
                }
                delay(prefs.pollIntervalSeconds * 1000L)
            }
        }
    }

    private fun readSnapshot(prefs: UserPrefs): com.rammonitor.data.ram.RamSnapshot? {
        val activity = activityReader.read()
        val extended = extendedReader.readWarm(prefs)
        return aggregator.aggregate(activity, extended)
    }

    private fun publish(snapshot: com.rammonitor.data.ram.RamSnapshot, prefs: UserPrefs) {
        RamSnapshotHolder.publish(snapshot)
        notificationController.update(snapshot)
        overlayController.showOrUpdate(prefs, snapshot)
        WidgetUpdater.updateAll(this, snapshot)
    }

    private fun shutdown() {
        pollJob?.cancel()
        overlayController.hide()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    companion object {
        const val ACTION_SCREEN_OFF = "com.rammonitor.ACTION_SCREEN_OFF"
    }
}