package com.rammonitor.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.app.KeyguardManager
import android.os.Build
import android.os.IBinder
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.rammonitor.MemoryTrimHelper
import com.rammonitor.RamMonitorApp
import com.rammonitor.data.RamSnapshotHolder
import com.rammonitor.data.SystemMetricsHolder
import com.rammonitor.data.system.SystemMetricsReader
import com.rammonitor.data.prefs.UserPrefs
import com.rammonitor.data.ram.ActivityRamReader
import com.rammonitor.data.ram.ExtendedRamReader
import com.rammonitor.data.ram.RamAggregator
import com.rammonitor.notification.NotificationController
import com.rammonitor.overlay.OverlayController
import com.rammonitor.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RamMonitorService : LifecycleService() {

    private lateinit var prefsRepo: com.rammonitor.data.prefs.UserPrefsRepository
    private val activityReader by lazy { ActivityRamReader(this) }
    private val extendedReader = ExtendedRamReader()
    private val aggregator = RamAggregator()
    private val systemMetricsReader by lazy { SystemMetricsReader(this) }
    private lateinit var notificationController: NotificationController
    private lateinit var overlayController: OverlayController
    private var pollJob: Job? = null
    private var screenReceiver: BroadcastReceiver? = null
    private var pausedForScreenOff = false
    private var keyguardListener: KeyguardManager.KeyguardLockedStateListener? = null

    override fun onCreate() {
        super.onCreate()
        prefsRepo = RamMonitorApp.from(application).userPrefs
        notificationController = NotificationController(this)
        overlayController = OverlayController(this)
        registerScreenReceiver()
        registerKeyguardUnlockListener()
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { systemMetricsReader.primeCpuUtilizationSample() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        promoteForegroundImmediately()
        when (intent?.action) {
            ACTION_RESUME -> {
                lifecycleScope.launch { resumeAfterScreenOn() }
                return START_STICKY
            }
        }
        lifecycleScope.launch {
            val prefs = prefsRepo.getSnapshot()
            if (!prefs.monitorEnabled) {
                shutdownCompletely()
                return@launch
            }
            val initial = readSnapshot(prefs)
            pausedForScreenOff = false
            if (initial != null) {
                val system = publish(initial, prefs)
                startForeground(
                    NotificationController.NOTIFICATION_ID,
                    notificationController.buildForegroundNotification(
                        initial,
                        system,
                        prefs.useFahrenheitForTemps,
                    ),
                )
            } else {
                promoteForegroundImmediately()
            }
            restartPollLoop()
        }
        return START_STICKY
    }

    /** Must run synchronously in onStartCommand — async startForeground triggers system kill / crash. */
    private fun promoteForegroundImmediately() {
        startForeground(
            NotificationController.NOTIFICATION_ID,
            notificationController.buildForegroundNotification(null),
        )
    }

    override fun onBind(intent: Intent): IBinder? = super.onBind(intent)

    override fun onDestroy() {
        unregisterScreenReceiver()
        unregisterKeyguardUnlockListener()
        pollJob?.cancel()
        overlayController.hide()
        super.onDestroy()
    }

    private fun registerKeyguardUnlockListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        try {
            val km = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
            keyguardListener = KeyguardManager.KeyguardLockedStateListener { isLocked ->
                if (!isLocked) {
                    lifecycleScope.launch { refreshOverlayAfterUnlock() }
                }
            }
            km.addKeyguardLockedStateListener(mainExecutor, keyguardListener!!)
        } catch (_: Exception) {
            keyguardListener = null
        }
    }

    private fun unregisterKeyguardUnlockListener() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val km = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        keyguardListener?.let {
            km.removeKeyguardLockedStateListener(it)
        }
        keyguardListener = null
    }

    private suspend fun refreshOverlayAfterUnlock() {
        if (pausedForScreenOff) return
        val prefs = prefsRepo.getSnapshot()
        if (!prefs.monitorEnabled || !prefs.overlayEnabled) return
        val snapshot = readSnapshot(prefs)
        if (snapshot != null) {
            val system = systemMetricsReader.read()
            overlayController.reattach(prefs, snapshot)
            notificationController.update(snapshot, system, prefs.useFahrenheitForTemps)
        }
    }

    private fun registerScreenReceiver() {
        if (screenReceiver != null) return
        screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> pauseForScreenOff()
                    Intent.ACTION_SCREEN_ON -> lifecycleScope.launch { resumeAfterScreenOn() }
                    Intent.ACTION_USER_PRESENT -> lifecycleScope.launch {
                        resumeAfterScreenOn()
                        refreshOverlayAfterUnlock()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
    }

    private fun unregisterScreenReceiver() {
        screenReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: IllegalArgumentException) {
            }
        }
        screenReceiver = null
    }

    private suspend fun resumeAfterScreenOn() {
        val prefs = prefsRepo.getSnapshot()
        if (!prefs.monitorEnabled) {
            shutdownCompletely()
            return
        }
        if (!MonitorController.isInteractive(this)) return
        pausedForScreenOff = false
        val snapshot = readSnapshot(prefs)
        if (snapshot != null) {
            val system = publish(snapshot, prefs)
            startForeground(
                NotificationController.NOTIFICATION_ID,
                notificationController.buildForegroundNotification(
                    snapshot,
                    system,
                    prefs.useFahrenheitForTemps,
                ),
            )
        } else {
            promoteForegroundImmediately()
        }
        restartPollLoop()
    }

    private fun pauseForScreenOff() {
        if (pausedForScreenOff) return
        pausedForScreenOff = true
        pollJob?.cancel()
        pollJob = null
        overlayController.hide()
        notificationController.showPaused()
        systemMetricsReader.resetCpuUtilSampling()
        MemoryTrimHelper.trimWhenScreenOff()
    }

    private fun restartPollLoop() {
        if (pausedForScreenOff) return
        pollJob?.cancel()
        pollJob = lifecycleScope.launch {
            while (isActive) {
                val prefs = prefsRepo.getSnapshot()
                if (!prefs.monitorEnabled) {
                    shutdownCompletely()
                    break
                }
                if (pausedForScreenOff || !MonitorController.isInteractive(this@RamMonitorService)) {
                    delay(500)
                    continue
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

    private fun publish(
        snapshot: com.rammonitor.data.ram.RamSnapshot,
        prefs: UserPrefs,
    ): com.rammonitor.data.system.SystemMetricsSnapshot {
        RamSnapshotHolder.publish(snapshot)
        val system = systemMetricsReader.read()
        SystemMetricsHolder.publish(system)
        notificationController.update(snapshot, system, prefs.useFahrenheitForTemps)
        overlayController.showOrUpdate(prefs, snapshot)
        WidgetUpdater.updateAll(this, snapshot, system)
        return system
    }

    private fun shutdownCompletely() {
        pausedForScreenOff = false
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
        const val ACTION_RESUME = "com.rammonitor.action.RESUME_MONITOR"
    }
}