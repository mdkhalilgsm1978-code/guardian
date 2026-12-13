package com.guardian.core.data

import com.google.firebase.firestore.ListenerRegistration
import com.guardian.core.firebase.FirebaseGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/** Latest near-live screen-share frame published by the child device. */
data class SharingFrame(
    val frameUrl: String,
    val frameBase64: String = "",
    val active: Boolean,
    val deviceId: String,
    val updatedAtMillis: Long
)

/** A ringing/ongoing Guardian call signalled through Firestore. */
data class CallSignal(
    val callId: String,
    val callerRole: String,
    val status: String,
    val createdAtMillis: Long
)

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
    val galleryItems: Flow<List<GalleryItem>> = database.galleryDao().observeAll()
    val syncedApps: Flow<List<SyncedApp>> = database.syncedAppDao().observeAll()

    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var registrations: List<ListenerRegistration> = emptyList()
    private var liveRole: String? = null
    private var commandHandler: ((RemoteCommand) -> Unit)? = null
    private val handledCommandIds = mutableSetOf<String>()

    private val _sharingFrame = MutableStateFlow<SharingFrame?>(null)
    val sharingFrame: StateFlow<SharingFrame?> = _sharingFrame.asStateFlow()

    private val _incomingCall = MutableStateFlow<CallSignal?>(null)
    val incomingCall: StateFlow<CallSignal?> = _incomingCall.asStateFlow()

    private val _liveSyncActive = MutableStateFlow(false)
    val liveSyncActive: StateFlow<Boolean> = _liveSyncActive.asStateFlow()

    /** Child's standing-consent toggles as last published in device_status. */
    private val _remoteToggles = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val remoteToggles: StateFlow<Map<String, Boolean>> = _remoteToggles.asStateFlow()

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
        val remoteId = pushed.getOrNull()
        if (remoteId != null) {
            database.messageDao().markSyncedRemote(id, remoteId)
        } else {
            queueSync("MESSAGE", "$conversationId|$senderRole|$body")
        }
        return id
    }

    /**
     * Sends a voice message: transfers the recording through Firestore chunks (no Storage/Blaze), then
     * publishes a VOICE message document the other app receives live.
     * Returns a human-readable status.
     */
    suspend fun sendVoiceMessage(
        conversationId: String,
        senderRole: String,
        senderName: String,
        audioFile: File,
        durationSec: Int
    ): String {
        val uploaded = firebase.uploadFile(
            "voice/${System.currentTimeMillis()}-${audioFile.name}", audioFile, "audio/mp4"
        )
        val url = uploaded.getOrNull()
            ?: return uploaded.exceptionOrNull()?.message ?: "Voice upload failed."
        val now = System.currentTimeMillis()
        val id = database.messageDao().insert(
            GuardianMessage(
                conversationId = conversationId,
                senderRole = senderRole,
                senderName = senderName,
                body = "Voice message",
                sentAtMillis = now,
                read = true,
                synced = false,
                type = "VOICE",
                mediaUrl = url,
                durationSec = durationSec
            )
        )
        val pushed = firebase.pushMessage(
            conversationId, senderRole, senderName, "Voice message",
            type = "VOICE", mediaUrl = url, durationSec = durationSec, sentAtMillis = now
        )
        val remoteId = pushed.getOrNull()
        if (remoteId != null) database.messageDao().markSyncedRemote(id, remoteId)
        return if (remoteId != null) "Voice message sent." else "Voice uploaded but message sync failed."
    }

    /**
     * Resolves a media reference to bytes: "firestore://file_transfers/<id>"
     * (chunked Firestore transfer, no Storage/Blaze) or a legacy https:// URL.
     */
    suspend fun resolveMediaBytes(reference: String): Result<ByteArray> {
        if (firebase.isFirestoreReference(reference)) return firebase.resolveFileBytes(reference)
        if (reference.startsWith("http://") || reference.startsWith("https://")) {
            return try {
                val bytes = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    val connection = java.net.URL(reference).openConnection()
                        as java.net.HttpURLConnection
                    connection.connectTimeout = 15000
                    connection.readTimeout = 60000
                    connection.inputStream.use { it.readBytes() }
                }
                Result.success(bytes)
            } catch (e: Exception) {
                Result.failure(IllegalStateException("Download failed: ${e.message}"))
            }
        }
        return Result.failure(IllegalStateException("Unknown media reference."))
    }

    /** Resolves a media reference into a cache file for playback/preview. */
    suspend fun resolveMediaToCacheFile(
        context: android.content.Context,
        reference: String,
        suggestedName: String
    ): Result<File> {
        if (firebase.isFirestoreReference(reference)) {
            return firebase.resolveToCacheFile(reference, suggestedName)
        }
        val bytes = resolveMediaBytes(reference).getOrElse { return Result.failure(it) }
        return try {
            val dir = File(context.cacheDir, "file_transfers").apply { mkdirs() }
            val safeName = suggestedName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .ifBlank { "transfer.bin" }
            val file = File(dir, safeName)
            file.writeBytes(bytes)
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Could not save downloaded file: ${e.message}"))
        }
    }

    /** Loads a bitmap from a firestore:// reference or https:// URL. */
    suspend fun loadMediaBitmap(reference: String): android.graphics.Bitmap? {
        val bytes = resolveMediaBytes(reference).getOrNull() ?: return null
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    }

    /** Downloads a media reference into the public Downloads folder. */
    suspend fun downloadMediaToDownloads(
        context: android.content.Context,
        reference: String,
        displayName: String,
        mimeType: String
    ): String {
        val bytes = resolveMediaBytes(reference).getOrElse {
            return it.message ?: "Download failed."
        }
        return com.guardian.core.device.DeviceActions.downloadBytesToDownloads(
            context, bytes, displayName, mimeType
        )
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

    /** Public alias: stores the alert locally and pushes it to the cloud. */
    suspend fun pushAlertPublic(type: String, title: String, body: String) = addAlert(type, title, body)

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
        val remoteId = pushed.getOrNull()
        if (remoteId != null) {
            database.remoteCommandDao().setRemoteId(id, remoteId)
        } else if (firebase.isConfigured && firebase.currentUid() != null) {
            // Signed in but the push failed: show it instead of Pending forever.
            val msg = pushed.exceptionOrNull()?.message ?: "Could not send command."
            database.remoteCommandDao().update(
                RemoteCommand(id, deviceId, type, payload, "Failed", now,
                    System.currentTimeMillis(), "", "", "Send failed: $msg")
            )
        } else {
            queueSync("COMMAND", "$deviceId|$type|$payload")
        }
        return id
    }

    /**
     * Child side: report command progress/result back to Firestore + Room.
     * Returns true when Firestore accepted the update.
     * IMPORTANT: never write ownerUid="" — the parent listens with
     * whereEqualTo("ownerUid", uid), so blanking it makes the result
     * invisible to the parent forever (screenshot bug). Only include
     * ownerUid when we actually have a signed-in uid, and surface
     * update failures instead of swallowing them.
     */
    suspend fun reportCommandResult(
        remoteId: String,
        status: String,
        resultUrl: String = "",
        resultText: String = ""
    ): Boolean {
        val now = System.currentTimeMillis()
        var cloudOk = false
        if (remoteId.isNotBlank()) {
            val fields = mutableMapOf<String, Any>(
                "status" to status,
                "resultUrl" to resultUrl,
                "resultText" to resultText,
                "updatedAtMillis" to now
            )
            firebase.currentUid()?.let { fields["ownerUid"] = it }
            var attempt = firebase.updateDocument("remote_commands", remoteId, fields)
            if (attempt.isFailure) {
                // One retry (transient network), then queue + keep local state.
                attempt = firebase.updateDocument("remote_commands", remoteId, fields)
            }
            cloudOk = attempt.isSuccess
            if (!cloudOk) {
                queueSync("COMMAND_RESULT", "$remoteId|$status")
            }
            database.remoteCommandDao().findByRemoteId(remoteId)?.let { local ->
                database.remoteCommandDao().update(
                    local.copy(
                        status = status, resultUrl = resultUrl,
                        resultText = if (cloudOk) resultText else
                            "$resultText (result saved on child; cloud update failed: " +
                                (attempt.exceptionOrNull()?.message ?: "unknown") + ")",
                        updatedAtMillis = now
                    )
                )
            }
        }
        return cloudOk
    }

    suspend fun updateCommandStatus(id: Long, status: String) =
        database.remoteCommandDao().updateStatus(id, status, System.currentTimeMillis())

    suspend fun addSharedFile(file: SharedFile) = database.sharedFileDao().insert(file)
    suspend fun deleteSharedFile(file: SharedFile) = database.sharedFileDao().delete(file)

    /**
     * Saves a safety rule/config entry locally, then pushes it to the
     * `safety_rules` Firestore collection (doc id = ruleKey) so the other
     * phone receives it live via the listener in [startLiveSync].
     * Note: FirebaseGateway.pushDocument does NOT add ownerUid — callers do.
     * A failed/offline push is queued for WorkManager sync; the local
     * value is kept either way (offline-first).
     */
    suspend fun upsertRule(rule: SafetyRule) {
        database.safetyRuleDao().upsert(rule)
        val pushed = firebase.pushDocument(
            "safety_rules",
            rule.ruleKey.replace('/', '_'),
            mapOf(
                "ruleKey" to rule.ruleKey,
                "title" to rule.title,
                "description" to rule.description,
                "enabled" to rule.enabled,
                "value" to rule.value,
                "updatedAtMillis" to System.currentTimeMillis(),
                "ownerUid" to (firebase.currentUid() ?: "")
            )
        )
        if (pushed.isFailure) {
            queueSync("SAFETY_RULE", rule.ruleKey)
        }
    }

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


    // ---- Live receive (Firestore snapshot listeners -> Room) ----

    /**
     * Starts live listeners for messages, commands, alerts, locations,
     * device status, gallery index, synced apps, screen-share frames,
     * call signals and safety rules/config. Both apps use the SAME parent Firebase account, so
     * ownerUid matches. [onRemoteCommand] fires on the CHILD for each new
     * Pending command (once per process); execution/consent is the child
     * app's job. Safe to call repeatedly; no-op when signed out.
     */
    fun startLiveSync(role: String, onRemoteCommand: ((RemoteCommand) -> Unit)? = null) {
        if (!firebase.isConfigured || firebase.currentUid() == null) return
        // Already listening for this role (e.g. foreground service + UI):
        // just swap the command handler, keep the single listener set so
        // commands are never executed twice.
        if (_liveSyncActive.value && liveRole == role) {
            commandHandler = onRemoteCommand
            return
        }
        stopLiveSync()
        liveRole = role
        commandHandler = onRemoteCommand
        val regs = mutableListOf<ListenerRegistration>()

        firebase.listenOwned("guardian_messages") { docs ->
            syncScope.launch {
                docs.forEach { (remoteId, data) ->
                    if (database.messageDao().countByRemoteId(remoteId) == 0) {
                        database.messageDao().insert(
                            GuardianMessage(
                                conversationId = data.str("conversationId", DEFAULT_CONVERSATION),
                                senderRole = data.str("senderRole", "PARENT"),
                                senderName = data.str("senderName", "Parent"),
                                body = data.str("body", ""),
                                sentAtMillis = data.long("sentAtMillis"),
                                read = data.str("senderRole", "") == role,
                                synced = true,
                                remoteId = remoteId,
                                type = data.str("type", "TEXT"),
                                mediaUrl = data.str("mediaUrl", ""),
                                durationSec = data.long("durationSec").toInt()
                            )
                        )
                    }
                }
                preferences.setLastSyncMillis(System.currentTimeMillis())
            }
        }?.let { regs += it }

        firebase.listenOwned("remote_commands") { docs ->
            syncScope.launch {
                docs.forEach { (remoteId, data) ->
                    val incoming = RemoteCommand(
                        deviceId = data.str("deviceId", ""),
                        type = data.str("type", ""),
                        payload = data.str("payload", ""),
                        status = data.str("status", "Pending"),
                        createdAtMillis = data.long("createdAtMillis"),
                        updatedAtMillis = data.long("updatedAtMillis"),
                        remoteId = remoteId,
                        resultUrl = data.str("resultUrl", ""),
                        resultText = data.str("resultText", "")
                    )
                    val local = database.remoteCommandDao().findByRemoteId(remoteId)
                    if (local == null) {
                        database.remoteCommandDao().insert(incoming)
                    } else if (local.status != incoming.status ||
                        local.resultUrl != incoming.resultUrl ||
                        local.resultText != incoming.resultText
                    ) {
                        database.remoteCommandDao().update(
                            local.copy(
                                status = incoming.status,
                                resultUrl = incoming.resultUrl,
                                resultText = incoming.resultText,
                                updatedAtMillis = incoming.updatedAtMillis
                            )
                        )
                    }
                    if (role == "CHILD" && incoming.status == "Pending" &&
                        incoming.type.isNotBlank() && handledCommandIds.add(remoteId)
                    ) {
                        commandHandler?.invoke(incoming)
                    }
                }
            }
        }?.let { regs += it }

        firebase.listenOwned("notifications") { docs ->
            syncScope.launch {
                docs.forEach { (remoteId, data) ->
                    if (database.alertDao().countByRemoteId(remoteId) == 0) {
                        database.alertDao().insert(
                            SafetyAlert(
                                type = data.str("type", "SAFETY"),
                                title = data.str("title", "Guardian alert"),
                                body = data.str("body", ""),
                                createdAtMillis = data.long("createdAtMillis"),
                                read = false,
                                remoteId = remoteId
                            )
                        )
                    }
                }
            }
        }?.let { regs += it }

        firebase.listenOwned("location_shares") { docs ->
            syncScope.launch {
                docs.forEach { (remoteId, data) ->
                    if (database.locationDao().countByRemoteId(remoteId) == 0) {
                        database.locationDao().insert(
                            LocationRecord(
                                remoteId = remoteId,
                                deviceId = data.str("deviceId", ""),
                                latitude = data.double("latitude"),
                                longitude = data.double("longitude"),
                                accuracyMeters = data.double("accuracyMeters").toFloat(),
                                recordedAtMillis = data.long("recordedAtMillis")
                            )
                        )
                    }
                }
            }
        }?.let { regs += it }

        firebase.listenOwned("device_status") { docs ->
            syncScope.launch {
                docs.forEach { (remoteId, data) ->
                    (data["toggles"] as? Map<*, *>)?.let { raw ->
                        _remoteToggles.value = raw.entries.associate {
                            it.key.toString() to (it.value as? Boolean ?: false)
                        }
                    }
                    val deviceId = data.str("deviceId", remoteId)
                    if (deviceId.isNotBlank()) {
                        val existing = database.pairedDeviceDao().find(deviceId)
                        database.pairedDeviceDao().upsert(
                            PairedDevice(
                                deviceId = deviceId,
                                deviceName = data.str("deviceName", existing?.deviceName ?: "Child device"),
                                model = data.str("model", existing?.model ?: ""),
                                androidVersion = data.str("androidVersion", existing?.androidVersion ?: ""),
                                ownerParentId = existing?.ownerParentId ?: "",
                                paired = true,
                                revoked = existing?.revoked ?: false,
                                batteryPercent = data.long("batteryPercent").toInt(),
                                networkType = data.str("networkType", existing?.networkType ?: ""),
                                lastSyncMillis = data.long("updatedAtMillis"),
                                pairedAtMillis = existing?.pairedAtMillis ?: System.currentTimeMillis()
                            )
                        )
                    }
                }
                preferences.setLastSyncMillis(System.currentTimeMillis())
            }
        }?.let { regs += it }

        firebase.listenOwned("gallery_items") { docs ->
            syncScope.launch {
                if (docs.isNotEmpty()) {
                    database.galleryDao().upsertAll(docs.map { (remoteId, data) ->
                        GalleryItem(
                            remoteId = remoteId,
                            deviceId = data.str("deviceId", ""),
                            mediaStoreId = data.long("mediaStoreId"),
                            displayName = data.str("displayName", "media"),
                            mimeType = data.str("mimeType", "image/jpeg"),
                            sizeBytes = data.long("sizeBytes"),
                            dateAddedMillis = data.long("dateAddedMillis"),
                            durationMillis = data.long("durationMillis"),
                            isVideo = data["isVideo"] as? Boolean ?: false,
                            thumbnailBase64 = data.str("thumbnailBase64", ""),
                            updatedAtMillis = data.long("updatedAtMillis")
                        )
                    })
                }
            }
        }?.let { regs += it }

        firebase.listenOwned("synced_apps") { docs ->
            syncScope.launch {
                if (docs.isNotEmpty()) {
                    database.syncedAppDao().upsertAll(docs.map { (_, data) ->
                        SyncedApp(
                            packageName = data.str("packageName", ""),
                            label = data.str("label", ""),
                            deviceId = data.str("deviceId", ""),
                            updatedAtMillis = data.long("updatedAtMillis")
                        )
                    }.filter { it.packageName.isNotBlank() })
                }
            }
        }?.let { regs += it }

        firebase.listenOwned("sharing_sessions") { docs ->
            val latest = docs.maxByOrNull { it.second.long("updatedAtMillis") }
            _sharingFrame.value = latest?.let { (_, data) ->
                SharingFrame(
                    frameUrl = data.str("frameUrl", ""),
                    frameBase64 = data.str("frameBase64", ""),
                    active = data["active"] as? Boolean ?: false,
                    deviceId = data.str("deviceId", ""),
                    updatedAtMillis = data.long("updatedAtMillis")
                )
            }
        }?.let { regs += it }

        firebase.listenOwned("calls") { docs ->
            val ringing = docs
                .map { (id, data) ->
                    CallSignal(
                        callId = id,
                        callerRole = data.str("callerRole", ""),
                        status = data.str("status", ""),
                        createdAtMillis = data.long("createdAtMillis")
                    )
                }
                .filter { it.status == "ringing" && it.callerRole.isNotBlank() && it.callerRole != role }
                .maxByOrNull { it.createdAtMillis }
            _incomingCall.value = ringing
        }?.let { regs += it }

        // Safety rules / config pushed by the other phone (see upsertRule).
        // Applied straight to Room via the DAO — deliberately NOT via
        // upsertRule(), so receiving a rule never re-pushes it (no echo loop).
        firebase.listenOwned("safety_rules") { docs ->
            syncScope.launch {
                docs.forEach { (remoteId, data) ->
                    val ruleKey = data.str("ruleKey", remoteId)
                    if (ruleKey.isNotBlank()) {
                        database.safetyRuleDao().upsert(
                            SafetyRule(
                                ruleKey = ruleKey,
                                title = data.str("title", ruleKey),
                                description = data.str("description", ""),
                                enabled = data["enabled"] as? Boolean ?: false,
                                value = data.str("value", "")
                            )
                        )
                    }
                }
                if (docs.isNotEmpty()) {
                    preferences.setLastSyncMillis(System.currentTimeMillis())
                }
            }
        }?.let { regs += it }

        registrations = regs
        _liveSyncActive.value = regs.isNotEmpty()
    }

    fun stopLiveSync() {
        registrations.forEach { try { it.remove() } catch (e: Exception) { } }
        registrations = emptyList()
        liveRole = null
        commandHandler = null
        _liveSyncActive.value = false
    }

    /** Child publishes its real device status so the parent dashboard is live. */
    suspend fun publishDeviceStatus(
        deviceId: String,
        deviceName: String,
        model: String,
        androidVersion: String,
        batteryPercent: Int,
        networkType: String,
        toggles: Map<String, Boolean> = emptyMap()
    ) {
        firebase.pushDeviceStatus(
            deviceId,
            mapOf(
                "deviceId" to deviceId,
                "deviceName" to deviceName,
                "model" to model,
                "androidVersion" to androidVersion,
                "batteryPercent" to batteryPercent,
                "networkType" to networkType,
                "toggles" to toggles,
                "updatedAtMillis" to System.currentTimeMillis()
            )
        )
    }

    /** Child publishes its launcher app list (capped) for parent "Open app". */
    suspend fun publishSyncedApps(deviceId: String, apps: List<Pair<String, String>>) {
        val now = System.currentTimeMillis()
        apps.take(200).forEach { (packageName, label) ->
            firebase.pushDocument(
                "synced_apps", packageName.replace('.', '_'),
                mapOf(
                    "packageName" to packageName,
                    "label" to label,
                    "deviceId" to deviceId,
                    "updatedAtMillis" to now,
                    "ownerUid" to (firebase.currentUid() ?: "")
                )
            )
        }
        database.syncedAppDao().upsertAll(
            apps.take(200).map { SyncedApp(it.first, it.second, deviceId, now) }
        )
    }

    /** Child publishes gallery metadata + thumbnails (originals stay on device). */
    suspend fun publishGalleryItems(items: List<GalleryItem>): Int {
        var published = 0
        items.forEach { item ->
            val result = firebase.pushDocument(
                "gallery_items", item.remoteId.replace(':', '_'),
                mapOf(
                    "deviceId" to item.deviceId,
                    "mediaStoreId" to item.mediaStoreId,
                    "displayName" to item.displayName,
                    "mimeType" to item.mimeType,
                    "sizeBytes" to item.sizeBytes,
                    "dateAddedMillis" to item.dateAddedMillis,
                    "durationMillis" to item.durationMillis,
                    "isVideo" to item.isVideo,
                    "thumbnailBase64" to item.thumbnailBase64,
                    "updatedAtMillis" to item.updatedAtMillis,
                    "ownerUid" to (firebase.currentUid() ?: "")
                )
            )
            if (result.isSuccess) published++
        }
        database.galleryDao().upsertAll(items)
        return published
    }

    companion object {
        fun newDeviceId(): String = "device-" + UUID.randomUUID().toString().take(12)
        const val DEFAULT_CONVERSATION = "family"
    }
}


private fun Map<String, Any?>.str(key: String, fallback: String): String =
    (this[key] as? String)?.takeIf { it.isNotBlank() } ?: fallback

private fun Map<String, Any?>.long(key: String): Long = when (val value = this[key]) {
    is Long -> value
    is Int -> value.toLong()
    is Double -> value.toLong()
    else -> 0L
}

private fun Map<String, Any?>.double(key: String): Double = when (val value = this[key]) {
    is Double -> value
    is Long -> value.toDouble()
    is Int -> value.toDouble()
    else -> 0.0
}
