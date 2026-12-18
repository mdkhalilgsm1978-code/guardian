package com.guardian.parental.child.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.guardian.core.data.GuardianPreferences
import com.guardian.core.data.GuardianRepository
import com.guardian.core.data.LocationRecord
import com.guardian.core.data.RemoteCommand
import com.guardian.core.data.SafetyRule
import com.guardian.core.device.DeviceActions
import com.guardian.core.device.DeviceInfoProvider
import com.guardian.core.device.InstalledAppsProvider
import com.guardian.core.device.LocationProvider
import com.guardian.core.device.UsageStatsProvider
import com.guardian.core.notifications.NotificationHelper
import com.guardian.parental.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import java.util.Calendar
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Bridge between the foreground service (screen-off execution) and the
 * Child UI (approval inbox / system consent launchers). Exactly one
 * command handler is registered with the repository at a time; the service
 * dispatcher delegates to the UI handler while the UI is alive, otherwise
 * executes background-capable commands itself. Approval requests wait in
 * the in-app Approvals inbox (badge + dialog when Guardian is open) with
 * NO system notification; only calls/dial requests wake the phone.
 */
object ChildCommandBridge {
    @Volatile
    var uiHandler: ((RemoteCommand) -> Unit)? = null

    /**
     * True only while the Child UI activity is actually started/foreground.
     * A registered [uiHandler] alone does NOT mean the UI can launch the
     * camera/consent screens: the ViewModel (and its handler) survives
     * backgrounding, and launching ActivityResult flows from a stopped
     * activity silently does nothing — the auto-approve camera bug. The
     * service dispatcher must check this, not just handler presence.
     */
    @Volatile
    var uiForeground: Boolean = false

    /** Service-side dispatcher, for handing commands back when UI dies. */
    @Volatile
    var backgroundHandler: ((RemoteCommand) -> Unit)? = null

    /**
     * Approval inbox: every request waiting for the child's decision, in
     * arrival order. In-app only — no system notification is posted for
     * these. Deduped by remoteId so a redelivered command can't double up.
     */
    val pendingApprovals = MutableStateFlow<List<RemoteCommand>>(emptyList())

    fun enqueueApproval(command: RemoteCommand) {
        pendingApprovals.value = pendingApprovals.value
            .filterNot { it.remoteId.isNotBlank() && it.remoteId == command.remoteId } + command
    }

    fun removeApproval(command: RemoteCommand) {
        pendingApprovals.value = pendingApprovals.value.filterNot {
            it === command ||
                (it.remoteId.isNotBlank() && it.remoteId == command.remoteId)
        }
    }

    fun clearApprovals() {
        pendingApprovals.value = emptyList()
    }

    val autoAction = MutableStateFlow<RemoteCommand?>(null)
    /** Approved from the inbox; ChildApp root launches the system UI. */
    val approvedAction = MutableStateFlow<RemoteCommand?>(null)
}

/**
 * Persistent foreground service for Child mode: minimal silent "Safenest"
 * notification (Android requires it; it is never hidden), keeps the
 * Firestore command listener alive with the screen
 * off, START_STICKY. A partial WakeLock is held only while executing a
 * command (2-minute timeout), never permanently.
 */
@AndroidEntryPoint
class GuardianService : Service() {

    @Inject lateinit var repository: GuardianRepository
    @Inject lateinit var deviceInfoProvider: DeviceInfoProvider
    @Inject lateinit var locationProvider: LocationProvider
    @Inject lateinit var installedAppsProvider: InstalledAppsProvider

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var periodicJob: kotlinx.coroutines.Job? = null
    private val backgroundDispatch: (RemoteCommand) -> Unit = { command ->
        scope.launch { executeInBackground(command) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        isRunning = true
        ChildCommandBridge.backgroundHandler = backgroundDispatch
        // Register dispatcher; a foreground UI receives commands directly,
        // otherwise this service executes/wakes as appropriate.
        repository.startLiveSync("CHILD") { command -> dispatch(command) }
        scope.launch { publishStatus() }
        observeIncomingCalls()
        startPeriodicChecks()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            isRunning = false
            periodicJob?.cancel()
            periodicJob = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        // Re-assert listener (e.g. after FCM wake or boot).
        repository.startLiveSync("CHILD") { command -> dispatch(command) }
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        periodicJob?.cancel()
        periodicJob = null
        if (ChildCommandBridge.backgroundHandler === backgroundDispatch) {
            ChildCommandBridge.backgroundHandler = null
        }
        super.onDestroy()
    }

    /**
     * Visible, throttled safety checks while the background connection is
     * on: battery, new apps, geofences + location history (only while the
     * child has location sharing ON), bedtime/study lock reminders and
     * app-block reminders. See [ChildSafetyChecks].
     */
    private fun startPeriodicChecks() {
        if (periodicJob?.isActive == true) return
        periodicJob = scope.launch {
            while (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true) {
                try {
                    ChildSafetyChecks.runPeriodicChecks(
                        context = this@GuardianService,
                        repository = repository,
                        deviceInfoProvider = deviceInfoProvider,
                        locationProvider = locationProvider,
                        installedAppsProvider = installedAppsProvider,
                        force = false
                    )
                } catch (e: Exception) {
                    // Checks are best-effort and must never kill the service.
                }
                // Battery (v1.4.2): screen-off checks run every
                // 15 minutes instead of 5 — commands still arrive
                // instantly via the Firestore listener, which is not
                // polled. Screen-on stays 5 minutes so lock/app-block
                // reminders feel responsive while the phone is in use.
                val powerManager = getSystemService(Context.POWER_SERVICE)
                    as? PowerManager
                val screenOn = powerManager?.isInteractive == true
                kotlinx.coroutines.delay(
                    if (screenOn) 5 * 60 * 1000L else 15 * 60 * 1000L
                )
            }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        // As minimal as Android allows for a foreground service: silent
        // IMPORTANCE_MIN channel, no sound/vibration, short neutral title.
        // Android requires this notification; it cannot be hidden entirely.
        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_BACKGROUND)
            .setSmallIcon(com.guardian.core.R.drawable.ic_stat_guardian)
            .setContentTitle("Safenest")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    private fun dispatch(command: RemoteCommand) {
        val ui = ChildCommandBridge.uiHandler
        // Only delegate to the UI while it is genuinely foreground. A
        // backgrounded-but-alive UI cannot open the camera/consent screen,
        // so those commands must go through the wake-up path below.
        if (ui != null && ChildCommandBridge.uiForeground) {
            ui(command)
            return
        }
        scope.launch { executeInBackground(command) }
    }

    /**
     * Best-effort bring Guardian to the front for a visible request, in
     * addition to the full-screen-intent notification. Android background
     * activity-launch rules may block this on some versions/OEMs; the
     * full-screen notification remains the fallback the child can tap.
     */
    private fun bringGuardianToFront(command: RemoteCommand) {
        try {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                    putExtra("guardian_command_remote_id", command.remoteId)
                    putExtra("guardian_command_type", command.type)
                }
            )
        } catch (e: Exception) {
            // Blocked by background-launch rules; notification still shows.
        }
    }

