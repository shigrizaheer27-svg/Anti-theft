package com.example.alarm

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.AntiTheftApplication
import com.example.MainActivity
import com.example.R
import com.example.database.LocalSecurityEventEntity
import com.example.database.firestore.SecurityEventType
import com.example.notifications.NotificationChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AlarmForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            AlarmController.stopAll(this)
            stopSelf()
            return START_NOT_STICKY
        }

        val reasonName = intent?.getStringExtra(EXTRA_REASON) ?: AlarmReason.MOTION.name
        val reason = AlarmReason.entries.firstOrNull { it.name == reasonName } ?: AlarmReason.MOTION
        val detail = intent?.getStringExtra(EXTRA_DETAIL) ?: reason.subtitle
        val delaySeconds = intent?.getIntExtra(EXTRA_DELAY_SEC, 0) ?: 0
        val autoStopSec = intent?.getIntExtra(EXTRA_AUTO_STOP_SEC, -1)?.takeIf { it > 0 }

        NotificationChannels.ensureCreated(this)
        startForeground(NOTIFICATION_ID, buildAlarmNotification(reason, detail))

        val app = applicationContext as AntiTheftApplication
        serviceScope.launch {
            val settings = app.settingsStore.settingsFlow.first()
            val lastLoc = app.securityDatabase.localSecurityDao().getLastKnownLocation()
            val eventType = when (reason) {
                AlarmReason.MOTION -> SecurityEventType.MOTION_ALARM
                AlarmReason.POCKET -> SecurityEventType.POCKET_ALARM
                AlarmReason.CHARGER -> SecurityEventType.CHARGER_ALARM
                AlarmReason.PICKUP -> SecurityEventType.PICKUP_ALARM
                AlarmReason.REMOTE_RING -> SecurityEventType.REMOTE_RING
                AlarmReason.LOCAL_RING -> SecurityEventType.REMOTE_RING
                AlarmReason.SOS -> SecurityEventType.MANUAL_SOS
            }
            app.securityDatabase.localSecurityDao().insertEvent(
                LocalSecurityEventEntity(
                    eventType = eventType.name,
                    severity = eventType.defaultSeverity.name,
                    title = reason.title,
                    details = detail,
                    latitude = lastLoc?.latitude,
                    longitude = lastLoc?.longitude
                )
            )

            AlarmController.triggerWithOptionalCountdown(
                context = applicationContext,
                reason = reason,
                detail = detail,
                settings = settings,
                delaySeconds = delaySeconds,
                autoStopAfterSeconds = autoStopSec
            )
        }

        return START_STICKY
    }

    private fun buildAlarmNotification(reason: AlarmReason, detail: String): Notification {
        val fullScreenIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_ALARM, true)
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val fullScreenPending = PendingIntent.getActivity(this, 101, fullScreenIntent, pendingFlags)

        return NotificationCompat.Builder(this, NotificationChannels.ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(reason.title)
            .setContentText(detail)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(fullScreenPending)
            .build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 2002
        const val ACTION_START = "com.example.alarm.START"
        const val ACTION_STOP = "com.example.alarm.STOP"
        const val EXTRA_REASON = "extra_reason"
        const val EXTRA_DETAIL = "extra_detail"
        const val EXTRA_DELAY_SEC = "extra_delay_sec"
        const val EXTRA_AUTO_STOP_SEC = "extra_auto_stop_sec"
        const val EXTRA_OPEN_ALARM = "extra_open_alarm"

        fun start(
            context: Context,
            reason: AlarmReason,
            detail: String,
            delaySeconds: Int = 0,
            autoStopAfterSeconds: Int? = null
        ) {
            val intent = Intent(context, AlarmForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_REASON, reason.name)
                putExtra(EXTRA_DETAIL, detail)
                putExtra(EXTRA_DELAY_SEC, delaySeconds)
                if (autoStopAfterSeconds != null) {
                    putExtra(EXTRA_AUTO_STOP_SEC, autoStopAfterSeconds)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, AlarmForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.stopService(intent)
        }
    }
}
