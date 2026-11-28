package com.example.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

object NotificationChannels {
    const val PROTECTION_CHANNEL_ID = "antitheft_protection_monitor"
    const val ALARM_CHANNEL_ID = "antitheft_active_alarm"
    const val SECURITY_ALERT_CHANNEL_ID = "antitheft_security_alerts"

    fun ensureCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val protectionChannel = NotificationChannel(
            PROTECTION_CHANNEL_ID,
            "Protection Monitoring",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent status notification while anti-theft protection is armed."
            setShowBadge(false)
        }

        val alarmChannel = NotificationChannel(
            ALARM_CHANNEL_ID,
            "Active Anti-Theft Alarm",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "High-priority alerts when a theft or remote ring alarm is triggered."
            enableVibration(true)
            setBypassDnd(true)
        }

        val alertChannel = NotificationChannel(
            SECURITY_ALERT_CHANNEL_ID,
            "Security Warnings",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts for failed PIN attempts, SIM state changes, and Wi-Fi changes."
            enableVibration(true)
        }

        manager.createNotificationChannels(listOf(protectionChannel, alarmChannel, alertChannel))
    }
}
