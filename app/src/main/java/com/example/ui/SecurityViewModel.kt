package com.example.ui

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.AlarmController
import com.example.alarm.AlarmForegroundService
import com.example.alarm.AlarmReason
import com.example.alarm.AlarmUiState
import com.example.database.AlarmSoundType
import com.example.database.LocalLocationCacheEntity
import com.example.database.LocalSecurityDao
import com.example.database.LocalSecurityEventEntity
import com.example.database.PinHasher
import com.example.database.SecuritySettings
import com.example.database.SensitivityLevel
import com.example.database.SettingsDataStore
import com.example.database.firestore.PremiumPlan
import com.example.database.firestore.SecurityCloudRepository
import com.example.database.firestore.SecurityEventDoc
import com.example.database.firestore.SecurityEventType
import com.example.database.firestore.TrackedDevice
import com.example.database.firestore.UserSecurityProfile
import com.example.location.LocationFinderManager
import com.example.notifications.NotificationChannels
import com.example.protection.BatteryTelemetry
import com.example.protection.DeviceTelemetryHelper
import com.example.protection.ProtectionForegroundService
import com.example.protection.SecurityAdvisorReport
import com.example.sensors.SensorCapabilities
import com.example.sensors.SensorMonitorEngine
import com.example.sensors.SensorTelemetry
import com.example.ui.theme.ThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class DeviceSystemBridge(private val appContext: Context) {
    fun startProtectionService() = ProtectionForegroundService.start(appContext)
    fun stopProtectionService() = ProtectionForegroundService.stop(appContext)
    fun startAlarmService(reason: AlarmReason, detail: String, delaySec: Int = 0, autoStopSec: Int? = null) =
        AlarmForegroundService.start(appContext, reason, detail, delaySec, autoStopSec)
    fun stopAllAlarms() = AlarmController.stopAll(appContext)
    fun tryStopWithPin(pin: String, settings: SecuritySettings, onWrong: () -> Unit, onOk: () -> Unit): Boolean =
        AlarmController.tryStopWithPin(appContext, pin, settings, onWrong, onOk)
    fun readBattery(): BatteryTelemetry = DeviceTelemetryHelper.readBatteryTelemetry(appContext)
    fun isOnline(): Boolean = DeviceTelemetryHelper.isNetworkOnline(appContext)
    fun simStateLabel(): String = DeviceTelemetryHelper.simStateLabel(appContext)
    fun hasNotificationPerm(): Boolean = DeviceTelemetryHelper.hasNotificationPermission(appContext)
    fun hasLocationPerm(): Boolean = DeviceTelemetryHelper.hasLocationPermission(appContext)
    fun isIgnoringBatteryOpt(): Boolean = DeviceTelemetryHelper.isIgnoringBatteryOptimizations(appContext)
    fun hasDndPolicyAccess(): Boolean {
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        return nm?.isNotificationPolicyAccessGranted == true
    }
    fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", appContext.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            appContext.startActivity(intent)
        } catch (_: Exception) {
        }
    }
    fun openDndAccessSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            appContext.startActivity(intent)
        } catch (_: Exception) {
        }
    }
    fun evaluateAdvisor(
        settings: SecuritySettings,
        profile: UserSecurityProfile?,
        capabilities: SensorCapabilities
    ): SecurityAdvisorReport = DeviceTelemetryHelper.evaluateSecurityAdvisor(appContext, settings, profile, capabilities)
}

