package com.example.alarm

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.database.AlarmSoundType
import com.example.database.PinHasher
import com.example.database.SecuritySettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class AlarmReason(val title: String, val subtitle: String, val requiresPin: Boolean) {
    MOTION("Motion Alarm Triggered", "Suspicious device movement detected while armed.", true),
    POCKET("Pocket Removal Alarm", "Phone was removed from pocket or bag.", true),
    CHARGER("Charger Disconnected!", "Power cable was unplugged while protected.", true),
    PICKUP("Unauthorized Pickup!", "Device was lifted from its resting surface.", true),
    REMOTE_RING("Remote Finder Ring", "Remote ring requested from your Google account.", false),
    LOCAL_RING("Find My Phone Ring", "Ringing device to help you locate it nearby.", false),
    SOS("Emergency SOS Siren", "Manual emergency alert activated.", false)
}

data class AlarmUiState(
    val isActive: Boolean = false,
    val isCountdown: Boolean = false,
    val countdownRemainingSec: Int = 0,
    val elapsedActiveSec: Int = 0,
    val reason: AlarmReason = AlarmReason.MOTION,
    val detailMessage: String = "",
    val flashlightBlinking: Boolean = false,
    val wrongPinAttempts: Int = 0,
    val pinErrorMessage: String? = null
)

object AlarmController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow(AlarmUiState())
    val state: StateFlow<AlarmUiState> = _state.asStateFlow()

    private var soundEngine: AlarmSoundEngine? = null
    private var countdownJob: Job? = null
    private var timerJob: Job? = null
    private var torchJob: Job? = null
    private var vibrator: Vibrator? = null
    private var torchCameraId: String? = null
    private var cameraManager: CameraManager? = null

    fun triggerWithOptionalCountdown(
        context: Context,
        reason: AlarmReason,
        detail: String,
        settings: SecuritySettings,
        delaySeconds: Int = 0,
        autoStopAfterSeconds: Int? = null,
        onActivated: () -> Unit = {}
    ) {
        if (_state.value.isActive || _state.value.isCountdown) return

        val appCtx = context.applicationContext
        if (delaySeconds > 0 && reason.requiresPin) {
            countdownJob?.cancel()
            _state.value = AlarmUiState(
                isActive = false,
                isCountdown = true,
                countdownRemainingSec = delaySeconds,
                reason = reason,
                detailMessage = detail,
                wrongPinAttempts = 0,
                pinErrorMessage = null
            )
            countdownJob = scope.launch {
                for (remaining in delaySeconds downTo 1) {
                    _state.value = _state.value.copy(countdownRemainingSec = remaining)
                    delay(1000L)
                }
                startFullAlarm(appCtx, reason, detail, settings, autoStopAfterSeconds)
                onActivated()
            }
        } else {
            startFullAlarm(appCtx, reason, detail, settings, autoStopAfterSeconds)
            onActivated()
        }
    }

    private fun startFullAlarm(
        context: Context,
        reason: AlarmReason,
        detail: String,
        settings: SecuritySettings,
        autoStopAfterSeconds: Int?
    ) {
        countdownJob?.cancel()
        val chosenSound = if (reason == AlarmReason.LOCAL_RING || reason == AlarmReason.REMOTE_RING) {
            AlarmSoundType.CHIME_ALERT
        } else {
            settings.alarmSoundType
        }

        if (soundEngine == null) {
            soundEngine = AlarmSoundEngine(context)
        }
        soundEngine?.startAlarmTone(chosenSound, settings.alarmVolumePercent)

        if (settings.vibrationEnabled) {
            startVibration(context)
        }

        val canBlinkTorch = settings.flashlightEnabled &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
        if (canBlinkTorch) {
            startTorchBlinking(context)
        }

        _state.value = AlarmUiState(
            isActive = true,
            isCountdown = false,
            countdownRemainingSec = 0,
            elapsedActiveSec = 0,
            reason = reason,
            detailMessage = detail,
            flashlightBlinking = canBlinkTorch,
            wrongPinAttempts = 0,
            pinErrorMessage = null
        )

        timerJob?.cancel()
        timerJob = scope.launch {
            var elapsed = 0
            while (_state.value.isActive) {
                delay(1000L)
                elapsed++
                _state.value = _state.value.copy(elapsedActiveSec = elapsed)
                if (autoStopAfterSeconds != null && elapsed >= autoStopAfterSeconds) {
                    stopAll(context)
                    break
                }
            }
        }
    }

    fun tryStopWithPin(
        context: Context,
        enteredPin: String,
        settings: SecuritySettings,
        onWrongPin: () -> Unit,
        onDisarmed: () -> Unit
    ): Boolean {
        if (!settings.pinEnabled || !_state.value.reason.requiresPin) {
            stopAll(context)
            onDisarmed()
            return true
        }
        return if (PinHasher.verifyPin(enteredPin, settings.pinSalt, settings.pinHash)) {
            stopAll(context)
            onDisarmed()
            true
        } else {
            val attempts = _state.value.wrongPinAttempts + 1
            _state.value = _state.value.copy(
                wrongPinAttempts = attempts,
                pinErrorMessage = "Incorrect PIN ($attempts failed attempt${if (attempts > 1) "s" else ""})"
            )
            onWrongPin()
            false
        }
    }

    fun cancelCountdownOrStopNonPin(context: Context) {
        if (_state.value.isCountdown || !_state.value.reason.requiresPin) {
            stopAll(context)
        }
    }

    fun stopAll(context: Context) {
        countdownJob?.cancel()
        countdownJob = null
        timerJob?.cancel()
        timerJob = null
        torchJob?.cancel()
        torchJob = null

        soundEngine?.stopAlarmTone()
        stopVibration()
        setTorchOff()

        _state.value = AlarmUiState()
        AlarmForegroundService.stop(context.applicationContext)
    }

    private fun startVibration(context: Context) {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return

        vibrator = vib
        if (!vib.hasVibrator()) return
        val pattern = longArrayOf(0, 500, 250, 500, 250)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            @Suppress("DEPRECATION")
            vib.vibrate(pattern, 0)
        }
    }

    private fun stopVibration() {
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null
    }

    private fun startTorchBlinking(context: Context) {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        cameraManager = cm
        torchCameraId = try {
            cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            null
        }
        val camId = torchCameraId ?: return
        torchJob?.cancel()
        torchJob = scope.launch {
            var on = false
            while (_state.value.isActive) {
                on = !on
                try {
                    cm.setTorchMode(camId, on)
                } catch (_: Exception) {
                    break
                }
                delay(320L)
            }
            try {
                cm.setTorchMode(camId, false)
            } catch (_: Exception) {
            }
        }
    }

    private fun setTorchOff() {
        val camId = torchCameraId ?: return
        try {
            cameraManager?.setTorchMode(camId, false)
        } catch (_: Exception) {
        }
    }
}