    /**
     * Auto-approved consent flow from background/screen-off (v1.5.0):
     * queue the action and try to bring Guardian forward so Android's
     * own MediaProjection consent shows. No app notification/full-screen
     * takeover up front; only if the UI does not come forward (Android
     * background-launch rules) post the minimal full-screen-intent wake
     * notification ("Safenest", no text) Android requires.
     */
    private fun wakeForConsent(command: RemoteCommand) {
        ChildCommandBridge.autoAction.value = command
        bringGuardianToFront(command)
        scope.launch {
            delay(1_500)
            if (!ChildCommandBridge.uiForeground) {
                NotificationHelper.showFullScreenAlert(this@GuardianService, "Safenest", "")
            }
        }
    }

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
     * Fails a UI/consent command visibly if it is still Pending/Processing
     * after 4 minutes (phone stayed locked, prompt never finished), so the
     * parent Folder shows the failure instead of waiting forever.
     */
    private fun watchMediaCommand(command: RemoteCommand) {
        if (command.remoteId.isBlank()) return
        scope.launch {
            kotlinx.coroutines.delay(4 * 60 * 1000L)
            val status = try {
                repository.commandStatus(command.remoteId)
            } catch (e: Exception) {
                null
            }
            if (status == "Pending" || status == "Processing") {
                report(
                    command, "Failed",
                    resultText = "Not completed on the child device within " +
                        "4 minutes. Safenest may not have been opened, the " +
                        "phone stayed locked, or Android's permission/camera " +
                        "screen was not finished. Please send the request again."
                )
            }
        }
    }

    private var lastRingingCallId: String? = null

    private fun observeIncomingCalls() {
        scope.launch {
            repository.incomingCall.collect { signal ->
                if (signal == null || signal.callId == lastRingingCallId) return@collect
                lastRingingCallId = signal.callId
                if (ChildCommandBridge.uiHandler == null ||
                    !ChildCommandBridge.uiForeground
                ) {
                    NotificationHelper.showFullScreenAlert(
                        this@GuardianService,
                        "Parent is calling",
                        "Open Safenest to accept or reject the call. " +
                            "Microphone only turns on if you accept."
                    )
                }
            }
        }
    }

