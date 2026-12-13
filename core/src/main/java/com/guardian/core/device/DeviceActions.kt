package com.guardian.core.device

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaMetadataRetriever
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.util.Base64
import android.util.Size
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.guardian.core.R
import com.guardian.core.data.GalleryItem
import com.guardian.core.notifications.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Visible, consent-based device actions executed on the child device.
 * Nothing here is silent: flashlight/open-app show notifications, gallery
 * access needs the Android media permission granted in the Child app, and
 * downloads only happen for items the parent explicitly requested.
 */
object DeviceActions {

    // ---- Flashlight ----

    private fun torchCameraId(context: Context): String? {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
        return try {
            manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (e: Exception) {
            null
        }
    }

    @Volatile
    var flashlightOn: Boolean = false
        private set

    /** Returns true when the torch state was applied. Shows a notification with a Stop action while on. */
    fun setFlashlight(context: Context, on: Boolean, stopIntent: Intent? = null): Boolean {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
        val cameraId = torchCameraId(context) ?: return false
        return try {
            manager.setTorchMode(cameraId, on)
            flashlightOn = on
            if (on) {
                NotificationHelper.ensureChannels(context)
                val builder = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_SHARING)
                    .setSmallIcon(R.drawable.ic_stat_guardian)
                    .setContentTitle("Guardian flashlight is ON")
                    .setContentText("Your parent turned the flashlight on. Tap to open Guardian and stop it.")
                    .setOngoing(true)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                if (launch != null) {
                    builder.setContentIntent(
                        PendingIntent.getActivity(
                            context, 4301, launch,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                }
                if (stopIntent != null) {
                    builder.addAction(
                        0, "Stop flashlight",
                        PendingIntent.getService(
                            context, 4302, stopIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                }
                try {
                    NotificationManagerCompat.from(context).notify(4301, builder.build())
                } catch (e: SecurityException) {
                    // Notification permission not granted; torch state still visible physically.
                }
            } else {
                val manager2 = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                manager2?.cancel(4301)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    // ---- Open app ----

    /**
     * Tries to open [packageName] visibly. When Android blocks background
     * activity starts, posts a high-priority notification the child taps to
     * open the app. Returns a human-readable result.
     */
    fun openApp(context: Context, packageName: String, appLabel: String): String {
        val launch = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return "App $packageName is not installed or has no launcher screen on the child device."
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        NotificationHelper.showAlert(
            context,
            "Guardian: opening $appLabel",
            "Your parent asked Guardian to open $appLabel on this phone."
        )
        return try {
            context.startActivity(launch)
            "Opened $appLabel on the child device."
        } catch (e: Exception) {
            // Background start blocked: notification with tap-to-open.
            NotificationHelper.ensureChannels(context)
            val pending = PendingIntent.getActivity(
                context, packageName.hashCode(), launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_stat_guardian)
                .setContentTitle("Tap to open $appLabel")
                .setContentText("Your parent asked Guardian to open $appLabel. Tap this notification to open it.")
                .setContentIntent(pending)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            try {
                NotificationManagerCompat.from(context).notify(packageName.hashCode(), notification)
            } catch (se: SecurityException) {
                // No notification permission.
            }
            "Android blocked opening $appLabel in the background, so a tap-to-open notification was shown on the child device."
        }
    }

    // ---- Alert sound ----

    fun playAlertSound(context: Context) {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            RingtoneManager.getRingtone(context, uri)?.play()
        } catch (e: Exception) {
            try {
                ToneGenerator(AudioManager.STREAM_ALARM, 100)
                    .startTone(ToneGenerator.TONE_PROP_BEEP, 1500)
            } catch (ignored: Exception) {
            }
        }
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400), -1))
        } catch (e: Exception) {
            // Vibration unavailable.
        }
    }

    // ---- Gallery ----

    fun hasMediaPermission(context: Context): Boolean {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(
                android.Manifest.permission.READ_MEDIA_IMAGES,
                android.Manifest.permission.READ_MEDIA_VIDEO
            )
        } else {
            listOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        return permissions.any {
            androidx.core.content.ContextCompat.checkSelfPermission(context, it) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Reads the latest images/videos from MediaStore (metadata + small
     * thumbnail only). Caller must have media permission; returns empty
     * otherwise. Originals are never read here.
     */
    fun queryGallery(context: Context, deviceId: String, limit: Int = 200): List<GalleryItem> {
        if (!hasMediaPermission(context)) return emptyList()
        val items = mutableListOf<GalleryItem>()
        items += queryMedia(context, deviceId, isVideo = false, limit = limit)
        items += queryMedia(context, deviceId, isVideo = true, limit = limit)
        return items.sortedByDescending { it.dateAddedMillis }.take(limit)
    }

    private fun queryMedia(context: Context, deviceId: String, isVideo: Boolean, limit: Int): List<GalleryItem> {
        val collection = if (isVideo) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED
        ) + if (isVideo) arrayOf(MediaStore.Video.Media.DURATION) else emptyArray()
        val result = mutableListOf<GalleryItem>()
        try {
            context.contentResolver.query(
                collection, projection, null, null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val sizeIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val dateIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val durationIndex = if (isVideo) {
                    cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                } else {
                    -1
                }
                while (cursor.moveToNext() && result.size < limit) {
                    val id = cursor.getLong(idIndex)
                    val uri = ContentUris.withAppendedId(collection, id)
                    result += GalleryItem(
                        remoteId = "$deviceId:$id",
                        deviceId = deviceId,
                        mediaStoreId = id,
                        displayName = cursor.getString(nameIndex) ?: "media-$id",
                        mimeType = cursor.getString(mimeIndex) ?: if (isVideo) "video/mp4" else "image/jpeg",
                        sizeBytes = cursor.getLong(sizeIndex),
                        dateAddedMillis = cursor.getLong(dateIndex) * 1000L,
                        durationMillis = if (durationIndex >= 0) cursor.getLong(durationIndex) else 0L,
                        isVideo = isVideo,
                        thumbnailBase64 = thumbnailBase64(context, uri, isVideo),
                        updatedAtMillis = System.currentTimeMillis()
                    )
                }
            }
        } catch (e: Exception) {
            // Permission revoked mid-query or provider error: return what we have.
        }
        return result
    }

    private fun thumbnailBase64(context: Context, uri: Uri, isVideo: Boolean): String {
        return try {
            val bitmap: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(uri, Size(160, 160), null)
            } else if (isVideo) {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(context, uri)
                val frame = retriever.getFrameAtTime(0)
                retriever.release()
                frame
            } else {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }
            if (bitmap == null) {
                ""
            } else {
                val scaled = Bitmap.createScaledBitmap(bitmap, 160, (160f * bitmap.height / bitmap.width.coerceAtLeast(1)).toInt().coerceIn(40, 320), true)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 55, out)
                Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            }
        } catch (e: Exception) {
            ""
        }
    }

    /** Copies one gallery original (by MediaStore id) into a cache file for upload. */
    fun copyGalleryItemToCache(context: Context, mediaStoreId: Long, isVideo: Boolean, displayName: String): File? {
        val collection = if (isVideo) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val uri = ContentUris.withAppendedId(collection, mediaStoreId)
        return try {
            val dir = File(context.cacheDir, "gallery_upload").apply { mkdirs() }
            val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val file = File(dir, safeName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            file
        } catch (e: Exception) {
            null
        }
    }

    // ---- Downloads / remote bitmap ----

    /** Downloads an https [url] into the public Downloads folder. */
    suspend fun downloadToDownloads(context: Context, url: String, displayName: String, mimeType: String): String {
        val bytes = try {
            withContext(Dispatchers.IO) {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 15000
                connection.readTimeout = 60000
                connection.inputStream.use { it.readBytes() }
            }
        } catch (e: Exception) {
            return "Download failed: ${e.message}"
        }
        return downloadBytesToDownloads(context, bytes, displayName, mimeType)
    }

    /** Saves already-downloaded [bytes] into the public Downloads folder. */
    suspend fun downloadBytesToDownloads(
        context: Context,
        bytes: ByteArray,
        displayName: String,
        mimeType: String
    ): String = withContext(Dispatchers.IO) {
        try {
            val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext "Could not create the download file."
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: return@withContext "Could not write the download file."
            } else {
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                dir.mkdirs()
                File(dir, safeName).writeBytes(bytes)
            }
            "Saved $safeName to Downloads."
        } catch (e: Exception) {
            "Download failed: ${e.message}"
        }
    }

    suspend fun loadBitmapFromUrl(url: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 10000
            connection.readTimeout = 20000
            connection.inputStream.use { BitmapFactory.decodeStream(it) }
        } catch (e: Exception) {
            null
        }
    }

    fun decodeBase64Bitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (e: Exception) {
            null
        }
    }
}
