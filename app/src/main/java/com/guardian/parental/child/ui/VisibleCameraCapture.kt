package com.guardian.parental.child.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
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
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay

/**
 * Minimal camera capture (v1.5.0). No full-screen preview, banner,
 * countdown, timer or Stop screen. Capture runs in the background /
 * screen-off as Android allows (see CameraCaptureService, a camera
 * foreground service); Android's own camera (and microphone, for video)
 * indicators still show. Auto-approved: no app UI/notification beyond
 * the Android-required minimal FGS notification. Not auto-approved:
 * the service shows one small notification with Stop.
 *
 * [facing] is "front" or "back" (parent payload); default back.
 * Video records about 10 seconds. Photo is taken after a short
 * auto-exposure settle (no on-screen countdown).
 */
@Composable
fun VisibleCameraCapture(
    isVideo: Boolean,
    onCaptured: (File) -> Unit,
    onFailed: (String) -> Unit,
    onCancelled: () -> Unit,
    facing: String = "back",
    autoApproved: Boolean = true
) {
    val context = LocalContext.current
    val currentCaptured by rememberUpdatedState(onCaptured)
    val currentFailed by rememberUpdatedState(onFailed)
    val finished = remember { AtomicBoolean(false) }
    val controller = remember(isVideo, facing) {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(
            dir,
            if (isVideo) "video-${System.currentTimeMillis()}.mp4"
            else "photo-${System.currentTimeMillis()}.jpg"
        )
        BackgroundCameraCapture(
            context = context,
            isVideo = isVideo,
            facingFront = facing.equals("front", ignoreCase = true),
            outputFile = file,
            onCaptured = { captured ->
                if (finished.compareAndSet(false, true)) currentCaptured(captured)
            },
            onFailed = { message ->
                if (finished.compareAndSet(false, true)) currentFailed(message)
            }
        )
    }
    DisposableEffect(controller) {
        controller.start()
        onDispose { controller.close() }
    }
    LaunchedEffect(controller) {
        delay(35_000)
        if (finished.compareAndSet(false, true)) {
            controller.close()
            currentFailed("Camera did not finish on the child device within 35 seconds.")
        }
    }
    if (!autoApproved) {
        Box(
            Modifier.padding(20.dp)
                .background(Color(0xFF0B4F4A).copy(alpha = 0.78f), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text("Safenest camera", color = Color.White)
        }
    }
}

/**
 * Camera2 capture with no preview surface shown to the user (a 1x1
 * dummy surface feeds AE/AF). Used by CameraCaptureService in the
 * background and by the small composable above. Main-thread callbacks.
 */
class BackgroundCameraCapture(
    private val context: Context,
    private val isVideo: Boolean,
    private val facingFront: Boolean,
    private val outputFile: File,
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
    private var dummyTexture: SurfaceTexture? = null
    private var dummySurface: Surface? = null
    private var sensorOrientation: Int = 90
    @Volatile private var recording = false
    @Volatile private var closed = false

    fun start() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            fail("Camera permission is not granted on the child device.")
            return
        }
        thread = HandlerThread("guardian-camera").also { it.start() }
        cameraHandler = Handler(thread!!.looper)
        cameraHandler?.post { openCamera() }
    }

    private fun rotationDegrees(): Int = try {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        @Suppress("DEPRECATION")
        when (wm?.defaultDisplay?.rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
    } catch (e: Exception) {
        0
    }

    private fun orientationDegrees(): Int =
        if (facingFront) (sensorOrientation + rotationDegrees()) % 360
        else (sensorOrientation - rotationDegrees() + 360) % 360

    private fun chooseSize(sizes: Array<Size>?, maxWidth: Int, maxHeight: Int): Size {
        val candidates = sizes?.filter { it.width <= maxWidth && it.height <= maxHeight }
            .orEmpty()
        return candidates.maxByOrNull { it.width.toLong() * it.height }
            ?: sizes?.minByOrNull { it.width.toLong() * it.height }
            ?: Size(1280, 720)
    }

    private fun openCamera() {
        if (closed || done.get()) return
        try {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val wanted = if (facingFront) {
                CameraCharacteristics.LENS_FACING_FRONT
            } else {
                CameraCharacteristics.LENS_FACING_BACK
            }
            val cameraId = manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) == wanted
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
            val texture = SurfaceTexture(0).apply { setDefaultBufferSize(320, 240) }
            dummyTexture = texture
            val dummy = Surface(texture)
            dummySurface = dummy
            val surfaces = mutableListOf<Surface>(dummy)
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
            fail("Camera permission is not granted on the child device.")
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
                            dummySurface?.let { builder.addTarget(it) }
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
                            // Short AE/AF settle only — no countdown UI.
                            cameraHandler?.postDelayed({
                                if (closed || done.get()) return@postDelayed
                                if (isVideo) startRecording() else capturePhoto()
                            }, 700)
                        } catch (e: Exception) {
                            fail("Camera failed on the child device: ${e.message}")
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

    private fun capturePhoto() {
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
            builder.set(CaptureRequest.JPEG_ORIENTATION, orientationDegrees())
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
            mediaRecorder.setVideoEncodingBitRate(1_500_000)
            mediaRecorder.setVideoFrameRate(24)
            mediaRecorder.setVideoSize(videoSize.width, videoSize.height)
            mediaRecorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            if (hasAudio) {
                mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                mediaRecorder.setAudioEncodingBitRate(64_000)
                mediaRecorder.setAudioSamplingRate(44_100)
            }
            mediaRecorder.setOrientationHint(orientationDegrees())
            mediaRecorder.prepare()
            recorder = mediaRecorder
            true
        } catch (e: Exception) {
            fail("Video recorder could not start on the child device: ${e.message}")
            false
        }
    }

    private fun startRecording() {
        val mediaRecorder = recorder ?: run {
            fail("Video recorder was not ready on the child device.")
            return
        }
        try {
            mediaRecorder.start()
            recording = true
            cameraHandler?.postDelayed({ stopRecordingAndFinish() }, 10_000)
        } catch (e: Exception) {
            fail("Video recording could not start on the child device: ${e.message}")
        }
    }

    /** Stop early (small-notification Stop action) and deliver the file. */
    fun stopRecordingAndFinish() {
        if (done.get()) return
        try {
            if (recording) recorder?.stop()
        } catch (e: Exception) {
            // Stopped too early / no frames: handled by the file check.
        }
        recording = false
        if (isVideo && outputFile.exists() && outputFile.length() > 0L) {
            succeed()
        } else if (isVideo) {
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
        try { dummySurface?.release() } catch (ignored: Exception) { }
        dummySurface = null
        try { dummyTexture?.release() } catch (ignored: Exception) { }
        dummyTexture = null
        try { thread?.quitSafely() } catch (ignored: Exception) { }
        thread = null
        cameraHandler = null
    }
}
