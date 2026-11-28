package com.example.protection

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.database.SecuritySettings
import com.example.database.firestore.UserSecurityProfile
import com.example.sensors.SensorCapabilities

data class BatteryTelemetry(
    val percent: Int = 100,
    val isCharging: Boolean = false,
    val chargeSource: String = "Battery",
    val healthLabel: String = "Good",
    val temperatureC: Float = 28.0f,
    val voltageMv: Int = 3900
)

data class SecurityRecommendation(
    val id: String,
    val title: String,
    val description: String,
    val resolved: Boolean,
    val actionLabel: String? = null
)

data class SecurityAdvisorReport(
    val score: Int,
    val recommendations: List<SecurityRecommendation>
)

object DeviceTelemetryHelper {

    fun readBatteryTelemetry(context: Context): BatteryTelemetry {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val source = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Wall Adapter"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB Cable"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless Pad"
            else -> if (isCharging) "External Power" else "On Battery"
        }

        val health = when (intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Weak / Replace"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Normal"
        }

        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 280) ?: 280
        val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 3900) ?: 3900

        return BatteryTelemetry(
            percent = percent,
            isCharging = isCharging,
            chargeSource = source,
            healthLabel = health,
            temperatureC = tempTenths / 10f,
            voltageMv = voltage
        )
    }

    fun isNetworkOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun currentNetworkSignature(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return "none"
        val network = cm.activeNetwork ?: return "offline"
        val caps = cm.getNetworkCapabilities(network) ?: return "offline"
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
            else -> "OTHER"
        }
        return "${transport}_${network}"
    }

    fun isSimReady(context: Context): Boolean {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return false
        return try {
            tm.simState == TelephonyManager.SIM_STATE_READY
        } catch (_: SecurityException) {
            false
        }
    }

    fun simStateLabel(context: Context): String {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return "Unavailable"
        return try {
            when (tm.simState) {
                TelephonyManager.SIM_STATE_READY -> "SIM Ready"
                TelephonyManager.SIM_STATE_ABSENT -> "No SIM Inserted"
                TelephonyManager.SIM_STATE_PIN_REQUIRED -> "SIM PIN Locked"
                TelephonyManager.SIM_STATE_PUK_REQUIRED -> "SIM PUK Locked"
                TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "Network Locked"
                else -> "SIM Not Ready"
            }
        } catch (_: SecurityException) {
            "Restricted"
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasCameraPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun hasDeviceLockScreen(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isDeviceSecure
    }

    fun evaluateSecurityAdvisor(
        context: Context,
        settings: SecuritySettings,
        profile: UserSecurityProfile?,
        capabilities: SensorCapabilities
    ): SecurityAdvisorReport {
        val pinSet = settings.pinEnabled
        val notifOk = hasNotificationPermission(context)
        val locationOk = hasLocationPermission(context)
        val lockScreenOk = hasDeviceLockScreen(context)
        val recoveryOk = !profile?.emergencyContactPhone.isNullOrBlank() || !profile?.recoveryEmail.isNullOrBlank()
        val anyModeArmed = settings.motionEnabled || settings.chargerEnabled || settings.pocketEnabled || settings.pickupEnabled

        val items = listOf(
            SecurityRecommendation(
                id = "pin",
                title = "In-App Security PIN",
                description = if (pinSet) "4-digit disarm PIN is active." else "Set a PIN so thieves cannot silence the alarm.",
                resolved = pinSet,
                actionLabel = if (pinSet) null else "Set PIN"
            ),
            SecurityRecommendation(
                id = "lockscreen",
                title = "System Screen Lock",
                description = if (lockScreenOk) "Device lock screen security is enabled." else "Enable a system PIN, pattern, or biometric lock in Android Settings.",
                resolved = lockScreenOk
            ),
            SecurityRecommendation(
                id = "notif",
                title = "Notification Alerts",
                description = if (notifOk) "Alarm and tamper notifications are permitted." else "Allow notifications so background alerts are visible.",
                resolved = notifOk,
                actionLabel = if (notifOk) null else "Grant"
            ),
            SecurityRecommendation(
                id = "location",
                title = "Find My Phone GPS",
                description = if (locationOk) "Location access enabled for Find My Phone." else "Allow location access to update your last known coordinates.",
                resolved = locationOk,
                actionLabel = if (locationOk) null else "Grant"
            ),
            SecurityRecommendation(
                id = "recovery",
                title = "Lost Phone Recovery Info",
                description = if (recoveryOk) "Emergency contact details are saved." else "Add an emergency phone number or recovery email.",
                resolved = recoveryOk,
                actionLabel = if (recoveryOk) null else "Configure"
            ),
            SecurityRecommendation(
                id = "sensors",
                title = "Protection Modes Ready",
                description = if (anyModeArmed && capabilities.hasAccelerometer) {
                    "Motion sensors and active protection rules are configured."
                } else {
                    "Enable at least one protection mode (Motion or Charger)."
                },
                resolved = anyModeArmed && capabilities.hasAccelerometer
            )
        )

        val resolvedCount = items.count { it.resolved }
        val score = ((resolvedCount.toFloat() / items.size) * 100).toInt().coerceIn(0, 100)
        return SecurityAdvisorReport(score = score, recommendations = items)
    }
}
