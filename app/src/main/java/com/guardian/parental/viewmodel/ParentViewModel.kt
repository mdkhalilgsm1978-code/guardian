package com.guardian.parental.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.core.call.GuardianCallEngine
import com.guardian.core.data.AppUsageRecord
import com.guardian.core.data.CallSignal
import com.guardian.core.data.GalleryItem
import com.guardian.core.data.GuardianRepository
import com.guardian.core.data.SharingFrame
import com.guardian.core.data.SyncedApp
import com.guardian.core.data.LocationRecord
import com.guardian.core.data.PairedDevice
import com.guardian.core.data.SafetyRule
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
import com.guardian.core.security.PasswordHasher
import com.guardian.core.sync.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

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
    val alerts = repository.alerts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val commands = repository.commands.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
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

    private val _pairingCode = MutableStateFlow<PairingManager.PairingCode?>(null)
    val pairingCode: StateFlow<PairingManager.PairingCode?> = _pairingCode.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val hasUsageAccess: Boolean get() = usageStatsProvider.hasUsageAccess()
    val hasLocationPermission: Boolean get() = locationProvider.hasPermission()

    init {
        refreshDevice()
        viewModelScope.launch { repository.seedDefaultRulesIfEmpty() }
        // No-op until a Firebase user is signed in; login/register start it too.
        repository.startLiveSync("PARENT")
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
                            cloud.isSuccess -> "Account created. A verification email was sent."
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
                    repository.preferences.setSession(normalizedEmail, name.trim())
                    repository.startLiveSync("PARENT")
                    onSuccess()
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
                    repository.preferences.setSession(normalizedEmail, account.displayName)
                    // Attempt live sync either way (no-op while signed out of Firebase).
                    repository.startLiveSync("PARENT")
                    _authMessage.value = cloudNote
                    onSuccess()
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
                        repository.preferences.setSession(normalizedEmail, displayName)
                        repository.startLiveSync("PARENT")
                        _authMessage.value = null
                        onSuccess()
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

    fun logout(onDone: () -> Unit) {
        viewModelScope.launch {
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

    fun generatePairingCode() {
        _pairingCode.value = pairingManager.generate()
    }

    /**
     * Approves pairing after the parent confirms the code shown on the child
     * device (or scanned). Creates the enrolled device record locally and
     * pushes it when Firebase is configured.
     */
    fun approvePairing(enteredCode: String, childDeviceName: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val current = _pairingCode.value
            val codeToCheck = if (current != null) enteredCode else enteredCode
            val valid = when {
                current != null -> pairingManager.validate(codeToCheck, current)
                else -> pairingManager.isWellFormed(enteredCode)
            }
            if (!valid) {
                onResult(false, "That code is invalid or expired. Generate a new code and try again.")
                return@launch
            }
            val info = deviceInfoProvider.current()
            val deviceId = GuardianRepository.newDeviceId()
            val device = PairedDevice(
                deviceId = deviceId,
                deviceName = childDeviceName.ifBlank { "Child device" },
                model = "Enrolled via pairing code",
                androidVersion = "",
                ownerParentId = sessionEmail.first() ?: "local-parent",
                paired = true,
                revoked = false,
                batteryPercent = info.batteryPercent,
                networkType = info.networkType,
                lastSyncMillis = System.currentTimeMillis(),
                pairedAtMillis = System.currentTimeMillis()
            )
            repository.saveDevice(device)
            repository.addAlert("SYNC", "Device paired", "${device.deviceName} was paired with Guardian Parent.")
            if (firebaseConfigured) {
                repository.firebase.pushDocument(
                    "device_pairs", deviceId,
                    mapOf(
                        "deviceId" to deviceId,
                        "deviceName" to device.deviceName,
                        "ownerUid" to (repository.firebase.currentUid() ?: ""),
                        "paired" to true,
                        "revoked" to false,
                        "pairedAtMillis" to device.pairedAtMillis
                    )
                )
            } else {
                repository.queueSync("DEVICE_PAIRED", deviceId)
            }
            _pairingCode.value = null
            onResult(
                true,
                if (firebaseConfigured) {
                    "Device paired. Live data will sync through Firebase."
                } else {
                    "Device paired locally. Add Firebase configuration to sync live data between phones."
                }
            )
        }
    }

    fun removeDevice(device: PairedDevice) {
        viewModelScope.launch {
            repository.removeDevice(device)
            _statusMessage.value = "${device.deviceName} removed."
        }
    }

    fun revokeDevice(device: PairedDevice) {
        viewModelScope.launch {
            repository.revokeDevice(device.deviceId)
            repository.addAlert("SAFETY", "Access revoked", "Access for ${device.deviceName} was revoked.")
            _statusMessage.value = "Access revoked for ${device.deviceName}. It can no longer sync."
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
                "Screenshot requested. The child device must approve it; the image then " +
                    "appears in Remote commands history."
            )
        }
    }

    fun requestPhoto() {
        viewModelScope.launch {
            sendCommandNow(
                "PHOTO_REQUEST", "Parent requested a photo",
                "Photo requested. The child device must approve it and take the photo; " +
                    "it then appears in Remote commands history."
            )
        }
    }

    fun requestVideo() {
        viewModelScope.launch {
            sendCommandNow(
                "VIDEO_REQUEST", "Parent requested a video",
                "Video requested. The child device must approve it and record the video; " +
                    "it then appears in Remote commands history for download."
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
                "Asked the child device to open $label. The child sees a notification " +
                    "and may need to tap it for the app to open."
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
                        "approve it; when the upload finishes it appears in Remote commands " +
                        "history with a Download button."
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
        return paired.firstOrNull { it.deviceId == activeDeviceId.value } ?: paired.firstOrNull()
    }

    fun unlinkDevice(device: PairedDevice) {
        viewModelScope.launch {
            if (activeDeviceId.value == device.deviceId) {
                repository.preferences.setActiveDeviceId("")
            }
            repository.removeDevice(device)
            _statusMessage.value = "${device.deviceName} unlinked from Guardian Parent."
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
