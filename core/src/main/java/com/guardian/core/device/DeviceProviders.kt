package com.guardian.core.device

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.StatFs
import android.util.Base64
import java.io.ByteArrayOutputStream
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Calendar
import kotlin.coroutines.resume

data class DeviceInfo(
    val model: String,
    val manufacturer: String,
    val androidVersion: String,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val storageTotalBytes: Long,
    val storageFreeBytes: Long,
    val networkType: String,
    val isOnline: Boolean
)

class DeviceInfoProvider(private val context: Context) {
    fun current(): DeviceInfo {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val stat = StatFs(Environment.getDataDirectory().path)
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val capabilities = connectivity?.activeNetwork?.let { connectivity.getNetworkCapabilities(it) }
        val networkType = when {
            capabilities == null -> "Offline"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
        return DeviceInfo(
            model = Build.MODEL ?: "Android device",
            manufacturer = Build.MANUFACTURER ?: "",
            androidVersion = Build.VERSION.RELEASE ?: "",
            batteryPercent = percent,
            isCharging = charging,
            storageTotalBytes = stat.totalBytes,
            storageFreeBytes = stat.availableBytes,
            networkType = networkType,
            isOnline = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        )
    }
}

data class AppUsageInfo(
    val packageName: String,
    val appLabel: String,
    val foregroundMillis: Long,
    val lastUsedMillis: Long,
    val dayStartMillis: Long
)

/**
 * Real usage data from UsageStatsManager. Requires the user to grant
 * "Usage access" in Android Settings — Guardian never bypasses this.
 */
class UsageStatsProvider(private val context: Context) {

    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun usageForDay(dayOffset: Int): List<AppUsageInfo> {
        if (!hasUsageAccess()) return emptyList()
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyList()
        val start = startOfDay(dayOffset)
        val end = start + 24 * 60 * 60 * 1000L
        val stats = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end) ?: return emptyList()
        val packageManager = context.packageManager
        return stats
            .filter { it.totalTimeInForeground > 0 }
            .groupBy { it.packageName }
            .map { (packageName, entries) ->
                AppUsageInfo(
                    packageName = packageName,
                    appLabel = labelFor(packageManager, packageName),
                    foregroundMillis = entries.sumOf { it.totalTimeInForeground },
                    lastUsedMillis = entries.maxOfOrNull { it.lastTimeUsed } ?: 0L,
                    dayStartMillis = start
                )
            }
            .sortedByDescending { it.foregroundMillis }
    }

    fun usageForLastDays(days: Int): List<AppUsageInfo> =
        (days - 1 downTo 0).flatMap { usageForDay(-it) }

    fun todayTotalMillis(): Long = usageForDay(0).sumOf { it.foregroundMillis }

    private fun labelFor(packageManager: PackageManager, packageName: String): String = try {
        val info = packageManager.getApplicationInfo(packageName, 0)
        packageManager.getApplicationLabel(info).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        packageName
    }

    companion object {
        fun startOfDay(dayOffset: Int): Long {
            val calendar = Calendar.getInstance()
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            calendar.add(Calendar.DAY_OF_YEAR, dayOffset)
            return calendar.timeInMillis
        }
    }
}

data class SharedLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val recordedAtMillis: Long
)

/**
 * Consent-based location via FusedLocationProviderClient. Only works when
 * the user granted location permission AND turned sharing on in Guardian.
 */
class LocationProvider(private val context: Context) {

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Battery-friendly variant for periodic history/geofence checks
     * (v1.4.2): a recent cached fix is reused instead of powering up
     * location hardware every cycle. Parent-requested location still
     * uses [currentLocation] for a fresh fix.
     */
    suspend fun recentOrCurrentLocation(maxAgeMillis: Long): SharedLocation? {
        if (!hasPermission()) return null
        val cached = lastKnown()
        if (cached != null &&
            System.currentTimeMillis() - cached.time <= maxAgeMillis
        ) {
            return SharedLocation(
                cached.latitude, cached.longitude, cached.accuracy,
                System.currentTimeMillis()
            )
        }
        return currentLocation()
    }

    suspend fun currentLocation(): SharedLocation? {
        if (!hasPermission()) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        val tokenSource = CancellationTokenSource()
        val location: Location? = suspendCancellableCoroutine { continuation ->
            try {
                client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, tokenSource.token)
                    .addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
                    .addOnFailureListener { if (continuation.isActive) continuation.resume(null) }
            } catch (e: SecurityException) {
                if (continuation.isActive) continuation.resume(null)
            }
            continuation.invokeOnCancellation { tokenSource.cancel() }
        }
        val resolved = location ?: lastKnown()
        return resolved?.let {
            SharedLocation(it.latitude, it.longitude, it.accuracy, System.currentTimeMillis())
        }
    }

    private suspend fun lastKnown(): Location? {
        if (!hasPermission()) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        return suspendCancellableCoroutine { continuation ->
            try {
                client.lastLocation
                    .addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
                    .addOnFailureListener { if (continuation.isActive) continuation.resume(null) }
            } catch (e: SecurityException) {
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }
}

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    /** Real launcher icon, 48px PNG base64 (~1-3 KB), "" if unavailable. */
    val iconBase64: String = ""
)

class InstalledAppsProvider(private val context: Context) {
    /** Launcher-visible apps only (uses the <queries> declaration, no broad package visibility). */
    fun launcherApps(): List<InstalledAppInfo> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = context.packageManager.queryIntentActivities(intent, 0)
        return resolved
            .map {
                InstalledAppInfo(
                    it.activityInfo.packageName,
                    it.loadLabel(context.packageManager).toString(),
                    runCatching {
                        val drawable = it.loadIcon(context.packageManager)
                        val bitmap = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bitmap)
                        drawable.setBounds(0, 0, 48, 48)
                        drawable.draw(canvas)
                        val out = ByteArrayOutputStream()
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    }.getOrDefault("")
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }
}
