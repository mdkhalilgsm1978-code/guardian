package com.guardian.core.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.data.GuardianMessage
import com.guardian.core.data.GuardianRepository
import com.guardian.core.data.VaultItem
import com.guardian.core.firebase.FirebaseGateway
import com.guardian.core.designsystem.ConfirmationDialog
import com.guardian.core.designsystem.EmptyState
import com.guardian.core.designsystem.ErrorState
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.GuardianLogo
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.designsystem.SettingToggleRow
import com.guardian.core.designsystem.StatusPill
import com.guardian.core.logic.Format
import com.guardian.core.security.BiometricHelper
import com.guardian.core.security.PinManager
import com.guardian.core.security.VaultCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun SplashScreen(subtitle: String) {
    var started by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (started) 1f else 0.7f,
        animationSpec = tween(900),
        label = "splashScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(900),
        label = "splashAlpha"
    )
    LaunchedEffect(Unit) { started = true }
    // Splash.dc_33 exactly: deep-teal #0B4F4A ground (both themes),
    // white 116dp / radius-34 tile holding the real Safenest logo,
    // 34sp name, #BFE3DE tagline, version 36dp from the bottom.
    // `subtitle` is kept for call-site compatibility; the design
    // tagline is always shown. Version is the real installed
    // versionName (design artboard shows a placeholder 2.0.0).
    val context = LocalContext.current
    val versionName = remember(context) {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (e: Exception) {
            null
        } ?: "1.6.2"
    }
    Box(
        Modifier.fillMaxSize().background(GuardianColors.DeepTeal).padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.alpha(alpha).scale(scale)
        ) {
            Box(
                Modifier.size(116.dp)
                    .background(Color.White, RoundedCornerShape(34.dp)),
                contentAlignment = Alignment.Center
            ) {
                GuardianLogo(sizeDp = 96)
            }
            Text(
                "Safenest",
                color = Color.White,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.34).sp
            )
            Text(
                "Safer screens, together",
                color = Color(0xFFBFE3DE),
                fontSize = 16.sp
            )
        }
        Text(
            "Version $versionName",
            color = Color(0xFF9CCFC8),
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
        )
    }
}

fun queryDisplayName(context: android.content.Context, uri: Uri): String {
    var name = "file"
    try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) name = cursor.getString(index) ?: name
        }
    } catch (e: Exception) {
        // fall through with default name
    }
    return name
}

/**
 * Personal vault: local-only, PIN + optional biometric, AES/GCM with an
 * Android Keystore key, no automatic cloud upload, auto-lock after the app
 * spends more than 60 seconds in the background.
 */
