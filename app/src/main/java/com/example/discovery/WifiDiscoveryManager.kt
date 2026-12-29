package com.example.discovery

import com.example.core.contracts.DiscoveryEngineContract
import com.example.data.model.WifiLiveDevice
import com.example.data.model.WifiNetworkSnapshot
import com.example.engine.WifiLiveScanner
import com.example.engine.WifiScannerLogic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Phase 02 Wi-Fi Discovery Manager wrapping Android Network APIs,
 * NSD/mDNS, and UPnP/SSDP via the existing hardware-backed WifiLiveScanner.
 * Reuses Phase 01 DiscoveryEngineContract.
 */
class WifiDiscoveryManager(
    private val scanner: WifiLiveScanner,
    private val connectionStateManager: DeviceConnectionStateManager,
) : DiscoveryEngineContract {

    override val engineId: String = "wifi_discovery_manager"
    override val supportsBackgroundRefresh: Boolean = false

    private val _networkSnapshot = MutableStateFlow(WifiNetworkSnapshot())
    val networkSnapshot: StateFlow<WifiNetworkSnapshot> = _networkSnapshot.asStateFlow()

    @Volatile
    private var activeStopRequested: Boolean = false

    fun inspectNetwork(): WifiNetworkSnapshot {
        val snap = scanner.inspectWifiNetwork()
        _networkSnapshot.value = snap
        return snap
    }

    fun startObservingNetworkChanges(onNetworkChanged: (WifiNetworkSnapshot) -> Unit) {
        scanner.startObservingWifiCapabilities {
            val snap = inspectNetwork()
            onNetworkChanged(snap)
        }
    }

    override suspend fun startDiscovery() {
        activeStopRequested = false
        inspectNetwork()
    }

    override suspend fun stopDiscovery() {
        activeStopRequested = true
    }

    fun isStopRequested(): Boolean = activeStopRequested

    fun convertWifiLiveDevices(
        hosts: List<WifiLiveDevice>,
        gatewayIp: String?,
        pairedAddresses: Set<String> = emptySet(),
    ): List<UnifiedDiscoveredDevice> = hosts.map { host ->
        val idResult = DeviceIdentificationEngine.identifyNetworkDevice(
            rawName = host.displayName,
            ipAddress = host.ipAddress,
            gatewayIp = gatewayIp,
            macAddress = host.macAddress,
            hostName = host.hostName,
            serverBanner = null,
            services = host.detectedServices,
            openPorts = host.openPorts,
            existingCategoryHint = host.deviceType,
        )
        val isPaired = pairedAddresses.any { addr -> addr.startsWith(host.ipAddress) }
        val connState = connectionStateManager.resolveWifiConnectionState(
            status = host.status,
            isPaired = isPaired,
            hasActiveSession = false,
        )
        val isLanOnly = host.discoverySources.any { it.contains("LAN", ignoreCase = true) || it.contains("TCP", ignoreCase = true) } &&
            host.discoverySources.none { it.contains("mDNS", ignoreCase = true) || it.contains("SSDP", ignoreCase = true) }
        val connType = if (isLanOnly) DiscoveryConnectionType.LAN else DiscoveryConnectionType.WIFI

        val protocols = buildList {
            if (host.discoverySources.any { it.contains("mDNS", ignoreCase = true) }) add("mDNS / NSD")
            if (host.discoverySources.any { it.contains("SSDP", ignoreCase = true) }) add("UPnP / SSDP")
            if (host.openPorts.contains(8443)) add("WSS (:8443)")
            if (host.openPorts.contains(8444)) add("HTTPS (:8444)")
            if (host.openPorts.contains(8008) || host.openPorts.contains(8009)) add("Cast")
            if (host.openPorts.contains(9100) || host.openPorts.contains(631)) add("IPP / Print")
            if (isEmpty() && host.discoverySources.isNotEmpty()) add("IPv4 LAN")
        }

        val verifiedMac = host.macAddress?.takeIf {
            it.isNotBlank() && it != "02:00:00:00:00:00"
        }

        val dedupe = DeviceRepository.buildDedupeKey(
            ipAddress = host.ipAddress,
            bluetoothAddress = null,
            fallbackId = host.id,
        )

        UnifiedDiscoveredDevice(
            id = host.id,
            dedupeKey = dedupe,
            name = idResult.name,
            manufacturer = idResult.manufacturer,
            model = idResult.model,
            category = idResult.category,
            connectionType = connType,
            ipAddress = host.ipAddress,
            macAddress = verifiedMac,
            bluetoothAddress = null,
            discoverySources = host.discoverySources.ifEmpty { listOf("Wi-Fi LAN") },
            pairingState = if (isPaired) DiscoveryPairingState.PAIRED else DiscoveryPairingState.UNPAIRED,
            connectionState = connState,
            lastSeenMs = host.lastSeenMs,
            protocols = protocols,
            verifiedCapabilities = idResult.verifiedCapabilities,
            signalDbm = null,
            isPaired = isPaired,
            canForgetPaired = false,
            notes = host.detectionLimitations,
        )
    }

    fun isPrivateSubnetReady(snapshot: WifiNetworkSnapshot): Boolean {
        return snapshot.isConnectedToWifi && WifiScannerLogic.isPrivateLanIpv4(snapshot.localIp)
    }

    suspend fun runSafeScan(
        previousDevices: List<WifiLiveDevice>,
        previousNetwork: WifiNetworkSnapshot,
        onProgress: (Float, String) -> Unit,
    ): Pair<WifiNetworkSnapshot, List<WifiLiveDevice>> {
        activeStopRequested = false
        return try {
            scanner.scanConnectedWifi(
                previousDevices = previousDevices,
                previousNetwork = previousNetwork,
                onProgress = onProgress,
            )
        } catch (ce: CancellationException) {
            throw ce
        }
    }

    fun release() {
        scanner.release()
    }
}
