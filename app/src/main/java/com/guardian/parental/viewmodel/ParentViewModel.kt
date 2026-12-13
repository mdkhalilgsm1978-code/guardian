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
import com.guardian.core.device.DeviceActions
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
import com.guardian.core.update.UpdateInfo
import com.guardian.core.sync.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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
    val firebaseStatus: String get() = repository.firebase.statusText

    val devices = repository.devices.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** Hidden duplicate/legacy device rows ("Clean old devices" button). */
    val hiddenDeviceCount = repository.hiddenDeviceCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val alerts = repository.alerts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val commands = repository.commands.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    /** Folder/Gallery view of commands (media results survive history cleanup). */
    val folderCommands = repository.folderCommands
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sharedFiles = repository.sharedFiles.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val safetyRules = repository.safetyRules.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val latestLocation = repository.latestLocation.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val recentLocations = repository.recentLocations.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val pendingSyncCount = repository.pendingSyncCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val messages = repository.messages(GuardianRepository.DEFAULT_CONVERSATION)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val galleryItems = repository.galleryItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<GalleryItem>())
    val syncedApps = repository.syncedApps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<SyncedApp>())
    val sharingFrame: StateFlow<SharingFrame?> = repository.sharingFrame
    val incomingCall: StateFlow<CallSignal?> = repository.incomingCall
    /** Standing consent toggles set on the child device (synced via device_status). */
    val remoteToggles: StateFlow<Map<String, Boolean>> = repository.remoteToggles

    // ---- Folder: every received screenshot/photo/video/voice/gallery file ----
    val folderLoading: StateFlow<Boolean> = repository.folderLoading
    val folderError: StateFlow<String?> = repository.folderError

    /**
     * Completed file_transfers (ownerUid == parent) merged with media
     * command results, deduped by fileId/reference, minus locally hidden
     * (deleted) ids. Newest first.
     */
    val folderEntries: StateFlow<List<FolderEntry>> = combine(
        repository.folderMedia,
        repository.folderCommands,
        repository.preferences.hiddenFolderIds
    ) { transfers, commandList, hiddenIds ->
        mergeFolderEntries(transfers, commandList, hiddenIds)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Failed media commands, shown in the Folder with their error. */
    val failedMediaCommands: StateFlow<List<RemoteCommand>> = repository.folderCommands
        .map { list ->
            list.filter { it.type in MEDIA_COMMAND_TYPES && it.status == "Failed" }
                .sortedByDescending { it.updatedAtMillis }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Media commands still waiting/running (Folder "in progress"). */
    val pendingMediaCommands: StateFlow<List<RemoteCommand>> = repository.folderCommands
        .map { list ->
            list.filter {
                it.type in MEDIA_COMMAND_TYPES &&
                    (it.status == "Pending" || it.status == "Processing")
            }.sortedByDescending { it.createdAtMillis }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Real WebRTC audio call engine (signaling via Firestore). */
    val callEngine = GuardianCallEngine(application.applicationContext, repository.firebase, myRole = "PARENT")
    val callState = callEngine.state

    val sessionEmail = repository.preferences.sessionEmail
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val sessionName = repository.preferences.sessionName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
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

    private val _pairingCode = MutableStateFlow<PairingManager.PairingCode?>(null)
    val pairingCode: StateFlow<PairingManager.PairingCode?> = _pairingCode.asStateFlow()

    /** Parent email shown next to the pairing code for the child to enter. */
    val pairingEmail: String
        get() = repository.firebase.currentEmail() ?: sessionEmail.value ?: ""

    /** Plain disconnect/settings PIN code, shown once after generating. */
    private val _disconnectCode = MutableStateFlow<PairingManager.PairingCode?>(null)
    val disconnectCode: StateFlow<PairingManager.PairingCode?> = _disconnectCode.asStateFlow()
    val disconnectCodeExpiry: StateFlow<Long> = repository.disconnectCodeExpiry

    /** Parent-controlled child settings (synced remote_config). */
    val remoteConfig: StateFlow<Map<String, Boolean>> = repository.remoteConfig

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val hasUsageAccess: Boolean get() = usageStatsProvider.hasUsageAccess()
    val hasLocationPermission: Boolean get() = locationProvider.hasPermission()

    init {
        refreshDevice()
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
            val email = repository.firebase.currentEmail()
            if (!email.isNullOrBlank() &&
                repository.firebase.isEmailVerified() == false
            ) {
                // Reload first: the cached flag may be stale if they
                // verified in their mail app since last launch.
                val verified = repository.firebase.reloadEmailVerified().getOrNull()
                if (verified == false) {
                    _emailVerificationEmail.value = email
                    _emailVerificationMessage.value =
                        "Verification link sent to $email. Open your email, " +
                            "tap the link, then tap \"I verified\"."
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
        val unverified = cloudEmail.equals(email, ignoreCase = true) &&
            repository.firebase.isEmailVerified() == false
        if (unverified) {
            _emailVerificationEmail.value = email
            val sent = repository.firebase.sendEmailVerification()
            _emailVerificationMessage.value = if (sent.isSuccess) {
                "Verification link sent to $email. Open your email, " +
                    "tap the link, then tap \"I verified\"."
            } else {
                "Could not send the verification email " +
                    "(${sent.exceptionOrNull()?.message ?: "unknown error"}). " +
                    "Tap Resend to try again."
            }
            _authMessage.value = null
        } else {
            _emailVerificationEmail.value = null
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
                    _emailVerificationEmail.value = null
                    _emailVerificationMessage.value = null
                    _authMessage.value = null
                    repository.startLiveSync("PARENT")
                    onVerified()
                }
                result.isFailure -> _emailVerificationMessage.value =
                    "Could not check yet (${result.exceptionOrNull()?.message ?: "network error"}). " +
                        "Check your connection and tap \"I verified\" again."
                else -> _emailVerificationMessage.value =
                    "Not verified yet. Open the email we sent to " +
                        "${_emailVerificationEmail.value ?: "you"}, tap the link, " +
                        "then tap \"I verified\"."
            }
        }
    }

    fun resendVerificationEmail() {
        viewModelScope.launch {
            val email = _emailVerificationEmail.value ?: repository.firebase.currentEmail()
            val result = repository.firebase.sendEmailVerification()
            _emailVerificationMessage.value = if (result.isSuccess) {
                "Verification link sent to ${email ?: "your email"}. Open your " +
                    "email, tap the link, then tap \"I verified\"."
            } else {
                "Could not resend (${result.exceptionOrNull()?.message ?: "unknown error"}). " +
                    "Wait a minute and try again."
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
                    _authMessage.value = "An account with this email already exists on this device. Log in instead."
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
                                        "This email already had a Guardian account, so you were signed in instead."
                                    } else {
                                        "This email is already registered. Log in with its password " +
                                            "(cloud sign-in failed: ${signIn.exceptionOrNull()?.message})."
                                    }
                                } else {
                                    "Local account created. Cloud registration failed: $error"
                                }
                            }
                        }
                    } else {
                        _authMessage.value = "Local account created. Firebase is not configured, so this account lives on this device."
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
                            cloudNote = "Signed in on this device. Cloud sign-in failed: " +
                                "${cloud.exceptionOrNull()?.message}. Live sync will start once " +
                                "the cloud sign-in succeeds."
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
                        _authMessage.value = "No account found for this email. Cloud sign-in " +
                            "failed: ${cloud.exceptionOrNull()?.message}. Create an account first " +
                            "if you have not registered yet."
                    }
                }
                else -> _authMessage.value =
                    "No account found for this email on this device. Create an account first."
            }
        }
    }

    fun forgotPassword(email: String) {
        viewModelScope.launch {
            val normalizedEmail = email.trim().lowercase()
            if (firebaseConfigured) {
                val result = repository.firebase.sendPasswordReset(normalizedEmail)
                _authMessage.value = if (result.isSuccess) {
                    "Password reset email sent to $normalizedEmail."
                } else {
                    "Could not send reset email: ${result.exceptionOrNull()?.message}"
                }
            } else {
                _authMessage.value =
                    "Firebase is not configured, so email reset is unavailable. " +
                    "Use \"Reset local password\" below to set a new password for the account stored on this device."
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
                    _authMessage.value = "Local password updated. Log in with the new password."
                    onSuccess()
                }
            }
        }
    }

    fun sendVerificationEmail() {
        viewModelScope.launch {
            val result = repository.firebase.sendEmailVerification()
            _statusMessage.value = if (result.isSuccess) {
                "Verification email sent."
            } else {
                result.exceptionOrNull()?.message ?: "Could not send verification email."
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
                onResult(true, "App-lock PIN removed. Guardian Parent will open without a PIN.")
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
                "App-lock PIN saved. Guardian Parent will ask for it when " +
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
            onResult(true, "PIN reset. Use your new PIN to unlock Guardian.")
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
     * manual checks report success/failure in [updateMessage].
     */
    fun checkForUpdate(manual: Boolean) {
        if (_updateChecking.value) return
        _updateChecking.value = true
        if (manual) _updateMessage.value = "Checking for updates…"
        viewModelScope.launch {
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
                    ) {
                        "Guardian ${info.tag} is available (you have " +
                            "v$appVersionName). Tap Download to get Guardian.apk."
                    } else {
                        "Guardian is up to date (v$appVersionName)."
                    }
                }
            }.onFailure { error ->
                if (manual) {
                    _updateMessage.value = error.message
                        ?: "Could not check for updates."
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
            _statusMessage.value =
                "Access revoked for ${device.deviceName}. The child phone now shows disconnected " +
                    "and can no longer sync."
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
                "Child setting saved. It applies on the child phone automatically."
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
                    "Disconnect code generated. Keep it private — the child phone " +
                        "will ask for it to disconnect or change locked settings."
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
                    "Location permission is not granted on this device."
                } else {
                    "Location unavailable right now. Try again outdoors or with GPS on."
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
                "$label marked restricted. Enforcement uses Android parental-control mechanisms on the child device."
            } else {
                "$label restriction removed."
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
        val deviceId = paired.firstOrNull { it.deviceId == activeDeviceId.value }?.deviceId
            ?: paired.firstOrNull()?.deviceId ?: "unpaired"
        repository.sendCommand(deviceId, type, payload)
        _statusMessage.value = when {
            !firebaseConfigured ->
                "Command saved as Pending and queued. It will be delivered when Firebase sync is configured."
            successMessage != null -> successMessage
            else -> "Command sent. It stays Pending until the child device confirms — " +
                "every action is visible on the child device."
        }
    }

    // ---- Remote actions (all visible / approved on the child device) ----

    fun flashlight(on: Boolean) {
        viewModelScope.launch {
            sendCommandNow(
                if (on) "FLASHLIGHT_ON" else "FLASHLIGHT_OFF",
                if (on) "Parent turned the flashlight on" else "Parent turned the flashlight off",
                if (on) {
                    "Flashlight-on request sent. The child device shows a notification with a stop button."
                } else {
                    "Flashlight-off request sent to the child device."
                }
            )
        }
    }

    fun requestScreenshot() {
        viewModelScope.launch {
            sendCommandNow(
                "SCREENSHOT_REQUEST", "Parent requested a screenshot",
                "Screenshot requested. If auto-approve is on, Android's screen-capture " +
                    "prompt shows on the child phone; the image then arrives in Folder."
            )
        }
    }

    fun requestPhoto() {
        viewModelScope.launch {
            sendCommandNow(
                "PHOTO_REQUEST", "Parent requested a photo",
                "Photo requested. The visible Guardian camera opens on the child phone " +
                    "(3-second countdown if auto-approve is on); the photo arrives in Folder."
            )
        }
    }

    fun requestVideo() {
        viewModelScope.launch {
            sendCommandNow(
                "VIDEO_REQUEST", "Parent requested a video",
                "Video requested. The visible Guardian camera opens on the child phone " +
                    "(about 10 seconds if auto-approve is on); the video arrives in Folder."
            )
        }
    }

    fun requestGallerySync() {
        viewModelScope.launch {
            sendCommandNow(
                "GALLERY_SYNC", "Parent requested a gallery index sync",
                "Gallery sync requested. The child device shares its photo/video index " +
                    "(thumbnails only) if media permission was granted there."
            )
        }
    }

    fun requestScreenShare() {
        viewModelScope.launch {
            sendCommandNow(
                "SCREEN_SHARE_REQUEST", "Parent requested screen sharing",
                "Screen-sharing request sent. The child device must approve it and accept " +
                    "Android's sharing dialog before anything is shown."
            )
        }
    }

    fun stopScreenShare() {
        viewModelScope.launch {
            sendCommandNow(
                "SCREEN_SHARE_STOP", "Parent stopped screen sharing",
                "Stop request sent to the child device."
            )
        }
    }

    /** Approval-dialog companion to callEngine.startCall(). */
    fun requestCall() {
        viewModelScope.launch {
            sendCommandNow(
                "CALL_REQUEST", "Parent is calling",
                "Calling… the child device sees an incoming-call approval dialog."
            )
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
            sendCommandNow(
                "DIAL_REQUEST", cleaned,
                "Call request sent. The child phone shows \"Parent wants you to call $cleaned\" " +
                    "and the dialer opens prefilled — the child presses Call themselves."
            )
        }
    }

    fun openChildApp(packageName: String, label: String) {
        viewModelScope.launch {
            sendCommandNow(
                "OPEN_APP", "$packageName|$label",
                "Asked the child device to open $label. If auto-approve is " +
                    "off, it waits in Approvals on the child phone."
            )
        }
    }

    fun requestGalleryDownload(item: GalleryItem) {
        viewModelScope.launch {
            val tooLarge = item.sizeBytes > 8L * 1024 * 1024
            sendCommandNow(
                "GALLERY_DOWNLOAD",
                "${item.mediaStoreId}|${if (item.isVideo) 1 else 0}|${item.displayName}|" +
                    "${item.mimeType}|${item.sizeBytes}",
                if (tooLarge) {
                    "\"${item.displayName}\" is over 8 MB. Without Firebase Storage " +
                        "(Blaze billing), files transfer through Firestore with an 8 MB " +
                        "limit, so the child device will refuse this download."
                } else {
                    "Download requested for \"${item.displayName}\". The child device must " +
                        "approve it; when the upload finishes it arrives in Folder."
                }
            )
        }
    }

    /** Saves a command result (screenshot/photo/video/gallery file) to Downloads. */
    fun downloadResult(url: String, displayName: String, mimeType: String) {
        viewModelScope.launch {
            _statusMessage.value = "Downloading $displayName…"
            _statusMessage.value = repository.downloadMediaToDownloads(appContext, url, displayName, mimeType)
        }
    }

    /** Loads a screenshot/photo result bitmap from a firestore:// or https:// reference. */
    suspend fun loadResultBitmap(reference: String): android.graphics.Bitmap? =
        repository.loadMediaBitmap(reference)

    // ---- Folder actions ----

    private val thumbnailCache =
        android.util.LruCache<String, android.graphics.Bitmap>(48)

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
            _statusMessage.value = "Deleted \"${entry.name}\" from Folder."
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
        viewModelScope.launch {
            repository.deleteCommandHistory(command)
            _statusMessage.value = "Removed from command history."
        }
    }

    fun clearCommandHistory() {
        viewModelScope.launch {
            repository.clearCommandHistory()
            _statusMessage.value =
                "Command history cleared. Folder files were not deleted."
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
        _statusMessage.value = if (firebaseConfigured) {
            "Sync started in the background."
        } else {
            "Sync queued. Firebase is not configured, so events stay safely on this device."
        }
    }

    fun showTestNotification() {
        NotificationHelper.showAlert(appContext, "Guardian", "Notifications are working on this device.")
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
            _statusMessage.value =
                "${device.deviceName} unlinked. The child phone now shows disconnected."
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
                "$label will be blocked $range on the child device."
            } else {
                "Scheduled block removed for $label."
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
                if (on) {
                    "Internet pause sent. It applies on the child device and stays visible there " +
                        "until you resume it."
                } else {
                    "Internet resume sent to the child device."
                }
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
            _statusMessage.value =
                "Website filter saved. Filtering runs on the child device after the child " +
                    "approves Guardian's filter (VPN) consent there."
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
                _statusMessage.value = "No redeem request is waiting."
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
            _statusMessage.value = "Redeem approved: +$minutes extra minutes today."
        }
    }

    fun rejectRedeem() {
        viewModelScope.launch {
            upsertRuleNow(
                "reward_redeem", "Redeem request",
                "Extra minutes requested with reward points", false, ""
            )
            _statusMessage.value = "Redeem request declined."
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
                append("Guardian weekly report\n")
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
