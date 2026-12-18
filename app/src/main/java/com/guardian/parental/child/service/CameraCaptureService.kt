package com.guardian.parental.child.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.guardian.core.data.GuardianDatabase
import com.guardian.core.data.GuardianPreferences
import com.guardian.core.data.GuardianRepository
import com.guardian.core.data.RemoteCommand
import com.guardian.core.firebase.FirebaseGateway
import com.guardian.core.notifications.NotificationHelper
import com.guardian.parental.MainActivity
import com.guardian.parental.child.ui.BackgroundCameraCapture
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Photo/video capture foreground service (v1.5.0): no full-screen
 * preview/countdown/timer. Runs in background / screen-off as Android
 * allows (camera|microphone FGS type); Android's camera/mic indicators
 * still show.
 *
 * Notification: auto-approved = no app alert at all, only the
 * Android-required FGS notification minimized to silent
 * IMPORTANCE_MIN, title "Safenest", no text. Not auto-approved = one
 * small low-importance notification with a Stop action.
 *
 * If Android refuses a background camera-FGS start (Android 12+/14
 * while-in-use rules) and this was auto-approved, it falls back once
 * to waking Guardian (minimal full-screen-intent notification only if
 * the UI does not come to the front) so the capture can start from the
 * foreground; a second failure is reported Failed to the parent.
 */
