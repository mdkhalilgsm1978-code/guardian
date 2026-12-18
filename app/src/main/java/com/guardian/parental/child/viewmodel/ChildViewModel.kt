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
import com.guardian.parental.child.service.CameraCaptureService
import com.guardian.parental.child.service.ChildCommandBridge
import com.guardian.parental.child.service.ChildLockState
import com.guardian.parental.child.service.ChildRuleConfig
import com.guardian.parental.child.service.ChildSafetyChecks
import com.guardian.parental.child.service.FilterVpnService
import com.guardian.parental.child.service.GuardianService
import com.guardian.parental.child.service.ScreenShareService
import com.guardian.parental.child.service.SetupChecklist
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
    /** Parent profile photo synced from the parent phone. */
    val pairedParentPhoto = repository.preferences.syncedParentPhoto
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    /** Own profile (editable in Settings, synced to the parent phone). */
    val childProfileName = repository.preferences.childProfileName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val childProfilePhoto = repository.preferences.childProfilePhoto
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Save own name + photo; syncs to the parent phone. */
    fun saveChildProfile(name: String, photoBase64: String?) {
        viewModelScope.launch {
            val result = repository.saveChildProfile(name, photoBase64)
            _statusMessage.value = if (result.isSuccess) {
                "Profile saved"
            } else {
                result.exceptionOrNull()?.message ?: "Could not save profile."
            }
        }
    }
    /** True only while actually linked to a parent (drives mode-switch lock). */
    val isPaired = combine(
        repository.preferences.pairedOwnerUid,
        repository.preferences.pairedParentName
    ) { ownerUid, parentName -> !ownerUid.isNullOrBlank() || !parentName.isNullOrBlank() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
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

    /** Why the website filter last failed to start (shown in Settings). */
    val filterError: StateFlow<String?> = FilterVpnService.lastError

    /**
     * True once when the parent remotely turns the filter ON but Android
     * VPN consent is still missing: ChildApp shows a one-time in-app
     * prompt to grant it. Dismissing keeps a grant button in Settings.
     */
    private val _filterConsentPrompt = MutableStateFlow(false)
    val filterConsentPrompt: StateFlow<Boolean> = _filterConsentPrompt.asStateFlow()

    fun dismissFilterConsentPrompt() {
        _filterConsentPrompt.value = false
    }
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
            delay(60_000L)
        }
    }

    /** Active bedtime/study lock, re-evaluated every minute. */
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
            if (!parentSettingsChangeAllowed()) return@launch
            repository.preferences.setBackgroundConnection(enabled)
            if (enabled) {
                if (isSignedIn) GuardianService.start(appContext)
                _statusMessage.value =
                    "Background connection ON. Parent requests arrive instantly, even with the screen off."
            } else {
                GuardianService.stop(appContext)
                _statusMessage.value =
                    "Background connection OFF. Requests only arrive when Safenest is open " +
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

    /**
     * Parent email this child is connected to, if any. v1.4.0 child auth
     * is anonymous, so this comes from the device link, not Firebase
     * Auth; legacy installs signed in with the parent account still work.
     */
    private val _signedInEmail = MutableStateFlow(repository.firebase.currentEmail())
    val signedInEmail: StateFlow<String?> = _signedInEmail.asStateFlow()
    val pairingLink = repository.pairingLink

    /**
     * Live sync may run when linked to a parent (anonymous auth) or, on
     * legacy installs, signed in with the parent account. An anonymous
     * session still waiting for pairing does not count.
     */
    val isSignedIn: Boolean
        get() = repository.firebase.currentUid() != null &&
            (repository.firebase.pairedOwnerUid() != null ||
                repository.firebase.currentEmail() != null)

    /** Parent PIN unlock for locked settings, valid a few minutes. */
    private val _parentSettingsUnlocked = MutableStateFlow(false)
    val parentSettingsUnlocked: StateFlow<Boolean> = _parentSettingsUnlocked.asStateFlow()
    private var parentSettingsUnlockedUntil = 0L

    fun unlockParentSettings(pin: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            when {
                repository.validateDisconnectCode(pin) -> {
                    parentSettingsUnlockedUntil = System.currentTimeMillis() + 5 * 60 * 1000L
                    _parentSettingsUnlocked.value = true
                    onResult(true, "Parent settings unlocked for 5 minutes.")
                }
                !repository.hasDisconnectCode() -> onResult(
                    false,
                    "No parent PIN is set yet. Ask your parent to generate a " +
                        "disconnect code in Safenest Parent > Pair device."
                )
                else -> onResult(false, "That parent PIN is not correct or has expired.")
            }
        }
    }

    /**
     * Locked (parent-controlled) settings may only change locally during
     * a PIN unlock, or before pairing. Parent changes sync automatically
     * and bypass this (they write preferences in the repository).
     */
    private suspend fun parentSettingsChangeAllowed(): Boolean {
        val paired = repository.firebase.pairedOwnerUid() != null ||
            !repository.preferences.pairedParentName.first().isNullOrBlank()
        if (!paired) return true
        if (System.currentTimeMillis() < parentSettingsUnlockedUntil) return true
        _parentSettingsUnlocked.value = false
        _statusMessage.value =
            "This setting is controlled by your parent. Tap it and enter the " +
                "parent PIN to change it on this phone."
        return false
    }

    /**
     * Approval inbox (in-app only, no system notifications): every remote
     * command waiting for the child's explicit decision. Shared with
     * GuardianService so screen-off requests are waiting here, with a
     * badge, next time Guardian is open.
     */
    val pendingApprovals: StateFlow<List<RemoteCommand>> =
        ChildCommandBridge.pendingApprovals.asStateFlow()

    /** First inbox item, shown as a dialog while Guardian is open. */
    val pendingApproval: StateFlow<RemoteCommand?> = pendingApprovals
        .map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Approved from the inbox; ChildApp root runs the system UI flow. */
    val approvedAction: StateFlow<RemoteCommand?> =
        ChildCommandBridge.approvedAction.asStateFlow()

    fun consumeApprovedAction() {
        ChildCommandBridge.approvedAction.value = null
    }

    /** Approve from the Home Approvals section (dialog or inbox row). */
    fun approveFromInbox(command: RemoteCommand) {
        ChildCommandBridge.removeApproval(command)
        ChildCommandBridge.approvedAction.value = command
    }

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

    val hasCameraPermission: Boolean
        get() = ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) ==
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
            // Stable device identity: created once, reused forever, so the
            // parent never sees duplicate "Connected" devices for this phone.
            repository.ensureStableDeviceId()
            // Restore the connected-parent display + link listener. An
            // anonymous session with a pending request resumes waiting;
            // a linked device resumes Connected without any password.
            repository.preferences.pairedParentEmail.first()?.let { email ->
                if (_signedInEmail.value == null) _signedInEmail.value = email
            }
            if (repository.firebase.currentUid() != null) {
                repository.startChildLinkListener()
            }
            if (isSignedIn) {
                startLiveSync()
                publishStatusAndApps(force = true)
                if (repository.preferences.backgroundConnection.first()) {
                    GuardianService.start(appContext)
                }
            }
        }
        observePairingLink()
        observeIncomingCallForAutoAnswer()
        observeIncomingCallForWake()
        // v1.3.0 checks on app open, then once a minute while the UI lives
        // (GuardianService runs the same throttled checks in background).
        runSafetyChecks(force = true)
        // Auto-delete old data on app open (throttled; daily worker too).
        viewModelScope.launch { repository.cleanupOldData(force = false) }
        viewModelScope.launch {
            // Restart the website filter if it is meant to be on and VPN
            // consent is still granted (prepare() == null). If consent is
            // missing, KEEP the preference on (it is the desired state,
            // possibly set remotely by the parent — resetting it here
            // silently undid the parent's enable and the toggle could
            // never be turned on) and prompt once in-app instead.
            if (repository.preferences.filterVpnEnabled.first() &&
                !FilterVpnService.isRunning
            ) {
                if (android.net.VpnService.prepare(appContext) == null) {
                    startFilterAndVerify()
                } else {
                    _filterConsentPrompt.value = true
                }
            }
            while (true) {
                // Battery (v1.4.2): the 1-minute loop only runs while
                // the Child UI is actually foreground. In the background
                // GuardianService's throttled loop (5 min screen-on /
                // 15 min screen-off) covers the same checks — running
                // both around the clock was pure drain.
                if (ChildCommandBridge.uiForeground) {
                    delay(60_000L)
                    runSafetyChecks(force = false)
                } else {
                    delay(5 * 60_000L)
                }
            }
        }
    }

    private var lastConnectedOwnerUid: String? = null
    private var filterConsentPromptShownForRemoteEnable = false

    /** Reacts to Connected / revoked transitions from the device link. */
    private fun observePairingLink() {
        viewModelScope.launch {
            repository.pairingLink.collect { link ->
                when {
                    link.connected && link.ownerUid != lastConnectedOwnerUid -> {
                        lastConnectedOwnerUid = link.ownerUid
                        _signedInEmail.value = link.parentEmail.ifBlank { _signedInEmail.value }
                        _statusMessage.value =
                            "Connected to ${link.parentEmail.ifBlank { "your parent" }}. " +
                                "Live sync is on — everything shared stays visible here."
                        startLiveSync()
                        publishStatusAndApps(force = true)
                        if (repository.preferences.backgroundConnection.first()) {
                            GuardianService.start(appContext)
                        }
                    }
                    link.revoked -> {
                        lastConnectedOwnerUid = null
                        _signedInEmail.value = null
                        GuardianService.stop(appContext)
                        FilterVpnService.stop(appContext)
                        _statusMessage.value =
                            "Your parent disconnected this device. Safenest is no " +
                                "longer sharing with them. Pair again with a new code " +
                                "to reconnect."
                    }
                }
            }
        }
        // Parent-controlled background connection / filter apply live.
        viewModelScope.launch {
            repository.remoteConfig.collect { config ->
                if (config.isEmpty()) return@collect
                config["backgroundConnection"]?.let { enabled ->
                    if (enabled && isSignedIn) GuardianService.start(appContext)
                    if (!enabled) GuardianService.stop(appContext)
                }
                config["filterVpnEnabled"]?.let { enabled ->
                    if (enabled && !FilterVpnService.isRunning) {
                        if (android.net.VpnService.prepare(appContext) == null) {
                            startFilterAndVerify()
                        } else if (!filterConsentPromptShownForRemoteEnable) {
                            // Parent turned it on remotely; Android still
                            // needs the child's VPN consent. Prompt once
                            // in-app (Settings keeps a grant button).
                            filterConsentPromptShownForRemoteEnable = true
                            _filterConsentPrompt.value = true
                            _statusMessage.value =
                                "Your parent turned on the website filter. " +
                                    "Tap Grant VPN permission so it can start."
                        }
                    }
                    if (!enabled) {
                        filterConsentPromptShownForRemoteEnable = false
                        _filterConsentPrompt.value = false
                        if (FilterVpnService.isRunning) {
                            FilterVpnService.stop(appContext)
                        }
                    }
                }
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
                    "You turned on Call auto-answer in Safenest Child. Open the app to mute or end the call."
                )
                val pending = pendingApprovals.value.firstOrNull {
                    it.type == "CALL_REQUEST" || it.type == "CALL"
                }
                if (pending != null) {
                    ChildCommandBridge.removeApproval(pending)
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
                    "Open Safenest to accept or reject. Microphone only turns on if you accept."
                )
            }
        }
    }

    override fun onCleared() {
        ChildCommandBridge.uiHandler = null
        ChildCommandBridge.uiForeground = false
        // Hand command handling back to the foreground service dispatcher.
        // Commands must never be dropped here: the repository marks each
        // command handled once, so a dropped command would never re-fire.
        if (GuardianService.isRunning) {
            repository.startLiveSync("CHILD") { command ->
                val ui = ChildCommandBridge.uiHandler
                val background = ChildCommandBridge.backgroundHandler
                when {
                    ui != null && ChildCommandBridge.uiForeground -> ui(command)
                    background != null -> background(command)
                    ui != null -> ui(command)
                }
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
     * live. Throttled to once per 15 minutes unless [force] (pairing, sign-in,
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
            val deviceId = repository.ensureStableDeviceId()
            repository.publishDeviceStatus(
                deviceId = deviceId,
                deviceName = info.model,
                model = "${info.manufacturer} ${info.model}",
                androidVersion = info.androidVersion,
                batteryPercent = info.batteryPercent,
                networkType = info.networkType,
                toggles = currentToggles()
            )
            // Setup-checklist ticks ride in the same device_status doc.
            repository.publishChecklist(
                deviceId, SetupChecklist.evaluate(appContext)
            )
        } catch (e: Exception) {
            // Publishing is best-effort; live listeners still work.
        }
    }

    private suspend fun publishStatusAndApps(force: Boolean) {
        if (!isSignedIn) return
        val now = System.currentTimeMillis()
        if (!force && now - lastPublishMillis < 15 * 60 * 1000L) return
        lastPublishMillis = now
        try {
            publishStatusOnly()
            val deviceId = repository.preferences.deviceId.first() ?: return
            val apps = withContext(Dispatchers.IO) { installedAppsProvider.launcherApps() }
            repository.publishSyncedApps(
                deviceId, apps.map { Triple(it.packageName, it.label, it.iconBase64) }, force = force
            )
        } catch (e: Exception) {
            // Publishing is best-effort; live listeners still work.
        }
    }

    /**
     * Re-evaluates the setup checklist and syncs ticks to the parent.
     * Called when the checklist screen opens/resumes and after a Fix.
     */
    fun refreshChecklist(onDone: (Map<String, Boolean>) -> Unit = {}) {
        viewModelScope.launch {
            val items = SetupChecklist.evaluate(appContext)
            _checklist.value = items
            if (isSignedIn) {
                val deviceId = repository.ensureStableDeviceId()
                repository.publishChecklist(deviceId, items)
            }
            onDone(items)
        }
    }

    /**
     * Manual battery-optimization confirmation (v1.4.2): Realme/Oppo
     * hide the Android whitelist, so after "No restrictions" +
     * Background autostart ON the system check still reads false.
     * Stored in prefs, counts as done, and syncs to the parent with an
     * honest "confirmed by you" flag.
     */
    fun confirmBatteryOptimization() {
        viewModelScope.launch {
            repository.preferences.setBatteryOptConfirmed(true)
            refreshChecklist()
        }
    }

    private val _checklist = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val checklist: StateFlow<Map<String, Boolean>> = _checklist.asStateFlow()

    /**
     * Checklist Fix for background connection: turning it ON is the
     * protective direction, so no parent PIN is needed (turning it OFF
     * in Settings still is). Starts the service when paired.
     */
    fun enableBackgroundConnectionFromChecklist() {
        viewModelScope.launch {
            repository.preferences.setBackgroundConnection(true)
            if (isSignedIn) GuardianService.start(appContext)
            _statusMessage.value =
                "Background connection ON. Parent requests arrive " +
                    "instantly, even with the screen off."
            delay(600)
            refreshChecklist()
        }
    }

    /**
     * Parent-code gate for opening Android's device-admin settings to
     * deactivate uninstall protection. Before pairing there is no code
     * yet, so it is allowed; while paired the disconnect/parent PIN is
     * required. (Android's own deactivation screen cannot be PIN-locked
     * by any app — the UI says this honestly.)
     */
    fun verifyParentCodeForAdmin(pin: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val paired = repository.firebase.pairedOwnerUid() != null ||
                !repository.preferences.pairedParentName.first().isNullOrBlank()
            when {
                !paired -> onResult(true, "Not paired yet.")
                repository.validateDisconnectCode(pin) ->
                    onResult(true, "Parent code accepted.")
                !repository.hasDisconnectCode() -> onResult(
                    false,
                    "No parent PIN is set yet. Ask your parent to generate " +
                        "a disconnect code in Safenest Parent > Pair device."
                )
                else -> onResult(false, "That parent PIN is not correct or has expired.")
            }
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
            if (!parentSettingsChangeAllowed()) return@launch
            save()
            publishStatusOnly()
        }
    }

    // ---- Pairing (parent email + code only; anonymous child auth) ----

    /**
     * Child-side pairing: enter the parent's email and the 6-digit code
     * from the parent phone. No parent password, no reverse code. The
     * parent app auto-approves; [pairingLink] flips to Connected and the
     * setup screen moves on. onResult(true, ...) means the request was
     * sent and this phone is waiting — not yet connected.
     */
    fun pairWithParent(
        parentEmail: String,
        code: String,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val info = deviceInfoProvider.current()
            val result = repository.requestPairing(
                parentEmail = parentEmail,
                enteredCode = code,
                deviceName = info.model,
                model = "${info.manufacturer} ${info.model}"
            )
            result.onSuccess { message -> onResult(true, message) }
                .onFailure { error ->
                    onResult(false, error.message ?: "Pairing failed. Check the email and code.")
                }
        }
    }

    /**
     * Legacy home sign-in card: only for installs paired before v1.4.0
     * that are not linked yet. New pairing never asks for a password.
     */
    fun signInParent(email: String, password: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            if (repository.firebase.pairedOwnerUid() != null) {
                onResult(true, "Already connected to your parent. No password is needed on this phone.")
                return@launch
            }
            if (!firebaseConfigured) {
                onResult(false, "Firebase is not configured in this build, so live sync is unavailable.")
                return@launch
            }
            if (email.isBlank() || password.isBlank()) {
                onResult(
                    false,
                    "Enter your parent's email and password, or disconnect and pair " +
                        "again with just the parent email and a pairing code."
                )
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

    /**
     * Disconnect requires the parent disconnect code — no code, no
     * disconnect (while paired). The parent generates the code in
     * Guardian Parent > Pair device; only its hash is stored here.
     */
    fun disconnectParent(pin: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val paired = repository.firebase.pairedOwnerUid() != null ||
                !repository.preferences.pairedParentName.first().isNullOrBlank()
            if (paired && !repository.validateDisconnectCode(pin)) {
                onResult(
                    false,
                    if (!repository.hasDisconnectCode()) {
                        "Ask your parent to generate a disconnect code in Safenest " +
                            "Parent > Pair device first. Without that code this phone " +
                            "stays connected."
                    } else {
                        "That disconnect code is not correct or has expired. " +
                            "Ask your parent for the current code."
                    }
                )
                return@launch
            }
            performDisconnect()
            onResult(true, "Disconnected. Location sharing is off.")
        }
    }

    /** Switch Parent/Child mode: same parent-code rule while paired. */
    fun switchMode(pin: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val paired = repository.firebase.pairedOwnerUid() != null ||
                !repository.preferences.pairedParentName.first().isNullOrBlank()
            if (paired && !repository.validateDisconnectCode(pin)) {
                onResult(
                    false,
                    "Enter the parent disconnect code to switch mode. Your parent " +
                        "generates it in Safenest Parent > Pair device."
                )
                return@launch
            }
            repository.preferences.setAppMode(null)
            onResult(true, "Mode cleared. Choose Parent or Child mode.")
        }
    }

    private suspend fun performDisconnect() {
        // v1.5.0: tell the cloud first (pair revoked, link inactive,
        // Folder media deleted) while still signed in; it also stops
        // live sync/link listener and clears pairing prefs.
        runCatching { repository.disconnectChildDevice() }
        FilterVpnService.stop(appContext)
        repository.preferences.setFilterVpnEnabled(false)
        GuardianService.stop(appContext)
        repository.stopChildLinkListener()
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
        ChildCommandBridge.clearApprovals()
        repository.firebase.signOut()
        _signedInEmail.value = null
        lastConnectedOwnerUid = null
        repository.preferences.setSession(null, null)
        repository.preferences.setPairedOwner(null, null)
        devices.value.forEach { repository.revokeDevice(it.deviceId) }
        repository.preferences.setPairedParentName(null)
        repository.preferences.setLocationSharingEnabled(false)
        _statusMessage.value = "Disconnected and signed out. Location sharing is off."
    }

    // ---- Remote command executor (every action is visible; nothing stealth) ----

    /**
     * Standing-consent routing:
     * - remotePaused ON: everything fails (except REQUEST_STATUS, and
     *   SCREEN_SHARE_STOP which only stops sharing) with a visible notice.
     * - Gated type + its toggle ON: run without our approval dialog, but
     *   always with a notification; Android system consent/camera still shows
     *   for screenshot, screen share, photo and video.
     * - Gated type + toggle OFF: approval inbox first (in-app only, no
     *   system notification; badge + dialog when Guardian is open).
     */
    private fun handleRemoteCommand(command: RemoteCommand) {
        viewModelScope.launch {
            try {
                val paused = repository.preferences.remotePaused.first()
                if (paused && command.type != "REQUEST_STATUS" && command.type != "SCREEN_SHARE_STOP") {
                    NotificationHelper.showAlert(
                        appContext, "Remote request blocked",
                        "Remote features are paused on this device (Safenest Child > Settings)."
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
                        ChildCommandBridge.enqueueApproval(command.copy(payload = number))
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
                        // In-app only: inbox + badge + dialog when open.
                        // No system notification for approvals. Calls
                        // still ring/wake (kept deliberately).
                        ChildCommandBridge.enqueueApproval(command)
                        if (command.type == "CALL_REQUEST" || command.type == "CALL") {
                            NotificationHelper.showFullScreenAlert(
                                appContext,
                                approvalTitle(command.type),
                                "Open Safenest to accept or decline. Microphone only turns on if you accept."
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                report(command, "Failed", resultText = e.message ?: "Command failed on child device.")
            }
        }
    }

    /**
     * Toggle is ON (v1.5.0): no approval dialog, no app notification,
     * no full-screen/countdown UI. Photo/video capture in the
     * background service (system camera/mic indicator only);
     * screenshot/share still show Android's MediaProjection consent;
     * OPEN_APP opens the app and starts live screen share (consent
     * rules below).
     */
    private suspend fun executeAutoApproved(command: RemoteCommand) {
        when (command.type) {
            "PHOTO_REQUEST", "VIDEO_REQUEST" -> {
                report(command, "Processing")
                watchMediaCommand(command)
                val facing = command.payload.trim().lowercase()
                    .takeIf { it == "front" || it == "back" } ?: "back"
                val started = CameraCaptureService.start(
                    appContext, command.remoteId,
                    isVideo = command.type == "VIDEO_REQUEST",
                    facing = facing, autoApproved = true
                )
                if (!started) {
                    // Android refused the FGS start; ChildApp retries
                    // from the foreground (consent/indicator unchanged).
                    _autoAction.value = command
                }
            }
            "SCREENSHOT_REQUEST", "SCREEN_SHARE_REQUEST", "SCREEN_SHARE" -> {
                report(command, "Processing")
                watchMediaCommand(command)
                // ChildApp launches Android's consent prompt directly.
                _autoAction.value = command
            }
            "OPEN_APP" -> {
                val shareWanted = openAppShareWanted(command.payload)
                when {
                    !shareWanted || ScreenShareService.isSharing.value -> {
                        report(command, "Processing")
                        executeCommand(command)
                    }
                    repository.preferences.screenShareAuto.first() -> {
                        // Open + live share: ChildApp gets Android's
                        // consent, starts sharing, then opens the app.
                        report(command, "Processing")
                        watchMediaCommand(command)
                        _autoAction.value = command
                    }
                    else -> {
                        // Open-app is auto-approved but screen share is
                        // not: open now, share waits for in-app approval.
                        report(command, "Processing")
                        executeCommand(command)
                        ChildCommandBridge.enqueueApproval(
                            RemoteCommand(
                                deviceId = command.deviceId,
                                type = "SCREEN_SHARE_REQUEST",
                                payload = openAppAudioMode(command.payload),
                                status = "Pending",
                                createdAtMillis = System.currentTimeMillis(),
                                updatedAtMillis = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
            "CALL_REQUEST", "CALL" -> {
                if (hasMicPermission) {
                    approveCallRequest(command)
                } else {
                    ChildCommandBridge.enqueueApproval(command)
                }
            }
            else -> {
                report(command, "Processing")
                executeCommand(command)
            }
        }
    }

    /** OPEN_APP payload: "package|Label" (+ optional "|noshare", "|mic"/"|both"/"|none"). */
    private fun openAppShareWanted(payload: String): Boolean =
        payload.split("|").none { it.trim().equals("noshare", ignoreCase = true) }

    private fun openAppAudioMode(payload: String): String {
        val parts = payload.split("|").map { it.trim().lowercase() }
        return when {
            "mic" in parts -> "mic"
            "both" in parts -> "both"
            "none" in parts || "noaudio" in parts -> "none"
            else -> "playback"
        }
    }

    /**
     * If an auto-approved capture/share is still Pending/Processing after
     * 4 minutes (consent prompt ignored, camera never opened, upload
     * stuck), mark it Failed with the reason so the parent Folder shows
     * the failure instead of waiting forever. A late completion still
     * overwrites this with Completed + the file.
     */
    fun watchMediaCommand(command: RemoteCommand) {
        if (command.remoteId.isBlank()) return
        viewModelScope.launch {
            delay(4 * 60 * 1000L)
            val status = try {
                repository.commandStatus(command.remoteId)
            } catch (e: Exception) {
                null
            }
            if (status == "Pending" || status == "Processing") {
                report(
                    command, "Failed",
                    resultText = "Not completed on the child device within " +
                        "4 minutes. Android's permission/camera screen may " +
                        "not have been finished, or the phone stayed locked. " +
                        "Please send the request again."
                )
            }
        }
    }

    /** Child tapped Approve in the dialog for a directly-executable command. */
    fun executeApprovedCommand(command: RemoteCommand) {
        ChildCommandBridge.removeApproval(command)
        viewModelScope.launch {
            // v1.5.0: never execute a command that expired (10s) or was
            // cleared while waiting for approval.
            val status = command.remoteId?.let { repository.commandStatus(it) }
            if (status != null && status != "Pending" && status != "Processing") {
                return@launch
            }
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
                    appContext, "Safenest alert",
                    command.payload.ifBlank { "Your parent is trying to get your attention." }
                )
                report(command, "Completed", resultText = "Alert sound played on child device.")
            }
            "REQUEST_LOCATION" -> requestLocation(command)
            "REQUEST_STATUS" -> {
                NotificationHelper.showAlert(
                    appContext, "Safenest status shared",
                    "Your parent requested this device's status (battery, network)."
                )
                publishStatusOnly()
                report(command, "Completed", resultText = "Device status published.")
            }
            "REQUEST_SYNC" -> {
                NotificationHelper.showAlert(
                    appContext, "Safenest sync requested",
                    "Your parent requested a sync of status, apps and (if you granted it) gallery index."
                )
                publishStatusAndApps(force = true)
                val galleryNote = when {
                    !repository.preferences.gallerySharing.first() ->
                        " Gallery not synced: gallery sharing is OFF in Safenest Child Settings."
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
                    NotificationHelper.showAlert(appContext, "Safenest flashlight is OFF", "The flashlight was turned off.")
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
                val parts = command.payload.split("|")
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
                        "Open Safenest Child and grant photo/video permission if you want to share your gallery index."
                    )
                    report(
                        command, "Failed",
                        resultText = "Media permission not granted on child device. " +
                            "The child can grant it in Safenest Child > Home > Gallery."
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
                            "Safenest website filter; Safenest messages and SOS still work."
                    } else {
                        "Your parent resumed the internet."
                    }
                )
                report(
                    command, "Completed",
                    resultText = if (on) {
                        if (FilterVpnService.isRunning) {
                            "Internet pause active through the Safenest filter on child device."
                        } else {
                            "Internet pause saved; it applies once the child turns on " +
                                "the Safenest website filter (Settings)."
                        }
                    } else {
                        "Internet resumed on child device."
                    }
                )
            }
            "SCREEN_SHARE_STOP" -> {
                ScreenShareService.stop(appContext)
                NotificationHelper.showMinimal(appContext, "Safenest", "Screen sharing stopped", 4403)
                report(command, "Completed", resultText = "Screen sharing stopped on child device.")
            }
            else -> report(command, "Failed", resultText = "Unsupported command: ${command.type}")
        }
    }

    private suspend fun requestLocation(command: RemoteCommand) {
        NotificationHelper.showAlert(
            appContext, "Parent requested your location",
            "Location is only shared if you turned sharing ON in Safenest Child."
        )
        if (!repository.preferences.locationSharingEnabled.first()) {
            report(
                command, "Failed",
                resultText = "Location sharing is OFF on the child device. " +
                    "The child controls this switch in Safenest Child."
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
        val deviceId = repository.ensureStableDeviceId()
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
                "ownerUid" to (repository.firebase.currentOwnerUid() ?: ""),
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
        val uploaded = repository.uploadMediaFile(
            "gallery/$safeName", file, mimeType,
            kind = "gallery", commandRemoteId = command.remoteId
        )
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

    fun clearPendingApproval(command: RemoteCommand? = null) {
        if (command != null) ChildCommandBridge.removeApproval(command)
        else pendingApproval.value?.let { ChildCommandBridge.removeApproval(it) }
    }

    fun denyPendingApproval() {
        val command = pendingApproval.value ?: return
        denyApproval(command)
    }

    /** Decline one inbox item (Home Approvals section or dialog). */
    fun denyApproval(command: RemoteCommand) {
        ChildCommandBridge.removeApproval(command)
        if (command.type == "CALL_REQUEST" || command.type == "CALL") {
            incomingCall.value?.callId?.let { callEngine.rejectCall(it) }
        }
        reportResult(command, "Failed", resultText = "Declined by child.")
        _statusMessage.value = "Request declined. Nothing was shared."
    }

    /** Child approved a call request; mic permission must already be granted. */
    fun approveCallRequest(command: RemoteCommand) {
        ChildCommandBridge.removeApproval(command)
        viewModelScope.launch {
            val status = command.remoteId?.let { repository.commandStatus(it) }
            if (status != null && status != "Pending" && status != "Processing") {
                return@launch
            }
            approveCallRequestNow(command)
        }
    }

    private fun approveCallRequestNow(command: RemoteCommand) {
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
                            "(Blaze billing), Safenest transfers files through Firestore " +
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
                val uploaded = repository.uploadMediaFile(
                    "captures/${System.currentTimeMillis()}-${uploadFile.name}",
                    uploadFile, uploadMime,
                    kind = if (isVideo) "video" else "photo",
                    commandRemoteId = command.remoteId
                )
                val url = uploaded.getOrNull()
                if (url != null) {
                    report(
                        command, "Completed", resultUrl = url,
                        resultText = if (isVideo) {
                            "Video uploaded by child. It is in Folder."
                        } else {
                            "Photo uploaded by child. It is in Folder."
                        }
                    )
                    _statusMessage.value = "Capture sent to your parent (Folder)."
                    // Uploaded: local capture copies are no longer needed.
                    try { uploadFile.delete() } catch (ignored: Exception) { }
                    if (uploadFile != file) {
                        try { file.delete() } catch (ignored: Exception) { }
                    }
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
        val pending = pendingApprovals.value.firstOrNull {
            it.type == "CALL_REQUEST" || it.type == "CALL"
        }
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
        val pending = pendingApprovals.value.firstOrNull {
            it.type == "CALL_REQUEST" || it.type == "CALL"
        }
        if (pending != null) {
            denyApproval(pending)
            return
        }
        incomingCall.value?.callId?.let { callEngine.rejectCall(it) }
        _statusMessage.value = "Call declined."
    }

    fun startCallToParent() {
        if (!isSignedIn) {
            _statusMessage.value = "Connect with your parent first (parent email + pairing code) so calls can connect."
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
            val deviceId = repository.ensureStableDeviceId()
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
            if (!parentSettingsChangeAllowed()) return@launch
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
                val deviceId = repository.ensureStableDeviceId()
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
                            "ownerUid" to (repository.firebase.currentOwnerUid() ?: "")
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
                    val deviceId = repository.ensureStableDeviceId()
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
                                "ownerUid" to (repository.firebase.currentOwnerUid() ?: ""),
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
            val label = lock?.label ?: "Safenest lock"
            repository.addAlert(
                "SAFETY", "Unlock requested",
                "Your child asked to unlock during $label" +
                    (lock?.let { " (until ${it.window.endsAtLabel()})" } ?: "") + "."
            )
            repository.sendMessage(
                GuardianRepository.DEFAULT_CONVERSATION,
                "CHILD",
                "Me",
                "Please unlock Safenest — it's $label time and I need to use my phone."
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
        viewModelScope.launch {
            if (!parentSettingsChangeAllowed()) return@launch
            repository.preferences.setLocationHistoryEnabled(value)
        }

    /**
     * Called after Android's VPN consent was granted in the UI. Turning
     * the filter ON never needs the parent PIN (only turning it OFF
     * does) — requiring a PIN here made the toggle impossible to turn
     * on when no disconnect code had been generated yet.
     */
    fun onFilterVpnConsentGranted() {
        _filterConsentPrompt.value = false
        viewModelScope.launch {
            repository.preferences.setFilterVpnEnabled(true)
            startFilterAndVerify()
        }
    }

    /** Start the filter and report the REAL running state, not a hope. */
    private fun startFilterAndVerify() {
        viewModelScope.launch {
            FilterVpnService.clearError()
            val started = FilterVpnService.start(appContext)
            // Give the service a moment to establish the tunnel.
            repeat(10) {
                if (FilterVpnService.isRunning) return@repeat
                delay(300)
            }
            _statusMessage.value = when {
                FilterVpnService.isRunning ->
                    "Website filter is ON. A Safenest-filter-on notification stays visible."
                !started || FilterVpnService.lastError.value != null ->
                    FilterVpnService.lastError.value
                        ?: "Website filter could not start. Try again in Settings."
                else ->
                    "Website filter is starting… If it stays off, tap " +
                        "\"Grant VPN permission\" in Settings."
            }
        }
    }

    fun setFilterVpnOff() {
        viewModelScope.launch {
            if (!parentSettingsChangeAllowed()) return@launch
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
            "Connect with your parent (parent email + pairing code) so live sync can start."
        } else {
            "Sync queued. Firebase is not configured, so events stay safely on this device."
        }
    }

    companion object {
        fun approvalTitle(type: String): String = when (type) {
            "SCREENSHOT_REQUEST" -> "Screenshot request"
            "PHOTO_REQUEST" -> "Photo request"
            "VIDEO_REQUEST" -> "Video request"
            "SCREEN_SHARE_REQUEST", "SCREEN_SHARE" -> "Screen share request"
            "CALL_REQUEST", "CALL" -> "Parent wants to call you"
            "DIAL_REQUEST" -> "Parent wants you to call a number"
            "FLASHLIGHT_ON" -> "Parent wants to turn the flashlight ON"
            "FLASHLIGHT_OFF" -> "Parent wants to turn the flashlight OFF"
            "FLASHLIGHT_TOGGLE" -> "Parent wants to toggle the flashlight"
            "OPEN_APP" -> "Open app + screen share"
            "GALLERY_SYNC" -> "Parent requests your gallery index"
            "GALLERY_DOWNLOAD" -> "Parent requests a gallery file"
            else -> "Parent request"
        }
    }
}
