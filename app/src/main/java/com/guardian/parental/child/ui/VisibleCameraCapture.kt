package com.guardian.parental.child.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Size
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay

/**
 * Visible in-app camera for auto-approved photo/video requests.
 *
 * Transparency rules: the preview fills the screen, a banner says the
 * Guardian camera is ON and why, a big 3-second countdown runs before a
 * photo, video shows a recording indicator + seconds left, and the child
 * can Cancel/Stop at any time. Android's camera (and microphone, when
 * audio is recorded) indicators also show. Nothing is captured silently.
 *
 * Caller must already hold the CAMERA permission. [onCaptured] receives
 * the finished file in cache/captures; [onFailed]/[onCancelled] always
 * fire instead of leaving the parent waiting.
 */
@Composable
fun VisibleCameraCapture(
    isVideo: Boolean,
    onCaptured: (File) -> Unit,
    onFailed: (String) -> Unit,
    onCancelled: () -> Unit
) {
    val context = LocalContext.current
    val currentCaptured by rememberUpdatedState(onCaptured)
    val currentFailed by rememberUpdatedState(onFailed)
    val currentCancelled by rememberUpdatedState(onCancelled)

    var cameraReady by remember { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(3) }
    var recordingSecondsLeft by remember { mutableIntStateOf(-1) }
    var finished by remember { mutableStateOf(false) }

    val controller = remember(isVideo) {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(
            dir,
            if (isVideo) "video-${System.currentTimeMillis()}.mp4"
            else "photo-${System.currentTimeMillis()}.jpg"
        )
        VisibleCameraController(
            context = context,
            isVideo = isVideo,
            outputFile = file,
            onReady = { cameraReady = true },
            onCaptured = { captured ->
                if (!finished) {
                    finished = true
                    currentCaptured(captured)
                }
            },
            onFailed = { message ->
                if (!finished) {
                    finished = true
                    currentFailed(message)
                }
            }
        )
    }

    DisposableEffect(controller) {
        onDispose { controller.close() }
    }

    // Watchdog: never leave the parent on Processing forever.
    LaunchedEffect(controller) {
        delay(35_000)
        if (!finished) {
            finished = true
            controller.close()
            currentFailed(
                "Camera did not finish on the child device within 35 seconds. " +
                    "Please try again."
            )
        }
    }

    // 3-second visible countdown, then capture / record about 10 seconds.
    LaunchedEffect(cameraReady) {
        if (!cameraReady || finished) return@LaunchedEffect
        for (n in 3 downTo 1) {
            countdown = n
            delay(1000)
            if (finished) return@LaunchedEffect
        }
        countdown = 0
        if (isVideo) {
            if (controller.startRecording()) {
                for (left in 10 downTo 0) {
                    recordingSecondsLeft = left
                    if (left == 0) break
                    delay(1000)
                    if (finished) return@LaunchedEffect
                }
                controller.stopRecordingAndFinish()
            }
        } else {
            controller.capturePhoto()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { view -> controller.attach(view) }
            },
            modifier = Modifier.fillMaxSize()
        )

        Column(
            Modifier.fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(16.dp)
        ) {
            Text(
                "Guardian camera is ON",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                if (isVideo) {
                    "Your parent requested a video (auto-approve is ON in " +
                        "Guardian Settings). Recording starts after the " +
                        "countdown and lasts about 10 seconds. Tap Stop or " +
                        "Cancel anytime."
                } else {
                    "Your parent requested a photo (auto-approve is ON in " +
                        "Guardian Settings). The photo is taken after the " +
                        "countdown. Tap Cancel anytime."
                },
                color = Color.White
            )
        }

        when {
            recordingSecondsLeft >= 0 -> {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier.size(22.dp)
                            .background(Color.Red, CircleShape)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Recording… $recordingSecondsLeft s",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 28.sp
                    )
                }
            }
            cameraReady && countdown > 0 -> Text(
                countdown.toString(),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 96.sp,
                modifier = Modifier.align(Alignment.Center)
            )
            !cameraReady -> Text(
                "Opening camera…",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        Button(
            onClick = {
                if (finished) return@Button
                if (recordingSecondsLeft > 0) {
                    controller.stopRecordingAndFinish()
                } else {
                    finished = true
                    controller.close()
                    currentCancelled()
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
            modifier = Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(20.dp)
                .height(56.dp)
        ) {
            Text(
                if (recordingSecondsLeft > 0) "Stop recording" else "Cancel",
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** Camera2 plumbing for [VisibleCameraCapture]. Main-thread callbacks. */
private class VisibleCameraController(
    private val context: Context,
    private val isVideo: Boolean,
    private val outputFile: File,
    private val onReady: () -> Unit,
    private val onCaptured: (File) -> Unit,
    private val onFailed: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val done = AtomicBoolean(false)
    private var thread: HandlerThread? = null
    private var cameraHandler: Handler? = null
    private var camera: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var recorder: MediaRecorder? = null
    private var previewSurface: Surface? = null
    private var previewSize: Size = Size(1280, 720)
    private var sensorOrientation: Int = 90
    @Volatile private var recording = false
    @Volatile private var closed = false

    fun attach(view: TextureView) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            fail("Camera permission is not granted on the child device. " +
                "Open Guardian Child and allow camera permission, then try again.")
            return
        }
        thread = HandlerThread("guardian-camera").also { it.start() }
        cameraHandler = Handler(thread!!.looper)
        view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(
                surface: SurfaceTexture, width: Int, height: Int
            ) {
                openCamera(view, width, height)
            }

            override fun onSurfaceTextureSizeChanged(
                surface: SurfaceTexture, width: Int, height: Int
            ) {
                configureTransform(view, width, height)
            }

            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                close()
                return true
            }

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
        }
        if (view.isAvailable) {
            openCamera(view, view.width, view.height)
        }
    }

    private fun displayRotation(): Int {
        val activity = context as? Activity
        @Suppress("DEPRECATION")
        return activity?.windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
    }

    private fun rotationDegrees(): Int = when (displayRotation()) {
        Surface.ROTATION_90 -> 90
        Surface.ROTATION_180 -> 180
        Surface.ROTATION_270 -> 270
        else -> 0
    }

    private fun chooseSize(sizes: Array<Size>?, maxWidth: Int, maxHeight: Int): Size {
        val candidates = sizes?.filter { it.width <= maxWidth && it.height <= maxHeight }
            .orEmpty()
        return candidates.maxByOrNull { it.width.toLong() * it.height }
            ?: sizes?.minByOrNull { it.width.toLong() * it.height }
            ?: Size(1280, 720)
    }

    private fun openCamera(view: TextureView, viewWidth: Int, viewHeight: Int) {
        if (closed || done.get()) return
        try {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
            } ?: manager.cameraIdList.firstOrNull()
            if (cameraId == null) {
                fail("No camera was found on the child device.")
                return
            }
            val characteristics = manager.getCameraCharacteristics(cameraId)
            sensorOrientation =
                characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            val map = characteristics.get(
                CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP
            )
            previewSize = chooseSize(
                map?.getOutputSizes(SurfaceTexture::class.java), 1280, 720
            )
            val texture = view.surfaceTexture ?: run {
                fail("Camera preview could not start on the child device.")
                return
            }
            texture.setDefaultBufferSize(previewSize.width, previewSize.height)
            previewSurface = Surface(texture)
            configureTransform(view, viewWidth, viewHeight)

            val surfaces = mutableListOf<Surface>()
            previewSurface?.let { surfaces += it }
            if (isVideo) {
                val videoSize = chooseSize(
                    map?.getOutputSizes(MediaRecorder::class.java), 1280, 720
                )
                if (!prepareRecorder(videoSize)) return
                recorder?.surface?.let { surfaces += it }
            } else {
                val photoSize = chooseSize(
                    map?.getOutputSizes(ImageFormat.JPEG), 1920, 1920
                )
                val reader = ImageReader.newInstance(
                    photoSize.width, photoSize.height, ImageFormat.JPEG, 2
                )
                imageReader = reader
                reader.setOnImageAvailableListener({ available ->
                    val image = try {
                        available.acquireNextImage()
                    } catch (e: Exception) {
                        null
                    } ?: return@setOnImageAvailableListener
                    try {
                        val buffer = image.planes[0].buffer
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)
                        FileOutputStream(outputFile).use { it.write(bytes) }
                        succeed()
                    } catch (e: Exception) {
                        fail("Photo could not be saved on the child device: ${e.message}")
                    } finally {
                        try { image.close() } catch (ignored: Exception) { }
                    }
                }, cameraHandler)
                surfaces += reader.surface
            }

            manager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(device: CameraDevice) {
                    camera = device
                    createSession(device, surfaces)
                }

                override fun onDisconnected(device: CameraDevice) {
                    device.close()
                    fail("Camera disconnected on the child device.")
                }

                override fun onError(device: CameraDevice, error: Int) {
                    device.close()
                    fail("Camera error on the child device (code $error).")
                }
            }, cameraHandler)
        } catch (e: SecurityException) {
            fail("Camera permission is not granted on the child device. " +
                "Open Guardian Child and allow camera permission, then try again.")
        } catch (e: Exception) {
            fail("Camera could not open on the child device: ${e.message ?: "unknown error"}")
        }
    }

    private fun createSession(device: CameraDevice, surfaces: List<Surface>) {
        try {
            @Suppress("DEPRECATION")
            device.createCaptureSession(
                surfaces,
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(captureSession: CameraCaptureSession) {
                        if (closed || done.get()) return
                        session = captureSession
                        try {
                            val template = if (isVideo) {
                                CameraDevice.TEMPLATE_RECORD
                            } else {
                                CameraDevice.TEMPLATE_PREVIEW
                            }
                            val builder = device.createCaptureRequest(template)
                            previewSurface?.let { builder.addTarget(it) }
                            if (isVideo) recorder?.surface?.let { builder.addTarget(it) }
                            builder.set(
                                CaptureRequest.CONTROL_AF_MODE,
                                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                            )
                            builder.set(
                                CaptureRequest.CONTROL_AE_MODE,
                                CaptureRequest.CONTROL_AE_MODE_ON
                            )
                            captureSession.setRepeatingRequest(
                                builder.build(), null, cameraHandler
                            )
                            mainHandler.post { if (!done.get()) onReady() }
                        } catch (e: Exception) {
                            fail("Camera preview failed on the child device: ${e.message}")
                        }
                    }

                    override fun onConfigureFailed(captureSession: CameraCaptureSession) {
                        fail("Camera could not be configured on the child device.")
                    }
                },
                cameraHandler
            )
        } catch (e: Exception) {
            fail("Camera session failed on the child device: ${e.message}")
        }
    }

    fun capturePhoto() {
        val device = camera
        val captureSession = session
        val reader = imageReader
        if (device == null || captureSession == null || reader == null) {
            fail("Camera was not ready on the child device.")
            return
        }
        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
            builder.addTarget(reader.surface)
            builder.set(
                CaptureRequest.CONTROL_AF_MODE,
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            )
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            builder.set(
                CaptureRequest.JPEG_ORIENTATION,
                (sensorOrientation - rotationDegrees() + 360) % 360
            )
            captureSession.capture(builder.build(), null, cameraHandler)
        } catch (e: Exception) {
            fail("Photo capture failed on the child device: ${e.message}")
        }
    }

    private fun prepareRecorder(videoSize: Size): Boolean {
        return try {
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            val hasAudio = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasAudio) mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            mediaRecorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mediaRecorder.setOutputFile(outputFile.absolutePath)
            // ~1.5 Mbps keeps a 10-second video around 2 MB, well under the
            // 8 MB Firestore transfer limit.
            mediaRecorder.setVideoEncodingBitRate(1_500_000)
            mediaRecorder.setVideoFrameRate(24)
            mediaRecorder.setVideoSize(videoSize.width, videoSize.height)
            mediaRecorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            if (hasAudio) {
                mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                mediaRecorder.setAudioEncodingBitRate(64_000)
                mediaRecorder.setAudioSamplingRate(44_100)
            }
            mediaRecorder.setOrientationHint(
                (sensorOrientation - rotationDegrees() + 360) % 360
            )
            mediaRecorder.prepare()
            recorder = mediaRecorder
            true
        } catch (e: Exception) {
            fail("Video recorder could not start on the child device: ${e.message}")
            false
        }
    }

    fun startRecording(): Boolean {
        val mediaRecorder = recorder ?: run {
            fail("Video recorder was not ready on the child device.")
            return false
        }
        return try {
            mediaRecorder.start()
            recording = true
            true
        } catch (e: Exception) {
            fail("Video recording could not start on the child device: ${e.message}")
            false
        }
    }

    fun stopRecordingAndFinish() {
        if (done.get()) return
        try {
            if (recording) recorder?.stop()
        } catch (e: Exception) {
            // Stopped too early / no frames: handled by the file check below.
        }
        recording = false
        if (outputFile.exists() && outputFile.length() > 0L) {
            succeed()
        } else {
            fail("Video recording produced no file on the child device.")
        }
    }

    private fun succeed() {
        if (!done.compareAndSet(false, true)) return
        val file = outputFile
        closeInternal()
        mainHandler.post { onCaptured(file) }
    }

    private fun fail(message: String) {
        if (!done.compareAndSet(false, true)) return
        closeInternal()
        mainHandler.post { onFailed(message) }
    }

    fun close() {
        // UI going away without a result: just release hardware. The
        // composable watchdog / caller reports the command outcome.
        done.set(true)
        closeInternal()
    }

    private fun closeInternal() {
        if (closed) return
        closed = true
        try { session?.close() } catch (ignored: Exception) { }
        session = null
        try { camera?.close() } catch (ignored: Exception) { }
        camera = null
        try { imageReader?.close() } catch (ignored: Exception) { }
        imageReader = null
        try {
            if (recording) recorder?.stop()
        } catch (ignored: Exception) { }
        recording = false
        try { recorder?.release() } catch (ignored: Exception) { }
        recorder = null
        try { previewSurface?.release() } catch (ignored: Exception) { }
        previewSurface = null
        try { thread?.quitSafely() } catch (ignored: Exception) { }
        thread = null
        cameraHandler = null
    }

    /** Standard Camera2 preview transform so the preview is not stretched. */
    private fun configureTransform(view: TextureView, viewWidth: Int, viewHeight: Int) {
        if (viewWidth == 0 || viewHeight == 0) return
        val rotation = displayRotation()
        val matrix = Matrix()
        val viewRect = RectF(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
        val centerX = viewRect.centerX()
        val centerY = viewRect.centerY()
        if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
            val bufferRect = RectF(
                0f, 0f, previewSize.height.toFloat(), previewSize.width.toFloat()
            )
            bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY())
            matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
            val scale = maxOf(
                viewHeight.toFloat() / previewSize.height,
                viewWidth.toFloat() / previewSize.width
            )
            matrix.postScale(scale, scale, centerX, centerY)
            matrix.postRotate((90 * (rotation - 2)).toFloat(), centerX, centerY)
        } else if (rotation == Surface.ROTATION_180) {
            matrix.postRotate(180f, centerX, centerY)
        }
        view.setTransform(matrix)
    }
}
