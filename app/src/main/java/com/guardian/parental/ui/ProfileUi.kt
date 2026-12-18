package com.guardian.parental.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.guardian.core.designsystem.GuardianColors
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Profile photo (parent + child): picked image is center-cropped to a
 * small 256px JPEG and kept as base64, so it fits preferences and one
 * Firestore doc field — no Storage/file transfer needed.
 */
suspend fun encodeProfilePhoto(context: Context, uri: Uri): String? =
    withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 256 &&
                bounds.outHeight / (sample * 2) >= 256
            ) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return@withContext null
            val side = minOf(decoded.width, decoded.height)
            val cropped = Bitmap.createBitmap(
                decoded,
                (decoded.width - side) / 2,
                (decoded.height - side) / 2,
                side, side
            )
            val scaled = Bitmap.createScaledBitmap(cropped, 256, 256, true)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (e: Exception) {
            null
        }
    }

/** Returns a launcher lambda: call it to pick a profile photo. */
@Composable
fun rememberProfilePhotoPicker(onPicked: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                encodeProfilePhoto(context, uri)?.let(onPicked)
            }
        }
    }
    return remember(launcher) { { launcher.launch("image/*") } }
}

/** Round profile avatar: photo when set, initial letter otherwise. */
@Composable
fun ProfileAvatar(name: String?, photoBase64: String?, sizeDp: Int = 44) {
    val bitmap by produceState<Bitmap?>(null, photoBase64) {
        value = if (photoBase64.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.Default) {
                try {
                    val bytes = Base64.decode(photoBase64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } catch (e: Exception) {
                    null
                }
            }
        }
    }
    val current = bitmap
    if (current != null) {
        Image(
            bitmap = current.asImageBitmap(),
            contentDescription = name ?: "Profile photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(sizeDp.dp).clip(CircleShape)
        )
    } else {
        Box(
            Modifier.size(sizeDp.dp)
                .background(
                    Brush.linearGradient(listOf(GuardianBlue, GuardianColors.Accent)),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                name?.trim()?.firstOrNull()?.uppercase() ?: "P",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

/** Real synced app icon (48px PNG base64); initial-letter fallback. */
@Composable
fun AppIcon(label: String, iconBase64: String, sizeDp: Int = 40) {
    val bitmap by produceState<Bitmap?>(null, iconBase64) {
        value = if (iconBase64.isBlank()) null else withContext(Dispatchers.Default) {
            try {
                val bytes = Base64.decode(iconBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (e: Exception) { null }
        }
    }
    val current = bitmap
    if (current != null) {
        Image(
            bitmap = current.asImageBitmap(),
            contentDescription = label,
            modifier = Modifier.size(sizeDp.dp).clip(RoundedCornerShape(12.dp))
        )
    } else {
        Box(
            Modifier.size(sizeDp.dp).clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFDDF1EE)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                label.trim().firstOrNull()?.uppercase() ?: "A",
                color = Color(0xFF0B4F4A), fontWeight = FontWeight.Bold
            )
        }
    }
}