class SecurityViewModel(
    private val settingsStore: SettingsDataStore,
    private val localDao: LocalSecurityDao,
    private val cloudRepo: SecurityCloudRepository,
    private val sensorEngine: SensorMonitorEngine,
    private val locationManager: LocationFinderManager,
    private val systemBridge: DeviceSystemBridge,
    val currentUserId: String?,
    private val userDisplayName: String,
    private val userEmail: String
) : ViewModel() {

    val isSignedIn: Boolean = !currentUserId.isNullOrBlank()

    val settings: StateFlow<SecuritySettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, SecuritySettings())

    val alarmState: StateFlow<AlarmUiState> = AlarmController.state
    val sensorTelemetry: StateFlow<SensorTelemetry> = sensorEngine.telemetry
    val sensorCapabilities: SensorCapabilities = sensorEngine.capabilities

    val localEvents: StateFlow<List<LocalSecurityEventEntity>> = localDao.observeEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val lastKnownLocation: StateFlow<LocalLocationCacheEntity?> = localDao.observeLastKnownLocation()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val profileState: StateFlow<UiState<UserSecurityProfile?>> = if (currentUserId.isNullOrBlank()) {
        settings.map { local ->
            UiState.Success<UserSecurityProfile?>(
                UserSecurityProfile(
                    userId = "local",
                    displayName = userDisplayName,
                    emergencyContactName = local.emergencyContactName,
                    emergencyContactPhone = local.emergencyContactPhone,
                    recoveryEmail = local.recoveryEmail,
                    lostPhoneMessage = local.lostPhoneMessage,
                    recoveryInstructions = local.recoveryInstructions,
                    premiumActive = local.selectedPlanWire != PremiumPlan.FREE.wireValue,
                    premiumPlan = local.selectedPlanWire
                )
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(null))
    } else {
        cloudRepo.observeProfile(currentUserId)
            .map<UserSecurityProfile?, UiState<UserSecurityProfile?>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w("SecurityVM", "Profile stream error", root)
                emit(UiState.Error(root.message ?: "Unable to load security profile"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    }

    val devicesState: StateFlow<UiState<List<TrackedDevice>>> = if (currentUserId.isNullOrBlank()) {
        flowOf<UiState<List<TrackedDevice>>>(UiState.Success(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))
    } else {
        cloudRepo.observeDevices(currentUserId)
            .map<List<TrackedDevice>, UiState<List<TrackedDevice>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w("SecurityVM", "Devices stream error", root)
                emit(UiState.Error(root.message ?: "Unable to load tracked devices"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    }

    val cloudEventsState: StateFlow<UiState<List<SecurityEventDoc>>> = if (currentUserId.isNullOrBlank()) {
        flowOf<UiState<List<SecurityEventDoc>>>(UiState.Success(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))
    } else {
        cloudRepo.observeSecurityEvents(currentUserId)
            .map<List<SecurityEventDoc>, UiState<List<SecurityEventDoc>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w("SecurityVM", "Events stream error", root)
                emit(UiState.Error(root.message ?: "Unable to load cloud history"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    }

    private val _batteryTelemetry = MutableStateFlow(systemBridge.readBattery())
    val batteryTelemetry: StateFlow<BatteryTelemetry> = _batteryTelemetry.asStateFlow()

    private val _isOnline = MutableStateFlow(systemBridge.isOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _currentDeviceId = MutableStateFlow("")
    val currentDeviceId: StateFlow<String> = _currentDeviceId.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isLocating = MutableStateFlow(false)
    val isLocating: StateFlow<Boolean> = _isLocating.asStateFlow()

    private var handlingRemoteRing = false

    val advisorReport: StateFlow<SecurityAdvisorReport> = combine(settings, profileState) { s, p ->
        val profile = (p as? UiState.Success)?.data
        systemBridge.evaluateAdvisor(s, profile, sensorCapabilities)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        systemBridge.evaluateAdvisor(SecuritySettings(), null, sensorCapabilities)
    )

    init {
        viewModelScope.launch {
            val devId = settingsStore.getOrCreateDeviceId()
            _currentDeviceId.value = devId
            if (!currentUserId.isNullOrBlank()) {
                cloudRepo.ensureUserProfileExists(userDisplayName, userEmail)
                syncCurrentDeviceToCloud(devId)

                // Listen to current device doc for cloud Remote Ring requests
                cloudRepo.observeCurrentDevice(currentUserId, devId)
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                        if (fsError == null && error is CancellationException) throw error
                        Log.w("SecurityVM", "Current device listener error", fsError ?: error)
                    }
                    .collect { device ->
                        if (device != null && device.remoteRingRequested && !handlingRemoteRing) {
                            handlingRemoteRing = true
                            val ringDuration = settings.value.ringDurationSeconds
                            systemBridge.startAlarmService(
                                reason = AlarmReason.REMOTE_RING,
                                detail = "Remote ring triggered from your Google account.",
                                delaySec = 0,
                                autoStopSec = ringDuration
                            )
                            cloudRepo.requestRemoteRing(devId, false)
                            recordEvent(
                                eventType = SecurityEventType.REMOTE_RING,
                                title = "Remote Ring Activated",
                                details = "Triggered remotely for $ringDuration seconds."
                            )
                            delay(1500L)
                            handlingRemoteRing = false
                        }
                    }
            }
        }

        // Periodic lightweight telemetry refresh while UI is active
        viewModelScope.launch {
            while (true) {
                _batteryTelemetry.value = systemBridge.readBattery()
                _isOnline.value = systemBridge.isOnline()
                delay(8000L)
            }
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun postBanner(msg: String) {
        _statusBanner.value = msg
    }

    fun refreshDeviceTelemetry() {
        _batteryTelemetry.value = systemBridge.readBattery()
        _isOnline.value = systemBridge.isOnline()
        val devId = _currentDeviceId.value
        if (devId.isNotBlank() && isSignedIn) {
            viewModelScope.launch { syncCurrentDeviceToCloud(devId) }
        }
    }

    private suspend fun syncCurrentDeviceToCloud(devId: String) {
        if (currentUserId.isNullOrBlank()) return
        val bat = systemBridge.readBattery()
        val online = systemBridge.isOnline()
        val armed = settingsStore.settingsFlow.first().protectionArmed
        val cachedLoc = localDao.getLastKnownLocation()
        cloudRepo.upsertCurrentDevice(
            deviceId = devId,
            batteryPercent = bat.percent,
            charging = bat.isCharging,
            networkOnline = online,
            protectionActive = armed,
            latitude = cachedLoc?.latitude,
            longitude = cachedLoc?.longitude,
            accuracyMeters = cachedLoc?.accuracyMeters?.toDouble(),
            updateLocationTimestamp = false
        )
    }

    fun activateProtection() {
        val current = settings.value
        if (!current.motionEnabled && !current.pocketEnabled && !current.chargerEnabled && !current.pickupEnabled) {
            _statusBanner.value = "Enable at least one protection mode before arming."
            return
        }
        viewModelScope.launch {
            settingsStore.setProtectionArmed(true)
            systemBridge.startProtectionService()
            val devId = _currentDeviceId.value
            if (devId.isNotBlank()) syncCurrentDeviceToCloud(devId)
            recordEvent(
                eventType = SecurityEventType.PROTECTION_ARMED,
                title = "Protection Armed",
                details = "Active modes calibrated and monitoring."
            )
            _statusBanner.value = "Phone protection activated."
        }
    }

    fun disarmProtection(enteredPin: String? = null): Boolean {
        val current = settings.value
        if (current.pinEnabled) {
            val pin = enteredPin ?: ""
            if (!PinHasher.verifyPin(pin, current.pinSalt, current.pinHash)) {
                viewModelScope.launch {
                    val count = settingsStore.recordFailedPinAttempt()
                    recordEvent(
                        eventType = SecurityEventType.WRONG_PIN,
                        title = "Failed Disarm PIN Attempt",
                        details = "Incorrect PIN entered while attempting to stop protection (attempt #$count)."
                    )
                }
                return false
            }
        }
        viewModelScope.launch {
            settingsStore.setProtectionArmed(false)
            settingsStore.resetFailedPinAttempts()
            systemBridge.stopProtectionService()
            systemBridge.stopAllAlarms()
            val devId = _currentDeviceId.value
            if (devId.isNotBlank()) syncCurrentDeviceToCloud(devId)
            recordEvent(
                eventType = SecurityEventType.PROTECTION_DISARMED,
                title = "Protection Stopped",
                details = "Protection disarmed by owner."
            )
            _statusBanner.value = "Protection stopped."
        }
        return true
    }

    fun verifyActiveAlarmPin(enteredPin: String): Boolean {
        val current = settings.value
        return systemBridge.tryStopWithPin(
            pin = enteredPin,
            settings = current,
            onWrong = {
                viewModelScope.launch {
                    val count = settingsStore.recordFailedPinAttempt()
                    recordEvent(
                        eventType = SecurityEventType.WRONG_PIN,
                        title = "Wrong Alarm PIN Attempt",
                        details = "Failed PIN entered during active alarm (total failed: $count)."
                    )
                }
            },
            onOk = {
                viewModelScope.launch {
                    settingsStore.setProtectionArmed(false)
                    settingsStore.resetFailedPinAttempts()
                    systemBridge.stopProtectionService()
                    val devId = _currentDeviceId.value
                    if (devId.isNotBlank()) syncCurrentDeviceToCloud(devId)
                    recordEvent(
                        eventType = SecurityEventType.PROTECTION_DISARMED,
                        title = "Alarm Stopped with PIN",
                        details = "Owner verified security PIN and stopped the siren."
                    )
                }
            }
        )
    }

    fun stopNonPinAlarmOrCountdown() {
        systemBridge.stopAllAlarms()
    }

    fun toggleMode(
        motion: Boolean? = null,
        pocket: Boolean? = null,
        charger: Boolean? = null,
        pickup: Boolean? = null,
        wifi: Boolean? = null,
        sim: Boolean? = null
    ) {
        viewModelScope.launch {
            settingsStore.setModeToggle(motion, pocket, charger, pickup, wifi, sim)
        }
    }

    fun updateAlarmConfig(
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
        viewModelScope.launch {
            settingsStore.updateAlarmConfig(
                motionSensitivity = motionSensitivity,
                pocketSensitivity = pocketSensitivity,
                pickupSensitivity = pickupSensitivity,
                delaySeconds = delaySeconds,
                volumePercent = volumePercent,
                vibrationEnabled = vibrationEnabled,
                flashlightEnabled = flashlightEnabled,
                soundType = soundType,
                ringDurationSeconds = ringDurationSeconds
            )
        }
    }

    fun startSensorCalibrationPreview() {
        sensorEngine.startPreviewCalibration()
    }

    fun stopSensorPreview() {
        if (!settings.value.protectionArmed) {
            sensorEngine.stopMonitoring()
        }
    }

    fun saveSecurityPin(pin: String) {
        viewModelScope.launch {
            settingsStore.setSecurityPin(pin)
            _statusBanner.value = "4-digit security PIN saved."
        }
    }

    fun disableSecurityPin() {
        viewModelScope.launch {
            settingsStore.disableSecurityPin()
            _statusBanner.value = "Security PIN disabled."
        }
    }

    fun setIntruderAlertEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setIntruderAlertEnabled(enabled)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsStore.setThemeMode(mode)
        }
    }

    fun markOnboardingCompleted() {
        viewModelScope.launch {
            settingsStore.setOnboardingCompleted(true)
        }
    }

    fun markPermissionsPrompted() {
        viewModelScope.launch {
            settingsStore.setPermissionsPrompted(true)
        }
    }

    fun triggerLocalRing() {
        val duration = settings.value.ringDurationSeconds
        systemBridge.startAlarmService(
            reason = AlarmReason.LOCAL_RING,
            detail = "Ringing phone for $duration seconds.",
            delaySec = 0,
            autoStopSec = duration
        )
    }

    fun triggerEmergencySos() {
        systemBridge.startAlarmService(
            reason = AlarmReason.SOS,
            detail = "Manual Emergency SOS siren triggered by user.",
            delaySec = 0
        )
        viewModelScope.launch {
            recordEvent(
                eventType = SecurityEventType.MANUAL_SOS,
                title = "Emergency SOS Activated",
                details = "Manual SOS siren started from dashboard."
            )
        }
    }

    fun triggerRemoteRingOnDevice(deviceId: String) {
        if (!isSignedIn) {
            _statusBanner.value = "Sign in with Google to send remote ring commands across devices."
            return
        }
        viewModelScope.launch {
            val result = cloudRepo.requestRemoteRing(deviceId, true)
            if (result.isSuccess) {
                _statusBanner.value = "Remote ring signal sent to device."
                recordEvent(
                    eventType = SecurityEventType.REMOTE_RING,
                    title = "Remote Ring Requested",
                    details = "Sent ring command to device $deviceId."
                )
            } else {
                _statusBanner.value = "Failed to send remote ring: ${result.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun fetchAndSyncLocation() {
        if (!systemBridge.hasLocationPerm()) {
            _statusBanner.value = "Location permission is required to locate your phone."
            return
        }
        viewModelScope.launch {
            _isLocating.value = true
            val fix = locationManager.fetchFreshLocation()
            _isLocating.value = false
            if (fix == null) {
                _statusBanner.value = "Unable to obtain GPS fix right now. Ensure device location is ON."
                return@launch
            }
            val devId = _currentDeviceId.value
            if (!fix.isFromCache) {
                if (isSignedIn && devId.isNotBlank() && systemBridge.isOnline()) {
                    val bat = systemBridge.readBattery()
                    cloudRepo.upsertCurrentDevice(
                        deviceId = devId,
                        batteryPercent = bat.percent,
                        charging = bat.isCharging,
                        networkOnline = true,
                        protectionActive = settings.value.protectionArmed,
                        latitude = fix.latitude,
                        longitude = fix.longitude,
                        accuracyMeters = fix.accuracyMeters.toDouble(),
                        updateLocationTimestamp = true
                    )
                }
                recordEvent(
                    eventType = SecurityEventType.LOCATION_UPDATE,
                    title = "Location Updated",
                    details = "Accuracy ±${fix.accuracyMeters.toInt()}m (${fix.providerName})",
                    latitude = fix.latitude,
                    longitude = fix.longitude
                )
            }
            _statusBanner.value = if (fix.isFromCache) {
                "Showing offline last known location."
            } else {
                "Location updated (±${fix.accuracyMeters.toInt()} m)."
            }
        }
    }

    fun openMaps(latitude: Double, longitude: Double) {
        if (!locationManager.openLocationInMaps(latitude, longitude)) {
            _statusBanner.value = "No map application installed to open coordinates."
        }
    }

    fun openDirections(latitude: Double, longitude: Double) {
        if (!locationManager.openDirectionsToPhone(latitude, longitude)) {
            _statusBanner.value = "No navigation application installed."
        }
    }

    fun saveRecoveryInfo(
        emergencyName: String,
        emergencyPhone: String,
        recoveryEmail: String,
        lostMessage: String,
        instructions: String,
        enableLostModeOnCurrentDevice: Boolean
    ) {
        viewModelScope.launch {
            settingsStore.saveLocalRecoveryInfo(
                emergencyContactName = emergencyName,
                emergencyContactPhone = emergencyPhone,
                recoveryEmail = recoveryEmail,
                lostPhoneMessage = lostMessage,
                recoveryInstructions = instructions,
                lostModeEnabled = enableLostModeOnCurrentDevice
            )
            if (!isSignedIn) {
                _statusBanner.value = "Recovery information saved on this device."
                return@launch
            }
            val res = cloudRepo.updateRecoveryProfile(
                emergencyContactName = emergencyName,
                emergencyContactPhone = emergencyPhone,
                recoveryEmail = recoveryEmail,
                lostPhoneMessage = lostMessage,
                recoveryInstructions = instructions
            )
            val devId = _currentDeviceId.value
            if (devId.isNotBlank()) {
                cloudRepo.updateLostMode(devId, enableLostModeOnCurrentDevice, lostMessage)
            }
            _statusBanner.value = if (res.isSuccess) {
                "Recovery information saved to your secure account."
            } else {
                "Saved locally. Cloud update failed: ${res.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun selectPremiumPlan(plan: PremiumPlan) {
        viewModelScope.launch {
            settingsStore.setSelectedPlanWire(plan.wireValue)
            if (!isSignedIn) {
                _statusBanner.value = "Plan preference set to ${plan.title} (local testing mode)."
                return@launch
            }
            val res = cloudRepo.updatePlanSelection(plan)
            _statusBanner.value = if (res.isSuccess) {
                "Plan preference updated to ${plan.title}."
            } else {
                "Unable to update plan: ${res.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun clearLocalHistory() {
        viewModelScope.launch {
            localDao.clearEvents()
            _statusBanner.value = "Local device history cleared."
        }
    }

    fun clearCachedLocation() {
        viewModelScope.launch {
            localDao.clearCachedLocation()
            _statusBanner.value = "Cached last known location cleared from this device."
        }
    }

    fun resetAllLocalData() {
        viewModelScope.launch {
            systemBridge.stopProtectionService()
            systemBridge.stopAllAlarms()
            localDao.clearEvents()
            localDao.clearCachedLocation()
            settingsStore.clearAllLocalData()
            settingsStore.setOnboardingCompleted(true)
            settingsStore.setPermissionsPrompted(true)
            _statusBanner.value = "All local settings, PIN, location cache, and logs have been reset."
        }
    }

    fun deleteCloudDataAndSignOut(onAfterDelete: () -> Unit) {
        if (!isSignedIn) {
            _statusBanner.value = "No cloud account connected."
            return
        }
        viewModelScope.launch {
            val res = cloudRepo.deleteUserCloudData()
            if (res.isSuccess) {
                localDao.clearCachedLocation()
                _statusBanner.value = "Your cloud profile, devices, and event history have been deleted."
                onAfterDelete()
            } else {
                _statusBanner.value = "Failed to delete cloud data: ${res.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun permissionSnapshot(): PermissionSnapshot {
        return PermissionSnapshot(
            notificationsGranted = systemBridge.hasNotificationPerm(),
            locationGranted = systemBridge.hasLocationPerm(),
            ignoringBatteryOpt = systemBridge.isIgnoringBatteryOpt(),
            dndPolicyAccess = systemBridge.hasDndPolicyAccess(),
            simLabel = systemBridge.simStateLabel()
        )
    }

    fun openSystemAppSettings() = systemBridge.openAppSettings()
    fun openDndSettings() = systemBridge.openDndAccessSettings()

    private suspend fun recordEvent(
        eventType: SecurityEventType,
        title: String,
        details: String,
        latitude: Double? = null,
        longitude: Double? = null
    ) {
        localDao.insertEvent(
            LocalSecurityEventEntity(
                eventType = eventType.name,
                severity = eventType.defaultSeverity.name,
                title = title,
                details = details,
                latitude = latitude,
                longitude = longitude
            )
        )
        val devId = _currentDeviceId.value.ifBlank { "primary_device" }
        if (isSignedIn && systemBridge.isOnline()) {
            cloudRepo.appendSecurityEvent(
                deviceId = devId,
                eventType = eventType,
                title = title,
                details = details,
                latitude = latitude,
                longitude = longitude
            )
        }
    }
}

data class PermissionSnapshot(
    val notificationsGranted: Boolean,
    val locationGranted: Boolean,
    val ignoringBatteryOpt: Boolean,
    val dndPolicyAccess: Boolean,
    val simLabel: String
)
