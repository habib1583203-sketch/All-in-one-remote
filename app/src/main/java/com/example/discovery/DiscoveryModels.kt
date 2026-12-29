package com.example.discovery

import androidx.compose.runtime.Immutable

/**
 * Phase 02 canonical device categories derived only from reliable metadata.
 * Never invent capabilities or device classes when identification is unavailable.
 */
enum class UniversalDeviceCategory(val displayName: String) {
    SMART_TV("Smart TV / Android TV"),
    COMPUTER("Computer / Laptop"),
    MOBILE("Smartphone / Tablet"),
    SMART_SPEAKER("Smart Speaker"),
    PRINTER("Wi-Fi Printer"),
    ROUTER("Router / Network Device"),
    IOT("Smart-Home / IoT Device"),
    UNKNOWN("Unknown Device"),
}

enum class DiscoveryConnectionType(val displayName: String) {
    WIFI("Wi-Fi"),
    LAN("Local LAN"),
    BLUETOOTH("Bluetooth"),
    BLE("Bluetooth LE"),
    PAIRED_LOCAL("Paired Local"),
    UNKNOWN("Unknown"),
}

enum class DiscoveryPairingState(val displayName: String) {
    PAIRED("Paired"),
    UNPAIRED("Unpaired"),
    PAIRING_REQUIRED("Pairing Required"),
    NOT_AVAILABLE("Not available"),
}

enum class DiscoveryConnectionState(val displayName: String) {
    CONNECTED("Connected"),
    DISCONNECTED("Disconnected"),
    AVAILABLE("Available"),
    OFFLINE("Offline"),
    UNAVAILABLE("Unavailable"),
    UNKNOWN("Unknown"),
}

enum class DiscoveryLifecycleState(val displayName: String) {
    IDLE("Idle"),
    REQUESTING_PERMISSIONS("Permission Required"),
    DISCOVERING("Discovering"),
    STOPPED("Stopped"),
    COMPLETED("Completed"),
    ERROR("Error"),
}

enum class DiscoverySectionFilter(val label: String) {
    ALL("All Devices"),
    WIFI("Wi-Fi Devices"),
    BLUETOOTH("Bluetooth Devices"),
    PAIRED("Paired Devices"),
    RECENT("Recently Discovered"),
    UNKNOWN("Unknown Devices"),
}

/**
 * Canonical Phase 02 local-only discovered device record.
 * Missing fields remain null and are rendered explicitly as "Not available".
 * Discovered network records are NEVER uploaded to Firebase.
 */
@Immutable
data class UnifiedDiscoveredDevice(
    val id: String,
    val dedupeKey: String,
    val name: String,
    val manufacturer: String? = null,
    val model: String? = null,
    val category: UniversalDeviceCategory = UniversalDeviceCategory.UNKNOWN,
    val connectionType: DiscoveryConnectionType = DiscoveryConnectionType.UNKNOWN,
    val ipAddress: String? = null,
    val macAddress: String? = null,
    val bluetoothAddress: String? = null,
    val discoverySources: List<String> = emptyList(),
    val pairingState: DiscoveryPairingState = DiscoveryPairingState.UNPAIRED,
    val connectionState: DiscoveryConnectionState = DiscoveryConnectionState.UNKNOWN,
    val lastSeenMs: Long = 0L,
    val protocols: List<String> = emptyList(),
    val verifiedCapabilities: List<String> = emptyList(),
    val signalDbm: Int? = null,
    val isPaired: Boolean = false,
    val canForgetPaired: Boolean = false,
    val notes: List<String> = emptyList(),
) {
    val displayNameOrUnknown: String
        get() = name.trim().ifBlank { "Unknown Device" }

    val manufacturerDisplay: String
        get() = manufacturer?.takeIf { it.isNotBlank() && !it.startsWith("Unknown", ignoreCase = true) }
            ?: "Not available"

    val modelDisplay: String
        get() = model?.takeIf { it.isNotBlank() } ?: "Not available"

    val ipDisplay: String
        get() = ipAddress?.takeIf { it.isNotBlank() } ?: "Not available"

    val macDisplay: String
        get() = macAddress?.takeIf { it.isNotBlank() } ?: "Not available"

    val discoverySourceDisplay: String
        get() = discoverySources.distinct().takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Not available"

    val protocolsDisplay: String
        get() = protocols.distinct().takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Not available"

    val capabilitiesDisplay: String
        get() = verifiedCapabilities.distinct().takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Not available"

    val isWifiOrLan: Boolean
        get() = connectionType == DiscoveryConnectionType.WIFI ||
            connectionType == DiscoveryConnectionType.LAN ||
            discoverySources.any {
                it.contains("Wi-Fi", ignoreCase = true) ||
                    it.contains("mDNS", ignoreCase = true) ||
                    it.contains("SSDP", ignoreCase = true) ||
                    it.contains("LAN", ignoreCase = true)
            }

    val isBluetoothOrBle: Boolean
        get() = connectionType == DiscoveryConnectionType.BLUETOOTH ||
            connectionType == DiscoveryConnectionType.BLE ||
            discoverySources.any {
                it.contains("Bluetooth", ignoreCase = true) ||
                    it.contains("BLE", ignoreCase = true)
            }
}