    private suspend fun withWakeLock(block: suspend () -> Unit) {
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK, "guardian:command"
        )
        try {
            wakeLock?.acquire(2 * 60 * 1000L)
            block()
        } finally {
            try {
                if (wakeLock?.isHeld == true) wakeLock.release()
            } catch (e: Exception) {
                // Already released by timeout.
            }
        }
    }

    private suspend fun report(
        command: RemoteCommand, status: String,
        resultUrl: String = "", resultText: String = ""
    ) {
        if (command.remoteId.isNotBlank()) {
            repository.reportCommandResult(command.remoteId, status, resultUrl, resultText)
        }
    }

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

    private suspend fun publishStatus() {
        try {
            if (repository.firebase.currentUid() == null) return
            val info = deviceInfoProvider.current()
            val deviceId = repository.preferences.deviceId.first() ?: return
            repository.publishDeviceStatus(
                deviceId = deviceId,
                deviceName = info.model,
                model = "${info.manufacturer} ${info.model}",
                androidVersion = info.androidVersion,
                batteryPercent = info.batteryPercent,
                networkType = info.networkType,
                toggles = currentToggles()
            )
            repository.publishChecklist(
                deviceId, SetupChecklist.evaluate(this)
            )
        } catch (e: Exception) {
            // Best effort.
        }
    }

    /**
     * Screen-off execution. Background-capable commands run now.
     * Approval requests wait in the in-app inbox with no notification;
     * auto-approved camera/screen requests and calls wake the phone
     * because Android requires its own consent/camera UI.
     */
    private suspend fun executeInBackground(command: RemoteCommand) = withWakeLock {
        try {
            val paused = repository.preferences.remotePaused.first()
            if (paused && command.type != "REQUEST_STATUS" && command.type != "SCREEN_SHARE_STOP") {
                NotificationHelper.showAlert(
                    this, "Remote request blocked",
                    "Remote features are paused on this device (Safenest > Settings)."
                )
                report(command, "Failed", resultText = "Remote features are paused on the child device.")
                return@withWakeLock
            }
            if (command.type == "DIAL_REQUEST") {
                // Always needs the child's tap (screen-off: wake with
                // full-screen notification; dialer opens prefilled only).
                val number = command.payload.filter { it.isDigit() || it == '+' }
                if (!number.matches(Regex("^\\+?[0-9]{3,15}$"))) {
                    report(command, "Failed", resultText = "Invalid phone number in call request.")
                } else {
                    ChildCommandBridge.enqueueApproval(command.copy(payload = number))
                    NotificationHelper.showFullScreenAlert(
                        this,
                        "Parent wants you to call $number",
                        "Tap Call to open the dialer, or Decline. No call is placed automatically."
                    )
                }
                return@withWakeLock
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
                else -> null
            }
            val needsUi = command.type in setOf(
                "SCREENSHOT_REQUEST", "PHOTO_REQUEST", "VIDEO_REQUEST",
                "SCREEN_SHARE_REQUEST", "SCREEN_SHARE", "CALL_REQUEST", "CALL"
            )
            when {
                (command.type == "PHOTO_REQUEST" || command.type == "VIDEO_REQUEST") &&
                    toggleOn == true -> {
                    // Auto-approved photo/video (v1.5.0): background
                    // capture service, no app notification/UI at all
                    // (system camera/mic indicator only), screen-off as
                    // Android allows. Facing from payload front/back.
                    report(command, "Processing")
                    watchMediaCommand(command)
                    val facing = command.payload.trim().lowercase()
                        .takeIf { it == "front" || it == "back" } ?: "back"
                    val started = CameraCaptureService.start(
                        this, command.remoteId,
                        isVideo = command.type == "VIDEO_REQUEST",
                        facing = facing, autoApproved = true
                    )
                    if (!started) wakeForConsent(command)
                }
                command.type == "OPEN_APP" && toggleOn == true &&
                    openAppShareWanted(command.payload) &&
                    !ScreenShareService.isSharing.value -> {
                    // Open app + live screen share, respecting the
                    // screen-share auto-approve toggle.
                    report(command, "Processing")
                    if (repository.preferences.screenShareAuto.first()) {
                        watchMediaCommand(command)
                        wakeForConsent(command)
                    } else {
                        executeBackgroundCommand(command)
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
                needsUi && toggleOn == true -> {
                    // Auto-approved screenshot/share/call: Android's own
                    // consent/call UI must show; no app notification or
                    // full-screen takeover beyond that.
                    report(command, "Processing")
                    watchMediaCommand(command)
                    wakeForConsent(command)
                }
                needsUi || toggleOn == false -> {
                    // In-app only: wait in the Approvals inbox (badge +
                    // dialog next time Guardian is open). No system
                    // notification, no wake-up, no 4-minute watchdog —
                    // the child decides when they open Guardian. Calls
                    // are the exception: they still ring/wake the phone.
                    ChildCommandBridge.enqueueApproval(command)
                    if (command.type == "CALL_REQUEST" || command.type == "CALL") {
                        NotificationHelper.showFullScreenAlert(
                            this,
                            "Parent wants to call you",
                            "Open Safenest to accept or decline. Microphone only turns on if you accept."
                        )
                        bringGuardianToFront(command)
                    }
                }
                else -> {
                    report(command, "Processing")
                    executeBackgroundCommand(command)
                }
            }
        } catch (e: Exception) {
            report(command, "Failed", resultText = e.message ?: "Command failed on child device.")
        }
    }

    private suspend fun executeBackgroundCommand(command: RemoteCommand) {
        when (command.type) {
            "MESSAGE" -> {
                val body = command.payload.ifBlank { "Message from your parent" }
                NotificationHelper.showAlert(this, "Message from parent", body)
                repository.addAlert("MESSAGE", "Message from parent", body)
                report(command, "Completed", resultText = "Message shown on child device.")
            }
            "REMINDER" -> {
                val body = command.payload.ifBlank { "Reminder from your parent" }
                NotificationHelper.showAlert(this, "Reminder from parent", body)
                repository.addAlert("REMINDER", "Reminder from parent", body)
                report(command, "Completed", resultText = "Reminder shown on child device.")
            }
            "PLAY_ALERT" -> {
                DeviceActions.playAlertSound(this)
                NotificationHelper.showAlert(
                    this, "Safenest alert",
                    command.payload.ifBlank { "Your parent is trying to get your attention." }
                )
                report(command, "Completed", resultText = "Alert sound played on child device.")
            }
            "FLASHLIGHT_ON", "FLASHLIGHT_OFF", "FLASHLIGHT_TOGGLE" -> {
                val target = when (command.type) {
                    "FLASHLIGHT_ON" -> true
                    "FLASHLIGHT_OFF" -> false
                    else -> !DeviceActions.flashlightOn
                }
                val ok = DeviceActions.setFlashlight(this, target)
                if (!target) {
                    NotificationHelper.showAlert(this, "Safenest flashlight is OFF", "The flashlight was turned off.")
                }
                report(
                    command, if (ok) "Completed" else "Failed",
                    resultText = if (ok) {
                        "Flashlight turned ${if (target) "ON" else "OFF"} on child device."
                    } else {
                        "No camera flash available on child device."
                    }
                )
            }
            "OPEN_APP" -> {
                val parts = command.payload.split("|")
                val packageName = parts.getOrNull(0)?.trim().orEmpty()
                val label = parts.getOrNull(1)?.trim()?.ifBlank { packageName } ?: packageName
                if (packageName.isBlank()) {
                    report(command, "Failed", resultText = "No app was specified.")
                } else {
                    // From background Android may block the launch; DeviceActions
                    // then posts a high-priority tap-to-open notification.
                    val result = DeviceActions.openApp(this, packageName, label)
                    report(command, "Completed", resultText = result)
                }
            }
            "REQUEST_LOCATION" -> {
                NotificationHelper.showAlert(
                    this, "Parent requested your location",
                    "Location is only shared if you turned sharing ON in Safenest."
                )
                when {
                    !repository.preferences.locationSharingEnabled.first() ->
                        report(command, "Failed", resultText = "Location sharing is OFF on the child device.")
                    !locationProvider.hasPermission() ->
                        report(command, "Failed", resultText = "Location permission is not granted on the child device.")
                    else -> {
                        val location = locationProvider.currentLocation()
                        if (location == null) {
                            report(command, "Failed", resultText = "Location unavailable on child device right now.")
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
                            repository.firebase.pushDocument(
                                "location_shares", null,
                                mapOf(
                                    "ownerUid" to (repository.firebase.currentUid() ?: ""),
                                    "deviceId" to deviceId,
                                    "latitude" to location.latitude,
                                    "longitude" to location.longitude,
                                    "accuracyMeters" to location.accuracyMeters.toDouble(),
                                    "recordedAtMillis" to location.recordedAtMillis
                                )
                            )
                            report(command, "Completed", resultText = "Location shared with parent.")
                        }
                    }
                }
            }
            "REQUEST_STATUS" -> {
                publishStatus()
                report(command, "Completed", resultText = "Device status published.")
            }
            "REQUEST_SYNC" -> {
                publishStatus()
                val deviceId = repository.preferences.deviceId.first() ?: "this-device"
                repository.publishSyncedApps(
                    deviceId,
                    installedAppsProvider.launcherApps()
                        .map { Triple(it.packageName, it.label, it.iconBase64) },
                    force = true
                )
                var note = ""
                if (repository.preferences.gallerySharing.first() && DeviceActions.hasMediaPermission(this)) {
                    val items = DeviceActions.queryGallery(this, deviceId)
                    val published = repository.publishGalleryItems(items)
                    note = " Gallery index synced ($published items)."
                }
                NotificationHelper.showAlert(this, "Safenest sync done", "Status and apps synced with your parent.$note")
                report(command, "Completed", resultText = "Status and apps synced.$note")
            }
            "GALLERY_SYNC" -> {
                if (!DeviceActions.hasMediaPermission(this)) {
                    NotificationHelper.showAlert(
                        this, "Parent requested gallery",
                        "Open Safenest and grant photo/video permission if you want to share your gallery index."
                    )
                    report(command, "Failed", resultText = "Media permission not granted on child device.")
                } else {
                    val deviceId = repository.preferences.deviceId.first() ?: "this-device"
                    val items = DeviceActions.queryGallery(this, deviceId)
                    val published = repository.publishGalleryItems(items)
                    NotificationHelper.showAlert(
                        this, "Gallery index shared",
                        "Your gallery index ($published items) was shared with your parent."
                    )
                    report(command, "Completed", resultText = "Gallery index synced ($published items).")
                }
            }
            "GALLERY_DOWNLOAD" -> galleryDownload(command)
            "INTERNET_PAUSE" -> {
                val on = command.payload.trim().lowercase() in setOf("on", "true", "1")
                NotificationHelper.showAlert(
                    this,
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
                ScreenShareService.stop(this)
                NotificationHelper.showMinimal(this, "Safenest", "Screen sharing stopped", 4403)
                report(command, "Completed", resultText = "Screen sharing stopped on child device.")
            }
            else -> report(command, "Failed", resultText = "Unsupported command: ${command.type}")
        }
    }

    private suspend fun galleryDownload(command: RemoteCommand) {
        val parts = command.payload.split("|")
        val mediaStoreId = parts.getOrNull(0)?.toLongOrNull()
        val isVideo = parts.getOrNull(1) == "1"
        val displayName = parts.getOrNull(2)?.ifBlank { "media" } ?: "media"
        val mimeType = parts.getOrNull(3)?.ifBlank { if (isVideo) "video/mp4" else "image/jpeg" }
            ?: if (isVideo) "video/mp4" else "image/jpeg"
        val sizeBytes = parts.getOrNull(4)?.toLongOrNull() ?: 0L
        when {
            mediaStoreId == null ->
                report(command, "Failed", resultText = "Gallery item was not specified.")
            sizeBytes > 8L * 1024 * 1024 ->
                report(
                    command, "Failed",
                    resultText = "File is larger than 8 MB. Without Firebase Storage (Blaze billing), files transfer through Firestore with an 8 MB limit, so it was not uploaded. " +
                        "Ask the child to share it another way."
                )
            !DeviceActions.hasMediaPermission(this) ->
                report(command, "Failed", resultText = "Media permission not granted on child device.")
            else -> {
                NotificationHelper.showAlert(
                    this, "Sharing a gallery file",
                    "Uploading $displayName for your parent, as requested."
                )
                val file = DeviceActions.copyGalleryItemToCache(this, mediaStoreId, isVideo, displayName)
                if (file == null) {
                    report(command, "Failed", resultText = "Could not read $displayName on the child device.")
                } else {
                    val uploaded = repository.uploadMediaFile(
                        "gallery/${file.name}", file, mimeType,
                        kind = "gallery", commandRemoteId = command.remoteId
                    )
                    val url = uploaded.getOrNull()
                    if (url != null) {
                        report(command, "Completed", resultUrl = url, resultText = "Uploaded $displayName.")
                    } else {
                        report(
                            command, "Failed",
                            resultText = uploaded.exceptionOrNull()?.message ?: "Gallery upload failed."
                        )
                    }
                    file.delete()
                }
            }
        }
    }

    companion object {
        const val ACTION_STOP = "com.guardian.parental.child.STOP_GUARDIAN_SERVICE"
        private const val NOTIFICATION_ID = 4200

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, GuardianService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                // Foreground-service start restrictions (e.g. from boot on
                // some OEMs): the visible notification appears next app open.
            }
        }

        fun stop(context: Context) {
            try {
                context.startService(
                    Intent(context, GuardianService::class.java).setAction(ACTION_STOP)
                )
            } catch (e: Exception) {
                // Service not running.
            }
        }
    }
}

