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
import com.guardian.core.device.DeviceActions
import com.guardian.core.device.DeviceInfoProvider
import com.guardian.core.device.InstalledAppsProvider
import com.guardian.core.device.LocationProvider
import com.guardian.core.notifications.NotificationHelper
import com.guardian.parental.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Bridge between the foreground service (screen-off execution) and the
 * Child UI (approval dialogs / system consent launchers). Exactly one
 * command handler is registered with the repository at a time; the service
 * dispatcher delegates to the UI handler while the UI is alive, otherwise
 * executes background-capable commands itself and wakes the screen with a
 * full-screen notification for approval/camera/call requests.
 */
object ChildCommandBridge {
    @Volatile
    var uiHandler: ((RemoteCommand) -> Unit)? = null

    val pendingApproval = MutableStateFlow<RemoteCommand?>(null)
    val autoAction = MutableStateFlow<RemoteCommand?>(null)
}

/**
 * Persistent foreground service for Child mode: minimal silent "Guardian"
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
        // Register dispatcher; if UI handler is alive it receives commands,
        // otherwise this service executes/wakes as appropriate.
        repository.startLiveSync("CHILD") { command -> dispatch(command) }
        scope.launch { publishStatus() }
        observeIncomingCalls()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            isRunning = false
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
        super.onDestroy()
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
            .setContentTitle("Guardian")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    private fun dispatch(command: RemoteCommand) {
        val ui = ChildCommandBridge.uiHandler
        if (ui != null) {
            ui(command)
            return
        }
        scope.launch { executeInBackground(command) }
    }

    private var lastRingingCallId: String? = null

    private fun observeIncomingCalls() {
        scope.launch {
            repository.incomingCall.collect { signal ->
                if (signal == null || signal.callId == lastRingingCallId) return@collect
                lastRingingCallId = signal.callId
                if (ChildCommandBridge.uiHandler == null) {
                    NotificationHelper.showFullScreenAlert(
                        this@GuardianService,
                        "Parent is calling",
                        "Open Guardian to accept or reject the call. " +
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
        } catch (e: Exception) {
            // Best effort.
        }
    }

    /**
     * Screen-off execution. Background-capable commands run now (visible
     * notification). Approval/camera/call/screen requests wake the phone
     * with a full-screen notification; Android still requires its own
     * consent/camera UI and possibly unlock — that cannot be bypassed.
     */
    private suspend fun executeInBackground(command: RemoteCommand) = withWakeLock {
        try {
            val paused = repository.preferences.remotePaused.first()
            if (paused && command.type != "REQUEST_STATUS" && command.type != "SCREEN_SHARE_STOP") {
                NotificationHelper.showAlert(
                    this, "Remote request blocked",
                    "Remote features are paused on this device (Guardian > Settings)."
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
                    ChildCommandBridge.pendingApproval.value = command.copy(payload = number)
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
                needsUi && toggleOn == true -> {
                    // Auto-approved, but Android consent/camera must show:
                    // wake the phone and let the UI launch the system screen.
                    ChildCommandBridge.autoAction.value = command
                    NotificationHelper.showFullScreenAlert(
                        this,
                        "Guardian request (auto-approved)",
                        "Your phone woke up because Android must show its own " +
                            "permission/camera screen. Nothing is captured secretly."
                    )
                }
                needsUi || toggleOn == false -> {
                    ChildCommandBridge.pendingApproval.value = command
                    NotificationHelper.showFullScreenAlert(
                        this,
                        "Parent request needs your approval",
                        "Open Guardian to approve or decline. Nothing happens without your approval."
                    )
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
                    this, "Guardian alert",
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
                    NotificationHelper.showAlert(this, "Guardian flashlight is OFF", "The flashlight was turned off.")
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
                val parts = command.payload.split("|", limit = 2)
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
                    "Location is only shared if you turned sharing ON in Guardian."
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
                    installedAppsProvider.launcherApps().map { it.packageName to it.label }
                )
                var note = ""
                if (repository.preferences.gallerySharing.first() && DeviceActions.hasMediaPermission(this)) {
                    val items = DeviceActions.queryGallery(this, deviceId)
                    val published = repository.publishGalleryItems(items)
                    note = " Gallery index synced ($published items)."
                }
                NotificationHelper.showAlert(this, "Guardian sync done", "Status and apps synced with your parent.$note")
                report(command, "Completed", resultText = "Status and apps synced.$note")
            }
            "GALLERY_SYNC" -> {
                if (!DeviceActions.hasMediaPermission(this)) {
                    NotificationHelper.showAlert(
                        this, "Parent requested gallery",
                        "Open Guardian and grant photo/video permission if you want to share your gallery index."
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
            "SCREEN_SHARE_STOP" -> {
                ScreenShareService.stop(this)
                NotificationHelper.showAlert(this, "Screen sharing stopped", "Screen sharing was stopped.")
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
                    val uploaded = repository.firebase.uploadFile("gallery/${file.name}", file, mimeType)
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
            NotificationHelper.showAlert(
                this, "Guardian",
                if (type == "call") "Incoming Guardian call…" else "New Guardian request from your parent."
            )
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
