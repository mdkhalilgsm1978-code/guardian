package com.guardian.parental.child.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.guardian.core.data.GuardianDatabase
import com.guardian.core.data.GuardianPreferences
import com.guardian.core.data.GuardianRepository
import com.guardian.core.firebase.FirebaseGateway
import com.guardian.core.notifications.NotificationHelper
import com.guardian.parental.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

/**
 * Consent-based screen sharing + one-shot screenshot capture.
 *
 * Started ONLY after the child accepts Android's MediaProjection permission
 * dialog (for sharing, after also approving the parent's request in the
 * app). Shows a persistent foreground notification with a Stop action.
 * Sharing writes a JPEG frame about every 700ms as base64 into the
 * sharing_sessions Firestore doc (no Firebase Storage / Blaze needed) — the parent sees a near-live preview
 * (about 1 fps), labelled honestly. Screenshot mode captures ONE frame,
 * uploads it, reports the command result, and stops.
 */
class ScreenShareService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastFrameAtMillis = 0L
    private var uploading = false
    private var screenshotCommandRemoteId: String = ""
    private var screenshotDone = false
    private var captureStartedAtMillis = 0L
    private var readerThread: HandlerThread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            scope.launch { publishSessionActive(false) }
            stopSharing()
            return START_NOT_STICKY
        }
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        screenshotCommandRemoteId = intent?.getStringExtra(EXTRA_SCREENSHOT_COMMAND) ?: ""
        screenshotDone = false
        captureStartedAtMillis = System.currentTimeMillis()
        if (resultCode == 0 || data == null) {
            if (screenshotCommandRemoteId.isNotBlank()) {
                scope.launch {
                    repository().reportCommandResult(
                        screenshotCommandRemoteId, "Failed",
                        resultText = "Screenshot permission was not granted on the child device."
                    )
                }
            }
            stopSelf()
            return START_NOT_STICKY
        }

        NotificationHelper.ensureChannels(this)
        try {
            // Android 10+ (required on 14+): declare the mediaProjection FGS
            // type explicitly, BEFORE getMediaProjection, or the system
            // throws SecurityException and no result is ever reported.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID, buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, buildNotification())
            }
        } catch (e: Exception) {
            reportScreenshotFailure("Could not start screen capture service: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        // Watchdog: if no frame arrives (projection denied/black screen),
        // report Failed instead of leaving the parent on Pending forever.
        if (screenshotCommandRemoteId.isNotBlank()) {
            scope.launch {
                kotlinx.coroutines.delay(20_000)
                if (!screenshotDone) {
                    screenshotDone = true
                    reportScreenshotFailure(
                        "No screen frame was captured on the child device within 20 seconds. " +
                            "Please approve the Android screen-capture prompt and try again."
                    )
                    stopSharing()
                }
            }
        }

        val projectionManager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = try {
            projectionManager.getMediaProjection(resultCode, data)
        } catch (e: Exception) {
            reportScreenshotFailure("Screen capture permission was rejected by Android: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        mediaProjection = projection
        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopSharing()
            }
        }, null)

        val windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        val fullWidth = metrics.widthPixels.coerceAtLeast(320)
        val fullHeight = metrics.heightPixels.coerceAtLeast(480)
        // Capture at most 720px wide to keep frame uploads small/fast.
        val scale = (720f / fullWidth).coerceAtMost(1f)
        val width = (fullWidth * scale).toInt().coerceAtLeast(320)
        val height = (fullHeight * scale).toInt().coerceAtLeast(480)
        val density = metrics.densityDpi

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        reader.setOnImageAvailableListener({ available ->
            val image = try {
                available.acquireLatestImage()
            } catch (e: Exception) {
                null
            } ?: return@setOnImageAvailableListener
            try {
                _framesCaptured.value += 1
                val now = System.currentTimeMillis()
                val isScreenshot = screenshotCommandRemoteId.isNotBlank()
                if (isScreenshot) {
                    // Skip frames from the first 700ms (consent dialog still
                    // on screen / black first frame), then capture one frame.
                    val readyAt = captureStartedAtMillis + 700
                    if (!screenshotDone && now >= readyAt) {
                        screenshotDone = true
                        val bitmap = imageToBitmap(image, width, height)
                        image.close()
                        scope.launch { uploadScreenshot(bitmap) }
                    } else {
                        image.close()
                    }
                } else if (now - lastFrameAtMillis >= 700 && !uploading) {
                    lastFrameAtMillis = now
                    val bitmap = imageToBitmap(image, width, height)
                    image.close()
                    scope.launch { uploadFrame(bitmap) }
                } else {
                    image.close()
                }
            } catch (e: Exception) {
                try { image.close() } catch (ignored: Exception) { }
            }
        }, Handler(HandlerThread("guardian-capture").also { readerThread = it; it.start() }.looper))

        virtualDisplay = projection.createVirtualDisplay(
            "GuardianScreenShare",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            null
        )
        _isSharing.value = screenshotCommandRemoteId.isBlank()
        return START_NOT_STICKY
    }

    private fun imageToBitmap(image: Image, width: Int, height: Int): Bitmap? {
        return try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * width
            val bitmapWidth = width + rowPadding / pixelStride
            val bitmap = Bitmap.createBitmap(bitmapWidth, height, Bitmap.Config.ARGB_8888)
            bitmap.copyPixelsFromBuffer(buffer)
            if (bitmapWidth != width) {
                Bitmap.createBitmap(bitmap, 0, 0, width, height)
            } else {
                bitmap
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun reportScreenshotFailure(message: String) {
        val id = screenshotCommandRemoteId
        if (id.isBlank()) return
        scope.launch {
            try {
                repository().reportCommandResult(id, "Failed", resultText = message)
            } catch (ignored: Exception) { }
        }
    }

    private fun repository(): GuardianRepository = GuardianRepository(
        GuardianDatabase.get(this),
        GuardianPreferences(this),
        FirebaseGateway(this)
    )

    private suspend fun deviceId(): String =
        GuardianPreferences(this).deviceId.first() ?: "child-device"

    private suspend fun uploadFrame(bitmap: Bitmap?) {
        if (bitmap == null || uploading) return
        uploading = true
        try {
            val repo = repository()
            // Single Firestore doc field (frameBase64), overwritten each frame.
            // Scale to max 720px wide and keep base64 well under the 1 MB doc limit.
            var scaled = bitmap
            if (bitmap.width > 720) {
                val h = (720f * bitmap.height / bitmap.width).toInt().coerceAtLeast(1)
                scaled = Bitmap.createScaledBitmap(bitmap, 720, h, true)
            }
            var quality = 55
            var out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            while (out.size() > 650_000 && quality > 25) {
                quality -= 15
                out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            val frameBase64 = android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
            val id = deviceId()
            repo.firebase.pushDocument(
                "sharing_sessions", "current",
                mapOf(
                    "deviceId" to id,
                    "frameUrl" to "",
                    "frameBase64" to frameBase64,
                    "active" to true,
                    "updatedAtMillis" to System.currentTimeMillis(),
                    "ownerUid" to (repo.firebase.currentUid() ?: "")
                )
            )
        } catch (e: Exception) {
            // Frame dropped; next frame retries. Session stays visible/stoppable.
        } finally {
            uploading = false
        }
    }

    private suspend fun uploadScreenshot(bitmap: Bitmap?) {
        val repo = repository()
        try {
            if (bitmap == null) {
                repo.reportCommandResult(
                    screenshotCommandRemoteId, "Failed",
                    resultText = "Could not capture the screen on the child device."
                )
                return
            }
            // Compress (scale + quality steps) to at most ~2 MB for Firestore transfer.
            var scaled = bitmap
            if (bitmap.width > 1600) {
                val h = (1600f * bitmap.height / bitmap.width).toInt().coerceAtLeast(1)
                scaled = Bitmap.createScaledBitmap(bitmap, 1600, h, true)
            }
            var quality = 80
            var out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            while (out.size() > 2 * 1024 * 1024 && quality > 30) {
                quality -= 15
                out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            // Kind/device/command metadata so it lands in the parent
            // Folder; gateway retries once, failure queues pending sync
            // and is reported Failed below (never silent).
            val uploaded = repo.uploadMediaBytes(
                "screenshots/screenshot-${System.currentTimeMillis()}.jpg",
                out.toByteArray(), "image/jpeg",
                kind = "screenshot",
                commandRemoteId = screenshotCommandRemoteId
            )
            val url = uploaded.getOrNull()
            if (url != null) {
                repo.reportCommandResult(
                    screenshotCommandRemoteId, "Completed",
                    resultUrl = url,
                    resultText = "Screenshot taken on child device. It is in Folder."
                )
                NotificationHelper.showAlert(
                    this, "Screenshot sent",
                    "The screenshot you approved was sent to your parent."
                )
            } else {
                repo.reportCommandResult(
                    screenshotCommandRemoteId, "Failed",
                    resultText = uploaded.exceptionOrNull()?.message ?: "Screenshot upload failed."
                )
            }
        } catch (e: Exception) {
            try {
                repo.reportCommandResult(
                    screenshotCommandRemoteId, "Failed",
                    resultText = "Screenshot failed on child device: ${e.message ?: "unknown error"}"
                )
            } catch (ignored: Exception) { }
        } finally {
            stopSharing()
        }
    }

    private suspend fun publishSessionActive(active: Boolean) {
        try {
            val repo = repository()
            repo.firebase.updateDocument(
                "sharing_sessions", "current",
                mapOf(
                    "active" to active,
                    "updatedAtMillis" to System.currentTimeMillis(),
                    "ownerUid" to (repo.firebase.currentUid() ?: "")
                )
            )
        } catch (e: Exception) {
            // Best effort.
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, ScreenShareService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val isScreenshot = screenshotCommandRemoteId.isNotBlank()
        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_SHARING)
            .setSmallIcon(com.guardian.core.R.drawable.ic_stat_guardian)
            .setContentTitle(
                if (isScreenshot) "Guardian is taking the screenshot you approved"
                else "Guardian screen sharing is ON"
            )
            .setContentText(
                if (isScreenshot) "One screenshot will be sent to your parent."
                else "Your screen is being shared with your parent. Tap Stop to end."
            )
            .setContentIntent(openIntent)
            .addAction(0, "Stop sharing", stopIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
    }

    private fun stopSharing() {
        if (_isSharing.value) {
            scope.launch { publishSessionActive(false) }
        }
        _isSharing.value = false
        try { virtualDisplay?.release() } catch (e: Exception) { }
        virtualDisplay = null
        try { imageReader?.close() } catch (e: Exception) { }
        imageReader = null
        try { mediaProjection?.stop() } catch (e: Exception) { }
        mediaProjection = null
        try { readerThread?.quitSafely() } catch (e: Exception) { }
        readerThread = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        _isSharing.value = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.guardian.parental.child.STOP_SCREEN_SHARE"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_SCREENSHOT_COMMAND = "screenshot_command_remote_id"
        private const val NOTIFICATION_ID = 4201

        private val _isSharing = MutableStateFlow(false)
        val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

        private val _framesCaptured = MutableStateFlow(0)
        val framesCaptured: StateFlow<Int> = _framesCaptured.asStateFlow()

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startScreenshot(context: Context, resultCode: Int, data: Intent, commandRemoteId: String) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
                putExtra(EXTRA_SCREENSHOT_COMMAND, commandRemoteId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, ScreenShareService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}