/** Restarts GuardianService after reboot when this phone is in Child mode. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val preferences = GuardianPreferences(context)
                val mode = preferences.appMode.first()
                val paired = !preferences.pairedParentName.first().isNullOrBlank()
                if (mode == "CHILD" && paired && preferences.backgroundConnection.first()) {
                    GuardianService.start(context)
                }
                if (mode == "CHILD" && paired && preferences.filterVpnEnabled.first()) {
                    // Consent was already granted by the child; if Android
                    // refuses the background start, the filter restarts next
                    // time Guardian is opened (toggle state is preserved).
                    FilterVpnService.start(context)
                }
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * FCM receiving side. The Firestore listener is the primary channel; an FCM
 * data message (sent by the sendCommand Cloud Function, never from the app
 * with an embedded server key) simply wakes/starts GuardianService so the
 * listener can deliver the command with the screen off.
 */
@AndroidEntryPoint
class GuardianMessagingService : FirebaseMessagingService() {

    @Inject lateinit var repository: GuardianRepository

    override fun onMessageReceived(message: RemoteMessage) {
        val type = message.data["type"] ?: ""
        if (type == "command" || type == "call") {
            GuardianService.start(this)
            // Approvals are in-app only (inbox + badge): no system
            // notification for commands. Calls still notify.
            if (type == "call") {
                NotificationHelper.showAlert(this, "Safenest", "Incoming Safenest call…")
            }
        }
    }