class CameraCaptureService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var capture: BackgroundCameraCapture? = null
    private var commandRemoteId: String = ""
    private var isVideo: Boolean = false
    private var autoApproved: Boolean = false
    private var finished: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val current = capture
            if (current != null && isVideo) {
                current.stopRecordingAndFinish()
            } else {
                finishFailed("Declined/cancelled on child device.")
            }
            return START_NOT_STICKY
        }
        commandRemoteId = intent?.getStringExtra(EXTRA_COMMAND) ?: ""
        isVideo = intent?.getBooleanExtra(EXTRA_VIDEO, false) ?: false
        autoApproved = intent?.getBooleanExtra(EXTRA_AUTO, false) ?: false
        val facing = intent?.getStringExtra(EXTRA_FACING) ?: "back"
        val retried = intent?.getBooleanExtra(EXTRA_RETRIED, false) ?: false
        finished = false

        NotificationHelper.ensureChannels(this)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or
                    (if (isVideo) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
                startForeground(NOTIFICATION_ID, buildNotification(), type)
            } else {
                startForeground(NOTIFICATION_ID, buildNotification())
            }
        } catch (e: Exception) {
            // Background camera-FGS start refused by Android.
            if (!retried && !ChildCommandBridge.uiForeground) {
                fallbackWake(facing)
            } else {
                finishFailed("Camera could not start on the child device: ${e.message}")
            }
            stopSelf()
            return START_NOT_STICKY
        }

        val dir = File(cacheDir, "captures").apply { mkdirs() }
        val file = File(
            dir,
            if (isVideo) "video-${System.currentTimeMillis()}.mp4"
            else "photo-${System.currentTimeMillis()}.jpg"
        )
        val engine = BackgroundCameraCapture(
            context = this,
            isVideo = isVideo,
            facingFront = facing.equals("front", ignoreCase = true),
            outputFile = file,
            onCaptured = { captured -> scope.launch { upload(captured) } },
            onFailed = { message ->
                if (!retried && !ChildCommandBridge.uiForeground &&
                    message.contains("permission", ignoreCase = true).not()
                ) {
                    // e.g. camera access denied from background on this OEM.
                    fallbackWake(facing)
                    stopSelf()
                } else {
                    finishFailed(message)
                }
            }
        )
        capture = engine
        engine.start()
        // Watchdog: never leave the parent on Processing forever.
        scope.launch {
            delay(40_000)
            if (!finished) finishFailed("Camera did not finish on the child device within 40 seconds.")
        }
        return START_NOT_STICKY
    }

    /**
     * One retry through the foreground UI: queue the auto action, try to
     * bring Guardian forward, and only if it does not come forward post
     * the minimal full-screen-intent wake notification Android requires
     * for background activity starts. No app countdown screen either way.
     */
    private fun fallbackWake(facing: String) {
        val command = RemoteCommand(
            deviceId = "",
            type = if (isVideo) "VIDEO_REQUEST" else "PHOTO_REQUEST",
            payload = facing,
            status = "Processing",
            createdAtMillis = System.currentTimeMillis(),
            updatedAtMillis = System.currentTimeMillis(),
            remoteId = commandRemoteId
        )
        ChildCommandBridge.autoAction.value = command
        try {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                }
            )
        } catch (e: Exception) {
            // Blocked; minimal wake notification below is the fallback.
        }
        scope.launch {
            delay(1_500)
            if (!ChildCommandBridge.uiForeground) {
                NotificationHelper.showFullScreenAlert(this@CameraCaptureService, "Safenest", "")
            }
        }
    }

    private fun repository(): GuardianRepository = GuardianRepository(
        GuardianDatabase.get(this),
        GuardianPreferences(this),
        FirebaseGateway(this)
    )

    private suspend fun upload(file: File) {
        if (finished) return
        finished = true
        try {
            val repo = repository()
            val mime = if (isVideo) "video/mp4" else "image/jpeg"
            if (!file.exists() || file.length() == 0L) {
                repo.reportCommandResult(
                    commandRemoteId, "Failed",
                    resultText = "Declined/cancelled on child device."
                )
                return
            }
            if (isVideo && file.length() > 8L * 1024 * 1024) {
                repo.reportCommandResult(
                    commandRemoteId, "Failed",
                    resultText = "Video is larger than 8 MB and was not sent."
                )
                return
            }
            val uploaded = repo.uploadMediaFile(
                "captures/${System.currentTimeMillis()}-${file.name}",
                file, mime,
                kind = if (isVideo) "video" else "photo",
                commandRemoteId = commandRemoteId
            )
            val url = uploaded.getOrNull()
            if (url != null) {
                repo.reportCommandResult(
                    commandRemoteId, "Completed",
                    resultUrl = url,
                    resultText = "${if (isVideo) "Video" else "Photo"} taken on child device. It is in Folder."
                )
            } else {
                repo.reportCommandResult(
                    commandRemoteId, "Failed",
                    resultText = uploaded.exceptionOrNull()?.message
                        ?: "Upload failed on child device."
                )
            }
            file.delete()
        } catch (e: Exception) {
            try {
                repository().reportCommandResult(
                    commandRemoteId, "Failed",
                    resultText = "Capture failed on child device: ${e.message ?: "unknown error"}"
                )
            } catch (ignored: Exception) { }
        } finally {
            stopCapture()
        }
    }

    private fun finishFailed(message: String) {
        if (finished) return
        finished = true
        val id = commandRemoteId
        scope.launch {
            try {
                if (id.isNotBlank()) {
                    repository().reportCommandResult(id, "Failed", resultText = message)
                }
            } catch (ignored: Exception) { }
            stopCapture()
        }
    }

    private fun stopCapture() {
        try { capture?.close() } catch (e: Exception) { }
        capture = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (autoApproved) {
            // Android requires an FGS notification; this is the minimum:
            // silent IMPORTANCE_MIN channel, title only, no text/alert.
            return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_BACKGROUND)
                .setSmallIcon(com.guardian.core.R.drawable.ic_stat_guardian)
                .setContentTitle("Safenest")
                .setContentIntent(openIntent)
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .build()
        }
        val stopIntent = PendingIntent.getService(
            this, 2,
            Intent(this, CameraCaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_SHARING)
            .setSmallIcon(com.guardian.core.R.drawable.ic_stat_guardian)
            .setContentTitle("Safenest camera")
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        try { capture?.close() } catch (e: Exception) { }
        capture = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.guardian.parental.child.STOP_CAMERA_CAPTURE"
        private const val EXTRA_COMMAND = "command_remote_id"
        private const val EXTRA_VIDEO = "is_video"
        private const val EXTRA_AUTO = "auto_approved"
        private const val EXTRA_FACING = "facing"
        private const val EXTRA_RETRIED = "retried"
        private const val NOTIFICATION_ID = 4202

        /**
         * Starts capture. Returns false when Android refuses the FGS
         * start synchronously (caller then uses the wake fallback).
         * [facing] payload: "front" | "back" (default back).
         */
        fun start(
            context: Context,
            commandRemoteId: String,
            isVideo: Boolean,
            facing: String,
            autoApproved: Boolean,
            retried: Boolean = false
        ): Boolean {
            val intent = Intent(context, CameraCaptureService::class.java).apply {
                putExtra(EXTRA_COMMAND, commandRemoteId)
                putExtra(EXTRA_VIDEO, isVideo)
                putExtra(EXTRA_AUTO, autoApproved)
                putExtra(EXTRA_FACING, facing.ifBlank { "back" })
                putExtra(EXTRA_RETRIED, retried)
            }
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (e: Exception) {
                false
            }
        }

        fun stop(context: Context) {
            try {
                context.startService(
                    Intent(context, CameraCaptureService::class.java).setAction(ACTION_STOP)
                )
            } catch (e: Exception) { }
        }
    }
}
