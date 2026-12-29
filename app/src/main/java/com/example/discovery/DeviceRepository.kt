package com.example.discovery

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local-only Phase 02 Device Repository with deterministic duplicate merging.
 * Discovered network records remain strictly on-device and are NEVER uploaded to Firebase.
 */
class DeviceRepository {

    private val _devices = MutableStateFlow<List<UnifiedDiscoveredDevice>>(emptyList())
    val devices: StateFlow<List<UnifiedDiscoveredDevice>> = _devices.asStateFlow()

    private val lock = Any()

    fun upsertAll(incoming: List<UnifiedDiscoveredDevice>) {
        if (incoming.isEmpty()) return
        synchronized(lock) {
            val byKey = LinkedHashMap<String, UnifiedDiscoveredDevice>()
            _devices.value.forEach { byKey[it.dedupeKey] = it }
            incoming.forEach { candidate ->
                val existing = byKey[candidate.dedupeKey]
                byKey[candidate.dedupeKey] = if (existing == null) candidate else merge(existing, candidate)
            }
            _devices.value = byKey.values.toList()
                .sortedWith(
                    compareByDescending<UnifiedDiscoveredDevice> { it.isPaired }
                        .thenByDescending { it.connectionState == DiscoveryConnectionState.CONNECTED || it.connectionState == DiscoveryConnectionState.AVAILABLE }
                        .thenByDescending { it.lastSeenMs }
                        .thenBy { it.displayNameOrUnknown.lowercase() }
                )
        }
    }

    fun removeById(deviceId: String) {
        synchronized(lock) {
            _devices.value = _devices.value.filterNot { it.id == deviceId }
        }
    }

    fun markWifiDevicesOffline() {
        synchronized(lock) {
            _devices.value = _devices.value.map { d ->
                if (d.isWifiOrLan && !d.isBluetoothOrBle) {
                    d.copy(
                        connectionState = DiscoveryConnectionState.OFFLINE,
                        notes = (d.notes + "Wi-Fi disconnected; device marked Offline.").distinct()
                    )
                } else d
            }
        }
    }

    fun clearTransientDiscovery() {
        synchronized(lock) {
            _devices.value = _devices.value.filter { it.isPaired }
        }
    }

    fun clearAll() {
        synchronized(lock) {
            _devices.value = emptyList()
        }
    }

    fun snapshot(): List<UnifiedDiscoveredDevice> = _devices.value

    companion object {
        fun buildDedupeKey(
            ipAddress: String? = null,
            bluetoothAddress: String? = null,
            fallbackId: String,
        ): String {
            val bt = bluetoothAddress?.trim()?.uppercase()?.replace('-', ':')
            if (!bt.isNullOrBlank()) return "bt:$bt"
            val ip = ipAddress?.trim()
            if (!ip.isNullOrBlank()) return "ip:$ip"
            return "id:${fallbackId.trim().lowercase()}"
        }

        fun merge(
            existing: UnifiedDiscoveredDevice,
            incoming: UnifiedDiscoveredDevice,
        ): UnifiedDiscoveredDevice {
            val bestName = when {
                !isGenericName(incoming.name) -> incoming.name
                !isGenericName(existing.name) -> existing.name
                else -> incoming.name.ifBlank { existing.name }.ifBlank { DeviceIdentificationEngine.UNKNOWN_DEVICE_NAME }
            }
            val bestCategory = if (incoming.category != UniversalDeviceCategory.UNKNOWN) {
                incoming.category
            } else {
                existing.category
            }
            val bestManufacturer = incoming.manufacturer?.takeIf { it.isNotBlank() && !it.startsWith("Unknown", ignoreCase = true) }
                ?: existing.manufacturer?.takeIf { it.isNotBlank() && !it.startsWith("Unknown", ignoreCase = true) }
            val bestModel = incoming.model?.takeIf { it.isNotBlank() } ?: existing.model?.takeIf { it.isNotBlank() }
            val bestMac = incoming.macAddress?.takeIf { it.isNotBlank() } ?: existing.macAddress?.takeIf { it.isNotBlank() }
            val bestIp = incoming.ipAddress?.takeIf { it.isNotBlank() } ?: existing.ipAddress?.takeIf { it.isNotBlank() }
            val bestBt = incoming.bluetoothAddress?.takeIf { it.isNotBlank() } ?: existing.bluetoothAddress?.takeIf { it.isNotBlank() }
            val paired = existing.isPaired || incoming.isPaired
            val pairingState = if (paired) {
                DiscoveryPairingState.PAIRED
            } else if (incoming.pairingState != DiscoveryPairingState.NOT_AVAILABLE) {
                incoming.pairingState
            } else {
                existing.pairingState
            }
            val connectionState = when {
                incoming.connectionState == DiscoveryConnectionState.CONNECTED ||
                    existing.connectionState == DiscoveryConnectionState.CONNECTED -> DiscoveryConnectionState.CONNECTED
                incoming.connectionState != DiscoveryConnectionState.UNKNOWN -> incoming.connectionState
                else -> existing.connectionState
            }
            return existing.copy(
                name = bestName,
                manufacturer = bestManufacturer,
                model = bestModel,
                category = bestCategory,
                connectionType = if (incoming.connectionType != DiscoveryConnectionType.UNKNOWN) incoming.connectionType else existing.connectionType,
                ipAddress = bestIp,
                macAddress = bestMac,
                bluetoothAddress = bestBt,
                discoverySources = (existing.discoverySources + incoming.discoverySources).distinct(),
                pairingState = pairingState,
                connectionState = connectionState,
                lastSeenMs = maxOf(existing.lastSeenMs, incoming.lastSeenMs),
                protocols = (existing.protocols + incoming.protocols).distinct(),
                verifiedCapabilities = (existing.verifiedCapabilities + incoming.verifiedCapabilities).distinct(),
                signalDbm = incoming.signalDbm ?: existing.signalDbm,
                isPaired = paired,
                canForgetPaired = existing.canForgetPaired || incoming.canForgetPaired,
                notes = (existing.notes + incoming.notes).distinct(),
            )
        }

        private fun isGenericName(name: String): Boolean {
            val n = name.trim().lowercase()
            return n.isBlank() ||
                n == "unknown device" ||
                n == "ble device" ||
                n == "bluetooth device" ||
                n.startsWith("lan host (")
        }
    }
}
