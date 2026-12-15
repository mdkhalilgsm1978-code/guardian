package com.guardian.core.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserAccountDao {
    @Query("SELECT * FROM user_accounts WHERE email = :email")
    suspend fun findByEmail(email: String): UserAccount?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: UserAccount)

    @Query("UPDATE user_accounts SET passwordHash = :hash, salt = :salt WHERE email = :email")
    suspend fun updatePassword(email: String, hash: String, salt: String)
}

@Dao
interface PairedDeviceDao {
    @Query("SELECT * FROM paired_devices ORDER BY pairedAtMillis DESC")
    fun observeAll(): Flow<List<PairedDevice>>

    @Query("SELECT * FROM paired_devices WHERE deviceId = :deviceId")
    suspend fun find(deviceId: String): PairedDevice?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: PairedDevice)

    @Update
    suspend fun update(device: PairedDevice)

    @Delete
    suspend fun delete(device: PairedDevice)

    @Query("UPDATE paired_devices SET revoked = 1, paired = 0 WHERE deviceId = :deviceId")
    suspend fun revoke(deviceId: String)

    @Query("DELETE FROM paired_devices WHERE deviceId = :deviceId")
    suspend fun deleteByDeviceId(deviceId: String)
}

@Dao
interface LocationDao {
    @Query("SELECT * FROM location_records ORDER BY recordedAtMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<LocationRecord>>

    @Query("SELECT * FROM location_records ORDER BY recordedAtMillis DESC LIMIT 1")
    fun observeLatest(): Flow<LocationRecord?>

    @Insert
    suspend fun insert(record: LocationRecord)

    @Query("SELECT COUNT(*) FROM location_records WHERE remoteId = :remoteId AND remoteId != ''")
    suspend fun countByRemoteId(remoteId: String): Int

    @Query("DELETE FROM location_records WHERE recordedAtMillis < :cutoffMillis")
    suspend fun deleteOlderThan(cutoffMillis: Long): Int
}

@Dao
interface AppUsageDao {
    @Query("SELECT * FROM app_usage_records WHERE dayStartMillis = :dayStart ORDER BY foregroundMillis DESC")
    fun observeForDay(dayStart: Long): Flow<List<AppUsageRecord>>

    @Query("SELECT * FROM app_usage_records WHERE dayStartMillis >= :fromDay ORDER BY dayStartMillis ASC")
    fun observeSince(fromDay: Long): Flow<List<AppUsageRecord>>

    @Insert
    suspend fun insertAll(records: List<AppUsageRecord>)

    @Query("DELETE FROM app_usage_records WHERE dayStartMillis = :dayStart")
    suspend fun deleteForDay(dayStart: Long)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM guardian_messages WHERE conversationId = :conversationId ORDER BY sentAtMillis ASC")
    fun observeConversation(conversationId: String): Flow<List<GuardianMessage>>

    @Insert
    suspend fun insert(message: GuardianMessage): Long

    @Query("UPDATE guardian_messages SET read = 1 WHERE conversationId = :conversationId AND senderRole != :myRole")
    suspend fun markRead(conversationId: String, myRole: String)

    @Query("UPDATE guardian_messages SET synced = 1 WHERE id = :id")
    suspend fun markSynced(id: Long)

    @Query("UPDATE guardian_messages SET synced = 1, remoteId = :remoteId WHERE id = :id")
    suspend fun markSyncedRemote(id: Long, remoteId: String)

    @Query("SELECT COUNT(*) FROM guardian_messages WHERE remoteId = :remoteId AND remoteId != ''")
    suspend fun countByRemoteId(remoteId: String): Int
}

@Dao
interface AlertDao {
    @Query("SELECT * FROM safety_alerts ORDER BY createdAtMillis DESC LIMIT 100")
    fun observeAll(): Flow<List<SafetyAlert>>

    @Insert
    suspend fun insert(alert: SafetyAlert)

    @Query("UPDATE safety_alerts SET read = 1 WHERE id = :id")
    suspend fun markRead(id: Long)

    @Query("UPDATE safety_alerts SET read = 1")
    suspend fun markAllRead()

    @Query("SELECT COUNT(*) FROM safety_alerts WHERE remoteId = :remoteId AND remoteId != ''")
    suspend fun countByRemoteId(remoteId: String): Int

