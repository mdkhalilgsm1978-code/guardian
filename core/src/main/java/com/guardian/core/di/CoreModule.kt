package com.guardian.core.di

import android.content.Context
import com.guardian.core.data.GuardianDatabase
import com.guardian.core.data.GuardianPreferences
import com.guardian.core.data.GuardianRepository
import com.guardian.core.device.DeviceInfoProvider
import com.guardian.core.device.InstalledAppsProvider
import com.guardian.core.device.LocationProvider
import com.guardian.core.device.UsageStatsProvider
import com.guardian.core.firebase.FirebaseGateway
import com.guardian.core.pairing.PairingManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object CoreModule {

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): GuardianDatabase = GuardianDatabase.get(context)

    @Provides
    @Singleton
    fun preferences(@ApplicationContext context: Context): GuardianPreferences = GuardianPreferences(context)

    @Provides
    @Singleton
    fun firebaseGateway(@ApplicationContext context: Context): FirebaseGateway = FirebaseGateway(context)

    @Provides
    @Singleton
    fun repository(
        database: GuardianDatabase,
        preferences: GuardianPreferences,
        firebase: FirebaseGateway
    ): GuardianRepository = GuardianRepository(database, preferences, firebase)

    @Provides
    @Singleton
    fun deviceInfoProvider(@ApplicationContext context: Context): DeviceInfoProvider = DeviceInfoProvider(context)

    @Provides
    @Singleton
    fun usageStatsProvider(@ApplicationContext context: Context): UsageStatsProvider = UsageStatsProvider(context)

    @Provides
    @Singleton
    fun locationProvider(@ApplicationContext context: Context): LocationProvider = LocationProvider(context)

    @Provides
    @Singleton
    fun installedAppsProvider(@ApplicationContext context: Context): InstalledAppsProvider =
        InstalledAppsProvider(context)

    @Provides
    @Singleton
    fun pairingManager(): PairingManager = PairingManager()
}
