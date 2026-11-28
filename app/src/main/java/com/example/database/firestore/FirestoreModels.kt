package com.example.database.firestore

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class EventSeverity(val label: String) {
    INFO("Info"),
    WARNING("Warning"),
    CRITICAL("Critical");

    companion object {
        fun fromRaw(raw: String?): EventSeverity =
            entries.firstOrNull { it.name == raw } ?: INFO
    }
}

enum class SecurityEventType(val label: String, val defaultSeverity: EventSeverity) {
    MOTION_ALARM("Motion Alarm", EventSeverity.CRITICAL),
    POCKET_ALARM("Pocket Alarm", EventSeverity.CRITICAL),
    CHARGER_ALARM("Charger Disconnect", EventSeverity.CRITICAL),
    PICKUP_ALARM("Pickup Alarm", EventSeverity.CRITICAL),
    WRONG_PIN("Failed PIN Attempt", EventSeverity.WARNING),
    SIM_CHANGE("SIM State Change", EventSeverity.WARNING),
    WIFI_CHANGE("Wi-Fi Change", EventSeverity.WARNING),
    REMOTE_RING("Remote Ring", EventSeverity.INFO),
    MANUAL_SOS("Emergency SOS", EventSeverity.CRITICAL),
    PROTECTION_ARMED("Protection Armed", EventSeverity.INFO),
    PROTECTION_DISARMED("Protection Disarmed", EventSeverity.INFO),
    LOCATION_UPDATE("Location Updated", EventSeverity.INFO);

    companion object {
        fun fromRaw(raw: String?): SecurityEventType =
            entries.firstOrNull { it.name == raw } ?: LOCATION_UPDATE
    }
}

enum class PremiumPlan(val wireValue: String, val title: String, val priceLabel: String) {
    FREE("free", "Free Protection", "$0"),
    MONTHLY("monthly", "Monthly Guard", "$3.99 / mo"),
    YEARLY("yearly", "Annual Shield", "$24.99 / yr"),
    LIFETIME("lifetime", "Lifetime Vault", "$49.99 once");

    companion object {
        fun fromWire(raw: String?): PremiumPlan =
            entries.firstOrNull { it.wireValue == raw } ?: FREE
    }
}

@Keep
@IgnoreExtraProperties
data class UserSecurityProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    val recoveryEmail: String = "",
    val lostPhoneMessage: String = "This phone is lost. Please contact the owner using the emergency contact details displayed here.",
    val recoveryInstructions: String = "",
    val premiumActive: Boolean = false,
    val premiumPlan: String = "free",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TrackedDevice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val modelName: String = "",
    val osVersion: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Double? = null,
    val locationUpdatedAt: Timestamp? = null,
    val batteryPercent: Long = 100L,
    val charging: Boolean = false,
    val networkOnline: Boolean = true,
    val protectionActive: Boolean = false,
    val remoteRingRequested: Boolean = false,
    val remoteRingRequestedAt: Timestamp? = null,
    val lostModeEnabled: Boolean = false,
    val lostModeMessage: String = "",
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SecurityEventDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val eventType: String = "INFO",
    val severity: String = "INFO",
    val title: String = "",
    val details: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)
