package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Location
import android.net.Uri
import com.example.database.LocalLocationCacheEntity
import com.example.database.LocalSecurityDao
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class LocationFixResult(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val providerName: String,
    val timestampMillis: Long,
    val isFromCache: Boolean
)

class LocationFinderManager(
    private val context: Context,
    private val localDao: LocalSecurityDao
) {
    private val fusedClient = LocationServices.getFusedLocationProviderClient(context.applicationContext)

    @SuppressLint("MissingPermission")
    suspend fun fetchFreshLocation(): LocationFixResult? {
        val tokenSource = CancellationTokenSource()
        val liveLocation = suspendCancellableCoroutine<Location?> { cont ->
            cont.invokeOnCancellation { tokenSource.cancel() }
            fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token)
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        cont.resume(loc)
                    } else {
                        fusedClient.lastLocation
                            .addOnSuccessListener { last -> cont.resume(last) }
                            .addOnFailureListener { cont.resume(null) }
                    }
                }
                .addOnFailureListener {
                    fusedClient.lastLocation
                        .addOnSuccessListener { last -> cont.resume(last) }
                        .addOnFailureListener { cont.resume(null) }
                }
        }

        if (liveLocation != null) {
            val entity = LocalLocationCacheEntity(
                id = 1,
                latitude = liveLocation.latitude,
                longitude = liveLocation.longitude,
                accuracyMeters = liveLocation.accuracy,
                providerName = liveLocation.provider ?: "Fused GPS/Network",
                updatedAtMillis = System.currentTimeMillis(),
                isOfflineSnapshot = false
            )
            localDao.upsertLocation(entity)
            return LocationFixResult(
                latitude = entity.latitude,
                longitude = entity.longitude,
                accuracyMeters = entity.accuracyMeters,
                providerName = entity.providerName,
                timestampMillis = entity.updatedAtMillis,
                isFromCache = false
            )
        }

        val cached = localDao.getLastKnownLocation()
        return cached?.let {
            LocationFixResult(
                latitude = it.latitude,
                longitude = it.longitude,
                accuracyMeters = it.accuracyMeters,
                providerName = it.providerName,
                timestampMillis = it.updatedAtMillis,
                isFromCache = true
            )
        }
    }

    fun openLocationInMaps(latitude: Double, longitude: Double, label: String = "My Phone"): Boolean {
        val encodedLabel = Uri.encode(label)
        val geoUri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)")
        val geoIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(geoIntent)
            true
        } catch (_: Exception) {
            val webUri = Uri.parse("https://maps.google.com/?q=$latitude,$longitude")
            try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, webUri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun openDirectionsToPhone(latitude: Double, longitude: Double): Boolean {
        val navUri = Uri.parse("google.navigation:q=$latitude,$longitude")
        val navIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(navIntent)
            true
        } catch (_: Exception) {
            val webUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$latitude,$longitude")
            try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, webUri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
