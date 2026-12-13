package com.guardian.parental.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.data.GalleryItem
import com.guardian.core.designsystem.EmptyState
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.device.DeviceActions
import com.guardian.core.logic.Format
import com.guardian.parental.viewmodel.ParentViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class GalleryFilter { ALL, IMAGES, VIDEOS }

@Composable
fun GalleryScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val items by viewModel.galleryItems.collectAsStateWithLifecycle()
    val commands by viewModel.folderCommands.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(GalleryFilter.ALL) }
    var selected by remember { mutableStateOf<GalleryItem?>(null) }

    val visible = items
        .filter {
            when (filter) {
                GalleryFilter.ALL -> true
                GalleryFilter.IMAGES -> !it.isVideo
                GalleryFilter.VIDEOS -> it.isVideo
            }
        }
        .sortedByDescending { it.dateAddedMillis }

    ScreenScaffold(title = "Child gallery", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Thumbnails shared by the child device. Originals stay on the child device " +
                    "until you request a specific item and the child approves the upload.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GPill(
                    if (items.isEmpty()) "NO ITEMS SHARED YET" else "${items.size} ITEMS SHARED",
                    if (items.isEmpty()) GuardianColors.Warning else GuardianColors.Success
                )
                GPill(
                    "${items.count { !it.isVideo }} PHOTOS • ${items.count { it.isVideo }} VIDEOS",
                    GuardianBlue
                )
            }
            if (statusMessage != null) {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            statusMessage!!,
                            Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { viewModel.clearStatusMessage() }) { Text("Dismiss") }
                    }
                }
            }
            PremiumButton(
                text = "Refresh gallery index",
                onClick = { viewModel.requestGallerySync() },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.Refresh
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filter == GalleryFilter.ALL,
                    onClick = { filter = GalleryFilter.ALL },
                    label = { Text("All") }
                )
                FilterChip(
                    selected = filter == GalleryFilter.IMAGES,
                    onClick = { filter = GalleryFilter.IMAGES },
                    label = { Text("Images") }
                )
                FilterChip(
                    selected = filter == GalleryFilter.VIDEOS,
                    onClick = { filter = GalleryFilter.VIDEOS },
                    label = { Text("Videos") }
                )
            }
            if (items.isEmpty()) {
                EmptyState(
                    "No gallery shared yet",
                    "On the child device, open Guardian Child, grant the photos/videos " +
                        "permission, then tap \"Share gallery index\". Thumbnails will " +
                        "appear here. You can also tap Refresh above to ask the child " +
                        "device to sync its index."
                )
            } else if (visible.isEmpty()) {
                EmptyState(
                    "Nothing in this filter",
                    "The child device has shared ${items.size} item(s), but none match this filter."
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visible, key = { it.remoteId }) { item ->
                        GalleryThumb(item = item, onClick = { selected = item })
                    }
                }
            }
        }
    }

    selected?.let { item ->
        // A finished GALLERY_DOWNLOAD for this item can be saved directly.
        val completedDownload = commands.firstOrNull { command ->
            command.type == "GALLERY_DOWNLOAD" &&
                command.resultUrl.isNotBlank() &&
                (command.payload.split("|").getOrNull(2) == item.displayName ||
                    command.resultText.contains(item.displayName))
        }
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(item.displayName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GalleryThumb(item = item, onClick = {}, modifier = Modifier.fillMaxWidth())
                    Text(
                        "${if (item.isVideo) "Video" else "Image"} • ${Format.bytes(item.sizeBytes)} • " +
                            item.mimeType,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.dateAddedMillis > 0) {
                        Text(
                            "Added " + SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())
                                .format(Date(item.dateAddedMillis)),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (item.isVideo && item.durationMillis > 0) {
                        Text(
                            "Duration ${formatDuration(item.durationMillis)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        if (completedDownload != null) {
                            "This item was already uploaded by the child device — save it " +
                                "straight to this phone's Downloads."
                        } else {
                            "Download asks the child device to approve and upload this " +
                                "original. When it finishes, it appears in Remote commands " +
                                "history with a Download button."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (item.sizeBytes > 8L * 1024 * 1024) {
                        Text(
                            "This file is over 8 MB. Without Firebase Storage (Blaze billing), " +
                            "files transfer through Firestore with an 8 MB limit, so it cannot be downloaded this way.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                if (completedDownload != null) {
                    TextButton(
                        onClick = {
                            viewModel.downloadResult(
                                completedDownload.resultUrl,
                                item.displayName,
                                item.mimeType
                            )
                            selected = null
                        }
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null)
                        Spacer(Modifier.size(6.dp))
                        Text("Save to Downloads")
                    }
                } else {
                    TextButton(
                        onClick = {
                            viewModel.requestGalleryDownload(item)
                            selected = null
                        }
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null)
                        Spacer(Modifier.size(6.dp))
                        Text("Download")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selected = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun GalleryThumb(item: GalleryItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bitmap by produceState<Bitmap?>(null, item.remoteId, item.thumbnailBase64) {
        value = withContext(Dispatchers.Default) {
            DeviceActions.decodeBase64Bitmap(item.thumbnailBase64)
        }
    }
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        val thumb = bitmap
        if (thumb != null) {
            Image(
                bitmap = thumb.asImageBitmap(),
                contentDescription = item.displayName,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(
                if (item.isVideo) Icons.Filled.Movie else Icons.Filled.Image,
                contentDescription = item.displayName,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp)
            )
        }
        if (item.isVideo) {
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Movie,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
                if (item.durationMillis > 0) {
                    Spacer(Modifier.size(4.dp))
                    Text(
                        formatDuration(item.durationMillis),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

private fun formatDuration(durationMillis: Long): String {
    val totalSeconds = durationMillis / 1000
    return String.format(Locale.US, "%d:%02d", totalSeconds / 60, totalSeconds % 60)
}
