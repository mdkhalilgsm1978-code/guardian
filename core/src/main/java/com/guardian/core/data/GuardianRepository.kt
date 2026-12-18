package com.guardian.core.data

import com.google.firebase.firestore.ListenerRegistration
import com.guardian.core.firebase.FirebaseGateway
import com.guardian.core.pairing.PairingManager
import com.guardian.core.security.PasswordHasher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID

/** Latest near-live screen-share frame published by the child device. */
data class SharingFrame(
    val frameUrl: String,
    val frameBase64: String = "",
    val active: Boolean,
    val deviceId: String,
    val updatedAtMillis: Long,
    val audioBase64: String = "",
    val audioSeq: Long = 0L,
    val audioSampleRate: Int = 16000,
    val audioChannels: Int = 1,
    val audioEncoding: String = "",
    val audioMode: String = "",
    val audioError: String = "",
    val audioUpdatedAtMillis: Long = 0L
)

/** Child pairing link state, driven by device_links/{childUid}. */
data class PairingLinkState(
    val connected: Boolean = false,
    val waiting: Boolean = false,
    val revoked: Boolean = false,
    val parentEmail: String = "",
    val ownerUid: String = "",
    val deviceId: String = ""
)

/**
 * One completed file_transfers item for the parent Folder (screenshot /
 * photo / video / voice / gallery). [reference] is the
 * "firestore://file_transfers/<fileId>" string used to resolve bytes.
 */
data class FolderMediaItem(
    val fileId: String,
    val reference: String,
    val name: String,
    val kind: String, // screenshot | photo | video | voice | gallery | file
    val mimeType: String,
    val sizeBytes: Long,
    val createdAtMillis: Long,
    val deviceId: String = "",
    val commandRemoteId: String = ""
)

