package com.guardian.core.logic

import java.util.concurrent.TimeUnit

/** Pure screen-time math. No Android dependencies; unit-tested. */
object ScreenTimeCalculator {
    data class UsageEntry(val packageName: String, val foregroundMillis: Long, val dayStartMillis: Long)

    fun totalMillis(entries: List<UsageEntry>): Long = entries.sumOf { it.foregroundMillis.coerceAtLeast(0) }

    fun totalMinutes(entries: List<UsageEntry>): Long = TimeUnit.MILLISECONDS.toMinutes(totalMillis(entries))

    /** Minutes per day, keyed by day-start epoch millis, oldest first. */
    fun dailyMinutes(entries: List<UsageEntry>): Map<Long, Long> =
        entries.groupBy { it.dayStartMillis }
            .mapValues { (_, dayEntries) -> totalMinutes(dayEntries) }
            .toSortedMap()

    fun perAppMinutes(entries: List<UsageEntry>): Map<String, Long> =
        entries.groupBy { it.packageName }
            .mapValues { (_, appEntries) -> totalMinutes(appEntries) }
            .entries.sortedByDescending { it.value }
            .associate { it.key to it.value }

    fun isOverLimit(usedMinutes: Long, limitMinutes: Long): Boolean =
        limitMinutes > 0 && usedMinutes >= limitMinutes

    fun remainingMinutes(usedMinutes: Long, limitMinutes: Long): Long =
        if (limitMinutes <= 0) Long.MAX_VALUE else (limitMinutes - usedMinutes).coerceAtLeast(0)

    fun percentOfLimit(usedMinutes: Long, limitMinutes: Long): Float =
        if (limitMinutes <= 0) 0f else (usedMinutes.toFloat() / limitMinutes.toFloat()).coerceIn(0f, 1f)
}

/**
 * Role-based access rules, mirrored by backend/firebase/firestore.rules.
 * A parent may only touch a device that is paired to them and not revoked;
 * a child device may only be read by its paired parent.
 */
object AccessControl {
    enum class Role { PARENT, CHILD }

    data class DeviceAccess(
        val deviceId: String,
        val ownerParentId: String,
        val paired: Boolean,
        val revoked: Boolean
    )

    fun canParentAccess(parentId: String, device: DeviceAccess): Boolean =
        parentId.isNotBlank() && device.paired && !device.revoked && device.ownerParentId == parentId

    fun canChildReport(deviceId: String, device: DeviceAccess): Boolean =
        deviceId.isNotBlank() && device.deviceId == deviceId && device.paired && !device.revoked

    fun canSendCommand(parentId: String, device: DeviceAccess): Boolean = canParentAccess(parentId, device)
}

/** Human-friendly formatting helpers. Pure JVM; unit-tested. */
object Format {
    fun durationMinutes(totalMinutes: Long): String {
        if (totalMinutes < 60) return "${totalMinutes}m"
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return if (minutes == 0L) "${hours}h" else "${hours}h ${minutes}m"
    }

    fun durationMillis(millis: Long): String = durationMinutes(TimeUnit.MILLISECONDS.toMinutes(millis))

    fun bytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(java.util.Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(java.util.Locale.US, "%.1f MB", mb)
        return String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
    }

    fun relativeTime(timestampMillis: Long, nowMillis: Long): String {
        if (timestampMillis <= 0) return "never"
        val diffSeconds = ((nowMillis - timestampMillis) / 1000).coerceAtLeast(0)
        return when {
            diffSeconds < 60 -> "just now"
            diffSeconds < 3600 -> "${diffSeconds / 60}m ago"
            diffSeconds < 86_400 -> "${diffSeconds / 3600}h ago"
            else -> "${diffSeconds / 86_400}d ago"
        }
    }

    fun clockTime(hour: Int, minute: Int): String = String.format(java.util.Locale.US, "%02d:%02d", hour, minute)
}
