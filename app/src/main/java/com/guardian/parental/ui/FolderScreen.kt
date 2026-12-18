package com.guardian.parental.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.data.RemoteCommand
import com.guardian.core.logic.Format
import com.guardian.parental.viewmodel.FolderEntry
import com.guardian.parental.viewmodel.ParentViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Shared (Shared / SharedEmpty designs): things the child chose to share.
 * Real entries only — screenshots/photos/video/voice/gallery received from
 * the child device, with pending/failed requests shown honestly. Asking
 * always goes through the SheetAsk confirm; the child allows or declines.
 */
@Composable
fun FolderScreen(
    viewModel: ParentViewModel,
    onBack: (() -> Unit)? = null,
    navigate: (String) -> Unit = {}
) {
    val sn = snPalette()
    val entries by viewModel.folderEntries.collectAsStateWithLifecycle()
    val failed by viewModel.failedMediaCommands.collectAsStateWithLifecycle()
    val pending by viewModel.pendingMediaCommands.collectAsStateWithLifecycle()
    val commands by viewModel.commands.collectAsStateWithLifecycle()
    val loading by viewModel.folderLoading.collectAsStateWithLifecycle()
    val error by viewModel.folderError.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val activeId by viewModel.activeDeviceId.collectAsStateWithLifecycle()
    val childProfiles by viewModel.childProfiles.collectAsStateWithLifecycle()
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    val online by viewModel.childOnline.collectAsStateWithLifecycle()

    var filter by remember { mutableStateOf("all") }
    var selected by remember { mutableStateOf<FolderEntry?>(null) }
    var pendingDelete by remember { mutableStateOf<FolderEntry?>(null) }
    var askKind by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { viewModel.refreshFolder() }
    // Unlink / device switch empties Shared: an open viewer or delete
    // dialog for the old device's file must not linger.
    LaunchedEffect(entries) {
        if (selected != null && entries.none { it.key == selected!!.key }) {
            selected = null
        }
        if (pendingDelete != null &&
            entries.none { it.key == pendingDelete!!.key }
        ) {
            pendingDelete = null
        }
    }
    // Viewing Shared marks media results seen (history cleanup only;
    // Shared files themselves are unaffected).
    LaunchedEffect(entries.size, failed.size) {
        if (entries.isNotEmpty() || failed.isNotEmpty()) {
            viewModel.markFolderResultsSeen()
        }
    }

    val paired = devices.filter { it.paired && !it.revoked }
    val activeDevice = paired.firstOrNull { it.deviceId == activeId }
        ?: paired.firstOrNull()
    val childName = activeDevice?.let { sfChildName(it, childProfiles) } ?: "your child"
    val deviceName: (String) -> String? = { deviceId ->
        devices.firstOrNull { it.deviceId == deviceId }
            ?.let { sfChildName(it, childProfiles) }
    }
    val visible = if (filter == "all") entries
    else entries.filter { it.kind == filter }
    fun countOf(kind: String) = entries.count { it.kind == kind }
    // Recent share requests for the Ask card (newest first, real statuses).
    val mediaTypes = setOf(
        "SCREENSHOT_REQUEST", "PHOTO_REQUEST", "VIDEO_REQUEST",
        "GALLERY_SYNC", "GALLERY_DOWNLOAD"
    )
    val recentRequests = commands
        .filter { it.type in mediaTypes }
        .sortedByDescending { it.createdAtMillis }
        .take(3)
    val isEmpty = entries.isEmpty() && pending.isEmpty() && failed.isEmpty() &&
        !loading && error == null

    Column(
        Modifier.fillMaxSize().background(sn.bg)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text(
                "Shared", color = sn.ink, fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "Things your child chose to share with you",
                color = sn.muted, fontSize = 14.sp
            )
        }
        SfStatusMessage(viewModel)

        if (!connected || activeDevice == null) {
            // No device: SharedEmpty design with a pairing action.
            Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                SfEmpty(
                    icon = Icons.Rounded.FolderShared,
                    title = "Nothing shared yet",
                    body = "Pair your child's device first. When they share a " +
                        "photo, screenshot or voice note with you, it shows up here.",
                    buttonText = "Pair a device",
                    onButton = { navigate(Routes.PAIR) }
                )
            }
            return@Column
        }

        // Device card.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(sn.card)
                .border(1.dp, sn.border, RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                sfDeviceLabel(activeDevice, childProfiles),
                Modifier.weight(1f), color = sn.ink, fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            SfStatusPill(activeDevice)
        }

        when {
            loading && entries.isEmpty() -> {
                Box(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = sn.primary)
                        Text("Loading shared…", color = sn.muted, fontSize = 14.sp)
                    }
                }
            }
            error != null && entries.isEmpty() -> {
                Box(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    SfEmpty(
                        icon = Icons.Rounded.FolderShared,
                        title = "Could not load shared",
                        body = error!!,
                        buttonText = "Try again",
                        onButton = { viewModel.refreshFolder() }
                    )
                }
            }
            isEmpty -> {
                // SharedEmpty design.
                Box(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    SfEmpty(
                        icon = Icons.Rounded.FolderShared,
                        title = "Nothing shared yet",
                        body = "When $childName shares a photo, screenshot or " +
                            "voice note with you, it shows up here. You can " +
                            "also ask them to share something.",
                        buttonText = "Ask $childName to share",
                        onButton = { askKind = "screenshot" }
                    )
                }
            }
            else -> {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (error != null) {
                        item {
                            SnCard(padding = 14) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        error!!, Modifier.weight(1f),
                                        color = sfRoseFg(sn), fontSize = 14.sp,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis
                                    )
                                    SnMintButton(
                                        "Retry", { viewModel.refreshFolder() },
                                        height = 40
                                    )
                                }
                            }
                        }
                    }
                    // Filter chips with real counts.
                    item {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SnChip("All ${entries.size}", filter == "all") {
                                filter = "all"
                            }
                            SnChip(
                                "Screenshots ${countOf("screenshot")}",
                                filter == "screenshot"
                            ) { filter = "screenshot" }
                            SnChip("Photos ${countOf("photo")}", filter == "photo") {
                                filter = "photo"
                            }
                            if (countOf("video") > 0 || filter == "video") {
                                SnChip(
                                    "Videos ${countOf("video")}",
                                    filter == "video"
                                ) { filter = "video" }
                            }
                            SnChip("Voice ${countOf("voice")}", filter == "voice") {
                                filter = "voice"
                            }
                            if (countOf("gallery") > 0 || filter == "gallery") {
                                SnChip(
                                    "Gallery ${countOf("gallery")}",
                                    filter == "gallery"
                                ) { filter = "gallery" }
                            }
                        }
                    }
                    if (visible.isEmpty()) {
                        item {
                            Text(
                                "Nothing in this filter yet.",
                                color = sn.muted, fontSize = 14.sp,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    } else {
                        // 3-column square grid as chunked rows.
                        val rows = visible.chunked(3)
                        items(rows.size) { rowIndex ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (entry in rows[rowIndex]) {
                                    Box(Modifier.weight(1f)) {
                                        FolderThumb(
                                            entry = entry,
                                            viewModel = viewModel,
                                            onClick = { selected = entry }
                                        )
                                    }
                                }
                                repeat(3 - rows[rowIndex].size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    // Ask card with recent request states.
                    item {
                        SnCard {
                            Text(
                                "Ask $childName to share", color = sn.ink,
                                fontSize = 17.sp, fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "$childName sees your request on their phone " +
                                    "and chooses Allow or Not now.",
                                color = sn.muted, fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SnMintButton(
                                    "Screenshot", { askKind = "screenshot" },
                                    height = 44
                                )
                                SnMintButton(
                                    "Photo", { askKind = "photo" }, height = 44
                                )
                                SnMintButton(
                                    "Video", { askKind = "video" }, height = 44
                                )
                                SnMintButton(
                                    "Gallery", { askKind = "gallery" }, height = 44
                                )
                            }
                            if (!online) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Device offline — requests need it online.",
                                    color = sfAmberFg(sn), fontSize = 13.sp
                                )
                            }
                            if (recentRequests.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                SfDivider()
                                Spacer(Modifier.height(6.dp))
                                recentRequests.forEach { command ->
                                    RequestRow(
                                        command = command,
                                        onDelete = if (command in failed) {
                                            { viewModel.deleteCommandHistory(command) }
                                        } else {
                                            null
                                        }
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    Modifier.clip(RoundedCornerShape(12.dp))
                                        .clickable { viewModel.refreshFolder() }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = null, tint = sn.deep,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        "Refresh", color = sn.deep, fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (pending.isNotEmpty() || failed.isNotEmpty()) {
                                    Row(
                                        Modifier.clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                viewModel.clearCommandHistory()
                                            }
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = null,
                                            tint = sfRoseFg(sn),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            "Clear", color = sfRoseFg(sn),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (failed.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SfSectionTitle("Failed requests")
                                failed.forEach { command ->
                                    SnCard(padding = 14) {
                                        RequestRow(
                                            command = command,
                                            onDelete = {
                                                viewModel.deleteCommandHistory(command)
                                            }
                                        )
                                        if (command.resultText.isNotBlank()) {
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                command.resultText,
                                                color = sfRoseFg(sn), fontSize = 13.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }

    askKind?.let { kind ->
        AskShareSheet(
            viewModel = viewModel,
            kind = kind,
            childName = childName,
            onDismiss = { askKind = null }
        )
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
        ConfirmSheet(
            title = "Delete from Shared?",
            message = "Delete \"${toDelete.name}\" from Shared? This only " +
                "removes your copy.",
            confirmText = "Delete",
            danger = true,
            onConfirm = {
                pendingDelete = null
                viewModel.deleteFolderEntry(toDelete)
            },
            onDismiss = { pendingDelete = null },
            icon = Icons.Rounded.Delete
        )
    }
}

private fun kindIcon(kind: String): ImageVector = when (kind) {
    "screenshot" -> Icons.Rounded.Screenshot
    "photo" -> Icons.Rounded.CameraAlt
    "video" -> Icons.Rounded.Videocam
    "voice" -> Icons.Rounded.Mic
    "gallery" -> Icons.Rounded.PhotoLibrary
    else -> Icons.Rounded.Description
}

private fun kindLabel(kind: String): String = when (kind) {
    "screenshot" -> "Screenshot"
    "photo" -> "Photo"
    "video" -> "Video"
    "voice" -> "Voice"
    "gallery" -> "Gallery"
    else -> "File"
}

/** Design thumb colours by kind (Shared design tiles). */
private fun kindColors(sn: SnPalette, kind: String): Pair<Color, Color> =
    when (kind) {
        "photo" -> sfTileColors(sn, "screen")
        "screenshot" -> sfTileColors(sn, "reports")
        "voice" -> sfTileColors(sn, "internet")
        "video" -> sfTileColors(sn, "apps")
        "gallery" -> sfTileColors(sn, "location")
        else -> sfTileColors(sn, "bedtime")
    }

private fun formatDate(millis: Long): String =
    if (millis <= 0) "Unknown date"
    else SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(millis))

/** Square radius-16 thumb with kind label bottom-left (Shared design). */
@Composable
private fun FolderThumb(
    entry: FolderEntry,
    viewModel: ParentViewModel,
    onClick: () -> Unit
) {
    val sn = snPalette()
    val (bg, fg) = kindColors(sn, entry.kind)
    val isImage = entry.mimeType.startsWith("image/") ||
        entry.kind in setOf("screenshot", "photo") ||
        (entry.kind == "gallery" && !entry.mimeType.startsWith("video/"))
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp)).background(bg)
            .clickable { onClick() }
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
                    kindIcon(entry.kind), contentDescription = null, tint = fg,
                    modifier = Modifier.align(Alignment.Center).size(32.dp)
                )
            }
        } else {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    kindIcon(entry.kind), contentDescription = null, tint = fg,
                    modifier = Modifier.size(34.dp)
                )
                if (entry.kind == "video" || entry.kind == "voice") {
                    Icon(
                        Icons.Rounded.PlayArrow, contentDescription = "Play",
                        tint = fg, modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Box(
            Modifier.align(Alignment.BottomStart).padding(8.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                kindLabel(entry.kind), color = Color.White, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, maxLines = 1
            )
        }
    }
}

/** One share-request row: label · when, status pill (Shared design). */
@Composable
private fun RequestRow(command: RemoteCommand, onDelete: (() -> Unit)? = null) {
    val sn = snPalette()
    val label = when (command.type) {
        "SCREENSHOT_REQUEST" -> "Screenshot"
        "PHOTO_REQUEST" -> "Photo"
        "VIDEO_REQUEST" -> "Video"
        "GALLERY_SYNC", "GALLERY_DOWNLOAD" -> "Gallery"
        else -> kindLabel("file")
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 36.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            "$label · ${sfRelative(command.createdAtMillis)}",
            Modifier.weight(1f), color = sn.ink, fontSize = 14.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        when (command.status) {
            "Pending", "Processing" ->
                SfPill("Waiting", sfAmberBg(sn), sfAmberFg(sn))
            "Completed" -> SfPill("Done", sfGreenBg(sn), sfGreenFg(sn))
            "Failed" -> SfPill("Failed", sfRoseBg(sn), sfRoseFg(sn))
            else -> SfPill(
                command.status.ifBlank { "Waiting" }, sfGreyBg(sn), sfGreyFg(sn)
            )
        }
        if (onDelete != null) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).clickable { onDelete() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Delete, contentDescription = "Delete request",
                    tint = sfRoseFg(sn), modifier = Modifier.size(18.dp)
                )
            }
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
    val sn = snPalette()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var actionError by remember { mutableStateOf<String?>(null) }
    var opening by remember { mutableStateOf(false) }
    val isImage = entry.mimeType.startsWith("image/") ||
        entry.kind in setOf("screenshot", "photo") ||
        (entry.kind == "gallery" && !entry.mimeType.startsWith("video/"))
    val isPlayable = entry.kind == "video" || entry.kind == "voice" ||
        entry.mimeType.startsWith("video/") || entry.mimeType.startsWith("audio/")
    val (kindBg, kindFg) = kindColors(sn, entry.kind)

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(sn.card)
                .border(1.dp, sn.border, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(kindBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        kindIcon(entry.kind), contentDescription = null,
                        tint = kindFg, modifier = Modifier.size(20.dp)
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "${kindLabel(entry.kind)} · ${formatDate(entry.createdAtMillis)}",
                        color = sn.ink, fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        entry.name +
                            (deviceName?.let { " · $it" } ?: "") +
                            if (entry.sizeBytes > 0) {
                                " · ${Format.bytes(entry.sizeBytes)}"
                            } else {
                                ""
                            },
                        color = sn.muted, fontSize = 13.sp, maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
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
                    ) { CircularProgressIndicator(color = sn.primary) }
                    bitmap != null -> Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = entry.name,
                        modifier = Modifier.fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .clip(RoundedCornerShape(16.dp)),
                        contentScale = ContentScale.Fit
                    )
                    else -> Text(
                        "Could not load image", color = sfRoseFg(sn),
                        fontSize = 14.sp
                    )
                }
            } else {
                Box(
                    Modifier.fillMaxWidth().height(160.dp)
                        .clip(RoundedCornerShape(16.dp)).background(kindBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        kindIcon(entry.kind), contentDescription = null,
                        tint = kindFg, modifier = Modifier.size(56.dp)
                    )
                }
            }
            if (actionError != null) {
                Text(actionError!!, color = sfRoseFg(sn), fontSize = 14.sp)
            }
            if (isPlayable) {
                SnPrimaryButton(
                    text = if (opening) "Opening…" else "Play",
                    onClick = {
                        if (opening) return@SnPrimaryButton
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
                                    actionError = "No player app"
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Rounded.PlayArrow
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SnMintButton(
                    "Download",
                    {
                        viewModel.downloadResult(
                            entry.reference, entry.name, entry.mimeType
                        )
                    },
                    Modifier.weight(1f), height = 48
                )
                SnMintButton(
                    "Delete", onDelete, Modifier.weight(1f),
                    height = 48, soft = true
                )
            }
            SnMintButton("Close", onDismiss, Modifier.fillMaxWidth(), soft = true)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    Icons.Rounded.FolderShared, contentDescription = null,
                    tint = sn.muted, modifier = Modifier.size(14.dp)
                )
                Text(
                    "Saved in Shared", color = sn.muted, fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Rounded.Download, contentDescription = null,
                    tint = sn.muted, modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
