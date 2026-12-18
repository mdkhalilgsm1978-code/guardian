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
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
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
    val online by viewModel.childOnline.collectAsStateWithLifecycle()

    // Unlink / device switch empties the gallery: an open item dialog
    // for the old device must not linger.
    LaunchedEffect(items) {
        if (selected != null && items.none { it.remoteId == selected!!.remoteId }) {
            selected = null
        }
    }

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
            Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DeviceGateCard(viewModel)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GPill(
                    "${items.size} ITEMS",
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                        TextButton(onClick = { viewModel.clearStatusMessage() }) { Text("Dismiss") }
                    }
                }
            }
            PremiumButton(
                text = "Sync gallery",
                onClick = { viewModel.requestGallerySync() },
                modifier = Modifier.fillMaxWidth(),
                enabled = online,
                icon = Icons.Rounded.Refresh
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
            if (items.isEmpty() || visible.isEmpty()) {
                Box(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(if (items.isEmpty()) "No gallery yet" else "Nothing here")
                }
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
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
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
                    if (item.sizeBytes > 8L * 1024 * 1024) {
                        Text(
                            "File over 8 MB",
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
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.size(6.dp))
                        Text("Save")
                    }
                } else {
                    TextButton(
                        enabled = online,
                        onClick = {
                            viewModel.requestGalleryDownload(item)
                            selected = null
                        }
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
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
            .clip(RoundedCornerShape(16.dp))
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
                if (item.isVideo) Icons.Rounded.Movie else Icons.Rounded.Image,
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
                    Icons.Rounded.Movie,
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
