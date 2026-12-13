package com.guardian.core.firebase

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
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
            result.user?.sendEmailVerification()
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
            reference.set(data).awaitTask()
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
                "ownerUid" to (currentUid() ?: "")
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
                "resultText" to "",
                "createdAtMillis" to System.currentTimeMillis(),
                "updatedAtMillis" to System.currentTimeMillis(),
                "ownerUid" to (currentUid() ?: "")
            )
        )

    suspend fun pushDeviceStatus(deviceId: String, data: Map<String, Any>): Result<String> =
        pushDocument("device_status", deviceId, data + ("ownerUid" to (currentUid() ?: "")))

    suspend fun pushAlert(type: String, title: String, body: String): Result<String> =
        pushDocument(
            "notifications", null,
            mapOf(
                "type" to type,
                "title" to title,
                "body" to body,
                "createdAtMillis" to System.currentTimeMillis(),
                "ownerUid" to (currentUid() ?: "")
            )
        )

    /** Merges fields into an existing document (creates it if missing). */
    suspend fun updateDocument(collection: String, documentId: String, data: Map<String, Any>): Result<Unit> {
        if (!isConfigured) return notConfigured()
        return try {
            FirebaseFirestore.getInstance().collection(collection).document(documentId)
                .set(data, SetOptions.merge()).awaitTask()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Live listener for all documents in [collection] owned by the signed-in
     * user. Both apps sign in with the SAME parent account, so ownerUid
     * matches on both sides. Returns null when not configured/signed out.
     */
    fun listenOwned(
        collection: String,
        onDocs: (List<Pair<String, Map<String, Any?>>>) -> Unit
    ): ListenerRegistration? {
        if (!isConfigured) return null
        val uid = currentUid() ?: return null
        return try {
            FirebaseFirestore.getInstance().collection(collection)
                .whereEqualTo("ownerUid", uid)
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
            reference.set(data).awaitTask()
            Result.success(reference.id)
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
    suspend fun uploadBytes(path: String, bytes: ByteArray, contentType: String): Result<String> {
        if (!isConfigured) return notConfigured()
        val uid = currentUid() ?: return Result.failure(
            IllegalStateException("Not signed in to Firebase. Sign in with the parent account first.")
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
        return try {
            val db = FirebaseFirestore.getInstance()
            val doc = db.collection("file_transfers").document()
            val chunkCount = (bytes.size + CHUNK_RAW_BYTES - 1) / CHUNK_RAW_BYTES
            val name = path.substringAfterLast('/').ifBlank { "file" }
            // Metadata first: chunk security rules check the parent doc owner.
            doc.set(
                mapOf(
                    "ownerUid" to uid,
                    "name" to name,
                    "path" to path,
                    "mime" to contentType,
                    "size" to bytes.size.toLong(),
                    "chunkCount" to chunkCount.toLong(),
                    "complete" to false,
                    "createdAtMillis" to System.currentTimeMillis()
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
            Result.success("firestore://file_transfers/${doc.id}")
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Upload failed: ${e.message}"))
        }
    }

    suspend fun uploadFile(path: String, file: File, contentType: String): Result<String> {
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
            uploadBytes(path, file.readBytes(), contentType)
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
}

suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
    addOnFailureListener { if (continuation.isActive) continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
