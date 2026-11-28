package com.example

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.AlarmReason
import com.example.alarm.AlarmUiState
import com.example.database.LocalSecurityEventEntity
import com.example.database.PinHasher
import com.example.database.SecurityDatabase
import com.example.database.SecuritySettings
import com.example.database.firestore.UserSecurityProfile
import com.example.protection.BatteryTelemetry
import com.example.protection.DeviceTelemetryHelper
import com.example.sensors.SensorCapabilities
import com.example.ui.PermissionSnapshot
import com.example.ui.UiState
import com.example.ui.screens.AlarmScreen
import com.example.ui.screens.FindPhoneScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PrivacyCenterScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AntiTheftGuardTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun read_app_name_from_context() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Anti-Theft Guard", context.getString(R.string.app_name))
    }

    @Test
    fun room_dao_inserts_and_observes_security_events() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SecurityDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.localSecurityDao()
            dao.insertEvent(
                LocalSecurityEventEntity(
                    eventType = "CHARGER_ALARM",
                    severity = "CRITICAL",
                    title = "Charger Disconnected",
                    details = "Cable unplugged while armed"
                )
            )
            val events = dao.observeEvents().first()
            assertEquals(1, events.size)
            assertEquals("Charger Disconnected", events.first().title)
        } finally {
            db.close()
        }
    }

    @Test
    fun security_advisor_scores_settings_and_recovery_info() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SecuritySettings(pinEnabled = true, motionEnabled = true)
        val profile = UserSecurityProfile(emergencyContactPhone = "+15551234")
        val report = DeviceTelemetryHelper.evaluateSecurityAdvisor(
            context = context,
            settings = settings,
            profile = profile,
            capabilities = SensorCapabilities(hasAccelerometer = true)
        )
        assertTrue(report.score >= 50)
        assertTrue(report.recommendations.first { it.id == "pin" }.resolved)
        assertTrue(report.recommendations.first { it.id == "recovery" }.resolved)
    }

    @Test
    fun home_screen_renders_unprotected_and_triggers_activate() {
        var activated = false
        val settings = SecuritySettings(protectionArmed = false, motionEnabled = true, chargerEnabled = true)
        val report = DeviceTelemetryHelper.evaluateSecurityAdvisor(
            ApplicationProvider.getApplicationContext(),
            settings,
            null,
            SensorCapabilities(hasAccelerometer = true)
        )

        composeRule.setContent {
            AntiTheftGuardTheme {
                HomeScreen(
                    settings = settings,
                    battery = BatteryTelemetry(percent = 85, isCharging = true),
                    advisorReport = report,
                    latestEvent = null,
                    onActivateProtection = { activated = true },
                    onStopProtection = { true },
                    onNavigateMotion = {},
                    onNavigateFindPhone = {},
                    onNavigateCharger = {},
                    onNavigatePocket = {},
                    onNavigateHistory = {},
                    onNavigateSettings = {},
                    onNavigateAdvisor = {},
                    contentPadding = PaddingValues(0.dp)
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Your Phone Is Not Protected").assertIsDisplayed()
        composeRule.onNodeWithTag("primary_protection_action_button").performClick()
        assertTrue(activated)
    }

    @Test
    fun alarm_screen_verifies_pin_pad_entry() {
        val salt = PinHasher.generateSalt()
        val hash = PinHasher.hashPin("4826", salt)
        val settings = SecuritySettings(pinEnabled = true, pinSalt = salt, pinHash = hash)
        var verified = false

        composeRule.setContent {
            AntiTheftGuardTheme {
                AlarmScreen(
                    alarmState = AlarmUiState(
                        isActive = true,
                        reason = AlarmReason.CHARGER,
                        detailMessage = "Cable removed"
                    ),
                    settings = settings,
                    onVerifyPin = { entered ->
                        verified = PinHasher.verifyPin(entered, salt, hash)
                        verified
                    },
                    onStopWithoutPin = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pin_key_4").performScrollTo().performClick()
        composeRule.onNodeWithTag("pin_key_8").performScrollTo().performClick()
        composeRule.onNodeWithTag("pin_key_2").performScrollTo().performClick()
        composeRule.onNodeWithTag("pin_key_6").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(verified)
    }

    @Test
    fun local_mode_find_phone_and_settings_render_without_account() {
        composeRule.setContent {
            AntiTheftGuardTheme {
                FindPhoneScreen(
                    isSignedIn = false,
                    isOnline = true,
                    isLocating = false,
                    currentDeviceId = "dev_test",
                    cachedLocation = null,
                    devicesState = UiState.Success(emptyList()),
                    onLocateNow = {},
                    onOpenMaps = { _, _ -> },
                    onOpenDirections = { _, _ -> },
                    onOpenRingPhone = {},
                    onOpenLostMode = {},
                    onRemoteRingDevice = {},
                    onSignInError = {},
                    contentPadding = PaddingValues(0.dp)
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("locate_phone_button").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun settings_screen_renders_local_testing_mode_without_account() {
        composeRule.setContent {
            AntiTheftGuardTheme {
                SettingsScreen(
                    isSignedIn = false,
                    userEmail = "",
                    userName = "Local Mode",
                    settings = SecuritySettings(),
                    profile = null,
                    onThemeChange = {},
                    onOpenPinSetup = {},
                    onOpenHistory = {},
                    onOpenAdvisor = {},
                    onOpenPrivacy = {},
                    onOpenPremium = {},
                    onSignInError = {},
                    onSignOut = {},
                    contentPadding = PaddingValues(0.dp)
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Local Testing Mode").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun default_theme_is_light_and_privacy_center_displays_play_policy_controls() {
        assertEquals(ThemeMode.LIGHT, SecuritySettings().themeMode)

        composeRule.setContent {
            AntiTheftGuardTheme {
                PrivacyCenterScreen(
                    isSignedIn = false,
                    snapshot = PermissionSnapshot(
                        notificationsGranted = true,
                        locationGranted = false,
                        ignoringBatteryOpt = false,
                        dndPolicyAccess = false,
                        simLabel = "SIM Ready"
                    ),
                    onBack = {},
                    onRefreshSnapshot = {},
                    onOpenSystemSettings = {},
                    onClearLocalHistory = {},
                    onClearCachedLocation = {},
                    onResetAllLocalData = {},
                    onDeleteCloudData = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("In-App Privacy Policy").assertIsDisplayed()
        composeRule.onNodeWithTag("clear_cached_location_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("reset_local_data_button").performScrollTo().assertIsDisplayed()
    }
}
