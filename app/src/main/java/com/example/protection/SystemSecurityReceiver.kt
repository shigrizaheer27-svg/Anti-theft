package com.example.protection

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.AntiTheftApplication
import com.example.alarm.AlarmForegroundService
import com.example.alarm.AlarmReason
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SystemSecurityReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? AntiTheftApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = app.settingsStore.settingsFlow.first()
                when (intent.action) {
                    Intent.ACTION_BOOT_COMPLETED -> {
                        if (settings.protectionArmed) {
                            ProtectionForegroundService.start(context)
                        }
                    }
                    Intent.ACTION_POWER_DISCONNECTED -> {
                        if (settings.protectionArmed && settings.chargerEnabled) {
                            AlarmForegroundService.start(
                                context = context,
                                reason = AlarmReason.CHARGER,
                                detail = "Charging cable disconnected while protection was armed."
                            )
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
