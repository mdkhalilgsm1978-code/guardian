package com.guardian.core.firebase

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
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
     * Uploads bytes to Firebase Storage and returns the download URL.
     * Fails with a clear message when Storage is not enabled in the console.
     */
    suspend fun uploadBytes(path: String, bytes: ByteArray, contentType: String): Result<String> {
        if (!isConfigured) return notConfigured()
        val uid = currentUid() ?: return Result.failure(
            IllegalStateException("Not signed in to Firebase. Sign in with the parent account first.")
        )
        return try {
            val reference = FirebaseStorage.getInstance().reference.child("users/$uid/$path")
            val metadata = StorageMetadata.Builder().setContentType(contentType).build()
            reference.putBytes(bytes, metadata).awaitTask()
            val url = reference.downloadUrl.awaitTask()
            Result.success(url.toString())
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "Upload failed (${e.message}). If this keeps happening, enable " +
                        "Firebase Storage in the Firebase console (Build > Storage > Get started)."
                )
            )
        }
    }

    suspend fun uploadFile(path: String, file: File, contentType: String): Result<String> {
        if (!isConfigured) return notConfigured()
        val uid = currentUid() ?: return Result.failure(
            IllegalStateException("Not signed in to Firebase. Sign in with the parent account first.")
        )
        return try {
            val reference = FirebaseStorage.getInstance().reference.child("users/$uid/$path")
            val metadata = StorageMetadata.Builder().setContentType(contentType).build()
            reference.putFile(android.net.Uri.fromFile(file), metadata).awaitTask()
            val url = reference.downloadUrl.awaitTask()
            Result.success(url.toString())
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "Upload failed (${e.message}). If this keeps happening, enable " +
                        "Firebase Storage in the Firebase console (Build > Storage > Get started)."
                )
            )
        }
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
