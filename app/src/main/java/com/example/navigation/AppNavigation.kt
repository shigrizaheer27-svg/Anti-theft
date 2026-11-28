package com.example.navigation

import android.app.Application
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.AntiTheftApplication
import com.example.authentication.signOutUser
import com.example.database.firestore.PremiumPlan
import com.example.database.firestore.SecurityCloudRepository
import com.example.ui.DeviceSystemBridge
import com.example.ui.SecurityViewModel
import com.example.ui.UiState
import com.example.ui.screens.AlarmScreen
import com.example.ui.screens.ChargerProtectionScreen
import com.example.ui.screens.FindPhoneScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LostPhoneModeScreen
import com.example.ui.screens.MotionDetectionScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PermissionSetupScreen
import com.example.ui.screens.PinSetupScreen
import com.example.ui.screens.PocketProtectionScreen
import com.example.ui.screens.PremiumScreen
import com.example.ui.screens.PrivacyCenterScreen
import com.example.ui.screens.ProtectionCenterScreen
import com.example.ui.screens.RingPhoneScreen
import com.example.ui.screens.SecurityAdvisorScreen
import com.example.ui.screens.SecurityHistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

object AppRoutes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val PERMISSIONS = "permissions"
    const val HOME = "home"
    const val PROTECTION = "protection"
    const val FIND_PHONE = "find_phone"
    const val SETTINGS = "settings"
    const val MOTION_CONFIG = "motion_config"
    const val POCKET_CONFIG = "pocket_config"
    const val CHARGER_CONFIG = "charger_config"
    const val PIN_SETUP = "pin_setup"
    const val RING_PHONE = "ring_phone"
    const val LOST_MODE = "lost_mode"
    const val HISTORY = "history"
    const val ADVISOR = "advisor"
    const val PRIVACY = "privacy"
    const val PREMIUM = "premium"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val firebaseReady = remember(context) {
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
    }
    var currentUser by remember(firebaseReady) {
        mutableStateOf(if (firebaseReady) runCatching { Firebase.auth.currentUser }.getOrNull() else null)
    }

    DisposableEffect(firebaseReady) {
        val auth = if (firebaseReady) runCatching { Firebase.auth }.getOrNull() else null
        if (auth == null) {
            onDispose {}
        } else {
            val listener = FirebaseAuth.AuthStateListener { a ->
                currentUser = a.currentUser
            }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        }
    }

    val user = currentUser
    key(user?.uid ?: "local_guest") {
        AppContent(
            currentUserId = user?.uid,
            userDisplayName = user?.displayName ?: "Local Mode",
            userEmail = user?.email ?: ""
        )
    }
}

