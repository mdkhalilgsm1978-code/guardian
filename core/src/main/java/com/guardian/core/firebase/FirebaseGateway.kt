package com.guardian.core.firebase

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Thin, guarded Firebase layer.
 *
 * Guardian ships without a google-services.json (that file belongs to the
 * project owner's Firebase project — see docs/FIREBASE_SETUP.md). Until it is
 * added, [isConfigured] is false, every call returns a failure Result with a
 * clear message, and the app works fully in local/offline mode. We never call
 * FirebaseAuth.getInstance() etc. when unconfigured.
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

    suspend fun pushMessage(conversationId: String, senderRole: String, senderName: String, body: String): Result<String> =
        pushDocument(
            "guardian_messages", null,
            mapOf(
                "conversationId" to conversationId,
                "senderRole" to senderRole,
                "senderName" to senderName,
                "body" to body,
                "sentAtMillis" to System.currentTimeMillis(),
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
                "createdAtMillis" to System.currentTimeMillis(),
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
