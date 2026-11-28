package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.database.LocalSecurityEventEntity
import com.example.database.SecuritySettings
import com.example.protection.BatteryTelemetry
import com.example.protection.SecurityAdvisorReport
import com.example.ui.components.PinVerificationDialog
import com.example.ui.components.QuickFeatureCard
import com.example.ui.components.StatusPill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    settings: SecuritySettings,
    battery: BatteryTelemetry,
    advisorReport: SecurityAdvisorReport,
    latestEvent: LocalSecurityEventEntity?,
    onActivateProtection: () -> Unit,
    onStopProtection: (String?) -> Boolean,
    onNavigateMotion: () -> Unit,
    onNavigateFindPhone: () -> Unit,
    onNavigateCharger: () -> Unit,
    onNavigatePocket: () -> Unit,
    onNavigateHistory: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateAdvisor: () -> Unit,
    contentPadding: PaddingValues
) {
    var showDisarmPinDialog by remember { mutableStateOf(false) }

    val armed = settings.protectionArmed
    val statusColor by animateColorAsState(
        targetValue = if (armed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        label = "statusColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "shield_glow")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (armed) 1.09f else 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val activeModes = remember(settings) {
        buildList {
            if (settings.motionEnabled) add("Motion Detection")
            if (settings.chargerEnabled) add("Charger Protection")
            if (settings.pocketEnabled) add("Pocket Protection")
            if (settings.pickupEnabled) add("Pickup Alert")
            if (settings.simAlertEnabled) add("SIM Alert")
            if (settings.wifiAlertEnabled) add("Wi-Fi Alert")
        }
    }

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
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Bar with Logo, Name, Status & Settings Shortcut
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = "Anti-Theft Guard Logo",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Anti-Theft Guard",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (armed) "Monitoring Active" else "Standby Mode",
                        style = MaterialTheme.typography.bodySmall,
                        color = statusColor
                    )
                }
                IconButton(
                    onClick = onNavigateHistory,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = "Security History",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                IconButton(
                    onClick = onNavigateSettings,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Hero Protection Shield Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(
                    width = 1.5.dp,
                    color = if (armed) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    statusColor.copy(alpha = 0.12f),
                                    MaterialTheme.colorScheme.surfaceContainer
                                )
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    StatusPill(
                        text = if (armed) "ACTIVE GUARD" else "UNPROTECTED",
                        containerColor = if (armed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                        contentColor = if (armed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        icon = if (armed) Icons.Filled.CheckCircle else Icons.Filled.Warning
                    )

                    // Circular Shield Button
                    Box(
                        modifier = Modifier.size(164.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(158.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(statusColor.copy(alpha = if (armed) 0.18f else 0.08f))
                        )
                        Surface(
                            onClick = {
                                if (armed) {
                                    if (settings.pinEnabled) {
                                        showDisarmPinDialog = true
                                    } else {
                                        onStopProtection(null)
                                    }
                                } else {
                                    onActivateProtection()
                                }
                            },
                            shape = CircleShape,
                            color = if (armed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(3.dp, statusColor),
                            shadowElevation = if (armed) 12.dp else 4.dp,
                            modifier = Modifier
                                .size(134.dp)
                                .testTag("hero_protection_toggle_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (armed) Icons.Filled.Lock else Icons.Filled.Shield,
                                    contentDescription = if (armed) "Stop Protection" else "Activate Protection",
                                    tint = if (armed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(58.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = if (armed) "Your Phone Is Protected" else "Your Phone Is Not Protected",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("home_protection_status_text")
                    )

                    Button(
                        onClick = {
                            if (armed) {
                                if (settings.pinEnabled) {
                                    showDisarmPinDialog = true
                                } else {
                                    onStopProtection(null)
                                }
                            } else {
                                onActivateProtection()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("primary_protection_action_button"),
                        shape = MaterialTheme.shapes.large,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (armed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primary,
                            contentColor = if (armed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text(
                            text = if (armed) "STOP PROTECTION" else "ACTIVATE PROTECTION",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (activeModes.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            activeModes.forEach { mode ->
                                StatusPill(
                                    text = mode,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (armed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    icon = Icons.Filled.CheckCircle
                                )
                            }
                        }
                    }
                }
            }

            // Quick Access 2x2 Grid
            Text(
                text = "Quick Protection & Finder",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickFeatureCard(
                    title = "Anti-Theft Alarm",
                    subtitle = "Detect suspicious movement",
                    icon = Icons.Filled.Sensors,
                    accentColor = MaterialTheme.colorScheme.primary,
                    isActive = settings.motionEnabled,
                    tag = "quick_card_motion",
                    onClick = onNavigateMotion,
                    modifier = Modifier.weight(1f)
                )
                QuickFeatureCard(
                    title = "Find My Phone",
                    subtitle = "Locate missing device",
                    icon = Icons.Filled.LocationOn,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    isActive = true,
                    tag = "quick_card_find_phone",
                    onClick = onNavigateFindPhone,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickFeatureCard(
                    title = "Charger Guard",
                    subtitle = "Detect cable disconnect",
                    icon = Icons.Filled.BatteryChargingFull,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    isActive = settings.chargerEnabled,
                    tag = "quick_card_charger",
                    onClick = onNavigateCharger,
                    modifier = Modifier.weight(1f)
                )
                QuickFeatureCard(
                    title = "Pocket Guard",
                    subtitle = "Detect pocket removal",
                    icon = Icons.Filled.PhonelinkLock,
                    accentColor = MaterialTheme.colorScheme.primary,
                    isActive = settings.pocketEnabled,
                    tag = "quick_card_pocket",
                    onClick = onNavigatePocket,
                    modifier = Modifier.weight(1f)
                )
            }

            // Battery & Security Advisor Compact Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(onClick = onNavigateCharger),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (battery.isCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                            contentDescription = "Battery",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "${battery.percent}% • ${battery.healthLabel}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = battery.chargeSource,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Card(
                    modifier = Modifier
                        .weight(1f)
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(onClick = onNavigateAdvisor)
                        .testTag("home_advisor_card"),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Security Score",
                            tint = if (advisorReport.score >= 80) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Score ${advisorReport.score}%",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Security Advisor",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Latest Security Activity Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable(onClick = onNavigateHistory)
                    .testTag("home_latest_activity_card"),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = latestEvent?.title ?: "No Recent Security Alerts",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val subtitle = if (latestEvent != null) {
                            val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
                            "${fmt.format(Date(latestEvent.timestampMillis))} • ${latestEvent.details}"
                        } else {
                            "Arm protection or tap here to view security history."
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }

    if (showDisarmPinDialog) {
        PinVerificationDialog(
            title = "Enter Security PIN",
            subtitle = "Verify your 4-digit PIN to stop protection.",
            onDismiss = { showDisarmPinDialog = false },
            onVerify = { pin -> onStopProtection(pin) }
        )
    }
}
