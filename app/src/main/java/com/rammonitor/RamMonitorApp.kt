package com.rammonitor

import android.app.Application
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
    }

    companion object {
        fun from(app: Application): RamMonitorApp = app as RamMonitorApp
    }
}