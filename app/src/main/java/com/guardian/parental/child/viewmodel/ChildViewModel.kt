package com.guardian.parental.child.viewmodel

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.core.call.CallPhase
import com.guardian.core.call.GuardianCallEngine
import com.guardian.core.data.CallSignal
import com.guardian.core.data.GuardianRepository
import com.guardian.core.data.LocationRecord
import com.guardian.core.data.PairedDevice
import com.guardian.core.data.RemoteCommand
import com.guardian.core.data.SafetyRule
import com.guardian.core.device.DeviceActions
import com.guardian.core.device.DeviceInfo
import com.guardian.core.device.DeviceInfoProvider
import com.guardian.core.device.InstalledAppsProvider
import com.guardian.core.device.LocationProvider
import com.guardian.core.device.UsageStatsProvider
import com.guardian.core.notifications.NotificationHelper
import com.guardian.core.pairing.PairingManager
import com.guardian.core.sync.SyncScheduler
import com.guardian.parental.child.service.ChildCommandBridge
import com.guardian.parental.child.service.ChildLockState
import com.guardian.parental.child.service.ChildRuleConfig
import com.guardian.parental.child.service.ChildSafetyChecks
import com.guardian.parental.child.service.FilterVpnService
import com.guardian.parental.child.service.GuardianService
import com.guardian.parental.child.service.ScreenShareService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class ChildViewModel @Inject constructor(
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

    /** Real WebRTC voice-call engine (mic only after explicit accept). */
    val callEngine = GuardianCallEngine(appContext, repository.firebase, "CHILD")
    val callState = callEngine.state
    val incomingCall: StateFlow<CallSignal?> = repository.incomingCall

    val devices = repository.devices.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val safetyRules = repository.safetyRules.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val alerts = repository.alerts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val commands = repository.commands.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val galleryItems = repository.galleryItems.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val latestLocation = repository.latestLocation.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val pendingSyncCount = repository.pendingSyncCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val messages = repository.messages(GuardianRepository.DEFAULT_CONVERSATION)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val darkMode = repository.preferences.darkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val locationSharingEnabled = repository.preferences.locationSharingEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val dailyLimitMinutes = repository.preferences.dailyLimitMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 180)
    val bedtime = repository.preferences.bedtime
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "21:30")
    val pairedParentName = repository.preferences.pairedParentName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val sessionEmail = repository.preferences.sessionEmail
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val cloudSyncEnabled = repository.preferences.cloudSyncEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val lastSyncMillis = repository.preferences.lastSyncMillis
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)
    val biometricEnabled = repository.preferences.biometricEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val notificationsEnabled = repository.preferences.notificationsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    /** "system" | "light" | "dark" (core keeps legacy darkMode in step). */
    val themeMode = repository.preferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "system")
    val language = repository.preferences.language
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "en")
    val soundEnabled = repository.preferences.soundEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val vibrationEnabled = repository.preferences.vibrationEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val filterVpnEnabled = repository.preferences.filterVpnEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val locationHistoryEnabled = repository.preferences.locationHistoryEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val parentPhone = repository.preferences.parentPhone
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Parent-configured rules, parsed (geofences, schedules, rewards…). */
    val ruleConfig: StateFlow<ChildRuleConfig> = repository.safetyRules
        .map { ChildRuleConfig.parse(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ChildRuleConfig())

    private val minuteTicker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(30_000L)
        }
    }

    /** Active bedtime/study lock, re-evaluated every 30 seconds. */
    val lockState: StateFlow<ChildLockState?> =
        combine(ruleConfig, minuteTicker) { config, now ->
            config.activeLock(ChildSafetyChecks.minuteOfDay(now))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _blockedAppsInUse = MutableStateFlow<List<String>>(emptyList())
    /** Restricted apps used recently inside their blocked window. */
    val blockedAppsInUse: StateFlow<List<String>> = _blockedAppsInUse.asStateFlow()

    // Standing consent toggles (all default OFF; child can change anytime).
    val remotePaused = repository.preferences.remotePaused
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val autoScreenshot = repository.preferences.autoScreenshot
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val autoPhotoVideo = repository.preferences.autoPhotoVideo
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val gallerySharing = repository.preferences.gallerySharing
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val flashlightControl = repository.preferences.flashlightControl
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val openAppControl = repository.preferences.openAppControl
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val screenShareAuto = repository.preferences.screenShareAuto
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val callAutoAnswer = repository.preferences.callAutoAnswer
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val backgroundConnection = repository.preferences.backgroundConnection
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    fun setBackgroundConnection(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setBackgroundConnection(enabled)
            if (enabled) {
                if (isSignedIn) GuardianService.start(appContext)
                _statusMessage.value =
                    "Background connection ON. Parent requests arrive instantly, even with the screen off."
            } else {
                GuardianService.stop(appContext)
                _statusMessage.value =
                    "Background connection OFF. Requests only arrive when Guardian is open " +
                        "(plus a check about every 15 minutes); screen-off instant features won't work."
            }
        }
    }

    private val _deviceInfo = MutableStateFlow<DeviceInfo?>(null)
    val deviceInfo: StateFlow<DeviceInfo?> = _deviceInfo.asStateFlow()

    private val _todayUsageMinutes = MutableStateFlow(0L)
    val todayUsageMinutes: StateFlow<Long> = _todayUsageMinutes.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    /** Email of the parent account this child app is signed in with, if any. */
    private val _signedInEmail = MutableStateFlow(repository.firebase.currentEmail())
    val signedInEmail: StateFlow<String?> = _signedInEmail.asStateFlow()
    val isSignedIn: Boolean get() = repository.firebase.currentUid() != null

    /** Remote command waiting for the child's explicit approval (never auto-run). */
    // Shared with GuardianService so screen-off requests appear here on wake.
    private val _pendingApproval = ChildCommandBridge.pendingApproval
    val pendingApproval: StateFlow<RemoteCommand?> = _pendingApproval.asStateFlow()

    private val _flashlightOn = MutableStateFlow(DeviceActions.flashlightOn)
    val flashlightOn: StateFlow<Boolean> = _flashlightOn.asStateFlow()

    private val _galleryStatus = MutableStateFlow<String?>(null)
    val galleryStatus: StateFlow<String?> = _galleryStatus.asStateFlow()

    /**
     * Auto-approved command that needs an ActivityResult launcher (system
     * screen-capture consent or system camera). ChildApp consumes this,
     * launches the system UI directly (skipping our approval dialog), then
     * calls [consumeAutoAction]. Android's own consent prompt still shows.
     */
    private val _autoAction = ChildCommandBridge.autoAction
    val autoAction: StateFlow<RemoteCommand?> = _autoAction.asStateFlow()

    fun consumeAutoAction() {
        _autoAction.value = null
    }

    val hasMicPermission: Boolean
        get() = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    val hasUsageAccess: Boolean get() = usageStatsProvider.hasUsageAccess()
    val hasLocationPermission: Boolean get() = locationProvider.hasPermission()
    val hasMediaPermission: Boolean get() = DeviceActions.hasMediaPermission(appContext)

    private var lastPublishMillis = 0L

    init {
        ChildCommandBridge.uiHandler = { command -> handleRemoteCommand(command) }
        refresh()
        viewModelScope.launch {
            repository.seedDefaultRulesIfEmpty()
            if (repository.preferences.deviceId.first().isNullOrBlank()) {
                repository.preferences.setDeviceId(GuardianRepository.newDeviceId())
            }
            if (isSignedIn) {
                startLiveSync()
                publishStatusAndApps(force = true)
                if (repository.preferences.backgroundConnection.first()) {
                    GuardianService.start(appContext)
                }
            }
        }
        observeIncomingCallForAutoAnswer()
        observeIncomingCallForWake()
        // v1.3.0 checks on app open, then once a minute while the UI lives
        // (GuardianService runs the same throttled checks in background).
        runSafetyChecks(force = true)
        viewModelScope.launch {
            // Restart the website filter if the child left it on and VPN
            // consent is still granted (prepare() == null).
            if (repository.preferences.filterVpnEnabled.first() &&
                !FilterVpnService.isRunning
            ) {
                if (android.net.VpnService.prepare(appContext) == null) {
                    FilterVpnService.start(appContext)
                } else {
                    // Consent was revoked in Android Settings: reflect reality.
                    repository.preferences.setFilterVpnEnabled(false)
                }
            }
            while (true) {
                delay(60_000L)
                runSafetyChecks(force = false)
            }
        }
    }

    /**
     * Battery / new-app / geofence / location-history / lock-reminder /
     * app-block checks. Throttling lives in [ChildSafetyChecks], shared
     * with the background service loop.
     */
    fun runSafetyChecks(force: Boolean) {
        viewModelScope.launch {
            try {
                val result = ChildSafetyChecks.runPeriodicChecks(
                    context = appContext,
                    repository = repository,
                    deviceInfoProvider = deviceInfoProvider,
                    locationProvider = locationProvider,
                    installedAppsProvider = installedAppsProvider,
                    force = force
                )
                _blockedAppsInUse.value = result.blockedAppsInUse
            } catch (e: Exception) {
                // Checks must never break the child UI.
            }
        }
    }

    private var lastAutoAnsweredCallId: String? = null

    /**
     * When Call auto-answer is ON (and remote features are not paused and mic
     * permission is already granted), answer a ringing parent call visibly.
     * Otherwise the incoming-call banner / approval dialog is used.
     */
    private fun observeIncomingCallForAutoAnswer() {
        viewModelScope.launch {
            incomingCall.collect { signal ->
                if (signal == null || signal.callId == lastAutoAnsweredCallId) return@collect
                if (!repository.preferences.callAutoAnswer.first()) return@collect
                if (repository.preferences.remotePaused.first()) return@collect
                if (!hasMicPermission) return@collect
                if (callState.value.phase != CallPhase.IDLE) return@collect
                lastAutoAnsweredCallId = signal.callId
                NotificationHelper.showAlert(
                    appContext, "Auto-answering parent call",
                    "You turned on Call auto-answer in Guardian Child. Open the app to mute or end the call."
                )
                val pending = _pendingApproval.value
                if (pending != null && (pending.type == "CALL_REQUEST" || pending.type == "CALL")) {
                    _pendingApproval.value = null
                    report(pending, "Completed", resultText = "Call auto-answered (standing consent ON).")
                }
                callEngine.acceptCall(signal.callId)
            }
        }
    }

    private var lastWakeCallId: String? = null

    /** Ringing parent call wakes the screen (full-screen notification). */
    private fun observeIncomingCallForWake() {
        viewModelScope.launch {
            incomingCall.collect { signal ->
                if (signal == null || signal.callId == lastWakeCallId) return@collect
                lastWakeCallId = signal.callId
                NotificationHelper.showFullScreenAlert(
                    appContext, "Parent is calling",
                    "Open Guardian to accept or reject. Microphone only turns on if you accept."
                )
            }
        }
    }

    override fun onCleared() {
        ChildCommandBridge.uiHandler = null
        // Hand command handling back to the foreground service dispatcher.
        if (GuardianService.isRunning) {
            repository.startLiveSync("CHILD") { command ->
                val ui = ChildCommandBridge.uiHandler
                if (ui != null) ui(command)
                // If no UI, GuardianService re-registers its own dispatcher
                // on next start/FCM wake; commands stay Pending meanwhile.
            }
        }
        super.onCleared()
    }

    fun refresh() {
        runSafetyChecks(force = true)
        _deviceInfo.value = deviceInfoProvider.current()
        _flashlightOn.value = DeviceActions.flashlightOn
        _signedInEmail.value = repository.firebase.currentEmail()
        viewModelScope.launch {
            _todayUsageMinutes.value = usageStatsProvider.todayTotalMillis() / 60000
            if (isSignedIn) publishStatusAndApps(force = false)
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun setStatusMessage(message: String) {
        _statusMessage.value = message
    }

    // ---- Live sync + publishing ----

    private fun startLiveSync() {
        repository.startLiveSync("CHILD") { command -> handleRemoteCommand(command) }
    }

    /**
     * Publishes device status + launcher app list so the parent dashboard is
     * live. Throttled to once per 5 minutes unless [force] (pairing, sign-in,
     * explicit sync request) to avoid burning Firestore quota on every refresh.
     */
    private suspend fun currentToggles(): Map<String, Boolean> = mapOf(
        "remotePaused" to repository.preferences.remotePaused.first(),
        "autoScreenshot" to repository.preferences.autoScreenshot.first(),
        "autoPhotoVideo" to repository.preferences.autoPhotoVideo.first(),
        "gallerySharing" to repository.preferences.gallerySharing.first(),
        "flashlightControl" to repository.preferences.flashlightControl.first(),
        "openAppControl" to repository.preferences.openAppControl.first(),
        "screenShareAuto" to repository.preferences.screenShareAuto.first(),
        "callAutoAnswer" to repository.preferences.callAutoAnswer.first()
    )

    private suspend fun publishStatusOnly() {
        if (!isSignedIn) return
        try {
            val info = deviceInfoProvider.current()
            val deviceId = repository.preferences.deviceId.first()
                ?: GuardianRepository.newDeviceId().also { repository.preferences.setDeviceId(it) }
            repository.publishDeviceStatus(
                deviceId = deviceId,
                deviceName = info.model,
                model = "${info.manufacturer} ${info.model}",
                androidVersion = info.androidVersion,
                batteryPercent = info.batteryPercent,
                networkType = info.networkType,
                toggles = currentToggles()
            )
        } catch (e: Exception) {
            // Publishing is best-effort; live listeners still work.
        }
    }

    private suspend fun publishStatusAndApps(force: Boolean) {
        if (!isSignedIn) return
        val now = System.currentTimeMillis()
        if (!force && now - lastPublishMillis < 5 * 60 * 1000L) return
        lastPublishMillis = now
        try {
            publishStatusOnly()
            val deviceId = repository.preferences.deviceId.first() ?: return
            val apps = withContext(Dispatchers.IO) { installedAppsProvider.launcherApps() }
            repository.publishSyncedApps(deviceId, apps.map { it.packageName to it.label })
        } catch (e: Exception) {
            // Publishing is best-effort; live listeners still work.
        }
    }

    // Standing-consent toggle setters: save, then republish device status so
    // the parent app shows the current consent state.
    fun setRemotePaused(value: Boolean) = updateToggle { repository.preferences.setRemotePaused(value) }
    fun setAutoScreenshot(value: Boolean) = updateToggle { repository.preferences.setAutoScreenshot(value) }
    fun setAutoPhotoVideo(value: Boolean) = updateToggle { repository.preferences.setAutoPhotoVideo(value) }
    fun setGallerySharing(value: Boolean) = updateToggle { repository.preferences.setGallerySharing(value) }
    fun setFlashlightControl(value: Boolean) = updateToggle { repository.preferences.setFlashlightControl(value) }
    fun setOpenAppControl(value: Boolean) = updateToggle { repository.preferences.setOpenAppControl(value) }
    fun setScreenShareAuto(value: Boolean) = updateToggle { repository.preferences.setScreenShareAuto(value) }
    fun setCallAutoAnswer(value: Boolean) = updateToggle { repository.preferences.setCallAutoAnswer(value) }

    private fun updateToggle(save: suspend () -> Unit) {
        viewModelScope.launch {
            save()
            publishStatusOnly()
        }
    }

    // ---- Pairing + sign-in (same parent account on both phones) ----

    /**
     * Child-side pairing approval: the child enters/scans the parent's code
     * and explicitly approves. When Firebase is configured the child app must
     * first sign in with the SAME parent account; a failed sign-in aborts
     * pairing (nothing is paired) with a clear error.
     */
    fun approvePairing(
        code: String,
        parentName: String,
        email: String,
        password: String,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            if (!pairingManager.isWellFormed(code)) {
                onResult(false, "That code doesn't look right. Ask your parent for the 6-digit code.")
                return@launch
            }
            if (firebaseConfigured && !isSignedIn) {
                if (email.isBlank() || password.isBlank()) {
                    onResult(
                        false,
                        "Enter your parent's email and password. Both phones sign in with the same parent account so they can sync."
                    )
                    return@launch
                }
                val signIn = repository.firebase.signIn(email.trim(), password)
                if (signIn.isFailure) {
                    onResult(
                        false,
                        "Sign-in failed: ${signIn.exceptionOrNull()?.message ?: "check the email and password"} " +
                            "Use the same email and password as the Parent app. Pairing was not completed."
                    )
                    return@launch
                }
            }
            val signedIn = repository.firebase.currentEmail()
            _signedInEmail.value = signedIn
            if (signedIn != null) {
                repository.preferences.setSession(signedIn, parentName.ifBlank { "Parent" })
            }
            val info = deviceInfoProvider.current()
            val deviceId = repository.preferences.deviceId.first() ?: GuardianRepository.newDeviceId()
            repository.preferences.setDeviceId(deviceId)
            repository.saveDevice(
                PairedDevice(
                    deviceId = deviceId,
                    deviceName = info.model,
                    model = "${info.manufacturer} ${info.model}",
                    androidVersion = info.androidVersion,
                    ownerParentId = parentName.ifBlank { "Parent" },
                    paired = true,
                    revoked = false,
                    batteryPercent = info.batteryPercent,
                    networkType = info.networkType,
                    lastSyncMillis = System.currentTimeMillis(),
                    pairedAtMillis = System.currentTimeMillis()
                )
            )
            repository.preferences.setPairedParentName(parentName.ifBlank { "Parent" })
            repository.addAlert("SYNC", "Connected to parent", "This device is now paired with ${parentName.ifBlank { "your parent" }}.")
            if (isSignedIn) {
                startLiveSync()
                publishStatusAndApps(force = true)
            } else if (!firebaseConfigured) {
                repository.queueSync("CHILD_PAIRED", deviceId)
            }
            onResult(
                true,
                if (isSignedIn) {
                    "Paired and signed in! Your parent can now see the safety info you share."
                } else {
                    "Paired on this device. Live sync starts when Firebase is configured."
                }
            )
        }
    }

    /** Home sign-in card for already-paired devices that are not signed in yet. */
    fun signInParent(email: String, password: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            if (!firebaseConfigured) {
                onResult(false, "Firebase is not configured in this build, so live sync is unavailable.")
                return@launch
            }
            if (email.isBlank() || password.isBlank()) {
                onResult(false, "Enter your parent's email and password (same account as the Parent app).")
                return@launch
            }
            val result = repository.firebase.signIn(email.trim(), password)
            if (result.isFailure) {
                onResult(
                    false,
                    "Sign-in failed: ${result.exceptionOrNull()?.message ?: "check the email and password"}"
                )
                return@launch
            }
            val signedIn = repository.firebase.currentEmail() ?: email.trim()
            _signedInEmail.value = signedIn
            repository.preferences.setSession(signedIn, pairedParentName.first() ?: "Parent")
            startLiveSync()
            publishStatusAndApps(force = true)
            _statusMessage.value = "Signed in as $signedIn. Live sync is on."
            onResult(true, "Signed in as $signedIn. Live sync is on.")
        }
    }

    fun disconnectParent() {
        viewModelScope.launch {
            FilterVpnService.stop(appContext)
            repository.preferences.setFilterVpnEnabled(false)
            GuardianService.stop(appContext)
            repository.stopLiveSync()
            try {
                ScreenShareService.stop(appContext)
            } catch (e: Exception) {
                // Service may not be running.
            }
            if (DeviceActions.flashlightOn) DeviceActions.setFlashlight(appContext, false)
            _flashlightOn.value = false
            if (callState.value.phase != CallPhase.IDLE) callEngine.endCall()
            callEngine.reset()
            _pendingApproval.value = null
            repository.firebase.signOut()
            _signedInEmail.value = null
            repository.preferences.setSession(null, null)
            devices.value.forEach { repository.revokeDevice(it.deviceId) }
            repository.preferences.setPairedParentName(null)
            repository.preferences.setLocationSharingEnabled(false)
            _statusMessage.value = "Disconnected and signed out. Location sharing is off."
        }
    }

    // ---- Remote command executor (every action is visible; nothing stealth) ----

    /**
     * Standing-consent routing:
     * - remotePaused ON: everything fails (except REQUEST_STATUS, and
     *   SCREEN_SHARE_STOP which only stops sharing) with a visible notice.
     * - Gated type + its toggle ON: run without our approval dialog, but
     *   always with a notification; Android system consent/camera still shows
     *   for screenshot, screen share, photo and video.
     * - Gated type + toggle OFF: approval dialog (pendingApproval) first.
     */
    private fun handleRemoteCommand(command: RemoteCommand) {
        viewModelScope.launch {
            try {
                val paused = repository.preferences.remotePaused.first()
                if (paused && command.type != "REQUEST_STATUS" && command.type != "SCREEN_SHARE_STOP") {
                    NotificationHelper.showAlert(
                        appContext, "Remote request blocked",
                        "Remote features are paused on this device (Guardian Child > Settings)."
                    )
                    report(
                        command, "Failed",
                        resultText = "Remote features are paused on the child device."
                    )
                    return@launch
                }
                if (command.type == "DIAL_REQUEST") {
                    // Always needs the child's tap, whatever the toggles say:
                    // dialog + full-screen wake, dialer opens prefilled only.
                    val number = command.payload.filter { it.isDigit() || it == '+' }
                    if (!number.matches(Regex("^\\+?[0-9]{3,15}$"))) {
                        report(command, "Failed", resultText = "Invalid phone number in call request.")
                    } else {
                        _pendingApproval.value = command.copy(payload = number)
                        NotificationHelper.showFullScreenAlert(
                            appContext,
                            "Parent wants you to call $number",
                            "Tap Call to open the dialer, or Decline. No call is placed automatically."
                        )
                    }
                    return@launch
                }
                val toggleOn: Boolean? = when (command.type) {
                    "SCREENSHOT_REQUEST" -> repository.preferences.autoScreenshot.first()
                    "PHOTO_REQUEST", "VIDEO_REQUEST" -> repository.preferences.autoPhotoVideo.first()
                    "SCREEN_SHARE_REQUEST", "SCREEN_SHARE" -> repository.preferences.screenShareAuto.first()
                    "CALL_REQUEST", "CALL" -> repository.preferences.callAutoAnswer.first()
                    "GALLERY_SYNC", "GALLERY_DOWNLOAD" -> repository.preferences.gallerySharing.first()
                    "FLASHLIGHT_ON", "FLASHLIGHT_OFF", "FLASHLIGHT_TOGGLE" ->
                        repository.preferences.flashlightControl.first()
                    "OPEN_APP" -> repository.preferences.openAppControl.first()
                    else -> null // not gated by a standing-consent toggle
                }
                when {
                    toggleOn == null -> {
                        report(command, "Processing")
                        executeCommand(command)
                    }
                    toggleOn -> executeAutoApproved(command)
                    else -> {
                        _pendingApproval.value = command
                        NotificationHelper.showFullScreenAlert(
                            appContext,
                            approvalTitle(command.type),
                            "Open Guardian to approve or decline. Nothing happens without your approval."
                        )
                    }
                }
            } catch (e: Exception) {
                report(command, "Failed", resultText = e.message ?: "Command failed on child device.")
            }
        }
    }

    /** Toggle is ON: skip our dialog, keep everything visible. */
    private suspend fun executeAutoApproved(command: RemoteCommand) {
        when (command.type) {
            "SCREENSHOT_REQUEST", "PHOTO_REQUEST", "VIDEO_REQUEST",
            "SCREEN_SHARE_REQUEST", "SCREEN_SHARE" -> {
                NotificationHelper.showFullScreenAlert(
                    appContext,
                    approvalTitle(command.type) + " (auto-approved)",
                    "Your phone woke up because Android must show its own permission/camera " +
                        "screen. Nothing is captured secretly."
                )
                _statusMessage.value =
                    approvalTitle(command.type) + " — auto-approved by your standing consent setting."
                // ChildApp launches the system consent/camera UI for this.
                _autoAction.value = command
            }
            "CALL_REQUEST", "CALL" -> {
                if (hasMicPermission) {
                    NotificationHelper.showAlert(
                        appContext, "Parent call auto-answered",
                        "You turned on Call auto-answer in Guardian Child Settings."
                    )
                    approveCallRequest(command)
                } else {
                    // No mic permission yet: fall back to the approval dialog,
                    // which asks for the microphone permission first.
                    _pendingApproval.value = command
                    NotificationHelper.showAlert(
                        appContext, approvalTitle(command.type),
                        "Open Guardian Child to approve and grant microphone permission."
                    )
                }
            }
            else -> {
                // Gallery / flashlight / open-app: run now, visibly.
                report(command, "Processing")
                executeCommand(command)
            }
        }
    }

    /** Child tapped Approve in the dialog for a directly-executable command. */
    fun executeApprovedCommand(command: RemoteCommand) {
        if (_pendingApproval.value?.remoteId == command.remoteId) _pendingApproval.value = null
        viewModelScope.launch {
            report(command, "Processing")
            try {
                executeCommand(command)
            } catch (e: Exception) {
                report(command, "Failed", resultText = e.message ?: "Command failed on child device.")
            }
        }
    }

    private suspend fun executeCommand(command: RemoteCommand) {
        when (command.type) {
            "MESSAGE" -> {
                val body = command.payload.ifBlank { "Message from your parent" }
                NotificationHelper.showAlert(appContext, "Message from parent", body)
                repository.addAlert("MESSAGE", "Message from parent", body)
                report(command, "Completed", resultText = "Message shown on child device.")
            }
            "REMINDER" -> {
                val body = command.payload.ifBlank { "Reminder from your parent" }
                NotificationHelper.showAlert(appContext, "Reminder from parent", body)
                repository.addAlert("REMINDER", "Reminder from parent", body)
                report(command, "Completed", resultText = "Reminder shown on child device.")
            }
            "PLAY_ALERT" -> {
                DeviceActions.playAlertSound(appContext)
                NotificationHelper.showAlert(
                    appContext, "Guardian alert",
                    command.payload.ifBlank { "Your parent is trying to get your attention." }
                )
                report(command, "Completed", resultText = "Alert sound played on child device.")
            }
            "REQUEST_LOCATION" -> requestLocation(command)
            "REQUEST_STATUS" -> {
                NotificationHelper.showAlert(
                    appContext, "Guardian status shared",
                    "Your parent requested this device's status (battery, network)."
                )
                publishStatusOnly()
                report(command, "Completed", resultText = "Device status published.")
            }
            "REQUEST_SYNC" -> {
                NotificationHelper.showAlert(
                    appContext, "Guardian sync requested",
                    "Your parent requested a sync of status, apps and (if you granted it) gallery index."
                )
                publishStatusAndApps(force = true)
                val galleryNote = when {
                    !repository.preferences.gallerySharing.first() ->
                        " Gallery not synced: gallery sharing is OFF in Guardian Child Settings."
                    hasMediaPermission -> {
                        val (_, text) = syncGalleryInternal()
                        " $text"
                    }
                    else -> " Gallery not synced: media permission not granted on child device."
                }
                report(command, "Completed", resultText = "Status and apps synced.$galleryNote")
            }
            "FLASHLIGHT_ON", "FLASHLIGHT_OFF", "FLASHLIGHT_TOGGLE" -> {
                val target = when (command.type) {
                    "FLASHLIGHT_ON" -> true
                    "FLASHLIGHT_OFF" -> false
                    else -> !DeviceActions.flashlightOn
                }
                // Notification (with tap-to-open) is shown inside DeviceActions.
                val ok = DeviceActions.setFlashlight(appContext, target)
                _flashlightOn.value = DeviceActions.flashlightOn
                if (!target) {
                    NotificationHelper.showAlert(appContext, "Guardian flashlight is OFF", "The flashlight was turned off.")
                }
                if (ok) {
                    report(
                        command, "Completed",
                        resultText = "Flashlight turned ${if (target) "ON" else "OFF"} on child device."
                    )
                } else {
                    report(command, "Failed", resultText = "No camera flash available on child device.")
                }
            }
            "OPEN_APP" -> {
                val parts = command.payload.split("|", limit = 2)
                val packageName = parts.getOrNull(0)?.trim().orEmpty()
                val label = parts.getOrNull(1)?.trim()?.ifBlank { packageName } ?: packageName
                if (packageName.isBlank()) {
                    report(command, "Failed", resultText = "No app was specified.")
                } else {
                    val result = DeviceActions.openApp(appContext, packageName, label)
                    report(command, "Completed", resultText = result)
                }
            }
            "GALLERY_SYNC" -> {
                if (!hasMediaPermission) {
                    NotificationHelper.showAlert(
                        appContext, "Parent requested gallery",
                        "Open Guardian Child and grant photo/video permission if you want to share your gallery index."
                    )
                    report(
                        command, "Failed",
                        resultText = "Media permission not granted on child device. " +
                            "The child can grant it in Guardian Child > Home > Gallery."
                    )
                } else {
                    NotificationHelper.showAlert(
                        appContext, "Gallery index shared",
                        "Your parent requested your gallery index and you have granted media permission."
                    )
                    val (ok, text) = syncGalleryInternal()
                    report(command, if (ok) "Completed" else "Failed", resultText = text)
                }
            }
            "GALLERY_DOWNLOAD" -> galleryDownload(command)
            "INTERNET_PAUSE" -> {
                val on = command.payload.trim().lowercase() in setOf("on", "true", "1")
                NotificationHelper.showAlert(
                    appContext,
                    if (on) "Internet paused by parent" else "Internet resumed",
                    if (on) {
                        "Your parent paused the internet. It applies through the " +
                            "Guardian website filter; Guardian messages and SOS still work."
                    } else {
                        "Your parent resumed the internet."
                    }
                )
                report(
                    command, "Completed",
                    resultText = if (on) {
                        if (FilterVpnService.isRunning) {
                            "Internet pause active through the Guardian filter on child device."
                        } else {
                            "Internet pause saved; it applies once the child turns on " +
                                "the Guardian website filter (Settings)."
                        }
                    } else {
                        "Internet resumed on child device."
                    }
                )
            }
            "SCREEN_SHARE_STOP" -> {
                ScreenShareService.stop(appContext)
                NotificationHelper.showAlert(appContext, "Screen sharing stopped", "Screen sharing was stopped.")
                report(command, "Completed", resultText = "Screen sharing stopped on child device.")
            }
            else -> report(command, "Failed", resultText = "Unsupported command: ${command.type}")
        }
    }

    private suspend fun requestLocation(command: RemoteCommand) {
        NotificationHelper.showAlert(
            appContext, "Parent requested your location",
            "Location is only shared if you turned sharing ON in Guardian Child."
        )
        if (!repository.preferences.locationSharingEnabled.first()) {
            report(
                command, "Failed",
                resultText = "Location sharing is OFF on the child device. " +
                    "The child controls this switch in Guardian Child."
            )
            return
        }
        if (!locationProvider.hasPermission()) {
            report(
                command, "Failed",
                resultText = "Location permission is not granted on the child device."
            )
            return
        }
        val location = locationProvider.currentLocation()
        if (location == null) {
            report(command, "Failed", resultText = "Location unavailable on child device right now.")
            return
        }
        val deviceId = repository.preferences.deviceId.first() ?: "this-device"
        repository.recordLocation(
            LocationRecord(
                deviceId = deviceId,
                latitude = location.latitude,
                longitude = location.longitude,
                accuracyMeters = location.accuracyMeters,
                recordedAtMillis = location.recordedAtMillis
            )
        )
        repository.firebase.pushDocument(
            "location_shares", null,
            mapOf(
                "ownerUid" to (repository.firebase.currentUid() ?: ""),
                "deviceId" to deviceId,
                "latitude" to location.latitude,
                "longitude" to location.longitude,
                "lat" to location.latitude,
                "lng" to location.longitude,
                "accuracyMeters" to location.accuracyMeters.toDouble(),
                "accuracy" to location.accuracyMeters.toDouble(),
                "recordedAtMillis" to location.recordedAtMillis
            )
        )
        report(command, "Completed", resultText = "Location shared with parent.")
    }

    private suspend fun galleryDownload(command: RemoteCommand) {
        // Payload: mediaStoreId|isVideo(0/1)|displayName|mimeType|sizeBytes
        val parts = command.payload.split("|")
        if (parts.size < 5) {
            report(command, "Failed", resultText = "Invalid gallery download request.")
            return
        }
        val mediaStoreId = parts[0].toLongOrNull()
        val isVideo = parts[1] == "1" || parts[1].equals("true", ignoreCase = true)
        val mimeType = parts[parts.size - 2].ifBlank { if (isVideo) "video/mp4" else "image/jpeg" }
        val sizeBytes = parts[parts.size - 1].toLongOrNull() ?: 0L
        val displayName = parts.subList(2, parts.size - 2).joinToString("|")
            .ifBlank { "media-$mediaStoreId" }
        NotificationHelper.showAlert(
            appContext, "Parent requested a gallery file",
            "\"$displayName\" will be uploaded to your parent."
        )
        if (mediaStoreId == null) {
            report(command, "Failed", resultText = "Invalid gallery item id.")
            return
        }
        if (sizeBytes > 8L * 1024 * 1024) {
            report(
                command, "Failed",
                resultText = "\"$displayName\" is larger than 8 MB. Without Firebase Storage (Blaze billing), files transfer through Firestore with an 8 MB limit, so it was not uploaded. " +
                    "Ask your child to share it another way."
            )
            return
        }
        if (!hasMediaPermission) {
            report(command, "Failed", resultText = "Media permission not granted on child device.")
            return
        }
        val file = withContext(Dispatchers.IO) {
            DeviceActions.copyGalleryItemToCache(appContext, mediaStoreId, isVideo, displayName)
        }
        if (file == null || !file.exists() || file.length() == 0L) {
            report(command, "Failed", resultText = "Could not read \"$displayName\" on child device.")
            return
        }
        if (file.length() > 8L * 1024 * 1024) {
            report(
                command, "Failed",
                resultText = "\"$displayName\" is larger than 8 MB. Without Firebase Storage (Blaze billing), files transfer through Firestore with an 8 MB limit, so it was not uploaded."
            )
            return
        }
        val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val uploaded = repository.firebase.uploadFile("gallery/$safeName", file, mimeType)
        val url = uploaded.getOrNull()
        if (url != null) {
            report(command, "Completed", resultUrl = url, resultText = "Uploaded \"$displayName\".")
        } else {
            report(
                command, "Failed",
                resultText = uploaded.exceptionOrNull()?.message ?: "Upload failed on child device."
            )
        }
    }

    private suspend fun report(
        command: RemoteCommand,
        status: String,
        resultUrl: String = "",
        resultText: String = ""
    ) {
        try {
            repository.reportCommandResult(command.remoteId, status, resultUrl, resultText)
        } catch (e: Exception) {
            // Reporting must never crash command execution.
        }
    }

    /** Public wrapper so the approval UI can report share/cancel outcomes. */
    fun reportResult(command: RemoteCommand, status: String, resultUrl: String = "", resultText: String = "") {
        viewModelScope.launch { report(command, status, resultUrl, resultText) }
    }

    // ---- Approval flow (screenshot / photo / video / screen share / call) ----

    fun clearPendingApproval() {
        _pendingApproval.value = null
    }

    fun denyPendingApproval() {
        val command = _pendingApproval.value ?: return
        _pendingApproval.value = null
        if (command.type == "CALL_REQUEST" || command.type == "CALL") {
            incomingCall.value?.callId?.let { callEngine.rejectCall(it) }
        }
        reportResult(command, "Failed", resultText = "Declined by child.")
        _statusMessage.value = "Request declined. Nothing was shared."
    }

    /** Child approved a call request; mic permission must already be granted. */
    fun approveCallRequest(command: RemoteCommand) {
        if (_pendingApproval.value?.remoteId == command.remoteId) _pendingApproval.value = null
        val callId = incomingCall.value?.callId
        if (callId != null) {
            callEngine.acceptCall(callId)
            reportResult(command, "Completed", resultText = "Call accepted by child.")
        } else {
            _statusMessage.value = "Call accepted. Waiting for the call signal from your parent…"
            reportResult(
                command, "Completed",
                resultText = "Accepted by child; waiting for call signal."
            )
        }
    }

    /** Decodes, scales (max 1600px) and JPEG-compresses an image to <= [maxBytes]. */
    private fun compressImageToJpeg(source: File, maxBytes: Long): File? {
        return try {
            val bitmap = android.graphics.BitmapFactory.decodeFile(source.absolutePath) ?: return null
            var scaled = bitmap
            if (bitmap.width > 1600) {
                val h = (1600f * bitmap.height / bitmap.width).toInt().coerceAtLeast(1)
                scaled = android.graphics.Bitmap.createScaledBitmap(bitmap, 1600, h, true)
            }
            var quality = 85
            var out = java.io.ByteArrayOutputStream()
            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, out)
            while (out.size() > maxBytes && quality > 30) {
                quality -= 15
                out = java.io.ByteArrayOutputStream()
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, out)
            }
            val dir = File(appContext.cacheDir, "captures").apply { mkdirs() }
            val target = File(dir, "photo-${System.currentTimeMillis()}.jpg")
            target.writeBytes(out.toByteArray())
            target
        } catch (e: Exception) {
            null
        }
    }

    /** Uploads an approved photo/video capture and reports the command result. */
    fun uploadCapture(command: RemoteCommand, file: File, mimeType: String) {
        viewModelScope.launch {
            report(command, "Processing")
            try {
                if (!file.exists() || file.length() == 0L) {
                    report(command, "Failed", resultText = "Declined/cancelled on child device.")
                    return@launch
                }
                val safeName = file.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                // No Storage/Blaze: files transfer through Firestore, 8 MB cap.
                // Photos are compressed to ~2 MB; videos over 8 MB fail clearly.
                val isVideo = mimeType.startsWith("video/")
                if (isVideo && file.length() > 8L * 1024 * 1024) {
                    report(
                        command, "Failed",
                        resultText = "Video is larger than 8 MB. Without Firebase Storage " +
                            "(Blaze billing), Guardian transfers files through Firestore " +
                            "with an 8 MB limit, so this video was not sent. " +
                            "Record a shorter video and try again."
                    )
                    _statusMessage.value = "Video too large (over 8 MB) — not sent."
                    return@launch
                }
                val uploadFile: File
                val uploadMime: String
                if (!isVideo && mimeType.startsWith("image/")) {
                    val compressed = withContext(Dispatchers.IO) {
                        compressImageToJpeg(file, 2L * 1024 * 1024)
                    }
                    if (compressed != null) {
                        uploadFile = compressed
                        uploadMime = "image/jpeg"
                    } else {
                        uploadFile = file
                        uploadMime = mimeType
                    }
                } else {
                    uploadFile = file
                    uploadMime = mimeType
                }
                val uploaded = repository.firebase.uploadFile(
                    "captures/${System.currentTimeMillis()}-${uploadFile.name}", uploadFile, uploadMime
                )
                val url = uploaded.getOrNull()
                if (url != null) {
                    report(command, "Completed", resultUrl = url, resultText = "Capture uploaded by child.")
                    _statusMessage.value = "Capture sent to your parent."
                } else {
                    report(
                        command, "Failed",
                        resultText = uploaded.exceptionOrNull()?.message ?: "Capture upload failed."
                    )
                }
            } catch (e: Exception) {
                report(command, "Failed", resultText = e.message ?: "Capture upload failed.")
            }
        }
    }

    // ---- Calls ----

    /** Accept from banner/call screen; routes through approval report if pending. */
    fun acceptCallUi() {
        val pending = _pendingApproval.value
        if (pending != null && (pending.type == "CALL_REQUEST" || pending.type == "CALL")) {
            approveCallRequest(pending)
            return
        }
        val callId = incomingCall.value?.callId
        if (callId == null) {
            _statusMessage.value = "No incoming call signal yet. Ask your parent to call again."
        } else {
            callEngine.acceptCall(callId)
        }
    }

    fun rejectCallUi() {
        val pending = _pendingApproval.value
        if (pending != null && (pending.type == "CALL_REQUEST" || pending.type == "CALL")) {
            denyPendingApproval()
            return
        }
        incomingCall.value?.callId?.let { callEngine.rejectCall(it) }
        _statusMessage.value = "Call declined."
    }

    fun startCallToParent() {
        if (!isSignedIn) {
            _statusMessage.value = "Sign in with your parent's account first so calls can connect."
            return
        }
        callEngine.startCall()
    }

    fun endCall() = callEngine.endCall()
    fun setCallMuted(muted: Boolean) = callEngine.setMuted(muted)
    fun resetCall() = callEngine.reset()

    // ---- Flashlight (local toggle; remote changes reflect here) ----

    fun setFlashlightLocal(on: Boolean) {
        val ok = DeviceActions.setFlashlight(appContext, on)
        _flashlightOn.value = DeviceActions.flashlightOn
        _statusMessage.value = when {
            ok && on -> "Flashlight is ON. A notification stays visible while it is on."
            ok -> "Flashlight is OFF."
            else -> "No camera flash available on this device."
        }
    }

    // ---- Gallery ----

    fun syncGallery() {
        viewModelScope.launch {
            if (!hasMediaPermission) {
                _galleryStatus.value =
                    "Media permission is not granted yet. Tap Grant so you can share your gallery index."
                _statusMessage.value = _galleryStatus.value
                return@launch
            }
            _galleryStatus.value = "Sharing gallery index…"
            val (_, text) = syncGalleryInternal()
            _galleryStatus.value = text
            _statusMessage.value = text
        }
    }

    /** Returns (success, human-readable result). Caller checks permission. */
    private suspend fun syncGalleryInternal(): Pair<Boolean, String> {
        return try {
            val deviceId = repository.preferences.deviceId.first() ?: "this-device"
            val items = withContext(Dispatchers.IO) {
                DeviceActions.queryGallery(appContext, deviceId, limit = 200)
            }
            val published = repository.publishGalleryItems(items)
            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            true to "Gallery index shared: $published photo(s)/video(s) at $time. " +
                "Originals stay on this phone until your parent requests one."
        } catch (e: Exception) {
            false to (e.message ?: "Gallery sync failed on child device.")
        }
    }

    // ---- Existing child features ----

    fun setLocationSharing(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setLocationSharingEnabled(enabled)
            if (enabled) {
                shareLocationNow()
            } else {
                _statusMessage.value = "Location sharing is OFF. Your location is not being shared."
            }
        }
    }

    fun shareLocationNow() {
        viewModelScope.launch {
            if (!locationSharingEnabled.first()) {
                _statusMessage.value = "Turn location sharing on first — you control it."
                return@launch
            }
            val location = locationProvider.currentLocation()
            if (location == null) {
                _statusMessage.value = if (!locationProvider.hasPermission()) {
                    "Location permission is not granted. Tap Grant in Permissions below."
                } else {
                    "Location unavailable right now. Try again outdoors or with GPS on."
                }
            } else {
                val deviceId = repository.preferences.deviceId.first() ?: "this-device"
                repository.recordLocation(
                    LocationRecord(
                        deviceId = deviceId,
                        latitude = location.latitude,
                        longitude = location.longitude,
                        accuracyMeters = location.accuracyMeters,
                        recordedAtMillis = location.recordedAtMillis
                    )
                )
                if (firebaseConfigured && isSignedIn) {
                    repository.firebase.pushDocument(
                        "location_shares", null,
                        mapOf(
                            "deviceId" to deviceId,
                            "latitude" to location.latitude,
                            "longitude" to location.longitude,
                            "lat" to location.latitude,
                            "lng" to location.longitude,
                            "accuracyMeters" to location.accuracyMeters.toDouble(),
                            "accuracy" to location.accuracyMeters.toDouble(),
                            "recordedAtMillis" to location.recordedAtMillis,
                            "ownerUid" to (repository.firebase.currentUid() ?: "")
                        )
                    )
                } else {
                    repository.queueSync("LOCATION", "$deviceId|${location.latitude}|${location.longitude}")
                }
                _statusMessage.value = "Location shared with your parent just now."
                try {
                    ChildSafetyChecks.evaluateGeofences(
                        appContext, repository, ruleConfig.value,
                        location.latitude, location.longitude
                    )
                } catch (e: Exception) {
                    // Geofence check is best-effort.
                }
            }
        }
    }

    /**
     * One-tap SOS: shares the current location immediately (the SOS tap is
     * the child's explicit consent for this one share, even if routine
     * location sharing is off — the confirm dialog says so), pushes an SOS
     * alert with coordinates to the parent, and sends a message.
     */
    fun sendSos() {
        viewModelScope.launch {
            val parent = pairedParentName.first() ?: "your parent"
            var locationText = "Location unavailable (permission off or no GPS fix)."
            if (locationProvider.hasPermission()) {
                val location = try {
                    locationProvider.currentLocation()
                } catch (e: Exception) {
                    null
                }
                if (location != null) {
                    val deviceId = repository.preferences.deviceId.first() ?: "this-device"
                    repository.recordLocation(
                        LocationRecord(
                            deviceId = deviceId,
                            latitude = location.latitude,
                            longitude = location.longitude,
                            accuracyMeters = location.accuracyMeters,
                            recordedAtMillis = location.recordedAtMillis
                        )
                    )
                    if (firebaseConfigured && isSignedIn) {
                        repository.firebase.pushDocument(
                            "location_shares", null,
                            mapOf(
                                "ownerUid" to (repository.firebase.currentUid() ?: ""),
                                "deviceId" to deviceId,
                                "latitude" to location.latitude,
                                "longitude" to location.longitude,
                                "lat" to location.latitude,
                                "lng" to location.longitude,
                                "accuracyMeters" to location.accuracyMeters.toDouble(),
                                "accuracy" to location.accuracyMeters.toDouble(),
                                "recordedAtMillis" to location.recordedAtMillis
                            )
                        )
                    }
                    locationText = "Location: ${location.latitude}, ${location.longitude} " +
                        "(https://maps.google.com/?q=${location.latitude},${location.longitude})"
                }
            }
            repository.addAlert(
                "SOS", "SOS — child needs help",
                "SOS sent to $parent from this device. $locationText"
            )
            repository.sendMessage(
                GuardianRepository.DEFAULT_CONVERSATION,
                "CHILD",
                "Me",
                "🆘 SOS — I need help. Please contact me. $locationText"
            )
            NotificationHelper.showAlert(appContext, "SOS sent", "Your SOS alert was sent to $parent.")
            _statusMessage.value = if (firebaseConfigured && isSignedIn) {
                "SOS sent to $parent with your location."
            } else {
                "SOS recorded on this device and queued. It will send when live sync is signed in — if this is an emergency, call your parent or local emergency number now."
            }
        }
    }

    /** Lock-screen "Request unlock": message + parent alert. */
    fun requestUnlock() {
        viewModelScope.launch {
            val lock = lockState.value
            val label = lock?.label ?: "Guardian lock"
            repository.addAlert(
                "SAFETY", "Unlock requested",
                "Your child asked to unlock during $label" +
                    (lock?.let { " (until ${it.window.endsAtLabel()})" } ?: "") + "."
            )
            repository.sendMessage(
                GuardianRepository.DEFAULT_CONVERSATION,
                "CHILD",
                "Me",
                "Please unlock Guardian — it's $label time and I need to use my phone."
            )
            _statusMessage.value = "Unlock request sent to your parent."
        }
    }

    /**
     * Rewards: ask to redeem points for [minutes] extra minutes. Writes the
     * reward_redeem rule (cloud-synced for the parent to approve) plus an
     * alert and a message. Points are only deducted by the parent on
     * approval; extra_minutes shows the granted balance.
     */
    fun redeemReward(minutes: Int) {
        viewModelScope.launch {
            val config = ruleConfig.value
            if (config.rewardRedeemMinutes > 0) {
                _statusMessage.value =
                    "You already have a redeem request waiting (${config.rewardRedeemMinutes} min). " +
                        "Wait for your parent to approve it."
                return@launch
            }
            repository.upsertRule(
                SafetyRule(
                    ruleKey = "reward_redeem",
                    title = "Reward redeem",
                    description = "Child requested to redeem reward points for extra time",
                    enabled = true,
                    value = minutes.toString()
                )
            )
            repository.addAlert(
                "REWARD", "Reward redeem requested",
                "Your child wants to redeem reward points for $minutes extra minutes " +
                    "(balance: ${config.rewardPoints} points)."
            )
            repository.sendMessage(
                GuardianRepository.DEFAULT_CONVERSATION,
                "CHILD",
                "Me",
                "Can I redeem my reward points for $minutes extra minutes, please? " +
                    "I have ${config.rewardPoints} points."
            )
            _statusMessage.value = "Redeem request sent to your parent."
        }
    }

    // ---- v1.3.0 settings ----

    fun setThemeMode(mode: String) =
        viewModelScope.launch { repository.preferences.setThemeMode(mode) }

    fun setLanguage(code: String) =
        viewModelScope.launch { repository.preferences.setLanguage(code) }

    fun setSoundEnabled(value: Boolean) =
        viewModelScope.launch { repository.preferences.setSoundEnabled(value) }

    fun setVibrationEnabled(value: Boolean) =
        viewModelScope.launch { repository.preferences.setVibrationEnabled(value) }

    fun setLocationHistoryEnabled(value: Boolean) =
        viewModelScope.launch { repository.preferences.setLocationHistoryEnabled(value) }

    /** Called after Android's VPN consent was granted in the UI. */
    fun onFilterVpnConsentGranted() {
        viewModelScope.launch {
            repository.preferences.setFilterVpnEnabled(true)
            FilterVpnService.start(appContext)
            _statusMessage.value =
                "Website filter is ON. A "Guardian filter on" notification stays visible; " +
                    "you can turn it off anytime in Settings."
        }
    }

    fun setFilterVpnOff() {
        viewModelScope.launch {
            repository.preferences.setFilterVpnEnabled(false)
            FilterVpnService.stop(appContext)
            _statusMessage.value = "Website filter is OFF."
        }
    }

    fun requestMoreTime(minutes: Int) {
        viewModelScope.launch {
            repository.sendCommand("parent", "REQUEST_TIME", "Child requested $minutes more minutes")
            repository.sendMessage(
                GuardianRepository.DEFAULT_CONVERSATION,
                "CHILD",
                "Me",
                "Can I have $minutes more minutes of screen time, please?"
            )
            _statusMessage.value = "Request sent to your parent."
        }
    }

    fun sendMessage(body: String) {
        viewModelScope.launch {
            repository.sendMessage(GuardianRepository.DEFAULT_CONVERSATION, "CHILD", "Me", body)
        }
    }

    fun sendVoice(file: File, durationSec: Int) {
        viewModelScope.launch {
            _statusMessage.value = try {
                repository.sendVoiceMessage(
                    GuardianRepository.DEFAULT_CONVERSATION, "CHILD", "Me", file, durationSec
                )
            } catch (e: Exception) {
                e.message ?: "Voice message failed to send."
            }
        }
    }

    fun markMessagesRead() {
        viewModelScope.launch {
            repository.markMessagesRead(GuardianRepository.DEFAULT_CONVERSATION, "CHILD")
        }
    }

    fun setDarkMode(value: Boolean) = viewModelScope.launch { repository.preferences.setDarkMode(value) }
    fun setCloudSync(value: Boolean) = viewModelScope.launch { repository.preferences.setCloudSyncEnabled(value) }
    fun setBiometric(value: Boolean) = viewModelScope.launch { repository.preferences.setBiometricEnabled(value) }
    fun setNotifications(value: Boolean) = viewModelScope.launch { repository.preferences.setNotificationsEnabled(value) }

    fun syncNow() {
        SyncScheduler.syncNow(appContext)
        refresh()
        viewModelScope.launch {
            if (isSignedIn) {
                startLiveSync()
                publishStatusAndApps(force = true)
            }
        }
        _statusMessage.value = if (firebaseConfigured && isSignedIn) {
            "Sync started. Status and apps published."
        } else if (firebaseConfigured) {
            "Sign in with your parent's account (Home) so live sync can start."
        } else {
            "Sync queued. Firebase is not configured, so events stay safely on this device."
        }
    }

    companion object {
        fun approvalTitle(type: String): String = when (type) {
            "SCREENSHOT_REQUEST" -> "Parent requests a screenshot"
            "PHOTO_REQUEST" -> "Parent requests a photo"
            "VIDEO_REQUEST" -> "Parent requests a video"
            "SCREEN_SHARE_REQUEST", "SCREEN_SHARE" -> "Parent requests screen sharing"
            "CALL_REQUEST", "CALL" -> "Parent wants to call you"
            "DIAL_REQUEST" -> "Parent wants you to call a number"
            "FLASHLIGHT_ON" -> "Parent wants to turn the flashlight ON"
            "FLASHLIGHT_OFF" -> "Parent wants to turn the flashlight OFF"
            "FLASHLIGHT_TOGGLE" -> "Parent wants to toggle the flashlight"
            "OPEN_APP" -> "Parent wants to open an app"
            "GALLERY_SYNC" -> "Parent requests your gallery index"
            "GALLERY_DOWNLOAD" -> "Parent requests a gallery file"
            else -> "Parent request"
        }
    }
}
