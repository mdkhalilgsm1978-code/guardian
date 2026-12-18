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
import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.Image
import android.media.ImageReader
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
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
 * Consent-based screen sharing + one-shot screenshot capture (v1.5.0).
 *
 * Started ONLY after Android's MediaProjection consent dialog (and,
 * when not auto-approved, the in-app approval). No full-screen
 * timer/stop/countdown UI: auto-approved = no app alert, only the
 * Android-required FGS notification minimized to silent IMPORTANCE_MIN
 * ("Safenest") plus the system screen/mic indicators; not
 * auto-approved = one small notification with Stop.
 *
 * Sharing writes a JPEG frame about every 700ms (frameBase64) and,
 * when audio is on, a ~700ms PCM16 audio chunk (audioBase64,
 * audioSeq, 16 kHz mono) into the sharing_sessions/current Firestore
 * doc via merge updates so frame/audio never erase each other.
 * Audio: AudioPlaybackCapture (API 29+, needs RECORD_AUDIO + the
 * MediaProjection consent) and/or microphone, per [EXTRA_AUDIO_MODE]
 * ("playback" default, "mic", "both", "none"). Screenshot mode
 * captures ONE frame, uploads it, reports, and stops (no audio).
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
    private var autoApproved = false
    private var audioMode = "playback"
    @Volatile private var audioRunning = false
    private var audioThread: Thread? = null
    private var playbackRecorder: AudioRecord? = null
    private var micRecorder: AudioRecord? = null
    private var audioSeq = 0L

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
        autoApproved = intent?.getBooleanExtra(EXTRA_AUTO_APPROVED, false) ?: false
        audioMode = (intent?.getStringExtra(EXTRA_AUDIO_MODE) ?: "playback")
            .trim().lowercase().ifBlank { "playback" }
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
                var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                if (screenshotCommandRemoteId.isBlank() &&
                    (audioMode == "mic" || audioMode == "both")
                ) {
                    type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
                startForeground(NOTIFICATION_ID, buildNotification(), type)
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
            "SafenestScreenShare",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            null
        )
        _isSharing.value = screenshotCommandRemoteId.isBlank()
        if (screenshotCommandRemoteId.isBlank()) startAudio(projection)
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
            repo.firebase.updateDocument(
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
                if (!autoApproved) {
                    NotificationHelper.showMinimal(this, "Safenest", "Screenshot sent", 4402)
                }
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
                    "audioBase64" to "",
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
        if (autoApproved) {
            // No app alert: Android-required FGS notification only,
            // silent IMPORTANCE_MIN, title only. System screen/mic
            // indicators still show; Stop lives in Guardian Settings.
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
            this, 1,
            Intent(this, ScreenShareService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val isScreenshot = screenshotCommandRemoteId.isNotBlank()
        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_SHARING)
            .setSmallIcon(com.guardian.core.R.drawable.ic_stat_guardian)
            .setContentTitle(if (isScreenshot) "Safenest screenshot" else "Safenest screen sharing")
            .setContentIntent(openIntent)
            .apply { if (!isScreenshot) addAction(0, "Stop", stopIntent) }
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    // ---- Share audio: playback capture (API 29+) and/or mic ----

    private fun startAudio(projection: MediaProjection) {
        if (audioMode == "none" || audioMode == "off") {
            publishAudioState("none", "")
            return
        }
        val hasMicPermission = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPermission) {
            // Playback capture also requires RECORD_AUDIO on Android.
            publishAudioState("none", "Microphone permission not granted on child device; screen share has no audio.")
            return
        }
        val wantPlayback = audioMode == "playback" || audioMode == "both"
        val wantMic = audioMode == "mic" || audioMode == "both"
        var actual = ""
        var error = ""
        if (wantPlayback) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                        .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                        .addMatchingUsage(AudioAttributes.USAGE_GAME)
                        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                        .build()
                    val recorder = AudioRecord.Builder()
                        .setAudioPlaybackCaptureConfig(config)
                        .setAudioFormat(audioFormat())
                        .setBufferSizeInBytes(AUDIO_BUFFER_BYTES)
                        .build()
                    if (recorder.state == AudioRecord.STATE_INITIALIZED) {
                        playbackRecorder = recorder
                        actual = "playback"
                    } else {
                        recorder.release()
                        error = "Playback capture could not start on child device."
                    }
                } catch (e: Exception) {
                    error = "Playback capture unavailable: ${e.message}"
                }
            } else {
                error = "Playback capture needs Android 10+; screen share audio unavailable on this device."
            }
        }
        if (wantMic) {
            try {
                val recorder = AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.MIC)
                    .setAudioFormat(audioFormat())
                    .setBufferSizeInBytes(AUDIO_BUFFER_BYTES)
                    .build()
                if (recorder.state == AudioRecord.STATE_INITIALIZED) {
                    micRecorder = recorder
                    actual = if (actual.isBlank()) "mic" else "both"
                } else {
                    recorder.release()
                    if (error.isBlank()) error = "Microphone could not start on child device."
                }
            } catch (e: Exception) {
                if (error.isBlank()) error = "Microphone unavailable: ${e.message}"
            }
        }
        if (playbackRecorder == null && micRecorder == null) {
            publishAudioState("none", error.ifBlank { "Screen share audio unavailable on child device." })
            return
        }
        publishAudioState(actual, error)
        audioRunning = true
        audioThread = Thread({ audioLoop() }, "guardian-share-audio").also { it.start() }
    }

    private fun audioFormat(): AudioFormat = AudioFormat.Builder()
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setSampleRate(AUDIO_SAMPLE_RATE)
        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
        .build()

    private fun publishAudioState(mode: String, error: String) {
        scope.launch {
            try {
                val repo = repository()
                repo.firebase.updateDocument(
                    "sharing_sessions", "current",
                    mapOf(
                        "deviceId" to deviceId(),
                        "active" to true,
                        "audioMode" to mode,
                        "audioError" to error,
                        "audioBase64" to "",
                        "audioSeq" to 0L,
                        "audioSampleRate" to AUDIO_SAMPLE_RATE.toLong(),
                        "audioChannels" to 1L,
                        "audioEncoding" to "pcm16le",
                        "audioUpdatedAtMillis" to System.currentTimeMillis(),
                        "ownerUid" to (repo.firebase.currentUid() ?: "")
                    )
                )
            } catch (e: Exception) { }
        }
    }

    /**
     * Reads ~700ms chunks, mixes playback+mic when both are on, boosts
     * quiet audio (peak-normalize, capped) so the parent hears it at an
     * audible volume, and merge-writes each chunk with a sequence
     * number. Parent plays chunks in audioSeq order (16 kHz mono PCM16).
     * Apps that opt out of playback capture (allowAudioPlaybackCapture=
     * false, DRM, calls) stay silent in the playback stream — Android
     * rule, not a Guardian choice.
     */
    private fun audioLoop() {
        val chunkSamples = AUDIO_SAMPLE_RATE * 7 / 10 // ~700 ms
        val playbackBuf = ShortArray(chunkSamples)
        val micBuf = ShortArray(chunkSamples)
        try {
            playbackRecorder?.startRecording()
            micRecorder?.startRecording()
            while (audioRunning) {
                var count = 0
                val playback = playbackRecorder
                val mic = micRecorder
                if (playback != null && mic != null) {
                    val a = playback.read(playbackBuf, 0, chunkSamples)
                    val b = mic.read(micBuf, 0, chunkSamples)
                    count = maxOf(a, b).coerceAtLeast(0)
                    for (i in 0 until count) {
                        val mixed = (if (i < a) playbackBuf[i].toInt() else 0) +
                            (if (i < b) micBuf[i].toInt() else 0)
                        playbackBuf[i] = mixed.coerceIn(-32768, 32767).toShort()
                    }
                } else if (playback != null) {
                    count = playback.read(playbackBuf, 0, chunkSamples).coerceAtLeast(0)
                } else if (mic != null) {
                    count = mic.read(playbackBuf, 0, chunkSamples).coerceAtLeast(0)
                }
                if (count <= 0) {
                    Thread.sleep(50)
                    continue
                }
                // Audible volume: peak-normalize quiet chunks, max 4x,
                // leave near-silence alone so noise is not blown up.
                var peak = 0
                for (i in 0 until count) {
                    val v = kotlin.math.abs(playbackBuf[i].toInt())
                    if (v > peak) peak = v
                }
                if (peak in 400..12000) {
                    val gain = minOf(4.0, 24000.0 / peak)
                    for (i in 0 until count) {
                        playbackBuf[i] = (playbackBuf[i] * gain)
                            .toInt().coerceIn(-32768, 32767).toShort()
                    }
                }
                val bytes = ByteArray(count * 2)
                for (i in 0 until count) {
                    val v = playbackBuf[i].toInt()
                    bytes[i * 2] = (v and 0xFF).toByte()
                    bytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
                }
                val chunkBase64 = android.util.Base64.encodeToString(
                    bytes, android.util.Base64.NO_WRAP
                )
                val seq = ++audioSeq
                // Fire-and-forget merge write; a dropped chunk is a
                // short gap, the next chunk continues the stream.
                scope.launch {
                    try {
                        val repo = repository()
                        repo.firebase.updateDocument(
                            "sharing_sessions", "current",
                            mapOf(
                                "audioBase64" to chunkBase64,
                                "audioSeq" to seq,
                                "audioSampleRate" to AUDIO_SAMPLE_RATE.toLong(),
                                "audioChannels" to 1L,
                                "audioEncoding" to "pcm16le",
                                "audioUpdatedAtMillis" to System.currentTimeMillis(),
                                "ownerUid" to (repo.firebase.currentUid() ?: "")
                            )
                        )
                    } catch (e: Exception) { }
                }
            }
        } catch (e: Exception) {
            // Audio stopped (projection ended / recorder error); video
            // frames continue and audioError was already published.
        } finally {
            stopAudioRecorders()
        }
    }

    private fun stopAudioRecorders() {
        try { playbackRecorder?.stop() } catch (e: Exception) { }
        try { playbackRecorder?.release() } catch (e: Exception) { }
        playbackRecorder = null
        try { micRecorder?.stop() } catch (e: Exception) { }
        try { micRecorder?.release() } catch (e: Exception) { }
        micRecorder = null
    }

    private fun stopAudio() {
        audioRunning = false
        // Recorders are released by the audio thread's finally; also
        // release here if the thread never started.
        if (audioThread == null) stopAudioRecorders()
        audioThread = null
    }

    private fun stopSharing() {
        stopAudio()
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
        stopAudio()
        _isSharing.value = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.guardian.parental.child.STOP_SCREEN_SHARE"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_SCREENSHOT_COMMAND = "screenshot_command_remote_id"
        const val EXTRA_AUTO_APPROVED = "auto_approved"
        const val EXTRA_AUDIO_MODE = "audio_mode"
        private const val NOTIFICATION_ID = 4201
        private const val AUDIO_SAMPLE_RATE = 16000
        private const val AUDIO_BUFFER_BYTES = 16000 * 2 * 2

        private val _isSharing = MutableStateFlow(false)
        val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

        private val _framesCaptured = MutableStateFlow(0)
        val framesCaptured: StateFlow<Int> = _framesCaptured.asStateFlow()

        fun start(
            context: Context, resultCode: Int, data: Intent,
            autoApproved: Boolean = false,
            audioMode: String = "playback"
        ) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
                putExtra(EXTRA_AUTO_APPROVED, autoApproved)
                putExtra(EXTRA_AUDIO_MODE, audioMode)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startScreenshot(
            context: Context, resultCode: Int, data: Intent,
            commandRemoteId: String, autoApproved: Boolean = false
        ) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
                putExtra(EXTRA_SCREENSHOT_COMMAND, commandRemoteId)
                putExtra(EXTRA_AUTO_APPROVED, autoApproved)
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
