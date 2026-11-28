package com.example.protection

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.AntiTheftApplication
import com.example.MainActivity
import com.example.R
import com.example.alarm.AlarmForegroundService
import com.example.alarm.AlarmReason
import com.example.database.LocalSecurityEventEntity
import com.example.database.SecuritySettings
import com.example.database.firestore.SecurityEventType
import com.example.notifications.NotificationChannels
import com.example.sensors.SensorTriggerKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ProtectionForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var app: AntiTheftApplication
    private var currentSettings = SecuritySettings()
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallbackRegistered = false
    private var wasOnWifi = false
    private var simBaselineReady = false
    private var receiverRegistered = false

    private val hardwareReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_POWER_DISCONNECTED -> {
                    if (currentSettings.protectionArmed && currentSettings.chargerEnabled) {
                        AlarmForegroundService.start(
                            context = context,
                            reason = AlarmReason.CHARGER,
                            detail = "Charging cable was disconnected while protection was active.",
                            delaySeconds = 0
                        )
                    }
                }
                "android.intent.action.SIM_STATE_CHANGED" -> {
                    if (currentSettings.protectionArmed && currentSettings.simAlertEnabled) {
                        val readyNow = DeviceTelemetryHelper.isSimReady(context)
                        if (simBaselineReady && !readyNow) {
                            postSecurityWarning(
                                title = "SIM Card State Changed",
                                detail = "SIM card removed or unavailable (${DeviceTelemetryHelper.simStateLabel(context)}).",
                                eventType = SecurityEventType.SIM_CHANGE
                            )
                        }
                        simBaselineReady = readyNow
                    }
                }
            }
        }
    }

    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) {
            if (currentSettings.protectionArmed && currentSettings.wifiAlertEnabled && wasOnWifi) {
                wasOnWifi = false
                postSecurityWarning(
                    title = "Wi-Fi Connection Lost",
                    detail = "Trusted Wi-Fi disconnected while anti-theft guard is armed.",
                    eventType = SecurityEventType.WIFI_CHANGE
                )
            }
        }

        override fun onAvailable(network: Network) {
            val caps = connectivityManager?.getNetworkCapabilities(network)
            val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            if (isWifi) {
                if (currentSettings.protectionArmed && currentSettings.wifiAlertEnabled && !wasOnWifi) {
                    postSecurityWarning(
                        title = "Wi-Fi Network Changed",
                        detail = "Device connected to a new Wi-Fi network while armed.",
                        eventType = SecurityEventType.WIFI_CHANGE
                    )
                }
                wasOnWifi = true
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        app = applicationContext as AntiTheftApplication
        NotificationChannels.ensureCreated(this)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction("android.intent.action.SIM_STATE_CHANGED")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(hardwareReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(hardwareReceiver, filter)
        }
        receiverRegistered = true

        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeCaps = connectivityManager?.getNetworkCapabilities(connectivityManager?.activeNetwork)
        wasOnWifi = activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        simBaselineReady = DeviceTelemetryHelper.isSimReady(this)

        try {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            connectivityManager?.registerNetworkCallback(request, wifiCallback)
            networkCallbackRegistered = true
        } catch (_: Exception) {
        }

        serviceScope.launch {
            app.settingsStore.settingsFlow.collectLatest { settings ->
                currentSettings = settings
                app.sensorEngine.updateConfiguration(
                    motion = settings.motionEnabled,
                    pocket = settings.pocketEnabled,
                    pickup = settings.pickupEnabled,
                    motionSens = settings.motionSensitivity,
                    pocketSens = settings.pocketSensitivity,
                    pickupSens = settings.pickupSensitivity
                )
                if (settings.protectionArmed) {
                    updateOngoingNotification(settings)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            app.sensorEngine.stopMonitoring()
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildOngoingNotification(currentSettings))
        app.sensorEngine.startMonitoring(calibrateFirst = true) { kind, detail ->
            val reason = when (kind) {
                SensorTriggerKind.MOTION -> AlarmReason.MOTION
                SensorTriggerKind.POCKET_REMOVAL -> AlarmReason.POCKET
                SensorTriggerKind.UNAUTHORIZED_PICKUP -> AlarmReason.PICKUP
            }
            val delay = if (kind == SensorTriggerKind.MOTION) currentSettings.alarmDelaySeconds else 0
            AlarmForegroundService.start(
                context = this,
                reason = reason,
                detail = detail,
                delaySeconds = delay
            )
        }

        return START_STICKY
    }

    private fun updateOngoingNotification(settings: SecuritySettings) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildOngoingNotification(settings))
    }

    private fun buildOngoingNotification(settings: SecuritySettings): Notification {
        val activeModes = buildList {
            if (settings.motionEnabled) add("Motion")
            if (settings.chargerEnabled) add("Charger")
            if (settings.pocketEnabled) add("Pocket")
            if (settings.pickupEnabled) add("Pickup")
        }
        val summary = if (activeModes.isEmpty()) {
            "Protection active"
        } else {
            "Active: ${activeModes.joinToString(" • ")}"
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            this,
            102,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NotificationChannels.PROTECTION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Anti-Theft Guard Active")
            .setContentText(summary)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pending)
            .build()
    }

    private fun postSecurityWarning(title: String, detail: String, eventType: SecurityEventType) {
        serviceScope.launch {
            app.securityDatabase.localSecurityDao().insertEvent(
                LocalSecurityEventEntity(
                    eventType = eventType.name,
                    severity = eventType.defaultSeverity.name,
                    title = title,
                    details = detail
                )
            )
        }
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val openIntent = PendingIntent.getActivity(
            this,
            103,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, NotificationChannels.SECURITY_ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(detail)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        nm.notify(eventType.ordinal + 3000, notif)
    }

    override fun onDestroy() {
        app.sensorEngine.stopMonitoring()
        if (receiverRegistered) {
            try {
                unregisterReceiver(hardwareReceiver)
            } catch (_: Exception) {
            }
        }
        if (networkCallbackRegistered) {
            try {
                connectivityManager?.unregisterNetworkCallback(wifiCallback)
            } catch (_: Exception) {
            }
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 2001
        const val ACTION_START = "com.example.protection.START"
        const val ACTION_STOP = "com.example.protection.STOP"

        fun start(context: Context) {
            val intent = Intent(context, ProtectionForegroundService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ProtectionForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.stopService(intent)
        }
    }
}
