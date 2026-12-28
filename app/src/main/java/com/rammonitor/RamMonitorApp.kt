package com.rammonitor

import android.app.Application
import com.rammonitor.data.prefs.UserPrefsRepository

class RamMonitorApp : Application() {
    lateinit var userPrefs: UserPrefsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        userPrefs = UserPrefsRepository(this)
    }

    companion object {
        fun from(app: Application): RamMonitorApp = app as RamMonitorApp
    }
}