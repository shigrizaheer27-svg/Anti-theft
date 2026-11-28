package com.example

import android.app.Application
import com.example.database.SecurityDatabase
import com.example.database.SettingsDataStore
import com.example.location.LocationFinderManager
import com.example.notifications.NotificationChannels
import com.example.sensors.SensorMonitorEngine

class AntiTheftApplication : Application() {
    val settingsStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val securityDatabase: SecurityDatabase by lazy { SecurityDatabase.getInstance(this) }
    val sensorEngine: SensorMonitorEngine by lazy { SensorMonitorEngine(this) }
    val locationManager: LocationFinderManager by lazy {
        LocationFinderManager(this, securityDatabase.localSecurityDao())
    }

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensureCreated(this)
    }
}
