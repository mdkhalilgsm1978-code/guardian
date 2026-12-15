package com.guardian.core.firebase

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import android.util.Base64
import java.io.File
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Thin, guarded Firebase layer.
 *
 * Configured via google-services.json (see docs/FIREBASE_SETUP.md). When it
 * is absent, [isConfigured] is false, every call returns a failure Result
 * with a clear message, and the app works in local/offline mode. We never
 * call FirebaseAuth.getInstance() etc. when unconfigured.
 */
class FirebaseGateway(private val context: Context) {

    val isConfigured: Boolean by lazy {
        try {
            FirebaseApp.initializeApp(context) != null
        } catch (e: Exception) {
            false
        }
    }

    val statusText: String
        get() = if (isConfigured) {
            "Firebase connected"
        } else {
            "Firebase not configured — local mode. Add google-services.json (docs/FIREBASE_SETUP.md) to enable cross-device sync."
        }

    private fun notConfigured(): Result<Nothing> =
        Result.failure(IllegalStateException("Firebase is not configured on this build."))

    suspend fun signIn(email: String, password: String): Result<String> {
        if (!isConfigured) return notConfigured()
        return try {
            val result = FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password).awaitTask()
            Result.success(result.user?.uid ?: "")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun register(email: String, password: String): Result<String> {
        if (!isConfigured) return notConfigured()
        return try {
            val result = FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password).awaitTask()
            // Verification email is sent once by the parent auth flow
            // (proceedAfterAuth), which shows the blocking screen.
            Result.success(result.user?.uid ?: "")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> {
        if (!isConfigured) return notConfigured()
        return try {
            FirebaseAuth.getInstance().sendPasswordResetEmail(email).awaitTask()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Email-verified state of the signed-in user, or null when there is
     * no email/password user (signed out, anonymous child session, or
     * Firebase unconfigured). Child anonymous flow is never gated.
     */
    fun isEmailVerified(): Boolean? {
        if (!isConfigured) return null
        return try {
            val user = FirebaseAuth.getInstance().currentUser
            if (user == null || user.isAnonymous || user.email.isNullOrBlank()) null
            else user.isEmailVerified
        } catch (e: Exception) {
            null
        }
    }

    /** Reloads the user from Firebase, then returns the verified state. */
    suspend fun reloadEmailVerified(): Result<Boolean> {
        if (!isConfigured) return notConfigured()
        val user = FirebaseAuth.getInstance().currentUser
            ?: return Result.failure(IllegalStateException("No signed-in Firebase user."))
        if (user.isAnonymous) {
            return Result.failure(IllegalStateException("Anonymous session has no email to verify."))
        }
        return try {
            user.reload().awaitTask()
            Result.success(user.isEmailVerified)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendEmailVerification(): Result<Unit> {
        if (!isConfigured) return notConfigured()
        val user = FirebaseAuth.getInstance().currentUser
            ?: return Result.failure(IllegalStateException("No signed-in Firebase user."))
        return try {
            user.sendEmailVerification().awaitTask()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Child-device sign-in (v1.4.0): the child never needs the parent's
     * password. It signs in anonymously; pairing then links this uid to
     * the parent account via device_links/{uid}. Requires Anonymous
     * sign-in to be enabled in the Firebase console (Authentication >
     * Sign-in method). Reuses an existing anonymous session so the child
     * uid (and therefore its device link) stays stable across restarts.
     */
    suspend fun signInAnonymously(): Result<String> {
        if (!isConfigured) return notConfigured()
        return try {
            val auth = FirebaseAuth.getInstance()
            val existing = auth.currentUser
            if (existing != null && existing.isAnonymous) {
                return Result.success(existing.uid)
            }
            // A leftover parent-account session on a child phone must not
            // become the "child" identity (it would link the parent to
            // themselves); drop it before going anonymous.
            if (existing != null) auth.signOut()
            val result = auth.signInAnonymously().awaitTask()
            Result.success(result.user?.uid ?: "")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun isAnonymous(): Boolean =
        if (isConfigured) {
            try {
                FirebaseAuth.getInstance().currentUser?.isAnonymous == true
            } catch (e: Exception) {
                false
            }
        } else {
            false
        }

    /**
     * Re-verifies the signed-in parent's account password (forgot app-lock
     * PIN flow). Never signs anyone in or out; anonymous child sessions
     * have no password and always fail here.
     */
    suspend fun reauthenticate(email: String, password: String): Result<Unit> {
        if (!isConfigured) return notConfigured()
        val user = FirebaseAuth.getInstance().currentUser
            ?: return Result.failure(IllegalStateException("No signed-in Firebase user."))
        if (user.isAnonymous || user.email.isNullOrBlank()) {
            return Result.failure(
                IllegalStateException("This session has no account password to verify.")
            )
        }
        return try {
            val credential = EmailAuthProvider.getCredential(email.trim(), password)
            user.reauthenticate(credential).awaitTask()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun signOut() {
        if (isConfigured) {
            try {
                FirebaseAuth.getInstance().signOut()
            } catch (e: Exception) {
                // Local session is cleared regardless.
            }
        }
    }

    suspend fun fcmToken(): Result<String> {
        if (!isConfigured) return notConfigured()
        return try {
            Result.success(FirebaseMessaging.getInstance().token.awaitTask())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Pushes a document to a top-level collection. Ownership fields are added by callers. */
    suspend fun pushDocument(collection: String, documentId: String?, data: Map<String, Any>): Result<String> {
        if (!isConfigured) return notConfigured()
        return try {
            val reference = if (documentId.isNullOrBlank()) {
                FirebaseFirestore.getInstance().collection(collection).document()
            } else {
                FirebaseFirestore.getInstance().collection(collection).document(documentId)
            }
            reference.set(withOwnerUid(data)).awaitTask()
            Result.success(reference.id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pushMessage(
        conversationId: String,
        senderRole: String,
        senderName: String,
        body: String,
        type: String = "TEXT",
        mediaUrl: String = "",
        durationSec: Int = 0,
        sentAtMillis: Long = System.currentTimeMillis()
    ): Result<String> =
        pushDocument(
            "guardian_messages", null,
            mapOf(
                "conversationId" to conversationId,
                "senderRole" to senderRole,
                "senderName" to senderName,
                "body" to body,
                "type" to type,
                "mediaUrl" to mediaUrl,
                "durationSec" to durationSec,
                "sentAtMillis" to sentAtMillis,
                "ownerUid" to (currentOwnerUid() ?: "")
            )
        )

    suspend fun pushCommand(deviceId: String, type: String, payload: String): Result<String> =
        pushDocument(
            "remote_commands", null,
            mapOf(
                "deviceId" to deviceId,
                "type" to type,
                "payload" to payload,
                "status" to "Pending",
                "resultUrl" to "",
                // Alias of resultUrl (media reference); both are always
                // written together so parent/child readers agree.
                "resultRef" to "",
                "resultText" to "",
                "createdAtMillis" to System.currentTimeMillis(),
                "updatedAtMillis" to System.currentTimeMillis(),
                "ownerUid" to (currentOwnerUid() ?: "")
            )
        )

    /**
     * Merge-write: device_status also carries the setup checklist and the
     * FCM token, which a plain set() here would silently wipe.
     */
    suspend fun pushDeviceStatus(deviceId: String, data: Map<String, Any>): Result<String> =
        updateDocument("device_status", deviceId, data + ("ownerUid" to (currentOwnerUid() ?: "")))
            .map { deviceId }

    suspend fun pushAlert(
        type: String, title: String, body: String,
        alertId: String = java.util.UUID.randomUUID().toString(),
        createdAtMillis: Long = System.currentTimeMillis()
    ): Result<String> =
        // Stable id = the local row's remoteId, so the listener on this
        // same phone dedupes instead of inserting an unread copy.
        updateDocument(
            "notifications", alertId,
            mapOf(
                "type" to type,
                "title" to title,
                "body" to body,
                "createdAtMillis" to createdAtMillis,
                "isRead" to false,
                "readAtMillis" to 0L,
                "ownerUid" to (currentOwnerUid() ?: "")
            )
        ).map { alertId }

    /** Merges fields into an existing document (creates it if missing). */
    suspend fun updateDocument(collection: String, documentId: String, data: Map<String, Any>): Result<Unit> {
        if (!isConfigured) return notConfigured()
        return try {
            FirebaseFirestore.getInstance().collection(collection).document(documentId)
                .set(withOwnerUid(data), SetOptions.merge()).awaitTask()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Live listener for all documents in [collection] belonging to the
     * owning parent account. On the parent phone that is the signed-in
     * uid; on a paired child phone (anonymous auth) it is the linked
     * parent uid from preferences — see [currentOwnerUid]. Returns null
     * when not configured/signed out.
     */
    fun listenOwned(
        collection: String,
        onDocs: (List<Pair<String, Map<String, Any?>>>) -> Unit
    ): ListenerRegistration? {
        val uid = currentOwnerUid() ?: return null
        return listenWhere(collection, "ownerUid", uid, onDocs)
    }

    /** Live listener for documents where [field] == [value]. */
    fun listenWhere(
        collection: String,
        field: String,
        value: String,
        onDocs: (List<Pair<String, Map<String, Any?>>>) -> Unit
    ): ListenerRegistration? {
        if (!isConfigured) return null
        return try {
            FirebaseFirestore.getInstance().collection(collection)
                .whereEqualTo(field, value)
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot == null) return@addSnapshotListener
                    onDocs(snapshot.documents.map { it.id to (it.data ?: emptyMap()) })
                }
        } catch (e: Exception) {
            null
        }
    }

    fun listenDocument(
        collection: String,
        documentId: String,
        onDoc: (Map<String, Any?>?) -> Unit
    ): ListenerRegistration? {
        if (!isConfigured) return null
        return try {
            FirebaseFirestore.getInstance().collection(collection).document(documentId)
                .addSnapshotListener { snapshot, _ -> onDoc(snapshot?.data) }
        } catch (e: Exception) {
            null
        }
    }

    fun listenSubcollection(
        collection: String,
        documentId: String,
        subcollection: String,
        onDocs: (List<Pair<String, Map<String, Any?>>>) -> Unit
    ): ListenerRegistration? {
        if (!isConfigured) return null
        return try {
            FirebaseFirestore.getInstance().collection(collection).document(documentId)
                .collection(subcollection)
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot == null) return@addSnapshotListener
                    onDocs(snapshot.documents.map { it.id to (it.data ?: emptyMap()) })
                }
        } catch (e: Exception) {
            null
        }
    }

    suspend fun pushSubDocument(
        collection: String,
        documentId: String,
        subcollection: String,
        data: Map<String, Any>
    ): Result<String> {
        if (!isConfigured) return notConfigured()
        return try {
            val reference = FirebaseFirestore.getInstance().collection(collection)
                .document(documentId).collection(subcollection).document()
            reference.set(withOwnerUid(data)).awaitTask()
            Result.success(reference.id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** One-shot document read (pairing code / device link lookups). */
    suspend fun getDocument(collection: String, documentId: String): Result<Map<String, Any?>?> {
        if (!isConfigured) return notConfigured()
        return try {
            val snapshot = FirebaseFirestore.getInstance().collection(collection)
                .document(documentId).get().awaitTask()
            Result.success(if (snapshot.exists()) snapshot.data else null)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * One-shot read of every document in [collection] owned by this
     * family (auto-delete cleanup). Empty when signed out/unconfigured
     * is a failure so cleanup never reports a fake "0 deleted" success
     * for cloud data it could not even see.
     */
    suspend fun listOwnedDocuments(
        collection: String
    ): Result<List<Pair<String, Map<String, Any?>>>> {
        if (!isConfigured) return notConfigured()
        val uid = currentOwnerUid()
            ?: return Result.failure(IllegalStateException("Not signed in."))
        return try {
            val snapshot = FirebaseFirestore.getInstance().collection(collection)
                .whereEqualTo("ownerUid", uid).get().awaitTask()
            Result.success(snapshot.documents.map { it.id to (it.data ?: emptyMap()) })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteDocument(collection: String, documentId: String): Result<Unit> {
        if (!isConfigured) return notConfigured()
        return try {
            FirebaseFirestore.getInstance().collection(collection).document(documentId)
                .delete().awaitTask()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * File transfer WITHOUT Firebase Storage (which needs the paid Blaze
     * plan): bytes are split into base64 chunks of at most ~667 KB each
     * (500 KB raw) under file_transfers/{fileId}/chunks/{index}, with a
     * metadata document file_transfers/{fileId}. Returns a reference string
     * "firestore://file_transfers/<fileId>" that [resolveFileBytes] and
     * [resolveToCacheFile] turn back into bytes/a file. Files are capped at
     * [MAX_TRANSFER_BYTES] (8 MB) — larger videos/gallery files fail with a
     * clear message instead of silently breaking.
     */
    suspend fun uploadBytes(
        path: String,
        bytes: ByteArray,
        contentType: String,
        kind: String = "",
        deviceId: String = "",
        commandRemoteId: String = ""
    ): Result<String> {
        if (!isConfigured) return notConfigured()
        if (currentUid() == null) {
            return Result.failure(
                IllegalStateException("Not signed in to Firebase. Pair this device with a parent first.")
            )
        }
        // Child uploads belong to the linked parent account, not to the
        // child's anonymous uid, so the parent can read them.
        val uid = currentOwnerUid() ?: return Result.failure(
            IllegalStateException("Not signed in to Firebase. Pair this device with a parent first.")
        )
        if (bytes.isEmpty()) {
            return Result.failure(IllegalStateException("Nothing to upload (empty file)."))
        }
        if (bytes.size > MAX_TRANSFER_BYTES) {
            val mb = bytes.size / (1024.0 * 1024.0)
            return Result.failure(
                IllegalStateException(
                    "File is %.1f MB. Without Firebase Storage (Blaze billing), ".format(mb) +
                        "Guardian transfers files through Firestore with an 8 MB limit, " +
                        "so this file was not sent. Videos/gallery files over 8 MB " +
                        "need to be shared another way."
                )
            )
        }
        // One automatic retry of the whole transfer (transient network /
        // Firestore hiccup). A failed attempt leaves only an incomplete
        // metadata doc (complete=false), which the parent Folder ignores.
        var lastError: Exception? = null
        repeat(2) {
            try {
                val db = FirebaseFirestore.getInstance()
                val doc = db.collection("file_transfers").document()
                val chunkCount = (bytes.size + CHUNK_RAW_BYTES - 1) / CHUNK_RAW_BYTES
                val name = path.substringAfterLast('/').ifBlank { "file" }
                val now = System.currentTimeMillis()
                val resolvedKind = kind.ifBlank { inferMediaKind(path, contentType) }
                val resolvedDeviceId = deviceId.ifBlank {
                    try {
                        context.getSharedPreferences("guardian_identity", Context.MODE_PRIVATE)
                            .getString("device_id", null) ?: ""
                    } catch (e: Exception) {
                        ""
                    }
                }
                // Metadata first: chunk security rules check the parent doc owner.
                // ownerUid is the PARENT uid (currentOwnerUid), never blank
                // and never a paired child's anonymous uid.
                doc.set(
                    mapOf(
                        "ownerUid" to uid,
                        "name" to name,
                        "path" to path,
                        "mime" to contentType,
                        "kind" to resolvedKind,
                        "deviceId" to resolvedDeviceId,
                        "commandId" to commandRemoteId,
                        "size" to bytes.size.toLong(),
                        "chunkCount" to chunkCount.toLong(),
                        "complete" to false,
                        "createdAt" to now,
                        "createdAtMillis" to now
                    )
                ).awaitTask()
                var index = 0
                var offset = 0
                while (offset < bytes.size) {
                    val end = minOf(offset + CHUNK_RAW_BYTES, bytes.size)
                    val chunk = bytes.copyOfRange(offset, end)
                    doc.collection("chunks").document("%05d".format(index)).set(
                        mapOf(
                            "index" to index.toLong(),
                            "data" to Base64.encodeToString(chunk, Base64.NO_WRAP)
                        )
                    ).awaitTask()
                    index++
                    offset = end
                }
                doc.set(mapOf("complete" to true), SetOptions.merge()).awaitTask()
                return Result.success("firestore://file_transfers/${doc.id}")
            } catch (e: Exception) {
                lastError = e
            }
        }
        return Result.failure(
            IllegalStateException("Upload failed after retry: ${lastError?.message ?: "unknown error"}")
        )
    }

    /** Media kind for Folder grouping, inferred from path/mime when unset. */
    private fun inferMediaKind(path: String, contentType: String): String = when {
        path.startsWith("screenshots/") -> "screenshot"
        path.startsWith("voice/") || contentType.startsWith("audio/") -> "voice"
        path.startsWith("gallery/") -> "gallery"
        contentType.startsWith("video/") -> "video"
        contentType.startsWith("image/") -> "photo"
        else -> "file"
    }

    /**
     * Live listener for the parent Folder: every file_transfers metadata doc
     * owned by the signed-in parent. Completion filtering is client-side so
     * no composite Firestore index is needed. Errors are surfaced (unlike
     * the best-effort listeners) so the Folder can show an error + retry.
     */
    fun listenFileTransfers(
        onDocs: (List<Pair<String, Map<String, Any?>>>) -> Unit,
        onError: (String) -> Unit
    ): ListenerRegistration? {
        if (!isConfigured) {
            onError("Firebase is not configured on this build.")
            return null
        }
        val uid = currentUid() ?: run {
            onError("Not signed in. Sign in with the parent account to see the Folder.")
            return null
        }
        return try {
            FirebaseFirestore.getInstance().collection("file_transfers")
                .whereEqualTo("ownerUid", uid)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        onError("Folder could not load: ${error.message ?: "Firestore error"}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    onDocs(snapshot.documents.map { it.id to (it.data ?: emptyMap()) })
                }
        } catch (e: Exception) {
            onError("Folder could not load: ${e.message ?: "unknown error"}")
            null
        }
    }

    /** Deletes a transfer's chunks + metadata doc (parent Folder delete). */
    suspend fun deleteFileTransfer(referenceOrFileId: String): Result<Unit> {
        if (!isConfigured) return notConfigured()
        val fileId = referenceOrFileId
            .removePrefix("firestore://file_transfers/")
            .substringBefore('/').substringBefore('?').trim()
        if (fileId.isBlank()) {
            return Result.failure(IllegalStateException("Missing file id."))
        }
        return try {
            val docRef = FirebaseFirestore.getInstance()
                .collection("file_transfers").document(fileId)
            val chunks = docRef.collection("chunks").get().awaitTask()
            for (chunk in chunks.documents) {
                chunk.reference.delete().awaitTask()
            }
            docRef.delete().awaitTask()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Delete failed: ${e.message}"))
        }
    }

    /**
     * Deletes locally cached transfer files by display name (the same
     * sanitised names [resolveToCacheFile] writes). Used when a device
     * disconnects so its Folder media is gone from this phone too, not
     * just from Firestore. Cache only — originals are never touched.
     */
    fun deleteCachedFileTransfers(fileNames: Collection<String>) {
        try {
            val dir = File(context.cacheDir, "file_transfers")
            fileNames.forEach { name ->
                val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                if (safeName.isNotBlank()) {
                    try { File(dir, safeName).delete() } catch (e: Exception) { }
                }
            }
        } catch (e: Exception) {
            // Best-effort cache cleanup.
        }
    }

    suspend fun uploadFile(
        path: String,
        file: File,
        contentType: String,
        kind: String = "",
        deviceId: String = "",
        commandRemoteId: String = ""
    ): Result<String> {
        if (!file.exists() || file.length() == 0L) {
            return Result.failure(IllegalStateException("Nothing to upload (file missing or empty)."))
        }
        if (file.length() > MAX_TRANSFER_BYTES) {
            val mb = file.length() / (1024.0 * 1024.0)
            return Result.failure(
                IllegalStateException(
                    "File is %.1f MB. Without Firebase Storage (Blaze billing), ".format(mb) +
                        "Guardian transfers files through Firestore with an 8 MB limit, " +
                        "so this file was not sent. Videos/gallery files over 8 MB " +
                        "need to be shared another way."
                )
            )
        }
        return try {
            uploadBytes(path, file.readBytes(), contentType, kind, deviceId, commandRemoteId)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Upload failed: ${e.message}"))
        }
    }

    fun isFirestoreReference(reference: String): Boolean =
        reference.startsWith("firestore://file_transfers/")

    /**
     * Resolves a "firestore://file_transfers/<id>" reference back to bytes by
     * fetching metadata + chunks and reassembling them in index order.
     */
    suspend fun resolveFileBytes(reference: String): Result<ByteArray> {
        if (!isConfigured) return notConfigured()
        if (!isFirestoreReference(reference)) {
            return Result.failure(IllegalStateException("Not a Firestore file reference: $reference"))
        }
        val fileId = reference.removePrefix("firestore://file_transfers/")
            .substringBefore('/').substringBefore('?')
        if (fileId.isBlank()) {
            return Result.failure(IllegalStateException("Missing file id in reference."))
        }
        return try {
            val db = FirebaseFirestore.getInstance()
            val docRef = db.collection("file_transfers").document(fileId)
            val meta = docRef.get().awaitTask()
            if (!meta.exists()) {
                return Result.failure(IllegalStateException("Transferred file not found (it may have been deleted)."))
            }
            val expectedChunks = (meta.getLong("chunkCount") ?: 0L).toInt()
            val expectedSize = meta.getLong("size") ?: 0L
            val snapshot = docRef.collection("chunks").get().awaitTask()
            val chunks = snapshot.documents
                .map { (it.getLong("index") ?: -1L).toInt() to (it.getString("data") ?: "") }
                .sortedBy { it.first }
            if (expectedChunks > 0 && chunks.size != expectedChunks) {
                return Result.failure(
                    IllegalStateException(
                        "File transfer is incomplete (${chunks.size}/$expectedChunks parts). " +
                            "Ask the other device to send it again."
                    )
                )
            }
            val out = java.io.ByteArrayOutputStream()
            for ((_, data) in chunks) {
                out.write(Base64.decode(data, Base64.DEFAULT))
            }
            val bytes = out.toByteArray()
            if (expectedSize > 0 && bytes.size.toLong() != expectedSize) {
                return Result.failure(
                    IllegalStateException("File transfer is corrupted (size mismatch). Ask the other device to send it again.")
                )
            }
            Result.success(bytes)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Download failed: ${e.message}"))
        }
    }

    /** Resolves a reference into a cache file (for playback/preview). */
    suspend fun resolveToCacheFile(reference: String, suggestedName: String): Result<File> {
        val bytes = resolveFileBytes(reference).getOrElse { return Result.failure(it) }
        return try {
            val dir = File(context.cacheDir, "file_transfers").apply { mkdirs() }
            val safeName = suggestedName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .ifBlank { "transfer.bin" }
            val file = File(dir, safeName)
            file.writeBytes(bytes)
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Could not save downloaded file: ${e.message}"))
        }
    }

    companion object {
        /** Raw bytes per chunk; base64 stays under ~667 KB per Firestore doc. */
        const val CHUNK_RAW_BYTES = 500_000
        /** Hard cap for Firestore file transfer (no Blaze/Storage needed). */
        const val MAX_TRANSFER_BYTES = 8 * 1024 * 1024
    }

    fun currentEmail(): String? =
        if (isConfigured) {
            try {
                FirebaseAuth.getInstance().currentUser?.email
            } catch (e: Exception) {
                null
            }
        } else {
            null
        }

    fun currentUid(): String? =
        if (isConfigured) {
            try {
                FirebaseAuth.getInstance().currentUser?.uid
            } catch (e: Exception) {
                null
            }
        } else {
            null
        }

    // ---- v1.4.0 owner identity ----
    // GuardianPreferences mirrors app_mode / paired_owner_uid into plain
    // SharedPreferences so every gateway instance (DI singleton, services,
    // call engine, sync worker) resolves the same owner synchronously.

    private fun identityValue(key: String): String? = try {
        context.getSharedPreferences("guardian_identity", Context.MODE_PRIVATE)
            .getString(key, null)?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        null
    }

    /** Linked parent uid on a paired child device, else null. */
    fun pairedOwnerUid(): String? =
        if (identityValue("app_mode") == "CHILD") identityValue("paired_owner_uid") else null

    /**
     * The parent account uid documents belong to: the linked parent on a
     * paired child device (auth itself is anonymous there), otherwise the
     * signed-in uid (parent phone, or a legacy child still signed in with
     * the parent account).
     */
    fun currentOwnerUid(): String? = pairedOwnerUid() ?: currentUid()

    /**
     * Normalises an outgoing ownerUid field. Once a child is linked, its
     * writes must carry the parent uid even when callers pass their own
     * (anonymous) uid or blank — otherwise the parent's ownerUid queries
     * never see them and Firestore rules reject them. Before linking
     * (e.g. a pairing request naming the parent) a non-blank ownerUid is
     * left exactly as the caller set it.
     */
    private fun withOwnerUid(data: Map<String, Any>): Map<String, Any> {
        if (!data.containsKey("ownerUid")) return data
        val existing = data["ownerUid"] as? String
        val paired = pairedOwnerUid()
        val resolved = when {
            paired != null -> paired
            !existing.isNullOrBlank() -> existing
            else -> currentUid() ?: ""
        }
        return if (resolved == existing) data else data + ("ownerUid" to resolved)
    }
}

suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
    addOnFailureListener { if (continuation.isActive) continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
