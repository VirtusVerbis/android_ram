package com.rammonitor

import android.app.Application
import android.content.ComponentCallbacks2
import com.rammonitor.data.prefs.UserPrefsRepository
import com.rammonitor.service.MonitorWakeCoordinator

class RamMonitorApp : Application() {
    lateinit var userPrefs: UserPrefsRepository
        private set

    lateinit var monitorWakeCoordinator: MonitorWakeCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        userPrefs = UserPrefsRepository(this)
        monitorWakeCoordinator = MonitorWakeCoordinator(this, userPrefs)
        monitorWakeCoordinator.start()
        registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                MemoryTrimHelper.onTrimMemory(level)
            }

            override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {}

            override fun onLowMemory() {
                MemoryTrimHelper.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
            }
        })
    }

    companion object {
        fun from(app: Application): RamMonitorApp = app as RamMonitorApp
    }
}