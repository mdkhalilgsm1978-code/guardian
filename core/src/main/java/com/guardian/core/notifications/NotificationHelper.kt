package com.guardian.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import android.app.Notification
import com.guardian.core.R

/** Guardian's own notifications only. Never intercepts other apps' notifications. */
object NotificationHelper {
    const val CHANNEL_ALERTS = "guardian_alerts"
    const val CHANNEL_SYNC = "guardian_sync"
    const val CHANNEL_SHARING = "guardian_sharing"
    /** Minimal, silent channel for the background-connection foreground service. */
    const val CHANNEL_BACKGROUND = "guardian_background"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "Safety alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "SOS, battery, screen-time and safety alerts from Guardian"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_SYNC, "Sync status", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Device synchronization updates"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_SHARING, "Active sharing", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Shown while location or screen sharing is active"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_BACKGROUND, "Background connection", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Minimal silent notification while Guardian stays connected in the background"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
        )
    }

    fun showAlert(context: Context, title: String, body: String, notificationId: Int = (System.currentTimeMillis() % 100000).toInt()) {
        ensureChannels(context)
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context, notificationId, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_guardian)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .apply { if (pendingIntent != null) setContentIntent(pendingIntent) }
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS not granted; alert is still stored in Room.
        }
    }

    /**
     * Full-screen intent notification: wakes the screen and opens Guardian.
     * Approval requests are in-app only (inbox + badge) and must NOT use
     * this. Kept only for incoming calls / dial requests and auto-approved
     * capture/share that Android forces onto a visible consent screen.
     * On Android 14+ the user may need to allow full-screen notifications
     * for Guardian in Settings; otherwise it degrades to heads-up.
     */
    fun showFullScreenAlert(context: Context, title: String, body: String) {
        ensureChannels(context)
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return
        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
        val notificationId = (System.currentTimeMillis() % 100000).toInt() + 5000
        val pendingIntent = PendingIntent.getActivity(
            context, notificationId, launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_guardian)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS not granted.
        }
    }
}
