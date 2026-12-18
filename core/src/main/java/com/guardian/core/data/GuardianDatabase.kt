package com.guardian.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserAccount::class,
        PairedDevice::class,
        LocationRecord::class,
        AppUsageRecord::class,
        GuardianMessage::class,
        SafetyAlert::class,
        RemoteCommand::class,
        SharedFile::class,
        SafetyRule::class,
        PendingSyncEvent::class,
        VaultItem::class,
        GalleryItem::class,
        SyncedApp::class
    ],
    version = 3,
    exportSchema = false
)
abstract class GuardianDatabase : RoomDatabase() {
    abstract fun userAccountDao(): UserAccountDao
    abstract fun pairedDeviceDao(): PairedDeviceDao
    abstract fun locationDao(): LocationDao
    abstract fun appUsageDao(): AppUsageDao
    abstract fun messageDao(): MessageDao
    abstract fun alertDao(): AlertDao
    abstract fun remoteCommandDao(): RemoteCommandDao
    abstract fun sharedFileDao(): SharedFileDao
    abstract fun safetyRuleDao(): SafetyRuleDao
    abstract fun pendingSyncDao(): PendingSyncDao
    abstract fun vaultDao(): VaultDao
    abstract fun galleryDao(): GalleryDao
    abstract fun syncedAppDao(): SyncedAppDao

    companion object {
        @Volatile
        private var instance: GuardianDatabase? = null

        fun get(context: Context): GuardianDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    GuardianDatabase::class.java,
                    "guardian.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
    }
}