    @Query("SELECT * FROM safety_alerts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SafetyAlert?

    @Query("SELECT * FROM safety_alerts")
    suspend fun getAll(): List<SafetyAlert>

    @Query("UPDATE safety_alerts SET read = 1 WHERE remoteId = :remoteId AND remoteId != ''")
    suspend fun markReadByRemoteId(remoteId: String)

    @Query("DELETE FROM safety_alerts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM safety_alerts")
    suspend fun deleteAll()

    @Query("DELETE FROM safety_alerts WHERE createdAtMillis < :cutoffMillis")
    suspend fun deleteOlderThan(cutoffMillis: Long): Int
}

@Dao
interface RemoteCommandDao {
    @Query("SELECT * FROM remote_commands ORDER BY createdAtMillis DESC LIMIT 100")
    fun observeAll(): Flow<List<RemoteCommand>>

    @Insert
    suspend fun insert(command: RemoteCommand): Long

    @Query("UPDATE remote_commands SET status = :status, updatedAtMillis = :now WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, now: Long)

    @Query("UPDATE remote_commands SET remoteId = :remoteId WHERE id = :id")
    suspend fun setRemoteId(id: Long, remoteId: String)

    @Query("SELECT * FROM remote_commands WHERE remoteId = :remoteId AND remoteId != '' LIMIT 1")
    suspend fun findByRemoteId(remoteId: String): RemoteCommand?

    @Update
    suspend fun update(command: RemoteCommand)

    @Query("SELECT * FROM remote_commands ORDER BY createdAtMillis DESC")
    suspend fun getAll(): List<RemoteCommand>

    @Query("DELETE FROM remote_commands WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM remote_commands WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("SELECT * FROM remote_commands WHERE deviceId = :deviceId")
    suspend fun getByDeviceId(deviceId: String): List<RemoteCommand>
}

@Dao
interface SharedFileDao {
    @Query("SELECT * FROM shared_files ORDER BY addedAtMillis DESC")
    fun observeAll(): Flow<List<SharedFile>>

    @Insert
    suspend fun insert(file: SharedFile)

    @Delete
    suspend fun delete(file: SharedFile)
}

@Dao
interface SafetyRuleDao {
    @Query("SELECT * FROM safety_rules ORDER BY title ASC")
    fun observeAll(): Flow<List<SafetyRule>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: SafetyRule)

    @Query("SELECT COUNT(*) FROM safety_rules")
    suspend fun count(): Int
}

@Dao
interface PendingSyncDao {
    @Query("SELECT * FROM pending_sync_events ORDER BY createdAtMillis ASC")
    suspend fun all(): List<PendingSyncEvent>

    @Query("SELECT COUNT(*) FROM pending_sync_events")
    fun observeCount(): Flow<Int>

    @Insert
    suspend fun insert(event: PendingSyncEvent)

    @Delete
    suspend fun delete(event: PendingSyncEvent)

    @Query("UPDATE pending_sync_events SET attempts = attempts + 1, lastError = :error WHERE id = :id")
    suspend fun recordAttempt(id: Long, error: String)
}

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_items ORDER BY addedAtMillis DESC")
    fun observeAll(): Flow<List<VaultItem>>

    @Insert
    suspend fun insert(item: VaultItem)

    @Delete
    suspend fun delete(item: VaultItem)
}

@Dao
interface GalleryDao {
    @Query("SELECT * FROM gallery_items ORDER BY dateAddedMillis DESC LIMIT 300")
    fun observeAll(): Flow<List<GalleryItem>>

    @Query("SELECT * FROM gallery_items")
    suspend fun getAll(): List<GalleryItem>

    @Query("DELETE FROM gallery_items WHERE remoteId IN (:remoteIds)")
    suspend fun deleteByRemoteIds(remoteIds: List<String>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<GalleryItem>)

    @Query("DELETE FROM gallery_items")
    suspend fun clear()

    @Query("DELETE FROM gallery_items WHERE deviceId = :deviceId")
    suspend fun deleteByDeviceId(deviceId: String)
}

@Dao
interface SyncedAppDao {
    @Query("SELECT * FROM synced_apps ORDER BY label ASC")
    fun observeAll(): Flow<List<SyncedApp>>

    @Query("SELECT * FROM synced_apps")
    suspend fun getAll(): List<SyncedApp>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(apps: List<SyncedApp>)

    @Query("DELETE FROM synced_apps")
    suspend fun clear()

    @Query("DELETE FROM synced_apps WHERE deviceId = :deviceId")
    suspend fun deleteByDeviceId(deviceId: String)

    @Query("DELETE FROM synced_apps WHERE packageName IN (:packageNames)")
    suspend fun deleteByPackageNames(packageNames: List<String>)
}
