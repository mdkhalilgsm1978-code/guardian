package com.guardian.parental.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.data.SharedFile
import com.guardian.core.designsystem.ConfirmationDialog
import com.guardian.core.designsystem.EmptyState
import com.guardian.core.designsystem.ErrorState
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.logic.Format
import com.guardian.core.ui.queryDisplayName
import com.guardian.parental.viewmodel.ParentViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun FilesScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val files by viewModel.sharedFiles.collectAsStateWithLifecycle()
    var error by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<SharedFile?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val name = queryDisplayName(context, uri)
                    val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                    val dir = File(context.filesDir, "shared").apply { mkdirs() }
                    val destination = File(dir, "${System.currentTimeMillis()}_$name")
                    val size = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            destination.outputStream().use { output -> input.copyTo(output) }
                        } ?: throw IllegalStateException("Could not read selected file")
                        destination.length()
                    }
                    viewModel.addSharedFile(
                        SharedFile(
                            displayName = name, mimeType = mime,
                            localPath = destination.absolutePath, sizeBytes = size,
                            addedAtMillis = System.currentTimeMillis(), direction = "LOCAL"
                        )
                    )
                    error = null
                } catch (e: Exception) {
                    error = "Could not add file: ${e.message}"
                }
            }
        }
    }

    ScreenScaffold(title = "Gallery & files", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Only files you explicitly select with Android's file picker are added. " +
                    "Guardian never scans private photos or files. Cloud upload/download activates with Firebase Storage configuration.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (error != null) ErrorState(error!!)
            PremiumButton(
                text = "Select photo, video or document",
                onClick = { picker.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.Folder
            )
            if (files.isEmpty()) {
                EmptyState("No shared files", "Files you select will be listed here with size and preview actions.")
            } else {
                files.forEach { file ->
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Description, contentDescription = null, tint = GuardianColors.SecondaryAccent)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(file.displayName, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${Format.bytes(file.sizeBytes)} • ${file.mimeType} • ${file.direction}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            IconButton(onClick = {
                                try {
                                    val uri = FileProvider.getUriForFile(
                                        context, "${context.packageName}.fileprovider", File(file.localPath)
                                    )
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, file.mimeType)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    error = "No app can preview this file."
                                }
                            }) {
                                Icon(Icons.Filled.Visibility, contentDescription = "Preview")
                            }
                            IconButton(onClick = {
                                try {
                                    val uri = FileProvider.getUriForFile(
                                        context, "${context.packageName}.fileprovider", File(file.localPath)
                                    )
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = file.mimeType
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share file"))
                                } catch (e: Exception) {
                                    error = "Sharing failed: ${e.message}"
                                }
                            }) {
                                Icon(Icons.Filled.Share, contentDescription = "Share")
                            }
                            IconButton(onClick = { pendingDelete = file }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = GuardianColors.Danger)
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { file ->
        ConfirmationDialog(
            title = "Delete shared file?",
            message = "\"${file.displayName}\" will be deleted from Guardian on this device.",
            confirmText = "Delete",
            onConfirm = {
                viewModel.deleteSharedFile(file)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

enum class ShareSessionState { IDLE, REQUESTED, ACTIVE, ENDED }

@Composable
fun ScreenShareScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    var state by remember { mutableStateOf(ShareSessionState.IDLE) }
    var seconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(state) {
        if (state == ShareSessionState.ACTIVE || state == ShareSessionState.REQUESTED) {
            while (true) {
                delay(1000)
                seconds += 1
            }
        }
    }

    ScreenScaffold(title = "Screen sharing", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard {
                Text("Consent-based screen sharing", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "The child device must explicitly start each session and accept Android's " +
                        "MediaProjection permission dialog. A persistent indicator and stop button " +
                        "are shown on the child device. Guardian has no silent or background screen recording.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SectionCard {
                Text("Session status", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    when (state) {
                        ShareSessionState.IDLE -> "No active session."
                        ShareSessionState.REQUESTED ->
                            "Request sent. Waiting for the child device to accept Android's sharing dialog." +
                                if (viewModel.firebaseConfigured) "" else
                                    " (Firebase is not configured, so the request is queued on this device.)"
                        ShareSessionState.ACTIVE -> "Session active."
                        ShareSessionState.ENDED -> "Session ended."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state == ShareSessionState.REQUESTED || state == ShareSessionState.ACTIVE) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Duration: ${seconds / 60}:${String.format("%02d", seconds % 60)}",
                        fontWeight = FontWeight.Bold,
                        color = GuardianColors.SecondaryAccent
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Live preview connects over the secure channel once Firebase/WebRTC is configured " +
                            "for this project. The child-side capture service is included in Guardian Child.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (state == ShareSessionState.IDLE || state == ShareSessionState.ENDED) {
                PremiumButton(
                    text = "Request screen sharing",
                    onClick = {
                        viewModel.sendCommand("SCREEN_SHARE", "Parent requested a screen-sharing session")
                        seconds = 0
                        state = ShareSessionState.REQUESTED
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.Visibility
                )
            } else {
                PremiumButton(
                    text = "Stop session",
                    onClick = {
                        viewModel.sendCommand("SCREEN_SHARE_STOP", "Parent stopped the screen-sharing session")
                        state = ShareSessionState.ENDED
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

enum class CallState { IDLE, CALLING, CONNECTED, ENDED }

@Composable
fun CallScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(CallState.IDLE) }
    var seconds by remember { mutableIntStateOf(0) }
    var micOn by remember { mutableStateOf(true) }
    var cameraOn by remember { mutableStateOf(false) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result.values.all { it }
        permissionMessage = if (granted) {
            "Microphone and camera permissions granted. They only activate during an accepted call."
        } else {
            "Some permissions were denied. Voice needs the microphone; video also needs the camera."
        }
    }

    LaunchedEffect(state) {
        if (state == CallState.CONNECTED) {
            while (true) {
                delay(1000)
                seconds += 1
            }
        }
    }

    ScreenScaffold(title = "Voice & video call", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SectionCard {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        Icons.Filled.Call,
                        contentDescription = null,
                        tint = GuardianColors.Accent,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        when (state) {
                            CallState.IDLE -> "Call the child device"
                            CallState.CALLING -> "Calling… waiting for the child to accept"
                            CallState.CONNECTED -> "Connected"
                            CallState.ENDED -> "Call ended"
                        },
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (state == CallState.CONNECTED) {
                        Text(
                            "${seconds / 60}:${String.format("%02d", seconds % 60)}",
                            color = GuardianColors.SecondaryAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Camera and microphone only activate during an explicitly accepted call. " +
                            if (viewModel.firebaseConfigured) {
                                "Media connects over the secure real-time channel."
                            } else {
                                "Firebase/WebRTC is not configured on this build, so the call request is " +
                                    "queued and media cannot connect yet — the controls below still manage the real call state."
                            },
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (permissionMessage != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(permissionMessage!!, color = GuardianColors.Warning)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(
                    text = if (micOn) "Mic on" else "Mic off",
                    onClick = { micOn = !micOn },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = if (cameraOn) "Camera on" else "Camera off",
                    onClick = {
                        cameraOn = !cameraOn
                        if (cameraOn) {
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (micOn) Icons.Filled.Mic else Icons.Filled.MicOff,
                    contentDescription = if (micOn) "Microphone on" else "Microphone muted",
                    tint = if (micOn) GuardianColors.Success else GuardianColors.Danger
                )
                Icon(
                    if (cameraOn) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                    contentDescription = if (cameraOn) "Camera on" else "Camera off",
                    tint = if (cameraOn) GuardianColors.Success else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            when (state) {
                CallState.IDLE, CallState.ENDED -> PremiumButton(
                    text = "Start call",
                    onClick = {
                        val micGranted = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!micGranted) {
                            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                        }
                        viewModel.sendCommand("CALL", "Parent started a Guardian call")
                        seconds = 0
                        state = CallState.CALLING
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.Call
                )
                CallState.CALLING -> {
                    SecondaryButton(
                        text = "Mark connected (child accepted)",
                        onClick = { state = CallState.CONNECTED },
                        modifier = Modifier.fillMaxWidth()
                    )
                    PremiumButton(
                        text = "Cancel call",
                        onClick = { state = CallState.ENDED },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Filled.CallEnd
                    )
                }
                CallState.CONNECTED -> PremiumButton(
                    text = "End call",
                    onClick = { state = CallState.ENDED },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.CallEnd
                )
            }
        }
    }
}

@Composable
fun CommandsScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val commands by viewModel.commands.collectAsStateWithLifecycle()
    var messageText by remember { mutableStateOf("") }
    var reminderText by remember { mutableStateOf("Time for a break") }
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    ScreenScaffold(title = "Remote commands", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Only platform-approved, visible actions. A command is never shown as completed " +
                    "before the child device confirms it.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (statusMessage != null) {
                SectionCard { Text(statusMessage!!, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            SectionCard {
                Text("Send a visible message", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = messageText, onValueChange = { messageText = it },
                    label = { Text("Message shown on child device") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                PremiumButton(
                    text = "Send message command",
                    onClick = {
                        if (messageText.isNotBlank()) {
                            viewModel.sendCommand("MESSAGE", messageText.trim())
                            messageText = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            SectionCard {
                Text("Safety reminder", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = reminderText, onValueChange = { reminderText = it },
                    label = { Text("Reminder text") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = "Send reminder",
                    onClick = { viewModel.sendCommand("REMINDER", reminderText) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            SecondaryButton(
                text = "Play device alert sound",
                onClick = { viewModel.sendCommand("PLAY_ALERT", "Parent played a device alert") },
                modifier = Modifier.fillMaxWidth()
            )
            SecondaryButton(
                text = "Request location update",
                onClick = { viewModel.sendCommand("REQUEST_LOCATION", "Parent requested location") },
                modifier = Modifier.fillMaxWidth()
            )
            SecondaryButton(
                text = "Request device status update",
                onClick = { viewModel.sendCommand("REQUEST_STATUS", "Parent requested device status") },
                modifier = Modifier.fillMaxWidth()
            )
            SecondaryButton(
                text = "Request screen-time sync",
                onClick = { viewModel.sendCommand("REQUEST_SYNC", "Parent requested screen-time sync") },
                modifier = Modifier.fillMaxWidth()
            )
            Text("Command history", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            if (commands.isEmpty()) {
                Text("No commands yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                commands.forEach { command ->
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(command.type, fontWeight = FontWeight.SemiBold)
                                Text(
                                    command.payload,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    Format.relativeTime(command.createdAtMillis, System.currentTimeMillis()),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Text(
                                command.status,
                                color = when (command.status) {
                                    "Completed" -> GuardianColors.Success
                                    "Failed" -> GuardianColors.Danger
                                    "Processing" -> Color(0xFF3D8BFF)
                                    else -> GuardianColors.Warning
                                },
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }
}
