package com.guardian.core.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_accounts")
data class UserAccount(
    @PrimaryKey val email: String,
    val displayName: String,
    val passwordHash: String,
    val salt: String,
    val role: String, // PARENT or CHILD
    val createdAtMillis: Long
)

@Entity(tableName = "paired_devices")
data class PairedDevice(
    @PrimaryKey val deviceId: String,
    val deviceName: String,
    val model: String,
    val androidVersion: String,
    val ownerParentId: String,
    val paired: Boolean,
    val revoked: Boolean,
    val batteryPercent: Int,
    val networkType: String,
    val lastSyncMillis: Long,
    val pairedAtMillis: Long
)

@Entity(tableName = "location_records")
data class LocationRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val remoteId: String = "",
    val deviceId: String,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val recordedAtMillis: Long
)

@Entity(tableName = "app_usage_records")
data class AppUsageRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: String,
    val packageName: String,
    val appLabel: String,
    val foregroundMillis: Long,
    val dayStartMillis: Long,
    val lastUsedMillis: Long
)

@Entity(tableName = "guardian_messages")
data class GuardianMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: String,
    val senderRole: String, // PARENT or CHILD
    val senderName: String,
    val body: String,
    val sentAtMillis: Long,
    val read: Boolean,
    val synced: Boolean,
    val remoteId: String = "",
    val type: String = "TEXT", // TEXT or VOICE
    val mediaUrl: String = "",
    val durationSec: Int = 0
)

@Entity(tableName = "safety_alerts")
data class SafetyAlert(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // SOS, BATTERY, SCREEN_TIME, LOCATION, SYNC, SAFETY
    val title: String,
    val body: String,
    val createdAtMillis: Long,
    val read: Boolean,
    val remoteId: String = ""
)

@Entity(tableName = "remote_commands")
data class RemoteCommand(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: String,
    val type: String, // MESSAGE, PLAY_ALERT, REQUEST_LOCATION, REQUEST_STATUS, REQUEST_SYNC, REMINDER, CALL, SCREEN_SHARE
    val payload: String,
    val status: String, // Pending, Processing, Completed, Failed
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val remoteId: String = "",
    val resultUrl: String = "",
    val resultText: String = ""
)

@Entity(tableName = "shared_files")
data class SharedFile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val mimeType: String,
    val localPath: String,
    val sizeBytes: Long,
    val addedAtMillis: Long,
    val direction: String // SENT or RECEIVED or LOCAL
)

@Entity(tableName = "safety_rules")
data class SafetyRule(
    @PrimaryKey val ruleKey: String,
    val title: String,
    val description: String,
    val enabled: Boolean,
    val value: String
)

@Entity(tableName = "pending_sync_events")
data class PendingSyncEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventType: String,
    val payload: String,
    val createdAtMillis: Long,
    val attempts: Int,
    val lastError: String
)

@Entity(tableName = "vault_items")
data class VaultItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val displayName: String,
    val mimeType: String,
    val encryptedPath: String,
    val sizeBytes: Long,
    val addedAtMillis: Long
)

/** Metadata for one photo/video on the child device, synced only after the
 * child grants media permission and taps "Share gallery index". The original
 * file is uploaded only when the parent requests that specific item. */
@Entity(tableName = "gallery_items")
data class GalleryItem(
    @PrimaryKey val remoteId: String, // "<deviceId>:<mediaStoreId>"
    val deviceId: String,
    val mediaStoreId: Long,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val dateAddedMillis: Long,
    val durationMillis: Long,
    val isVideo: Boolean,
    val thumbnailBase64: String,
    val updatedAtMillis: Long
)

/** One launcher app on the child device, synced so the parent can ask the
 * child device to open it (visibly, with a notification). */
@Entity(tableName = "synced_apps")
data class SyncedApp(
    @PrimaryKey val packageName: String,
    val label: String,
    val deviceId: String,
    val updatedAtMillis: Long,
    val iconBase64: String = ""
)
