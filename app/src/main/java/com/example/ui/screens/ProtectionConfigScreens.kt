package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.database.AlarmSoundType
import com.example.database.SecuritySettings
import com.example.database.SensitivityLevel
import com.example.protection.BatteryTelemetry
import com.example.sensors.SensorCapabilities
import com.example.sensors.SensorTelemetry
import com.example.ui.components.EmbeddedPinPad
import com.example.ui.components.InfoDisclosureBanner
import com.example.ui.components.SecurityTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun MotionDetectionScreen(
    settings: SecuritySettings,
    telemetry: SensorTelemetry,
    capabilities: SensorCapabilities,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSensitivityChange: (SensitivityLevel) -> Unit,
    onDelayChange: (Int) -> Unit,
    onVolumeChange: (Int) -> Unit,
    onVibrationChange: (Boolean) -> Unit,
    onFlashlightChange: (Boolean) -> Unit,
    onSoundTypeChange: (AlarmSoundType) -> Unit,
    onStartCalibration: () -> Unit,
    onStopPreview: () -> Unit
) {
    LaunchedEffect(Unit) { onStartCalibration() }
    DisposableEffect(Unit) { onDispose { onStopPreview() } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
        ) {
            SecurityTopBar(title = "Motion & Alarm Setup", onBack = onBack)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable Motion Alarm", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Detect suspicious movement on tables or desks.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.motionEnabled,
                            onCheckedChange = onToggleEnabled,
                            enabled = capabilities.hasAccelerometer,
                            modifier = Modifier.testTag("motion_config_switch")
                        )
                    }
                }

                // Live Sensor Telemetry & Calibration Card
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Sensors, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Live Sensor Calibration", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "Accel Δ: ${"%.2f".format(telemetry.linearDelta)} m/s²  |  Gyro: ${"%.2f".format(telemetry.gyroRate)} rad/s",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (telemetry.isCalibrating) {
                            LinearProgressIndicator(
                                progress = { telemetry.calibrationProgress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("Keep phone flat while calibrating baseline…", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(
                            onClick = onStartCalibration,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("calibrate_motion_button")
                        ) {
                            Text("Calibrate Resting Surface")
                        }
                    }
                }

                // Sensitivity & Delay
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Motion Sensitivity", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SensitivityLevel.entries.forEach { level ->
                                FilterChip(
                                    selected = settings.motionSensitivity == level,
                                    onClick = { onSensitivityChange(level) },
                                    label = { Text(level.label) },
                                    modifier = Modifier.testTag("motion_sens_${level.name}")
                                )
                            }
                        }

                        Text("Alarm Delay", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 3, 5, 10).forEach { sec ->
                                FilterChip(
                                    selected = settings.alarmDelaySeconds == sec,
                                    onClick = { onDelayChange(sec) },
                                    label = { Text("${sec}s") },
                                    modifier = Modifier.testTag("alarm_delay_${sec}")
                                )
                            }
                        }
                    }
                }

                // Alarm Volume, Vibration, Torch, Sound Type
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Alarm Volume: ${settings.alarmVolumePercent}%", style = MaterialTheme.typography.titleSmall)
                        Slider(
                            value = settings.alarmVolumePercent.toFloat(),
                            onValueChange = { onVolumeChange(it.toInt()) },
                            valueRange = 20f..100f
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Continuous Vibration", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(checked = settings.vibrationEnabled, onCheckedChange = onVibrationChange)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Flashlight Strobe", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(checked = settings.flashlightEnabled, onCheckedChange = onFlashlightChange)
                        }

                        Text("Alarm Siren Tone", style = MaterialTheme.typography.titleSmall)
                        AlarmSoundType.entries.forEach { tone ->
                            FilterChip(
                                selected = settings.alarmSoundType == tone,
                                onClick = { onSoundTypeChange(tone) },
                                label = { Text("${tone.label} — ${tone.subtitle}") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PocketProtectionScreen(
    settings: SecuritySettings,
    telemetry: SensorTelemetry,
    capabilities: SensorCapabilities,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSensitivityChange: (SensitivityLevel) -> Unit,
    onStartCalibration: () -> Unit,
    onStopPreview: () -> Unit
) {
    LaunchedEffect(Unit) { onStartCalibration() }
    DisposableEffect(Unit) { onDispose { onStopPreview() } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
        ) {
            SecurityTopBar(title = "Pocket Protection", onBack = onBack)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!capabilities.hasProximity) {
                    InfoDisclosureBanner(
                        text = "This Android device does not report a hardware proximity sensor. Pocket removal detection cannot monitor light/distance occlusion on this hardware; use Motion or Pickup Detection instead."
                    )
                }

                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable Pocket Removal Alarm", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Monitors proximity transitions from covered to uncovered plus removal motion.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.pocketEnabled,
                            onCheckedChange = onToggleEnabled,
                            modifier = Modifier.testTag("pocket_config_switch")
                        )
                    }
                }

                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Proximity Sensor Live Status", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (capabilities.hasProximity) {
                                val stateLabel = if (telemetry.isCovered) "COVERED (In Pocket / Bag)" else "UNCOVERED"
                                "$stateLabel • ${"%.1f".format(telemetry.proximityCm)} cm"
                            } else {
                                "Hardware sensor unavailable"
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (telemetry.isCovered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onStartCalibration,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("Test & Calibrate Pocket Baseline")
                        }
                    }
                }

                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Pocket Sensitivity", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SensitivityLevel.entries.forEach { level ->
                                FilterChip(
                                    selected = settings.pocketSensitivity == level,
                                    onClick = { onSensitivityChange(level) },
                                    label = { Text(level.label) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChargerProtectionScreen(
    settings: SecuritySettings,
    battery: BatteryTelemetry,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onOpenPinSetup: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
        ) {
            SecurityTopBar(title = "Charger Protection", onBack = onBack)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Charger Disconnect Alarm", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Triggers loud siren immediately when power cable is unplugged.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.chargerEnabled,
                            onCheckedChange = onToggleEnabled,
                            modifier = Modifier.testTag("charger_config_switch")
                        )
                    }
                }

                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(
                        1.dp,
                        if (battery.isCharging) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.BatteryChargingFull,
                                contentDescription = null,
                                tint = if (battery.isCharging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (battery.isCharging) "Cable Connected (${battery.chargeSource})" else "Not Charging",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = "Level: ${battery.percent}%  •  Health: ${battery.healthLabel}  •  Temp: ${"%.1f".format(battery.temperatureC)}°C  •  ${battery.voltageMv} mV",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (settings.pinEnabled) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                contentDescription = null,
                                tint = if (settings.pinEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (settings.pinEnabled) "PIN Lock Active" else "PIN Lock Recommended",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Text(
                            text = if (settings.pinEnabled) {
                                "Thieves cannot silence the charger alarm without your 4-digit PIN."
                            } else {
                                "Set a 4-digit security PIN so only you can stop the charger disconnect siren."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onOpenPinSetup,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(if (settings.pinEnabled) "Change Security PIN" else "Configure Security PIN")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PinSetupScreen(
    settings: SecuritySettings,
    onBack: () -> Unit,
    onSavePin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onToggleIntruderAlert: (Boolean) -> Unit
) {
    var step by remember { mutableStateOf(1) }
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleIntruderAlert(granted)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
        ) {
            SecurityTopBar(title = "In-App Security PIN", onBack = onBack)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                InfoDisclosureBanner(
                    text = "This 4-digit PIN protects disarming and alarm silencing inside Anti-Theft Guard. Ordinary Android apps cannot monitor every OS lock-screen PIN attempt."
                )

                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (step == 1) {
                                if (settings.pinEnabled) "Enter New 4-Digit PIN" else "Create 4-Digit Security PIN"
                            } else {
                                "Confirm 4-Digit PIN"
                            },
                            style = MaterialTheme.typography.titleMedium
                        )

                        EmbeddedPinPad(
                            currentInput = if (step == 1) firstPin else confirmPin,
                            errorMessage = errorMsg,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onDigit = { digit ->
                                errorMsg = null
                                if (step == 1) {
                                    if (firstPin.length < 4) firstPin += digit
                                    if (firstPin.length == 4) step = 2
                                } else {
                                    if (confirmPin.length < 4) confirmPin += digit
                                    if (confirmPin.length == 4) {
                                        if (confirmPin == firstPin) {
                                            onSavePin(confirmPin)
                                            firstPin = ""
                                            confirmPin = ""
                                            step = 1
                                        } else {
                                            errorMsg = "PINs did not match. Try again."
                                            firstPin = ""
                                            confirmPin = ""
                                            step = 1
                                        }
                                    }
                                }
                            },
                            onBackspace = {
                                if (step == 1 && firstPin.isNotEmpty()) firstPin = firstPin.dropLast(1)
                                else if (step == 2 && confirmPin.isNotEmpty()) confirmPin = confirmPin.dropLast(1)
                            }
                        )
                    }
                }

                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wrong PIN Intruder Alert", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Logs timestamped failed in-app PIN attempts (${settings.failedPinAttempts} recorded). Optional camera permission enables disclosed intruder alerts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.intruderAlertEnabled,
                            onCheckedChange = { enable ->
                                if (enable) cameraLauncher.launch(Manifest.permission.CAMERA)
                                else onToggleIntruderAlert(false)
                            }
                        )
                    }
                }

                if (settings.pinEnabled) {
                    Button(
                        onClick = onDisablePin,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("disable_pin_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("Disable Security PIN")
                    }
                }
            }
        }
    }
}
