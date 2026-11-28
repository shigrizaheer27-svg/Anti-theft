package com.example.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.example.database.SensitivityLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sqrt

data class SensorCapabilities(
    val hasAccelerometer: Boolean = false,
    val hasGyroscope: Boolean = false,
    val hasProximity: Boolean = false,
    val proximityMaxRangeCm: Float = 5f
)

data class SensorTelemetry(
    val accelMagnitude: Float = 9.81f,
    val linearDelta: Float = 0f,
    val gyroRate: Float = 0f,
    val proximityCm: Float = 5f,
    val isCovered: Boolean = false,
    val isCalibrating: Boolean = false,
    val calibrationProgress: Float = 1f,
    val baselineGravity: Float = 9.81f
)

enum class SensorTriggerKind {
    MOTION,
    POCKET_REMOVAL,
    UNAUTHORIZED_PICKUP
}

class SensorMonitorEngine(context: Context) : SensorEventListener {

    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroscope: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val proximitySensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)

    val capabilities = SensorCapabilities(
        hasAccelerometer = accelerometer != null,
        hasGyroscope = gyroscope != null,
        hasProximity = proximitySensor != null,
        proximityMaxRangeCm = proximitySensor?.maximumRange ?: 5f
    )

    private val _telemetry = MutableStateFlow(SensorTelemetry())
    val telemetry: StateFlow<SensorTelemetry> = _telemetry.asStateFlow()

    private var monitorMotion = false
    private var monitorPocket = false
    private var monitorPickup = false
    private var motionSensitivity = SensitivityLevel.MEDIUM
    private var pocketSensitivity = SensitivityLevel.MEDIUM
    private var pickupSensitivity = SensitivityLevel.MEDIUM

    private var onTriggerCallback: ((SensorTriggerKind, String) -> Unit)? = null

    private var calibratingSamples = mutableListOf<Float>()
    private var baselineMagnitude = SensorManager.GRAVITY_EARTH
    private var isCalibrating = false
    private var lastAccelMag = SensorManager.GRAVITY_EARTH
    private var lastGyroRate = 0f
    private var pocketWasCovered = false
    private var pocketArmedAfterCover = false
    private var sustainedMotionHits = 0
    private var sustainedPickupHits = 0
    private var armedTimestampMs = 0L
    private var lastTriggerMs = 0L
    private var isListening = false

    fun updateConfiguration(
        motion: Boolean,
        pocket: Boolean,
        pickup: Boolean,
        motionSens: SensitivityLevel,
        pocketSens: SensitivityLevel,
        pickupSens: SensitivityLevel
    ) {
        monitorMotion = motion
        monitorPocket = pocket
        monitorPickup = pickup
        motionSensitivity = motionSens
        pocketSensitivity = pocketSens
        pickupSensitivity = pickupSens
    }

    fun startMonitoring(
        calibrateFirst: Boolean = true,
        onTrigger: (SensorTriggerKind, String) -> Unit
    ) {
        onTriggerCallback = onTrigger
        sustainedMotionHits = 0
        sustainedPickupHits = 0
        pocketWasCovered = false
        pocketArmedAfterCover = false
        armedTimestampMs = System.currentTimeMillis()

        if (calibrateFirst) {
            beginCalibration()
        }

        if (!isListening) {
            accelerometer?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
            gyroscope?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
            proximitySensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
            isListening = true
        }
    }

    fun startPreviewCalibration() {
        startMonitoring(calibrateFirst = true) { _, _ -> }
    }

    fun beginCalibration() {
        calibratingSamples.clear()
        isCalibrating = true
        _telemetry.value = _telemetry.value.copy(isCalibrating = true, calibrationProgress = 0f)
    }

    fun stopMonitoring() {
        if (isListening) {
            sensorManager.unregisterListener(this)
            isListening = false
        }
        onTriggerCallback = null
        isCalibrating = false
        _telemetry.value = _telemetry.value.copy(isCalibrating = false, calibrationProgress = 1f)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val now = System.currentTimeMillis()
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val mag = sqrt(x * x + y * y + z * z)
                lastAccelMag = mag

                if (isCalibrating) {
                    calibratingSamples.add(mag)
                    val progress = (calibratingSamples.size / 25f).coerceIn(0f, 1f)
                    if (calibratingSamples.size >= 25) {
                        baselineMagnitude = calibratingSamples.average().toFloat()
                        isCalibrating = false
                    }
                    _telemetry.value = _telemetry.value.copy(
                        accelMagnitude = mag,
                        linearDelta = abs(mag - baselineMagnitude),
                        isCalibrating = isCalibrating,
                        calibrationProgress = progress,
                        baselineGravity = baselineMagnitude
                    )
                    return
                }

                val delta = abs(mag - baselineMagnitude)
                _telemetry.value = _telemetry.value.copy(
                    accelMagnitude = mag,
                    linearDelta = delta
                )

                // Grace settling period after arming
                if (now - armedTimestampMs < 2000L) return
                if (now - lastTriggerMs < 3000L) return

                if (monitorMotion) {
                    val threshold = when (motionSensitivity) {
                        SensitivityLevel.LOW -> 3.2f
                        SensitivityLevel.MEDIUM -> 1.8f
                        SensitivityLevel.HIGH -> 0.85f
                    }
                    if (delta > threshold || (capabilities.hasGyroscope && lastGyroRate > threshold * 0.9f)) {
                        sustainedMotionHits++
                        if (sustainedMotionHits >= 3) {
                            sustainedMotionHits = 0
                            lastTriggerMs = now
                            onTriggerCallback?.invoke(
                                SensorTriggerKind.MOTION,
                                "Movement delta %.2f m/s² detected".format(delta)
                            )
                            return
                        }
                    } else {
                        sustainedMotionHits = (sustainedMotionHits - 1).coerceAtLeast(0)
                    }
                }

                if (monitorPickup) {
                    val accelThreshold = when (pickupSensitivity) {
                        SensitivityLevel.LOW -> 3.6f
                        SensitivityLevel.MEDIUM -> 2.3f
                        SensitivityLevel.HIGH -> 1.3f
                    }
                    val gyroThreshold = when (pickupSensitivity) {
                        SensitivityLevel.LOW -> 2.4f
                        SensitivityLevel.MEDIUM -> 1.4f
                        SensitivityLevel.HIGH -> 0.7f
                    }
                    val pickupDetected = delta > accelThreshold &&
                        (!capabilities.hasGyroscope || lastGyroRate > gyroThreshold)
                    if (pickupDetected) {
                        sustainedPickupHits++
                        if (sustainedPickupHits >= 2) {
                            sustainedPickupHits = 0
                            lastTriggerMs = now
                            onTriggerCallback?.invoke(
                                SensorTriggerKind.UNAUTHORIZED_PICKUP,
                                "Sudden phone pickup detected (Δ%.2f m/s²)".format(delta)
                            )
                            return
                        }
                    } else {
                        sustainedPickupHits = (sustainedPickupHits - 1).coerceAtLeast(0)
                    }
                }
            }

            Sensor.TYPE_GYROSCOPE -> {
                val rx = event.values[0]
                val ry = event.values[1]
                val rz = event.values[2]
                val rate = sqrt(rx * rx + ry * ry + rz * rz)
                lastGyroRate = rate
                _telemetry.value = _telemetry.value.copy(gyroRate = rate)
            }

            Sensor.TYPE_PROXIMITY -> {
                val dist = event.values[0]
                val threshold = (capabilities.proximityMaxRangeCm * 0.6f).coerceAtMost(4f)
                val covered = dist < threshold
                _telemetry.value = _telemetry.value.copy(
                    proximityCm = dist,
                    isCovered = covered
                )
                if (!monitorPocket) return
                if (isCalibrating || now - armedTimestampMs < 1500L) {
                    if (covered) {
                        pocketWasCovered = true
                        pocketArmedAfterCover = true
                    }
                    return
                }

                if (covered) {
                    pocketWasCovered = true
                    pocketArmedAfterCover = true
                } else if (pocketWasCovered && pocketArmedAfterCover && now - lastTriggerMs > 3000L) {
                    val requiredMotion = when (pocketSensitivity) {
                        SensitivityLevel.LOW -> 2.2f
                        SensitivityLevel.MEDIUM -> 1.0f
                        SensitivityLevel.HIGH -> 0.2f
                    }
                    val currentDelta = abs(lastAccelMag - baselineMagnitude)
                    if (currentDelta >= requiredMotion || pocketSensitivity == SensitivityLevel.HIGH) {
                        pocketWasCovered = false
                        pocketArmedAfterCover = false
                        lastTriggerMs = now
                        onTriggerCallback?.invoke(
                            SensorTriggerKind.POCKET_REMOVAL,
                            "Proximity uncovered (${"%.1f".format(dist)} cm) with removal motion"
                        )
                    }
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