    override fun onNewToken(token: String) {
        // Publish token so the Cloud Function can wake this device.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val preferences = GuardianPreferences(this@GuardianMessagingService)
                if (preferences.appMode.first() == "CHILD" &&
                    repository.firebase.currentUid() != null
                ) {
                    val deviceId = preferences.deviceId.first() ?: return@launch
                    repository.firebase.updateDocument(
                        "device_status", deviceId,
                        mapOf(
                            "fcmToken" to token,
                            "ownerUid" to (repository.firebase.currentUid() ?: "")
                        )
                    )
                }
            } catch (e: Exception) {
                // Token publish is best-effort; Firestore listener still works.
            }
        }
    }
}

// ---------------------------------------------------------------------------
// v1.3.0 child safety rules: parsing + periodic checks (shared by
// GuardianService's background loop and ChildViewModel on app open).
//
// Config contract (written by the Parent app into safetyRules, cloud-synced):
//   geofence_zones    lines "name|lat|lng|radiusM|arrival01|departure01"
//   study_schedule / bedtime_schedule / break_schedule
//                     "HH:mm-HH:mm", rule enabled flag turns it on/off
//   app_block         lines "package|HH:mm-HH:mm"
//   internet_pause    value "on"/"off"
//   filter_categories csv, e.g. "adult,gambling,social"
//   blocked_domains   one domain per line
//   reward_points     int, reward_redeem pending minutes, extra_minutes int
//
// Honest limits (also labelled in the child UI): without device-owner /
// accessibility (which Guardian deliberately does not use) the bedtime/study
// lock is a full-screen lock *inside Guardian* plus reminders, and app-block
// is a reminder + parent alert. Guardian cannot force-close other apps.
// ---------------------------------------------------------------------------

/** A daily time window in minutes since midnight; may wrap past midnight. */
data class TimeWindow(val startMinute: Int, val endMinute: Int) {
    fun contains(minuteOfDay: Int): Boolean = when {
        startMinute == endMinute -> false
        startMinute < endMinute -> minuteOfDay in startMinute until endMinute
        else -> minuteOfDay >= startMinute || minuteOfDay < endMinute // overnight
    }

    fun label(): String = "${formatMinute(startMinute)}–${formatMinute(endMinute)}"
    fun endsAtLabel(): String = formatMinute(endMinute)

