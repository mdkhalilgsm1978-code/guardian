package com.guardian.parental.child.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.guardian.core.data.GuardianRepository
import com.guardian.core.data.LocationRecord
import com.guardian.core.data.PairedDevice
import com.guardian.core.device.DeviceInfo
import com.guardian.core.device.DeviceInfoProvider
import com.guardian.core.device.LocationProvider
import com.guardian.core.device.UsageStatsProvider
import com.guardian.core.notifications.NotificationHelper
import com.guardian.core.pairing.PairingManager
import com.guardian.core.sync.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ChildViewModel @Inject constructor(
    application: Application,
    val repository: GuardianRepository,
    private val deviceInfoProvider: DeviceInfoProvider,
    private val usageStatsProvider: UsageStatsProvider,
    private val locationProvider: LocationProvider,
    val pairingManager: PairingManager
) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    val firebaseConfigured: Boolean get() = repository.firebase.isConfigured
    val firebaseStatus: String get() = repository.firebase.statusText

    val devices = repository.devices.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val safetyRules = repository.safetyRules.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val alerts = repository.alerts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val commands = repository.commands.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val latestLocation = repository.latestLocation.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val pendingSyncCount = repository.pendingSyncCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val messages = repository.messages(GuardianRepository.DEFAULT_CONVERSATION)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val darkMode = repository.preferences.darkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val locationSharingEnabled = repository.preferences.locationSharingEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val dailyLimitMinutes = repository.preferences.dailyLimitMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 180)
    val bedtime = repository.preferences.bedtime
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "21:30")
    val pairedParentName = repository.preferences.pairedParentName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val cloudSyncEnabled = repository.preferences.cloudSyncEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val lastSyncMillis = repository.preferences.lastSyncMillis
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)
    val biometricEnabled = repository.preferences.biometricEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val notificationsEnabled = repository.preferences.notificationsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val _deviceInfo = MutableStateFlow<DeviceInfo?>(null)
    val deviceInfo: StateFlow<DeviceInfo?> = _deviceInfo.asStateFlow()

    private val _todayUsageMinutes = MutableStateFlow(0L)
    val todayUsageMinutes: StateFlow<Long> = _todayUsageMinutes.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val hasUsageAccess: Boolean get() = usageStatsProvider.hasUsageAccess()
    val hasLocationPermission: Boolean get() = locationProvider.hasPermission()

    init {
        refresh()
        viewModelScope.launch {
            repository.seedDefaultRulesIfEmpty()
            if (repository.preferences.deviceId.first().isNullOrBlank()) {
                repository.preferences.setDeviceId(GuardianRepository.newDeviceId())
            }
        }
    }

    fun refresh() {
        _deviceInfo.value = deviceInfoProvider.current()
        viewModelScope.launch {
            _todayUsageMinutes.value = usageStatsProvider.todayTotalMillis() / 60000
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    /**
     * Child-side pairing approval: the child enters/scans the parent's code
     * and explicitly approves. Only then is the parent recorded as connected.
     */
    fun approvePairing(code: String, parentName: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            if (!pairingManager.isWellFormed(code)) {
                onResult(false, "That code doesn't look right. Ask your parent for the 6-digit code.")
                return@launch
            }
            val info = deviceInfoProvider.current()
            val deviceId = repository.preferences.deviceId.first() ?: GuardianRepository.newDeviceId()
            repository.saveDevice(
                PairedDevice(
                    deviceId = deviceId,
                    deviceName = info.model,
                    model = "${info.manufacturer} ${info.model}",
                    androidVersion = info.androidVersion,
                    ownerParentId = parentName.ifBlank { "Parent" },
                    paired = true,
                    revoked = false,
                    batteryPercent = info.batteryPercent,
                    networkType = info.networkType,
                    lastSyncMillis = System.currentTimeMillis(),
                    pairedAtMillis = System.currentTimeMillis()
                )
            )
            repository.preferences.setPairedParentName(parentName.ifBlank { "Parent" })
            repository.addAlert("SYNC", "Connected to parent", "This device is now paired with ${parentName.ifBlank { "your parent" }}.")
            if (!firebaseConfigured) repository.queueSync("CHILD_PAIRED", deviceId)
            onResult(
                true,
                if (firebaseConfigured) {
                    "Paired! Your parent can now see the safety info you share."
                } else {
                    "Paired on this device. Live sync starts when Firebase is configured."
                }
            )
        }
    }

    fun disconnectParent() {
        viewModelScope.launch {
            devices.value.forEach { repository.revokeDevice(it.deviceId) }
            repository.preferences.setPairedParentName(null)
            repository.preferences.setLocationSharingEnabled(false)
            _statusMessage.value = "Disconnected. Location sharing is off."
        }
    }

    fun setLocationSharing(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setLocationSharingEnabled(enabled)
            if (enabled) {
                shareLocationNow()
            } else {
                _statusMessage.value = "Location sharing is OFF. Your location is not being shared."
            }
        }
    }

    fun shareLocationNow() {
        viewModelScope.launch {
            if (!locationSharingEnabled.first()) {
                _statusMessage.value = "Turn location sharing on first — you control it."
                return@launch
            }
            val location = locationProvider.currentLocation()
            if (location == null) {
                _statusMessage.value = if (!locationProvider.hasPermission()) {
                    "Location permission is not granted. Tap Grant in Permissions below."
                } else {
                    "Location unavailable right now. Try again outdoors or with GPS on."
                }
            } else {
                val deviceId = repository.preferences.deviceId.first() ?: "this-device"
                repository.recordLocation(
                    LocationRecord(
                        deviceId = deviceId,
                        latitude = location.latitude,
                        longitude = location.longitude,
                        accuracyMeters = location.accuracyMeters,
                        recordedAtMillis = location.recordedAtMillis
                    )
                )
                if (firebaseConfigured) {
                    repository.firebase.pushDocument(
                        "location_shares", null,
                        mapOf(
                            "deviceId" to deviceId,
                            "latitude" to location.latitude,
                            "longitude" to location.longitude,
                            "accuracyMeters" to location.accuracyMeters.toDouble(),
                            "recordedAtMillis" to location.recordedAtMillis,
                            "ownerUid" to (repository.firebase.currentUid() ?: "")
                        )
                    )
                } else {
                    repository.queueSync("LOCATION", "$deviceId|${location.latitude}|${location.longitude}")
                }
                _statusMessage.value = "Location shared with your parent just now."
            }
        }
    }

    fun sendSos() {
        viewModelScope.launch {
            val parent = pairedParentName.first() ?: "your parent"
            repository.addAlert("SOS", "SOS alert sent", "SOS sent to $parent from this device.")
            repository.sendMessage(
                GuardianRepository.DEFAULT_CONVERSATION,
                "CHILD",
                "Me",
                "🆘 SOS — I need help. Please contact me."
            )
            NotificationHelper.showAlert(appContext, "SOS sent", "Your SOS alert was recorded and queued for $parent.")
            _statusMessage.value = if (firebaseConfigured) {
                "SOS sent to $parent."
            } else {
                "SOS recorded on this device and queued. It will send when Firebase sync is configured — if this is an emergency, call your parent or local emergency number now."
            }
        }
    }

    fun requestMoreTime(minutes: Int) {
        viewModelScope.launch {
            repository.sendCommand("parent", "REQUEST_TIME", "Child requested $minutes more minutes")
            repository.sendMessage(
                GuardianRepository.DEFAULT_CONVERSATION,
                "CHILD",
                "Me",
                "Can I have $minutes more minutes of screen time, please?"
            )
            _statusMessage.value = "Request sent to your parent."
        }
    }

    fun sendMessage(body: String) {
        viewModelScope.launch {
            repository.sendMessage(GuardianRepository.DEFAULT_CONVERSATION, "CHILD", "Me", body)
        }
    }

    fun markMessagesRead() {
        viewModelScope.launch {
            repository.markMessagesRead(GuardianRepository.DEFAULT_CONVERSATION, "CHILD")
        }
    }

    fun setDarkMode(value: Boolean) = viewModelScope.launch { repository.preferences.setDarkMode(value) }
    fun setCloudSync(value: Boolean) = viewModelScope.launch { repository.preferences.setCloudSyncEnabled(value) }
    fun setBiometric(value: Boolean) = viewModelScope.launch { repository.preferences.setBiometricEnabled(value) }
    fun setNotifications(value: Boolean) = viewModelScope.launch { repository.preferences.setNotificationsEnabled(value) }

    fun syncNow() {
        SyncScheduler.syncNow(appContext)
        refresh()
        _statusMessage.value = if (firebaseConfigured) {
            "Sync started in the background."
        } else {
            "Sync queued. Firebase is not configured, so events stay safely on this device."
        }
    }
}
