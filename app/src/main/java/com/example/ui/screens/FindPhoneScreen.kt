package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.authentication.GoogleSignInButton
import com.example.database.LocalLocationCacheEntity
import com.example.database.firestore.TrackedDevice
import com.example.protection.DeviceTelemetryHelper
import com.example.ui.UiState
import com.example.ui.components.InfoDisclosureBanner
import com.example.ui.components.LocationDisclosureDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppIcons
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FindPhoneScreen(
    isSignedIn: Boolean,
    isOnline: Boolean,
    isLocating: Boolean,
    currentDeviceId: String,
    cachedLocation: LocalLocationCacheEntity?,
    devicesState: UiState<List<TrackedDevice>>,
    onLocateNow: () -> Unit,
    onOpenMaps: (Double, Double) -> Unit,
    onOpenDirections: (Double, Double) -> Unit,
    onOpenRingPhone: () -> Unit,
    onOpenLostMode: () -> Unit,
    onRemoteRingDevice: (String) -> Unit,
    onSignInError: (String) -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    var hasLocPerm by remember { mutableStateOf(DeviceTelemetryHelper.hasLocationPermission(context)) }
    var showLocationDisclosure by remember { mutableStateOf(false) }
    val locPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasLocPerm = DeviceTelemetryHelper.hasLocationPermission(context)
        if (hasLocPerm) onLocateNow()
    }

    val currentDevice = (devicesState as? UiState.Success)?.data?.firstOrNull { it.id == currentDeviceId }
    val displayLat = cachedLocation?.latitude ?: currentDevice?.latitude
    val displayLng = cachedLocation?.longitude ?: currentDevice?.longitude
    val displayAcc = cachedLocation?.accuracyMeters ?: currentDevice?.accuracyMeters?.toFloat()
    val updatedMillis = cachedLocation?.updatedAtMillis
        ?: currentDevice?.locationUpdatedAt?.toDate()?.time

    val hasMapsApiKey = remember {
        val key = BuildConfig.MAPS_API_KEY.trim()
        key.isNotEmpty() && key != "MY_MAPS_API_KEY"
    }
    val isPlayServicesAvailable = remember(context) {
        try {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        } catch (_: Throwable) {
            false
        }
    }
    val mapTarget = remember(hasMapsApiKey, isPlayServicesAvailable, displayLat, displayLng) {
        if (hasMapsApiKey && isPlayServicesAvailable && displayLat != null && displayLng != null) {
            LatLng(displayLat, displayLng)
        } else {
            null
        }
    }
    val showLiveGoogleMap = mapTarget != null
    val metaText = remember(displayAcc, updatedMillis) {
        buildString {
            if (displayAcc != null) append("Accuracy: ±${displayAcc.toInt()} m")
            if (updatedMillis != null) {
                val fmt = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault())
                if (isNotEmpty()) append(" • ")
                append("Seen ${fmt.format(Date(updatedMillis))}")
            }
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
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Find My Phone",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    text = if (isOnline) "ONLINE" else "OFFLINE",
                    containerColor = if (isOnline) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                    contentColor = if (isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    icon = if (isOnline) Icons.Filled.LocationOn else AppIcons.CloudOff
                )
            }

            if (!isOnline) {
                InfoDisclosureBanner(
                    text = "Device is offline. Live tracking requires connectivity; showing your stored Last Known Location below and syncing automatically once online."
                )
            }

            // Interactive Google Map (when MAPS_API_KEY & GPS fix are ready) or Coordinate Radar Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (showLiveGoogleMap) 240.dp else 190.dp)
                            .background(MaterialTheme.colorScheme.surface)
                    ) {
                        if (mapTarget != null) {
                            val targetLatLng = mapTarget
                            val cameraPositionState = rememberCameraPositionState {
                                position = CameraPosition.fromLatLngZoom(targetLatLng, 16f)
                            }
                            val markerState = remember { MarkerState(position = targetLatLng) }
                            val accuracyStrokeColor = MaterialTheme.colorScheme.primary
                            val accuracyFillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)

                            LaunchedEffect(targetLatLng) {
                                markerState.position = targetLatLng
                                cameraPositionState.animate(
                                    update = CameraUpdateFactory.newLatLngZoom(targetLatLng, 16f),
                                    durationMs = 500
                                )
                            }

                            GoogleMap(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("embedded_google_map"),
                                cameraPositionState = cameraPositionState,
                                properties = MapProperties(isMyLocationEnabled = hasLocPerm),
                                uiSettings = MapUiSettings(
                                    zoomControlsEnabled = true,
                                    compassEnabled = true,
                                    myLocationButtonEnabled = false,
                                    mapToolbarEnabled = false
                                )
                            ) {
                                Marker(
                                    state = markerState,
                                    title = currentDevice?.deviceName ?: "This Device",
                                    snippet = metaText.ifEmpty { "Current GPS Fix" }
                                )
                                if (displayAcc != null && displayAcc > 0f) {
                                    Circle(
                                        center = targetLatLng,
                                        radius = displayAcc.toDouble().coerceIn(5.0, 500.0),
                                        fillColor = accuracyFillColor,
                                        strokeColor = accuracyStrokeColor.copy(alpha = 0.65f),
                                        strokeWidth = 3f
                                    )
                                }
                            }
                        } else {
                            val gridColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                            val pulseColor = MaterialTheme.colorScheme.secondary
                            val pinColor = MaterialTheme.colorScheme.primary

                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                val center = Offset(w / 2f, h / 2f)

                                val step = 36.dp.toPx()
                                var x = 0f
                                while (x < w) {
                                    drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                                    x += step
                                }
                                var y = 0f
                                while (y < h) {
                                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                                    y += step
                                }

                                drawCircle(
                                    brush = Brush.radialGradient(
                                        listOf(pulseColor.copy(alpha = 0.28f), Color.Transparent),
                                        center = center,
                                        radius = h * 0.42f
                                    ),
                                    radius = h * 0.42f,
                                    center = center
                                )
                                drawCircle(
                                    color = pulseColor.copy(alpha = 0.55f),
                                    radius = h * 0.34f,
                                    center = center,
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                                drawCircle(
                                    color = pulseColor.copy(alpha = 0.35f),
                                    radius = h * 0.2f,
                                    center = center,
                                    style = Stroke(width = 1.2.dp.toPx())
                                )
                                drawCircle(color = pinColor, radius = 9.dp.toPx(), center = center)
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = if (showLiveGoogleMap) 0.92f else 0.78f),
                            tonalElevation = 2.dp
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = if (displayLat != null && displayLng != null) {
                                        "%.5f, %.5f".format(displayLat, displayLng)
                                    } else {
                                        "No GPS Fix Stored Yet"
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (metaText.isNotEmpty()) {
                                    Text(
                                        text = metaText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (hasLocPerm) {
                                    onLocateNow()
                                } else {
                                    showLocationDisclosure = true
                                }
                            },
                            enabled = !isLocating,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("locate_phone_button"),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            if (isLocating) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Locating GPS & Wi-Fi…")
                            } else {
                                Icon(AppIcons.MyLocation, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (hasLocPerm) "Update Current Location" else "Grant Location & Locate")
                            }
                        }

                        if (displayLat != null && displayLng != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onOpenMaps(displayLat, displayLng) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("open_google_maps_button"),
                                    shape = MaterialTheme.shapes.medium
                                ) {
                                    Icon(AppIcons.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("View Map")
                                }
                                Button(
                                    onClick = { onOpenDirections(displayLat, displayLng) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("get_directions_button"),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = MaterialTheme.colorScheme.onSecondary
                                    )
                                ) {
                                    Icon(AppIcons.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Directions")
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }

            // Ring My Phone & Lost Mode Quick Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onOpenRingPhone,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("open_ring_phone_button"),
                    shape = MaterialTheme.shapes.large,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(AppIcons.NotificationsActive, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Ring Phone")
                }
                OutlinedButton(
                    onClick = onOpenLostMode,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("open_lost_mode_button"),
                    shape = MaterialTheme.shapes.large
                ) {
                    Icon(AppIcons.PhonelinkLock, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Lost Mode")
                }
            }

            // Registered Account Devices (Cloud Sync & Remote Ring)
            Text(
                text = "Your Registered Devices (Cloud Sync)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            if (!isSignedIn) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Running Without Account (Local Mode)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "GPS locating, Google Maps, Ring Phone, and Lost Mode recovery work locally on this device. Sign in with Google anytime to sync multiple devices and trigger remote rings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        GoogleSignInButton(
                            onAuthSuccess = {},
                            onAuthError = onSignInError
                        )
                    }
                }
            } else when (devicesState) {
                is UiState.Loading -> {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Syncing your registered devices…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                is UiState.Error -> {
                    InfoDisclosureBanner(text = "Cloud sync unavailable: ${devicesState.message}")
                }
                is UiState.Success -> {
                    val devices = devicesState.data
                    if (devices.isEmpty()) {
                        InfoDisclosureBanner(text = "No cloud devices synced yet. Tap 'Update Current Location' to register this phone.")
                    } else {
                        devices.forEach { device ->
                            val isThisPhone = device.id == currentDeviceId
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(
                                    1.dp,
                                    if (isThisPhone) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = AppIcons.PhoneAndroid,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isThisPhone) "${device.deviceName} (This Device)" else device.deviceName,
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = "${device.osVersion} • Battery ${device.batteryPercent}% • ${if (device.protectionActive) "Protected" else "Standby"}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { onRemoteRingDevice(device.id) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("remote_ring_device_${device.id}")
                                        ) {
                                            Icon(AppIcons.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Ring Remotely")
                                        }
                                        if (device.latitude != null && device.longitude != null) {
                                            OutlinedButton(
                                                onClick = { onOpenMaps(device.latitude, device.longitude) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                            ) {
                                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Show Pin")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }

    if (showLocationDisclosure) {
        LocationDisclosureDialog(
            onAccept = {
                showLocationDisclosure = false
                locPermLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            },
            onDismiss = { showLocationDisclosure = false }
        )
    }
}