@Composable
private fun AppContent(
    currentUserId: String?,
    userDisplayName: String,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: SecurityViewModel = viewModel(
        key = currentUserId ?: "local_guest",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as AntiTheftApplication
                val cloudRepo = SecurityCloudRepository(app)
                SecurityViewModel(
                    settingsStore = app.settingsStore,
                    localDao = app.securityDatabase.localSecurityDao(),
                    cloudRepo = cloudRepo,
                    sensorEngine = app.sensorEngine,
                    locationManager = app.locationManager,
                    systemBridge = DeviceSystemBridge(app),
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail
                )
            }
        }
    )

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val alarmState by viewModel.alarmState.collectAsStateWithLifecycle()
    val sensorTelemetry by viewModel.sensorTelemetry.collectAsStateWithLifecycle()
    val battery by viewModel.batteryTelemetry.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isLocating by viewModel.isLocating.collectAsStateWithLifecycle()
    val currentDeviceId by viewModel.currentDeviceId.collectAsStateWithLifecycle()
    val localEvents by viewModel.localEvents.collectAsStateWithLifecycle()
    val cachedLocation by viewModel.lastKnownLocation.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
    val cloudEventsState by viewModel.cloudEventsState.collectAsStateWithLifecycle()
    val advisorReport by viewModel.advisorReport.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBanner()
        }
    }

    if (alarmState.isActive || alarmState.isCountdown) {
        AlarmScreen(
            alarmState = alarmState,
            settings = settings,
            onVerifyPin = { pin -> viewModel.verifyActiveAlarmPin(pin) },
            onStopWithoutPin = { viewModel.stopNonPinAlarmOrCountdown() }
        )
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val tabs = remember {
        listOf(
            BottomTab(AppRoutes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_tab_home"),
            BottomTab(AppRoutes.PROTECTION, "Protection", Icons.Filled.Security, Icons.Outlined.Security, "nav_tab_protection"),
            BottomTab(AppRoutes.FIND_PHONE, "Find Phone", Icons.Filled.LocationOn, Icons.Outlined.LocationOn, "nav_tab_find_phone"),
            BottomTab(AppRoutes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_tab_settings")
        )
    }

    val showBottomBar = currentRoute in setOf(
        AppRoutes.HOME,
        AppRoutes.PROTECTION,
        AppRoutes.FIND_PHONE,
        AppRoutes.SETTINGS
    )

    val profile = (profileState as? UiState.Success)?.data
    val devices = (devicesState as? UiState.Success)?.data.orEmpty()
    val currentCloudDevice = devices.firstOrNull { it.id == currentDeviceId }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(AppRoutes.HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppRoutes.SPLASH
        ) {
            composable(AppRoutes.SPLASH) {
                SplashScreen(
                    onFinished = {
                        val dest = when {
                            !settings.onboardingCompleted -> AppRoutes.ONBOARDING
                            !settings.permissionsPrompted -> AppRoutes.PERMISSIONS
                            else -> AppRoutes.HOME
                        }
                        navController.navigate(dest) {
                            popUpTo(AppRoutes.SPLASH) { inclusive = true }
                        }
                    }
                )
            }

            composable(AppRoutes.ONBOARDING) {
                OnboardingScreen(
                    onContinue = {
                        viewModel.markOnboardingCompleted()
                        navController.navigate(AppRoutes.PERMISSIONS) {
                            popUpTo(AppRoutes.ONBOARDING) { inclusive = true }
                        }
                    }
                )
            }

            composable(AppRoutes.PERMISSIONS) {
                PermissionSetupScreen(
                    onFinish = {
                        viewModel.markPermissionsPrompted()
                        navController.navigate(AppRoutes.HOME) {
                            popUpTo(AppRoutes.PERMISSIONS) { inclusive = true }
                        }
                    }
                )
            }

            composable(AppRoutes.HOME) {
                HomeScreen(
                    settings = settings,
                    battery = battery,
                    advisorReport = advisorReport,
                    latestEvent = localEvents.firstOrNull(),
                    onActivateProtection = { viewModel.activateProtection() },
                    onStopProtection = { pin -> viewModel.disarmProtection(pin) },
                    onNavigateMotion = { navController.navigate(AppRoutes.MOTION_CONFIG) },
                    onNavigateFindPhone = {
                        navController.navigate(AppRoutes.FIND_PHONE) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateCharger = { navController.navigate(AppRoutes.CHARGER_CONFIG) },
                    onNavigatePocket = { navController.navigate(AppRoutes.POCKET_CONFIG) },
                    onNavigateHistory = { navController.navigate(AppRoutes.HISTORY) },
                    onNavigateSettings = {
                        navController.navigate(AppRoutes.SETTINGS) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateAdvisor = { navController.navigate(AppRoutes.ADVISOR) },
                    contentPadding = innerPadding
                )
            }

            composable(AppRoutes.PROTECTION) {
                ProtectionCenterScreen(
                    settings = settings,
                    capabilities = viewModel.sensorCapabilities,
                    advisorReport = advisorReport,
                    simStateLabel = viewModel.permissionSnapshot().simLabel,
                    onToggleMotion = { viewModel.toggleMode(motion = it) },
                    onTogglePocket = { viewModel.toggleMode(pocket = it) },
                    onToggleCharger = { viewModel.toggleMode(charger = it) },
                    onTogglePickup = { viewModel.toggleMode(pickup = it) },
                    onToggleWifi = { viewModel.toggleMode(wifi = it) },
                    onToggleSim = { viewModel.toggleMode(sim = it) },
                    onOpenMotionConfig = { navController.navigate(AppRoutes.MOTION_CONFIG) },
                    onOpenPocketConfig = { navController.navigate(AppRoutes.POCKET_CONFIG) },
                    onOpenChargerConfig = { navController.navigate(AppRoutes.CHARGER_CONFIG) },
                    onOpenPinSetup = { navController.navigate(AppRoutes.PIN_SETUP) },
                    onOpenAdvisor = { navController.navigate(AppRoutes.ADVISOR) },
                    onTriggerSos = { viewModel.triggerEmergencySos() },
                    contentPadding = innerPadding
                )
            }

            composable(AppRoutes.FIND_PHONE) {
                FindPhoneScreen(
                    isSignedIn = viewModel.isSignedIn,
                    isOnline = isOnline,
                    isLocating = isLocating,
                    currentDeviceId = currentDeviceId,
                    cachedLocation = cachedLocation,
                    devicesState = devicesState,
                    onLocateNow = { viewModel.fetchAndSyncLocation() },
                    onOpenMaps = { lat, lng -> viewModel.openMaps(lat, lng) },
                    onOpenDirections = { lat, lng -> viewModel.openDirections(lat, lng) },
                    onOpenRingPhone = { navController.navigate(AppRoutes.RING_PHONE) },
                    onOpenLostMode = { navController.navigate(AppRoutes.LOST_MODE) },
                    onRemoteRingDevice = { devId -> viewModel.triggerRemoteRingOnDevice(devId) },
                    onSignInError = { msg -> viewModel.postBanner(msg) },
                    contentPadding = innerPadding
                )
            }

            composable(AppRoutes.SETTINGS) {
                SettingsScreen(
                    isSignedIn = viewModel.isSignedIn,
                    userEmail = userEmail,
                    userName = userDisplayName,
                    settings = settings,
                    profile = profile,
                    onThemeChange = { viewModel.setThemeMode(it) },
                    onOpenPinSetup = { navController.navigate(AppRoutes.PIN_SETUP) },
                    onOpenHistory = { navController.navigate(AppRoutes.HISTORY) },
                    onOpenAdvisor = { navController.navigate(AppRoutes.ADVISOR) },
                    onOpenPrivacy = { navController.navigate(AppRoutes.PRIVACY) },
                    onOpenPremium = { navController.navigate(AppRoutes.PREMIUM) },
                    onSignInError = { msg -> viewModel.postBanner(msg) },
                    onSignOut = {
                        signOutUser(credentialManager, scope)
                    },
                    contentPadding = innerPadding
                )
            }

            composable(AppRoutes.MOTION_CONFIG) {
                MotionDetectionScreen(
                    settings = settings,
                    telemetry = sensorTelemetry,
                    capabilities = viewModel.sensorCapabilities,
                    onBack = { navController.popBackStack() },
                    onToggleEnabled = { viewModel.toggleMode(motion = it) },
                    onSensitivityChange = { viewModel.updateAlarmConfig(motionSensitivity = it) },
                    onDelayChange = { viewModel.updateAlarmConfig(delaySeconds = it) },
                    onVolumeChange = { viewModel.updateAlarmConfig(volumePercent = it) },
                    onVibrationChange = { viewModel.updateAlarmConfig(vibrationEnabled = it) },
                    onFlashlightChange = { viewModel.updateAlarmConfig(flashlightEnabled = it) },
                    onSoundTypeChange = { viewModel.updateAlarmConfig(soundType = it) },
                    onStartCalibration = { viewModel.startSensorCalibrationPreview() },
                    onStopPreview = { viewModel.stopSensorPreview() }
                )
            }

            composable(AppRoutes.POCKET_CONFIG) {
                PocketProtectionScreen(
                    settings = settings,
                    telemetry = sensorTelemetry,
                    capabilities = viewModel.sensorCapabilities,
                    onBack = { navController.popBackStack() },
                    onToggleEnabled = { viewModel.toggleMode(pocket = it) },
                    onSensitivityChange = { viewModel.updateAlarmConfig(pocketSensitivity = it) },
                    onStartCalibration = { viewModel.startSensorCalibrationPreview() },
                    onStopPreview = { viewModel.stopSensorPreview() }
                )
            }

            composable(AppRoutes.CHARGER_CONFIG) {
                ChargerProtectionScreen(
                    settings = settings,
                    battery = battery,
                    onBack = { navController.popBackStack() },
                    onToggleEnabled = { viewModel.toggleMode(charger = it) },
                    onOpenPinSetup = { navController.navigate(AppRoutes.PIN_SETUP) }
                )
            }

            composable(AppRoutes.PIN_SETUP) {
                PinSetupScreen(
                    settings = settings,
                    onBack = { navController.popBackStack() },
                    onSavePin = { viewModel.saveSecurityPin(it) },
                    onDisablePin = { viewModel.disableSecurityPin() },
                    onToggleIntruderAlert = { viewModel.setIntruderAlertEnabled(it) }
                )
            }

            composable(AppRoutes.RING_PHONE) {
                RingPhoneScreen(
                    settings = settings,
                    alarmState = alarmState,
                    hasDndAccess = viewModel.permissionSnapshot().dndPolicyAccess,
                    onBack = { navController.popBackStack() },
                    onDurationChange = { viewModel.updateAlarmConfig(ringDurationSeconds = it) },
                    onStartLocalRing = { viewModel.triggerLocalRing() },
                    onStopRing = { viewModel.stopNonPinAlarmOrCountdown() },
                    onOpenDndSettings = { viewModel.openDndSettings() }
                )
            }

            composable(AppRoutes.LOST_MODE) {
                LostPhoneModeScreen(
                    isSignedIn = viewModel.isSignedIn,
                    profile = profile,
                    lostModeActiveOnThisDevice = if (viewModel.isSignedIn) {
                        currentCloudDevice?.lostModeEnabled == true
                    } else {
                        settings.lostModeEnabledLocal
                    },
                    onBack = { navController.popBackStack() },
                    onSaveRecovery = { name, phone, email, msg, instr, lostEnabled ->
                        viewModel.saveRecoveryInfo(name, phone, email, msg, instr, lostEnabled)
                    }
                )
            }

            composable(AppRoutes.HISTORY) {
                SecurityHistoryScreen(
                    localEvents = localEvents,
                    cloudEventsState = cloudEventsState,
                    onBack = { navController.popBackStack() },
                    onClearLocal = { viewModel.clearLocalHistory() }
                )
            }

            composable(AppRoutes.ADVISOR) {
                SecurityAdvisorScreen(
                    report = advisorReport,
                    onBack = { navController.popBackStack() },
                    onOpenPinSetup = { navController.navigate(AppRoutes.PIN_SETUP) },
                    onOpenLostMode = { navController.navigate(AppRoutes.LOST_MODE) },
                    onOpenPrivacy = { navController.navigate(AppRoutes.PRIVACY) }
                )
            }

            composable(AppRoutes.PRIVACY) {
                var snapshot by remember { mutableStateOf(viewModel.permissionSnapshot()) }
                PrivacyCenterScreen(
                    isSignedIn = viewModel.isSignedIn,
                    snapshot = snapshot,
                    onBack = { navController.popBackStack() },
                    onRefreshSnapshot = { snapshot = viewModel.permissionSnapshot() },
                    onOpenSystemSettings = { viewModel.openSystemAppSettings() },
                    onClearLocalHistory = { viewModel.clearLocalHistory() },
                    onClearCachedLocation = { viewModel.clearCachedLocation() },
                    onResetAllLocalData = { viewModel.resetAllLocalData() },
                    onDeleteCloudData = {
                        viewModel.deleteCloudDataAndSignOut {
                            signOutUser(credentialManager, scope)
                        }
                    }
                )
            }

            composable(AppRoutes.PREMIUM) {
                PremiumScreen(
                    currentPlan = PremiumPlan.fromWire(profile?.premiumPlan),
                    onBack = { navController.popBackStack() },
                    onSelectPlan = { viewModel.selectPremiumPlan(it) }
                )
            }
        }
    }
}
