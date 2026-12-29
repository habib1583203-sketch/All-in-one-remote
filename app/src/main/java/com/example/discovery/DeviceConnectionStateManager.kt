package com.example.discovery

import com.example.data.model.WifiDeviceStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tracks honest live device connection and pairing state transitions
 * without ever simulating connected sessions or pairing without user consent.
 */
class DeviceConnectionStateManager {

    private val _stateByDeviceId = MutableStateFlow<Map<String, DiscoveryConnectionState>>(emptyMap())
    val stateByDeviceId: StateFlow<Map<String, DiscoveryConnectionState>> = _stateByDeviceId.asStateFlow()

    fun resolveWifiConnectionState(
        status: WifiDeviceStatus,
        isPaired: Boolean,
        hasActiveSession: Boolean,
    ): DiscoveryConnectionState = when {
        hasActiveSession && status == WifiDeviceStatus.ONLINE -> DiscoveryConnectionState.CONNECTED
        status == WifiDeviceStatus.ONLINE && isPaired -> DiscoveryConnectionState.AVAILABLE
        status == WifiDeviceStatus.ONLINE -> DiscoveryConnectionState.AVAILABLE
        status == WifiDeviceStatus.OFFLINE -> DiscoveryConnectionState.OFFLINE
        else -> DiscoveryConnectionState.UNKNOWN
    }

    fun resolveBluetoothConnectionState(
        adapterEnabled: Boolean,
        isBonded: Boolean,
        isReportedConnected: Boolean,
    ): DiscoveryConnectionState = when {
        !adapterEnabled -> DiscoveryConnectionState.UNAVAILABLE
        isReportedConnected -> DiscoveryConnectionState.CONNECTED
        isBonded -> DiscoveryConnectionState.DISCONNECTED
        else -> DiscoveryConnectionState.AVAILABLE
    }

    fun recordState(deviceId: String, state: DiscoveryConnectionState) {
        _stateByDeviceId.value = _stateByDeviceId.value + (deviceId to state)
    }

    fun clearAll() {
        _stateByDeviceId.value = emptyMap()
    }
}