    companion object {
        fun formatMinute(minute: Int): String =
            String.format(java.util.Locale.US, "%02d:%02d", (minute / 60) % 24, minute % 60)

        fun parseMinute(text: String): Int? {
            val parts = text.trim().split(":")
            if (parts.size != 2) return null
            val hour = parts[0].trim().toIntOrNull() ?: return null
            val minute = parts[1].trim().toIntOrNull() ?: return null
            if (hour !in 0..23 || minute !in 0..59) return null
            return hour * 60 + minute
        }

        fun parse(text: String): TimeWindow? {
            val parts = text.trim().split("-")
            if (parts.size != 2) return null
            val start = parseMinute(parts[0]) ?: return null
            val end = parseMinute(parts[1]) ?: return null
            return TimeWindow(start, end)
        }
    }
}

data class GeofenceZone(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double,
    val notifyArrival: Boolean,
    val notifyDeparture: Boolean
)

data class AppBlockRule(val packageName: String, val window: TimeWindow)

/** Bedtime/study lock currently in effect on this device. */
data class ChildLockState(val kind: String, val label: String, val window: TimeWindow)

/** Parsed view of the parent-configured safety rules. */
data class ChildRuleConfig(
    val geofences: List<GeofenceZone> = emptyList(),
    val studyWindow: TimeWindow? = null,
    val bedtimeWindow: TimeWindow? = null,
    val breakWindow: TimeWindow? = null,
    val appBlocks: List<AppBlockRule> = emptyList(),
    val internetPaused: Boolean = false,
    val filterCategories: Set<String> = emptySet(),
    val blockedDomains: List<String> = emptyList(),
    val rewardPoints: Int = 0,
    val rewardRedeemMinutes: Int = 0,
    val extraMinutes: Int = 0
) {
    /** Active bedtime/study lock for [minuteOfDay], bedtime wins on overlap. */
    fun activeLock(minuteOfDay: Int): ChildLockState? = when {
        bedtimeWindow != null && bedtimeWindow.contains(minuteOfDay) ->
            ChildLockState("bedtime", "Bedtime", bedtimeWindow)
        studyWindow != null && studyWindow.contains(minuteOfDay) ->
            ChildLockState("study", "Study time", studyWindow)
        else -> null
    }

    companion object {
        fun parse(rules: List<SafetyRule>): ChildRuleConfig {
            fun rule(key: String): SafetyRule? = rules.firstOrNull { it.ruleKey == key }
            fun window(key: String): TimeWindow? {
                val r = rule(key) ?: return null
                if (!r.enabled) return null
                return TimeWindow.parse(r.value)
            }
            fun intValue(key: String): Int =
                rule(key)?.value?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0

            val geofences = rule("geofence_zones")?.takeIf { it.enabled }?.value
                ?.lines()?.mapNotNull { line ->
                    val p = line.split("|")
                    if (p.size < 4) return@mapNotNull null
                    val name = p[0].trim()
                    if (name.isBlank()) return@mapNotNull null
                    val lat = p[1].trim().toDoubleOrNull() ?: return@mapNotNull null
                    val lng = p[2].trim().toDoubleOrNull() ?: return@mapNotNull null
                    val radius = p[3].trim().toDoubleOrNull()?.takeIf { it > 0 }
                        ?: return@mapNotNull null
                    GeofenceZone(
                        name = name,
                        latitude = lat,
                        longitude = lng,
                        radiusMeters = radius,
                        notifyArrival = p.getOrNull(4)?.trim() != "0",
                        notifyDeparture = p.getOrNull(5)?.trim() != "0"
                    )
                } ?: emptyList()

            val appBlocks = rule("app_block")?.takeIf { it.enabled }?.value
                ?.lines()?.mapNotNull { line ->
                    val p = line.split("|", limit = 2)
                    val pkg = p[0].trim()
                    if (pkg.isBlank()) return@mapNotNull null
                    val win = p.getOrNull(1)?.let { TimeWindow.parse(it) }
                        ?: TimeWindow(0, 23 * 60 + 59) // no window = all day
                    AppBlockRule(pkg, win)
                } ?: emptyList()

            val internet = rule("internet_pause")
            val internetPaused = internet != null && internet.enabled &&
                internet.value.trim().lowercase() in setOf("on", "true", "1", "yes")

            return ChildRuleConfig(
                geofences = geofences,
                studyWindow = window("study_schedule"),
                bedtimeWindow = window("bedtime_schedule"),
                breakWindow = window("break_schedule"),
                appBlocks = appBlocks,
                internetPaused = internetPaused,
                filterCategories = rule("filter_categories")?.takeIf { it.enabled }?.value
                    ?.split(",")?.map { it.trim().lowercase() }
                    ?.filter { it.isNotBlank() }?.toSet() ?: emptySet(),
                blockedDomains = rule("blocked_domains")?.takeIf { it.enabled }?.value
                    ?.lines()?.map { it.trim().lowercase().removePrefix("www.") }
                    ?.filter { it.isNotBlank() } ?: emptyList(),
                rewardPoints = intValue("reward_points"),
                rewardRedeemMinutes = intValue("reward_redeem"),
                extraMinutes = intValue("extra_minutes")
            )
        }
    }
}

data class ChildCheckResult(
    val lock: ChildLockState? = null,
    /** Labels of restricted apps used recently inside their blocked window. */
    val blockedAppsInUse: List<String> = emptyList()
)

