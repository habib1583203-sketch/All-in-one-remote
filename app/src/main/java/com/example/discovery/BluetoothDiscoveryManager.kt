package com.example.discovery

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.core.contracts.DiscoveryEngineContract
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BluetoothStatusSnapshot(
    val hasHardware: Boolean = false,
    val isEnabled: Boolean = false,
    val hasScanPermission: Boolean = false,
    val hasConnectPermission: Boolean = false,
    val needsLegacyLocationForScan: Boolean = false,
    val isDiscovering: Boolean = false,
    val statusNote: String = "Bluetooth status pending.",
)

/**
 * Phase 02 Real Android Bluetooth & BLE Discovery Manager.
 *
 * - Supports Android 8–16+ permission models honestly.
 * - Lists OS-paired (bonded) devices and runs real Classic + BLE discovery.
 * - Never auto-pairs or auto-connects without explicit user consent.
 * - Cleans up BroadcastReceiver, Classic discovery, and BLE ScanCallback reliably.
 */
class BluetoothDiscoveryManager(
    private val context: Context,
    private val connectionStateManager: DeviceConnectionStateManager,
) : DiscoveryEngineContract {

    override val engineId: String = "bluetooth_discovery_manager"
    override val supportsBackgroundRefresh: Boolean = false

    private val _status = MutableStateFlow(BluetoothStatusSnapshot())
    val status: StateFlow<BluetoothStatusSnapshot> = _status.asStateFlow()

    @Volatile
    private var receiverRegistered = false
    private var discoveryReceiver: BroadcastReceiver? = null
    private var activeBleCallback: ScanCallback? = null

    fun inspectStatus(): BluetoothStatusSnapshot {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        val hasHw = adapter != null || context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
        val hasScanPerm = hasBluetoothScanPermission(context)
        val hasConnectPerm = hasBluetoothConnectPermission(context)
        val needsLegacyLoc = Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED

        val enabled = try {
            adapter?.isEnabled == true
        } catch (_: SecurityException) {
            false
        }

        val note = when {
            !hasHw -> "Bluetooth hardware is unavailable on this device."
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (!hasScanPerm || !hasConnectPerm) ->
                "Bluetooth Nearby Devices permission required to list paired devices or discover nearby accessories."
            !enabled -> "Bluetooth is turned off. Enable Bluetooth in Android Settings to discover devices."
            needsLegacyLoc -> "On Android 8–11, Location permission may be required by the OS for Bluetooth Classic/BLE scanning."
            else -> "Bluetooth ready."
        }

        val snap = BluetoothStatusSnapshot(
            hasHardware = hasHw,
            isEnabled = enabled,
            hasScanPermission = hasScanPerm,
            hasConnectPermission = hasConnectPerm,
            needsLegacyLocationForScan = needsLegacyLoc,
            isDiscovering = _status.value.isDiscovering,
            statusNote = note,
        )
        _status.value = snap
        return snap
    }

    @SuppressLint("MissingPermission")
    fun listPairedDevices(): Pair<List<UnifiedDiscoveredDevice>, String> {
        val st = inspectStatus()
        if (!st.hasHardware) return emptyList<UnifiedDiscoveredDevice>() to st.statusNote
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !st.hasConnectPermission) {
            return emptyList<UnifiedDiscoveredDevice>() to "Bluetooth Connect permission is required to read paired devices."
        }
        if (!st.isEnabled) return emptyList<UnifiedDiscoveredDevice>() to "Bluetooth is turned off."

        val adapter = getAdapter() ?: return emptyList<UnifiedDiscoveredDevice>() to "Bluetooth adapter unavailable."
        return try {
            val now = System.currentTimeMillis()
            val paired = adapter.bondedDevices.orEmpty().map { bt ->
                toUnifiedBluetoothDevice(
                    device = bt,
                    isBle = bt.type == BluetoothDevice.DEVICE_TYPE_LE,
                    isBonded = true,
                    rssi = null,
                    seenMs = now,
                    adapterEnabled = true,
                )
            }
            val msg = if (paired.isEmpty()) "No paired Bluetooth devices found." else "Loaded ${paired.size} paired Bluetooth device(s)."
            paired to msg
        } catch (_: SecurityException) {
            emptyList<UnifiedDiscoveredDevice>() to "OS denied Bluetooth paired-device access."
        } catch (t: Throwable) {
            emptyList<UnifiedDiscoveredDevice>() to "Could not read paired devices: ${t.localizedMessage ?: "Unknown error"}"
        }
    }

    @SuppressLint("MissingPermission")
    fun startLiveDiscovery(
        onDeviceDiscovered: (UnifiedDiscoveredDevice) -> Unit,
        onDiscoveryStateChanged: (Boolean, String) -> Unit,
    ): Boolean {
        stopLiveDiscovery()
        val st = inspectStatus()
        if (!st.hasHardware) {
            onDiscoveryStateChanged(false, st.statusNote)
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !st.hasScanPermission) {
            onDiscoveryStateChanged(false, "BLUETOOTH_SCAN permission is required to discover nearby Bluetooth devices.")
            return false
        }
        if (!st.isEnabled) {
            onDiscoveryStateChanged(false, "Bluetooth is disabled. Enable Bluetooth to scan.")
            return false
        }

        val adapter = getAdapter()
        if (adapter == null) {
            onDiscoveryStateChanged(false, "Bluetooth adapter unavailable.")
            return false
        }

        var startedAny = false

        // 1. Classic Bluetooth BroadcastReceiver discovery
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val btDevice = getParcelableBluetoothDevice(intent) ?: return
                        val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                            .takeIf { it != Short.MIN_VALUE }?.toInt()
                        val bonded = try {
                            btDevice.bondState == BluetoothDevice.BOND_BONDED
                        } catch (_: SecurityException) {
                            false
                        }
                        onDeviceDiscovered(
                            toUnifiedBluetoothDevice(
                                device = btDevice,
                                isBle = false,
                                isBonded = bonded,
                                rssi = rssi,
                                seenMs = System.currentTimeMillis(),
                                adapterEnabled = true,
                            )
                        )
                    }
                    BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                        val btDevice = getParcelableBluetoothDevice(intent) ?: return
                        val bonded = try {
                            btDevice.bondState == BluetoothDevice.BOND_BONDED
                        } catch (_: SecurityException) {
                            false
                        }
                        onDeviceDiscovered(
                            toUnifiedBluetoothDevice(
                                device = btDevice,
                                isBle = false,
                                isBonded = bonded,
                                rssi = null,
                                seenMs = System.currentTimeMillis(),
                                adapterEnabled = true,
                            )
                        )
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        if (activeBleCallback == null) {
                            _status.value = _status.value.copy(isDiscovering = false)
                            onDiscoveryStateChanged(false, "Bluetooth discovery completed.")
                        }
                    }
                }
            }
        }

        try {
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
            discoveryReceiver = receiver
            receiverRegistered = true
        } catch (_: Throwable) {
            discoveryReceiver = null
            receiverRegistered = false
        }

        try {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            startedAny = adapter.startDiscovery()
        } catch (_: SecurityException) {
            // Permission revoked mid-call
        } catch (_: Throwable) {
        }

        // 2. BLE passive scanner (safe fallback when supported)
        try {
            val bleScanner = adapter.bluetoothLeScanner
            if (bleScanner != null) {
                val cb = object : ScanCallback() {
                    override fun onScanResult(callbackType: Int, result: ScanResult) {
                        val bt = result.device ?: return
                        val bonded = try {
                            bt.bondState == BluetoothDevice.BOND_BONDED
                        } catch (_: SecurityException) {
                            false
                        }
                        onDeviceDiscovered(
                            toUnifiedBluetoothDevice(
                                device = bt,
                                isBle = true,
                                isBonded = bonded,
                                rssi = result.rssi,
                                seenMs = System.currentTimeMillis(),
                                adapterEnabled = true,
                            )
                        )
                    }
                }
                bleScanner.startScan(cb)
                activeBleCallback = cb
                startedAny = true
            }
        } catch (_: SecurityException) {
        } catch (_: Throwable) {
        }

        if (startedAny) {
            _status.value = _status.value.copy(isDiscovering = true, statusNote = "Scanning nearby Bluetooth & BLE devices…")
            onDiscoveryStateChanged(true, "Bluetooth discovery active.")
        } else {
            unregisterReceiverSafely()
            _status.value = _status.value.copy(isDiscovering = false)
            onDiscoveryStateChanged(false, "Could not start Bluetooth discovery (check permissions or adapter state).")
        }
        return startedAny
    }

    @SuppressLint("MissingPermission")
    fun stopLiveDiscovery() {
        val adapter = getAdapter()
        try {
            if (adapter?.isDiscovering == true) {
                adapter.cancelDiscovery()
            }
        } catch (_: SecurityException) {
        } catch (_: Throwable) {
        }
        activeBleCallback?.let { cb ->
            try {
                adapter?.bluetoothLeScanner?.stopScan(cb)
            } catch (_: SecurityException) {
            } catch (_: Throwable) {
            }
        }
        activeBleCallback = null
        unregisterReceiverSafely()
        _status.value = _status.value.copy(isDiscovering = false)
    }

    /**
     * Attempts to forget an OS-paired Bluetooth device where Android permits.
     * Never reports fake success: if OEM/API restricts programmatic removal,
     * returns false with an honest message directing the user to Android Settings.
     */
    @SuppressLint("MissingPermission")
    fun forgetPairedDevice(bluetoothAddress: String): Pair<Boolean, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasBluetoothConnectPermission(context)) {
            return false to "Bluetooth Connect permission is required to manage paired devices."
        }
        val adapter = getAdapter() ?: return false to "Bluetooth adapter unavailable."
        return try {
            val device = adapter.bondedDevices.orEmpty().firstOrNull {
                it.address.equals(bluetoothAddress, ignoreCase = true)
            } ?: return false to "Device is not currently paired in Android Bluetooth settings."

            val removeBondMethod = device.javaClass.getMethod("removeBond")
            val ok = removeBondMethod.invoke(device) as? Boolean ?: false
            if (ok) {
                true to "Forget request sent to Android Bluetooth service."
            } else {
                false to "Android denied forgetting this device. Please unpair it in system Bluetooth Settings."
            }
        } catch (_: SecurityException) {
            false to "Permission denied by OS. Unpair inside Android Bluetooth Settings."
        } catch (_: Throwable) {
            false to "Unpairing programmatically is restricted on this Android version. Open system Bluetooth Settings to forget the device."
        }
    }

    override suspend fun startDiscovery() {
        inspectStatus()
    }

    override suspend fun stopDiscovery() {
        stopLiveDiscovery()
    }

    fun release() {
        stopLiveDiscovery()
    }

    @SuppressLint("MissingPermission")
    private fun toUnifiedBluetoothDevice(
        device: BluetoothDevice,
        isBle: Boolean,
        isBonded: Boolean,
        rssi: Int?,
        seenMs: Long,
        adapterEnabled: Boolean,
    ): UnifiedDiscoveredDevice {
        val rawAddr = try {
            device.address
        } catch (_: SecurityException) {
            null
        }
        val rawName = try {
            device.name
        } catch (_: SecurityException) {
            null
        }
        val majorClass = try {
            device.bluetoothClass?.majorDeviceClass
        } catch (_: SecurityException) {
            null
        } catch (_: Throwable) {
            null
        }

        val idResult = DeviceIdentificationEngine.identifyBluetoothDevice(
            rawName = rawName,
            majorDeviceClass = majorClass,
            isBle = isBle,
        )
        val connState = connectionStateManager.resolveBluetoothConnectionState(
            adapterEnabled = adapterEnabled,
            isBonded = isBonded,
            isReportedConnected = false,
        )
        val addrKey = rawAddr?.takeIf { it.isNotBlank() } ?: "unknown_${rawName.orEmpty().hashCode()}"
        val sourceLabel = when {
            isBonded && isBle -> "Bluetooth Paired (BLE)"
            isBonded -> "Bluetooth Paired"
            isBle -> "BLE Scan"
            else -> "Bluetooth Classic Discovery"
        }
        val protocolLabel = if (isBle) "Bluetooth LE" else "Bluetooth Classic"
        val notes = buildList {
            if (isBonded) add("OS-paired device. Forgetting may require Android Bluetooth Settings on some devices.")
            else add("Unpaired nearby device. Pairing always requires explicit user consent.")
            if (rawName.isNullOrBlank()) add("Device did not broadcast a friendly name.")
        }

        return UnifiedDiscoveredDevice(
            id = "bt_${addrKey.replace(':', '_')}",
            dedupeKey = DeviceRepository.buildDedupeKey(
                bluetoothAddress = rawAddr,
                fallbackId = "bt_$addrKey",
            ),
            name = idResult.name,
            manufacturer = idResult.manufacturer,
            model = idResult.model,
            category = idResult.category,
            connectionType = if (isBle) DiscoveryConnectionType.BLE else DiscoveryConnectionType.BLUETOOTH,
            ipAddress = null,
            macAddress = rawAddr?.takeIf { it.isNotBlank() && it != "02:00:00:00:00:00" },
            bluetoothAddress = rawAddr,
            discoverySources = listOf(sourceLabel),
            pairingState = if (isBonded) DiscoveryPairingState.PAIRED else DiscoveryPairingState.PAIRING_REQUIRED,
            connectionState = connState,
            lastSeenMs = seenMs,
            protocols = listOf(protocolLabel),
            verifiedCapabilities = idResult.verifiedCapabilities,
            signalDbm = rssi,
            isPaired = isBonded,
            canForgetPaired = isBonded && !rawAddr.isNullOrBlank(),
            notes = notes,
        )
    }

    private fun getAdapter(): BluetoothAdapter? {
        return (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    }

    private fun unregisterReceiverSafely() {
        val r = discoveryReceiver
        if (receiverRegistered && r != null) {
            try {
                context.unregisterReceiver(r)
            } catch (_: IllegalArgumentException) {
            } catch (_: Throwable) {
            }
        }
        receiverRegistered = false
        discoveryReceiver = null
    }

    private fun getParcelableBluetoothDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    companion object {
        @SuppressLint("InlinedApi")
        fun requiredRuntimePermissionsForDiscovery(sdkInt: Int = Build.VERSION.SDK_INT): List<String> {
            return if (sdkInt >= Build.VERSION_CODES.S) {
                buildList {
                    add(Manifest.permission.BLUETOOTH_SCAN)
                    add(Manifest.permission.BLUETOOTH_CONNECT)
                    if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
                        add(Manifest.permission.NEARBY_WIFI_DEVICES)
                    }
                }
            } else {
                listOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }

        fun hasBluetoothScanPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
            } else true
        }

        fun hasBluetoothConnectPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            } else true
        }
    }
}
