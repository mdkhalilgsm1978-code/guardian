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

    suspend fun setDarkMode(value: Boolean) = edit { it[Keys.DARK_MODE] = value }
    suspend fun setCloudSyncEnabled(value: Boolean) = edit { it[Keys.CLOUD_SYNC] = value }
    suspend fun setLocationSharingEnabled(value: Boolean) = edit { it[Keys.LOCATION_SHARING] = value }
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
    suspend fun setDeviceId(value: String) = edit { it[Keys.DEVICE_ID] = value }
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
    suspend fun setAppMode(value: String?) = edit {
        if (value == null) it.remove(Keys.APP_MODE) else it[Keys.APP_MODE] = value
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.guardianDataStore.edit(block)
    }
}
