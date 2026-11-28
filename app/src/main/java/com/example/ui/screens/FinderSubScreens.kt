package com.example.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.alarm.AlarmUiState
import com.example.database.SecuritySettings
import com.example.database.firestore.UserSecurityProfile
import com.example.ui.components.InfoDisclosureBanner
import com.example.ui.components.SecurityTopBar

@Composable
fun RingPhoneScreen(
    settings: SecuritySettings,
    alarmState: AlarmUiState,
    hasDndAccess: Boolean,
    onBack: () -> Unit,
    onDurationChange: (Int) -> Unit,
    onStartLocalRing: () -> Unit,
    onStopRing: () -> Unit,
    onOpenDndSettings: () -> Unit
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
            SecurityTopBar(title = "Ring My Phone", onBack = onBack)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = if (alarmState.isActive) "Ringing Device (${alarmState.elapsedActiveSec}s)" else "Ready to Ring",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "Plays a loud finder chime on the Alarm audio channel. Companion devices signed into your Google account can also trigger this remotely while online.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = if (alarmState.isActive) onStopRing else onStartLocalRing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("ring_phone_action_button"),
                            shape = MaterialTheme.shapes.large,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (alarmState.isActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                contentColor = if (alarmState.isActive) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (alarmState.isActive) "Stop Ringing" else "Ring My Phone Now")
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
                        Text("Ring Duration", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(15, 30, 60).forEach { sec ->
                                FilterChip(
                                    selected = settings.ringDurationSeconds == sec,
                                    onClick = { onDurationChange(sec) },
                                    label = { Text("${sec}s") }
                                )
                            }
                        }
                    }
                }

                InfoDisclosureBanner(
                    text = if (hasDndAccess) {
                        "Do Not Disturb access is granted. Alarm stream audio can ring clearly even when ringer mode is silenced."
                    } else {
                        "To ring at full volume when Do Not Disturb is active, grant Notification Policy access in Android Settings. Ordinary silent mode still allows Alarm-usage audio on most devices."
                    }
                )

                if (!hasDndAccess) {
                    OutlinedButton(
                        onClick = onOpenDndSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Open Do Not Disturb Access Settings")
                    }
                }
            }
        }
    }
}

@Composable
fun LostPhoneModeScreen(
    isSignedIn: Boolean,
    profile: UserSecurityProfile?,
    lostModeActiveOnThisDevice: Boolean,
    onBack: () -> Unit,
    onSaveRecovery: (String, String, String, String, String, Boolean) -> Unit
) {
    var contactName by remember(profile) { mutableStateOf(profile?.emergencyContactName ?: "") }
    var contactPhone by remember(profile) { mutableStateOf(profile?.emergencyContactPhone ?: "") }
    var recoveryEmail by remember(profile) { mutableStateOf(profile?.recoveryEmail ?: "") }
    var lostMessage by remember(profile) {
        mutableStateOf(
            profile?.lostPhoneMessage?.ifBlank { null }
                ?: "This phone is lost. Please contact the owner using the emergency contact details displayed here."
        )
    }
    var instructions by remember(profile) { mutableStateOf(profile?.recoveryInstructions ?: "") }
    var lostModeEnabled by remember(lostModeActiveOnThisDevice) { mutableStateOf(lostModeActiveOnThisDevice) }

    LaunchedEffect(profile) {
        if (profile != null) {
            contactName = profile.emergencyContactName
            contactPhone = profile.emergencyContactPhone
            recoveryEmail = profile.recoveryEmail
            if (profile.lostPhoneMessage.isNotBlank()) lostMessage = profile.lostPhoneMessage
            instructions = profile.recoveryInstructions
        }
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
            SecurityTopBar(title = "Lost Phone Recovery", onBack = onBack)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                InfoDisclosureBanner(
                    text = "Ordinary apps cannot force a system-wide factory reset or OS lock screen override without Device Admin / Enterprise management privileges. This mode syncs your recovery notice to the cloud and displays owner contact info."
                )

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
                        Icon(Icons.Filled.PhonelinkLock, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mark This Device as Lost", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Flags device in your cloud dashboard with your recovery message.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = lostModeEnabled,
                            onCheckedChange = { lostModeEnabled = it }
                        )
                    }
                }

                OutlinedTextField(
                    value = contactName,
                    onValueChange = { contactName = it.take(80) },
                    label = { Text("Emergency Contact Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = contactPhone,
                    onValueChange = { contactPhone = it.take(30) },
                    label = { Text("Emergency Contact Phone") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = recoveryEmail,
                    onValueChange = { recoveryEmail = it.take(120) },
                    label = { Text("Recovery Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lostMessage,
                    onValueChange = { lostMessage = it.take(300) },
                    label = { Text("Lost Phone Recovery Message") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it.take(500) },
                    label = { Text("Return Instructions (Optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                // Live Recovery Preview Card
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Recovery Card Preview", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                        Text(lostMessage, style = MaterialTheme.typography.bodyMedium)
                        if (contactPhone.isNotBlank() || contactName.isNotBlank()) {
                            Text(
                                text = "Contact: ${contactName.ifBlank { "Owner" }} (${contactPhone.ifBlank { "No phone" }})",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        if (recoveryEmail.isNotBlank()) {
                            Text("Email: $recoveryEmail", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Button(
                    onClick = {
                        onSaveRecovery(
                            contactName,
                            contactPhone,
                            recoveryEmail,
                            lostMessage,
                            instructions,
                            lostModeEnabled
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("save_recovery_info_button"),
                    shape = MaterialTheme.shapes.large
                ) {
                    Text(if (isSignedIn) "Save Recovery Info to Cloud" else "Save Recovery Info Locally")
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