/**
 * Periodic child-side checks. All state that must survive process death
 * lives in preferences (knownApps, lastBatteryAlertDay, geofenceState);
 * the rest is in-memory throttling shared by the service loop and the UI
 * (same process). Every parent-visible event goes through
 * [GuardianRepository.addAlert] and is also shown on this device — nothing
 * is reported secretly.
 */
object ChildSafetyChecks {

    private var lastLocationFetchMillis = 0L
    private var lastLocationRecordMillis = 0L
    private var lastNewAppCheckMillis = 0L
    private var lastAppBlockCheckMillis = 0L
    private var cachedBlockedApps: List<String> = emptyList()
    private var lastLockNotifyKey: String = ""
    private val appBlockAlertedDay = mutableMapOf<String, Long>()

    fun minuteOfDay(nowMillis: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMillis
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    private fun todayKey(nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMillis
        return cal.get(Calendar.YEAR) * 1000L + cal.get(Calendar.DAY_OF_YEAR)
    }

    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val earthRadius = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        return 2 * earthRadius * atan2(sqrt(a), sqrt(1 - a))
    }

    /**
     * Runs every check once (each internally throttled). [force] is used
     * when the child opens Guardian, so new-app/battery/lock state is fresh.
     */
    suspend fun runPeriodicChecks(
        context: Context,
        repository: GuardianRepository,
        deviceInfoProvider: DeviceInfoProvider,
        locationProvider: LocationProvider,
        installedAppsProvider: InstalledAppsProvider,
        force: Boolean
    ): ChildCheckResult {
        val config = ChildRuleConfig.parse(repository.safetyRules.first())
        val lock = config.activeLock(minuteOfDay())
        val paired = !repository.preferences.pairedParentName.first().isNullOrBlank() ||
            repository.firebase.currentUid() != null
        if (!paired) return ChildCheckResult(lock = lock)

        try {
            checkBattery(context, repository, deviceInfoProvider)
        } catch (e: Exception) { /* best effort */ }
        try {
            checkNewApps(context, repository, installedAppsProvider, force)
        } catch (e: Exception) { /* best effort */ }
        try {
            checkLocation(context, repository, locationProvider, config, force)
        } catch (e: Exception) { /* best effort */ }
        try {
            checkLockReminder(context, lock)
        } catch (e: Exception) { /* best effort */ }
        val blocked = try {
            checkAppBlocks(context, repository, config, force)
        } catch (e: Exception) {
            cachedBlockedApps
        }
        return ChildCheckResult(lock = lock, blockedAppsInUse = blocked)
    }

