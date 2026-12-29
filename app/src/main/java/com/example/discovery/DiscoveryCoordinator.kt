package com.example.discovery

import com.example.data.model.WifiLiveDevice
import com.example.data.model.WifiNetworkSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Phase 02 Discovery Coordinator.
 *
 * Orchestrates Wi-Fi, bounded private-LAN, and Bluetooth/BLE discovery managers
 * into a single local-only StateFlow<DiscoverySnapshotState> with deduplication,
 * lifecycle-safe cancellation, permission honesty, and zero cloud uploads.
 */
class DiscoveryCoordinator(
    private val wifiDiscoveryManager: WifiDiscoveryManager,
    private val lanDiscoveryManager: LanDiscoveryManager,
    private val bluetoothDiscoveryManager: BluetoothDiscoveryManager,
    private val repository: DeviceRepository = DeviceRepository(),
    private val connectionStateManager: DeviceConnectionStateManager = DeviceConnectionStateManager(),
) {

    private val _state = MutableStateFlow(DiscoverySnapshotState())
    val state: StateFlow<DiscoverySnapshotState> = _state.asStateFlow()

    private var activeScanJob: Job? = null
    private var btTimeoutJob: Job? = null
    private var lastWifiSnapshot: WifiNetworkSnapshot = WifiNetworkSnapshot()
    private var lastWifiLiveDevices: List<WifiLiveDevice> = emptyList()

    fun refreshEnvironmentAndPaired(pairedRoomAddresses: Set<String> = emptySet()) {
        val wifiSnap = wifiDiscoveryManager.inspectNetwork()
        lastWifiSnapshot = wifiSnap
        val btSnap = bluetoothDiscoveryManager.inspectStatus()
        val (pairedBt, btNote) = bluetoothDiscoveryManager.listPairedDevices()
        if (pairedBt.isNotEmpty()) {
            repository.upsertAll(pairedBt)
        }
        if (!wifiSnap.isConnectedToWifi) {
            repository.markWifiDevicesOffline()
        }
        val combinedNotes = buildList {
            addAll(wifiSnap.limitations)
            if (!btSnap.hasHardware || !btSnap.isEnabled || !btSnap.hasScanPermission || !btSnap.hasConnectPermission) {
                add(btNote)
            }
            add("Discovery data stays strictly local on this device and is never uploaded to Firebase.")
        }.distinct()

        _state.update { curr ->
            curr.copy(
                wifiAvailable = wifiSnap.isConnectedToWifi,
                wifiSsid = wifiSnap.ssid,
                wifiSubnetCidr = wifiSnap.subnetCidr,
                wifiGatewayIp = wifiSnap.gatewayIp,
                wifiSignalLabel = wifiSnap.signalLabel,
                bluetoothHardwarePresent = btSnap.hasHardware,
                bluetoothEnabled = btSnap.isEnabled,
                permissions = DiscoveryPermissionStatus(
                    hasNearbyWifiPermission = wifiSnap.hasNearbyWifiPermission,
                    hasLocationPermissionForSsid = wifiSnap.hasLocationPermission,
                    isLocationServiceEnabled = wifiSnap.isLocationEnabled,
                    hasBluetoothScanPermission = btSnap.hasScanPermission,
                    hasBluetoothConnectPermission = btSnap.hasConnectPermission,
                    needsLegacyLocationForBtScan = btSnap.needsLegacyLocationForScan,
                ),
                devices = repository.snapshot(),
                limitations = combinedNotes,
            )
        }
    }

    fun startObservingNetwork(onUpdate: () -> Unit = {}) {
        wifiDiscoveryManager.startObservingNetworkChanges { snap ->
            val wasConnected = lastWifiSnapshot.isConnectedToWifi
            lastWifiSnapshot = snap
            if (wasConnected && !snap.isConnectedToWifi) {
                repository.markWifiDevicesOffline()
                _state.update {
                    it.copy(
                        wifiAvailable = false,
                        wifiSsid = null,
                        wifiSubnetCidr = null,
                        wifiGatewayIp = null,
                        wifiSignalLabel = "Not available",
                        devices = repository.snapshot(),
                        statusMessage = "Wi-Fi disconnected. Cached local devices marked Offline.",
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        wifiAvailable = snap.isConnectedToWifi,
                        wifiSsid = snap.ssid,
                        wifiSubnetCidr = snap.subnetCidr,
                        wifiGatewayIp = snap.gatewayIp,
                        wifiSignalLabel = snap.signalLabel,
                        limitations = (snap.limitations + "Discovery data stays strictly local on this device and is never uploaded to Firebase.").distinct(),
                    )
                }
            }
            onUpdate()
        }
    }

    fun setSectionFilter(filter: DiscoverySectionFilter) {
        _state.update { it.copy(selectedSection = filter) }
    }

    fun selectDetailDevice(deviceId: String?) {
        _state.update { it.copy(selectedDetailDeviceId = deviceId) }
    }

    /**
     * Ingests paired/saved devices from Room into the local unified repository
     * without uploading anything to cloud services.
     */
    fun syncLocalPairedSnapshots(unifiedPaired: List<UnifiedDiscoveredDevice>) {
        if (unifiedPaired.isNotEmpty()) {
            repository.upsertAll(unifiedPaired)
            _state.update { it.copy(devices = repository.snapshot()) }
        }
    }

    fun startUniversalDiscovery(
        scope: CoroutineScope,
        pairedAddresses: Set<String> = emptySet(),
    ): Job {
        stopDiscovery()
        refreshEnvironmentAndPaired(pairedAddresses)

        _state.update {
            it.copy(
                lifecycle = DiscoveryLifecycleState.DISCOVERING,
                isDiscovering = true,
                progress = 0.05f,
                errorMessage = null,
                statusMessage = "Starting Wi-Fi, private LAN, and Bluetooth discovery…",
            )
        }

        val job = scope.launch(Dispatchers.IO) {
            // 1. Start real Bluetooth Classic + BLE discovery (best-effort; never blocks Wi-Fi if BT off/denied)
            val btStarted = bluetoothDiscoveryManager.startLiveDiscovery(
                onDeviceDiscovered = { btDev ->
                    repository.upsertAll(listOf(btDev))
                    _state.update { it.copy(devices = repository.snapshot()) }
                },
                onDiscoveryStateChanged = { _, note ->
                    _state.update { curr ->
                        if (curr.isDiscovering) curr else curr.copy(statusMessage = note)
                    }
                }
            )
            if (btStarted) {
                btTimeoutJob = launch {
                    delay(BLUETOOTH_DISCOVERY_TIMEOUT_MS)
                    bluetoothDiscoveryManager.stopLiveDiscovery()
                }
            }

            // 2. Run bounded private-LAN + mDNS + SSDP scan
            try {
                val lanOutcome = lanDiscoveryManager.scanPrivateLan(
                    previousDevices = lastWifiLiveDevices,
                    previousNetwork = lastWifiSnapshot,
                    onProgress = { pct, msg ->
                        _state.update { it.copy(progress = pct.coerceIn(0f, 0.98f), statusMessage = msg) }
                    }
                )
                val now = System.currentTimeMillis()
                when (lanOutcome) {
                    is LanDiscoveryManager.LanScanOutcome.Completed -> {
                        lastWifiSnapshot = lanOutcome.snapshot
                        lastWifiLiveDevices = lanOutcome.wifiDevices
                        val unifiedWifi = wifiDiscoveryManager.convertWifiLiveDevices(
                            hosts = lanOutcome.wifiDevices,
                            gatewayIp = lanOutcome.snapshot.gatewayIp,
                            pairedAddresses = pairedAddresses,
                        )
                        repository.upsertAll(unifiedWifi)
                        val count = repository.snapshot().size
                        _state.update {
                            it.copy(
                                lifecycle = DiscoveryLifecycleState.COMPLETED,
                                isDiscovering = false,
                                progress = 1f,
                                lastScanCompletedMs = now,
                                errorMessage = null,
                                wifiAvailable = lanOutcome.snapshot.isConnectedToWifi,
                                wifiSsid = lanOutcome.snapshot.ssid,
                                wifiSubnetCidr = lanOutcome.snapshot.subnetCidr,
                                wifiGatewayIp = lanOutcome.snapshot.gatewayIp,
                                wifiSignalLabel = lanOutcome.snapshot.signalLabel,
                                devices = repository.snapshot(),
                                statusMessage = "Discovery completed: $count local device(s) visible.",
                            )
                        }
                    }
                    is LanDiscoveryManager.LanScanOutcome.WifiUnavailable -> {
                        repository.markWifiDevicesOffline()
                        val hasBt = btStarted || bluetoothDiscoveryManager.inspectStatus().isEnabled
                        _state.update {
                            it.copy(
                                lifecycle = if (hasBt) DiscoveryLifecycleState.COMPLETED else DiscoveryLifecycleState.ERROR,
                                isDiscovering = false,
                                progress = 1f,
                                lastScanCompletedMs = now,
                                wifiAvailable = false,
                                errorMessage = lanOutcome.message,
                                devices = repository.snapshot(),
                                statusMessage = if (btStarted) "Bluetooth scan finished; Wi-Fi unavailable." else lanOutcome.message,
                            )
                        }
                    }
                    is LanDiscoveryManager.LanScanOutcome.PublicNetworkBlocked -> {
                        _state.update {
                            it.copy(
                                lifecycle = DiscoveryLifecycleState.ERROR,
                                isDiscovering = false,
                                progress = 1f,
                                errorMessage = lanOutcome.message,
                                devices = repository.snapshot(),
                                statusMessage = lanOutcome.message,
                            )
                        }
                    }
                    is LanDiscoveryManager.LanScanOutcome.TimedOut -> {
                        _state.update {
                            it.copy(
                                lifecycle = DiscoveryLifecycleState.ERROR,
                                isDiscovering = false,
                                progress = 1f,
                                errorMessage = lanOutcome.message,
                                devices = repository.snapshot(),
                                statusMessage = lanOutcome.message,
                            )
                        }
                    }
                    is LanDiscoveryManager.LanScanOutcome.Cancelled -> {
                        _state.update {
                            it.copy(
                                lifecycle = DiscoveryLifecycleState.STOPPED,
                                isDiscovering = false,
                                progress = 0f,
                                statusMessage = "Discovery stopped.",
                            )
                        }
                    }
                    is LanDiscoveryManager.LanScanOutcome.Failed -> {
                        _state.update {
                            it.copy(
                                lifecycle = DiscoveryLifecycleState.ERROR,
                                isDiscovering = false,
                                progress = 0f,
                                errorMessage = lanOutcome.message,
                                statusMessage = lanOutcome.message,
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                _state.update {
                    it.copy(
                        lifecycle = DiscoveryLifecycleState.STOPPED,
                        isDiscovering = false,
                        progress = 0f,
                        statusMessage = "Discovery cancelled.",
                    )
                }
            } finally {
                btTimeoutJob?.cancel()
                btTimeoutJob = null
                bluetoothDiscoveryManager.stopLiveDiscovery()
            }
        }
        activeScanJob = job
        return job
    }

    fun stopDiscovery() {
        activeScanJob?.cancel()
        activeScanJob = null
        btTimeoutJob?.cancel()
        btTimeoutJob = null
        bluetoothDiscoveryManager.stopLiveDiscovery()
        _state.update { curr ->
            if (curr.isDiscovering) {
                curr.copy(
                    lifecycle = DiscoveryLifecycleState.STOPPED,
                    isDiscovering = false,
                    progress = 0f,
                    statusMessage = "Discovery stopped.",
                )
            } else curr
        }
    }

    fun forgetPairedBluetoothDevice(device: UnifiedDiscoveredDevice): Pair<Boolean, String> {
        val btAddr = device.bluetoothAddress ?: return false to "Not a Bluetooth paired device."
        val (ok, msg) = bluetoothDiscoveryManager.forgetPairedDevice(btAddr)
        if (ok) {
            repository.upsertAll(
                listOf(
                    device.copy(
                        isPaired = false,
                        canForgetPaired = false,
                        pairingState = DiscoveryPairingState.UNPAIRED,
                        connectionState = DiscoveryConnectionState.DISCONNECTED,
                        notes = (device.notes + "Unpair request sent to Android Bluetooth Settings.").distinct(),
                    )
                )
            )
            _state.update { it.copy(devices = repository.snapshot(), statusMessage = msg) }
        } else {
            _state.update { it.copy(statusMessage = msg) }
        }
        return ok to msg
    }

    fun release() {
        stopDiscovery()
        wifiDiscoveryManager.release()
        bluetoothDiscoveryManager.release()
        connectionStateManager.clearAll()
    }

    companion object {
        const val BLUETOOTH_DISCOVERY_TIMEOUT_MS = 10_000L
    }
}
