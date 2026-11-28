package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.authentication.GoogleSignInButton
import com.example.database.LocalSecurityEventEntity
import com.example.database.SecuritySettings
import com.example.database.firestore.PremiumPlan
import com.example.database.firestore.SecurityEventDoc
import com.example.database.firestore.UserSecurityProfile
import com.example.protection.SecurityAdvisorReport
import com.example.ui.PermissionSnapshot
import com.example.ui.UiState
import com.example.ui.components.InfoDisclosureBanner
import com.example.ui.components.LocationDisclosureDialog
import com.example.ui.components.SecurityTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.ThemeMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    isSignedIn: Boolean,
    userEmail: String,
    userName: String,
    settings: SecuritySettings,
    profile: UserSecurityProfile?,
    onThemeChange: (ThemeMode) -> Unit,
    onOpenPinSetup: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAdvisor: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenPremium: () -> Unit,
    onSignInError: (String) -> Unit,
    onSignOut: () -> Unit,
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
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Account Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isSignedIn) userName.ifBlank { "Google Account" } else "Local Testing Mode",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (isSignedIn) userEmail.ifBlank { "Signed in" } else "Running without an account • On-device storage",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = PremiumPlan.fromWire(profile?.premiumPlan).title,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Appearance Theme
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("App Theme", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeChange(mode) },
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                }
            }

            SettingsNavTile(
                title = "Security PIN & Intruder Alert",
                subtitle = if (settings.pinEnabled) "PIN active" else "Configure 4-digit PIN",
                icon = Icons.Filled.Lock,
                tag = "settings_pin_tile",
                onClick = onOpenPinSetup
            )
            SettingsNavTile(
                title = "Security Event History",
                subtitle = "Alarm triggers, wrong PIN logs, SIM & Wi-Fi alerts",
                icon = Icons.Filled.History,
                tag = "settings_history_tile",
                onClick = onOpenHistory
            )
            SettingsNavTile(
                title = "Security Advisor",
                subtitle = "Audit device lock screen, permissions & sensor health",
                icon = Icons.Filled.Shield,
                tag = "settings_advisor_tile",
                onClick = onOpenAdvisor
            )
            SettingsNavTile(
                title = "Privacy Policy & Data Safety",
                subtitle = "Play Store privacy disclosures, permissions & data deletion",
                icon = Icons.Filled.PrivacyTip,
                tag = "settings_privacy_tile",
                onClick = onOpenPrivacy
            )
            SettingsNavTile(
                title = "Anti-Theft Guard Plans",
                subtitle = "Compare Free Protection and Premium Shield",
                icon = Icons.Filled.Star,
                tag = "settings_premium_tile",
                onClick = onOpenPremium
            )

            if (isSignedIn) {
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("sign_out_button"),
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out (Switch to Local Mode)")
                }
            } else {
                GoogleSignInButton(
                    onAuthSuccess = {},
                    onAuthError = onSignInError
                )
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SettingsNavTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun SecurityHistoryScreen(
    localEvents: List<LocalSecurityEventEntity>,
    cloudEventsState: UiState<List<SecurityEventDoc>>,
    onBack: () -> Unit,
    onClearLocal: () -> Unit
) {
    val cloudEvents = (cloudEventsState as? UiState.Success)?.data.orEmpty()
    val fmt = remember { SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()) }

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
            SecurityTopBar(
                title = "Security History",
                onBack = onBack,
                trailingAction = {
                    if (localEvents.isNotEmpty()) {
                        TextButton(onClick = onClearLocal) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }
                }
            )

            if (localEvents.isEmpty() && cloudEvents.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No security events recorded yet.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (localEvents.isNotEmpty()) {
                        item {
                            Text("On-Device Audit Log", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        items(localEvents, key = { "loc_${it.localId}" }) { evt ->
                            HistoryEventCard(
                                title = evt.title,
                                details = evt.details,
                                severity = evt.severity,
                                timestampText = fmt.format(Date(evt.timestampMillis))
                            )
                        }
                    }
                    if (cloudEvents.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(6.dp))
                            Text("Cloud Synced Events", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        items(cloudEvents, key = { "cloud_${it.id}" }) { evt ->
                            val dateText = evt.createdAt?.toDate()?.let { fmt.format(it) } ?: "Pending sync"
                            HistoryEventCard(
                                title = evt.title,
                                details = evt.details,
                                severity = evt.severity,
                                timestampText = dateText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryEventCard(
    title: String,
    details: String,
    severity: String,
    timestampText: String
) {
    val sevColor = when (severity) {
        "CRITICAL" -> MaterialTheme.colorScheme.error
        "WARNING" -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, sevColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(timestampText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SecurityAdvisorScreen(
    report: SecurityAdvisorReport,
    onBack: () -> Unit,
    onOpenPinSetup: () -> Unit,
    onOpenLostMode: () -> Unit,
    onOpenPrivacy: () -> Unit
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
            SecurityTopBar(title = "Security Advisor", onBack = onBack)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Overall Readiness Score", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${report.score}%", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }

                report.recommendations.forEach { rec ->
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (rec.resolved) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                contentDescription = null,
                                tint = if (rec.resolved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.title, style = MaterialTheme.typography.titleSmall)
                                Text(rec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!rec.resolved && rec.actionLabel != null) {
                                TextButton(
                                    onClick = {
                                        when (rec.id) {
                                            "pin" -> onOpenPinSetup()
                                            "recovery" -> onOpenLostMode()
                                            else -> onOpenPrivacy()
                                        }
                                    }
                                ) {
                                    Text(rec.actionLabel)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PrivacyCenterScreen(
    isSignedIn: Boolean,
    snapshot: PermissionSnapshot,
    onBack: () -> Unit,
    onRefreshSnapshot: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onClearLocalHistory: () -> Unit,
    onClearCachedLocation: () -> Unit,
    onResetAllLocalData: () -> Unit,
    onDeleteCloudData: () -> Unit
) {
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onRefreshSnapshot() }
    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onRefreshSnapshot() }
    var showLocationDisclosure by remember { mutableStateOf(false) }
    var showResetLocalConfirm by remember { mutableStateOf(false) }
    var showDeleteCloudConfirm by remember { mutableStateOf(false) }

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
            SecurityTopBar(title = "Privacy Policy & Safety", onBack = onBack)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InfoDisclosureBanner(
                    text = "Google Play Data Safety Commitment: Anti-Theft Guard contains no ads, no third-party analytics SDKs, and never sells or shares user data. Sensor monitoring runs strictly on-device."
                )

                // Privacy Policy Card
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("In-App Privacy Policy", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "1. On-Device Sensors: Accelerometer, gyroscope, and proximity sensors are processed in real time in memory to detect theft movement. Sensor readings are never recorded or uploaded.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "2. Foreground Location: Coarse/fine location is accessed only when you tap Locate or during an active alarm to display map coordinates and cache your Last Known Location on-device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "3. Optional Cloud Account: Running without an account stores everything strictly on your device. If you sign in with Google, your recovery profile, device telemetry, and event logs are isolated to your Firebase UID.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "4. Permissions Minimized: We do not request Camera, Contacts, Microphone, Call Logs, SMS, Storage/Media, or Background Location permissions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                PermissionStatusRow("Notifications (Android 13+)", snapshot.notificationsGranted) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                PermissionStatusRow("Foreground Location (Find My Phone)", snapshot.locationGranted) {
                    showLocationDisclosure = true
                }
                PermissionStatusRow("Battery Optimization Bypass", snapshot.ignoringBatteryOpt) {
                    onOpenSystemSettings()
                }
                PermissionStatusRow("Do Not Disturb Policy Access", snapshot.dndPolicyAccess) {
                    onOpenSystemSettings()
                }

                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Telephony Privacy Notice", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "SIM Status: ${snapshot.simLabel}. In compliance with Android privacy limits, we never read SIM serial numbers (ICCID) or phone numbers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "Data Controls & Deletion",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )

                OutlinedButton(
                    onClick = onOpenSystemSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Open Android App Permission Settings")
                }

                OutlinedButton(
                    onClick = onClearCachedLocation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("clear_cached_location_button")
                ) {
                    Text("Clear Cached Location")
                }

                OutlinedButton(
                    onClick = onClearLocalHistory,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("clear_local_logs_button")
                ) {
                    Text("Clear On-Device Security Logs")
                }

                OutlinedButton(
                    onClick = { showResetLocalConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("reset_local_data_button")
                ) {
                    Text("Reset All Local App Data")
                }

                if (isSignedIn) {
                    Button(
                        onClick = { showDeleteCloudConfirm = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("delete_cloud_data_button")
                    ) {
                        Text("Delete Cloud Data & Sign Out")
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showLocationDisclosure) {
        LocationDisclosureDialog(
            onAccept = {
                showLocationDisclosure = false
                locLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            },
            onDismiss = { showLocationDisclosure = false }
        )
    }

    if (showResetLocalConfirm) {
        AlertDialog(
            onDismissRequest = { showResetLocalConfirm = false },
            title = { Text("Reset All Local Data?") },
            text = { Text("This clears your local security PIN, cached GPS coordinates, recovery message, and on-device event logs.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetLocalConfirm = false
                        onResetAllLocalData()
                    }
                ) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetLocalConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteCloudConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteCloudConfirm = false },
            title = { Text("Delete Cloud Account Data?") },
            text = { Text("This permanently deletes your recovery profile, synced devices, and cloud event history from Firebase and signs you out.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteCloudConfirm = false
                        onDeleteCloudData()
                    }
                ) { Text("Delete & Sign Out") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteCloudConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (granted) {
                StatusPill("Granted", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary)
            } else {
                TextButton(onClick = onAction) { Text("Enable") }
            }
        }
    }
}

@Composable
fun PremiumScreen(
    currentPlan: PremiumPlan,
    onBack: () -> Unit,
    onSelectPlan: (PremiumPlan) -> Unit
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
            SecurityTopBar(title = "Premium Shield Plans", onBack = onBack)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                InfoDisclosureBanner(
                    text = "Commercial billing requires a published Google Play Console merchant profile. Selecting a plan below updates your cloud tier preference for evaluation; no real payment is charged in this build."
                )

                PremiumPlan.entries.forEach { plan ->
                    val selected = plan == currentPlan
                    val features = when (plan) {
                        PremiumPlan.FREE -> listOf("Motion, Charger & Basic Pocket Guard", "Manual SOS & Local History", "Basic GPS Find My Phone")
                        PremiumPlan.MONTHLY -> listOf("All 6 Anti-Theft Modes + Custom Sirens", "Multi-Device Cloud Remote Ring", "Extended Cloud History & Recovery")
                        PremiumPlan.YEARLY -> listOf("All Monthly Guard features", "Save 48% annually", "Priority multi-device recovery")
                        PremiumPlan.LIFETIME -> listOf("One-time unlock across your Google account", "All future protection modules", "Ad-free experience")
                    }

                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(plan.title, style = MaterialTheme.typography.titleMedium)
                                Text(plan.priceLabel, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            features.forEach { feat ->
                                Text("• $feat", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { onSelectPlan(plan) },
                                enabled = !selected,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("select_plan_${plan.wireValue}")
                            ) {
                                Text(if (selected) "Current Plan" else "Select ${plan.title}")
                            }
                        }
                    }
                }
            }
        }
    }
}
