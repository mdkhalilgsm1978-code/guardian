package com.guardian.parental.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.core.call.GuardianCallEngine
import com.guardian.core.data.AppUsageRecord
import com.guardian.core.data.CallSignal
import com.guardian.core.data.FolderMediaItem
import com.guardian.core.data.GalleryItem
import com.guardian.core.data.GuardianRepository
import com.guardian.core.data.SharingFrame
import com.guardian.core.data.SyncedApp
import com.guardian.core.data.LocationRecord
import com.guardian.core.data.PairedDevice
import com.guardian.core.data.SafetyRule
import com.guardian.core.data.RemoteCommand
import com.guardian.core.data.SharedFile
import com.guardian.core.data.UserAccount
import com.guardian.core.device.AppUsageInfo
import com.guardian.core.device.DeviceInfo
import com.guardian.core.device.DeviceInfoProvider
import com.guardian.core.device.InstalledAppInfo
import com.guardian.core.device.InstalledAppsProvider
import com.guardian.core.device.LocationProvider
import com.guardian.core.device.UsageStatsProvider
import com.guardian.core.notifications.NotificationHelper
import com.guardian.core.pairing.PairingManager
import com.guardian.core.data.DeviceChecklist
import com.guardian.core.security.PasswordHasher
import com.guardian.core.security.PinManager
import com.guardian.core.update.UpdateChecker
import com.guardian.core.update.UpdateRateLimitException
import com.guardian.core.update.UpdateInfo
import com.guardian.core.sync.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * One item in the parent Folder: a completed file transfer, merged with
 * any command result pointing at the same file (deduped by fileId/ref).
 * Command-only entries cover legacy results whose transfer metadata is
 * missing; they can still be viewed/downloaded/deleted by reference.
 */
data class FolderEntry(
    val key: String,
    val fileId: String,
    val reference: String,
    val name: String,
    val kind: String,
    val mimeType: String,
    val sizeBytes: Long,
    val createdAtMillis: Long,
    val deviceId: String = "",
    val commandRemoteId: String = "",
    val fromCommandOnly: Boolean = false
)

