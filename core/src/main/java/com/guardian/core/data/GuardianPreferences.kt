package com.guardian.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.guardianDataStore: DataStore<Preferences> by preferencesDataStore(name = "guardian_prefs")

/** All local settings. PIN is stored only as PBKDF2 hash + salt. */
class GuardianPreferences(private val context: Context) {

    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val CLOUD_SYNC = booleanPreferencesKey("cloud_sync_enabled")
        val LOCATION_SHARING = booleanPreferencesKey("location_sharing_enabled")
        val SESSION_EMAIL = stringPreferencesKey("session_email")
        val SESSION_NAME = stringPreferencesKey("session_name")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val BIOMETRIC = booleanPreferencesKey("biometric_enabled")
        val DAILY_LIMIT_MINUTES = intPreferencesKey("daily_limit_minutes")
        val BEDTIME = stringPreferencesKey("bedtime")
        val LANGUAGE = stringPreferencesKey("language")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val LAST_SYNC = longPreferencesKey("last_sync_millis")
        val LOCATION_RETENTION_DAYS = intPreferencesKey("location_retention_days")
        val PAIRED_PARENT_NAME = stringPreferencesKey("paired_parent_name")
        val DEVICE_ID = stringPreferencesKey("device_id")
        // Standing consent toggles (default OFF; set on the child device).
        val REMOTE_PAUSED = booleanPreferencesKey("remote_paused")
        val AUTO_SCREENSHOT = booleanPreferencesKey("auto_screenshot")
        val AUTO_PHOTO_VIDEO = booleanPreferencesKey("auto_photo_video")
        val GALLERY_SHARING = booleanPreferencesKey("gallery_sharing")
        val FLASHLIGHT_CONTROL = booleanPreferencesKey("flashlight_control")
        val OPEN_APP_CONTROL = booleanPreferencesKey("open_app_control")
        val SCREEN_SHARE_AUTO = booleanPreferencesKey("screen_share_auto")
        val CALL_AUTO_ANSWER = booleanPreferencesKey("call_auto_answer")
        val APP_MODE = stringPreferencesKey("app_mode") // PARENT or CHILD, null = not chosen
        val BACKGROUND_CONNECTION = booleanPreferencesKey("background_connection")
        val PARENT_PHONE = stringPreferencesKey("parent_phone")
        // v1.3.0
        val THEME_MODE = stringPreferencesKey("theme_mode") // system | light | dark
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val ACTIVE_DEVICE_ID = stringPreferencesKey("active_device_id")
        val KNOWN_APPS = stringPreferencesKey("known_apps") // comma-separated package names
        val LAST_BATTERY_ALERT_DAY = stringPreferencesKey("last_battery_alert_day") // yyyy-MM-dd
        val GEOFENCE_STATE = stringPreferencesKey("geofence_state") // e.g. inside/outside + place key
        val LOCATION_HISTORY_ENABLED = booleanPreferencesKey("location_history_enabled")
        val FILTER_VPN_ENABLED = booleanPreferencesKey("filter_vpn_enabled")
        // Parent Folder items deleted/hidden locally (comma-separated fileIds).
        val HIDDEN_FOLDER_IDS = stringPreferencesKey("hidden_folder_ids")
        // v1.4.1: duplicate/legacy/unlinked deviceIds hidden on this phone.
        val HIDDEN_DEVICE_IDS = stringPreferencesKey("hidden_device_ids")
        // Notification ids (remoteId) read/deleted on this phone: listeners
        // must never resurrect them as unread, even if cloud update failed.
        val READ_ALERT_IDS = stringPreferencesKey("read_alert_ids")
        val DELETED_ALERT_IDS = stringPreferencesKey("deleted_alert_ids")
        // Command history deleted/expired on this phone (remoteIds, plus
        // "local:<id>" for rows that never reached the cloud): the cloud
        // listener must never resurrect them.
        val DELETED_COMMAND_IDS = stringPreferencesKey("deleted_command_ids")
        // Terminal commands the parent has seen: "remoteId:seenAtMillis"
        // (or "local:<id>:seenAtMillis"). Seen in a previous app session
        // => hidden from history on the next launch.
        val SEEN_COMMANDS = stringPreferencesKey("seen_commands")
        val PREVIOUS_APP_MODE = stringPreferencesKey("previous_app_mode")
        // v1.4.0 pairing: child signs in anonymously and is linked to the
        // parent account; these identify that link on this device.
        val PAIRED_OWNER_UID = stringPreferencesKey("paired_owner_uid")
        val PAIRED_PARENT_EMAIL = stringPreferencesKey("paired_parent_email")
        val PENDING_PARENT_EMAIL = stringPreferencesKey("pending_parent_email")
        // Synced parent disconnect/PIN code, hash+salt+expiry only.
        val DISCONNECT_HASH = stringPreferencesKey("disconnect_code_hash")
        val DISCONNECT_SALT = stringPreferencesKey("disconnect_code_salt")
        val DISCONNECT_EXPIRY = longPreferencesKey("disconnect_code_expiry")
        // v1.4.0 Part D: parent app-lock PIN (separate from the vault PIN
        // above and from the child disconnect code). Hash + salt only.
        val PARENT_LOCK_HASH = stringPreferencesKey("parent_lock_pin_hash")
        val PARENT_LOCK_SALT = stringPreferencesKey("parent_lock_pin_salt")
        // Minutes in background before re-lock; -1 = never re-lock.
        val PARENT_LOCK_TIMEOUT = intPreferencesKey("parent_lock_timeout_minutes")
        val PARENT_LOCK_BIOMETRIC = booleanPreferencesKey("parent_lock_biometric")
        // Auto-delete retention: 7/30/90 days, -1 = never. Default 30.
        val DATA_RETENTION_DAYS = intPreferencesKey("data_retention_days")
        val LAST_CLEANUP = longPreferencesKey("last_cleanup_millis")
        val LAST_CLEANUP_REPORT = stringPreferencesKey("last_cleanup_report")
        // In-app update check cache (GitHub Releases, no token).
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check_millis")
        val LATEST_VERSION_TAG = stringPreferencesKey("latest_version_tag")
        val LATEST_APK_URL = stringPreferencesKey("latest_apk_url")
        val LATEST_RELEASE_URL = stringPreferencesKey("latest_release_url")
        val DISMISSED_UPDATE_TAG = stringPreferencesKey("dismissed_update_tag")
        // v1.4.2: user manually confirmed battery-optimization exemption
        // (Realme/Oppo hide the Android whitelist, so the system check
        // stays false even after "No restrictions" + autostart ON).
        val BATTERY_OPT_CONFIRMED = booleanPreferencesKey("battery_opt_confirmed")
        // Hash+time of last synced-apps publish, so the up-to-200-doc
        // app-list upload only repeats when the list actually changes.
        val SYNCED_APPS_HASH = stringPreferencesKey("synced_apps_hash")
        val SYNCED_APPS_AT = longPreferencesKey("synced_apps_at_millis")
        // Profile customization: small (256px JPEG) base64 photos only,
        // so they fit prefs + a single Firestore doc field safely.
        val PARENT_PROFILE_PHOTO = stringPreferencesKey("parent_profile_photo_base64")
        val CHILD_PROFILE_NAME = stringPreferencesKey("child_profile_name")
        val CHILD_PROFILE_PHOTO = stringPreferencesKey("child_profile_photo_base64")
        // Parent profile as received on the child phone (name reuses
        // PAIRED_PARENT_NAME above).
        val SYNCED_PARENT_PHOTO = stringPreferencesKey("synced_parent_photo_base64")
        // Child profiles as received on the parent phone, one per line:
        // deviceId|name|photoBase64 (base64 has no '|' or newline).
        val SYNCED_CHILD_PROFILES = stringPreferencesKey("synced_child_profiles")
    }

    val darkMode: Flow<Boolean> = context.guardianDataStore.data.map { it[Keys.DARK_MODE] ?: true }
    val cloudSyncEnabled: Flow<Boolean> = context.guardianDataStore.data.map { it[Keys.CLOUD_SYNC] ?: true }
    val locationSharingEnabled: Flow<Boolean> =
        context.guardianDataStore.data.map { it[Keys.LOCATION_SHARING] ?: false }
    val sessionEmail: Flow<String?> = context.guardianDataStore.data.map { it[Keys.SESSION_EMAIL] }
    val sessionName: Flow<String?> = context.guardianDataStore.data.map { it[Keys.SESSION_NAME] }
    val pinHash: Flow<String?> = context.guardianDataStore.data.map { it[Keys.PIN_HASH] }
    val pinSalt: Flow<String?> = context.guardianDataStore.data.map { it[Keys.PIN_SALT] }
    val biometricEnabled: Flow<Boolean> = context.guardianDataStore.data.map { it[Keys.BIOMETRIC] ?: false }
    val dailyLimitMinutes: Flow<Int> = context.guardianDataStore.data.map { it[Keys.DAILY_LIMIT_MINUTES] ?: 180 }
    val bedtime: Flow<String> = context.guardianDataStore.data.map { it[Keys.BEDTIME] ?: "21:30" }
    val language: Flow<String> = context.guardianDataStore.data.map { it[Keys.LANGUAGE] ?: "en" }
    val notificationsEnabled: Flow<Boolean> =
        context.guardianDataStore.data.map { it[Keys.NOTIFICATIONS] ?: true }
    val lastSyncMillis: Flow<Long> = context.guardianDataStore.data.map { it[Keys.LAST_SYNC] ?: 0L }
    val locationRetentionDays: Flow<Int> =
        context.guardianDataStore.data.map { it[Keys.LOCATION_RETENTION_DAYS] ?: 30 }
    val pairedParentName: Flow<String?> = context.guardianDataStore.data.map { it[Keys.PAIRED_PARENT_NAME] }
    val deviceId: Flow<String?> = context.guardianDataStore.data.map { it[Keys.DEVICE_ID] }
    val remotePaused: Flow<Boolean> = context.guardianDataStore.data.map { it[Keys.REMOTE_PAUSED] ?: false }
    val autoScreenshot: Flow<Boolean> = context.guardianDataStore.data.map { it[Keys.AUTO_SCREENSHOT] ?: false }
    val autoPhotoVideo: Flow<Boolean> = context.guardianDataStore.data.map { it[Keys.AUTO_PHOTO_VIDEO] ?: false }
    val gallerySharing: Flow<Boolean> = context.guardianDataStore.data.map { it[Keys.GALLERY_SHARING] ?: false }
    val flashlightControl: Flow<Boolean> = context.guardianDataStore.data.map { it[Keys.FLASHLIGHT_CONTROL] ?: false }
    val openAppControl: Flow<Boolean> = context.guardianDataStore.data.map { it[Keys.OPEN_APP_CONTROL] ?: false }
    val screenShareAuto: Flow<Boolean> = context.guardianDataStore.data.map { it[Keys.SCREEN_SHARE_AUTO] ?: false }
    val callAutoAnswer: Flow<Boolean> = context.guardianDataStore.data.map { it[Keys.CALL_AUTO_ANSWER] ?: false }
    val appMode: Flow<String?> = context.guardianDataStore.data.map { it[Keys.APP_MODE] }
    /** Foreground-service background connection (default ON, minimal notification). */
    val backgroundConnection: Flow<Boolean> =
        context.guardianDataStore.data.map { it[Keys.BACKGROUND_CONNECTION] ?: true }
    /** Parent's own phone number, for the one-tap "Call me" dial request. */
    val parentPhone: Flow<String?> = context.guardianDataStore.data.map { it[Keys.PARENT_PHONE] }

    /**
     * Theme choice: "system" (default), "light" or "dark". Existing installs
     * that only ever set the legacy [darkMode] toggle keep that choice until
     * a theme mode is picked explicitly.
     */
    val themeMode: Flow<String> = context.guardianDataStore.data.map { prefs ->
        prefs[Keys.THEME_MODE]?.takeIf { it == "light" || it == "dark" || it == "system" }
            ?: prefs[Keys.DARK_MODE]?.let { if (it) "dark" else "light" }
            ?: "system"
    }
    val soundEnabled: Flow<Boolean> = context.guardianDataStore.data.map { it[Keys.SOUND_ENABLED] ?: true }
    val vibrationEnabled: Flow<Boolean> =
        context.guardianDataStore.data.map { it[Keys.VIBRATION_ENABLED] ?: true }
    /** Device currently selected in the parent UI (null = none/auto). */
    val activeDeviceId: Flow<String?> = context.guardianDataStore.data.map { it[Keys.ACTIVE_DEVICE_ID] }
    /** Package names already seen on the child device (new-app detection). */
    val knownApps: Flow<Set<String>> = context.guardianDataStore.data.map { prefs ->
        prefs[Keys.KNOWN_APPS]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()
            ?: emptySet()
    }
    /** Last day (yyyy-MM-dd) a low-battery alert was sent, to avoid repeats. */
    val lastBatteryAlertDay: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.LAST_BATTERY_ALERT_DAY] }
    /** Last known geofence state, e.g. "inside:home" / "outside:home". */
    val geofenceState: Flow<String?> = context.guardianDataStore.data.map { it[Keys.GEOFENCE_STATE] }
    val locationHistoryEnabled: Flow<Boolean> =
        context.guardianDataStore.data.map { it[Keys.LOCATION_HISTORY_ENABLED] ?: true }
    /** Web-filter VPN toggle (child-side, visible; default OFF). */
    val filterVpnEnabled: Flow<Boolean> =
        context.guardianDataStore.data.map { it[Keys.FILTER_VPN_ENABLED] ?: false }
    /** Folder fileIds the parent deleted/hid on this device. */
    val hiddenFolderIds: Flow<Set<String>> = context.guardianDataStore.data.map { prefs ->
        prefs[Keys.HIDDEN_FOLDER_IDS]?.split(',')?.map { it.trim() }
            ?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
    }
    /** Device ids hidden on this phone (duplicates/unlinked); persists. */
    val hiddenDeviceIds: Flow<Set<String>> = context.guardianDataStore.data.map { prefs ->
        prefs[Keys.HIDDEN_DEVICE_IDS]?.split(',')?.map { it.trim() }
            ?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
    }
    val readAlertIds: Flow<Set<String>> = context.guardianDataStore.data.map { prefs ->
        prefs[Keys.READ_ALERT_IDS]?.split(',')?.map { it.trim() }
            ?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
    }
    val deletedAlertIds: Flow<Set<String>> = context.guardianDataStore.data.map { prefs ->
        prefs[Keys.DELETED_ALERT_IDS]?.split(',')?.map { it.trim() }
            ?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
    }
    val deletedCommandIds: Flow<Set<String>> = context.guardianDataStore.data.map { prefs ->
        prefs[Keys.DELETED_COMMAND_IDS]?.split(',')?.map { it.trim() }
            ?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
    }
    /** command key -> when the parent first saw its result. */
    val seenCommands: Flow<Map<String, Long>> = context.guardianDataStore.data.map { prefs ->
        prefs[Keys.SEEN_COMMANDS]?.split(',')?.mapNotNull { entry ->
            val cut = entry.lastIndexOf(':')
            if (cut <= 0) null
            else entry.substring(0, cut).trim().takeIf { it.isNotEmpty() }
                ?.let { key -> entry.substring(cut + 1).toLongOrNull()?.let { key to it } }
        }?.toMap() ?: emptyMap()
    }
    val previousAppMode: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.PREVIOUS_APP_MODE] }
    /** Parent account uid this child device is linked to (null = not linked). */
    val pairedOwnerUid: Flow<String?> = context.guardianDataStore.data.map { it[Keys.PAIRED_OWNER_UID] }
    val pairedParentEmail: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.PAIRED_PARENT_EMAIL] }
    val pendingParentEmail: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.PENDING_PARENT_EMAIL] }
    val disconnectCodeHash: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.DISCONNECT_HASH] }
    val disconnectCodeSalt: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.DISCONNECT_SALT] }
    val disconnectCodeExpiry: Flow<Long> =
        context.guardianDataStore.data.map { it[Keys.DISCONNECT_EXPIRY] ?: 0L }
    /** Parent app-lock PIN hash/salt (null = no lock PIN set). */
    val parentLockPinHash: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.PARENT_LOCK_HASH] }
    val parentLockPinSalt: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.PARENT_LOCK_SALT] }
    /** Re-lock after this many minutes in background; -1 = never. */
    val parentLockTimeoutMinutes: Flow<Int> =
        context.guardianDataStore.data.map { it[Keys.PARENT_LOCK_TIMEOUT] ?: 2 }
    val parentLockBiometric: Flow<Boolean> =
        context.guardianDataStore.data.map { it[Keys.PARENT_LOCK_BIOMETRIC] ?: true }
    /** Auto-delete old location/Folder/alerts after N days; -1 = never. */
    val dataRetentionDays: Flow<Int> =
        context.guardianDataStore.data.map { it[Keys.DATA_RETENTION_DAYS] ?: 30 }
    val lastCleanupMillis: Flow<Long> =
        context.guardianDataStore.data.map { it[Keys.LAST_CLEANUP] ?: 0L }
    val lastCleanupReport: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.LAST_CLEANUP_REPORT] }
    val lastUpdateCheckMillis: Flow<Long> =
        context.guardianDataStore.data.map { it[Keys.LAST_UPDATE_CHECK] ?: 0L }
    val latestVersionTag: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.LATEST_VERSION_TAG] }
    val latestApkUrl: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.LATEST_APK_URL] }
    val latestReleaseUrl: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.LATEST_RELEASE_URL] }
    val dismissedUpdateTag: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.DISMISSED_UPDATE_TAG] }
    val batteryOptConfirmed: Flow<Boolean> =
        context.guardianDataStore.data.map { it[Keys.BATTERY_OPT_CONFIRMED] ?: false }
    val syncedAppsHash: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.SYNCED_APPS_HASH] }
    val syncedAppsAtMillis: Flow<Long> =
        context.guardianDataStore.data.map { it[Keys.SYNCED_APPS_AT] ?: 0L }
    val parentProfilePhoto: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.PARENT_PROFILE_PHOTO] }
    val childProfileName: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.CHILD_PROFILE_NAME] }
    val childProfilePhoto: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.CHILD_PROFILE_PHOTO] }
    val syncedParentPhoto: Flow<String?> =
        context.guardianDataStore.data.map { it[Keys.SYNCED_PARENT_PHOTO] }
    /** deviceId -> (child display name, photo base64) synced to parent. */
    val syncedChildProfiles: Flow<Map<String, Pair<String, String>>> =
        context.guardianDataStore.data.map { prefs ->
            prefs[Keys.SYNCED_CHILD_PROFILES]?.lines()?.mapNotNull { line ->
                val parts = line.split("|", limit = 3)
                if (parts.size < 2 || parts[0].isBlank()) null
                else parts[0] to (parts[1] to (parts.getOrNull(2) ?: ""))
            }?.toMap() ?: emptyMap()
        }

    suspend fun setDarkMode(value: Boolean) = edit {
        it[Keys.DARK_MODE] = value
        it[Keys.THEME_MODE] = if (value) "dark" else "light"
    }

    /** [value]: "system", "light" or "dark" (anything else becomes "system"). */
    suspend fun setThemeMode(value: String) = edit {
        val mode = value.lowercase().takeIf { it == "light" || it == "dark" } ?: "system"
        it[Keys.THEME_MODE] = mode
        // Keep the legacy boolean in step for explicit light/dark choices.
        if (mode == "dark") it[Keys.DARK_MODE] = true
        if (mode == "light") it[Keys.DARK_MODE] = false
    }
    suspend fun setSoundEnabled(value: Boolean) = edit { it[Keys.SOUND_ENABLED] = value }
    suspend fun setVibrationEnabled(value: Boolean) = edit { it[Keys.VIBRATION_ENABLED] = value }
    suspend fun setActiveDeviceId(value: String?) = edit {
        if (value.isNullOrBlank()) it.remove(Keys.ACTIVE_DEVICE_ID) else it[Keys.ACTIVE_DEVICE_ID] = value
    }
    suspend fun setKnownApps(value: Set<String>) = edit {
        it[Keys.KNOWN_APPS] = value.map { pkg -> pkg.trim() }.filter { pkg -> pkg.isNotEmpty() }
            .distinct().joinToString(",")
    }
    suspend fun setLastBatteryAlertDay(value: String?) = edit {
        if (value.isNullOrBlank()) it.remove(Keys.LAST_BATTERY_ALERT_DAY)
        else it[Keys.LAST_BATTERY_ALERT_DAY] = value
    }
    suspend fun setGeofenceState(value: String?) = edit {
        if (value.isNullOrBlank()) it.remove(Keys.GEOFENCE_STATE) else it[Keys.GEOFENCE_STATE] = value
    }
    suspend fun setLocationHistoryEnabled(value: Boolean) =
        edit { it[Keys.LOCATION_HISTORY_ENABLED] = value }
    suspend fun setFilterVpnEnabled(value: Boolean) = edit { it[Keys.FILTER_VPN_ENABLED] = value }
    suspend fun setBatteryOptConfirmed(value: Boolean) =
        edit { it[Keys.BATTERY_OPT_CONFIRMED] = value }
    suspend fun setSyncedAppsMark(hash: String, atMillis: Long) = edit {
        it[Keys.SYNCED_APPS_HASH] = hash
        it[Keys.SYNCED_APPS_AT] = atMillis
    }
    suspend fun setCloudSyncEnabled(value: Boolean) = edit { it[Keys.CLOUD_SYNC] = value }
    suspend fun setLocationSharingEnabled(value: Boolean) = edit { it[Keys.LOCATION_SHARING] = value }
    suspend fun setParentProfilePhoto(value: String?) = edit {
        if (value.isNullOrBlank()) it.remove(Keys.PARENT_PROFILE_PHOTO)
        else it[Keys.PARENT_PROFILE_PHOTO] = value
    }
    suspend fun setChildProfile(name: String?, photoBase64: String?) = edit {
        if (name.isNullOrBlank()) it.remove(Keys.CHILD_PROFILE_NAME)
        else it[Keys.CHILD_PROFILE_NAME] = name
        if (photoBase64.isNullOrBlank()) it.remove(Keys.CHILD_PROFILE_PHOTO)
        else it[Keys.CHILD_PROFILE_PHOTO] = photoBase64
    }
    suspend fun setSyncedParentPhoto(value: String?) = edit {
        if (value.isNullOrBlank()) it.remove(Keys.SYNCED_PARENT_PHOTO)
        else it[Keys.SYNCED_PARENT_PHOTO] = value
    }
    suspend fun setSyncedChildProfile(
        deviceId: String, name: String, photoBase64: String
    ) = edit { prefs ->
        if (deviceId.isBlank()) return@edit
        val current = prefs[Keys.SYNCED_CHILD_PROFILES]?.lines()
            ?.filter { it.isNotBlank() && !it.startsWith("$deviceId|") }
            ?: emptyList()
        val safeName = name.replace("|", " ").replace("\n", " ").trim()
        prefs[Keys.SYNCED_CHILD_PROFILES] =
            (current + "$deviceId|$safeName|$photoBase64").joinToString("\n")
    }
    suspend fun setSession(email: String?, name: String?) = edit {
        if (email == null) it.remove(Keys.SESSION_EMAIL) else it[Keys.SESSION_EMAIL] = email
        if (name == null) it.remove(Keys.SESSION_NAME) else it[Keys.SESSION_NAME] = name
    }
    suspend fun setPin(hash: String, salt: String) = edit {
        it[Keys.PIN_HASH] = hash
        it[Keys.PIN_SALT] = salt
    }
    suspend fun setBiometricEnabled(value: Boolean) = edit { it[Keys.BIOMETRIC] = value }
    suspend fun setDailyLimitMinutes(value: Int) = edit { it[Keys.DAILY_LIMIT_MINUTES] = value }
    suspend fun setBedtime(value: String) = edit { it[Keys.BEDTIME] = value }
    suspend fun setLanguage(value: String) = edit { it[Keys.LANGUAGE] = value }
    suspend fun setNotificationsEnabled(value: Boolean) = edit { it[Keys.NOTIFICATIONS] = value }
    suspend fun setLastSyncMillis(value: Long) = edit { it[Keys.LAST_SYNC] = value }
    suspend fun setLocationRetentionDays(value: Int) = edit { it[Keys.LOCATION_RETENTION_DAYS] = value }
    suspend fun setPairedParentName(value: String?) = edit {
        if (value == null) it.remove(Keys.PAIRED_PARENT_NAME) else it[Keys.PAIRED_PARENT_NAME] = value
    }
    suspend fun setDeviceId(value: String) {
        mirrorIdentity("device_id", value)
        edit { it[Keys.DEVICE_ID] = value }
    }
    suspend fun setRemotePaused(value: Boolean) = edit { it[Keys.REMOTE_PAUSED] = value }
    suspend fun setAutoScreenshot(value: Boolean) = edit { it[Keys.AUTO_SCREENSHOT] = value }
    suspend fun setAutoPhotoVideo(value: Boolean) = edit { it[Keys.AUTO_PHOTO_VIDEO] = value }
    suspend fun setGallerySharing(value: Boolean) = edit { it[Keys.GALLERY_SHARING] = value }
    suspend fun setFlashlightControl(value: Boolean) = edit { it[Keys.FLASHLIGHT_CONTROL] = value }
    suspend fun setOpenAppControl(value: Boolean) = edit { it[Keys.OPEN_APP_CONTROL] = value }
    suspend fun setScreenShareAuto(value: Boolean) = edit { it[Keys.SCREEN_SHARE_AUTO] = value }
    suspend fun setCallAutoAnswer(value: Boolean) = edit { it[Keys.CALL_AUTO_ANSWER] = value }
    suspend fun setBackgroundConnection(value: Boolean) = edit { it[Keys.BACKGROUND_CONNECTION] = value }
    suspend fun setParentPhone(value: String?) = edit {
        if (value.isNullOrBlank()) it.remove(Keys.PARENT_PHONE) else it[Keys.PARENT_PHONE] = value
    }
    suspend fun setAppMode(value: String?) {
        mirrorIdentity("app_mode", value)
        edit { prefs ->
            val current = prefs[Keys.APP_MODE]
            // Remember where we came from so the chooser always has a Back.
            if (value == null && !current.isNullOrBlank()) {
                prefs[Keys.PREVIOUS_APP_MODE] = current
            }
            if (value == null) prefs.remove(Keys.APP_MODE) else prefs[Keys.APP_MODE] = value
        }
    }

    suspend fun setPairedOwner(ownerUid: String?, parentEmail: String?) {
        mirrorIdentity("paired_owner_uid", ownerUid)
        mirrorIdentity("paired_parent_email", parentEmail)
        edit {
            if (ownerUid.isNullOrBlank()) it.remove(Keys.PAIRED_OWNER_UID)
            else it[Keys.PAIRED_OWNER_UID] = ownerUid
            if (parentEmail.isNullOrBlank()) it.remove(Keys.PAIRED_PARENT_EMAIL)
            else it[Keys.PAIRED_PARENT_EMAIL] = parentEmail
            it.remove(Keys.PENDING_PARENT_EMAIL)
        }
    }

    suspend fun setPendingParentEmail(value: String?) = edit {
        if (value.isNullOrBlank()) it.remove(Keys.PENDING_PARENT_EMAIL)
        else it[Keys.PENDING_PARENT_EMAIL] = value
    }

    suspend fun setDisconnectCode(hash: String?, salt: String?, expiryMillis: Long) = edit {
        if (hash.isNullOrBlank()) it.remove(Keys.DISCONNECT_HASH) else it[Keys.DISCONNECT_HASH] = hash
        if (salt.isNullOrBlank()) it.remove(Keys.DISCONNECT_SALT) else it[Keys.DISCONNECT_SALT] = salt
        it[Keys.DISCONNECT_EXPIRY] = expiryMillis
    }

    suspend fun setParentLockPin(hash: String?, salt: String?) = edit {
        if (hash.isNullOrBlank()) it.remove(Keys.PARENT_LOCK_HASH)
        else it[Keys.PARENT_LOCK_HASH] = hash
        if (salt.isNullOrBlank()) it.remove(Keys.PARENT_LOCK_SALT)
        else it[Keys.PARENT_LOCK_SALT] = salt
    }
    suspend fun setParentLockTimeoutMinutes(value: Int) =
        edit { it[Keys.PARENT_LOCK_TIMEOUT] = value }
    suspend fun setParentLockBiometric(value: Boolean) =
        edit { it[Keys.PARENT_LOCK_BIOMETRIC] = value }
    suspend fun setDataRetentionDays(value: Int) =
        edit { it[Keys.DATA_RETENTION_DAYS] = value }
    suspend fun setLastCleanup(millis: Long, report: String) = edit {
        it[Keys.LAST_CLEANUP] = millis
        it[Keys.LAST_CLEANUP_REPORT] = report
    }
    suspend fun setUpdateCheckCache(
        checkedMillis: Long, tag: String?, apkUrl: String?, releaseUrl: String?
    ) = edit {
        it[Keys.LAST_UPDATE_CHECK] = checkedMillis
        if (tag.isNullOrBlank()) it.remove(Keys.LATEST_VERSION_TAG)
        else it[Keys.LATEST_VERSION_TAG] = tag
        if (apkUrl.isNullOrBlank()) it.remove(Keys.LATEST_APK_URL)
        else it[Keys.LATEST_APK_URL] = apkUrl
        if (releaseUrl.isNullOrBlank()) it.remove(Keys.LATEST_RELEASE_URL)
        else it[Keys.LATEST_RELEASE_URL] = releaseUrl
    }
    suspend fun setDismissedUpdateTag(value: String?) = edit {
        if (value.isNullOrBlank()) it.remove(Keys.DISMISSED_UPDATE_TAG)
        else it[Keys.DISMISSED_UPDATE_TAG] = value
    }

    suspend fun addHiddenDeviceIds(ids: Set<String>) = edit { prefs ->
        val current = prefs[Keys.HIDDEN_DEVICE_IDS]?.split(',')
            ?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
        prefs[Keys.HIDDEN_DEVICE_IDS] = (current + ids.map { it.trim() }
            .filter { it.isNotEmpty() }).distinct().joinToString(",")
    }
    /**
     * v1.5.0: a device that pairs (again) must become visible again.
     * Without this, a phone that was unlinked/removed (or auto-hidden
     * as a legacy duplicate) stayed in the hidden set forever: the
     * child showed Connected after re-pairing but the parent device
     * list and both cloud listeners skipped its deviceId permanently.
     */
    suspend fun removeHiddenDeviceIds(ids: Set<String>) = edit { prefs ->
        val current = prefs[Keys.HIDDEN_DEVICE_IDS]?.split(',')
            ?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
        prefs[Keys.HIDDEN_DEVICE_IDS] = (current - ids.map { it.trim() }
            .filter { it.isNotEmpty() }.toSet()).joinToString(",")
    }
    suspend fun addReadAlertIds(ids: Collection<String>) = edit { prefs ->
        val current = prefs[Keys.READ_ALERT_IDS]?.split(',')
            ?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
        prefs[Keys.READ_ALERT_IDS] = (current + ids.map { it.trim() }
            .filter { it.isNotEmpty() }).distinct().takeLast(500).joinToString(",")
    }
    suspend fun addDeletedAlertIds(ids: Collection<String>) = edit { prefs ->
        val current = prefs[Keys.DELETED_ALERT_IDS]?.split(',')
            ?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
        prefs[Keys.DELETED_ALERT_IDS] = (current + ids.map { it.trim() }
            .filter { it.isNotEmpty() }).distinct().takeLast(500).joinToString(",")
    }
    suspend fun addDeletedCommandIds(ids: Collection<String>) = edit { prefs ->
        val current = prefs[Keys.DELETED_COMMAND_IDS]?.split(',')
            ?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
        prefs[Keys.DELETED_COMMAND_IDS] = (current + ids.map { it.trim() }
            .filter { it.isNotEmpty() }).distinct().takeLast(1000).joinToString(",")
    }
    /** Records first-seen time per command key; existing entries keep theirs. */
    suspend fun addSeenCommands(ids: Collection<String>, seenAtMillis: Long) = edit { prefs ->
        val current = prefs[Keys.SEEN_COMMANDS]?.split(',')?.mapNotNull { entry ->
            val cut = entry.lastIndexOf(':')
            if (cut <= 0) null
            else entry.substring(0, cut).trim().takeIf { it.isNotEmpty() }
                ?.let { key -> entry.substring(cut + 1).toLongOrNull()?.let { key to it } }
        }?.toMap()?.toMutableMap() ?: mutableMapOf()
        ids.map { it.trim() }.filter { it.isNotEmpty() }
            .forEach { key -> if (key !in current) current[key] = seenAtMillis }
        prefs[Keys.SEEN_COMMANDS] = current.entries.toList().takeLast(1000)
            .joinToString(",") { "${it.key}:${it.value}" }
    }
    suspend fun setHiddenFolderIds(value: Set<String>) = edit {
        it[Keys.HIDDEN_FOLDER_IDS] = value.map { id -> id.trim() }
            .filter { id -> id.isNotEmpty() }.distinct().joinToString(",")
    }
    /** Merges ids into the hidden Folder set (disconnect media purge). */
    suspend fun addHiddenFolderIds(ids: Collection<String>) = edit { prefs ->
        val current = prefs[Keys.HIDDEN_FOLDER_IDS]?.split(',')
            ?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
        prefs[Keys.HIDDEN_FOLDER_IDS] = (current + ids.map { it.trim() }
            .filter { it.isNotEmpty() }).distinct().takeLast(1000).joinToString(",")
    }

    /**
     * Synchronous mirror of the few identity fields FirebaseGateway needs
     * before any coroutine can read DataStore. Gateway instances are also
     * created directly by services, so this keeps every instance agreeing
     * on which parent account (ownerUid) child writes belong to.
     */
    private fun mirrorIdentity(key: String, value: String?) {
        try {
            val prefs = context.getSharedPreferences(IDENTITY_PREFS, Context.MODE_PRIVATE)
            if (value.isNullOrBlank()) prefs.edit().remove(key).apply()
            else prefs.edit().putString(key, value).apply()
        } catch (e: Exception) {
            // DataStore remains the source of truth.
        }
    }

    companion object {
        const val IDENTITY_PREFS = "guardian_identity"
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.guardianDataStore.edit(block)
    }
}
