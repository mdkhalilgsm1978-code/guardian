package com.guardian.parental.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.Bitmap
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.call.CallPhase
import com.guardian.core.data.RemoteCommand
import com.guardian.core.data.SharedFile
import com.guardian.core.designsystem.ConfirmationDialog
import com.guardian.core.designsystem.EmptyState
import com.guardian.core.designsystem.ErrorState
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.device.DeviceActions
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
                    "Guardian never scans private photos or files. Requested files transfer through Firestore (no Firebase Storage / Blaze billing needed), up to 8 MB per file.",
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

@Composable
fun ScreenShareScreen(viewModel: ParentViewModel, onBack: () -> Unit, onOpenFolder: () -> Unit = {}) {
    val frame by viewModel.sharingFrame.collectAsStateWithLifecycle()
    val toggles by viewModel.remoteToggles.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    // Local UI only: a request was sent. "Active" comes solely from the child.
    var requested by remember { mutableStateOf(false) }
    val active = frame?.active == true && (!frame?.frameUrl.isNullOrBlank() || !frame?.frameBase64.isNullOrBlank())

    val bitmap by produceState<Bitmap?>(null, frame?.frameUrl, frame?.frameBase64, frame?.updatedAtMillis, active) {
        val current = frame
        value = if (active && current != null) {
            when {
                current.frameBase64.isNotBlank() ->
                    DeviceActions.decodeBase64Bitmap(current.frameBase64)
                current.frameUrl.startsWith("firestore://") ->
                    viewModel.loadResultBitmap(current.frameUrl)
                current.frameUrl.isNotBlank() -> {
                    val separator = if (current.frameUrl.contains("?")) "&" else "?"
                    DeviceActions.loadBitmapFromUrl(
                        "${current.frameUrl}${separator}t=${current.updatedAtMillis}"
                    )
                }
                else -> null
            }
        } else {
            null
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
                    "The child device must explicitly approve each session" +
                        if (toggles["screenShareAuto"] == true) {
                            " (auto-approve is ON on the child device)."
                        } else {
                            " — auto-approve is off, so the child must approve on their phone."
                        } +
                        " Android's screen-capture prompt always appears on the child device, " +
                        "and a persistent indicator with a stop button is shown there. " +
                        "Guardian has no silent or background screen recording.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (statusMessage != null) {
                SectionCard { Text(statusMessage!!, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            PremiumButton(
                text = "Open Folder — received screenshots, photos, videos & voice",
                onClick = onOpenFolder,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.Folder
            )
            SectionCard {
                Text("Session status", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                when {
                    active -> {
                        Text(
                            "Near-live preview (about 1 frame/sec)",
                            fontWeight = FontWeight.Bold,
                            color = GuardianColors.Success
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Last frame " + Format.relativeTime(
                                frame!!.updatedAtMillis, System.currentTimeMillis()
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(12.dp))
                        val currentBitmap = bitmap
                        if (currentBitmap != null) {
                            Image(
                                bitmap = currentBitmap.asImageBitmap(),
                                contentDescription = "Latest child screen frame",
                                modifier = Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.FillWidth
                            )
                        } else {
                            Text(
                                "Loading latest frame…",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    requested -> Text(
                        "Request sent. Waiting for the child device to approve and accept " +
                            "Android's screen-capture prompt." +
                            if (viewModel.firebaseConfigured) "" else
                                " (Firebase is not configured, so the request is queued on this device.)",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    frame != null -> Text(
                        "Session ended. Last frame " + Format.relativeTime(
                            frame!!.updatedAtMillis, System.currentTimeMillis()
                        ) + ".",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> Text(
                        "No active session.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (active || requested) {
                PremiumButton(
                    text = if (active) "Stop session" else "Cancel request",
                    onClick = {
                        viewModel.stopScreenShare()
                        requested = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                PremiumButton(
                    text = "Request screen sharing",
                    onClick = {
                        viewModel.requestScreenShare()
                        requested = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.Visibility
                )
            }
        }
    }
}

@Composable
fun CallScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val incomingCall by viewModel.incomingCall.collectAsStateWithLifecycle()
    val toggles by viewModel.remoteToggles.collectAsStateWithLifecycle()
    var permissionMessage by remember { mutableStateOf<String?>(null) }
    // "START" or "ACCEPT:<callId>" waiting on the microphone permission.
    var pendingAction by remember { mutableStateOf<String?>(null) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    fun executeStart() {
        permissionMessage = null
        viewModel.callEngine.reset()
        // Companion command so the child device shows an approval dialog.
        viewModel.requestCall()
        viewModel.callEngine.startCall()
    }

    fun executeAccept(callId: String) {
        permissionMessage = null
        viewModel.callEngine.acceptCall(callId)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingAction
        pendingAction = null
        if (granted) {
            when {
                action == "START" -> executeStart()
                action != null && action.startsWith("ACCEPT:") ->
                    executeAccept(action.removePrefix("ACCEPT:"))
            }
        } else {
            permissionMessage =
                "Microphone permission is needed for a voice call. It only activates during an accepted call."
        }
    }

    fun withMicPermission(action: String, run: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            run()
        } else {
            pendingAction = action
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(callState.phase) {
        if (callState.phase == CallPhase.CONNECTED) {
            while (true) {
                nowMillis = System.currentTimeMillis()
                delay(1000)
            }
        }
    }

    val durationSeconds = if (callState.startedAtMillis > 0) {
        ((nowMillis - callState.startedAtMillis) / 1000).coerceAtLeast(0)
    } else {
        0L
    }

    ScreenScaffold(title = "Voice call", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val incoming = incomingCall
            if (incoming != null && callState.phase == CallPhase.IDLE) {
                SectionCard {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Filled.Call,
                            contentDescription = null,
                            tint = GuardianColors.Success,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Incoming call from the child device",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            PremiumButton(
                                text = "Accept",
                                onClick = {
                                    withMicPermission("ACCEPT:${incoming.callId}") {
                                        executeAccept(incoming.callId)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                icon = Icons.Filled.Call
                            )
                            SecondaryButton(
                                text = "Reject",
                                onClick = { viewModel.callEngine.rejectCall(incoming.callId) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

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
                        when (callState.phase) {
                            CallPhase.IDLE -> "Call the child device"
                            CallPhase.RINGING_OUT -> "Calling… waiting for the child to accept"
                            CallPhase.RINGING_IN -> "Incoming call"
                            CallPhase.CONNECTING -> "Connecting…"
                            CallPhase.CONNECTED -> "Connected"
                            CallPhase.ENDED -> "Call ended"
                            CallPhase.FAILED -> "Call failed"
                        },
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (callState.phase == CallPhase.CONNECTED) {
                        Text(
                            "${durationSeconds / 60}:${String.format("%02d", durationSeconds % 60)}",
                            color = GuardianColors.SecondaryAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (callState.message.isNotBlank() &&
                        callState.phase != CallPhase.CONNECTED
                    ) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            callState.message,
                            color = if (callState.phase == CallPhase.FAILED) {
                                GuardianColors.Danger
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Real WebRTC audio call. The microphone only turns on after the " +
                            "call is accepted, and \"Connected\" is shown only when the " +
                            "audio actually connects. " +
                            if (toggles["callAutoAnswer"] == true) {
                                "Auto-answer is ON on the child device."
                            } else {
                                "Auto-answer is off, so the child must approve the call on their phone."
                            } +
                            " Video calls are not in this version — voice messages are " +
                            "available in Messages.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (permissionMessage != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(permissionMessage!!, color = GuardianColors.Warning)
                    }
                }
            }

            if (callState.phase == CallPhase.RINGING_OUT ||
                callState.phase == CallPhase.CONNECTING ||
                callState.phase == CallPhase.CONNECTED
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (callState.muted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        contentDescription = if (callState.muted) "Microphone muted" else "Microphone on",
                        tint = if (callState.muted) GuardianColors.Danger else GuardianColors.Success
                    )
                    SecondaryButton(
                        text = if (callState.muted) "Unmute" else "Mute",
                        onClick = { viewModel.callEngine.setMuted(!callState.muted) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            when (callState.phase) {
                CallPhase.IDLE, CallPhase.ENDED, CallPhase.FAILED -> PremiumButton(
                    text = "Start call",
                    onClick = { withMicPermission("START") { executeStart() } },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.Call
                )
                CallPhase.RINGING_OUT, CallPhase.RINGING_IN, CallPhase.CONNECTING ->
                    PremiumButton(
                        text = "Cancel call",
                        onClick = { viewModel.callEngine.endCall() },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Filled.CallEnd
                    )
                CallPhase.CONNECTED -> PremiumButton(
                    text = "End call",
                    onClick = { viewModel.callEngine.endCall() },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.CallEnd
                )
            }
        }
    }
}

@Composable
fun CommandsScreen(
    viewModel: ParentViewModel,
    onBack: () -> Unit,
    onOpenFolder: () -> Unit = {}
) {
    val commands by viewModel.commands.collectAsStateWithLifecycle()
    val toggles by viewModel.remoteToggles.collectAsStateWithLifecycle()
    var messageText by remember { mutableStateOf("") }
    var reminderText by remember { mutableStateOf("Time for a break") }
    var dialNumber by remember { mutableStateOf("") }
    val parentPhone by viewModel.parentPhone.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    // Viewing history marks completed/failed results seen: they leave
    // history on the next app launch instead of staying forever.
    val terminalKeys = commands
        .filter { it.status == "Completed" || it.status == "Failed" }
        .map { it.remoteId.ifBlank { "local:${it.id}" } + it.status }
    LaunchedEffect(terminalKeys) {
        if (terminalKeys.isNotEmpty()) viewModel.markCommandHistorySeen()
    }

    ScreenScaffold(title = "Remote commands", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Only visible actions. Every command shows on the child device; if " +
                    "auto-approve is off there, the child must approve it on their phone. " +
                    "A command is never shown as completed before the child device confirms it.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (statusMessage != null) {
                SectionCard { Text(statusMessage!!, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            SectionCard {
                Text("Child device actions", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Screenshot/photo/video: " +
                        if (toggles["autoScreenshot"] == true || toggles["autoPhotoVideo"] == true) {
                            "auto-approve is ON for some captures on the child device."
                        } else {
                            "auto-approve is off, so the child must approve each capture on their phone."
                        },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryButton(
                        text = "Flashlight on",
                        onClick = { viewModel.flashlight(true) },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryButton(
                        text = "Flashlight off",
                        onClick = { viewModel.flashlight(false) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryButton(
                        text = "Request screenshot",
                        onClick = { viewModel.requestScreenshot() },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryButton(
                        text = "Request photo",
                        onClick = { viewModel.requestPhoto() },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryButton(
                        text = "Request video",
                        onClick = { viewModel.requestVideo() },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryButton(
                        text = "Sync gallery index",
                        onClick = { viewModel.requestGallerySync() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            SectionCard {
                Text("Ask child to call a number", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "The child phone wakes up and shows \"Parent wants you to call <number>\" " +
                        "with Call / Decline. The dialer opens prefilled and the child presses " +
                        "Call themselves — calls are never placed silently.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = dialNumber,
                    onValueChange = { dialNumber = it.filter { c -> c.isDigit() || c == '+' || c == ' ' || c == '-' } },
                    label = { Text("Phone number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PremiumButton(
                        text = "Request call",
                        onClick = { viewModel.requestDial(dialNumber) },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryButton(
                        text = "Save as my number",
                        onClick = { viewModel.setParentPhone(dialNumber) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!parentPhone.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(
                        text = "Call me ($parentPhone)",
                        onClick = { viewModel.requestDial(parentPhone!!) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Command history",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (commands.any { it.status == "Completed" || it.status == "Failed" }) {
                    SecondaryButton(
                        text = "Clear history",
                        onClick = { viewModel.clearCommandHistory() }
                    )
                }
            }
            Text(
                "Completed/failed results you have seen leave history on " +
                    "the next launch; failed also expire after 24 hours. " +
                    "Folder files are not deleted.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            if (commands.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GPill(
                        "${commands.count { it.status == "Pending" || it.status == "Processing" }} PENDING",
                        GuardianColors.Warning
                    )
                    GPill(
                        "${commands.count { it.status == "Completed" }} COMPLETED",
                        GuardianColors.Success
                    )
                    GPill(
                        "${commands.count { it.status == "Failed" }} FAILED",
                        GuardianColors.Danger
                    )
                }
            }
            if (commands.isEmpty()) {
                Text("No commands yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                commands.forEach { command ->
                    CommandHistoryItem(command = command, viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
private fun CommandHistoryItem(command: RemoteCommand, viewModel: ParentViewModel) {
    val payloadParts = command.payload.split("|")
    val isGalleryVideo = command.type == "GALLERY_DOWNLOAD" && payloadParts.getOrNull(1) == "1"
    val urlPath = command.resultUrl.substringBefore("?").lowercase()
    val looksLikeVideo = command.type == "VIDEO_REQUEST" || isGalleryVideo ||
        urlPath.endsWith(".mp4") || urlPath.endsWith(".mov") || urlPath.endsWith(".webm")
    val isImageResult = command.resultUrl.isNotBlank() && !looksLikeVideo &&
        command.type in setOf("SCREENSHOT_REQUEST", "PHOTO_REQUEST", "GALLERY_DOWNLOAD")

    val downloadName: String
    val downloadMime: String
    when (command.type) {
        "SCREENSHOT_REQUEST" -> {
            downloadName = "guardian-screenshot-${command.createdAtMillis}.jpg"
            downloadMime = "image/jpeg"
        }
        "PHOTO_REQUEST" -> {
            downloadName = "guardian-photo-${command.createdAtMillis}.jpg"
            downloadMime = "image/jpeg"
        }
        "VIDEO_REQUEST" -> {
            downloadName = "guardian-video-${command.createdAtMillis}.mp4"
            downloadMime = "video/mp4"
        }
        "GALLERY_DOWNLOAD" -> {
            downloadName = payloadParts.getOrNull(2)?.takeIf { it.isNotBlank() }
                ?: "guardian-gallery-${command.createdAtMillis}"
            downloadMime = payloadParts.getOrNull(3)?.takeIf { it.isNotBlank() }
                ?: if (looksLikeVideo) "video/mp4" else "image/jpeg"
        }
        else -> {
            downloadName = "guardian-result-${command.createdAtMillis}"
            downloadMime = "application/octet-stream"
        }
    }

    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(command.type, fontWeight = FontWeight.SemiBold)
                if (command.payload.isNotBlank()) {
                    Text(
                        command.payload,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    Format.relativeTime(command.createdAtMillis, System.currentTimeMillis()),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            GCommandPill(command.status)
            if (command.status == "Completed" || command.status == "Failed") {
                IconButton(onClick = { viewModel.deleteCommandHistory(command) }) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Delete from history",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        if (command.resultText.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(command.resultText, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (isImageResult) {
            val bitmapState by produceState<Pair<Boolean, Bitmap?>>(
                true to null, command.resultUrl
            ) {
                value = false to viewModel.loadResultBitmap(command.resultUrl)
            }
            val (loadingBitmap, preview) = bitmapState
            if (loadingBitmap) {
                Spacer(Modifier.height(12.dp))
                Text("Loading result image…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (preview == null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Result image could not be loaded. Check connection and reopen this screen, " +
                        "or use Download below.",
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (preview != null) {
                Spacer(Modifier.height(12.dp))
                Image(
                    bitmap = preview.asImageBitmap(),
                    contentDescription = "Result of ${command.type}",
                    modifier = Modifier.fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Fit
                )
            }
        }
        if (command.resultUrl.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Also saved in Folder (bottom bar).",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = if (looksLikeVideo) "Download video" else "Download",
                onClick = {
                    viewModel.downloadResult(command.resultUrl, downloadName, downloadMime)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