@Immutable
data class DiscoveryPermissionStatus(
    val hasNearbyWifiPermission: Boolean = false,
    val hasLocationPermissionForSsid: Boolean = false,
    val isLocationServiceEnabled: Boolean = false,
    val hasBluetoothScanPermission: Boolean = false,
    val hasBluetoothConnectPermission: Boolean = false,
    val needsLegacyLocationForBtScan: Boolean = false,
)

@Immutable
data class DiscoverySnapshotState(
    val lifecycle: DiscoveryLifecycleState = DiscoveryLifecycleState.IDLE,
    val isDiscovering: Boolean = false,
    val progress: Float = 0f,
    val statusMessage: String = "Ready to discover nearby authorized Wi-Fi, LAN, and Bluetooth devices.",
    val errorMessage: String? = null,
    val lastScanCompletedMs: Long? = null,
    val wifiAvailable: Boolean = false,
    val wifiSsid: String? = null,
    val wifiSubnetCidr: String? = null,
    val wifiGatewayIp: String? = null,
    val wifiSignalLabel: String = "Not available",
    val bluetoothHardwarePresent: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val permissions: DiscoveryPermissionStatus = DiscoveryPermissionStatus(),
    val devices: List<UnifiedDiscoveredDevice> = emptyList(),
    val selectedSection: DiscoverySectionFilter = DiscoverySectionFilter.ALL,
    val selectedDetailDeviceId: String? = null,
    val limitations: List<String> = emptyList(),
) {
    fun filteredDevices(nowMs: Long = System.currentTimeMillis()): List<UnifiedDiscoveredDevice> {
        val recentCutoffMs = nowMs - RECENT_WINDOW_MS
        return when (selectedSection) {
            DiscoverySectionFilter.ALL -> devices
            DiscoverySectionFilter.WIFI -> devices.filter { it.isWifiOrLan }
            DiscoverySectionFilter.BLUETOOTH -> devices.filter { it.isBluetoothOrBle }
            DiscoverySectionFilter.PAIRED -> devices.filter { it.isPaired || it.pairingState == DiscoveryPairingState.PAIRED }
            DiscoverySectionFilter.RECENT -> devices.filter { it.lastSeenMs >= recentCutoffMs && it.lastSeenMs > 0L }
                .sortedByDescending { it.lastSeenMs }
            DiscoverySectionFilter.UNKNOWN -> devices.filter { it.category == UniversalDeviceCategory.UNKNOWN }
        }
    }

    companion object {
        const val RECENT_WINDOW_MS = 15L * 60L * 1000L // 15 minutes
    }
}
