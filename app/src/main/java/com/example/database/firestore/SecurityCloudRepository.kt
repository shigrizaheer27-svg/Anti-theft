package com.example.database.firestore

import android.content.Context
import android.os.Build
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SecurityCloudRepository(
    private val db: FirebaseFirestore? = null,
    private val auth: FirebaseAuth? = null
) {
    constructor(context: Context) : this(
        db = if (runCatching { FirebaseApp.getApps(context.applicationContext).isNotEmpty() }.getOrDefault(false)) {
            runCatching {
                FirebaseFirestore.getInstance(
                    context.applicationContext.getString(R.string.firestore_database_id)
                )
            }.getOrNull()
        } else {
            null
        },
        auth = if (runCatching { FirebaseApp.getApps(context.applicationContext).isNotEmpty() }.getOrDefault(false)) {
            runCatching { Firebase.auth }.getOrNull()
        } else {
            null
        }
    )

    private fun requireDb(): FirebaseFirestore {
        return db ?: throw IllegalStateException("Firebase is not configured in this build.")
    }

    private fun requireUserId(): String {
        return auth?.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeProfile(userId: String): Flow<UserSecurityProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val docRef = requireDb().collection("users").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserSecurityProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, docRef.path, userId)
                    throw error
                }
        )
    }

    fun observeDevices(userId: String): Flow<List<TrackedDevice>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val colRef = requireDb().collection("users").document(userId).collection("devices")
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TrackedDevice::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastSeenAt?.seconds ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, colRef.path, userId)
                    throw error
                }
        )
    }

    fun observeCurrentDevice(userId: String, deviceId: String): Flow<TrackedDevice?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val docRef = requireDb().collection("users").document(userId).collection("devices").document(deviceId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        TrackedDevice::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, docRef.path, userId)
                    throw error
                }
        )
    }

    fun observeSecurityEvents(userId: String): Flow<List<SecurityEventDoc>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val query = requireDb().collection("users").document(userId)
            .collection("security_events")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(100)
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SecurityEventDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, "users/$userId/security_events", userId)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfileExists(displayName: String, email: String): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            val docRef = requireDb().collection("users").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().ifBlank { "Phone Owner" }.take(100)
                val safeEmail = email.trim().take(120)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "emergencyContactName" to "",
                    "emergencyContactPhone" to "",
                    "recoveryEmail" to safeEmail,
                    "lostPhoneMessage" to "This phone is lost. Please contact the owner using the emergency contact details displayed here.",
                    "recoveryInstructions" to "",
                    "premiumActive" to false,
                    "premiumPlan" to "free",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateRecoveryProfile(
        emergencyContactName: String,
        emergencyContactPhone: String,
        recoveryEmail: String,
        lostPhoneMessage: String,
        recoveryInstructions: String
    ): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            val docRef = requireDb().collection("users").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "emergencyContactName" to emergencyContactName.trim().take(80),
                    "emergencyContactPhone" to emergencyContactPhone.trim().take(30),
                    "recoveryEmail" to recoveryEmail.trim().take(120),
                    "lostPhoneMessage" to lostPhoneMessage.trim().take(300),
                    "recoveryInstructions" to recoveryInstructions.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePlanSelection(plan: PremiumPlan): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            val docRef = requireDb().collection("users").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "premiumActive" to (plan != PremiumPlan.FREE),
                    "premiumPlan" to plan.wireValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertCurrentDevice(
        deviceId: String,
        batteryPercent: Int,
        charging: Boolean,
        networkOnline: Boolean,
        protectionActive: Boolean,
        latitude: Double? = null,
        longitude: Double? = null,
        accuracyMeters: Double? = null,
        updateLocationTimestamp: Boolean = false
    ): Result<Unit> {
        var docPath = "users/unknown/devices/$deviceId"
        return try {
            val uid = requireUserId()
            require(deviceId.isNotBlank()) { "deviceId must not be blank" }
            val docRef = requireDb().collection("users").document(uid).collection("devices").document(deviceId)
            docPath = docRef.path
            val existing = docRef.get().await()
            val modelLabel = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".trim().take(80)
                .ifBlank { "Android Phone" }
            val osLabel = "Android ${Build.VERSION.RELEASE}".take(40)

            if (!existing.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("deviceName", modelLabel)
                    put("modelName", modelLabel)
                    put("osVersion", osLabel)
                    if (latitude != null) put("latitude", latitude.coerceIn(-90.0, 90.0))
                    if (longitude != null) put("longitude", longitude.coerceIn(-180.0, 180.0))
                    if (accuracyMeters != null) put("accuracyMeters", accuracyMeters.coerceIn(0.0, 100000.0))
                    if (updateLocationTimestamp && latitude != null) {
                        put("locationUpdatedAt", FieldValue.serverTimestamp())
                    }
                    put("batteryPercent", batteryPercent.coerceIn(0, 100).toLong())
                    put("charging", charging)
                    put("networkOnline", networkOnline)
                    put("protectionActive", protectionActive)
                    put("remoteRingRequested", false)
                    put("lostModeEnabled", false)
                    put("lostModeMessage", "")
                    put("lastSeenAt", FieldValue.serverTimestamp())
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            } else {
                val updates = buildMap<String, Any> {
                    put("batteryPercent", batteryPercent.coerceIn(0, 100).toLong())
                    put("charging", charging)
                    put("networkOnline", networkOnline)
                    put("protectionActive", protectionActive)
                    put("lastSeenAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                    if (latitude != null && longitude != null) {
                        put("latitude", latitude.coerceIn(-90.0, 90.0))
                        put("longitude", longitude.coerceIn(-180.0, 180.0))
                        if (accuracyMeters != null) {
                            put("accuracyMeters", accuracyMeters.coerceIn(0.0, 100000.0))
                        }
                        if (updateLocationTimestamp) {
                            put("locationUpdatedAt", FieldValue.serverTimestamp())
                        }
                    }
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun requestRemoteRing(deviceId: String, requested: Boolean): Result<Unit> {
        var docPath = "users/unknown/devices/$deviceId"
        return try {
            val uid = requireUserId()
            val docRef = requireDb().collection("users").document(uid).collection("devices").document(deviceId)
            docPath = docRef.path
            val updates = mutableMapOf<String, Any>(
                "remoteRingRequested" to requested,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (requested) {
                updates["remoteRingRequestedAt"] = FieldValue.serverTimestamp()
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateLostMode(deviceId: String, enabled: Boolean, message: String): Result<Unit> {
        var docPath = "users/unknown/devices/$deviceId"
        return try {
            val uid = requireUserId()
            val docRef = requireDb().collection("users").document(uid).collection("devices").document(deviceId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "lostModeEnabled" to enabled,
                    "lostModeMessage" to message.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendSecurityEvent(
        deviceId: String,
        eventType: SecurityEventType,
        title: String,
        details: String,
        latitude: Double? = null,
        longitude: Double? = null
    ): Result<Unit> {
        var docPath = "users/unknown/security_events"
        return try {
            val uid = requireUserId()
            val docRef = requireDb().collection("users").document(uid).collection("security_events").document()
            docPath = docRef.path
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("deviceId", deviceId.take(128))
                put("eventType", eventType.name)
                put("severity", eventType.defaultSeverity.name)
                put("title", title.trim().ifBlank { eventType.label }.take(100))
                put("details", details.trim().take(300))
                if (latitude != null) put("latitude", latitude.coerceIn(-90.0, 90.0))
                if (longitude != null) put("longitude", longitude.coerceIn(-180.0, 180.0))
                put("createdAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteUserCloudData(): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            val userDoc = requireDb().collection("users").document(uid)
            docPath = userDoc.path

            val devicesSnap = userDoc.collection("devices").get().await()
            for (doc in devicesSnap.documents) {
                doc.reference.delete().await()
            }
            val eventsSnap = userDoc.collection("security_events").get().await()
            for (doc in eventsSnap.documents) {
                doc.reference.delete().await()
            }
            userDoc.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun handleFlowError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth?.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
