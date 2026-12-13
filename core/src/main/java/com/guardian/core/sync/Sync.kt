package com.guardian.core.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.guardian.core.data.GuardianDatabase
import com.guardian.core.data.GuardianPreferences
import com.guardian.core.data.GuardianRepository
import com.guardian.core.firebase.FirebaseGateway
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Drains the PendingSyncEvent queue. Events are only marked synced after a
 * confirmed Firestore write; when Firebase is not configured or cloud sync is
 * paused they stay queued (honest offline behaviour, never fake-synced).
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val preferences = GuardianPreferences(applicationContext)
        if (!preferences.cloudSyncEnabled.first()) return Result.success()
        val gateway = FirebaseGateway(applicationContext)
        if (!gateway.isConfigured) return Result.success()

        val dao = GuardianDatabase.get(applicationContext).pendingSyncDao()
        var allSynced = true
        for (event in dao.all()) {
            if (event.eventType == "CLOUD_DELETE") {
                // Silent best-effort cloud cleanup retry. Only docs the
                // signed-in parent owns are deleted; legacy docs with a
                // missing/foreign ownerUid are dropped quietly (rules
                // would deny them forever), never shown to the user.
                val collection = event.payload.substringBefore('|')
                val docId = event.payload.substringAfter('|', "")
                val uid = gateway.currentUid()
                val doc = if (docId.isBlank()) null
                    else gateway.getDocument(collection, docId).getOrNull()
                when {
                    docId.isBlank() || doc == null || uid == null ||
                        doc["ownerUid"] != uid -> dao.delete(event)
                    else -> {
                        val r = if (collection == "file_transfers") {
                            gateway.deleteFileTransfer(docId)
                        } else {
                            gateway.deleteDocument(collection, docId)
                        }
                        if (r.isSuccess || event.attempts >= 5) {
                            dao.delete(event)
                        } else {
                            allSynced = false
                            dao.recordAttempt(
                                event.id,
                                r.exceptionOrNull()?.message ?: "Delete failed"
                            )
                        }
                    }
                }
                continue
            }
            val result = gateway.pushDocument(
                "pending_sync_events", null,
                mapOf(
                    "eventType" to event.eventType,
                    "payload" to event.payload,
                    "createdAtMillis" to event.createdAtMillis,
                    "ownerUid" to (gateway.currentUid() ?: "")
                )
            )
            if (result.isSuccess) {
                dao.delete(event)
            } else {
                allSynced = false
                dao.recordAttempt(event.id, result.exceptionOrNull()?.message ?: "Sync failed")
            }
        }
        if (allSynced) preferences.setLastSyncMillis(System.currentTimeMillis())
        return if (allSynced) Result.success() else Result.retry()
    }
}

/**
 * Daily auto-delete of old location history / Folder files / alerts
 * (retention set by the parent, synced to the child; -1 = never).
 * No network constraint: local cleanup runs offline, cloud deletes
 * simply fail-count and retry on the next run. Messages never deleted.
 */
class CleanupWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val repository = GuardianRepository(
                GuardianDatabase.get(applicationContext),
                GuardianPreferences(applicationContext),
                FirebaseGateway(applicationContext)
            )
            repository.cleanupOldData(force = true)
            Result.success()
        } catch (e: Exception) {
            // Never crash-loop; the next daily run retries.
            Result.success()
        }
    }
}

object SyncScheduler {
    private const val PERIODIC_NAME = "guardian_periodic_sync"
    private const val CLEANUP_NAME = "guardian_daily_cleanup"
    private const val ONE_TIME_NAME = "guardian_sync_now"

    fun schedulePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, request
        )
        val cleanup = PeriodicWorkRequestBuilder<CleanupWorker>(1, TimeUnit.DAYS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            CLEANUP_NAME, ExistingPeriodicWorkPolicy.KEEP, cleanup
        )
    }

    fun syncNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            ONE_TIME_NAME, ExistingWorkPolicy.REPLACE, request
        )
    }
}
