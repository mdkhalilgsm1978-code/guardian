package com.guardian.parental.ui

import android.Manifest
import androidx.compose.ui.graphics.Color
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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

    val sn = snPalette()
    val dev = rememberSnDevice(viewModel)
    SnScreen {
        SnHeader("Files", onBack = onBack, eyebrow = dev.label)
            if (error != null) SnEmptyCard("Something went wrong", error!!)
            SnPrimaryButton(
                text = "Select file",
                onClick = { picker.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth()
            )
            if (files.isEmpty()) {
                SnEmptyCard("No files", "Files you add here stay on this phone.")
            } else {
                files.forEach { file ->
                    SnCard(radius = 20) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = sn.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(file.displayName, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${Format.bytes(file.sizeBytes)} • ${file.mimeType} • ${file.direction}",
                                    color = sn.muted,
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
                                Icon(Icons.Rounded.Visibility, contentDescription = "Preview")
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
                                Icon(Icons.Rounded.Share, contentDescription = "Share")
                            }
                            IconButton(onClick = { pendingDelete = file }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFB4233A))
                            }
                        }
                    }
                }
            }
    }

    pendingDelete?.let { file ->
        ConfirmationDialog(
            title = "Delete shared file?",
            message = "Delete \"${file.displayName}\"?",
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
    val online by viewModel.childOnline.collectAsStateWithLifecycle()
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    // Local UI only: a request was sent. "Active" comes solely from the child.
    var requested by remember { mutableStateOf(false) }
    var soundOn by remember { mutableStateOf(true) }
    val active = frame?.active == true &&
        (!frame?.frameUrl.isNullOrBlank() || !frame?.frameBase64.isNullOrBlank())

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

    // Session audio: played through AudioTrack when the session carries
    // an audioBase64 chunk (read defensively — older sessions have none).
    val audioPlayer = remember { SharingAudioPlayer() }
    val audioChunk = remember(frame?.updatedAtMillis, active) {
        if (active) sharingAudioChunk(frame) else null
    }
    LaunchedEffect(audioChunk?.first, frame?.updatedAtMillis, soundOn) {
        val chunk = audioChunk ?: return@LaunchedEffect
        audioPlayer.setVolume(if (soundOn) 1f else 0f)
        if (soundOn) audioPlayer.play(chunk.first, chunk.second)
    }
    DisposableEffect(audioPlayer) {
        onDispose { audioPlayer.release() }
    }
    LaunchedEffect(active) {
        if (!active) audioPlayer.release()
    }

    val sn = snPalette()
    val dev = rememberSnDevice(viewModel)
    SnScreen {
        SnHeader("Screen share", onBack = onBack, eyebrow = dev.label)
            StatusMessageCard(viewModel)
            if (!connected || !online) {
                DeviceGateCard(viewModel)
            }
            SnCard(radius = 20) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Session", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    GPill(
                        when {
                            active -> "LIVE"
                            requested -> "REQUESTED"
                            !connected -> "NOT CONNECTED"
                            !online -> "OFFLINE"
                            else -> "OFF"
                        },
                        when {
                            active -> Color(0xFF16A34A)
                            requested -> Color(0xFFF59E0B)
                            else -> sn.muted
                        }
                    )
                }
                if (active) {
                    Spacer(Modifier.height(12.dp))
                    val currentBitmap = bitmap
                    if (currentBitmap != null) {
                        Image(
                            bitmap = currentBitmap.asImageBitmap(),
                            contentDescription = "Child screen",
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp)),
                            contentScale = ContentScale.FillWidth
                        )
                    } else {
                        Text(
                            "Loading…",
                            color = sn.muted
                        )
                    }
                    if (audioChunk != null) {
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (soundOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                                contentDescription = null,
                                tint = sn.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (soundOn) "Sound on" else "Sound off",
                                modifier = Modifier.weight(1f),
                                fontWeight = FontWeight.SemiBold
                            )
                            SnMintButton(
                                text = if (soundOn) "Mute" else "Unmute",
                                onClick = { soundOn = !soundOn },
                                modifier = Modifier.width(120.dp)
                            )
                        }
                    }
                }
            }
            if (active || requested) {
                SnPrimaryButton(
                    text = if (active) "Stop" else "Cancel request",
                    onClick = {
                        viewModel.stopScreenShare()
                        requested = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                SnPrimaryButton(
                    text = "Start screen share",
                    onClick = {
                        viewModel.requestScreenShare()
                        requested = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = online
                )
            }
            SnMintButton(
                text = "Folder",
                onClick = onOpenFolder,
                modifier = Modifier.fillMaxWidth()
            )
    }
}

/**
 * Reads an optional audio chunk from a sharing session without a
 * compile-time dependency on the field: returns Base64 audio to sample
 * rate (Hz, default 16 kHz) when the session carries `audioBase64`
 * (and optionally `audioSampleRate` / `sampleRate`), else null.
 */
private fun sharingAudioChunk(frame: Any?): Pair<String, Int>? {
    if (frame == null) return null
    fun read(name: String): Any? = try {
        frame.javaClass.methods
            .firstOrNull { it.name == name && it.parameterCount == 0 }
            ?.invoke(frame)
    } catch (e: Exception) {
        null
    } ?: try {
        frame.javaClass.getDeclaredField(name.removePrefix("get").replaceFirstChar { it.lowercase() })
            .apply { isAccessible = true }.get(frame)
    } catch (e: Exception) {
        null
    }
    val audio = (read("getAudioBase64") as? String)?.takeIf { it.isNotBlank() }
        ?: return null
    val rate = (read("getAudioSampleRate") as? Number)?.toInt()
        ?: (read("getSampleRate") as? Number)?.toInt()
        ?: (read("getAudioRate") as? Number)?.toInt()
        ?: 16_000
    return audio to rate.coerceIn(8_000, 48_000)
}

/**
 * Plays Base64 PCM16 mono session audio on the media stream at full
 * volume. Chunks are written to one streaming [android.media.AudioTrack]
 * so consecutive frames play back-to-back; identical chunks are skipped.
 */
private class SharingAudioPlayer {
    private var track: android.media.AudioTrack? = null
    private var trackRate: Int = 0
    private var lastChunkHash: Int = 0
    @Volatile private var volume: Float = 1f

    fun setVolume(value: Float) {
        volume = value
        try {
            track?.setVolume(value)
        } catch (e: Exception) {
            // Track may be releasing; next play() recreates it.
        }
    }

    suspend fun play(base64: String, sampleRate: Int) {
        val hash = base64.hashCode()
        if (hash == lastChunkHash) return
        lastChunkHash = hash
        val bytes = try {
            android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
        } catch (e: Exception) {
            return
        }
        if (bytes.size < 2) return
        withContext(Dispatchers.IO) {
            try {
                val current = ensureTrack(sampleRate) ?: return@withContext
                current.setVolume(volume)
                current.write(bytes, 0, bytes.size - (bytes.size % 2))
            } catch (e: Exception) {
                release()
            }
        }
    }

    private fun ensureTrack(sampleRate: Int): android.media.AudioTrack? {
        val existing = track
        if (existing != null && trackRate == sampleRate &&
            existing.state == android.media.AudioTrack.STATE_INITIALIZED
        ) {
            if (existing.playState != android.media.AudioTrack.PLAYSTATE_PLAYING) {
                existing.play()
            }
            return existing
        }
        release()
        val minBuffer = android.media.AudioTrack.getMinBufferSize(
            sampleRate,
            android.media.AudioFormat.CHANNEL_OUT_MONO,
            android.media.AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) return null
        val created = android.media.AudioTrack.Builder()
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                android.media.AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuffer * 2, sampleRate)) // ~0.5s+ headroom
            .setTransferMode(android.media.AudioTrack.MODE_STREAM)
            .build()
        if (created.state != android.media.AudioTrack.STATE_INITIALIZED) {
            created.release()
            return null
        }
        created.setVolume(volume)
        created.play()
        track = created
        trackRate = sampleRate
        return created
    }

    fun release() {
        try {
            track?.pause()
            track?.flush()
            track?.release()
        } catch (e: Exception) {
            // Already released.
        }
        track = null
        trackRate = 0
        lastChunkHash = 0
    }
}

