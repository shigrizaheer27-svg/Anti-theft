package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.alarm.AlarmUiState
import com.example.database.SecuritySettings
import com.example.ui.components.EmbeddedPinPad
import com.example.ui.components.StatusPill
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedDark
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun AlarmScreen(
    alarmState: AlarmUiState,
    settings: SecuritySettings,
    onVerifyPin: (String) -> Boolean,
    onStopWithoutPin: () -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    val requiresPin = alarmState.isActive && alarmState.reason.requiresPin && settings.pinEnabled

    BackHandler(enabled = true) {
        if (!requiresPin) {
            onStopWithoutPin()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "alarm_siren")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(380, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "siren_pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF3E0510),
                        Color(0xFF14060D),
                        Color(0xFF060D1A)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(110.dp)
                        .scale(pulse)
                        .clip(CircleShape)
                        .background(DangerRed.copy(alpha = 0.25f))
                        .border(2.5.dp, DangerRed, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (alarmState.isCountdown) Icons.Filled.Warning else Icons.Filled.NotificationsActive,
                        contentDescription = "Alarm Siren",
                        tint = Color.White,
                        modifier = Modifier.size(54.dp)
                    )
                }

                Text(
                    text = if (alarmState.isCountdown) {
                        "ALARM IN ${alarmState.countdownRemainingSec}s"
                    } else {
                        alarmState.reason.title.uppercase()
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("alarm_screen_title")
                )

                Text(
                    text = alarmState.detailMessage.ifBlank { alarmState.reason.subtitle },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFFFCFD6),
                    textAlign = TextAlign.Center
                )

                if (alarmState.isActive) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(
                            text = "${alarmState.elapsedActiveSec}s ACTIVE",
                            containerColor = DangerRedDark,
                            contentColor = Color.White
                        )
                        if (alarmState.flashlightBlinking) {
                            StatusPill(
                                text = "TORCH",
                                containerColor = DangerRedDark,
                                contentColor = Color.White,
                                icon = Icons.Filled.FlashlightOn
                            )
                        }
                        if (settings.vibrationEnabled) {
                            StatusPill(
                                text = "VIBRATING",
                                containerColor = DangerRedDark,
                                contentColor = Color.White,
                                icon = Icons.Filled.Vibration
                            )
                        }
                    }
                }
            }

            if (requiresPin) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1F0A14)),
                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Enter 4-Digit Security PIN to Stop",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        EmbeddedPinPad(
                            currentInput = pinInput,
                            errorMessage = alarmState.pinErrorMessage,
                            accentColor = DangerRed,
                            onDigit = { digit ->
                                if (pinInput.length < 4) {
                                    pinInput += digit
                                    if (pinInput.length == 4) {
                                        val ok = onVerifyPin(pinInput)
                                        if (!ok) pinInput = ""
                                    }
                                }
                            },
                            onBackspace = {
                                if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
                            },
                            onSubmit = {
                                val ok = onVerifyPin(pinInput)
                                if (!ok) pinInput = ""
                            }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (alarmState.isCountdown) {
                        Text(
                            text = "${alarmState.countdownRemainingSec}",
                            style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = Color.White
                        )
                    }
                    Button(
                        onClick = onStopWithoutPin,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .testTag("stop_alarm_button"),
                        shape = MaterialTheme.shapes.large,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = DangerRedDark
                        )
                    ) {
                        Text(
                            text = if (alarmState.isCountdown) "CANCEL ALARM" else "STOP ALARM",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