@Composable
fun VaultScreen(repository: GuardianRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items by repository.vaultItems.collectAsStateWithLifecycle(initialValue = emptyList())
    val pinHash by repository.preferences.pinHash.collectAsStateWithLifecycle(initialValue = null)
    val pinSalt by repository.preferences.pinSalt.collectAsStateWithLifecycle(initialValue = null)
    val biometricEnabled by repository.preferences.biometricEnabled.collectAsStateWithLifecycle(initialValue = false)

    var unlocked by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var confirmInput by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<VaultItem?>(null) }
    var pendingExport by remember { mutableStateOf<VaultItem?>(null) }
    var backgroundedAt by remember { mutableLongStateOf(0L) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> backgroundedAt = System.currentTimeMillis()
                Lifecycle.Event.ON_START -> {
                    if (backgroundedAt > 0 && System.currentTimeMillis() - backgroundedAt > 60_000) {
                        unlocked = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val name = queryDisplayName(context, uri)
                    val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                    val bytes = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: throw IllegalStateException("Could not read selected file")
                    }
                    val encrypted = withContext(Dispatchers.IO) { VaultCrypto.encryptForVault(bytes) }
                    val dir = File(context.filesDir, "vault").apply { mkdirs() }
                    val file = File(dir, UUID.randomUUID().toString() + ".enc")
                    withContext(Dispatchers.IO) { file.writeBytes(encrypted) }
                    repository.addVaultItem(
                        VaultItem(
                            displayName = name, mimeType = mime, encryptedPath = file.absolutePath,
                            sizeBytes = bytes.size.toLong(), addedAtMillis = System.currentTimeMillis()
                        )
                    )
                    error = null
                } catch (e: Exception) {
                    error = "Import failed: ${e.message}"
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val item = pendingExport
        pendingExport = null
        if (uri != null && item != null) {
            scope.launch {
                try {
                    val decrypted = withContext(Dispatchers.IO) {
                        VaultCrypto.decryptFromVault(File(item.encryptedPath).readBytes())
                    }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(decrypted) }
                            ?: throw IllegalStateException("Could not open export destination")
                    }
                    error = null
                } catch (e: Exception) {
                    error = "Export failed: ${e.message}"
                }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Vault", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (error != null) ErrorState(error!!)

        if (!unlocked) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = GuardianColors.Accent)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (pinHash == null) "Create a vault PIN" else "Enter your vault PIN",
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it.filter { c -> c.isDigit() }.take(8) },
                    label = { Text("PIN (4-8 digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true
                )
                if (pinHash == null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = confirmInput,
                        onValueChange = { confirmInput = it.filter { c -> c.isDigit() }.take(8) },
                        label = { Text("Confirm PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true
                    )
                }
                Spacer(Modifier.height(16.dp))
                PremiumButton(
                    text = if (pinHash == null) "Create PIN and open vault" else "Unlock vault",
                    onClick = {
                        scope.launch {
                            if (pinHash == null) {
                                when {
                                    !PinManager.isValidPinFormat(pinInput) ->
                                        error = "PIN must be 4-8 digits."
                                    pinInput != confirmInput ->
                                        error = "PINs do not match."
                                    else -> {
                                        val salt = PinManager.newSalt()
                                        repository.preferences.setPin(PinManager.hashPin(pinInput, salt), salt)
                                        unlocked = true
                                        error = null
                                    }
                                }
                            } else if (PinManager.verifyPin(pinInput, pinSalt ?: "", pinHash ?: "")) {
                                unlocked = true
                                error = null
                            } else {
                                error = "Incorrect PIN."
                            }
                            pinInput = ""
                            confirmInput = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (pinHash != null && biometricEnabled) {
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(
                        text = "Unlock with biometrics",
                        onClick = {
                            val activity = context as? FragmentActivity
                            if (activity == null) {
                                error = "Biometric unlock is unavailable here."
                            } else {
                                BiometricHelper.authenticate(
                                    activity, "Unlock vault", "Confirm it is you",
                                    onSuccess = { unlocked = true; error = null },
                                    onError = { error = it }
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PremiumButton(
                    text = "Import file",
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = "Lock now",
                    onClick = { unlocked = false },
                    modifier = Modifier.weight(1f)
                )
            }
            if (items.isEmpty()) {
                EmptyState("Vault is empty")
            } else {
                items.forEach { item ->
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = GuardianColors.Primary)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.displayName, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${Format.bytes(item.sizeBytes)} • ${item.mimeType}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            IconButton(onClick = {
                                pendingExport = item
                                exportLauncher.launch(item.displayName)
                            }) {
                                Icon(Icons.Rounded.Share, contentDescription = "Export decrypted copy")
                            }
                            IconButton(onClick = { pendingDelete = item }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = GuardianColors.Danger)
                            }
                        }
                    }
                }
            }
            ChangePinCard(repository) { message -> error = message }
        }
    }

    pendingDelete?.let { item ->
        ConfirmationDialog(
            title = "Delete vault file?",
            message = "\"${item.displayName}\" will be deleted.",
            confirmText = "Delete",
            onConfirm = {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        val file = File(item.encryptedPath)
                        // Best-effort secure deletion: overwrite before unlinking.
                        try {
                            if (file.exists()) {
                                file.outputStream().use { it.write(ByteArray(file.length().toInt().coerceAtMost(1_000_000))) }
                            }
                        } catch (e: Exception) {
                            // continue to delete
                        }
                        file.delete()
                    }
                    repository.deleteVaultItem(item)
                }
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun ChangePinCard(repository: GuardianRepository, onMessage: (String?) -> Unit) {
    val scope = rememberCoroutineScope()
    var oldPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    SectionCard {
        Text("Change PIN", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = oldPin,
            onValueChange = { oldPin = it.filter { c -> c.isDigit() }.take(8) },
            label = { Text("Current PIN") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = newPin,
            onValueChange = { newPin = it.filter { c -> c.isDigit() }.take(8) },
            label = { Text("New PIN (4-8 digits)") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true
        )
        Spacer(Modifier.height(12.dp))
        SecondaryButton(
            text = "Change PIN",
            onClick = {
                scope.launch {
                    val hash = repository.preferences.pinHash.first()
                    val salt = repository.preferences.pinSalt.first()
                    when {
                        hash == null || salt == null -> onMessage("No PIN is set yet.")
                        !PinManager.verifyPin(oldPin, salt, hash) -> onMessage("Current PIN is incorrect.")
                        !PinManager.isValidPinFormat(newPin) -> onMessage("New PIN must be 4-8 digits.")
                        else -> {
                            val newSalt = PinManager.newSalt()
                            repository.preferences.setPin(PinManager.hashPin(newPin, newSalt), newSalt)
                            oldPin = ""
                            newPin = ""
                            onMessage(null)
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun MessagesScreen(
    messages: List<GuardianMessage>,
    myRole: String,
    onSend: (String) -> Unit,
    cloudConfigured: Boolean,
    onSendVoice: (File, Int) -> Unit = { _, _ -> },
    sendEnabled: Boolean = true,
    disabledLabel: String? = null
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    var recorder by remember { mutableStateOf<android.media.MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var recordingError by remember { mutableStateOf<String?>(null) }
    var playingUrl by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    val playScope = rememberCoroutineScope()
    val firebaseGateway = remember(context) { FirebaseGateway(context) }

    fun stopPlayer() {
        try { player?.stop() } catch (e: Exception) { }
        try { player?.release() } catch (e: Exception) { }
        player = null
        playingUrl = null
    }

    fun stopRecording(send: Boolean) {
        val activeRecorder = recorder
        val file = recordingFile
        val seconds = recordingSeconds
        recorder = null
        recordingFile = null
        recordingSeconds = 0
        try {
            activeRecorder?.stop()
        } catch (e: Exception) {
            // Too short / no audio captured.
            if (send) recordingError = "Recording too short"
            file?.delete()
            try { activeRecorder?.release() } catch (ignored: Exception) { }
            return
        }
        try { activeRecorder?.release() } catch (ignored: Exception) { }
        if (send && file != null && file.length() > 0) {
            onSendVoice(file, seconds.coerceAtLeast(1))
        } else {
            file?.delete()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) recordingError = "Microphone permission needed"
    }

    LaunchedEffect(recorder) {
        if (recorder != null) {
            recordingSeconds = 0
            while (recordingSeconds < 60) {
                delay(1000)
                if (recorder == null) break
                recordingSeconds += 1
            }
            if (recorder != null) stopRecording(send = true)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopPlayer()
            try { recorder?.release() } catch (e: Exception) { }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (!sendEnabled && disabledLabel != null) {
            StatusPill(text = disabledLabel, color = GuardianColors.Warning, showDot = true)
            Spacer(Modifier.height(12.dp))
        }
        if (recordingError != null) {
            Spacer(Modifier.height(8.dp))
            Text(recordingError!!, color = GuardianColors.Danger, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(12.dp))
        if (messages.isEmpty()) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                EmptyState("No messages yet")
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    val mine = message.senderRole == myRole
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
                    ) {
                        Column(
                            Modifier
                                .background(
                                    if (mine) GuardianColors.Primary else MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(
                                        topStart = 20.dp, topEnd = 20.dp,
                                        bottomStart = if (mine) 20.dp else 6.dp,
                                        bottomEnd = if (mine) 6.dp else 20.dp
                                    )
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            if (message.type == "VOICE" && message.mediaUrl.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val isPlaying = playingUrl == message.mediaUrl
                                    IconButton(
                                        onClick = {
                                            if (isPlaying) {
                                                stopPlayer()
                                            } else {
                                                stopPlayer()
                                                playScope.launch {
                                                    // firestore:// refs resolve to a cache file first;
                                                    // legacy https:// URLs play directly.
                                                    val source = if (firebaseGateway.isFirestoreReference(message.mediaUrl)) {
                                                        val resolved = firebaseGateway.resolveToCacheFile(
                                                            message.mediaUrl,
                                                            "voice-${message.sentAtMillis}.m4a"
                                                        )
                                                        val file = resolved.getOrNull()
                                                        if (file == null) {
                                                            recordingError = resolved.exceptionOrNull()?.message
                                                                ?: "Could not download voice message."
                                                            return@launch
                                                        }
                                                        file.absolutePath
                                                    } else {
                                                        message.mediaUrl
                                                    }
                                                try {
                                                    val mediaPlayer = android.media.MediaPlayer()
                                                    mediaPlayer.setDataSource(source)
                                                    mediaPlayer.setOnPreparedListener { it.start() }
                                                    mediaPlayer.setOnCompletionListener { stopPlayer() }
                                                    mediaPlayer.setOnErrorListener { _, _, _ ->
                                                        stopPlayer()
                                                        true
                                                    }
                                                    mediaPlayer.prepareAsync()
                                                    player = mediaPlayer
                                                    playingUrl = message.mediaUrl
                                                } catch (e: Exception) {
                                                    recordingError = "Could not play voice message: ${e.message}"
                                                }
                                                }
                                            }
                                        },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause voice message" else "Play voice message",
                                            tint = if (mine) Color.White else GuardianColors.Primary
                                        )
                                    }
                                    Text(
                                        "Voice message • ${message.durationSec}s",
                                        color = if (mine) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            } else {
                                Text(
                                    message.body,
                                    color = if (mine) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                "${message.senderName} • ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.sentAtMillis))}" +
                                    if (mine) (if (message.synced) " • sent" else " • queued") else "",
                                color = if (mine) Color.White.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (recorder != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Mic, contentDescription = null, tint = GuardianColors.Danger)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Recording… ${recordingSeconds}s / 60s",
                    color = GuardianColors.Danger,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { stopRecording(send = false) }) { Text("Cancel") }
                IconButton(
                    onClick = { stopRecording(send = true) },
                    modifier = Modifier.size(52.dp)
                        .background(GuardianColors.Danger, RoundedCornerShape(14.dp))
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Stop and send voice message", tint = Color.White)
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    enabled = sendEnabled,
                    label = { Text("Message") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 3
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    enabled = sendEnabled,
                    onClick = {
                        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                            context, android.Manifest.permission.RECORD_AUDIO
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                        } else {
                            try {
                                val dir = File(context.cacheDir, "voice").apply { mkdirs() }
                                val file = File(dir, "voice-${System.currentTimeMillis()}.m4a")
                                val mediaRecorder = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                                    android.media.MediaRecorder(context)
                                } else {
                                    @Suppress("DEPRECATION")
                                    android.media.MediaRecorder()
                                }
                                mediaRecorder.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
                                mediaRecorder.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
                                mediaRecorder.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
                                mediaRecorder.setAudioSamplingRate(44100)
                                mediaRecorder.setAudioEncodingBitRate(64000)
                                mediaRecorder.setOutputFile(file.absolutePath)
                                mediaRecorder.prepare()
                                mediaRecorder.start()
                                recordingFile = file
                                recordingError = null
                                recorder = mediaRecorder
                            } catch (e: Exception) {
                                recordingError = "Could not start recording: ${e.message}"
                            }
                        }
                    },
                    modifier = Modifier.size(52.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(14.dp))
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = "Record voice message", tint = GuardianColors.Primary)
                }
                Spacer(Modifier.width(8.dp))
                IconButton(
                    enabled = sendEnabled,
                    onClick = {
                        if (draft.isNotBlank()) {
                            onSend(draft.trim())
                            draft = ""
                        }
                    },
                    modifier = Modifier.size(52.dp)
                        .background(GuardianColors.Primary, RoundedCornerShape(14.dp))
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send message", tint = Color.White)
                }
            }
        }
    }
}

@Composable
fun ConnectionScreen(
    isOnline: Boolean,
    networkType: String,
    cloudConfigured: Boolean,
    cloudSyncEnabled: Boolean,
    lastSyncMillis: Long,
    pendingCount: Int,
    onToggleCloudSync: (Boolean) -> Unit,
    onSyncNow: () -> Unit
) {
    var syncing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Connection", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        SectionCard {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill(
                    text = if (isOnline) "Online" else "Offline",
                    color = if (isOnline) GuardianColors.Success else GuardianColors.Danger,
                    showDot = true
                )
                StatusPill(
                    text = if (cloudConfigured) "Connected" else "Not connected",
                    color = if (cloudConfigured) GuardianColors.Primary else GuardianColors.Warning
                )
                if (pendingCount > 0) {
                    StatusPill(text = "$pendingCount pending", color = GuardianColors.Warning)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (networkType.isNotBlank()) {
                Text("Network: $networkType", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
            }
            Text(
                "Last sync: ${Format.relativeTime(lastSyncMillis, System.currentTimeMillis())}",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (pendingCount > 0) {
                Text(
                    "Pending: $pendingCount",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        SectionCard {
            SettingToggleRow(
                title = "Sync",
                checked = cloudSyncEnabled,
                onCheckedChange = onToggleCloudSync
            )
        }
        PremiumButton(
            text = if (syncing) "Sync queued…" else "Sync now",
            onClick = {
                onSyncNow()
                syncing = true
                scope.launch {
                    delay(1500)
                    syncing = false
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun LegalScreen(title: String, body: String) {
    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        SectionCard {
            Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

const val PRIVACY_POLICY_TEXT = """Safenest is a consent-based parental safety app.

What Safenest collects
- Account email and display name for sign-in.
- Device status (model, Android version, battery, network type) from enrolled devices.
- Location only when the child device has granted Android location permission AND turned location sharing on inside Safenest. A persistent indicator is shown while sharing is active.
- App usage statistics only when "Usage access" is granted in Android Settings.
- Messages sent inside Safenest, safety alerts, and files a user explicitly selects to share.
- Vault files stay encrypted on the local device and are never uploaded automatically.

What Safenest never does
- No stealth or hidden monitoring, no hidden camera or microphone activation, no silent screen capture, no interception of other apps' notifications or private chats, and no deceptive app disguises.
- Screen sharing only starts after the device owner accepts Android's MediaProjection permission dialog, shows a persistent indicator, and can be stopped at any time.
- Standing consent toggles (screenshot, photo/video, gallery, flashlight, open-app, screen share, call auto-answer) are OFF by default, are set on the child device, can be paused all at once, and every action still shows a visible notification/indicator. Android's own screen-capture prompt cannot be bypassed.
- Gallery index (names/thumbnails) is shared only after media permission is granted in Safenest Child; original photos/videos upload only when the parent requests that specific item.
- Safenest never disguises itself as another app; its name and icon always say Safenest.

Your controls
- Location sharing, cloud sync, notifications and biometric lock can be turned off in Settings.
- Paired devices can be removed or revoked at any time; revoked devices lose access immediately.
- Location history retention is configurable, and old records are deleted automatically.

Data storage
- Local data is stored in an encrypted-at-rest Android app sandbox (Room + DataStore); the vault uses AES/GCM with an Android Keystore key.
- Cloud data, when Firebase is configured by the project owner, is protected by Firestore security rules so users can only access their own paired devices."""

const val TERMS_TEXT = """By using Safenest you agree to use it only for devices you own or are legally authorized to manage, with the informed consent of the device user where required by law.

- Pairing a device requires approval on both devices.
- You are responsible for keeping your account credentials and vault PIN safe.
- Safenest provides safety tools, not a guarantee of safety; always follow local laws on parental controls and child privacy.
- Features that depend on Firebase (cross-device sync, calls, screen-share media) require the project owner to configure their own Firebase project.
- The software is provided "as is" without warranty, to the extent permitted by law."""