@Composable
fun CallScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val incomingCall by viewModel.incomingCall.collectAsStateWithLifecycle()
    val online by viewModel.childOnline.collectAsStateWithLifecycle()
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
            permissionMessage = "Microphone permission needed"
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

    val sn = snPalette()
    val dev = rememberSnDevice(viewModel)
    SnScreen {
        SnHeader("Voice call", onBack = onBack, eyebrow = dev.label)
            DeviceGateCard(viewModel)
            val incoming = incomingCall
            if (incoming != null && callState.phase == CallPhase.IDLE) {
                SnCard(radius = 20) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Rounded.Call,
                            contentDescription = null,
                            tint = Color(0xFF16A34A),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Incoming call",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SnPrimaryButton(
                                text = "Accept",
                                onClick = {
                                    withMicPermission("ACCEPT:${incoming.callId}") {
                                        executeAccept(incoming.callId)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            SnMintButton(
                                text = "Reject",
                                onClick = { viewModel.callEngine.rejectCall(incoming.callId) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            SnCard(radius = 20) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        Icons.Rounded.Call,
                        contentDescription = null,
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        when (callState.phase) {
                            CallPhase.IDLE -> "Call the child device"
                            CallPhase.RINGING_OUT -> "Calling…"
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
                            color = sn.primary,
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
                                Color(0xFFB4233A)
                            } else {
                                sn.muted
                            }
                        )
                    }
                    if (permissionMessage != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(permissionMessage!!, color = Color(0xFF8A5200))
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
                        if (callState.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (callState.muted) "Microphone muted" else "Microphone on",
                        tint = if (callState.muted) Color(0xFFB4233A) else Color(0xFF16A34A)
                    )
                    SnMintButton(
                        text = if (callState.muted) "Unmute" else "Mute",
                        onClick = { viewModel.callEngine.setMuted(!callState.muted) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            when (callState.phase) {
                CallPhase.IDLE, CallPhase.ENDED, CallPhase.FAILED -> SnPrimaryButton(
                    text = "Start call",
                    onClick = { withMicPermission("START") { executeStart() } },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = online
                )
                CallPhase.RINGING_OUT, CallPhase.RINGING_IN, CallPhase.CONNECTING ->
                    SnPrimaryButton(
                        text = "Cancel call",
                        onClick = { viewModel.callEngine.endCall() },
                        modifier = Modifier.fillMaxWidth()
                    )
                CallPhase.CONNECTED -> SnPrimaryButton(
                    text = "End call",
                    onClick = { viewModel.callEngine.endCall() },
                    modifier = Modifier.fillMaxWidth()
                )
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
    val online by viewModel.childOnline.collectAsStateWithLifecycle()
    var cameraChoice by remember { mutableStateOf<String?>(null) }
    // Pending rows leave the UI after 10s; tick so none go stale.
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            nowMillis = System.currentTimeMillis()
        }
    }
    val visibleCommands = commands.filter { command ->
        !((command.status == "Pending" || command.status == "Processing") &&
            nowMillis - command.createdAtMillis >= 10_000)
    }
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

    val sn = snPalette()
    val dev = rememberSnDevice(viewModel)
    SnScreen {
        SnHeader("Commands", onBack = onBack, eyebrow = dev.label)
            DeviceGateCard(viewModel)
            if (statusMessage != null) {
                SnCard(radius = 20) { Text(statusMessage!!, color = sn.muted) }
            }
            SnCard(radius = 20) {
                Text("Actions", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SnMintButton(
                        text = "Flashlight on",
                        onClick = { viewModel.flashlight(true) },
                        modifier = Modifier.weight(1f),
                        enabled = online
                    )
                    SnMintButton(
                        text = "Flashlight off",
                        onClick = { viewModel.flashlight(false) },
                        modifier = Modifier.weight(1f),
                        enabled = online
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SnMintButton(
                        text = "Screenshot",
                        onClick = { viewModel.requestScreenshot() },
                        modifier = Modifier.weight(1f),
                        enabled = online
                    )
                    SnMintButton(
                        text = "Photo",
                        onClick = { cameraChoice = "photo" },
                        modifier = Modifier.weight(1f),
                        enabled = online
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SnMintButton(
                        text = "Video",
                        onClick = { cameraChoice = "video" },
                        modifier = Modifier.weight(1f),
                        enabled = online
                    )
                    SnMintButton(
                        text = "Gallery sync",
                        onClick = { viewModel.requestGallerySync() },
                        modifier = Modifier.weight(1f),
                        enabled = online
                    )
                }
            }
            SnCard(radius = 20) {
                Text("Call a number", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    shape = RoundedCornerShape(14.dp),
                    value = dialNumber,
                    onValueChange = { dialNumber = it.filter { c -> c.isDigit() || c == '+' || c == ' ' || c == '-' } },
                    label = { Text("Phone number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SnPrimaryButton(
                        text = "Call",
                        onClick = { viewModel.requestDial(dialNumber) },
                        modifier = Modifier.weight(1f),
                        enabled = online
                    )
                    SnMintButton(
                        text = "Save as my number",
                        onClick = { viewModel.setParentPhone(dialNumber) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!parentPhone.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    SnMintButton(
                        text = "Call me ($parentPhone)",
                        onClick = { viewModel.requestDial(parentPhone!!) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            SnCard(radius = 20) {
                Text("Message", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    shape = RoundedCornerShape(14.dp),
                    value = messageText, onValueChange = { messageText = it },
                    label = { Text("Message") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = online
                )
                Spacer(Modifier.height(8.dp))
                SnPrimaryButton(
                    text = "Send",
                    onClick = {
                        if (messageText.isNotBlank()) {
                            viewModel.sendCommand("MESSAGE", messageText.trim())
                            messageText = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = online
                )
            }
            SnCard(radius = 20) {
                Text("Reminder", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    shape = RoundedCornerShape(14.dp),
                    value = reminderText, onValueChange = { reminderText = it },
                    label = { Text("Reminder text") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = online
                )
                Spacer(Modifier.height(8.dp))
                SnMintButton(
                    text = "Send reminder",
                    onClick = { viewModel.sendCommand("REMINDER", reminderText) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = online
                )
            }
            SnMintButton(
                text = "Alert sound",
                onClick = { viewModel.sendCommand("PLAY_ALERT", "alert") },
                modifier = Modifier.fillMaxWidth(),
                enabled = online
            )
            SnMintButton(
                text = "Location",
                onClick = { viewModel.sendCommand("REQUEST_LOCATION", "location") },
                modifier = Modifier.fillMaxWidth(),
                enabled = online
            )
            SnMintButton(
                text = "Device status",
                onClick = { viewModel.sendCommand("REQUEST_STATUS", "status") },
                modifier = Modifier.fillMaxWidth(),
                enabled = online
            )
            SnMintButton(
                text = "Sync",
                onClick = { viewModel.sendCommand("REQUEST_SYNC", "sync") },
                modifier = Modifier.fillMaxWidth(),
                enabled = online
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "History",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (commands.isNotEmpty()) {
                    SnMintButton(
                        text = "Clear",
                        onClick = { viewModel.clearCommandHistory() }
                    )
                }
            }
            if (visibleCommands.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GPill(
                        "${visibleCommands.count { it.status == "Pending" || it.status == "Processing" }} PENDING",
                        Color(0xFFF59E0B)
                    )
                    GPill(
                        "${visibleCommands.count { it.status == "Completed" }} COMPLETED",
                        Color(0xFF16A34A)
                    )
                    GPill(
                        "${visibleCommands.count { it.status == "Failed" }} FAILED",
                        Color(0xFFB4233A)
                    )
                }
            }
            if (visibleCommands.isEmpty()) {
                Text("No commands", color = sn.muted)
            } else {
                visibleCommands.forEach { command ->
                    CommandHistoryItem(command = command, viewModel = viewModel)
                }
            }
        }
    }

    cameraChoice?.let { kind ->
        CameraChoiceDialog(
            title = if (kind == "photo") "Photo" else "Video",
            onDismiss = { cameraChoice = null },
            onChoose = { camera ->
                if (kind == "photo") viewModel.requestPhoto(camera)
                else viewModel.requestVideo(camera)
                cameraChoice = null
            }
        )
    }
}

@Composable
private fun CommandHistoryItem(command: RemoteCommand, viewModel: ParentViewModel) {
    val sn = snPalette()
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

    SnCard(radius = 20) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(command.type, fontWeight = FontWeight.SemiBold)
                if (command.payload.isNotBlank()) {
                    Text(
                        command.payload,
                        color = sn.muted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    Format.relativeTime(command.createdAtMillis, System.currentTimeMillis()),
                    color = sn.muted,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            GCommandPill(command.status)
            if (command.status == "Completed" || command.status == "Failed") {
                IconButton(onClick = { viewModel.deleteCommandHistory(command) }) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "Delete from history",
                        tint = Color(0xFFB4233A)
                    )
                }
            }
        }
        if (command.resultText.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(command.resultText, color = sn.muted)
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
                Text("Loading…", color = sn.muted)
            } else if (preview == null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Could not load image",
                    color = Color(0xFFB4233A)
                )
            }
            if (preview != null) {
                Spacer(Modifier.height(12.dp))
                Image(
                    bitmap = preview.asImageBitmap(),
                    contentDescription = "Result of ${command.type}",
                    modifier = Modifier.fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Fit
                )
            }
        }
        if (command.resultUrl.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            SnMintButton(
                text = if (looksLikeVideo) "Download video" else "Download",
                onClick = {
                    viewModel.downloadResult(command.resultUrl, downloadName, downloadMime)
                },
                modifier = Modifier.fillMaxWidth()
            )
    }
}
