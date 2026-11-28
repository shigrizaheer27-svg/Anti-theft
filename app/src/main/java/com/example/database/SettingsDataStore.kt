package com.example.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

private val Context.securityDataStore: DataStore<Preferences> by preferencesDataStore(name = "antitheft_settings")

enum class SensitivityLevel(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High");

    companion object {
        fun fromString(raw: String?): SensitivityLevel =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class AlarmSoundType(val label: String, val subtitle: String) {
    SIREN("Loud Siren", "Sweeping emergency theft siren"),
    POLICE("Police Alert", "Dual-tone rapid law enforcement wail"),
    HIGH_PITCH("High-Frequency Beacon", "Piercing anti-theft acoustic pulse"),
    CHIME_ALERT("Finder Ringtone", "Loud resonant finder chime");

    companion object {
        fun fromString(raw: String?): AlarmSoundType =
            entries.firstOrNull { it.name == raw } ?: SIREN
    }
}

data class SecuritySettings(
    val protectionArmed: Boolean = false,
    val motionEnabled: Boolean = true,
    val pocketEnabled: Boolean = false,
    val chargerEnabled: Boolean = true,
    val pickupEnabled: Boolean = false,
    val wifiAlertEnabled: Boolean = false,
    val simAlertEnabled: Boolean = true,
    val motionSensitivity: SensitivityLevel = SensitivityLevel.MEDIUM,
    val pocketSensitivity: SensitivityLevel = SensitivityLevel.MEDIUM,
    val pickupSensitivity: SensitivityLevel = SensitivityLevel.MEDIUM,
    val alarmDelaySeconds: Int = 3,
    val alarmVolumePercent: Int = 95,
    val vibrationEnabled: Boolean = true,
    val flashlightEnabled: Boolean = true,
    val alarmSoundType: AlarmSoundType = AlarmSoundType.SIREN,
    val ringDurationSeconds: Int = 30,
    val pinEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val failedPinAttempts: Int = 0,
    val intruderAlertEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val onboardingCompleted: Boolean = false,
    val permissionsPrompted: Boolean = false,
    val deviceId: String = "",
    val lastWifiSignature: String = "",
    val lastSimReadyState: Boolean = false,
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    val recoveryEmail: String = "",
    val lostPhoneMessage: String = "This phone is lost. Please contact the owner using the emergency contact details displayed here.",
    val recoveryInstructions: String = "",
    val lostModeEnabledLocal: Boolean = false,
    val selectedPlanWire: String = "free"
)

object PinHasher {
    fun generateSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(pin: String, salt: String, expectedHash: String): Boolean {
        if (salt.isBlank() || expectedHash.isBlank()) return false
        return hashPin(pin, salt) == expectedHash
    }
}

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val PROTECTION_ARMED = booleanPreferencesKey("protection_armed")
        val MOTION_ENABLED = booleanPreferencesKey("motion_enabled")
        val POCKET_ENABLED = booleanPreferencesKey("pocket_enabled")
        val CHARGER_ENABLED = booleanPreferencesKey("charger_enabled")
        val PICKUP_ENABLED = booleanPreferencesKey("pickup_enabled")
        val WIFI_ALERT_ENABLED = booleanPreferencesKey("wifi_alert_enabled")
        val SIM_ALERT_ENABLED = booleanPreferencesKey("sim_alert_enabled")
        val MOTION_SENSITIVITY = stringPreferencesKey("motion_sensitivity")
        val POCKET_SENSITIVITY = stringPreferencesKey("pocket_sensitivity")
        val PICKUP_SENSITIVITY = stringPreferencesKey("pickup_sensitivity")
        val ALARM_DELAY_SECONDS = intPreferencesKey("alarm_delay_seconds")
        val ALARM_VOLUME_PERCENT = intPreferencesKey("alarm_volume_percent")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val FLASHLIGHT_ENABLED = booleanPreferencesKey("flashlight_enabled")
        val ALARM_SOUND_TYPE = stringPreferencesKey("alarm_sound_type")
        val RING_DURATION_SECONDS = intPreferencesKey("ring_duration_seconds")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val FAILED_PIN_ATTEMPTS = intPreferencesKey("failed_pin_attempts")
        val INTRUDER_ALERT_ENABLED = booleanPreferencesKey("intruder_alert_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val PERMISSIONS_PROMPTED = booleanPreferencesKey("permissions_prompted")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val LAST_WIFI_SIGNATURE = stringPreferencesKey("last_wifi_signature")
        val LAST_SIM_READY_STATE = booleanPreferencesKey("last_sim_ready_state")
        val EMERGENCY_CONTACT_NAME = stringPreferencesKey("emergency_contact_name")
        val EMERGENCY_CONTACT_PHONE = stringPreferencesKey("emergency_contact_phone")
        val RECOVERY_EMAIL = stringPreferencesKey("recovery_email")
        val LOST_PHONE_MESSAGE = stringPreferencesKey("lost_phone_message")
        val RECOVERY_INSTRUCTIONS = stringPreferencesKey("recovery_instructions")
        val LOST_MODE_ENABLED_LOCAL = booleanPreferencesKey("lost_mode_enabled_local")
        val SELECTED_PLAN_WIRE = stringPreferencesKey("selected_plan_wire")
    }

    val settingsFlow: Flow<SecuritySettings> = context.securityDataStore.data.map { prefs ->
        SecuritySettings(
            protectionArmed = prefs[Keys.PROTECTION_ARMED] ?: false,
            motionEnabled = prefs[Keys.MOTION_ENABLED] ?: true,
            pocketEnabled = prefs[Keys.POCKET_ENABLED] ?: false,
            chargerEnabled = prefs[Keys.CHARGER_ENABLED] ?: true,
            pickupEnabled = prefs[Keys.PICKUP_ENABLED] ?: false,
            wifiAlertEnabled = prefs[Keys.WIFI_ALERT_ENABLED] ?: false,
            simAlertEnabled = prefs[Keys.SIM_ALERT_ENABLED] ?: true,
            motionSensitivity = SensitivityLevel.fromString(prefs[Keys.MOTION_SENSITIVITY]),
            pocketSensitivity = SensitivityLevel.fromString(prefs[Keys.POCKET_SENSITIVITY]),
            pickupSensitivity = SensitivityLevel.fromString(prefs[Keys.PICKUP_SENSITIVITY]),
            alarmDelaySeconds = prefs[Keys.ALARM_DELAY_SECONDS] ?: 3,
            alarmVolumePercent = prefs[Keys.ALARM_VOLUME_PERCENT] ?: 95,
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
            flashlightEnabled = prefs[Keys.FLASHLIGHT_ENABLED] ?: true,
            alarmSoundType = AlarmSoundType.fromString(prefs[Keys.ALARM_SOUND_TYPE]),
            ringDurationSeconds = prefs[Keys.RING_DURATION_SECONDS] ?: 30,
            pinEnabled = prefs[Keys.PIN_ENABLED] ?: false,
            pinHash = prefs[Keys.PIN_HASH] ?: "",
            pinSalt = prefs[Keys.PIN_SALT] ?: "",
            failedPinAttempts = prefs[Keys.FAILED_PIN_ATTEMPTS] ?: 0,
            intruderAlertEnabled = prefs[Keys.INTRUDER_ALERT_ENABLED] ?: false,
            themeMode = ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] } ?: ThemeMode.LIGHT,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            permissionsPrompted = prefs[Keys.PERMISSIONS_PROMPTED] ?: false,
            deviceId = prefs[Keys.DEVICE_ID] ?: "",
            lastWifiSignature = prefs[Keys.LAST_WIFI_SIGNATURE] ?: "",
            lastSimReadyState = prefs[Keys.LAST_SIM_READY_STATE] ?: false,
            emergencyContactName = prefs[Keys.EMERGENCY_CONTACT_NAME] ?: "",
            emergencyContactPhone = prefs[Keys.EMERGENCY_CONTACT_PHONE] ?: "",
            recoveryEmail = prefs[Keys.RECOVERY_EMAIL] ?: "",
            lostPhoneMessage = prefs[Keys.LOST_PHONE_MESSAGE]
                ?: "This phone is lost. Please contact the owner using the emergency contact details displayed here.",
            recoveryInstructions = prefs[Keys.RECOVERY_INSTRUCTIONS] ?: "",
            lostModeEnabledLocal = prefs[Keys.LOST_MODE_ENABLED_LOCAL] ?: false,
            selectedPlanWire = prefs[Keys.SELECTED_PLAN_WIRE] ?: "free"
        )
    }

    suspend fun getOrCreateDeviceId(): String {
        val current = settingsFlow.first().deviceId
        if (current.isNotBlank()) return current
        val generated = "dev_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        context.securityDataStore.edit { it[Keys.DEVICE_ID] = generated }
        return generated
    }

    suspend fun setProtectionArmed(armed: Boolean) {
        context.securityDataStore.edit { it[Keys.PROTECTION_ARMED] = armed }
    }

    suspend fun setModeToggle(
        motion: Boolean? = null,
        pocket: Boolean? = null,
        charger: Boolean? = null,
        pickup: Boolean? = null,
        wifi: Boolean? = null,
        sim: Boolean? = null
    ) {
        context.securityDataStore.edit { prefs ->
            motion?.let { prefs[Keys.MOTION_ENABLED] = it }
            pocket?.let { prefs[Keys.POCKET_ENABLED] = it }
            charger?.let { prefs[Keys.CHARGER_ENABLED] = it }
            pickup?.let { prefs[Keys.PICKUP_ENABLED] = it }
            wifi?.let { prefs[Keys.WIFI_ALERT_ENABLED] = it }
            sim?.let { prefs[Keys.SIM_ALERT_ENABLED] = it }
        }
    }

    suspend fun updateAlarmConfig(
        motionSensitivity: SensitivityLevel? = null,
        pocketSensitivity: SensitivityLevel? = null,
        pickupSensitivity: SensitivityLevel? = null,
        delaySeconds: Int? = null,
        volumePercent: Int? = null,
        vibrationEnabled: Boolean? = null,
        flashlightEnabled: Boolean? = null,
        soundType: AlarmSoundType? = null,
        ringDurationSeconds: Int? = null
    ) {
        context.securityDataStore.edit { prefs ->
            motionSensitivity?.let { prefs[Keys.MOTION_SENSITIVITY] = it.name }
            pocketSensitivity?.let { prefs[Keys.POCKET_SENSITIVITY] = it.name }
            pickupSensitivity?.let { prefs[Keys.PICKUP_SENSITIVITY] = it.name }
            delaySeconds?.let { prefs[Keys.ALARM_DELAY_SECONDS] = it }
            volumePercent?.let { prefs[Keys.ALARM_VOLUME_PERCENT] = it.coerceIn(20, 100) }
            vibrationEnabled?.let { prefs[Keys.VIBRATION_ENABLED] = it }
            flashlightEnabled?.let { prefs[Keys.FLASHLIGHT_ENABLED] = it }
            soundType?.let { prefs[Keys.ALARM_SOUND_TYPE] = it.name }
            ringDurationSeconds?.let { prefs[Keys.RING_DURATION_SECONDS] = it }
        }
    }

    suspend fun setSecurityPin(pin: String) {
        val salt = PinHasher.generateSalt()
        val hash = PinHasher.hashPin(pin, salt)
        context.securityDataStore.edit { prefs ->
            prefs[Keys.PIN_SALT] = salt
            prefs[Keys.PIN_HASH] = hash
            prefs[Keys.PIN_ENABLED] = true
            prefs[Keys.FAILED_PIN_ATTEMPTS] = 0
        }
    }

    suspend fun disableSecurityPin() {
        context.securityDataStore.edit { prefs ->
            prefs[Keys.PIN_ENABLED] = false
            prefs[Keys.PIN_HASH] = ""
            prefs[Keys.PIN_SALT] = ""
        }
    }

    suspend fun recordFailedPinAttempt(): Int {
        var updated = 0
        context.securityDataStore.edit { prefs ->
            updated = (prefs[Keys.FAILED_PIN_ATTEMPTS] ?: 0) + 1
            prefs[Keys.FAILED_PIN_ATTEMPTS] = updated
        }
        return updated
    }

    suspend fun resetFailedPinAttempts() {
        context.securityDataStore.edit { it[Keys.FAILED_PIN_ATTEMPTS] = 0 }
    }

    suspend fun setIntruderAlertEnabled(enabled: Boolean) {
        context.securityDataStore.edit { it[Keys.INTRUDER_ALERT_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.securityDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.securityDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setPermissionsPrompted(prompted: Boolean) {
        context.securityDataStore.edit { it[Keys.PERMISSIONS_PROMPTED] = prompted }
    }

    suspend fun setLastWifiSignature(signature: String) {
        context.securityDataStore.edit { it[Keys.LAST_WIFI_SIGNATURE] = signature }
    }

    suspend fun setLastSimReadyState(ready: Boolean) {
        context.securityDataStore.edit { it[Keys.LAST_SIM_READY_STATE] = ready }
    }

    suspend fun saveLocalRecoveryInfo(
        emergencyContactName: String,
        emergencyContactPhone: String,
        recoveryEmail: String,
        lostPhoneMessage: String,
        recoveryInstructions: String,
        lostModeEnabled: Boolean
    ) {
        context.securityDataStore.edit { prefs ->
            prefs[Keys.EMERGENCY_CONTACT_NAME] = emergencyContactName.trim().take(80)
            prefs[Keys.EMERGENCY_CONTACT_PHONE] = emergencyContactPhone.trim().take(30)
            prefs[Keys.RECOVERY_EMAIL] = recoveryEmail.trim().take(120)
            prefs[Keys.LOST_PHONE_MESSAGE] = lostPhoneMessage.trim().take(300)
            prefs[Keys.RECOVERY_INSTRUCTIONS] = recoveryInstructions.trim().take(500)
            prefs[Keys.LOST_MODE_ENABLED_LOCAL] = lostModeEnabled
        }
    }

    suspend fun setSelectedPlanWire(wire: String) {
        context.securityDataStore.edit { it[Keys.SELECTED_PLAN_WIRE] = wire }
    }

    suspend fun clearAllLocalData() {
        context.securityDataStore.edit { it.clear() }
    }
}
