package com.guardian.core.data

import com.guardian.core.firebase.FirebaseGateway
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/**
 * Repository layer over Room + Firebase. Local writes always succeed first
 * (offline-first); cloud pushes happen when Firebase is configured, otherwise
 * a PendingSyncEvent is queued for WorkManager.
 */
class GuardianRepository(
    private val database: GuardianDatabase,
    val preferences: GuardianPreferences,
    val firebase: FirebaseGateway
) {
    val devices: Flow<List<PairedDevice>> = database.pairedDeviceDao().observeAll()
    val alerts: Flow<List<SafetyAlert>> = database.alertDao().observeAll()
    val commands: Flow<List<RemoteCommand>> = database.remoteCommandDao().observeAll()
    val sharedFiles: Flow<List<SharedFile>> = database.sharedFileDao().observeAll()
    val safetyRules: Flow<List<SafetyRule>> = database.safetyRuleDao().observeAll()
    val vaultItems: Flow<List<VaultItem>> = database.vaultDao().observeAll()
    val latestLocation: Flow<LocationRecord?> = database.locationDao().observeLatest()
    val recentLocations: Flow<List<LocationRecord>> = database.locationDao().observeRecent(50)
    val pendingSyncCount: Flow<Int> = database.pendingSyncDao().observeCount()

    fun messages(conversationId: String): Flow<List<GuardianMessage>> =
        database.messageDao().observeConversation(conversationId)

    suspend fun account(email: String): UserAccount? = database.userAccountDao().findByEmail(email)
    suspend fun saveAccount(account: UserAccount) = database.userAccountDao().upsert(account)
    suspend fun updatePassword(email: String, hash: String, salt: String) =
        database.userAccountDao().updatePassword(email, hash, salt)

    suspend fun saveDevice(device: PairedDevice) = database.pairedDeviceDao().upsert(device)
    suspend fun removeDevice(device: PairedDevice) = database.pairedDeviceDao().delete(device)
    suspend fun revokeDevice(deviceId: String) = database.pairedDeviceDao().revoke(deviceId)

    suspend fun recordLocation(record: LocationRecord) = database.locationDao().insert(record)
    suspend fun pruneLocations(retentionDays: Int) {
        val cutoff = System.currentTimeMillis() - retentionDays.toLong() * 24 * 60 * 60 * 1000
        database.locationDao().deleteOlderThan(cutoff)
    }

    suspend fun replaceUsageForDay(dayStart: Long, records: List<AppUsageRecord>) {
        database.appUsageDao().deleteForDay(dayStart)
        if (records.isNotEmpty()) database.appUsageDao().insertAll(records)
    }

    fun usageForDay(dayStart: Long): Flow<List<AppUsageRecord>> = database.appUsageDao().observeForDay(dayStart)
    fun usageSince(fromDay: Long): Flow<List<AppUsageRecord>> = database.appUsageDao().observeSince(fromDay)

    suspend fun sendMessage(conversationId: String, senderRole: String, senderName: String, body: String): Long {
        val id = database.messageDao().insert(
            GuardianMessage(
                conversationId = conversationId,
                senderRole = senderRole,
                senderName = senderName,
                body = body,
                sentAtMillis = System.currentTimeMillis(),
                read = true,
                synced = false
            )
        )
        val pushed = firebase.pushMessage(conversationId, senderRole, senderName, body)
        if (pushed.isSuccess) {
            database.messageDao().markSynced(id)
        } else {
            queueSync("MESSAGE", "$conversationId|$senderRole|$body")
        }
        return id
    }

    suspend fun markMessagesRead(conversationId: String, myRole: String) =
        database.messageDao().markRead(conversationId, myRole)

    suspend fun addAlert(type: String, title: String, body: String) {
        database.alertDao().insert(
            SafetyAlert(type = type, title = title, body = body, createdAtMillis = System.currentTimeMillis(), read = false)
        )
        if (firebase.pushAlert(type, title, body).isFailure) {
            queueSync("ALERT", "$type|$title|$body")
        }
    }

    suspend fun markAlertRead(id: Long) = database.alertDao().markRead(id)
    suspend fun markAllAlertsRead() = database.alertDao().markAllRead()

    /**
     * Creates a remote command in Pending state. It is only ever shown as
     * Completed after confirmation; without Firebase it stays Pending and is
     * queued for sync — Guardian never fakes execution.
     */
    suspend fun sendCommand(deviceId: String, type: String, payload: String): Long {
        val now = System.currentTimeMillis()
        val id = database.remoteCommandDao().insert(
            RemoteCommand(
                deviceId = deviceId, type = type, payload = payload,
                status = "Pending", createdAtMillis = now, updatedAtMillis = now
            )
        )
        val pushed = firebase.pushCommand(deviceId, type, payload)
        if (pushed.isFailure) queueSync("COMMAND", "$deviceId|$type|$payload")
        return id
    }

    suspend fun updateCommandStatus(id: Long, status: String) =
        database.remoteCommandDao().updateStatus(id, status, System.currentTimeMillis())

    suspend fun addSharedFile(file: SharedFile) = database.sharedFileDao().insert(file)
    suspend fun deleteSharedFile(file: SharedFile) = database.sharedFileDao().delete(file)

    suspend fun upsertRule(rule: SafetyRule) = database.safetyRuleDao().upsert(rule)

    suspend fun seedDefaultRulesIfEmpty() {
        if (database.safetyRuleDao().count() > 0) return
        listOf(
            SafetyRule("bedtime", "Bedtime", "Device winds down at the set bedtime", true, "21:30"),
            SafetyRule("daily_limit", "Daily screen-time limit", "Reminder when the daily limit is reached", true, "180"),
            SafetyRule("break_reminder", "Break reminders", "Take a break every 45 minutes", true, "45"),
            SafetyRule("location_sharing", "Location sharing", "Only when the child device turns it on", false, "off")
        ).forEach { database.safetyRuleDao().upsert(it) }
    }

    suspend fun addVaultItem(item: VaultItem) = database.vaultDao().insert(item)
    suspend fun deleteVaultItem(item: VaultItem) = database.vaultDao().delete(item)

    suspend fun queueSync(eventType: String, payload: String) {
        database.pendingSyncDao().insert(
            PendingSyncEvent(
                eventType = eventType, payload = payload,
                createdAtMillis = System.currentTimeMillis(), attempts = 0, lastError = ""
            )
        )
    }

    companion object {
        fun newDeviceId(): String = "device-" + UUID.randomUUID().toString().take(12)
        const val DEFAULT_CONVERSATION = "family"
    }
}