@HiltViewModel
class ParentViewModel @Inject constructor(
    application: Application,
    val repository: GuardianRepository,
    private val deviceInfoProvider: DeviceInfoProvider,
    private val usageStatsProvider: UsageStatsProvider,
    private val locationProvider: LocationProvider,
    private val installedAppsProvider: InstalledAppsProvider,
    val pairingManager: PairingManager
) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    val firebaseConfigured: Boolean get() = repository.firebase.isConfigured

    val devices = repository.devices.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** Hidden duplicate/legacy device rows ("Clean old devices" button). */
    val hiddenDeviceCount = repository.hiddenDeviceCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val alerts = repository.alerts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Command keys cleared from history in this session. Filtered out of
     * every history/pending flow immediately, so cleared rows (pending
     * included) never linger while the repository delete lands.
     */
    /** Folder thumbnail cache (evicted on unlink / device switch). */
    private val thumbnailCache =
        android.util.LruCache<String, android.graphics.Bitmap>(48)

    private val _clearedCommandKeys = MutableStateFlow<Set<String>>(emptySet())
    private fun commandKey(command: RemoteCommand): String =
        command.remoteId.ifBlank { "local:${command.id}" }

    val commands: StateFlow<List<RemoteCommand>> = combine(
        repository.commands, _clearedCommandKeys
    ) { list, cleared -> list.filter { commandKey(it) !in cleared } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /**
     * The paired device Folder/Gallery/Apps belong to: the selected
     * active device when it is paired, else the first paired device,
     * else null. Built from the repository flows (not the StateFlows
     * below, whose initial empty values would read as "no device"
     * before Room/DataStore first emit). "Connected" here means
     * paired and not revoked — a paired-but-offline device keeps its
     * Folder/Gallery/Apps; only having no paired device at all
     * empties them.
     */
    private val activePairedDeviceId = combine(
        repository.devices, repository.preferences.activeDeviceId
    ) { list, active ->
        val paired = list.filter { it.paired && !it.revoked }
        paired.firstOrNull { it.deviceId == active }?.deviceId
            ?: paired.firstOrNull()?.deviceId
    }

    /**
     * Folder/Gallery view of commands (media results survive history
     * cleanup), gated to the active paired device: empty when no
     * device is paired, never another device's results.
     */
    val folderCommands: StateFlow<List<RemoteCommand>> = combine(
        repository.folderCommands, activePairedDeviceId
    ) { list, activeId ->
        if (activeId == null) emptyList()
        else list.filter { it.deviceId == activeId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sharedFiles = repository.sharedFiles.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val safetyRules = repository.safetyRules.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val latestLocation = repository.latestLocation.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val recentLocations = repository.recentLocations.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val pendingSyncCount = repository.pendingSyncCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val messages = repository.messages(GuardianRepository.DEFAULT_CONVERSATION)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** Child gallery index, active paired device only (empty if none). */
    val galleryItems: StateFlow<List<GalleryItem>> = combine(
        repository.galleryItems, activePairedDeviceId
    ) { list, activeId ->
        if (activeId == null) emptyList()
        else list.filter { it.deviceId == activeId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** Synced child apps, active paired device only (empty if none). */
    val syncedApps: StateFlow<List<SyncedApp>> = combine(
        repository.syncedApps, activePairedDeviceId
    ) { list, activeId ->
        if (activeId == null) emptyList()
        else list.filter { it.deviceId == activeId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sharingFrame: StateFlow<SharingFrame?> = repository.sharingFrame
    val incomingCall: StateFlow<CallSignal?> = repository.incomingCall
    /**
     * Standing consent toggles set on the child device (synced via
     * device_status). Empty when no device is connected, so stale ON
     * values are never shown for a disconnected device.
     */
    val remoteToggles: StateFlow<Map<String, Boolean>> = combine(
        repository.remoteToggles, devices
    ) { toggles, list ->
        if (list.any { it.paired && !it.revoked }) toggles else emptyMap()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    // ---- Folder: every received screenshot/photo/video/voice/gallery file ----
    /** No paired device => no loading spinner, Folder is simply empty. */
    val folderLoading: StateFlow<Boolean> = combine(
        repository.folderLoading, activePairedDeviceId
    ) { loading, activeId -> loading && activeId != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    /** No paired device => no Folder error banner either. */
    val folderError: StateFlow<String?> = combine(
        repository.folderError, activePairedDeviceId
    ) { error, activeId -> if (activeId == null) null else error }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /**
     * Completed file_transfers (ownerUid == parent) merged with media
     * command results, deduped by fileId/reference, minus locally hidden
     * (deleted) ids. Newest first.
     */
    val folderEntries: StateFlow<List<FolderEntry>> = combine(
        repository.folderMedia,
        repository.folderCommands,
        repository.preferences.hiddenFolderIds,
        activePairedDeviceId
    ) { transfers, commandList, hiddenIds, activeId ->
        // Strictly the active paired device's files: no paired device
        // => completely empty, a new device never sees the old one's
        // files, and legacy blank-deviceId entries (whose command
        // merge could not attribute them) stay hidden.
        if (activeId == null) emptyList()
        else mergeFolderEntries(transfers, commandList, hiddenIds)
            .filter { it.deviceId == activeId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Failed media commands, shown in the Folder with their error. */
    val failedMediaCommands: StateFlow<List<RemoteCommand>> = combine(
        repository.folderCommands, _clearedCommandKeys, activePairedDeviceId
    ) { list, cleared, activeId ->
        if (activeId == null) emptyList()
        else list.filter {
            it.deviceId == activeId &&
                it.type in MEDIA_COMMAND_TYPES && it.status == "Failed" &&
                commandKey(it) !in cleared
        }.sortedByDescending { it.updatedAtMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Media commands still waiting/running (Folder "in progress").
     * Rows expire from the UI after 10 seconds (the data layer expires
     * them too); the 1s tick guarantees no stale pending row is kept.
     */
    val pendingMediaCommands: StateFlow<List<RemoteCommand>> = combine(
        repository.folderCommands,
        _clearedCommandKeys,
        activePairedDeviceId,
        flow {
            while (true) {
                emit(System.currentTimeMillis())
                delay(1_000)
            }
        }
    ) { list, cleared, activeId, now ->
        if (activeId == null) emptyList()
        else list.filter {
            it.deviceId == activeId &&
                it.type in MEDIA_COMMAND_TYPES &&
                (it.status == "Pending" || it.status == "Processing") &&
                commandKey(it) !in cleared &&
                now - it.createdAtMillis in 0 until PENDING_EXPIRY_MILLIS
        }.sortedByDescending { it.createdAtMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Real WebRTC audio call engine (signaling via Firestore). */
    val callEngine = GuardianCallEngine(application.applicationContext, repository.firebase, myRole = "PARENT")
    val callState = callEngine.state

    val sessionEmail = repository.preferences.sessionEmail
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val sessionName = repository.preferences.sessionName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    /** Own profile photo (small base64 JPEG), editable in Profile. */
    val parentProfilePhoto = repository.preferences.parentProfilePhoto
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    /** deviceId -> (child name, child photo base64), synced from child. */
    val childProfiles = repository.preferences.syncedChildProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
    val darkMode = repository.preferences.darkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val cloudSyncEnabled = repository.preferences.cloudSyncEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val locationSharingEnabled = repository.preferences.locationSharingEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val biometricEnabled = repository.preferences.biometricEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val dailyLimitMinutes = repository.preferences.dailyLimitMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 180)
    val bedtime = repository.preferences.bedtime
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "21:30")
    val language = repository.preferences.language
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "en")
    val notificationsEnabled = repository.preferences.notificationsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val lastSyncMillis = repository.preferences.lastSyncMillis
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)
    val locationRetentionDays = repository.preferences.locationRetentionDays
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 30)
    val parentPhone = repository.preferences.parentPhone
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    /** "light" / "dark" / "system" (preference added for v1.3.0). */
    val themeMode = repository.preferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "system")
    val soundEnabled = repository.preferences.soundEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val vibrationEnabled = repository.preferences.vibrationEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    /** Selected child device for multi-child families; blank = first paired. */
    val activeDeviceId = repository.preferences.activeDeviceId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    /** True when a child device is paired and not revoked. */
    val hasConnectedDevice: StateFlow<Boolean> = devices
        .map { list -> list.any { it.paired && !it.revoked } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /**
     * True when the active child device is online (synced within the
     * last 10 minutes, same rule as the Devices screen). Remote command
     * buttons stay disabled until this is true.
     */
    val childOnline: StateFlow<Boolean> = combine(devices, activeDeviceId) { list, active ->
        val paired = list.filter { it.paired && !it.revoked }
        val device = paired.firstOrNull { it.deviceId == active } ?: paired.firstOrNull()
        device != null && device.lastSyncMillis > 0 &&
            System.currentTimeMillis() - device.lastSyncMillis < 10 * 60 * 1000
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** Child setup-checklist ticks per device (synced device_status). */
    val deviceChecklists: StateFlow<Map<String, DeviceChecklist>> =
        repository.deviceChecklists

    // ---- v1.4.0 Part D: app lock / updates / retention ----
    /**
     * Session email with a loading sentinel, so the app-lock decision
     * waits for DataStore instead of treating "not loaded yet" as
     * signed out (which would skip the lock on app open).
     */
    val sessionEmailKnown: StateFlow<String?> = repository.preferences.sessionEmail
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "\u0000LOADING")

    /** Null until DataStore first emits (so the lock never flashes). */
    val parentLockPinSet: StateFlow<Boolean?> = repository.preferences.parentLockPinHash
        .map { !it.isNullOrBlank() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val parentLockTimeoutMinutes = repository.preferences.parentLockTimeoutMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 2)
    val parentLockBiometric = repository.preferences.parentLockBiometric
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val dataRetentionDays = repository.preferences.dataRetentionDays
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 30)
    val lastCleanupReport = repository.preferences.lastCleanupReport
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _updateInfo = MutableStateFlow<UpdateInfo?>(null)
    val updateInfo: StateFlow<UpdateInfo?> = _updateInfo.asStateFlow()
    private val _updateChecking = MutableStateFlow(false)
    val updateChecking: StateFlow<Boolean> = _updateChecking.asStateFlow()
    private val _updateMessage = MutableStateFlow<String?>(null)
    val updateMessage: StateFlow<String?> = _updateMessage.asStateFlow()
    val dismissedUpdateTag = repository.preferences.dismissedUpdateTag
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Installed versionName (for update comparison + About text). */
    val appVersionName: String
        get() = try {
            appContext.packageManager
                .getPackageInfo(appContext.packageName, 0).versionName ?: "1.4.0"
        } catch (e: Exception) {
            "1.4.0"
        }

    /** True when a newer, non-dismissed release is cached/found. */
    val updateAvailable: StateFlow<Boolean> = combine(
        _updateInfo, dismissedUpdateTag
    ) { info, dismissed ->
        info != null && info.tag != dismissed &&
            UpdateChecker.isNewer(info.version, appVersionName)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _deviceInfo = MutableStateFlow<DeviceInfo?>(null)
    val deviceInfo: StateFlow<DeviceInfo?> = _deviceInfo.asStateFlow()

    private val _todayUsage = MutableStateFlow<List<AppUsageInfo>>(emptyList())
    val todayUsage: StateFlow<List<AppUsageInfo>> = _todayUsage.asStateFlow()

    private val _weekUsage = MutableStateFlow<List<AppUsageInfo>>(emptyList())
    val weekUsage: StateFlow<List<AppUsageInfo>> = _weekUsage.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _authMessage = MutableStateFlow<String?>(null)
    val authMessage: StateFlow<String?> = _authMessage.asStateFlow()

    /**
     * Blocking email-verification gate (parent mode only): non-null =
     * signed in with email+password but the email is not verified yet.
     * ParentApp shows the verification screen over everything until the
     * user taps the link in their email and then "I verified".
     */
    private val _emailVerificationEmail = MutableStateFlow<String?>(null)
    val emailVerificationEmail: StateFlow<String?> = _emailVerificationEmail.asStateFlow()
    private val _emailVerificationMessage = MutableStateFlow<String?>(null)
    val emailVerificationMessage: StateFlow<String?> =
        _emailVerificationMessage.asStateFlow()
    /**
     * Verified state for Profile: true = verified (send button hidden),
     * false = not verified, null = unknown / no cloud account.
     * Refreshed on resume and by the Refresh button.
     */
    private val _emailVerified = MutableStateFlow<Boolean?>(null)
    val emailVerified: StateFlow<Boolean?> = _emailVerified.asStateFlow()

    private val _pairingCode = MutableStateFlow<PairingManager.PairingCode?>(null)
    val pairingCode: StateFlow<PairingManager.PairingCode?> = _pairingCode.asStateFlow()

    /** Parent email shown next to the pairing code for the child to enter. */
    val pairingEmail: String
        get() = repository.firebase.currentEmail() ?: sessionEmail.value ?: ""

    /** Plain disconnect/settings PIN code, shown once after generating. */
    private val _disconnectCode = MutableStateFlow<PairingManager.PairingCode?>(null)
    val disconnectCode: StateFlow<PairingManager.PairingCode?> = _disconnectCode.asStateFlow()
    val disconnectCodeExpiry: StateFlow<Long> = repository.disconnectCodeExpiry

    /**
     * Parent-controlled child settings (synced remote_config). Empty
     * when no device is connected, so toggles never show ON then.
     */
    val remoteConfig: StateFlow<Map<String, Boolean>> = combine(
        repository.remoteConfig, devices
    ) { config, list ->
        if (list.any { it.paired && !it.revoked }) config else emptyMap()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val hasUsageAccess: Boolean get() = usageStatsProvider.hasUsageAccess()
    val hasLocationPermission: Boolean get() = locationProvider.hasPermission()

    init {
        refreshDevice()
        // Signed-out / Firebase-less: drop legacy Folder/Gallery/Apps
        // cache of devices that are not locally paired (local only,
        // recoverable from cloud). Signed in, the cloud device_pairs
        // snapshot authorises the full orphan purge in the repository.
        viewModelScope.launch { repository.purgeLegacyCacheIfNoLocalPair() }
        // Folder thumbnails belong to one device: never carry them
        // across an unlink / device switch.
        viewModelScope.launch {
            var previous: String? = null
            var first = true
            activePairedDeviceId.collect { activeId ->
                if (!first && activeId != previous) thumbnailCache.evictAll()
                first = false
                previous = activeId
            }
        }
        // Active child must never stay on an offline duplicate when an
        // online/newer device exists (v1.4.1 duplicate cleanup).
        viewModelScope.launch {
            combine(devices, activeDeviceId) { list, active -> list to active }
                .collect { (list, active) ->
                    val paired = list.filter { it.paired && !it.revoked }
                    if (paired.isEmpty()) return@collect
                    val now = System.currentTimeMillis()
                    fun online(d: PairedDevice) = d.lastSyncMillis > 0 &&
                        now - d.lastSyncMillis < 10 * 60 * 1000
                    val current = paired.firstOrNull { it.deviceId == active }
                    val best = paired.maxWithOrNull(
                        compareBy<PairedDevice> { if (online(it)) 1 else 0 }
                            .thenBy { it.lastSyncMillis }.thenBy { it.pairedAtMillis }
                    ) ?: return@collect
                    val shouldSwitch = current == null ||
                        (!online(current) && online(best) &&
                            best.deviceId != current.deviceId)
                    if (shouldSwitch && active != best.deviceId) {
                        repository.preferences.setActiveDeviceId(best.deviceId)
                    }
                }
        }
        // Auto-delete old data on app open (throttled inside; the daily
        // WorkManager job is the backstop). Silent — report is in
        // Settings > Privacy and logcat.
        viewModelScope.launch { repository.cleanupOldData(force = false) }
        // Restore cached update result, then refresh at most daily.
        viewModelScope.launch {
            val tag = repository.preferences.latestVersionTag.first()
            if (!tag.isNullOrBlank()) {
                _updateInfo.value = UpdateInfo(
                    tag = tag,
                    version = tag.removePrefix("v").removePrefix("V"),
                    apkUrl = repository.preferences.latestApkUrl.first() ?: "",
                    releaseUrl = repository.preferences.latestReleaseUrl.first()
                        ?: UpdateChecker.RELEASES_PAGE
                )
            }
            val lastCheck = repository.preferences.lastUpdateCheckMillis.first()
            if (System.currentTimeMillis() - lastCheck > 24L * 60 * 60 * 1000) {
                checkForUpdate(manual = false)
            }
        }
        viewModelScope.launch { repository.seedDefaultRulesIfEmpty() }
        // Existing session on app start: an unverified parent account
        // must not slip straight in via the splash screen.
        viewModelScope.launch {
            _emailVerified.value = repository.firebase.isEmailVerified()
            // Keep the child's copy of the parent name/photo current.
            repository.publishParentProfile()
            val email = repository.firebase.currentEmail()
            if (!email.isNullOrBlank() &&
                repository.firebase.isEmailVerified() == false
            ) {
                // Reload first: the cached flag may be stale if they
                // verified in their mail app since last launch.
                val verified = repository.firebase.reloadEmailVerified().getOrNull()
                if (verified != null) _emailVerified.value = verified
                if (verified == false) {
                    _emailVerificationEmail.value = email
                    _emailVerificationMessage.value =
                        "Verification link sent"
                    repository.firebase.sendEmailVerification()
                    return@launch
                }
            }
            // No-op until a Firebase user is signed in; login/register start it too.
            repository.startLiveSync("PARENT")
        }
    }

    /**
     * After a successful parent login/register: already-verified (or
     * local-only, no Firebase user) goes straight in; unverified gets a
     * verification email + the blocking screen. No fake OTP — Firebase
     * sends a real link to the mailbox.
     */
    private suspend fun proceedAfterAuth(
        email: String,
        displayName: String,
        onSuccess: () -> Unit
    ) {
        repository.preferences.setSession(email, displayName)
        val cloudEmail = repository.firebase.currentEmail()
        _emailVerified.value = repository.firebase.isEmailVerified()
        val unverified = cloudEmail.equals(email, ignoreCase = true) &&
            repository.firebase.isEmailVerified() == false
        if (unverified) {
            _emailVerificationEmail.value = email
            val sent = repository.firebase.sendEmailVerification()
            _emailVerificationMessage.value = if (sent.isSuccess) {
                "Verification link sent"
            } else {
                "Could not send verification email"
            }
            _authMessage.value = null
        } else {
            _emailVerificationEmail.value = null
            repository.publishParentProfile()
            repository.startLiveSync("PARENT")
            onSuccess()
        }
    }

    /** "I verified" tap: reload the Firebase user, proceed if verified. */
    fun checkEmailVerified(onVerified: () -> Unit) {
        viewModelScope.launch {
            val result = repository.firebase.reloadEmailVerified()
            when {
                result.getOrNull() == true -> {
                    _emailVerified.value = true
                    _emailVerificationEmail.value = null
                    _emailVerificationMessage.value = null
                    _authMessage.value = null
                    repository.startLiveSync("PARENT")
                    onVerified()
                }
                result.isFailure -> _emailVerificationMessage.value =
                    "Could not check yet"
                else -> {
                    _emailVerified.value = false
                    _emailVerificationMessage.value = "Not verified yet"
                }
            }
        }
    }

    /**
     * Refresh verified state (app resume + Refresh button). When the
     * blocking gate is up and the email is now verified, the gate
     * clears by itself; ParentApp then navigates Home.
     */
    fun refreshEmailVerification() {
        if (repository.firebase.currentEmail().isNullOrBlank()) {
            _emailVerified.value = repository.firebase.isEmailVerified()
            return
        }
        viewModelScope.launch {
            val verified = repository.firebase.reloadEmailVerified().getOrNull()
                ?: return@launch
            _emailVerified.value = verified
            if (verified && _emailVerificationEmail.value != null) {
                _emailVerificationEmail.value = null
                _emailVerificationMessage.value = null
                _authMessage.value = null
                repository.startLiveSync("PARENT")
            }
        }
    }

    fun resendVerificationEmail() {
        if (_emailVerified.value == true) return
        viewModelScope.launch {
            val email = _emailVerificationEmail.value ?: repository.firebase.currentEmail()
            val result = repository.firebase.sendEmailVerification()
            _emailVerificationMessage.value = if (result.isSuccess) {
                "Verification link sent"
            } else {
                "Could not resend"
            }
        }
    }

    fun refreshDevice() {
        _deviceInfo.value = deviceInfoProvider.current()
    }

    fun refreshUsage() {
        viewModelScope.launch {
            val today = usageStatsProvider.usageForDay(0)
            _todayUsage.value = today
            _weekUsage.value = usageStatsProvider.usageForLastDays(7)
            val dayStart = UsageStatsProvider.startOfDay(0)
            repository.replaceUsageForDay(
                dayStart,
                today.map {
                    AppUsageRecord(
                        deviceId = "this-device",
                        packageName = it.packageName,
                        appLabel = it.appLabel,
                        foregroundMillis = it.foregroundMillis,
                        dayStartMillis = it.dayStartMillis,
                        lastUsedMillis = it.lastUsedMillis
                    )
                }
            )
        }
    }

    fun refreshInstalledApps() {
        viewModelScope.launch { _installedApps.value = installedAppsProvider.launcherApps() }
    }

    // ---- Auth (local Room account always; Firebase too when configured) ----

    fun register(name: String, email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            val normalizedEmail = email.trim().lowercase()
            when {
                name.isBlank() -> _authMessage.value = "Please enter your name."
                !normalizedEmail.contains("@") || !normalizedEmail.contains(".") ->
                    _authMessage.value = "Please enter a valid email address."
                password.length < 8 -> _authMessage.value = "Password must be at least 8 characters."
                repository.account(normalizedEmail) != null ->
                    _authMessage.value = "Account exists. Log in."
                else -> {
                    val salt = PasswordHasher.generateSalt()
                    repository.saveAccount(
                        UserAccount(
                            email = normalizedEmail,
                            displayName = name.trim(),
                            passwordHash = PasswordHasher.hash(password, salt),
                            salt = salt,
                            role = "PARENT",
                            createdAtMillis = System.currentTimeMillis()
                        )
                    )
                    if (firebaseConfigured) {
                        val cloud = repository.firebase.register(normalizedEmail, password)
                        _authMessage.value = when {
                            cloud.isSuccess -> null
                            else -> {
                                val error = cloud.exceptionOrNull()?.message ?: ""
                                // Email already registered in the cloud (e.g. created on
                                // another phone): fall back to signing in with it.
                                if (error.contains("already", ignoreCase = true) ||
                                    error.contains("in use", ignoreCase = true)
                                ) {
                                    val signIn = repository.firebase.signIn(normalizedEmail, password)
                                    if (signIn.isSuccess) {
                                        "Signed in"
                                    } else {
                                        "Email already registered. Log in."
                                    }
                                } else {
                                    "Account created"
                                }
                            }
                        }
                    } else {
                        _authMessage.value = null
                    }
                    proceedAfterAuth(normalizedEmail, name.trim(), onSuccess)
                }
            }
        }
    }

    fun login(email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            val normalizedEmail = email.trim().lowercase()
            val account = repository.account(normalizedEmail)
            when {
                account != null && PasswordHasher.verify(password, account.salt, account.passwordHash) -> {
                    var cloudNote: String? = null
                    if (firebaseConfigured) {
                        val cloud = repository.firebase.signIn(normalizedEmail, password)
                        if (cloud.isFailure) {
                            cloudNote = "Signed in"
                        }
                    }
                    _authMessage.value = cloudNote
                    proceedAfterAuth(normalizedEmail, account.displayName, onSuccess)
                }
                account != null -> _authMessage.value = "Incorrect password."
                firebaseConfigured -> {
                    // No local account (reinstall / second phone): the same parent
                    // Firebase account is the source of truth, so sign in there
                    // first and create the local session from it.
                    val cloud = repository.firebase.signIn(normalizedEmail, password)
                    if (cloud.isSuccess) {
                        val displayName = normalizedEmail.substringBefore("@")
                            .replaceFirstChar { it.uppercase() }
                        val salt = PasswordHasher.generateSalt()
                        repository.saveAccount(
                            UserAccount(
                                email = normalizedEmail,
                                displayName = displayName,
                                passwordHash = PasswordHasher.hash(password, salt),
                                salt = salt,
                                role = "PARENT",
                                createdAtMillis = System.currentTimeMillis()
                            )
                        )
                        _authMessage.value = null
                        proceedAfterAuth(normalizedEmail, displayName, onSuccess)
                    } else {
                        _authMessage.value = "No account for this email"
                    }
                }
                else -> _authMessage.value =
                    "No account for this email"
            }
        }
    }

    fun forgotPassword(email: String) {
        viewModelScope.launch {
            val normalizedEmail = email.trim().lowercase()
            if (firebaseConfigured) {
                val result = repository.firebase.sendPasswordReset(normalizedEmail)
                _authMessage.value = if (result.isSuccess) {
                    "Reset email sent"
                } else {
                    "Could not send reset email: ${result.exceptionOrNull()?.message}"
                }
            } else {
                _authMessage.value = "Use Reset local password below"
            }
        }
    }

    fun resetLocalPassword(email: String, newPassword: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            val normalizedEmail = email.trim().lowercase()
            val account = repository.account(normalizedEmail)
            when {
                account == null -> _authMessage.value = "No local account found for this email."
                newPassword.length < 8 -> _authMessage.value = "Password must be at least 8 characters."
                else -> {
                    val salt = PasswordHasher.generateSalt()
                    repository.updatePassword(normalizedEmail, PasswordHasher.hash(newPassword, salt), salt)
                    _authMessage.value = "Password updated"
                    onSuccess()
                }
            }
        }
    }

    fun sendVerificationEmail() {
        if (_emailVerified.value == true) {
            _statusMessage.value = "Email verified"
            return
        }
        viewModelScope.launch {
            val result = repository.firebase.sendEmailVerification()
            _statusMessage.value = if (result.isSuccess) {
                "Verification email sent."
            } else {
                "Could not send verification email."
            }
        }
    }

    /** Save own name + photo (Profile edit); syncs to the child phone. */
    fun saveParentProfile(name: String, photoBase64: String?) {
        viewModelScope.launch {
            val result = repository.saveParentProfile(name, photoBase64)
            _statusMessage.value = if (result.isSuccess) {
                "Profile saved"
            } else {
                result.exceptionOrNull()?.message ?: "Could not save profile."
            }
        }
    }

    // ---- Parent app-lock PIN (separate from vault PIN / disconnect code) ----

    /**
     * Sets/changes/removes the app-lock PIN. Changing or removing needs
     * the current PIN; first-time set needs none (the parent is already
     * signed in). Only PBKDF2 hash + salt are stored.
     */
    fun setParentLockPin(
        currentPin: String, newPin: String?, onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val hash = repository.preferences.parentLockPinHash.first()
            val salt = repository.preferences.parentLockPinSalt.first()
            if (!hash.isNullOrBlank()) {
                if (!PinManager.verifyPin(currentPin, salt ?: "", hash)) {
                    onResult(false, "Current PIN is incorrect.")
                    return@launch
                }
            }
            if (newPin == null) {
                repository.preferences.setParentLockPin(null, null)
                onResult(true, "App-lock PIN removed. Safenest Parent will open without a PIN.")
                return@launch
            }
            if (!PinManager.isValidPinFormat(newPin)) {
                onResult(false, "PIN must be 4-8 digits.")
                return@launch
            }
            val newSalt = PinManager.newSalt()
            repository.preferences.setParentLockPin(
                PinManager.hashPin(newPin, newSalt), newSalt
            )
            onResult(
                true,
                "App-lock PIN saved. Safenest Parent will ask for it when " +
                    "the app opens" +
                    if (parentLockTimeoutMinutes.value < 0) "."
                    else " and after ${parentLockTimeoutMinutes.value} minute(s) in the background."
            )
        }
    }

    /** Verifies an entered app-lock PIN (lock screen). */
    fun verifyParentLockPin(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val hash = repository.preferences.parentLockPinHash.first()
            val salt = repository.preferences.parentLockPinSalt.first()
            onResult(
                !hash.isNullOrBlank() &&
                    PinManager.verifyPin(pin, salt ?: "", hash)
            )
        }
    }

    /**
     * Forgot PIN: prove the account password (Firebase reauth when a
     * cloud session exists, otherwise the local PBKDF2 account), then
     * set a new PIN. Never bypasses without the password.
     */
    fun resetParentLockPinWithPassword(
        password: String, newPin: String, onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            if (!PinManager.isValidPinFormat(newPin)) {
                onResult(false, "New PIN must be 4-8 digits.")
                return@launch
            }
            val email = repository.firebase.currentEmail()
                ?: repository.preferences.sessionEmail.first()
            if (email.isNullOrBlank()) {
                onResult(
                    false,
                    "No parent account is signed in on this phone, so the " +
                        "password cannot be checked. Sign in first."
                )
                return@launch
            }
            var verified = false
            if (repository.firebase.currentEmail() != null) {
                verified = repository.firebase
                    .reauthenticate(email, password).isSuccess
            }
            if (!verified) {
                val account = repository.account(email.trim().lowercase())
                verified = account != null && PasswordHasher.verify(
                    password, account.salt, account.passwordHash
                )
            }
            if (!verified) {
                onResult(false, "That account password is not correct.")
                return@launch
            }
            val salt = PinManager.newSalt()
            repository.preferences.setParentLockPin(
                PinManager.hashPin(newPin, salt), salt
            )
            onResult(true, "PIN reset. Use your new PIN to unlock Safenest.")
        }
    }

    fun setParentLockTimeout(minutes: Int) = viewModelScope.launch {
        repository.preferences.setParentLockTimeoutMinutes(minutes)
    }

    fun setParentLockBiometric(enabled: Boolean) = viewModelScope.launch {
        repository.preferences.setParentLockBiometric(enabled)
    }

    // ---- In-app update check (GitHub Releases, no token) ----

    /**
     * Automatic checks fail silently (banner simply stays hidden);
     * manual checks show only "Up to date" / "Update available"
     * (rate limits stay silent — no raw codes or URLs, ever).
     */
    fun checkForUpdate(manual: Boolean) {
        if (_updateChecking.value) return
        _updateChecking.value = true
        viewModelScope.launch {
            // Recent successful check: reuse it instead of hitting the
            // API again (avoids rate limits from repeated taps).
            val cached = _updateInfo.value
            val lastCheck = repository.preferences.lastUpdateCheckMillis.first()
            if (manual && cached != null &&
                System.currentTimeMillis() - lastCheck < 15L * 60 * 1000
            ) {
                _updateChecking.value = false
                _updateMessage.value = if (
                    UpdateChecker.isNewer(cached.version, appVersionName)
                ) "Update available" else "Up to date"
                return@launch
            }
            val result = UpdateChecker.fetchLatest()
            _updateChecking.value = false
            result.onSuccess { info ->
                _updateInfo.value = info
                repository.preferences.setUpdateCheckCache(
                    System.currentTimeMillis(), info.tag, info.apkUrl, info.releaseUrl
                )
                if (manual) {
                    _updateMessage.value = if (
                        UpdateChecker.isNewer(info.version, appVersionName)
                    ) "Update available" else "Up to date"
                }
            }.onFailure { error ->
                // Rate limit: silent. Other failures: one short line.
                // Never a raw HTTP code or URL.
                if (manual) {
                    _updateMessage.value =
                        if (error is UpdateRateLimitException) null
                        else "Could not check for updates."
                }
            }
        }
    }

    fun dismissUpdateBanner() {
        val tag = _updateInfo.value?.tag ?: return
        viewModelScope.launch {
            repository.preferences.setDismissedUpdateTag(tag)
        }
    }

    // ---- Auto-delete retention ----

    fun setDataRetention(days: Int) {
        viewModelScope.launch {
            val result = repository.saveRetentionDays(days)
            _statusMessage.value = if (result.isSuccess) {
                if (days < 0) {
                    "Auto-delete off. Old location, Folder files and alerts " +
                        "will be kept until you delete them."
                } else {
                    "Auto-delete set to $days days (synced to the child " +
                        "phone). Messages are never auto-deleted."
                }
            } else {
                result.exceptionOrNull()?.message
                    ?: "Could not save the retention setting."
            }
            if (result.isSuccess && days > 0) {
                repository.cleanupOldData(force = true)
            }
        }
    }

    fun runCleanupNow() {
        viewModelScope.launch {
            _statusMessage.value = repository.cleanupOldData(force = true)
        }
    }

    fun logout(onDone: () -> Unit) {
        viewModelScope.launch {
            _emailVerificationEmail.value = null
            _emailVerificationMessage.value = null
            _emailVerified.value = null
            callEngine.endCall()
            callEngine.reset()
            repository.stopLiveSync()
            repository.firebase.signOut()
            repository.preferences.setSession(null, null)
            onDone()
        }
    }

    fun clearAuthMessage() {
        _authMessage.value = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    // ---- Pairing / devices ----

    /**
     * Generates a pairing code and publishes it to Firestore. The child
     * phone enters this code + the parent email shown beside it — no
     * parent password on the child phone, and no reverse code to type
     * back here: the request is auto-approved when it arrives (see
     * GuardianRepository pairing listener).
     */
    fun generatePairingCode() {
        viewModelScope.launch {
            val result = repository.createPairingCode(pairingEmail)
            result.onSuccess { code ->
                _pairingCode.value = code
                _statusMessage.value =
                    "Code ready. On the child phone, choose Child mode and enter " +
                        "your email ($pairingEmail) and this code."
                // Make sure the auto-approve listener is running.
                repository.startLiveSync("PARENT")
            }.onFailure { error ->
                _pairingCode.value = null
                _statusMessage.value = error.message ?: "Could not generate a pairing code."
            }
        }
    }

    fun removeDevice(device: PairedDevice) {
        viewModelScope.launch {
            repository.revokeDeviceAndLink(device.deviceId)
            repository.removeDevice(device)
            _statusMessage.value = "${device.deviceName} removed and disconnected."
        }
    }

    fun revokeDevice(device: PairedDevice) {
        viewModelScope.launch {
            repository.revokeDeviceAndLink(device.deviceId)
            repository.addAlert("SAFETY", "Access revoked", "Access for ${device.deviceName} was revoked.")
            _statusMessage.value = "Access revoked: ${device.deviceName}"
        }
    }

    // ---- Parent-only child settings + disconnect code ----

    /**
     * Sets one parent-controlled child setting. Written to the synced
     * remote_config doc; the child phone applies it automatically and
     * cannot change it there without the parent PIN.
     */
    fun setRemoteConfigValue(key: String, value: Boolean) {
        viewModelScope.launch {
            val result = repository.saveRemoteConfig(mapOf(key to value))
            _statusMessage.value = if (result.isSuccess) {
                "Saved"
            } else {
                result.exceptionOrNull()?.message ?: "Could not save the child setting."
            }
        }
    }

    /** Current parent-controlled value, falling back to child-reported/default. */
    fun remoteConfigValue(key: String, default: Boolean): Boolean =
        remoteConfig.value[key] ?: remoteToggles.value[key] ?: default

    /**
     * Generates the 6-digit disconnect / settings PIN code. The child
     * phone needs this code to disconnect, switch mode, or change locked
     * settings. Only its hash syncs to the child phone.
     */
    fun generateDisconnectCode() {
        viewModelScope.launch {
            val result = repository.generateDisconnectCode()
            result.onSuccess { code ->
                _disconnectCode.value = code
                _statusMessage.value =
                    "Disconnect code generated"
            }.onFailure { error ->
                _statusMessage.value = error.message ?: "Could not generate a disconnect code."
            }
        }
    }

    // ---- Location ----

    fun setLocationSharing(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setLocationSharingEnabled(enabled)
            if (enabled) refreshLocation()
        }
    }

    fun refreshLocation() {
        viewModelScope.launch {
            val location = locationProvider.currentLocation()
            if (location == null) {
                _statusMessage.value = if (!locationProvider.hasPermission()) {
                    "Location permission needed"
                } else {
                    "Location unavailable"
                }
            } else {
                repository.recordLocation(
                    LocationRecord(
                        deviceId = "this-device",
                        latitude = location.latitude,
                        longitude = location.longitude,
                        accuracyMeters = location.accuracyMeters,
                        recordedAtMillis = location.recordedAtMillis
                    )
                )
                repository.pruneLocations(locationRetentionDays.first())
                _statusMessage.value = "Location updated."
            }
        }
    }

    fun setLocationRetention(days: Int) {
        viewModelScope.launch {
            repository.preferences.setLocationRetentionDays(days)
            repository.pruneLocations(days)
        }
    }

    // ---- Screen time / rules ----

    fun setDailyLimit(minutes: Int) {
        viewModelScope.launch {
            repository.preferences.setDailyLimitMinutes(minutes)
            repository.upsertRule(
                SafetyRule("daily_limit", "Daily screen-time limit", "Reminder when the daily limit is reached", true, minutes.toString())
            )
        }
    }

    fun setBedtime(value: String) {
        viewModelScope.launch {
            repository.preferences.setBedtime(value)
            repository.upsertRule(SafetyRule("bedtime", "Bedtime", "Device winds down at the set bedtime", true, value))
        }
    }

    fun setAppRestricted(packageName: String, label: String, restricted: Boolean) {
        viewModelScope.launch {
            repository.upsertRule(
                SafetyRule(
                    ruleKey = "app_$packageName",
                    title = label,
                    description = if (restricted) "Restricted by parent" else "Allowed",
                    enabled = restricted,
                    value = packageName
                )
            )
            _statusMessage.value = if (restricted) {
                "$label restricted"
            } else {
                "$label allowed"
            }
        }
    }

    // ---- Messages / commands / alerts ----

    fun sendMessage(body: String) {
        viewModelScope.launch {
            repository.sendMessage(
                GuardianRepository.DEFAULT_CONVERSATION,
                "PARENT",
                sessionName.first() ?: "Parent",
                body
            )
        }
    }

    fun markMessagesRead() {
        viewModelScope.launch {
            repository.markMessagesRead(GuardianRepository.DEFAULT_CONVERSATION, "PARENT")
        }
    }

    fun sendCommand(type: String, payload: String) {
        viewModelScope.launch { sendCommandNow(type, payload) }
    }

    private suspend fun sendCommandNow(type: String, payload: String, successMessage: String? = null) {
        val paired = devices.value.filter { it.paired && !it.revoked }
        val device = paired.firstOrNull { it.deviceId == activeDeviceId.value }
            ?: paired.firstOrNull()
        // Stop/off commands always go through; everything else needs a
        // connected, online child device (buttons are disabled too).
        val alwaysAllowed = type in setOf("SCREEN_SHARE_STOP", "FLASHLIGHT_OFF")
        if (device == null) {
            _statusMessage.value = "No device connected"
            return
        }
        val online = device.lastSyncMillis > 0 &&
            System.currentTimeMillis() - device.lastSyncMillis < 10 * 60 * 1000
        if (!online && !alwaysAllowed) {
            _statusMessage.value = "Device offline"
            return
        }
        repository.sendCommand(device.deviceId, type, payload)
        _statusMessage.value = successMessage ?: "Sent"
    }

    // ---- Remote actions (all visible / approved on the child device) ----

    fun flashlight(on: Boolean) {
        viewModelScope.launch {
            sendCommandNow(
                if (on) "FLASHLIGHT_ON" else "FLASHLIGHT_OFF",
                if (on) "on" else "off",
                if (on) "Flashlight on" else "Flashlight off"
            )
        }
    }

    fun requestScreenshot() {
        viewModelScope.launch {
            sendCommandNow("SCREENSHOT_REQUEST", "screenshot", "Screenshot requested")
        }
    }

    /** [camera] is "front" or "back" — sent as the command payload. */
    fun requestPhoto(camera: String = "back") {
        val facing = if (camera.equals("front", ignoreCase = true)) "front" else "back"
        viewModelScope.launch {
            sendCommandNow("PHOTO_REQUEST", facing, "Photo requested ($facing camera)")
        }
    }

    /** [camera] is "front" or "back" — sent as the command payload. */
    fun requestVideo(camera: String = "back") {
        val facing = if (camera.equals("front", ignoreCase = true)) "front" else "back"
        viewModelScope.launch {
            sendCommandNow("VIDEO_REQUEST", facing, "Video requested ($facing camera)")
        }
    }

    fun requestGallerySync() {
        viewModelScope.launch {
            sendCommandNow("GALLERY_SYNC", "gallery", "Gallery sync requested")
        }
    }

    fun requestScreenShare() {
        viewModelScope.launch {
            sendCommandNow("SCREEN_SHARE_REQUEST", "screen", "Screen share requested")
        }
    }

    fun stopScreenShare() {
        viewModelScope.launch {
            sendCommandNow("SCREEN_SHARE_STOP", "stop", "Screen share stopped")
        }
    }

    /** Approval-dialog companion to callEngine.startCall(). */
    fun requestCall() {
        viewModelScope.launch {
            sendCommandNow("CALL_REQUEST", "call", "Calling…")
        }
    }

    fun setParentPhone(number: String) =
        viewModelScope.launch { repository.preferences.setParentPhone(number.trim()) }

    /**
     * Ask the child phone to call [number]. The child always sees a
     * "Parent wants you to call <number>" dialog and the dialer opens
     * prefilled — the child presses Call themselves. Never silent dialing.
     */
    fun requestDial(number: String) {
        val cleaned = number.filter { it.isDigit() || it == '+' }
        if (!cleaned.matches(Regex("^\\+?[0-9]{3,15}$"))) {
            _statusMessage.value = "Enter a valid phone number (digits, optional + at the start)."
            return
        }
        viewModelScope.launch {
            sendCommandNow("DIAL_REQUEST", cleaned, "Call requested")
        }
    }

    fun openChildApp(packageName: String, label: String) {
        viewModelScope.launch {
            sendCommandNow("OPEN_APP", "$packageName|$label", "Opening $label")
        }
    }

    fun requestGalleryDownload(item: GalleryItem) {
        viewModelScope.launch {
            val tooLarge = item.sizeBytes > 8L * 1024 * 1024
            sendCommandNow(
                "GALLERY_DOWNLOAD",
                "${item.mediaStoreId}|${if (item.isVideo) 1 else 0}|${item.displayName}|" +
                    "${item.mimeType}|${item.sizeBytes}",
                if (tooLarge) "File over 8 MB — cannot download" else "Download requested"
            )
        }
    }

    /** Saves a command result (screenshot/photo/video/gallery file) to Downloads. */
    fun downloadResult(url: String, displayName: String, mimeType: String) {
        viewModelScope.launch {
            _statusMessage.value = "Downloading…"
            _statusMessage.value = repository.downloadMediaToDownloads(appContext, url, displayName, mimeType)
        }
    }

    /** Loads a screenshot/photo result bitmap from a firestore:// or https:// reference. */
    suspend fun loadResultBitmap(reference: String): android.graphics.Bitmap? =
        repository.loadMediaBitmap(reference)

    // ---- Folder actions ----

    /** Downsampled Folder thumbnail, cached by reference. */
    suspend fun loadFolderThumbnail(reference: String): android.graphics.Bitmap? {
        thumbnailCache.get(reference)?.let { return it }
        val bitmap = repository.loadMediaBitmap(reference, maxDimension = 512)
        if (bitmap != null) thumbnailCache.put(reference, bitmap)
        return bitmap
    }

    /** Full-size Folder image for the viewer. */
    suspend fun loadFolderImage(reference: String): android.graphics.Bitmap? =
        repository.loadMediaBitmap(reference)

    /** Resolves a Folder video/voice item to a cache file for playback. */
    suspend fun resolveFolderFile(entry: FolderEntry): Result<File> =
        repository.resolveMediaToCacheFile(appContext, entry.reference, entry.name)

    fun refreshFolder() {
        repository.refreshFolderMedia()
    }

    /**
     * Deletes a Folder item: hides it locally right away, then deletes the
     * transfer chunks + metadata in Firestore. If the cloud delete fails
     * the item stays hidden on this phone and the error is shown.
     */
    fun deleteFolderEntry(entry: FolderEntry) {
        viewModelScope.launch {
            val hidden = repository.preferences.hiddenFolderIds.first() +
                setOf(entry.fileId, entry.reference, entry.key)
            repository.preferences.setHiddenFolderIds(hidden)
            thumbnailCache.remove(entry.reference)
            // Cloud delete is best-effort and silent: legacy transfers
            // with a missing/foreign ownerUid are denied by the rules,
            // so failures queue a quiet retry instead of showing a raw
            // PERMISSION_DENIED banner. Local hide always succeeds.
            val result = repository.deleteFolderMedia(entry.reference)
            if (result.isFailure && entry.fileId.isNotBlank()) {
                repository.queueCloudDelete("file_transfers", entry.fileId)
            }
            _statusMessage.value = "Deleted"
        }
    }

    fun sendVoice(file: File, durationSec: Int) {
        viewModelScope.launch {
            _statusMessage.value = repository.sendVoiceMessage(
                GuardianRepository.DEFAULT_CONVERSATION,
                "PARENT",
                sessionName.first() ?: "Parent",
                file,
                durationSec
            )
        }
    }

    fun markAlertRead(id: Long) {
        viewModelScope.launch { repository.markAlertRead(id) }
    }

    fun markAllAlertsRead() {
        viewModelScope.launch { repository.markAllAlertsRead() }
    }

    fun deleteAlert(id: Long) {
        viewModelScope.launch { repository.deleteAlert(id) }
    }

    fun clearAllAlerts() {
        viewModelScope.launch { repository.clearAllAlerts() }
    }

    // ---- Command history cleanup ----
    // Seen completed/failed results hide from history on next launch;
    // failed also auto-expire after 24h. Pending/Processing untouched,
    // Folder media unaffected (repository.folderCommands).

    fun markCommandHistorySeen() {
        viewModelScope.launch { repository.markCommandsSeen(commands.value) }
    }

    fun markFolderResultsSeen() {
        viewModelScope.launch {
            repository.markCommandsSeen(
                repository.folderCommands.first()
                    .filter { it.type in MEDIA_COMMAND_TYPES }
            )
        }
    }

    fun deleteCommandHistory(command: RemoteCommand) {
        _clearedCommandKeys.value = _clearedCommandKeys.value + commandKey(command)
        viewModelScope.launch {
            repository.deleteCommandHistory(command)
            _statusMessage.value = "Removed"
        }
    }

    /**
     * Clears command history including pending rows: keys are hidden
     * from the UI at once, then the repository clear runs (extended to
     * pending in the data layer). Folder files are not deleted.
     */
    fun clearCommandHistory() {
        _clearedCommandKeys.value = _clearedCommandKeys.value +
            commands.value.map { commandKey(it) } +
            folderCommands.value.map { commandKey(it) }
        viewModelScope.launch {
            repository.clearCommandHistory()
            _statusMessage.value = "History cleared"
        }
    }

    // ---- Files ----

    fun addSharedFile(file: SharedFile) {
        viewModelScope.launch { repository.addSharedFile(file) }
    }

    fun deleteSharedFile(file: SharedFile) {
        viewModelScope.launch {
            File(file.localPath).delete()
            repository.deleteSharedFile(file)
        }
    }

    // ---- Settings / sync ----

    fun setDarkMode(value: Boolean) = viewModelScope.launch { repository.preferences.setDarkMode(value) }
    fun setCloudSync(value: Boolean) = viewModelScope.launch { repository.preferences.setCloudSyncEnabled(value) }
    fun setBiometric(value: Boolean) = viewModelScope.launch { repository.preferences.setBiometricEnabled(value) }
    fun setLanguage(value: String) = viewModelScope.launch { repository.preferences.setLanguage(value) }
    fun setNotifications(value: Boolean) = viewModelScope.launch { repository.preferences.setNotificationsEnabled(value) }

    fun syncNow() {
        SyncScheduler.syncNow(appContext)
        refreshDevice()
        _statusMessage.value = "Syncing…"
    }

    fun showTestNotification() {
        NotificationHelper.showAlert(appContext, "Safenest", "Notifications on")
    }

    // ---- v1.3.0: appearance / device selection ----

    fun setThemeMode(mode: String) {
        val normalized = mode.lowercase()
        viewModelScope.launch {
            repository.preferences.setThemeMode(normalized)
            // Keep the legacy dark-mode flag in sync for any reader of it.
            when (normalized) {
                "dark" -> repository.preferences.setDarkMode(true)
                "light" -> repository.preferences.setDarkMode(false)
            }
        }
    }

    fun setSoundEnabled(value: Boolean) =
        viewModelScope.launch { repository.preferences.setSoundEnabled(value) }

    fun setVibrationEnabled(value: Boolean) =
        viewModelScope.launch { repository.preferences.setVibrationEnabled(value) }

    fun setActiveDevice(deviceId: String) =
        viewModelScope.launch { repository.preferences.setActiveDeviceId(deviceId) }

    /** The device the parent UI is currently managing (active, else first paired). */
    fun activeDevice(): PairedDevice? {
        val paired = devices.value.filter { it.paired && !it.revoked }
        val now = System.currentTimeMillis()
        fun online(d: PairedDevice) = d.lastSyncMillis > 0 &&
            now - d.lastSyncMillis < 10 * 60 * 1000
        val current = paired.firstOrNull { it.deviceId == activeDeviceId.value }
        if (current != null && (online(current) || paired.none { online(it) })) {
            return current
        }
        return paired.maxWithOrNull(
            compareBy<PairedDevice> { if (online(it)) 1 else 0 }
                .thenBy { it.lastSyncMillis }.thenBy { it.pairedAtMillis }
        ) ?: current
    }

    /** Removes hidden duplicate/legacy device rows (local + best-effort cloud). */
    fun cleanOldDevices() {
        viewModelScope.launch {
            val cleaned = repository.cleanHiddenDevices()
            _statusMessage.value = if (cleaned > 0) {
                "Old duplicate devices cleaned."
            } else {
                "No old devices to clean."
            }
        }
    }

    fun unlinkDevice(device: PairedDevice) {
        viewModelScope.launch {
            if (activeDeviceId.value == device.deviceId) {
                repository.preferences.setActiveDeviceId("")
            }
            repository.revokeDeviceAndLink(device.deviceId)
            repository.removeDevice(device)
            _statusMessage.value = "${device.deviceName} unlinked"
        }
    }

    // ---- v1.3.0: safety-rule config (encoding shared with the child app) ----
    // geofence_zones: lines "name|lat|lng|radiusM|arrival01|departure01"
    // study_schedule / bedtime_schedule / break_schedule: "HH:mm-HH:mm"
    // app_block: lines "package|HH:mm-HH:mm"; internet_pause: "on"/"off"
    // filter_categories: csv; blocked_domains: lines
    // reward_points / extra_minutes: int string; reward_redeem: minutes or ""

    fun rule(key: String): SafetyRule? = safetyRules.value.firstOrNull { it.ruleKey == key }

    fun saveRule(key: String, title: String, description: String, enabled: Boolean, value: String) {
        viewModelScope.launch {
            repository.upsertRule(SafetyRule(key, title, description, enabled, value))
        }
    }

    private suspend fun upsertRuleNow(
        key: String, title: String, description: String, enabled: Boolean, value: String
    ) = repository.upsertRule(SafetyRule(key, title, description, enabled, value))

    fun setSchedule(key: String, enabled: Boolean, range: String) {
        val (title, description) = when (key) {
            "study_schedule" -> "Study time" to "Focus apps only during study hours"
            "bedtime_schedule" -> "Bedtime schedule" to "Device winds down during bedtime hours"
            "break_schedule" -> "Break time" to "Scheduled break from screens"
            else -> key to "Schedule"
        }
        viewModelScope.launch {
            upsertRuleNow(key, title, description, enabled, range)
            if (key == "bedtime_schedule") {
                val start = range.substringBefore("-").trim()
                if (start.matches(Regex("\\d{2}:\\d{2}"))) {
                    repository.preferences.setBedtime(start)
                    upsertRuleNow("bedtime", "Bedtime", "Device winds down at the set bedtime", enabled, start)
                }
            }
            _statusMessage.value = "$title ${if (enabled) "on ($range)" else "off"}."
        }
    }

    /** Adds/replaces (range != null) or removes (range == null) a scheduled app block. */
    fun setAppBlock(packageName: String, label: String, range: String?) {
        viewModelScope.launch {
            val lines = rule("app_block")?.value.orEmpty().lines()
                .map { it.trim() }.filter { it.isNotBlank() }
                .filter { it.substringBefore("|") != packageName }
                .toMutableList()
            if (range != null) lines.add("$packageName|$range")
            upsertRuleNow(
                "app_block", "Scheduled app blocks",
                "Apps blocked during the listed hours", lines.isNotEmpty(), lines.joinToString("\n")
            )
            _statusMessage.value = if (range != null) {
                "$label blocked $range"
            } else {
                "$label unblocked"
            }
        }
    }

    fun setInternetPause(on: Boolean) {
        viewModelScope.launch {
            upsertRuleNow(
                "internet_pause", "Internet pause",
                "Parent paused internet access on the child device", on, if (on) "on" else "off"
            )
            sendCommandNow(
                "INTERNET_PAUSE", if (on) "on" else "off",
                if (on) "Internet paused" else "Internet resumed"
            )
        }
    }

    fun setFilter(categories: List<String>, domains: List<String>) {
        viewModelScope.launch {
            upsertRuleNow(
                "filter_categories", "Website filter categories",
                "Categories filtered on the child device",
                categories.isNotEmpty(), categories.joinToString(",")
            )
            upsertRuleNow(
                "blocked_domains", "Blocked websites",
                "Websites blocked on the child device",
                domains.isNotEmpty(), domains.joinToString("\n")
            )
            _statusMessage.value = "Filter saved"
        }
    }

    fun addSafeZone(
        name: String, latitude: Double, longitude: Double, radiusMeters: Int,
        arrivalAlert: Boolean, departureAlert: Boolean
    ) {
        val cleanName = name.replace("|", " ").replace("\n", " ").trim()
        if (cleanName.isBlank()) {
            _statusMessage.value = "Give the safe zone a name first."
            return
        }
        viewModelScope.launch {
            val lines = rule("geofence_zones")?.value.orEmpty().lines()
                .map { it.trim() }.filter { it.isNotBlank() }
                .filter { !it.substringBefore("|").equals(cleanName, ignoreCase = true) }
                .toMutableList()
            lines.add(
                "$cleanName|$latitude|$longitude|${radiusMeters.coerceIn(50, 5000)}|" +
                    "${if (arrivalAlert) 1 else 0}|${if (departureAlert) 1 else 0}"
            )
            upsertRuleNow(
                "geofence_zones", "Safe zones",
                "Arrival and departure alerts for saved places", true, lines.joinToString("\n")
            )
            _statusMessage.value = "Safe zone \"$cleanName\" saved."
        }
    }

    fun removeSafeZone(name: String) {
        viewModelScope.launch {
            val lines = rule("geofence_zones")?.value.orEmpty().lines()
                .map { it.trim() }.filter { it.isNotBlank() }
                .filter { !it.substringBefore("|").equals(name, ignoreCase = true) }
            upsertRuleNow(
                "geofence_zones", "Safe zones",
                "Arrival and departure alerts for saved places",
                lines.isNotEmpty(), lines.joinToString("\n")
            )
            _statusMessage.value = "Safe zone \"$name\" removed."
        }
    }

    // ---- v1.3.0: rewards ----

    fun rewardPoints(): Int = rule("reward_points")?.value?.toIntOrNull() ?: 0

    fun awardPoints(points: Int) {
        if (points == 0) return
        viewModelScope.launch {
            val total = (rewardPoints() + points).coerceAtLeast(0)
            upsertRuleNow(
                "reward_points", "Reward points",
                "Points earned for good habits", true, total.toString()
            )
            _statusMessage.value = if (points > 0) {
                "+$points points awarded. Balance: $total."
            } else {
                "$points points adjusted. Balance: $total."
            }
        }
    }

    /** Approves a pending redeem request: grants the requested extra minutes. */
    fun approveRedeem() {
        viewModelScope.launch {
            val minutes = rule("reward_redeem")?.value?.toIntOrNull() ?: 0
            if (minutes <= 0) {
                _statusMessage.value = "No redeem request"
                return@launch
            }
            val extra = (rule("extra_minutes")?.value?.toIntOrNull() ?: 0) + minutes
            upsertRuleNow(
                "extra_minutes", "Extra screen time",
                "Bonus minutes granted by the parent", true, extra.toString()
            )
            upsertRuleNow(
                "reward_redeem", "Redeem request",
                "Extra minutes requested with reward points", false, ""
            )
            _statusMessage.value = "+$minutes minutes granted"
        }
    }

    fun rejectRedeem() {
        viewModelScope.launch {
            upsertRuleNow(
                "reward_redeem", "Redeem request",
                "Extra minutes requested with reward points", false, ""
            )
            _statusMessage.value = "Redeem declined"
        }
    }

    // ---- v1.3.0: weekly report (real data only) ----

    val weeklyReport: WeeklyReport
        get() {
            val week = _weekUsage.value
            val byDay = week.groupBy { it.dayStartMillis }
                .mapValues { (_, entries) -> entries.sumOf { it.foregroundMillis } / 60000 }
                .toSortedMap()
            val total = byDay.values.sum()
            val today = _todayUsage.value.sumOf { it.foregroundMillis } / 60000
            val byApp = week.groupBy { it.appLabel.ifBlank { it.packageName } }
                .mapValues { (_, entries) -> entries.sumOf { it.foregroundMillis } / 60000 }
            val mostUsed = byApp.maxByOrNull { it.value }
            val limit = dailyLimitMinutes.value
            val weekAlerts = alerts.value.filter {
                it.createdAtMillis >= System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
            }
            val locations = recentLocations.value
            val summary = buildString {
                append("Safenest weekly report\n")
                append("Screen time (last 7 days): ${total / 60}h ${total % 60}m")
                append(" • Today: ${today / 60}h ${today % 60}m")
                append(" • Daily limit: ${limit / 60}h ${limit % 60}m\n")
                if (mostUsed != null && mostUsed.value > 0) {
                    append("Most used: ${mostUsed.key} (${mostUsed.value / 60}h ${mostUsed.value % 60}m)\n")
                }
                append("Alerts this week: ${weekAlerts.size}")
                append(" • Location updates recorded: ${locations.size}")
            }
            return WeeklyReport(
                weekTotalMinutes = total,
                todayMinutes = today,
                averageDailyMinutes = if (byDay.isEmpty()) 0 else total / byDay.size,
                dailyMinutes = byDay.entries.map { it.key to it.value },
                mostUsedApp = mostUsed?.key,
                mostUsedMinutes = mostUsed?.value ?: 0,
                alertCount = weekAlerts.size,
                importantAlertCount = weekAlerts.count { it.type == "SOS" || it.type == "SAFETY" },
                locationCount = locations.size,
                lastLocationMillis = locations.maxOfOrNull { it.recordedAtMillis } ?: 0L,
                limitMinutes = limit,
                daysOverLimit = byDay.values.count { limit > 0 && it > limit },
                summaryText = summary
            )
        }
}

/** Real weekly summary computed from usage, alerts and locations. */
data class WeeklyReport(
    val weekTotalMinutes: Long,
    val todayMinutes: Long,
    val averageDailyMinutes: Long,
    val dailyMinutes: List<Pair<Long, Long>>,
    val mostUsedApp: String?,
    val mostUsedMinutes: Long,
    val alertCount: Int,
    val importantAlertCount: Int,
    val locationCount: Int,
    val lastLocationMillis: Long,
    val limitMinutes: Int,
    val daysOverLimit: Int,
    val summaryText: String
)

/** Pending media rows leave the Folder UI after this long. */
const val PENDING_EXPIRY_MILLIS = 10_000L

/** Command types whose results belong in the Folder. */
val MEDIA_COMMAND_TYPES = setOf(
    "SCREENSHOT_REQUEST", "PHOTO_REQUEST", "VIDEO_REQUEST", "GALLERY_DOWNLOAD"
)

private fun folderFileId(reference: String): String =
    reference.removePrefix("firestore://file_transfers/")
        .substringBefore('/').substringBefore('?').trim()

/**
 * Merges completed transfers with media command results. A command result
 * whose fileId/reference already has a transfer entry only fills in the
 * device/command link; a result with no transfer metadata (legacy) still
 * appears, so nothing received is ever missing from the Folder.
 */
fun mergeFolderEntries(
    transfers: List<FolderMediaItem>,
    commandList: List<RemoteCommand>,
    hiddenIds: Set<String>
): List<FolderEntry> {
    val byKey = LinkedHashMap<String, FolderEntry>()
    for (item in transfers) {
        if (item.fileId in hiddenIds || item.reference in hiddenIds) continue
        byKey[item.fileId] = FolderEntry(
            key = item.fileId,
            fileId = item.fileId,
            reference = item.reference,
            name = item.name,
            kind = item.kind,
            mimeType = item.mimeType,
            sizeBytes = item.sizeBytes,
            createdAtMillis = item.createdAtMillis,
            deviceId = item.deviceId,
            commandRemoteId = item.commandRemoteId
        )
    }
    for (command in commandList) {
        if (command.type !in MEDIA_COMMAND_TYPES) continue
        val reference = command.resultUrl.trim()
        if (reference.isBlank()) continue
        val fileId = folderFileId(reference).ifBlank { reference }
        if (fileId in hiddenIds || reference in hiddenIds) continue
        val existing = byKey[fileId]
        if (existing != null) {
            if (existing.deviceId.isBlank() || existing.commandRemoteId.isBlank()) {
                byKey[fileId] = existing.copy(
                    deviceId = existing.deviceId.ifBlank { command.deviceId },
                    commandRemoteId = existing.commandRemoteId.ifBlank { command.remoteId }
                )
            }
            continue
        }
        val payloadParts = command.payload.split("|")
        val isGalleryVideo = command.type == "GALLERY_DOWNLOAD" &&
            payloadParts.getOrNull(1) == "1"
        val kind = when (command.type) {
            "SCREENSHOT_REQUEST" -> "screenshot"
            "PHOTO_REQUEST" -> "photo"
            "VIDEO_REQUEST" -> "video"
            else -> "gallery"
        }
        val mime = when {
            command.type == "GALLERY_DOWNLOAD" ->
                payloadParts.getOrNull(3)?.takeIf { it.isNotBlank() }
                    ?: if (isGalleryVideo) "video/mp4" else "image/jpeg"
            command.type == "VIDEO_REQUEST" -> "video/mp4"
            else -> "image/jpeg"
        }
        val name = when (command.type) {
            "SCREENSHOT_REQUEST" -> "screenshot-${command.createdAtMillis}.jpg"
            "PHOTO_REQUEST" -> "photo-${command.createdAtMillis}.jpg"
            "VIDEO_REQUEST" -> "video-${command.createdAtMillis}.mp4"
            else -> payloadParts.getOrNull(2)?.takeIf { it.isNotBlank() }
                ?: "gallery-${command.createdAtMillis}"
        }
        byKey[fileId] = FolderEntry(
            key = fileId,
            fileId = fileId,
            reference = reference,
            name = name,
            kind = kind,
            mimeType = mime,
            sizeBytes = 0L,
            createdAtMillis = command.updatedAtMillis.takeIf { it > 0 }
                ?: command.createdAtMillis,
            deviceId = command.deviceId,
            commandRemoteId = command.remoteId,
            fromCommandOnly = true
        )
    }
    return byKey.values.sortedByDescending { it.createdAtMillis }
}