    /** Battery at/below 20%: one parent alert per day. */
    private suspend fun checkBattery(
        context: Context,
        repository: GuardianRepository,
        deviceInfoProvider: DeviceInfoProvider
    ) {
        val percent = deviceInfoProvider.current().batteryPercent
        if (percent !in 1..20) return
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date())
        if (repository.preferences.lastBatteryAlertDay.first() == today) return
        repository.preferences.setLastBatteryAlertDay(today)
        repository.addAlert(
            "SAFETY", "Low battery",
            "Child device battery is at $percent%. Please remind your child to charge it."
        )
        NotificationHelper.showAlert(
            context, "Battery low ($percent%)",
            "Your parent was notified. Please plug in your charger."
        )
    }

    /**
     * New launcher app vs the knownApps baseline. The very first run seeds
     * the baseline silently so existing apps never alert.
     */
    private suspend fun checkNewApps(
        context: Context,
        repository: GuardianRepository,
        installedAppsProvider: InstalledAppsProvider,
        force: Boolean
    ) {
        val now = System.currentTimeMillis()
        if (!force && now - lastNewAppCheckMillis < 60 * 60 * 1000L) return
        lastNewAppCheckMillis = now
        val apps = installedAppsProvider.launcherApps()
            .filter { it.packageName != context.packageName }
        val current = apps.map { it.packageName }.toSet()
        val known = repository.preferences.knownApps.first()
        if (known.isEmpty()) {
            repository.preferences.setKnownApps(current)
            return
        }
        val newApps = apps.filter { it.packageName !in known }
        // Baseline always tracks the current set, so a reinstall alerts again.
        repository.preferences.setKnownApps(current)
        newApps.take(5).forEach { app ->
            repository.addAlert(
                "SAFETY", "New app installed: ${app.label}",
                "\"${app.label}\" (${app.packageName}) was installed on the child device."
            )
            NotificationHelper.showAlert(
                context, "New app installed: ${app.label}",
                "Your parent was notified about this new app."
            )
        }
    }

    /**
     * Location history + geofences, only while the child has location
     * sharing ON and Android permission is granted. History points are
     * recorded at most every ~30 minutes; geofences are evaluated on each
     * fetch (fetches throttled to ~30 minutes in the background loop,
     * reusing a recent cached fix when one exists — v1.4.2 battery).
     */
    private suspend fun checkLocation(
        context: Context,
        repository: GuardianRepository,
        locationProvider: LocationProvider,
        config: ChildRuleConfig,
        force: Boolean
    ) {
        if (!repository.preferences.locationSharingEnabled.first()) return
        if (!locationProvider.hasPermission()) return
        val now = System.currentTimeMillis()
        if (!force && now - lastLocationFetchMillis < 30 * 60 * 1000L) return
        val location = locationProvider.recentOrCurrentLocation(15 * 60 * 1000L) ?: return
        lastLocationFetchMillis = now
        val historyEnabled = repository.preferences.locationHistoryEnabled.first()
        if (historyEnabled && now - lastLocationRecordMillis >= 30 * 60 * 1000L) {
            lastLocationRecordMillis = now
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
            if (repository.firebase.currentUid() != null) {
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
        }
        evaluateGeofences(context, repository, config, location.latitude, location.longitude)
    }

    /**
     * Compares the position against each zone and the persisted
     * geofenceState ("inside:name" / "outside:name", one per line).
     * The first observation of a zone seeds its state silently; later
     * enter/exit transitions alert the parent (per the zone's toggles) and
     * show a notification on this device.
     */
    suspend fun evaluateGeofences(
        context: Context,
        repository: GuardianRepository,
        config: ChildRuleConfig,
        latitude: Double,
        longitude: Double
    ) {
        if (config.geofences.isEmpty()) return
        val previous = repository.preferences.geofenceState.first().orEmpty()
            .lines().mapNotNull { line ->
                val trimmed = line.trim()
                when {
                    trimmed.startsWith("inside:") ->
                        trimmed.removePrefix("inside:").trim() to true
                    trimmed.startsWith("outside:") ->
                        trimmed.removePrefix("outside:").trim() to false
                    else -> null
                }
            }.toMap()
        val next = mutableMapOf<String, Boolean>()
        config.geofences.forEach { zone ->
            val inside = distanceMeters(latitude, longitude, zone.latitude, zone.longitude) <=
                zone.radiusMeters
            next[zone.name] = inside
            val wasInside = previous[zone.name] ?: return@forEach // seed silently
            if (inside && !wasInside && zone.notifyArrival) {
                repository.addAlert(
                    "LOCATION", "Arrived at ${zone.name}",
                    "Your child arrived at ${zone.name}."
                )
                NotificationHelper.showAlert(
                    context, "Arrived at ${zone.name}",
                    "Your parent was notified that you arrived."
                )
            } else if (!inside && wasInside && zone.notifyDeparture) {
                repository.addAlert(
                    "LOCATION", "Left ${zone.name}",
                    "Your child left ${zone.name}."
                )
                NotificationHelper.showAlert(
                    context, "Left ${zone.name}",
                    "Your parent was notified that you left."
                )
            }
        }
        repository.preferences.setGeofenceState(
            next.entries.joinToString("\n") {
                if (it.value) "inside:${it.key}" else "outside:${it.key}"
            }
        )
    }

    /** Full-screen reminder once per lock window per day. */
    private fun checkLockReminder(context: Context, lock: ChildLockState?) {
        if (lock == null) return
        val key = "${lock.kind}|${lock.window.startMinute}|${todayKey()}"
        if (key == lastLockNotifyKey) return
        lastLockNotifyKey = key
        NotificationHelper.showFullScreenAlert(
            context,
            "${lock.label} until ${lock.window.endsAtLabel()}",
            "Safenest is in ${lock.label.lowercase()} mode. Open Safenest to " +
                "contact your parent or request an unlock."
        )
    }

    /**
     * App-block schedule: if a restricted app was used in the last
     * 10 minutes inside its blocked window, remind the child visibly and
     * alert the parent at most once per app per day (in-memory throttle).
     * Needs Usage access; without it this silently does nothing and the UI
     * says so. Guardian cannot close other apps (no accessibility /
     * device-owner), so this is a reminder, labelled as such.
     */
    private suspend fun checkAppBlocks(
        context: Context,
        repository: GuardianRepository,
        config: ChildRuleConfig,
        force: Boolean
    ): List<String> {
        val nowMinute = minuteOfDay()
        val active = config.appBlocks.filter { it.window.contains(nowMinute) }
        if (active.isEmpty()) {
            cachedBlockedApps = emptyList()
            return cachedBlockedApps
        }
        val now = System.currentTimeMillis()
        if (!force && now - lastAppBlockCheckMillis < 10 * 60 * 1000L) return cachedBlockedApps
        lastAppBlockCheckMillis = now
        val usageProvider = UsageStatsProvider(context)
        if (!usageProvider.hasUsageAccess()) {
            cachedBlockedApps = emptyList()
            return cachedBlockedApps
        }
        val usageByPackage = usageProvider.usageForDay(0).associateBy { it.packageName }
        val inUse = active.mapNotNull { rule ->
            val usage = usageByPackage[rule.packageName] ?: return@mapNotNull null
            if (now - usage.lastUsedMillis > 10 * 60 * 1000L) return@mapNotNull null
            rule to usage.appLabel
        }
        cachedBlockedApps = inUse.map { it.second }
        val today = todayKey(now)
        inUse.forEach { (rule, label) ->
            NotificationHelper.showAlert(
                context, "Time to stop $label",
                "$label is scheduled as blocked now (${rule.window.label()}). " +
                    "Safenest can't close it for you — please put it away."
            )
            if (appBlockAlertedDay[rule.packageName] != today) {
                appBlockAlertedDay[rule.packageName] = today
                repository.addAlert(
                    "SAFETY", "Blocked app used: $label",
                    "\"$label\" was used during its blocked time (${rule.window.label()}) " +
                        "on the child device. Safenest reminded your child on-screen."
                )
            }
        }
        return cachedBlockedApps
    }
}
