package com.example.data.model

import androidx.compose.runtime.Immutable

enum class WifiDeviceStatus(val label: String) {
    ONLINE("Online"),
    OFFLINE("Offline"),
    UNKNOWN("Unknown")
}

enum class WifiDeviceType(val label: String) {
    ROUTER_GATEWAY("Router / Gateway"),
    WINDOWS_RECEIVER("Windows PC Receiver"),
    WEB_DASHBOARD("Web Dashboard"),
    ANDROID_COMPANION("Android Companion"),
    SMART_TV_MEDIA("Smart TV / Media"),
    PRINTER("Network Printer"),
    SMART_APPLIANCE("Smart Appliance / IoT"),
    NETWORK_HOST("Network Host")
}

enum class WifiScanFilter(val label: String) {
    ALL("All"),
    ONLINE("Online"),
    OFFLINE("Offline"),
    UNKNOWN("Unknown")
}

enum class WifiScanSort(val label: String) {
    STATUS("Status (Online First)"),
    IP_ASC("IP Address"),
    NAME_ASC("Name (A–Z)"),
    LAST_SEEN_DESC("Last Seen"),
    TYPE("Device Type")
}

@Immutable
data class WifiNetworkSnapshot(
    val isConnectedToWifi: Boolean = false,
    val ssid: String? = null,
    val ssidStatusNote: String = "Checking connected Wi-Fi status…",
    val bssid: String? = null,
    val gatewayIp: String? = null,
    val localIp: String? = null,
    val subnetCidr: String? = null,
    val prefixLength: Int = 24,
    val signalDbm: Int? = null,
    val signalBars: Int? = null,
    val signalLabel: String = "Unavailable",
    val frequencyMhz: Int? = null,
    val linkSpeedMbps: Int? = null,
    val securityTypeLabel: String = "Unavailable (OS restricted)",
    val hasLocationPermission: Boolean = false,
    val isLocationEnabled: Boolean = false,
    val hasNearbyWifiPermission: Boolean = false,
    val limitations: List<String> = emptyList()
)

@Immutable
data class WifiLiveDevice(
    val id: String,
    val displayName: String,
    val hostName: String? = null,
    val ipAddress: String,
    val macAddress: String? = null,
    val macStatusNote: String = "Unavailable (Android 11+ OS privacy restriction)",
    val manufacturer: String = "Unknown (Vendor Hidden)",
    val deviceType: WifiDeviceType = WifiDeviceType.NETWORK_HOST,
    val status: WifiDeviceStatus = WifiDeviceStatus.UNKNOWN,
    val firstSeenMs: Long = System.currentTimeMillis(),
    val lastSeenMs: Long = System.currentTimeMillis(),
    val latencyMs: Long? = null,
    val detectedServices: List<String> = emptyList(),
    val openPorts: List<Int> = emptyList(),
    val ecosystemRole: PeerRole? = null,
    val suggestedEndpoint: String = ipAddress,
    val discoverySources: List<String> = emptyList(),
    val detectionLimitations: List<String> = emptyList()
)

@Immutable
data class WifiScanState(
    val network: WifiNetworkSnapshot = WifiNetworkSnapshot(),
    val devices: List<WifiLiveDevice> = emptyList(),
    val isScanning: Boolean = false,
    val scanProgress: Float = 0f,
    val scanStageMessage: String = "Ready to scan connected, authorized Wi-Fi.",
    val lastScanCompletedMs: Long? = null,
    val autoRefreshIntervalSeconds: Int = 0,
    val searchQuery: String = "",
    val statusFilter: WifiScanFilter = WifiScanFilter.ALL,
    val typeFilter: WifiDeviceType? = null,
    val sortBy: WifiScanSort = WifiScanSort.STATUS,
    val selectedDetailDeviceId: String? = null
)