/** Child setup-checklist ticks as synced in device_status/{deviceId}. */
data class DeviceChecklist(
    val deviceId: String,
    val items: Map<String, Boolean> = emptyMap(),
    val updatedAtMillis: Long = 0L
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
    /**
     * Paired devices, de-duplicated by stable deviceId (latest record
     * wins). Legacy rows created before v1.4.0 — when every pairing
     * attempt invented a fresh deviceId — can still exist in Room; the
     * UI must never show the same physical phone twice.
     */
    /** Ids already queued for persistent auto-hide (avoid repeat writes). */
    private val autoHideQueued = mutableSetOf<String>()

    /**
     * Visible devices: hidden ids removed, same-id rows merged, and
     * legacy duplicates (same model + name as a newer/online device,
     * themselves long-offline) auto-hidden persistently. Two genuinely
     * different phones that are both recently online are both kept.
     */
    val devices: Flow<List<PairedDevice>> = combine(
        database.pairedDeviceDao().observeAll(),
        preferences.hiddenDeviceIds,
        preferences.activeDeviceId
    ) { list, hidden, activeId ->
        val visible = list.filter { it.deviceId !in hidden }
            .groupBy { it.deviceId }
            .values.map { group ->
                group.maxWithOrNull(
                    compareBy<PairedDevice> { it.lastSyncMillis }.thenBy { it.pairedAtMillis }
                )!!
            }
        val now = System.currentTimeMillis()
        fun online(d: PairedDevice) =
            !d.revoked && d.lastSyncMillis > 0 && now - d.lastSyncMillis < 10 * 60 * 1000
        val losers = mutableSetOf<String>()
        visible.filter { it.model.isNotBlank() && it.deviceName.isNotBlank() }
            .groupBy { it.model.trim().lowercase() + "|" + it.deviceName.trim().lowercase() }
            .values.filter { it.size > 1 }
            .forEach { group ->
                // A freshly (re)paired device is the real phone, even
                // if a legacy duplicate row has a newer lastSync: it
                // must win and must never be auto-hidden (v1.5.0
                // re-pair bug — the re-paired phone vanished here).
                fun freshPairing(d: PairedDevice) =
                    d.paired && !d.revoked && d.pairedAtMillis > 0 &&
                        now - d.pairedAtMillis < 24 * 60 * 60 * 1000
                val winner = group.maxWithOrNull(
                    compareBy<PairedDevice> { if (freshPairing(it)) 1 else 0 }
                        .thenBy { if (online(it)) 1 else 0 }
                        .thenBy { it.pairedAtMillis }
                        .thenBy { it.lastSyncMillis }
                )!!
                group.filter { it.deviceId != winner.deviceId }.forEach { dup ->
                    val longOffline = dup.lastSyncMillis <= 0 ||
                        now - dup.lastSyncMillis > 60 * 60 * 1000
                    val winnerFresher = online(winner) ||
                        winner.lastSyncMillis > dup.lastSyncMillis + 60 * 60 * 1000 ||
                        winner.pairedAtMillis > dup.pairedAtMillis
                    if (longOffline && winnerFresher &&
                        !freshPairing(dup) && dup.deviceId != activeId
                    ) losers += dup.deviceId
                }
            }
        val fresh = losers - autoHideQueued
        if (fresh.isNotEmpty()) {
            autoHideQueued += fresh
            syncScope.launch {
                runCatching { preferences.addHiddenDeviceIds(fresh) }
            }
        }
        visible.filter { it.deviceId !in losers }
            .sortedWith(
                compareByDescending<PairedDevice> { if (online(it)) 1 else 0 }
                    .thenByDescending { it.lastSyncMillis }
                    .thenByDescending { it.pairedAtMillis }
            )
    }

    /** Hidden duplicate/legacy rows still in Room (for "Clean old devices"). */
    val hiddenDeviceCount: Flow<Int> = combine(
        database.pairedDeviceDao().observeAll(),
        preferences.hiddenDeviceIds
    ) { list, hidden -> list.count { it.deviceId in hidden } }
    /**
     * Alerts with read/deleted state that survives listener replays:
     * deleted remoteIds never reappear, read remoteIds stay read even if
     * the cloud update failed, and legacy duplicates (same alert inserted
     * locally without remoteId + again from cloud) collapse to one row.
     */
    val alerts: Flow<List<SafetyAlert>> = combine(
        database.alertDao().observeAll(),
        preferences.readAlertIds,
        preferences.deletedAlertIds
    ) { list, readIds, deletedIds ->
        list.filter { it.remoteId.isBlank() || it.remoteId !in deletedIds }
            .map { if (it.remoteId in readIds && !it.read) it.copy(read = true) else it }
            .groupBy { alert ->
                if (alert.remoteId.isNotBlank()) "id:${alert.remoteId}"
                else "legacy:${alert.type}|${alert.title}|${alert.body}|${alert.createdAtMillis / 120000}"
            }
            .values.map { group ->
                // Prefer the cloud-linked row; read wins over unread.
                group.sortedWith(
                    compareByDescending<SafetyAlert> { it.remoteId.isNotBlank() }
                        .thenByDescending { it.read }
                        .thenByDescending { it.createdAtMillis }
                ).first().let { winner ->
                    if (group.any { it.read } && !winner.read) winner.copy(read = true) else winner
                }
            }
            .sortedByDescending { it.createdAtMillis }
    }
    /** Command keys already queued for auto-expire cleanup (once each). */
    private val commandExpireQueued = mutableSetOf<String>()

    private fun commandKey(command: RemoteCommand): String =
        command.remoteId.ifBlank { "local:${command.id}" }

    private fun isTerminalCommand(command: RemoteCommand): Boolean =
        command.status == "Completed" || command.status == "Failed"

    /** Failed >24h ago, or terminal result seen in a previous session. */
    private fun isExpiredCommand(
        command: RemoteCommand,
        seen: Map<String, Long>,
        now: Long
    ): Boolean {
        if (!isTerminalCommand(command)) return false
        if (command.status == "Failed") {
            val finishedAt = maxOf(command.updatedAtMillis, command.createdAtMillis)
            if (finishedAt > 0 && now - finishedAt > FAILED_COMMAND_TTL_MILLIS) return true
        }
        val seenAt = seen[commandKey(command)] ?: return false
        return seenAt < PROCESS_STARTED_AT_MILLIS
    }

    /**
     * v1.5.0: a parent command the child never acked (still Pending —
     * not received, or sitting unapproved in the child approval inbox)
     * expires after [PENDING_COMMAND_TTL_MILLIS]. Processing is the
     * ack: once the child reports it (capture/upload in flight) the
     * command is NEVER killed by this timer. REQUEST_TIME is the
     * child's own request to the parent, so it is exempt.
     */
    private fun isStalePending(command: RemoteCommand, now: Long): Boolean {
        if (command.status != "Pending") return false
        if (command.type == "REQUEST_TIME" || command.deviceId == "parent") return false
        val sentAt = maxOf(command.createdAtMillis, command.updatedAtMillis)
        if (sentAt <= 0L) return true // legacy row with no timestamp
        return now - sentAt > PENDING_COMMAND_TTL_MILLIS
    }

    /**
     * Command history for the parent UI: deleted/expired entries never
     * reappear (persistent deleted-id set), failed commands auto-expire
     * after 24h, and completed/failed results the parent already saw in
     * a previous app session are hidden on the next launch. Pending /
     * Processing are never auto-removed. Expired rows are cleaned up
     * silently (cloud delete best-effort); rows carrying a media result
     * are kept locally so Folder media is unaffected. Un-acked Pending
     * older than 10s is hidden immediately and expired in the
     * background (see [expireStalePendingCommands]); Processing is
     * never auto-removed.
     */
    val commands: Flow<List<RemoteCommand>> = combine(
        database.remoteCommandDao().observeAll(),
        preferences.deletedCommandIds,
        preferences.seenCommands
    ) { list, deletedIds, seen ->
        val now = System.currentTimeMillis()
        val expired = list.filter {
            commandKey(it) !in deletedIds && isExpiredCommand(it, seen, now)
        }
        val fresh = expired.map { commandKey(it) }.filter { it !in commandExpireQueued }
        if (fresh.isNotEmpty()) {
            commandExpireQueued += fresh
            val expiredRows = expired.filter { commandKey(it) in fresh }
            syncScope.launch { runCatching { purgeCommandHistory(expiredRows) } }
        }
        val stalePending = list.filter {
            commandKey(it) !in deletedIds && isStalePending(it, now)
        }
        if (stalePending.isNotEmpty()) {
            syncScope.launch { runCatching { expireStalePendingCommands() } }
        }
        list.filter {
            commandKey(it) !in deletedIds && !isExpiredCommand(it, seen, now) &&
                !isStalePending(it, now)
        }
    }

    /**
     * Raw commands for Folder merging: completed media results stay even
     * after their history entry is deleted/seen (Folder media is never
     * removed by history cleanup); failed rows follow history expiry so
     * old failures leave Folder too. Processing always shown; un-acked
     * Pending older than 10s leaves Folder too (v1.5.0).
     */
    val folderCommands: Flow<List<RemoteCommand>> = combine(
        database.remoteCommandDao().observeAll(),
        preferences.deletedCommandIds,
        preferences.seenCommands
    ) { list, deletedIds, seen ->
        val now = System.currentTimeMillis()
        list.filter { command ->
            when {
                isStalePending(command, now) -> false
                !isTerminalCommand(command) -> true
                command.status == "Completed" -> true
                else -> commandKey(command) !in deletedIds &&
                    !isExpiredCommand(command, seen, now)
            }
        }
    }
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
    private var liveOwnerUid: String? = null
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

    /** Child link state (connected / waiting / revoked by parent). */
    private val _pairingLink = MutableStateFlow(PairingLinkState())
    val pairingLink: StateFlow<PairingLinkState> = _pairingLink.asStateFlow()

    /**
     * Parent-controlled child settings as last synced in
     * safety_rules/remote_config (keys match the child toggle names plus
     * backgroundConnection / filterVpnEnabled / locationSharing /
     * locationHistory). Empty until a config doc exists, so previous
     * defaults are preserved on upgrade.
     */
    private val _remoteConfig = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val remoteConfig: StateFlow<Map<String, Boolean>> = _remoteConfig.asStateFlow()

    /** deviceId -> child setup checklist (parent Devices screen). */
    private val _deviceChecklists =
        MutableStateFlow<Map<String, DeviceChecklist>>(emptyMap())
    val deviceChecklists: StateFlow<Map<String, DeviceChecklist>> =
        _deviceChecklists.asStateFlow()

    private val _disconnectCodeExpiry = MutableStateFlow(0L)
    val disconnectCodeExpiry: StateFlow<Long> = _disconnectCodeExpiry.asStateFlow()

    // ---- Parent Folder (file_transfers metadata listener) ----
    private val _folderMedia = MutableStateFlow<List<FolderMediaItem>>(emptyList())
    val folderMedia: StateFlow<List<FolderMediaItem>> = _folderMedia.asStateFlow()
    private val _folderLoading = MutableStateFlow(false)
    val folderLoading: StateFlow<Boolean> = _folderLoading.asStateFlow()
    private val _folderError = MutableStateFlow<String?>(null)
    val folderError: StateFlow<String?> = _folderError.asStateFlow()
    private var folderRegistration: ListenerRegistration? = null

    /**
     * Devices known revoked/unlinked this session: their Folder media
     * is filtered out immediately and purged (media only exists while
     * a device is connected — v1.5.0).
     */
    private val revokedDeviceIds = mutableSetOf<String>()
    /** Devices whose Folder purge already ran this session. */
    private val folderPurgedDeviceIds = mutableSetOf<String>()

    /**
     * Paired (not revoked, not locally hidden) deviceIds from the last
     * cloud device_pairs snapshot; null until that snapshot arrives.
     * This is the authority for orphan purges: local Room alone cannot
     * tell "no device is paired" from "the pair has not synced to this
     * phone yet", and purging on the latter would delete a still-paired
     * child's Folder/Gallery/Apps from the cloud.
     */
    @Volatile private var cloudPairedDeviceIds: Set<String>? = null
    /** Orphan-purge signatures already run this session (no repeat cloud deletes). */
    private val orphanPurgeSignatures = mutableSetOf<String>()
    private val orphanPurgeMutex = Mutex()
    /** Approved pairing requests already reconciled this session. */
    private val reconciledPairingKeys = mutableSetOf<String>()
    /** When this child last sent a pairing request (stale-link guard). */
    @Volatile private var lastPairingRequestAtMillis: Long = 0L

    init {
        // Old un-acked Pending from a previous session is cleaned on
        // open, before any screen can show it (v1.5.0).
        syncScope.launch { runCatching { expireStalePendingCommands() } }
    }

    private var linkRegistration: ListenerRegistration? = null
    /** deviceId -> child anonymous uid, learned from device_pairs. */
    private val childUidByDeviceId = mutableMapOf<String, String>()
    private val pairingManager = PairingManager()

    fun messages(conversationId: String): Flow<List<GuardianMessage>> =
        database.messageDao().observeConversation(conversationId)

    suspend fun account(email: String): UserAccount? = database.userAccountDao().findByEmail(email)
    suspend fun saveAccount(account: UserAccount) = database.userAccountDao().upsert(account)
    suspend fun updatePassword(email: String, hash: String, salt: String) =
        database.userAccountDao().updatePassword(email, hash, salt)

    suspend fun saveDevice(device: PairedDevice) = database.pairedDeviceDao().upsert(device)

    /**
     * Removes a device on this phone, always: id goes into the persistent
     * hidden set first (so cloud listeners can never resurrect it), the
     * local row is deleted, and cloud cleanup is best-effort/silent.
     * Never throws and never surfaces raw Firestore errors to the UI.
     */
    suspend fun removeDevice(device: PairedDevice) {
        // Folder media exists only while connected: purge it first,
        // while the parent account can still delete the transfers.
        runCatching { deleteFolderMediaForDevice(device.deviceId) }
        runCatching { preferences.addHiddenDeviceIds(setOf(device.deviceId)) }
        if (preferences.activeDeviceId.first() == device.deviceId) {
            runCatching { preferences.setActiveDeviceId(null) }
        }
        runCatching { database.pairedDeviceDao().deleteByDeviceId(device.deviceId) }
        runCatching { cloudRemoveDevice(device.deviceId) }
    }

    /**
     * Deletes every Folder transfer belonging to [deviceId] — cloud
     * chunks + metadata, locally cached copies, hidden-id entries so
     * the listener can never resurrect them, and the media command
     * rows whose resultUrl would re-add them to Folder. Legacy
     * transfers with a blank deviceId are matched through their
     * command. Returns how many transfers were deleted/hidden.
     * Called on unlink/remove/revoke and child disconnect (v1.5.0).
     */
    suspend fun deleteFolderMediaForDevice(deviceId: String): Int {
        if (deviceId.isBlank()) return 0
        revokedDeviceIds += deviceId
        val knownLocalItems = _folderMedia.value.filter { it.deviceId == deviceId }
        _folderMedia.value = _folderMedia.value.filter { it.deviceId != deviceId }
        val deviceCommands = runCatching {
            database.remoteCommandDao().getByDeviceId(deviceId)
        }.getOrDefault(emptyList())
        val commandRemoteIds = deviceCommands.map { it.remoteId }
            .filter { it.isNotBlank() }.toSet()
        val commandReferences = deviceCommands.map { it.resultUrl.trim() }
            .filter { it.isNotBlank() }.toSet()
        var removed = 0
        val names = mutableListOf<String>()
        val hiddenIds = mutableSetOf<String>()
        if (firebase.isConfigured && firebase.currentUid() != null) {
            // Gallery index + synced apps for this device go too, so a
            // later device never inherits them (cloud + local below).
            listOf("gallery_items", "synced_apps").forEach { collection ->
                firebase.listOwnedDocuments(collection).onSuccess { docs ->
                    docs.forEach { (docId, data) ->
                        if (data.str("deviceId", "") != deviceId) return@forEach
                        if (firebase.deleteDocument(collection, docId).isFailure) {
                            queueCloudDelete(collection, docId)
                        }
                    }
                }
            }
            firebase.listOwnedDocuments("file_transfers").onSuccess { docs ->
                docs.forEach { (fileId, data) ->
                    val reference = "firestore://file_transfers/$fileId"
                    val belongs = data.str("deviceId", "") == deviceId ||
                        data.str("commandId", "") in commandRemoteIds ||
                        reference in commandReferences
                    if (!belongs) return@forEach
                    names += data.str("name", "")
                    hiddenIds += fileId
                    hiddenIds += reference
                    if (firebase.deleteFileTransfer(fileId).isSuccess) {
                        removed++
                    } else {
                        queueCloudDelete("file_transfers", fileId)
                        removed++
                    }
                }
            }
        }
        // Locally known items (covers offline / cloud list failure).
        knownLocalItems.forEach { item ->
            names += item.name
            hiddenIds += item.fileId
            hiddenIds += item.reference
        }
        hiddenIds += commandReferences
        if (hiddenIds.isNotEmpty()) {
            runCatching { preferences.addHiddenFolderIds(hiddenIds) }
        }
        firebase.deleteCachedFileTransfers(names.filter { it.isNotBlank() })
        // Media command rows (completed, failed and pending alike)
        // must not re-add the files or linger in Folder via the merge.
        val mediaRows = deviceCommands.filter {
            it.type in MEDIA_COMMAND_TYPES || it.resultUrl.isNotBlank()
        }
        if (mediaRows.isNotEmpty()) {
            runCatching {
                preferences.addDeletedCommandIds(mediaRows.map { commandKey(it) })
            }
            runCatching {
                database.remoteCommandDao().deleteByIds(mediaRows.map { it.id })
            }
        }
        runCatching { database.galleryDao().deleteByDeviceId(deviceId) }
        runCatching { database.syncedAppDao().deleteByDeviceId(deviceId) }
        _folderMedia.value = _folderMedia.value.filter { it.deviceId != deviceId }
        return removed
    }

    /** Paired, non-revoked, visible deviceIds in local Room right now. */
    private suspend fun localVisiblePairedDeviceIds(): Set<String> =
        runCatching { devices.first() }.getOrDefault(emptyList())
            .filter { it.paired && !it.revoked }
            .map { it.deviceId }
            .filter { it.isNotBlank() }
            .toSet()

    /**
     * Parent-side cache purge for the signed-out / Firebase-less case,
     * where no cloud device_pairs snapshot can authorise a cloud purge.
     * Local rows/cache for devices that are not locally paired are
     * dropped; nothing is hidden or deleted in the cloud, so if a pair
     * does exist there the listeners refill everything after sign-in.
     * No-op when signed in: the device_pairs snapshot drives the real
     * (cloud) purge instead. Called from ParentViewModel only — never
     * on the child phone, whose local gallery/apps are its own copies.
     */
    suspend fun purgeLegacyCacheIfNoLocalPair() {
        if (firebase.isConfigured && firebase.currentUid() != null) return
        purgeOrphanDeviceData(localVisiblePairedDeviceIds(), authoritativeCloud = false)
    }

    /**
     * Deletes Folder/Gallery/Apps data belonging to devices that are
     * NOT in [pairedDeviceIds] (legacy/orphan data from a device that
     * was unlinked, revoked or replaced), so with no paired device all
     * three are completely empty and a newly paired device only ever
     * sees its own files. A paired-but-offline device is in the set, so
     * its data is kept untouched — only the UI gates on pairing, never
     * on online state, and nothing is purged for mere offline-ness.
     *
     * [authoritativeCloud] must be true only when [pairedDeviceIds]
     * came from a cloud device_pairs snapshot (unioned with locally
     * visible paired devices): then cloud documents are deleted
     * best-effort (failures queue a silent CLOUD_DELETE retry) and
     * Folder/command ids are hidden persistently so listeners cannot
     * resurrect them. When false, only local rows/cache are dropped
     * and everything remains recoverable from the cloud.
     *
     * Blank-deviceId voice transfers are exempt from deletion: they
     * are parent-sent voice messages (the audio is a file_transfer),
     * not child Folder media. The Folder UI still hides them whenever
     * they do not belong to the active paired device.
     *
     * Runs once per paired-set signature per session; explicit
     * unlink/revoke/disconnect purge their device immediately via
     * [deleteFolderMediaForDevice] regardless of this guard.
     */
    suspend fun purgeOrphanDeviceData(
        pairedDeviceIds: Set<String>,
        authoritativeCloud: Boolean
    ) {
        val signature = (if (authoritativeCloud) "cloud:" else "local:") +
            pairedDeviceIds.filter { it.isNotBlank() }.sorted().joinToString(",")
        orphanPurgeMutex.withLock {
            if (!orphanPurgeSignatures.add(signature)) return
            runCatching {
                purgeOrphanDeviceDataLocked(pairedDeviceIds, authoritativeCloud)
            }
        }
    }

    private suspend fun purgeOrphanDeviceDataLocked(
        pairedDeviceIds: Set<String>,
        authoritativeCloud: Boolean
    ) {
        var keep = pairedDeviceIds.filter { it.isNotBlank() }.toSet()
        var keepRefreshedAtMillis = 0L
        // Re-check before every destructive step: a device that pairs
        // while this purge runs must never lose its first files to a
        // stale paired-set snapshot. Throttled: this is consulted per
        // document, and Room/DataStore must not be re-queried per doc.
        suspend fun refreshedKeep(): Set<String> {
            val now = System.currentTimeMillis()
            if (now - keepRefreshedAtMillis >= 2_000L) {
                keepRefreshedAtMillis = now
                keep = keep + (cloudPairedDeviceIds ?: emptySet()) +
                    localVisiblePairedDeviceIds()
            }
            return keep
        }
        val names = mutableListOf<String>()
        val hiddenIds = mutableSetOf<String>()

        // Media commands of orphan devices (Folder merge/pending/failed).
        val orphanCommands = runCatching {
            database.remoteCommandDao().getAll()
        }.getOrDefault(emptyList()).filter {
            it.type in MEDIA_COMMAND_TYPES && it.deviceId !in refreshedKeep()
        }
        val orphanCommandRemoteIds = orphanCommands.map { it.remoteId }
            .filter { it.isNotBlank() }.toSet()
        if (orphanCommands.isNotEmpty()) {
            if (authoritativeCloud) {
                runCatching {
                    preferences.addDeletedCommandIds(
                        orphanCommands.map { commandKey(it) }
                    )
                }
            }
            runCatching {
                database.remoteCommandDao()
                    .deleteByIds(orphanCommands.map { it.id })
            }
        }

        // Local gallery index + synced apps of orphan devices.
        val orphanGallery = runCatching {
            database.galleryDao().getAll()
        }.getOrDefault(emptyList()).filter { it.deviceId !in refreshedKeep() }
        if (orphanGallery.isNotEmpty()) {
            runCatching {
                database.galleryDao()
                    .deleteByRemoteIds(orphanGallery.map { it.remoteId })
            }
        }
        val orphanApps = runCatching {
            database.syncedAppDao().getAll()
        }.getOrDefault(emptyList()).filter { it.deviceId !in refreshedKeep() }
        if (orphanApps.isNotEmpty()) {
            runCatching {
                database.syncedAppDao()
                    .deleteByPackageNames(orphanApps.map { it.packageName })
            }
        }

        // In-memory Folder state + locally cached transfer files.
        val orphanFolderItems = _folderMedia.value.filter {
            it.deviceId !in refreshedKeep() &&
                !(it.deviceId.isBlank() && it.kind == "voice")
        }
        orphanFolderItems.forEach { item ->
            names += item.name
            hiddenIds += item.fileId
            hiddenIds += item.reference
        }
        _folderMedia.value = _folderMedia.value.filter {
            it.deviceId in keep || (it.deviceId.isBlank() && it.kind == "voice")
        }

        if (authoritativeCloud && firebase.isConfigured &&
            firebase.currentUid() != null
        ) {
            // Cloud Folder transfers of orphan devices (legacy blank
            // deviceId matched through its media command). Parent-sent
            // voice messages (blank deviceId, kind voice) are kept.
            firebase.listOwnedDocuments("file_transfers").onSuccess { docs ->
                docs.forEach { (fileId, data) ->
                    val deviceId = data.str("deviceId", "")
                    if (deviceId in refreshedKeep()) return@forEach
                    val path = data.str("path", "")
                    val kind = data.str("kind", "").ifBlank {
                        inferFolderKind(
                            path, data.str("mime", "application/octet-stream")
                        )
                    }
                    val parentVoice = deviceId.isBlank() && kind == "voice" &&
                        data.str("commandId", "") !in orphanCommandRemoteIds
                    if (parentVoice) return@forEach
                    names += data.str("name", "")
                    hiddenIds += fileId
                    hiddenIds += "firestore://file_transfers/$fileId"
                    if (firebase.deleteFileTransfer(fileId).isFailure) {
                        queueCloudDelete("file_transfers", fileId)
                    }
                }
            }
            // Cloud gallery index + synced apps of orphan devices.
            listOf("gallery_items", "synced_apps").forEach { collection ->
                firebase.listOwnedDocuments(collection).onSuccess { docs ->
                    docs.forEach { (docId, data) ->
                        if (data.str("deviceId", "") in refreshedKeep()) {
                            return@forEach
                        }
                        if (firebase.deleteDocument(collection, docId)
                                .isFailure
                        ) {
                            queueCloudDelete(collection, docId)
                        }
                    }
                }
            }
            // Cloud media-command documents of orphan devices.
            orphanCommands.forEach { command ->
                if (command.remoteId.isBlank()) return@forEach
                if (firebase.deleteDocument(
                        "remote_commands", command.remoteId
                    ).isFailure
                ) {
                    queueCloudDelete("remote_commands", command.remoteId)
                }
            }
            if (hiddenIds.isNotEmpty()) {
                runCatching { preferences.addHiddenFolderIds(hiddenIds) }
            }
            _folderMedia.value = _folderMedia.value.filter {
                it.deviceId in keep ||
                    (it.deviceId.isBlank() && it.kind == "voice")
            }
        }
        firebase.deleteCachedFileTransfers(names.filter { it.isNotBlank() })
    }

    /** Deletes local rows for hidden duplicates; hidden ids stay hidden. */
    suspend fun cleanHiddenDevices(): Int {
        val hidden = preferences.hiddenDeviceIds.first()
        if (hidden.isEmpty()) return 0
        val rows = database.pairedDeviceDao().observeAll().first()
            .filter { it.deviceId in hidden }
        rows.forEach { row ->
            runCatching { deleteFolderMediaForDevice(row.deviceId) }
            runCatching { database.pairedDeviceDao().deleteByDeviceId(row.deviceId) }
            runCatching { cloudRemoveDevice(row.deviceId) }
        }
        return rows.size
    }

    /** Queues a silent cloud-delete retry (drained by SyncWorker). */
    suspend fun queueCloudDelete(collection: String, documentId: String) {
        if (documentId.isBlank()) return
        runCatching { queueSync("CLOUD_DELETE", "$collection|$documentId") }
    }

    /**
     * Best-effort cloud cleanup for one device. Only documents the
     * signed-in parent actually owns (ownerUid == uid) are touched:
     * legacy docs with a missing/foreign ownerUid are exactly what the
     * security rules deny (PERMISSION_DENIED), so they are skipped
     * silently instead of erroring. Transient failures queue a retry.
     */
    private suspend fun cloudRemoveDevice(deviceId: String) {
        if (!firebase.isConfigured) return
        val uid = firebase.currentUid() ?: return
        val pair = firebase.getDocument("device_pairs", deviceId).getOrNull()
        if (pair != null && pair["ownerUid"] == uid) {
            val childUid = (pair["childUid"] as? String)
                ?: childUidByDeviceId[deviceId]
            if (!childUid.isNullOrBlank()) {
                val link = firebase.getDocument("device_links", childUid).getOrNull()
                if (link != null && link["ownerUid"] == uid) {
                    val r = firebase.deleteDocument("device_links", childUid)
                    if (r.isFailure) queueCloudDelete("device_links", childUid)
                }
            }
            if (!childUid.isNullOrBlank()) {
                // So an approved-request reconcile can never resurrect
                // a device the parent deliberately removed.
                val request = firebase.getDocument("pairing_requests", childUid)
                    .getOrNull()
                if (request != null && request["ownerUid"] == uid) {
                    val r = firebase.deleteDocument("pairing_requests", childUid)
                    if (r.isFailure) queueCloudDelete("pairing_requests", childUid)
                }
            }
            val r = firebase.deleteDocument("device_pairs", deviceId)
            if (r.isFailure) queueCloudDelete("device_pairs", deviceId)
        }
        // device_status may exist even without a pair doc.
        val status = firebase.getDocument("device_status", deviceId).getOrNull()
        if (status != null && status["ownerUid"] == uid) {
            val r = firebase.deleteDocument("device_status", deviceId)
            if (r.isFailure) queueCloudDelete("device_status", deviceId)
        }
    }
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
        val uploaded = uploadMediaFile(
            "voice/${System.currentTimeMillis()}-${audioFile.name}", audioFile, "audio/mp4",
            kind = "voice"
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

    /**
     * Uploads media for the parent Folder with kind/device metadata.
     * The gateway retries the transfer once; a final failure is queued as
     * a pending-sync event (visible, never silent) and returned so the
     * caller can mark its command Failed with the error.
     */
    suspend fun uploadMediaFile(
        path: String,
        file: File,
        mimeType: String,
        kind: String,
        commandRemoteId: String = ""
    ): Result<String> {
        val deviceId = preferences.deviceId.first() ?: ""
        val result = firebase.uploadFile(path, file, mimeType, kind, deviceId, commandRemoteId)
        if (result.isFailure) {
            queueSync(
                "MEDIA_UPLOAD",
                "$kind|$path|${file.absolutePath}|" +
                    (result.exceptionOrNull()?.message ?: "upload failed")
            )
        }
        return result
    }

    /** Bytes variant of [uploadMediaFile] (screenshots). */
    suspend fun uploadMediaBytes(
        path: String,
        bytes: ByteArray,
        mimeType: String,
        kind: String,
        commandRemoteId: String = ""
    ): Result<String> {
        val deviceId = preferences.deviceId.first() ?: ""
        val result = firebase.uploadBytes(path, bytes, mimeType, kind, deviceId, commandRemoteId)
        if (result.isFailure) {
            queueSync(
                "MEDIA_UPLOAD",
                "$kind|$path||" + (result.exceptionOrNull()?.message ?: "upload failed")
            )
        }
        return result
    }

    /** Deletes a Folder transfer (chunks + metadata) from Firestore. */
    suspend fun deleteFolderMedia(reference: String): Result<Unit> =
        firebase.deleteFileTransfer(reference)

    /** Local status of a command by remote id (watchdogs / recovery). */
    suspend fun commandStatus(remoteId: String): String? =
        database.remoteCommandDao().findByRemoteId(remoteId)?.status

    /**
     * Loads a bitmap from a firestore:// reference or https:// URL.
     * [maxDimension] > 0 downsamples during decode (Folder thumbnails).
     */
    suspend fun loadMediaBitmap(
        reference: String,
        maxDimension: Int = 0
    ): android.graphics.Bitmap? {
        val bytes = resolveMediaBytes(reference).getOrNull() ?: return null
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            if (maxDimension <= 0) {
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } else {
                val bounds = android.graphics.BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= maxDimension ||
                    bounds.outHeight / (sample * 2) >= maxDimension
                ) {
                    sample *= 2
                }
                val options = android.graphics.BitmapFactory.Options().apply {
                    inSampleSize = sample
                }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            }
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
        // One stable id for the local row AND the cloud document, so the
        // notifications listener dedupes instead of adding an unread copy.
        val alertId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        database.alertDao().insert(
            SafetyAlert(
                type = type, title = title, body = body,
                createdAtMillis = now, read = false, remoteId = alertId
            )
        )
        if (firebase.pushAlert(type, title, body, alertId, now).isFailure) {
            queueSync("ALERT", "$alertId|$now|$type|$title|$body")
        }
    }

    /** Public alias: stores the alert locally and pushes it to the cloud. */
    suspend fun pushAlertPublic(type: String, title: String, body: String) = addAlert(type, title, body)

    suspend fun markAlertRead(id: Long) {
        val alert = database.alertDao().getById(id)
        database.alertDao().markRead(id)
        val remoteId = alert?.remoteId.orEmpty()
        if (remoteId.isNotBlank()) {
            // Persist locally first (listener can never resurrect unread),
            // then sync the read flag to cloud best-effort.
            preferences.addReadAlertIds(listOf(remoteId))
            firebase.updateDocument(
                "notifications", remoteId,
                mapOf("isRead" to true, "readAtMillis" to System.currentTimeMillis())
            )
        }
    }

    suspend fun markAllAlertsRead() {
        val all = database.alertDao().getAll()
        database.alertDao().markAllRead()
        val remoteIds = all.map { it.remoteId }.filter { it.isNotBlank() }.distinct()
        if (remoteIds.isNotEmpty()) {
            preferences.addReadAlertIds(remoteIds)
            remoteIds.forEach { remoteId ->
                firebase.updateDocument(
                    "notifications", remoteId,
                    mapOf("isRead" to true, "readAtMillis" to System.currentTimeMillis())
                )
            }
        }
    }

    /** Delete one notification: gone locally for good, cloud best-effort. */
    suspend fun deleteAlert(id: Long) {
        val alert = database.alertDao().getById(id) ?: return
        val remoteId = alert.remoteId
        if (remoteId.isNotBlank()) preferences.addDeletedAlertIds(listOf(remoteId))
        database.alertDao().deleteById(id)
        if (remoteId.isNotBlank()) firebase.deleteDocument("notifications", remoteId)
    }

    /** Clear all notifications: none of them ever come back. */
    suspend fun clearAllAlerts() {
        val remoteIds = database.alertDao().getAll()
            .map { it.remoteId }.filter { it.isNotBlank() }.distinct()
        if (remoteIds.isNotEmpty()) preferences.addDeletedAlertIds(remoteIds)
        database.alertDao().deleteAll()
        remoteIds.forEach { firebase.deleteDocument("notifications", it) }
    }

    /** Marks terminal command results as seen (Commands/Folder viewed). */
    suspend fun markCommandsSeen(commands: Collection<RemoteCommand>) {
        val keys = commands.filter { isTerminalCommand(it) }.map { commandKey(it) }
        if (keys.isNotEmpty()) {
            runCatching {
                preferences.addSeenCommands(keys, System.currentTimeMillis())
            }
        }
    }

    /**
     * Removes command-history entries for good: keys go into the
     * persistent deleted set first (cloud listener can never resurrect
     * them), local rows without a media result are deleted (media rows
     * stay for Folder), cloud delete is best-effort/silent with a quiet
     * retry queue. Callers decide which statuses are included.
     */
    private suspend fun purgeCommandHistory(rows: Collection<RemoteCommand>) {
        if (rows.isEmpty()) return
        runCatching { preferences.addDeletedCommandIds(rows.map { commandKey(it) }) }
        rows.forEach { command ->
            // A deleted Pending row has no media result by definition;
            // completed media rows stay locally for Folder.
            if (command.resultUrl.isBlank() || command.status == "Pending") {
                runCatching { database.remoteCommandDao().deleteById(command.id) }
            }
            if (command.remoteId.isNotBlank() && firebase.isConfigured) {
                val result = firebase.deleteDocument("remote_commands", command.remoteId)
                if (result.isFailure) {
                    queueCloudDelete("remote_commands", command.remoteId)
                }
            }
        }
    }

    /**
     * v1.5.0: expires every un-acked Pending command older than 10s:
     * marked Failed in the cloud first (so a child that receives it
     * late, or still shows its approval dialog, can see it is dead),
     * then hidden/deleted locally. Processing (acked, uploading) is
     * never touched. Safe to call repeatedly and on either phone.
     * Returns how many commands expired.
     */
    suspend fun expireStalePendingCommands(): Int {
        val now = System.currentTimeMillis()
        val stale = runCatching { database.remoteCommandDao().getAll() }
            .getOrDefault(emptyList())
            .filter { isStalePending(it, now) }
        if (stale.isEmpty()) return 0
        val deletedIds = preferences.deletedCommandIds.first()
        val rows = stale.filter { commandKey(it) !in deletedIds }
        if (rows.isEmpty()) return 0
        runCatching { preferences.addDeletedCommandIds(rows.map { commandKey(it) }) }
        rows.forEach { command ->
            if (command.remoteId.isNotBlank() && firebase.isConfigured) {
                // Status first, delete after: never leave a live
                // Pending document the child could still execute.
                firebase.updateDocument(
                    "remote_commands", command.remoteId,
                    mapOf(
                        "status" to "Failed",
                        "resultText" to "Expired: the child device did not " +
                            "acknowledge or approve within 10 seconds. " +
                            "Please send it again.",
                        "updatedAtMillis" to now,
                        "ownerUid" to (firebase.currentOwnerUid() ?: "")
                    )
                )
            }
            runCatching {
                database.remoteCommandDao().update(
                    command.copy(
                        status = "Failed",
                        resultText = "Expired: not acknowledged within 10 seconds.",
                        updatedAtMillis = now
                    )
                )
            }
            runCatching { database.remoteCommandDao().deleteById(command.id) }
        }
        return rows.size
    }

    /**
     * Delete one history entry — completed, failed OR still Pending
     * (v1.5.0: a Pending row the parent deletes disappears from
     * Commands and Folder and its cloud document is deleted so the
     * child never executes it late).
     */
    suspend fun deleteCommandHistory(command: RemoteCommand) =
        purgeCommandHistory(listOf(command))

    /**
     * Clear all completed/failed history AND every un-acked Pending
     * command (v1.5.0). Processing commands are left alone: the child
     * acked them and an upload may be in flight.
     */
    suspend fun clearCommandHistory(): Int {
        val rows = database.remoteCommandDao().getAll()
            .filter { isTerminalCommand(it) || it.status == "Pending" }
        purgeCommandHistory(rows)
        return rows.size
    }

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
        // Un-acked after 10s => auto-expire (no-op if the child acked
        // with Processing in the meantime).
        syncScope.launch {
            delay(PENDING_COMMAND_TTL_MILLIS + 500L)
            runCatching { expireStalePendingCommands() }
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
                // Same media reference under both names; readers accept either.
                "resultRef" to resultUrl,
                "resultText" to resultText,
                "updatedAtMillis" to now
            )
            firebase.currentOwnerUid()?.let { fields["ownerUid"] = it }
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
        // Parent-only config: a child device applies remote_config, it
        // never writes it (Firestore rules enforce this too).
        if (rule.ruleKey == REMOTE_CONFIG_KEY &&
            preferences.appMode.first() == "CHILD"
        ) {
            return
        }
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
                "ownerUid" to (firebase.currentOwnerUid() ?: "")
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


    // ---- v1.4.0 pairing (parent code -> child email+code -> auto-link) ----
    //
    // Why pairing never worked before: the parent app invented a random
    // deviceId locally and the child app invented a different one; the
    // "code" was never written to Firestore or checked against anything,
    // so the two phones never agreed on a device identity, and every
    // attempt added another "Connected" device row. Now the child's
    // stable deviceId is the single identity (device_pairs doc id =
    // deviceId, device_status doc id = deviceId), and the code is a real
    // Firestore document both sides validate.

    /** This phone's stable device id: generated once, persisted, reused. */
    suspend fun ensureStableDeviceId(): String {
        val existing = preferences.deviceId.first()
        if (!existing.isNullOrBlank()) {
            // Re-mirror for gateway instances created outside DI.
            preferences.setDeviceId(existing)
            return existing
        }
        val created = newDeviceId()
        preferences.setDeviceId(created)
        return created
    }

    /**
     * Parent side: generate a pairing code and publish
     * pairing_codes/{code}. Returns the code to show (with the parent
     * email) or a failure with a user-facing reason.
     */
    suspend fun createPairingCode(parentEmail: String): Result<PairingManager.PairingCode> {
        if (!firebase.isConfigured) {
            return Result.failure(IllegalStateException(
                "Firebase is not configured in this build, so pairing codes cannot be shared between phones."))
        }
        val ownerUid = firebase.currentUid()
            ?: return Result.failure(IllegalStateException(
                "Sign in with your parent account first, then generate a pairing code."))
        val email = pairingManager.normalizeEmail(parentEmail)
        if (email.isBlank()) {
            return Result.failure(IllegalStateException(
                "No parent email on this account. Sign in again, then generate a code."))
        }
        repeat(5) {
            val code = pairingManager.generate()
            val existing = firebase.getDocument("pairing_codes", code.code).getOrNull()
            val clash = existing != null &&
                (existing["ownerUid"] as? String) != ownerUid &&
                ((existing["expiresAtMillis"] as? Number)?.toLong() ?: 0L) >
                    System.currentTimeMillis() &&
                existing["used"] != true
            if (!clash) {
                val pushed = firebase.pushDocument(
                    "pairing_codes", code.code,
                    mapOf(
                        "code" to code.code,
                        "ownerUid" to ownerUid,
                        "parentEmail" to email,
                        "createdAtMillis" to code.createdAtMillis,
                        "expiresAtMillis" to code.expiresAtMillis,
                        "used" to false
                    )
                )
                if (pushed.isSuccess) return Result.success(code)
                return Result.failure(IllegalStateException(
                    "Could not publish the pairing code: " +
                        (pushed.exceptionOrNull()?.message ?: "unknown error") +
                        ". Check the connection and that the latest Firestore rules are published."))
            }
        }
        return Result.failure(IllegalStateException("Could not find a free pairing code. Try again."))
    }

    /**
     * Child side: parent email + code ONLY (no parent password). Signs in
     * anonymously, validates pairing_codes/{code}, then writes
     * pairing_requests/{childUid}. The parent app auto-approves; this
     * device becomes Connected when device_links/{childUid} appears
     * (see [startChildLinkListener]). Returns a waiting message.
     */
    suspend fun requestPairing(
        parentEmail: String,
        enteredCode: String,
        deviceName: String,
        model: String
    ): Result<String> {
        if (!firebase.isConfigured) {
            return Result.failure(IllegalStateException(
                "Firebase is not configured in this build, so this phone cannot connect to a parent phone."))
        }
        val code = pairingManager.normalize(enteredCode)
        if (!pairingManager.isWellFormed(code)) {
            return Result.failure(IllegalStateException(
                "Enter the 6-digit code shown on your parent's phone."))
        }
        val email = pairingManager.normalizeEmail(parentEmail)
        if (!email.contains("@")) {
            return Result.failure(IllegalStateException("Enter your parent's email address."))
        }
        val anon = firebase.signInAnonymously()
        val childUid = anon.getOrNull()?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException(
                "Could not start a secure child session: " +
                    (anon.exceptionOrNull()?.message ?: "unknown error") +
                    ". Anonymous sign-in must be enabled in the Firebase console."))
        val deviceId = ensureStableDeviceId()
        val docResult = firebase.getDocument("pairing_codes", code)
        if (docResult.isFailure) {
            return Result.failure(IllegalStateException(
                "Could not check that code: " +
                    (docResult.exceptionOrNull()?.message ?: "unknown error") +
                    ". Check the connection and that the latest Firestore rules are published."))
        }
        val doc = docResult.getOrNull()
            ?: return Result.failure(IllegalStateException(
                "That code was not found. Ask your parent to generate a new code."))
        val problem = pairingManager.validateRemoteCode(
            enteredEmail = email,
            docParentEmail = doc["parentEmail"] as? String,
            expiresAtMillis = (doc["expiresAtMillis"] as? Number)?.toLong() ?: 0L,
            used = doc["used"] == true,
            usedByDeviceId = doc["usedByDeviceId"] as? String,
            thisDeviceId = deviceId
        )
        if (problem != null) return Result.failure(IllegalStateException(problem))
        val ownerUid = doc["ownerUid"] as? String
        if (ownerUid.isNullOrBlank()) {
            return Result.failure(IllegalStateException(
                "That code is incomplete. Ask your parent to generate a new code."))
        }
        preferences.setPendingParentEmail(email)
        lastPairingRequestAtMillis = System.currentTimeMillis()
        val pushed = firebase.pushDocument(
            "pairing_requests", childUid,
            mapOf(
                "childUid" to childUid,
                "ownerUid" to ownerUid,
                "parentEmail" to email,
                "code" to code,
                "deviceId" to deviceId,
                "deviceName" to deviceName.ifBlank { model.ifBlank { "Child device" } },
                "model" to model,
                "status" to "pending",
                "createdAtMillis" to System.currentTimeMillis()
            )
        )
        if (pushed.isFailure) {
            return Result.failure(IllegalStateException(
                "Could not send the pairing request: " +
                    (pushed.exceptionOrNull()?.message ?: "unknown error")))
        }
        revokedDeviceIds -= deviceId
        folderPurgedDeviceIds -= deviceId
        _pairingLink.value = PairingLinkState(waiting = true, parentEmail = email, deviceId = deviceId)
        startChildLinkListener()
        return Result.success(
            "Request sent to $email. Keep Safenest open on both phones — " +
                "this phone connects automatically when the parent app sees it.")
    }

    /**
     * Child side: watch device_links/{ownUid}. Active link = Connected
     * (store the parent identity so every later write carries
     * ownerUid = parent uid); active=false = parent revoked this device.
     */
    fun startChildLinkListener() {
        if (!firebase.isConfigured) return
        val childUid = firebase.currentUid() ?: return
        linkRegistration?.remove()
        linkRegistration = firebase.listenDocument("device_links", childUid) { data ->
            syncScope.launch {
                if (data == null) {
                    // Link document deleted (parent removed this
                    // device): a previously connected child must show
                    // disconnected, not stay Connected forever. A
                    // merely waiting child has no link doc yet.
                    val wasConnected = _pairingLink.value.connected ||
                        !preferences.pairedOwnerUid.first().isNullOrBlank()
                    if (wasConnected) {
                        preferences.setPairedOwner(null, null)
                        preferences.setPairedParentName(null)
                        preferences.setSession(null, null)
                        _pairingLink.value = PairingLinkState(revoked = true)
                        _folderMedia.value = emptyList()
                        stopLiveSync()
                    }
                    return@launch
                }
                val active = data["active"] as? Boolean ?: false
                val ownerUid = data["ownerUid"] as? String ?: ""
                val parentEmail = data["parentEmail"] as? String ?: ""
                val deviceId = (data["deviceId"] as? String)?.takeIf { it.isNotBlank() }
                    ?: ensureStableDeviceId()
                val linkUpdatedAt = (data["updatedAtMillis"] as? Number)?.toLong() ?: 0L
                // Stale link from a previous pairing (same anonymous
                // uid reused after revoke): while a newer request is
                // waiting, an old inactive/other-parent link must not
                // flip this phone to revoked/connected prematurely.
                if (_pairingLink.value.waiting &&
                    lastPairingRequestAtMillis > 0L &&
                    linkUpdatedAt in 1 until lastPairingRequestAtMillis
                ) {
                    return@launch
                }
                if (active && ownerUid.isNotBlank()) {
                    val wasConnected = _pairingLink.value.connected &&
                        _pairingLink.value.ownerUid == ownerUid
                    preferences.setDeviceId(deviceId)
                    preferences.setPairedOwner(ownerUid, parentEmail)
                    preferences.setPairedParentName(parentEmail.ifBlank { "Parent" })
                    preferences.setSession(parentEmail.ifBlank { null }, "Parent")
                    _pairingLink.value = PairingLinkState(
                        connected = true, parentEmail = parentEmail,
                        ownerUid = ownerUid, deviceId = deviceId
                    )
                    if (!wasConnected && liveRole == "CHILD") {
                        // Owner uid just changed (anonymous -> parent):
                        // rebuild listeners against the parent account.
                        val handler = commandHandler
                        startLiveSync("CHILD", handler)
                    }
                    if (!wasConnected) {
                        // Alert once per connection, not on every snapshot —
                        // repeated "Connected" entries came from re-alerting
                        // and re-creating device rows on each pairing pass.
                        database.alertDao().insert(
                            SafetyAlert(
                                type = "SYNC", title = "Connected to parent",
                                body = "This device is now connected to " +
                                    parentEmail.ifBlank { "your parent" } + ".",
                                createdAtMillis = System.currentTimeMillis(), read = false
                            )
                        )
                    }
                } else if (!active) {
                    val wasPaired = !preferences.pairedOwnerUid.first().isNullOrBlank() ||
                        _pairingLink.value.connected || _pairingLink.value.waiting
                    if (wasPaired) {
                        preferences.setPairedOwner(null, null)
                        preferences.setPairedParentName(null)
                        preferences.setSession(null, null)
                        _pairingLink.value = PairingLinkState(
                            revoked = true, parentEmail = parentEmail, deviceId = deviceId
                        )
                        _folderMedia.value = emptyList()
                        stopLiveSync()
                    }
                }
            }
        }
    }

    fun stopChildLinkListener() {
        linkRegistration?.remove()
        linkRegistration = null
    }

    /**
     * Parent side: auto-approve a pairing request whose code is still
     * valid. Idempotent — re-delivered snapshots rewrite the same
     * device_links/{childUid} and device_pairs/{deviceId} documents, so
     * no duplicate devices can appear.
     *
     * v1.5.0 re-pair fix: approval UNHIDES the deviceId first (a
     * previously unlinked/removed or auto-hidden duplicate id stayed
     * hidden forever, so the child showed Connected while the parent
     * never saw the phone), writes device_pairs BEFORE device_links
     * (the child only shows Connected once the parent-side record
     * exists), checks both write results before marking the code used
     * / request approved (a failed write leaves the request pending
     * so the next snapshot retries instead of stranding the pair),
     * deactivates any stale link for the same deviceId under an old
     * anonymous uid, stamps a fresh pairedAt/lastSync when the device
     * was revoked/hidden/absent, and makes it the active device.
     */
    private suspend fun approvePairingRequest(childUid: String, data: Map<String, Any?>) {
        val ownerUid = firebase.currentUid() ?: return
        if (data.str("ownerUid", "") != ownerUid) return
        val deviceId = data.str("deviceId", "")
        if (deviceId.isBlank() || childUid.isBlank()) return
        if (data.str("status", "") == "approved") {
            reconcileApprovedPairing(childUid, data, ownerUid)
            return
        }
        if (data.str("status", "") != "pending") return
        val code = data.str("code", "")
        if (code.isBlank()) return
        val codeDoc = firebase.getDocument("pairing_codes", code).getOrNull() ?: return
        val problem = pairingManager.validateRemoteCode(
            enteredEmail = data.str("parentEmail", ""),
            docParentEmail = codeDoc["parentEmail"] as? String,
            expiresAtMillis = (codeDoc["expiresAtMillis"] as? Number)?.toLong() ?: 0L,
            used = codeDoc["used"] == true,
            usedByDeviceId = codeDoc["usedByDeviceId"] as? String,
            thisDeviceId = deviceId
        )
        if (problem != null || (codeDoc["ownerUid"] as? String) != ownerUid) return
        val parentEmail = data.str("parentEmail", firebase.currentEmail() ?: "")
        val now = System.currentTimeMillis()
        val existing = database.pairedDeviceDao().find(deviceId)
        val wasHidden = deviceId in preferences.hiddenDeviceIds.first()
        val freshPairing = existing == null || existing.revoked || wasHidden
        val pairedAt = if (freshPairing) now else existing.pairedAtMillis
        // Unhide BEFORE any listener can skip this deviceId again.
        runCatching { preferences.removeHiddenDeviceIds(setOf(deviceId)) }
        revokedDeviceIds -= deviceId
        folderPurgedDeviceIds -= deviceId
        // Stale link under an old anonymous uid (child disconnected,
        // signed out, reconnected as a new uid): deactivate it so only
        // one live link exists per physical device.
        val previousPair = firebase.getDocument("device_pairs", deviceId).getOrNull()
        val previousChildUid = previousPair?.get("childUid") as? String
        if (!previousChildUid.isNullOrBlank() && previousChildUid != childUid &&
            previousPair?.get("ownerUid") == ownerUid
        ) {
            firebase.updateDocument(
                "device_links", previousChildUid,
                mapOf("active" to false, "updatedAtMillis" to now)
            )
            firebase.deleteDocument("pairing_requests", previousChildUid)
        }
        val pairWritten = firebase.pushDocument(
            "device_pairs", deviceId,
            mapOf(
                "ownerUid" to ownerUid,
                "deviceId" to deviceId,
                "childUid" to childUid,
                "name" to data.str("deviceName", "Child device"),
                "deviceName" to data.str("deviceName", "Child device"),
                "model" to data.str("model", ""),
                "paired" to true,
                "revoked" to false,
                "pairedAt" to pairedAt,
                "pairedAtMillis" to pairedAt,
                "updatedAtMillis" to now
            )
        )
        if (pairWritten.isFailure) return // stays pending; snapshot retries
        val linkWritten = firebase.pushDocument(
            "device_links", childUid,
            mapOf(
                "ownerUid" to ownerUid,
                "childUid" to childUid,
                "deviceId" to deviceId,
                "parentEmail" to parentEmail,
                "active" to true,
                "updatedAtMillis" to now
            )
        )
        if (linkWritten.isFailure) return // stays pending; snapshot retries
        firebase.updateDocument(
            "pairing_codes", code,
            mapOf(
                "used" to true,
                "usedByDeviceId" to deviceId,
                "usedByChildUid" to childUid,
                "usedAtMillis" to now
            )
        )
        firebase.updateDocument(
            "pairing_requests", childUid,
            mapOf("status" to "approved", "approvedAtMillis" to now)
        )
        childUidByDeviceId[deviceId] = childUid
        database.pairedDeviceDao().upsert(
            PairedDevice(
                deviceId = deviceId,
                deviceName = data.str("deviceName", existing?.deviceName ?: "Child device"),
                model = data.str("model", existing?.model ?: ""),
                androidVersion = existing?.androidVersion ?: "",
                ownerParentId = parentEmail,
                paired = true,
                revoked = false,
                batteryPercent = existing?.batteryPercent ?: 0,
                networkType = existing?.networkType ?: "",
                lastSyncMillis = now,
                pairedAtMillis = pairedAt
            )
        )
        // The phone that just paired is the one the parent is looking at.
        runCatching { preferences.setActiveDeviceId(deviceId) }
        if (freshPairing) {
            addAlert(
                "SYNC", "Device connected",
                data.str("deviceName", "Child device") + " is now connected to Safenest Parent."
            )
        }
    }

    /**
     * An already-approved request whose device is missing/hidden on
     * this parent phone (approved before the v1.5.0 unhide fix, or
     * Room was cleared): if the cloud link is still active and the
     * pair is not revoked, restore visibility once per session.
     * Revoked/removed devices have their request marked revoked or
     * deleted by [revokeDeviceAndLink]/[cloudRemoveDevice], and a
     * revoked pair / inactive link is never resurrected here.
     */
    private suspend fun reconcileApprovedPairing(
        childUid: String,
        data: Map<String, Any?>,
        ownerUid: String
    ) {
        val deviceId = data.str("deviceId", "")
        if (deviceId.isBlank()) return
        val key = "$childUid|$deviceId|${data.long("approvedAtMillis")}"
        if (!reconciledPairingKeys.add(key)) return
        val link = firebase.getDocument("device_links", childUid).getOrNull()
        if (link == null || link["ownerUid"] != ownerUid ||
            link["active"] != true || link["deviceId"] != deviceId
        ) return
        val pair = firebase.getDocument("device_pairs", deviceId).getOrNull()
        if (pair != null && (pair["ownerUid"] != ownerUid ||
                pair["revoked"] == true || pair["paired"] == false)
        ) return
        val now = System.currentTimeMillis()
        val existing = database.pairedDeviceDao().find(deviceId)
        val wasHidden = deviceId in preferences.hiddenDeviceIds.first()
        if (existing != null && !existing.revoked && !wasHidden) {
            childUidByDeviceId[deviceId] = childUid
            return // already visible; nothing to repair
        }
        runCatching { preferences.removeHiddenDeviceIds(setOf(deviceId)) }
        revokedDeviceIds -= deviceId
        folderPurgedDeviceIds -= deviceId
        childUidByDeviceId[deviceId] = childUid
        if (pair == null) {
            // Link active but pair record missing (interrupted older
            // approval): recreate it so parent listeners agree.
            firebase.pushDocument(
                "device_pairs", deviceId,
                mapOf(
                    "ownerUid" to ownerUid,
                    "deviceId" to deviceId,
                    "childUid" to childUid,
                    "name" to data.str("deviceName", "Child device"),
                    "deviceName" to data.str("deviceName", "Child device"),
                    "model" to data.str("model", ""),
                    "paired" to true,
                    "revoked" to false,
                    "pairedAt" to now,
                    "pairedAtMillis" to now,
                    "updatedAtMillis" to now
                )
            )
        }
        database.pairedDeviceDao().upsert(
            PairedDevice(
                deviceId = deviceId,
                deviceName = data.str(
                    "deviceName",
                    pair?.str("deviceName", existing?.deviceName ?: "Child device")
                        ?: existing?.deviceName ?: "Child device"
                ),
                model = data.str("model", existing?.model ?: ""),
                androidVersion = existing?.androidVersion ?: "",
                ownerParentId = data.str("parentEmail", existing?.ownerParentId ?: ""),
                paired = true,
                revoked = false,
                batteryPercent = existing?.batteryPercent ?: 0,
                networkType = existing?.networkType ?: "",
                lastSyncMillis = maxOf(existing?.lastSyncMillis ?: 0L, now),
                pairedAtMillis = now
            )
        )
        if (preferences.activeDeviceId.first().isNullOrBlank()) {
            runCatching { preferences.setActiveDeviceId(deviceId) }
        }
    }

    /**
     * Child side disconnect (parent disconnect code already validated
     * by the caller): tells the cloud BEFORE signing out — Folder
     * media for this device is deleted while the link still grants
     * access, the pairing request is deleted, and device_pairs /
     * device_links are marked revoked/inactive (Firestore rules allow
     * a linked child to revoke only itself; with older rules these
     * two writes fail best-effort and the parent-side reconcile still
     * cannot resurrect the device once it re-pairs). Local pairing
     * state is cleared and live sync stops. The caller must invoke
     * this BEFORE firebase.signOut().
     */
    suspend fun disconnectChildDevice(): String {
        val deviceId = ensureStableDeviceId()
        val childUid = firebase.currentUid()
        runCatching { deleteFolderMediaForDevice(deviceId) }
        if (firebase.isConfigured && !childUid.isNullOrBlank()) {
            // Order matters: pair/status first (rules check the still
            // active link), link deactivation last.
            firebase.updateDocument(
                "device_pairs", deviceId,
                mapOf(
                    "revoked" to true, "paired" to false,
                    "revokedAtMillis" to System.currentTimeMillis(),
                    "ownerUid" to (firebase.currentOwnerUid() ?: "")
                )
            )
            firebase.deleteDocument("device_status", deviceId)
            firebase.deleteDocument("pairing_requests", childUid)
            firebase.updateDocument(
                "device_links", childUid,
                mapOf(
                    "active" to false,
                    "updatedAtMillis" to System.currentTimeMillis(),
                    "ownerUid" to (firebase.currentOwnerUid() ?: "")
                )
            )
        }
        stopChildLinkListener()
        stopLiveSync()
        // Folder/Gallery/Apps cloud docs were just deleted above; the
        // synced-apps hash mark must not suppress republishing them
        // after a later re-pair.
        runCatching { preferences.setSyncedAppsMark("", 0L) }
        preferences.setPairedOwner(null, null)
        preferences.setPairedParentName(null)
        preferences.setSession(null, null)
        _pairingLink.value = PairingLinkState(revoked = true, deviceId = deviceId)
        _folderMedia.value = emptyList()
        return "Disconnected. This device and its Folder media were removed from the parent."
    }

    /**
     * Parent side: revoke/unlink a device everywhere — Folder media
     * deleted first (media only while connected), local row revoked,
     * pairing request marked revoked (so reconcile can never
     * resurrect it), device_pairs revoked and device_links
     * active=false, which the child sees as disconnected. Legacy
     * devices without a known child uid are looked up in device_pairs
     * first. The active-device selection is cleared if it pointed at
     * this device.
     */
    suspend fun revokeDeviceAndLink(deviceId: String) {
        runCatching { deleteFolderMediaForDevice(deviceId) }
        runCatching { database.pairedDeviceDao().revoke(deviceId) }
        if (preferences.activeDeviceId.first() == deviceId) {
            runCatching { preferences.setActiveDeviceId(null) }
        }
        if (!firebase.isConfigured) return
        val uid = firebase.currentUid() ?: return
        // Only touch docs this parent owns; legacy missing/foreign
        // ownerUid docs are denied by rules and skipped silently.
        var childUid = childUidByDeviceId[deviceId]
        val pair = firebase.getDocument("device_pairs", deviceId).getOrNull()
        if (pair != null && pair["ownerUid"] != uid) return
        if (childUid.isNullOrBlank()) childUid = pair?.get("childUid") as? String
        val now = System.currentTimeMillis()
        if (!childUid.isNullOrBlank()) {
            val request = firebase.getDocument("pairing_requests", childUid)
                .getOrNull()
            if (request != null && request["ownerUid"] == uid) {
                firebase.updateDocument(
                    "pairing_requests", childUid,
                    mapOf("status" to "revoked", "revokedAtMillis" to now)
                )
            }
            val link = firebase.getDocument("device_links", childUid).getOrNull()
            if (link != null && link["ownerUid"] == uid) {
                val r = firebase.updateDocument(
                    "device_links", childUid,
                    mapOf("active" to false, "updatedAtMillis" to now)
                )
                if (r.isFailure) queueCloudDelete("device_links", childUid)
            }
        }
        if (pair != null) {
            val r = firebase.updateDocument(
                "device_pairs", deviceId,
                mapOf("revoked" to true, "paired" to false, "revokedAtMillis" to now)
            )
            if (r.isFailure) queueCloudDelete("device_pairs", deviceId)
        }
    }

    // ---- Parent-only child settings + disconnect code ----
    // One synced doc: safety_rules/remote_config (type=remote_config).
    // Parent writes it; the child applies it to preferences and can only
    // change those settings locally by entering the parent PIN, which is
    // the disconnect code (stored here only as PBKDF2 hash + salt).

    /** Parent side: merge [values] into the synced remote_config doc. */
    suspend fun saveRemoteConfig(values: Map<String, Boolean>): Result<Unit> {
        if (preferences.appMode.first() == "CHILD") {
            return Result.failure(IllegalStateException(
                "Child settings are controlled from the parent phone."))
        }
        val merged = _remoteConfig.value + values.filterKeys { it in REMOTE_CONFIG_KEYS }
        _remoteConfig.value = merged
        return pushRemoteConfigDoc(merged)
    }

    /**
     * Parent side: generate the 6-digit disconnect / settings PIN code.
     * Only its hash is synced to the child; the plain code is returned
     * once for the parent to note/share in person.
     */
    suspend fun generateDisconnectCode(): Result<PairingManager.PairingCode> {
        if (preferences.appMode.first() == "CHILD") {
            return Result.failure(IllegalStateException(
                "The disconnect code is generated on the parent phone."))
        }
        val code = pairingManager.generateDisconnectCode()
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hash(code.code, salt)
        preferences.setDisconnectCode(hash, salt, code.expiresAtMillis)
        _disconnectCodeExpiry.value = code.expiresAtMillis
        val pushed = pushRemoteConfigDoc(
            _remoteConfig.value,
            disconnectHash = hash, disconnectSalt = salt,
            disconnectExpiry = code.expiresAtMillis
        )
        return if (pushed.isSuccess) {
            Result.success(code)
        } else {
            Result.failure(IllegalStateException(
                "Code created on this phone but could not sync to the child device: " +
                    (pushed.exceptionOrNull()?.message ?: "unknown error") +
                    ". It will work once sync succeeds; generate a new one if unsure."))
        }
    }

    /**
     * Parent side: auto-delete retention (7/30/90 days, -1 = never).
     * Stored locally and synced in remote_config so the child phone
     * cleans up the same data. Messages are never auto-deleted.
     */
    suspend fun saveRetentionDays(days: Int): Result<Unit> {
        if (preferences.appMode.first() == "CHILD") {
            return Result.failure(IllegalStateException(
                "Retention is set from the parent phone."))
        }
        preferences.setDataRetentionDays(days)
        return pushRemoteConfigDoc(_remoteConfig.value, retentionDays = days)
    }

    private suspend fun pushRemoteConfigDoc(
        values: Map<String, Boolean>,
        disconnectHash: String? = null,
        disconnectSalt: String? = null,
        disconnectExpiry: Long? = null,
        retentionDays: Int? = null
    ): Result<Unit> {
        val hash = disconnectHash ?: preferences.disconnectCodeHash.first()
        val salt = disconnectSalt ?: preferences.disconnectCodeSalt.first()
        val expiry = disconnectExpiry ?: preferences.disconnectCodeExpiry.first()
        val encoded = values.entries.sortedBy { it.key }
            .joinToString("\n") { it.key + "=" + if (it.value) "1" else "0" }
        val data = mutableMapOf<String, Any>(
            "ruleKey" to REMOTE_CONFIG_KEY,
            "type" to "remote_config",
            "title" to "Parent-controlled child settings",
            "description" to "Set by the parent; applied on the child device",
            "enabled" to true,
            "value" to encoded,
            "toggles" to values,
            "updatedAtMillis" to System.currentTimeMillis(),
            "ownerUid" to (firebase.currentOwnerUid() ?: "")
        )
        if (!hash.isNullOrBlank()) data["disconnectCodeHash"] = hash
        if (!salt.isNullOrBlank()) data["disconnectCodeSalt"] = salt
        if (expiry > 0L) data["disconnectCodeExpiryMillis"] = expiry
        // Always carry retention so saving toggles/a code never wipes it.
        data["retentionDays"] =
            (retentionDays ?: preferences.dataRetentionDays.first()).toLong()
        val pushed = firebase.pushDocument("safety_rules", REMOTE_CONFIG_KEY, data)
        if (pushed.isFailure) queueSync("SAFETY_RULE", REMOTE_CONFIG_KEY)
        return pushed.map { }
    }

    /**
     * Child side check for disconnect / switch-mode / locked settings.
     * No synced code (or an expired one) means no disconnect — the parent
     * generates a code on the parent phone first.
     */
    suspend fun validateDisconnectCode(input: String): Boolean {
        val hash = preferences.disconnectCodeHash.first() ?: return false
        val salt = preferences.disconnectCodeSalt.first() ?: return false
        val expiry = preferences.disconnectCodeExpiry.first()
        if (expiry > 0L && expiry <= System.currentTimeMillis()) return false
        val normalized = pairingManager.normalize(input)
        if (normalized.length != 6) return false
        return PasswordHasher.verify(normalized, salt, hash)
    }

    suspend fun hasDisconnectCode(): Boolean =
        !preferences.disconnectCodeHash.first().isNullOrBlank()

    /** Applies a received remote_config doc (child) / records it (parent). */
    private suspend fun applyRemoteConfig(data: Map<String, Any?>) {
        val toggles = (data["toggles"] as? Map<*, *>)?.entries?.associate {
            it.key.toString() to (it.value as? Boolean ?: false)
        }?.filterKeys { it in REMOTE_CONFIG_KEYS } ?: emptyMap()
        if (toggles.isNotEmpty()) _remoteConfig.value = toggles
        val hash = data["disconnectCodeHash"] as? String
        val salt = data["disconnectCodeSalt"] as? String
        val expiry = (data["disconnectCodeExpiryMillis"] as? Number)?.toLong() ?: 0L
        if (!hash.isNullOrBlank() && !salt.isNullOrBlank()) {
            preferences.setDisconnectCode(hash, salt, expiry)
            _disconnectCodeExpiry.value = expiry
        }
        (data["retentionDays"] as? Number)?.toInt()?.let { days ->
            if (days == -1 || days in 1..365) {
                preferences.setDataRetentionDays(days)
            }
        }
        if (preferences.appMode.first() != "CHILD") return
        // Child: parent values win. Only keys present in the doc are
        // applied, so upgrades keep previous defaults until the parent
        // first saves a config.
        toggles["remotePaused"]?.let { preferences.setRemotePaused(it) }
        toggles["autoScreenshot"]?.let { preferences.setAutoScreenshot(it) }
        toggles["autoPhotoVideo"]?.let { preferences.setAutoPhotoVideo(it) }
        toggles["gallerySharing"]?.let { preferences.setGallerySharing(it) }
        toggles["flashlightControl"]?.let { preferences.setFlashlightControl(it) }
        toggles["openAppControl"]?.let { preferences.setOpenAppControl(it) }
        toggles["screenShareAuto"]?.let { preferences.setScreenShareAuto(it) }
        toggles["callAutoAnswer"]?.let { preferences.setCallAutoAnswer(it) }
        toggles["backgroundConnection"]?.let { preferences.setBackgroundConnection(it) }
        toggles["filterVpnEnabled"]?.let { preferences.setFilterVpnEnabled(it) }
        toggles["locationSharing"]?.let { preferences.setLocationSharingEnabled(it) }
        toggles["locationHistory"]?.let { preferences.setLocationHistoryEnabled(it) }
    }


    // ---- Live receive (Firestore snapshot listeners -> Room) ----

    /**
     * Starts live listeners for messages, commands, alerts, locations,
     * device status, gallery index, synced apps, screen-share frames,
     * call signals and safety rules/config. Documents belong to the
     * parent account (ownerUid); a paired child device is signed in
     * anonymously and linked to that account, so its listeners query the
     * parent uid (see FirebaseGateway.currentOwnerUid). [onRemoteCommand]
     * fires on the CHILD for each new Pending command addressed to this
     * device (once per process); execution/consent is the child app's
     * job. Safe to call repeatedly; no-op when signed out.
     */
    fun startLiveSync(role: String, onRemoteCommand: ((RemoteCommand) -> Unit)? = null) {
        if (!firebase.isConfigured || firebase.currentUid() == null) return
        val ownerUid = firebase.currentOwnerUid()
        // Already listening for this role+owner (e.g. foreground service
        // + UI): just swap the command handler, keep the single listener
        // set so commands are never executed twice. If the owner changed
        // (child just linked to a parent), listeners must be rebuilt —
        // the old ones query the child's anonymous uid and see nothing.
        if (_liveSyncActive.value && liveRole == role && liveOwnerUid == ownerUid) {
            commandHandler = onRemoteCommand
            if (role == "CHILD") startChildLinkListener()
            return
        }
        stopLiveSync()
        liveRole = role
        liveOwnerUid = ownerUid
        syncScope.launch { runCatching { expireStalePendingCommands() } }
        if (role == "CHILD") startChildLinkListener()
        commandHandler = onRemoteCommand
        val regs = mutableListOf<ListenerRegistration>()
        // Battery (v1.4.2): collections only the PARENT reads are not
        // listened to on the child phone. Before this the child kept
        // live listeners on ~10 whole collections — including
        // gallery_items (base64 thumbnails), sharing_sessions (base64
        // screen frames) and its own device_status echo — so every
        // change anywhere re-delivered every document to the child and
        // woke the radio/CPU around the clock. The child keeps only
        // what it acts on: commands (instant), calls, messages,
        // notifications and safety_rules. Local Room copies of gallery/
        // synced-apps are written by the publish functions themselves.
        fun listenParentOnly(
            collection: String,
            onDocs: (List<Pair<String, Map<String, Any?>>>) -> Unit
        ): ListenerRegistration? {
            if (role != "PARENT") return null
            return firebase.listenOwned(collection, onDocs)
        }

        if (role == "PARENT") {
            // Auto-approve pairing requests addressed to this parent.
            firebase.listenWhere("pairing_requests", "ownerUid", ownerUid ?: "") { docs ->
                syncScope.launch {
                    docs.forEach { (childUid, data) -> approvePairingRequest(childUid, data) }
                }
            }?.let { regs += it }
            // Restore/refresh the device list from device_pairs (doc id =
            // stable deviceId, so this can never create duplicates).
            firebase.listenOwned("device_pairs") { docs ->
                syncScope.launch {
                    val hiddenIds = preferences.hiddenDeviceIds.first()
                    docs.forEach { (deviceId, data) ->
                        val childUid = data.str("childUid", "")
                        if (childUid.isNotBlank()) childUidByDeviceId[deviceId] = childUid
                        val existing = database.pairedDeviceDao().find(deviceId)
                        val revoked = data["revoked"] as? Boolean ?: (existing?.revoked ?: false)
                        if (revoked) {
                            // Child disconnected / parent revoked on
                            // another phone: Folder media goes too,
                            // and the active selection must not keep
                            // pointing at a dead device.
                            revokedDeviceIds += deviceId
                            _folderMedia.value = _folderMedia.value
                                .filter { it.deviceId != deviceId }
                            if (preferences.activeDeviceId.first() == deviceId) {
                                preferences.setActiveDeviceId(null)
                            }
                            if (folderPurgedDeviceIds.add(deviceId)) {
                                deleteFolderMediaForDevice(deviceId)
                            }
                        } else {
                            revokedDeviceIds -= deviceId
                        }
                        if (deviceId in hiddenIds) return@forEach
                        database.pairedDeviceDao().upsert(
                            PairedDevice(
                                deviceId = deviceId,
                                deviceName = data.str(
                                    "deviceName",
                                    data.str("name", existing?.deviceName ?: "Child device")
                                ),
                                model = data.str("model", existing?.model ?: ""),
                                androidVersion = existing?.androidVersion ?: "",
                                ownerParentId = existing?.ownerParentId ?: "",
                                paired = !revoked && data["paired"] != false,
                                revoked = revoked,
                                batteryPercent = existing?.batteryPercent ?: 0,
                                networkType = existing?.networkType ?: "",
                                lastSyncMillis = existing?.lastSyncMillis ?: 0L,
                                pairedAtMillis = data.long("pairedAtMillis")
                                    .takeIf { it > 0L }
                                    ?: data.long("pairedAt").takeIf { it > 0L }
                                    ?: existing?.pairedAtMillis
                                    ?: System.currentTimeMillis()
                            )
                        )
                    }
                    // Authoritative paired set (this snapshot, minus
                    // locally hidden duplicates, union locally visible
                    // paired devices for legacy pairs with no cloud
                    // doc): Folder/Gallery/Apps data of every other
                    // device is legacy/orphan and is purged. With no
                    // paired device this empties all three completely;
                    // a paired-but-offline device stays in the set, so
                    // its data is never purged for being offline.
                    val cloudPaired = docs.filter { (deviceId, data) ->
                        deviceId !in hiddenIds &&
                            data["revoked"] != true && data["paired"] != false
                    }.map { it.first }.toSet()
                    cloudPairedDeviceIds = cloudPaired
                    purgeOrphanDeviceData(
                        cloudPaired + localVisiblePairedDeviceIds(),
                        authoritativeCloud = true
                    )
                }
            }?.let { regs += it }
        }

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
                val ownDeviceId = if (role == "CHILD") ensureStableDeviceId() else ""
                val deletedCommandIds = preferences.deletedCommandIds.first()
                docs.forEach { (remoteId, data) ->
                    // History the parent deleted/expired never comes back.
                    if (remoteId in deletedCommandIds) return@forEach
                    // A child only ever sees/executes commands addressed
                    // to its own stable deviceId (siblings share ownerUid).
                    if (role == "CHILD") {
                        val target = data.str("deviceId", "")
                        if (target.isNotBlank() && target != ownDeviceId) {
                            return@forEach
                        }
                    }
                    val incoming = RemoteCommand(
                        deviceId = data.str("deviceId", ""),
                        type = data.str("type", ""),
                        payload = data.str("payload", ""),
                        status = data.str("status", "Pending"),
                        createdAtMillis = data.long("createdAtMillis"),
                        updatedAtMillis = data.long("updatedAtMillis"),
                        remoteId = remoteId,
                        resultUrl = data.str("resultUrl", "")
                            .ifBlank { data.str("resultRef", "") },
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
                    if (role == "PARENT" &&
                        isStalePending(incoming, System.currentTimeMillis())
                    ) {
                        expireStalePendingCommands()
                    }
                    if (role == "CHILD" && incoming.type.isNotBlank()) {
                        // Un-acked Pending older than 10s is dead: fail
                        // it visibly instead of executing/approving a
                        // request the parent already expired.
                        if (incoming.status == "Pending" &&
                            isStalePending(incoming, System.currentTimeMillis()) &&
                            handledCommandIds.add(remoteId)
                        ) {
                            reportCommandResult(
                                remoteId, "Failed",
                                resultText = "Expired: not acknowledged or " +
                                    "approved within 10 seconds. Please send it again."
                            )
                            return@forEach
                        }
                        // UI/consent commands (camera, screenshot, share,
                        // call) must not fire long after they were sent:
                        // a stale request is failed visibly instead of
                        // opening the camera hours later.
                        val needsUi = incoming.type in setOf(
                            "SCREENSHOT_REQUEST", "PHOTO_REQUEST", "VIDEO_REQUEST",
                            "SCREEN_SHARE_REQUEST", "SCREEN_SHARE",
                            "CALL_REQUEST", "CALL", "DIAL_REQUEST"
                        )
                        val ageMillis = System.currentTimeMillis() - incoming.createdAtMillis
                        val stale = needsUi && incoming.createdAtMillis > 0 &&
                            ageMillis > MEDIA_COMMAND_MAX_AGE_MILLIS
                        when {
                            stale && (incoming.status == "Pending" ||
                                incoming.status == "Processing") &&
                                handledCommandIds.add(remoteId) -> {
                                reportCommandResult(
                                    remoteId, "Failed",
                                    resultText = "Request expired on the child device " +
                                        "(not completed within 30 minutes). " +
                                        "Please send it again."
                                )
                            }
                            // Pending: normal dispatch. Processing that this
                            // process has not handled: the previous process
                            // died mid-capture, so recover it once instead
                            // of leaving the parent on Processing forever.
                            // (Our own Processing echoes are already in
                            // handledCommandIds, so they never re-fire.)
                            (incoming.status == "Pending" ||
                                (incoming.status == "Processing" && needsUi)) &&
                                handledCommandIds.add(remoteId) -> {
                                commandHandler?.invoke(incoming)
                            }
                        }
                    }
                }
            }
        }?.let { regs += it }

        firebase.listenOwned("notifications") { docs ->
            syncScope.launch {
                val readIds = preferences.readAlertIds.first()
                val deletedIds = preferences.deletedAlertIds.first()
                docs.forEach { (remoteId, data) ->
                    if (remoteId in deletedIds) return@forEach
                    val cloudRead = data["isRead"] == true || remoteId in readIds
                    if (database.alertDao().countByRemoteId(remoteId) == 0) {
                        database.alertDao().insert(
                            SafetyAlert(
                                type = data.str("type", "SAFETY"),
                                title = data.str("title", "Safenest alert"),
                                body = data.str("body", ""),
                                createdAtMillis = data.long("createdAtMillis"),
                                read = cloudRead,
                                remoteId = remoteId
                            )
                        )
                    } else if (cloudRead) {
                        database.alertDao().markReadByRemoteId(remoteId)
                    }
                }
            }
        }?.let { regs += it }

        listenParentOnly("location_shares") { docs ->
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

        listenParentOnly("device_status") { docs ->
            syncScope.launch {
                docs.forEach { (remoteId, data) ->
                    (data["toggles"] as? Map<*, *>)?.let { raw ->
                        _remoteToggles.value = raw.entries.associate {
                            it.key.toString() to (it.value as? Boolean ?: false)
                        }
                    }
                    (data["checklist"] as? Map<*, *>)?.let { raw ->
                        val checklistDeviceId = data.str("deviceId", remoteId)
                        if (checklistDeviceId.isNotBlank()) {
                            _deviceChecklists.value = _deviceChecklists.value +
                                (checklistDeviceId to DeviceChecklist(
                                    deviceId = checklistDeviceId,
                                    items = raw.entries.associate {
                                        it.key.toString() to
                                            (it.value as? Boolean ?: false)
                                    },
                                    updatedAtMillis =
                                        data.long("checklistUpdatedAtMillis")
                                ))
                        }
                    }
                    val deviceId = data.str("deviceId", remoteId)
                    if (deviceId.isNotBlank() &&
                        (data.containsKey("childProfileName") ||
                            data.containsKey("childProfilePhotoBase64"))
                    ) {
                        preferences.setSyncedChildProfile(
                            deviceId,
                            data.str("childProfileName", ""),
                            data.str("childProfilePhotoBase64", "")
                        )
                    }
                    if (deviceId.isNotBlank() &&
                        deviceId !in preferences.hiddenDeviceIds.first()
                    ) {
                        val existing = database.pairedDeviceDao().find(deviceId)
                        database.pairedDeviceDao().upsert(
                            PairedDevice(
                                deviceId = deviceId,
                                deviceName = data.str("deviceName", existing?.deviceName ?: "Child device"),
                                model = data.str("model", existing?.model ?: ""),
                                androidVersion = data.str("androidVersion", existing?.androidVersion ?: ""),
                                ownerParentId = existing?.ownerParentId ?: "",
                                paired = !(existing?.revoked ?: false),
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

        listenParentOnly("gallery_items") { docs ->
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

        listenParentOnly("synced_apps") { docs ->
            syncScope.launch {
                if (docs.isNotEmpty()) {
                    database.syncedAppDao().upsertAll(docs.map { (_, data) ->
                        SyncedApp(
                            packageName = data.str("packageName", ""),
                            label = data.str("label", ""),
                            deviceId = data.str("deviceId", ""),
                            updatedAtMillis = data.long("updatedAtMillis"),
                            iconBase64 = data.str("iconBase64", "")
                        )
                    }.filter { it.packageName.isNotBlank() })
                }
            }
        }?.let { regs += it }

        listenParentOnly("sharing_sessions") { docs ->
            val latest = docs.maxByOrNull {
                maxOf(it.second.long("updatedAtMillis"), it.second.long("audioUpdatedAtMillis"))
            }
            _sharingFrame.value = latest?.let { (_, data) ->
                SharingFrame(
                    frameUrl = data.str("frameUrl", ""),
                    frameBase64 = data.str("frameBase64", ""),
                    active = data["active"] as? Boolean ?: false,
                    deviceId = data.str("deviceId", ""),
                    updatedAtMillis = data.long("updatedAtMillis"),
                    audioBase64 = data.str("audioBase64", ""),
                    audioSeq = data.long("audioSeq"),
                    audioSampleRate = data.long("audioSampleRate").toInt()
                        .takeIf { it > 0 } ?: 16000,
                    audioChannels = data.long("audioChannels").toInt()
                        .takeIf { it > 0 } ?: 1,
                    audioEncoding = data.str("audioEncoding", ""),
                    audioMode = data.str("audioMode", ""),
                    audioError = data.str("audioError", ""),
                    audioUpdatedAtMillis = data.long("audioUpdatedAtMillis")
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
                    if (ruleKey == REMOTE_CONFIG_KEY) {
                        applyRemoteConfig(data)
                    }
                    if (ruleKey.startsWith(PARENT_PROFILE_PREFIX)) {
                        // Parent name/photo for the child phone. Never
                        // stored as a safety rule.
                        if (role == "CHILD") {
                            val profileName = data.str("profileName", "")
                            if (profileName.isNotBlank()) {
                                preferences.setPairedParentName(profileName)
                            }
                            preferences.setSyncedParentPhoto(
                                data.str("profilePhotoBase64", "")
                                    .takeIf { it.isNotBlank() }
                            )
                        }
                        return@forEach
                    }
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
        if (role == "PARENT") startFolderListener()
    }

    /**
     * Parent Folder listener: all completed file_transfers owned by the
     * signed-in parent (screenshots/photos/videos/voice/gallery arrive
     * here automatically, whoever uploaded them). Incomplete transfers
     * (complete != true, e.g. a failed attempt before retry) are hidden.
     */
    private fun startFolderListener() {
        folderRegistration?.let { try { it.remove() } catch (e: Exception) { } }
        folderRegistration = null
        _folderLoading.value = true
        _folderError.value = null
        folderRegistration = firebase.listenFileTransfers(
            onDocs = { docs ->
                _folderLoading.value = false
                _folderError.value = null
                _folderMedia.value = docs.mapNotNull { (fileId, data) ->
                    if (data["complete"] as? Boolean != true) return@mapNotNull null
                    val path = data.str("path", "")
                    val mime = data.str("mime", "application/octet-stream")
                    FolderMediaItem(
                        fileId = fileId,
                        reference = "firestore://file_transfers/$fileId",
                        name = data.str("name", path.substringAfterLast('/'))
                            .ifBlank { "file-$fileId" },
                        kind = data.str("kind", "").ifBlank {
                            inferFolderKind(path, mime)
                        },
                        mimeType = mime,
                        sizeBytes = data.long("size"),
                        createdAtMillis = data.long("createdAtMillis")
                            .takeIf { it > 0 } ?: data.long("createdAt"),
                        deviceId = data.str("deviceId", ""),
                        commandRemoteId = data.str("commandId", "")
                    )
                }.filter { it.deviceId !in revokedDeviceIds }
                    .sortedByDescending { it.createdAtMillis }
            },
            onError = { message ->
                _folderLoading.value = false
                _folderError.value = message
            }
        )
        if (folderRegistration == null && _folderError.value == null) {
            _folderLoading.value = false
            _folderError.value =
                "Folder could not start. Sign in with the parent account and retry."
        }
    }

    /** Re-subscribes the Folder listener (Folder error/empty retry). */
    fun refreshFolderMedia() {
        if (!firebase.isConfigured) {
            _folderLoading.value = false
            _folderError.value = "Firebase is not configured on this build."
            return
        }
        if (firebase.currentUid() == null) {
            _folderLoading.value = false
            _folderError.value =
                "Not signed in. Sign in with the parent account to see the Folder."
            return
        }
        startFolderListener()
    }

    private fun inferFolderKind(path: String, mimeType: String): String = when {
        path.startsWith("screenshots/") -> "screenshot"
        path.startsWith("voice/") || mimeType.startsWith("audio/") -> "voice"
        path.startsWith("gallery/") -> "gallery"
        mimeType.startsWith("video/") -> "video"
        mimeType.startsWith("image/") -> "photo"
        else -> "file"
    }

    fun stopLiveSync() {
        registrations.forEach { try { it.remove() } catch (e: Exception) { } }
        registrations = emptyList()
        folderRegistration?.let { try { it.remove() } catch (e: Exception) { } }
        folderRegistration = null
        liveRole = null
        liveOwnerUid = null
        commandHandler = null
        _liveSyncActive.value = false
    }

    // ---- Profiles (name + small base64 photo) ----
    // Parent profile rides an owner-scoped safety_rules doc (parent
    // writes, linked child reads — existing rules, no new collection).
    // Child profile rides its own device_status doc (child writes,
    // parent reads). Photos are 256px JPEG base64, well under doc limits.

    /** Parent edits own name/photo: local first, then sync to child. */
    suspend fun saveParentProfile(name: String, photoBase64: String?): Result<Unit> {
        val cleanName = name.trim().take(60)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalStateException("Name cannot be empty."))
        }
        val email = preferences.sessionEmail.first()
        preferences.setSession(email, cleanName)
        preferences.setParentProfilePhoto(photoBase64)
        return publishParentProfile()
    }

    /** Pushes the saved parent profile to the linked child phone. */
    suspend fun publishParentProfile(): Result<Unit> {
        val ownerUid = firebase.currentOwnerUid()
        if (!firebase.isConfigured || ownerUid.isNullOrBlank() ||
            firebase.currentEmail().isNullOrBlank()
        ) {
            return Result.success(Unit) // saved locally; syncs after sign-in
        }
        val name = preferences.sessionName.first()?.trim().orEmpty()
        if (name.isBlank()) return Result.success(Unit)
        val docId = PARENT_PROFILE_PREFIX + ownerUid
        return firebase.pushDocument(
            "safety_rules", docId,
            mapOf(
                "ruleKey" to docId,
                "type" to "parent_profile",
                "title" to "Parent profile",
                "description" to "",
                "enabled" to true,
                "value" to name,
                "profileName" to name,
                "profilePhotoBase64" to (preferences.parentProfilePhoto.first() ?: ""),
                "updatedAtMillis" to System.currentTimeMillis(),
                "ownerUid" to ownerUid
            )
        ).map { }
    }

    /** Child edits own name/photo: local first, then sync to parent. */
    suspend fun saveChildProfile(name: String, photoBase64: String?): Result<Unit> {
        val cleanName = name.trim().take(60)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalStateException("Name cannot be empty."))
        }
        preferences.setChildProfile(cleanName, photoBase64)
        val deviceId = preferences.deviceId.first()
        if (deviceId.isNullOrBlank() || !firebase.isConfigured ||
            firebase.currentUid() == null ||
            firebase.currentOwnerUid().isNullOrBlank() ||
            (firebase.pairedOwnerUid() == null && firebase.currentEmail() == null)
        ) {
            return Result.success(Unit) // saved locally; syncs once paired
        }
        return firebase.updateDocument(
            "device_status", deviceId,
            mapOf(
                "deviceId" to deviceId,
                "childProfileName" to cleanName,
                "childProfilePhotoBase64" to (photoBase64 ?: ""),
                "profileUpdatedAtMillis" to System.currentTimeMillis(),
                "ownerUid" to (firebase.currentOwnerUid() ?: "")
            )
        )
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
                "childUid" to (firebase.currentUid() ?: ""),
                "deviceName" to deviceName,
                "model" to model,
                "androidVersion" to androidVersion,
                "batteryPercent" to batteryPercent,
                "networkType" to networkType,
                "toggles" to toggles,
                "childProfileName" to (preferences.childProfileName.first() ?: ""),
                "childProfilePhotoBase64" to
                    (preferences.childProfilePhoto.first() ?: ""),
                "updatedAtMillis" to System.currentTimeMillis()
            )
        )
    }

    /**
     * Child publishes its launcher app list (capped) for parent
     * "Open app". Battery (v1.4.2): this is up to 200 individual
     * Firestore document writes, so it now only uploads when the list
     * actually changed (hash in prefs) or once a day as a refresh —
     * before, every status publish re-uploaded the whole list.
     */
    suspend fun publishSyncedApps(
        deviceId: String,
        apps: List<Triple<String, String, String>>,
        force: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        val capped = apps.take(200)
        val hash = (deviceId + "|" + capped.joinToString(",") { it.first + "=" + it.second })
            .hashCode().toString()
        // force (pairing / REQUEST_SYNC) republishes even when the list
        // is unchanged: the parent may have purged the cloud docs on
        // unlink, and the hash mark alone would keep Apps empty.
        val unchanged = !force && preferences.syncedAppsHash.first() == hash &&
            now - preferences.syncedAppsAtMillis.first() < 24 * 60 * 60 * 1000L
        database.syncedAppDao().upsertAll(
            capped.map { SyncedApp(it.first, it.second, deviceId, now, it.third) }
        )
        if (unchanged) return
        capped.forEach { (packageName, label, iconBase64) ->
            firebase.pushDocument(
                "synced_apps", (deviceId + "_" + packageName).replace('.', '_')
                    .replace('/', '_'),
                mapOf(
                    "packageName" to packageName,
                    "label" to label,
                    "iconBase64" to iconBase64,
                    "deviceId" to deviceId,
                    "updatedAtMillis" to now,
                    "ownerUid" to (firebase.currentOwnerUid() ?: "")
                )
            )
        }
        preferences.setSyncedAppsMark(hash, now)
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
                    "ownerUid" to (firebase.currentOwnerUid() ?: "")
                )
            )
            if (result.isSuccess) published++
        }
        database.galleryDao().upsertAll(items)
        return published
    }

    /**
     * Child publishes its setup-checklist ticks into its own
     * device_status doc (merge write, so status/FCM fields survive).
     * Best-effort: before pairing there is nowhere to publish yet.
     */
    private var lastPublishedChecklist: Pair<String, Map<String, Boolean>>? = null

    suspend fun publishChecklist(deviceId: String, items: Map<String, Boolean>) {
        if (deviceId.isBlank() || !firebase.isConfigured) return
        // Battery (v1.4.2): identical ticks are not re-written (the
        // checklist screen re-evaluates on every resume; each write
        // woke both phones' listeners).
        if (lastPublishedChecklist == deviceId to items) return
        if (firebase.currentUid() == null) return
        // Never create device_status under the child's anonymous uid:
        // rules forbid changing ownerUid later, which would break all
        // future status publishes once pairing links the parent.
        if (firebase.currentOwnerUid().isNullOrBlank() ||
            firebase.pairedOwnerUid() == null &&
            firebase.currentEmail() == null
        ) return
        lastPublishedChecklist = deviceId to items
        firebase.updateDocument(
            "device_status", deviceId,
            mapOf(
                "deviceId" to deviceId,
                "checklist" to items,
                "checklistUpdatedAtMillis" to System.currentTimeMillis(),
                "ownerUid" to (firebase.currentOwnerUid() ?: "")
            )
        )
    }

    // ---- Auto-delete old data (retention) ----
    private val cleanupRunning = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Deletes data older than the retention setting (default 30 days;
     * -1 = never): location history (local + location_shares), Folder
     * file_transfers + chunks, and alerts (local + notifications).
     * Messages are NEVER deleted here (a voice message's audio file is
     * a Folder transfer, so very old voice audio can expire while the
     * message text stays — the settings UI says this plainly).
     * Throttled to about once a day unless [force]; runs on both phones
     * (parent and child respect the same synced retention). Returns a
     * human-readable report, also stored in preferences + logcat.
     */
    suspend fun cleanupOldData(force: Boolean = false): String {
        val retention = preferences.dataRetentionDays.first()
        if (retention < 0) return "Auto-delete is off (retention: never)."
        if (!cleanupRunning.compareAndSet(false, true)) {
            return "Cleanup already running."
        }
        try {
            val now = System.currentTimeMillis()
            val last = preferences.lastCleanupMillis.first()
            if (!force && last > 0L && now - last < CLEANUP_THROTTLE_MILLIS) {
                return preferences.lastCleanupReport.first()
                    ?: "Cleanup ran recently; skipped."
            }
            val cutoff = now - retention.toLong() * 24L * 60L * 60L * 1000L
            var localLocations = 0
            var localAlerts = 0
            var cloudLocations = 0
            var cloudAlerts = 0
            var cloudFiles = 0
            var failures = 0
            try {
                localLocations = database.locationDao().deleteOlderThan(cutoff)
            } catch (e: Exception) { failures++ }
            try {
                localAlerts = database.alertDao().deleteOlderThan(cutoff)
            } catch (e: Exception) { failures++ }
            if (firebase.isConfigured && firebase.currentUid() != null) {
                // Cloud location history.
                firebase.listOwnedDocuments("location_shares")
                    .onSuccess { docs ->
                        docs.forEach { (id, data) ->
                            val at = data.long("recordedAtMillis")
                            if (at in 1 until cutoff) {
                                if (firebase.deleteDocument("location_shares", id)
                                        .isSuccess
                                ) cloudLocations++ else failures++
                            }
                        }
                    }
                    .onFailure { failures++ }
                // Cloud alerts/notifications.
                firebase.listOwnedDocuments("notifications")
                    .onSuccess { docs ->
                        docs.forEach { (id, data) ->
                            val at = data.long("createdAtMillis")
                            if (at in 1 until cutoff) {
                                if (firebase.deleteDocument("notifications", id)
                                        .isSuccess
                                ) cloudAlerts++ else failures++
                            }
                        }
                    }
                    .onFailure { failures++ }
                // Folder transfers + their chunks.
                firebase.listOwnedDocuments("file_transfers")
                    .onSuccess { docs ->
                        docs.forEach { (id, data) ->
                            val at = data.long("createdAtMillis")
                                .takeIf { it > 0L } ?: data.long("createdAt")
                            if (at in 1 until cutoff) {
                                if (firebase.deleteFileTransfer(id).isSuccess) {
                                    cloudFiles++
                                } else failures++
                            }
                        }
                    }
                    .onFailure { failures++ }
            }
            val report = "Auto-delete (older than $retention days): " +
                "$localLocations local location(s), $cloudLocations cloud " +
                "location(s), $cloudFiles Folder file(s), " +
                "${localAlerts + cloudAlerts} alert(s) deleted" +
                if (failures > 0) "; $failures item(s) could not be deleted " +
                    "(will retry next cleanup)." else "."
            preferences.setLastCleanup(now, report)
            android.util.Log.i("SafenestCleanup", report)
            return report
        } finally {
            cleanupRunning.set(false)
        }
    }

    companion object {
        /** Full UUID: truncated ids risked collisions between phones. */
        fun newDeviceId(): String = "device-" + UUID.randomUUID().toString()
        const val DEFAULT_CONVERSATION = "family"
        /** Camera/screenshot/share/call requests older than this expire. */
        const val MEDIA_COMMAND_MAX_AGE_MILLIS = 30L * 60L * 1000L
        /** Un-acked Pending commands expire after this long (v1.5.0). */
        const val PENDING_COMMAND_TTL_MILLIS = 10_000L
        /** Failed commands leave history/Folder after this long. */
        const val FAILED_COMMAND_TTL_MILLIS = 24L * 60L * 60L * 1000L
        /** Process start: results seen before this hide from history. */
        val PROCESS_STARTED_AT_MILLIS: Long = System.currentTimeMillis()
        const val REMOTE_CONFIG_KEY = "remote_config"
        /** Command types whose results belong in the Folder. */
        val MEDIA_COMMAND_TYPES = setOf(
            "SCREENSHOT_REQUEST", "PHOTO_REQUEST", "VIDEO_REQUEST",
            "GALLERY_DOWNLOAD"
        )
        /** safety_rules doc id prefix: parent_profile_<ownerUid>. */
        const val PARENT_PROFILE_PREFIX = "parent_profile_"
        /** On-open cleanup runs at most this often (WorkManager: daily). */
        const val CLEANUP_THROTTLE_MILLIS = 20L * 60L * 60L * 1000L
        /** Child setting keys the parent controls via remote_config. */
        val REMOTE_CONFIG_KEYS = listOf(
            "remotePaused", "autoScreenshot", "autoPhotoVideo", "gallerySharing",
            "flashlightControl", "openAppControl", "screenShareAuto", "callAutoAnswer",
            "backgroundConnection", "filterVpnEnabled", "locationSharing", "locationHistory"
        )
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
