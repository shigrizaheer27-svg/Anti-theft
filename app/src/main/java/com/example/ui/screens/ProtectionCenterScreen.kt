package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DoNotTouch
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SimCardAlert
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.database.SecuritySettings
import com.example.protection.SecurityAdvisorReport
import com.example.sensors.SensorCapabilities

@Composable
fun ProtectionCenterScreen(
    settings: SecuritySettings,
    capabilities: SensorCapabilities,
    advisorReport: SecurityAdvisorReport,
    simStateLabel: String,
    onToggleMotion: (Boolean) -> Unit,
    onTogglePocket: (Boolean) -> Unit,
    onToggleCharger: (Boolean) -> Unit,
    onTogglePickup: (Boolean) -> Unit,
    onToggleWifi: (Boolean) -> Unit,
    onToggleSim: (Boolean) -> Unit,
    onOpenMotionConfig: () -> Unit,
    onOpenPocketConfig: () -> Unit,
    onOpenChargerConfig: () -> Unit,
    onOpenPinSetup: () -> Unit,
    onOpenAdvisor: () -> Unit,
    onTriggerSos: () -> Unit,
    contentPadding: PaddingValues
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(contentPadding),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Protection Center",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Enable one or more independent anti-theft modules. Tap any card to calibrate sensors or fine-tune alarm behavior.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 1. Motion Detection
            ProtectionModeCard(
                title = "Motion Detection Alarm",
                description = if (capabilities.hasAccelerometer) {
                    "Uses accelerometer & gyroscope (${settings.motionSensitivity.label}, ${settings.alarmDelaySeconds}s delay)."
                } else {
                    "Accelerometer unavailable on this device."
                },
                icon = Icons.Filled.Sensors,
                accentColor = MaterialTheme.colorScheme.primary,
                checked = settings.motionEnabled,
                enabled = capabilities.hasAccelerometer,
                switchTag = "switch_motion_mode",
                cardTag = "card_motion_config",
                onCheckedChange = onToggleMotion,
                onCardClick = onOpenMotionConfig
            )

            // 2. Pocket Removal
            ProtectionModeCard(
                title = "Pocket Removal Detection",
                description = if (capabilities.hasProximity) {
                    "Proximity + motion guard (${settings.pocketSensitivity.label} sensitivity)."
                } else {
                    "No hardware proximity sensor detected; motion fallback available in settings."
                },
                icon = Icons.Filled.PhonelinkLock,
                accentColor = MaterialTheme.colorScheme.primary,
                checked = settings.pocketEnabled,
                enabled = true,
                switchTag = "switch_pocket_mode",
                cardTag = "card_pocket_config",
                onCheckedChange = onTogglePocket,
                onCardClick = onOpenPocketConfig
            )

            // 3. Charger Disconnect
            ProtectionModeCard(
                title = "Charger Disconnect Alarm",
                description = "Sounds loud siren immediately if power cable is unplugged while armed.",
                icon = Icons.Filled.BatteryChargingFull,
                accentColor = MaterialTheme.colorScheme.tertiary,
                checked = settings.chargerEnabled,
                enabled = true,
                switchTag = "switch_charger_mode",
                cardTag = "card_charger_config",
                onCheckedChange = onToggleCharger,
                onCardClick = onOpenChargerConfig
            )

            // 4. Unauthorized Pickup
            ProtectionModeCard(
                title = "Unauthorized Pickup Alert",
                description = "Detects sudden lift and tilt off a desk while ignoring gentle surface vibrations.",
                icon = Icons.Filled.DoNotTouch,
                accentColor = MaterialTheme.colorScheme.secondary,
                checked = settings.pickupEnabled,
                enabled = capabilities.hasAccelerometer,
                switchTag = "switch_pickup_mode",
                cardTag = "card_pickup_config",
                onCheckedChange = onTogglePickup,
                onCardClick = onOpenMotionConfig
            )

            // 5. In-App Security PIN
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable(onClick = onOpenPinSetup)
                    .testTag("card_pin_protection"),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(
                    1.dp,
                    if (settings.pinEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Password,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "In-App PIN & Wrong PIN Alerts",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (settings.pinEnabled) {
                                "Active • ${settings.failedPinAttempts} failed attempt(s) logged"
                            } else {
                                "Tap to set a 4-digit PIN to lock alarm disarming"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onOpenPinSetup) {
                        Text(if (settings.pinEnabled) "Manage" else "Set PIN")
                    }
                }
            }

            // 6. SIM Change & Wi-Fi Change
            ProtectionModeCard(
                title = "SIM State Change Alert",
                description = "Current state: $simStateLabel. Logs and alerts when SIM becomes absent while armed.",
                icon = Icons.Filled.SimCardAlert,
                accentColor = MaterialTheme.colorScheme.tertiary,
                checked = settings.simAlertEnabled,
                enabled = true,
                switchTag = "switch_sim_mode",
                cardTag = "card_sim_mode",
                onCheckedChange = onToggleSim,
                onCardClick = onOpenAdvisor
            )

            ProtectionModeCard(
                title = "Wi-Fi Change Alert",
                description = "Notify if the device switches or loses its Wi-Fi network while protection is armed.",
                icon = Icons.Filled.Wifi,
                accentColor = MaterialTheme.colorScheme.secondary,
                checked = settings.wifiAlertEnabled,
                enabled = true,
                switchTag = "switch_wifi_mode",
                cardTag = "card_wifi_mode",
                onCheckedChange = onToggleWifi,
                onCardClick = onOpenAdvisor
            )

            // Security Advisor Banner & Emergency SOS
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable(onClick = onOpenAdvisor),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Security Advisor: ${advisorReport.score}% Ready",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Review permissions, lock screen & recovery readiness.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onOpenAdvisor) {
                        Text("Inspect")
                    }
                }
            }

            Button(
                onClick = onTriggerSos,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("emergency_sos_button"),
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Icon(Icons.Filled.Emergency, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Trigger Emergency SOS Siren", style = MaterialTheme.typography.labelLarge)
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ProtectionModeCard(
    title: String,
    description: String,
    icon: ImageVector,
    accentColor: Color,
    checked: Boolean,
    enabled: Boolean,
    switchTag: String,
    cardTag: String,
    onCheckedChange: (Boolean) -> Unit,
    onCardClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onCardClick)
            .testTag(cardTag),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            width = if (checked) 1.5.dp else 1.dp,
            color = if (checked) accentColor.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                modifier = Modifier.testTag(switchTag)
            )
        }
    }
}
