package com.guardian.parental.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.data.RemoteCommand
import com.guardian.core.designsystem.EmptyState
import com.guardian.core.designsystem.ErrorState
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.designsystem.StatusPill
import com.guardian.core.logic.Format
import com.guardian.parental.viewmodel.FolderEntry
import com.guardian.parental.viewmodel.ParentViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Parent Folder: every screenshot/photo/video/voice/gallery file received
 * from the child device arrives here automatically (completed
 * file_transfers owned by the parent, merged with media command results).
 * Failed and in-progress media requests are shown with their status so a
 * capture that never arrived is never silent.
 */
@Composable
fun FolderScreen(viewModel: ParentViewModel, onBack: (() -> Unit)? = null) {
    val entries by viewModel.folderEntries.collectAsStateWithLifecycle()
    val failed by viewModel.failedMediaCommands.collectAsStateWithLifecycle()
    val pending by viewModel.pendingMediaCommands.collectAsStateWithLifecycle()
    val loading by viewModel.folderLoading.collectAsStateWithLifecycle()
    val error by viewModel.folderError.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var filter by remember { mutableStateOf("all") }
    var selected by remember { mutableStateOf<FolderEntry?>(null) }
    var pendingDelete by remember { mutableStateOf<FolderEntry?>(null) }

    LaunchedEffect(Unit) { viewModel.refreshFolder() }
    // Viewing Folder marks media results seen (history cleanup only;
    // Folder files themselves are unaffected).
    LaunchedEffect(entries.size, failed.size) {
        if (entries.isNotEmpty() || failed.isNotEmpty()) {
            viewModel.markFolderResultsSeen()
        }
    }

    val deviceName: (String) -> String? = { deviceId ->
        devices.firstOrNull { it.deviceId == deviceId }
            ?.let { it.deviceName.ifBlank { it.model } }
            ?.takeIf { it.isNotBlank() }
    }
    val visible = if (filter == "all") entries else entries.filter { it.kind == filter }

    ScreenScaffold(title = "Folder", onBack = onBack) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Everything received from your child's phone — screenshots, " +
                        "photos, videos, voice messages and gallery files — " +
                        "arrives here automatically.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (statusMessage != null) {
                item {
                    SectionCard {
                        Text(
                            statusMessage!!,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        "all" to "All",
                        "screenshot" to "Screenshots",
                        "photo" to "Photos",
                        "video" to "Videos",
                        "voice" to "Voice",
                        "gallery" to "Gallery"
                    ).forEach { (key, label) ->
                        FolderChip(label, filter == key) { filter = key }
                    }
                    TextButton(onClick = { viewModel.refreshFolder() }) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(" Refresh")
                    }
                }
            }

            when {
                loading && entries.isEmpty() -> item {
                    Column(
                        Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = GuardianColors.Primary)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Loading Folder…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                error != null && entries.isEmpty() -> item {
                    ErrorState(error!!, onRetry = { viewModel.refreshFolder() })
                }
                visible.isEmpty() -> item {
                    EmptyState(
                        title = "Nothing here yet",
                        message = "Request a screenshot, photo or video from Remote " +
                            "commands, or wait for a voice message — received " +
                            "files appear in this Folder automatically.",
                        actionText = "Refresh",
                        onAction = { viewModel.refreshFolder() }
                    )
                }
                else -> {
                    if (error != null) {
                        item {
                            ErrorState(error!!, onRetry = { viewModel.refreshFolder() })
                        }
                    }
                    // Two-column grid as chunked rows inside the LazyColumn
                    // (a nested lazy grid would need a fixed height).
                    val rows = visible.chunked(2)
                    items(rows.size) { rowIndex ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            for (entry in rows[rowIndex]) {
                                Box(Modifier.weight(1f)) {
                                    FolderGridItem(
                                        entry = entry,
                                        deviceName = deviceName(entry.deviceId),
                                        viewModel = viewModel,
                                        onClick = { selected = entry }
                                    )
                                }
                            }
                            if (rows[rowIndex].size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            if (pending.isNotEmpty()) {
                item {
                    Text(
                        "In progress",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(pending.size) { index ->
                    MediaCommandRow(pending[index], failed = false)
                }
            }
            if (failed.isNotEmpty()) {
                item {
                    Text(
                        "Failed requests",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "These captures did not arrive. The reason from the " +
                            "child phone is shown — nothing fails silently.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                items(failed.size) { index ->
                    MediaCommandRow(
                        failed[index],
                        failed = true,
                        onDelete = { viewModel.deleteCommandHistory(failed[index]) }
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    val current = selected
    if (current != null) {
        FolderViewerDialog(
            entry = current,
            deviceName = deviceName(current.deviceId),
            viewModel = viewModel,
            onDismiss = { selected = null },
            onDelete = {
                selected = null
                pendingDelete = current
            }
        )
    }

    val toDelete = pendingDelete
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
            title = { Text("Delete from Folder?") },
            text = {
                Text(
                    "\"${toDelete.name}\" will be deleted from Guardian cloud " +
                        "storage and hidden on this phone. Copies already " +
                        "downloaded to Downloads are not touched."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    viewModel.deleteFolderEntry(toDelete)
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun FolderChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) GuardianColors.Primary
        else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier.background(bg, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(label, color = fg, fontWeight = FontWeight.SemiBold)
    }
}

private fun kindIcon(kind: String): ImageVector = when (kind) {
    "screenshot" -> Icons.Filled.Screenshot
    "photo" -> Icons.Filled.CameraAlt
    "video" -> Icons.Filled.Videocam
    "voice" -> Icons.Filled.Mic
    "gallery" -> Icons.Filled.PhotoLibrary
    else -> Icons.Filled.Description
}

private fun kindLabel(kind: String): String = when (kind) {
    "screenshot" -> "Screenshot"
    "photo" -> "Photo"
    "video" -> "Video"
    "voice" -> "Voice"
    "gallery" -> "Gallery"
    else -> "File"
}

private fun formatDate(millis: Long): String =
    if (millis <= 0) "Unknown date"
    else SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(millis))

@Composable
private fun FolderGridItem(
    entry: FolderEntry,
    deviceName: String?,
    viewModel: ParentViewModel,
    onClick: () -> Unit
) {
    val isImage = entry.mimeType.startsWith("image/") ||
        entry.kind in setOf("screenshot", "photo") ||
        (entry.kind == "gallery" && !entry.mimeType.startsWith("video/"))
    SectionCard(onClick = onClick) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (isImage) {
                val bitmapState by produceState<Bitmap?>(null, entry.reference) {
                    value = viewModel.loadFolderThumbnail(entry.reference)
                }
                val bitmap = bitmapState
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = entry.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        kindIcon(entry.kind),
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        kindIcon(entry.kind),
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        tint = GuardianColors.Primary
                    )
                    if (entry.kind == "video" || entry.kind == "voice") {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Play",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                kindIcon(entry.kind),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = GuardianColors.Primary
            )
            Spacer(Modifier.size(6.dp))
            Text(
                kindLabel(entry.kind),
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodySmall
            )
            if (entry.sizeBytes > 0) {
                Text(
                    " • ${Format.bytes(entry.sizeBytes)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Text(
            entry.name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            formatDate(entry.createdAtMillis) +
                (deviceName?.let { " • $it" } ?: ""),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2
        )
    }
}

@Composable
private fun MediaCommandRow(
    command: RemoteCommand,
    failed: Boolean,
    onDelete: (() -> Unit)? = null
) {
    val kind = when (command.type) {
        "SCREENSHOT_REQUEST" -> "screenshot"
        "PHOTO_REQUEST" -> "photo"
        "VIDEO_REQUEST" -> "video"
        else -> "gallery"
    }
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (failed) Icons.Filled.Warning else kindIcon(kind),
                contentDescription = null,
                tint = if (failed) GuardianColors.Danger else GuardianColors.Warning
            )
            Spacer(Modifier.size(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${kindLabel(kind)} request — ${command.status}",
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    formatDate(command.createdAtMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(
                command.status,
                if (failed) GuardianColors.Danger else GuardianColors.Warning
            )
            if (failed && onDelete != null) {
                androidx.compose.material3.IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Delete failed request",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        if (command.resultText.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                command.resultText,
                color = if (failed) GuardianColors.Danger
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        } else if (!failed) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Waiting for the child phone. The file will appear above " +
                    "when it arrives; if it cannot, the reason shows here.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun FolderViewerDialog(
    entry: FolderEntry,
    deviceName: String?,
    viewModel: ParentViewModel,
    onDismiss: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var actionError by remember { mutableStateOf<String?>(null) }
    var opening by remember { mutableStateOf(false) }
    val isImage = entry.mimeType.startsWith("image/") ||
        entry.kind in setOf("screenshot", "photo") ||
        (entry.kind == "gallery" && !entry.mimeType.startsWith("video/"))
    val isPlayable = entry.kind == "video" || entry.kind == "voice" ||
        entry.mimeType.startsWith("video/") || entry.mimeType.startsWith("audio/")

    Dialog(onDismissRequest = onDismiss) {
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    kindIcon(entry.kind),
                    contentDescription = null,
                    tint = GuardianColors.Primary
                )
                Spacer(Modifier.size(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${kindLabel(entry.kind)} • ${formatDate(entry.createdAtMillis)}",
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        entry.name +
                            (deviceName?.let { " • $it" } ?: "") +
                            if (entry.sizeBytes > 0) {
                                " • ${Format.bytes(entry.sizeBytes)}"
                            } else {
                                ""
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            if (isImage) {
                val bitmapState by produceState<Pair<Boolean, Bitmap?>>(
                    true to null, entry.reference
                ) {
                    value = false to viewModel.loadFolderImage(entry.reference)
                }
                val (loadingImage, bitmap) = bitmapState
                when {
                    loadingImage -> Box(
                        Modifier.fillMaxWidth().height(220.dp),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator(color = GuardianColors.Primary) }
                    bitmap != null -> Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = entry.name,
                        modifier = Modifier.fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Fit
                    )
                    else -> Text(
                        "Image could not be loaded. Check connection, or use " +
                            "Download below.",
                        color = GuardianColors.Danger
                    )
                }
            } else {
                Box(
                    Modifier.fillMaxWidth().height(160.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        kindIcon(entry.kind),
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = GuardianColors.Primary
                    )
                }
            }
            if (actionError != null) {
                Spacer(Modifier.height(8.dp))
                Text(actionError!!, color = GuardianColors.Danger)
            }
            Spacer(Modifier.height(14.dp))
            if (isPlayable) {
                PremiumButton(
                    text = if (opening) "Opening…" else "Play",
                    onClick = {
                        if (opening) return@PremiumButton
                        opening = true
                        actionError = null
                        scope.launch {
                            val result = viewModel.resolveFolderFile(entry)
                            opening = false
                            val file = result.getOrNull()
                            if (file == null) {
                                actionError = result.exceptionOrNull()?.message
                                    ?: "Could not open this file."
                            } else {
                                try {
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, entry.mimeType)
                                        addFlags(
                                            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                                Intent.FLAG_ACTIVITY_NEW_TASK
                                        )
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    actionError =
                                        "No app on this phone can play this file. " +
                                            "Use Download instead."
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.PlayArrow
                )
                Spacer(Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    text = "Download",
                    onClick = {
                        viewModel.downloadResult(
                            entry.reference, entry.name, entry.mimeType
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = "Delete",
                    onClick = onDelete,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Close")
            }
            // Keep the Folder affordance visible in the viewer header area.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Folder,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    "Saved in Folder",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Filled.Download,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
