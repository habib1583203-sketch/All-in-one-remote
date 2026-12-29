package com.example.intelligence

import com.example.data.local.DeviceEntity
import com.example.data.model.HardwareCapabilities
import com.example.remote.IrProfileManager
import com.example.remote.RemoteProtocol

/**
 * Phase 07 Modular Driver / Plugin Architecture.
 * Drivers run strictly within explicit permission and capability boundaries.
 * Untrusted or dynamically loaded external code is NEVER permitted.
 */
data class DriverCommandRequest(
    val deviceId: String,
    val commandKey: String,
    val parameter: String = "",
    val isAuthorized: Boolean,
    val permissionsGranted: Boolean,
    val userConfirmed: Boolean = false
)

data class DriverCommandResult(
    val executed: Boolean,
    val confirmed: Boolean,
    val message: String,
    val errorCode: String? = null
)

interface DeviceDriver {
    val driverId: String
    val driverName: String
    val version: String
    val manufacturer: String
    val categories: Set<IntelligenceCategory>
    val supportedProtocols: Set<RemoteProtocol>
    val supportedCapabilities: Set<String>
    val minAppVersionCode: Int
    val requiredPermissions: List<String>
    val integrationTier: IntegrationTier
    val knownLimitations: String
    val isBuiltIn: Boolean get() = true
    val isMockDriver: Boolean get() = false

    val lifecycleState: DriverLifecycleState
    val healthStatus: DriverHealthStatus

    fun initialize(hardware: HardwareCapabilities): Result<Unit>
    fun connect(device: DeviceEntity, isAuthorized: Boolean): Result<Unit>
    fun disconnect(deviceId: String)
    fun shutdown()
    fun validateCapability(commandKey: String): Boolean
    suspend fun executeCommand(request: DriverCommandRequest): DriverCommandResult
}

data class RegisteredDriverEntry(
    val driver: DeviceDriver,
    val enabled: Boolean,
    val installedTrusted: Boolean,
    val lastError: String? = null
)

/**
 * Thread-safe, permission-bounded driver registry.
 * Blocks untrusted drivers, enforces minimum app version compatibility,
 * prevents mock drivers from executing automatically in production,
 * and supports safe disable / uninstall without crashing.
 */
class DriverRegistry(
    private val appVersionCode: Int = 1,
    private val allowMockDrivers: Boolean = false
) {
    private val lock = Any()
    private val entries = LinkedHashMap<String, RegisteredDriverEntry>()

    fun register(
        driver: DeviceDriver,
        isTrustedSource: Boolean = driver.isBuiltIn
    ): Result<Unit> {
        synchronized(lock) {
            if (!isTrustedSource) {
                return Result.failure(SecurityException("Untrusted driver '${driver.driverId}' rejected. Automatic execution of external code is blocked."))
            }
            if (driver.driverId.isBlank() || !driver.driverId.matches(Regex("^[a-zA-Z0-9_\\-]{3,64}$"))) {
                return Result.failure(IllegalArgumentException("Invalid driver ID '${driver.driverId}'."))
            }
            if (driver.minAppVersionCode > appVersionCode) {
                return Result.failure(
                    IllegalStateException(
                        "Driver '${driver.driverName}' requires app versionCode ${driver.minAppVersionCode} (installed: $appVersionCode)."
                    )
                )
            }
            if (driver.isMockDriver && !allowMockDrivers) {
                return Result.failure(
                    SecurityException("Mock driver '${driver.driverId}' cannot register in production mode.")
                )
            }
            entries[driver.driverId] = RegisteredDriverEntry(
                driver = driver,
                enabled = true,
                installedTrusted = true
            )
            return Result.success(Unit)
        }
    }

    fun setEnabled(driverId: String, enabled: Boolean): Boolean {
        synchronized(lock) {
            val current = entries[driverId] ?: return false
            if (!enabled) {
                runCatching { current.driver.shutdown() }
            }
            entries[driverId] = current.copy(enabled = enabled)
            return true
        }
    }

    fun uninstall(driverId: String): Boolean {
        synchronized(lock) {
            val removed = entries.remove(driverId) ?: return false
            runCatching { removed.driver.shutdown() }
            return true
        }
    }

    fun isEnabled(driverId: String): Boolean =
        synchronized(lock) { entries[driverId]?.enabled == true }

    fun getEntry(driverId: String): RegisteredDriverEntry? =
        synchronized(lock) { entries[driverId] }

    fun listEntries(): List<RegisteredDriverEntry> =
        synchronized(lock) { entries.values.toList() }

    fun findBestDriver(
        protocol: RemoteProtocol,
        category: IntelligenceCategory
    ): RegisteredDriverEntry? {
        synchronized(lock) {
            val candidates = entries.values.filter { it.enabled && protocol in it.driver.supportedProtocols }
            if (candidates.isEmpty()) return null
            return candidates.firstOrNull { category in it.driver.categories }
                ?: candidates.firstOrNull()
        }
    }

    fun shutdownAll() {
        synchronized(lock) {
            entries.values.forEach { runCatching { it.driver.shutdown() } }
        }
    }

    companion object {
        fun createDefaultBuiltIn(appVersionCode: Int = 1): DriverRegistry {
            val registry = DriverRegistry(appVersionCode = appVersionCode, allowMockDrivers = false)
            registry.register(WindowsReceiverDriver())
            registry.register(AndroidCompanionDriver())
            registry.register(InfraredNecDriver())
            registry.register(LocalLanProtocolDriver())
            registry.register(BluetoothProtocolDriver())
            registry.register(ManufacturerApiProfileDriver())
            return registry
        }
    }
}

/** Built-in abstract base minimizing boilerplate and enforcing honest state transitions. */
abstract class BaseBuiltInDriver : DeviceDriver {
    protected var state: DriverLifecycleState = DriverLifecycleState.REGISTERED
    protected var health: DriverHealthStatus = DriverHealthStatus.DEGRADED
    protected val connectedDevices = LinkedHashSet<String>()

    override val lifecycleState: DriverLifecycleState get() = state
    override val healthStatus: DriverHealthStatus get() = health

    override fun disconnect(deviceId: String) {
        connectedDevices.remove(deviceId)
        if (connectedDevices.isEmpty() && state == DriverLifecycleState.CONNECTED) {
            state = DriverLifecycleState.DISCONNECTED
        }
    }

    override fun shutdown() {
        connectedDevices.clear()
        state = DriverLifecycleState.SHUTDOWN
    }

    override fun validateCapability(commandKey: String): Boolean {
        val norm = commandKey.trim().uppercase()
        return norm == "STATUS_READ" || norm == "DISCONNECT" || norm in supportedCapabilities
    }
}

class WindowsReceiverDriver : BaseBuiltInDriver() {
    override val driverId = "drv_windows_receiver"
    override val driverName = "Windows Receiver WSS Driver"
    override val version = "1.0.0"
    override val manufacturer = "All In One Remote"
    override val categories = setOf(IntelligenceCategory.WINDOWS_PC)
    override val supportedProtocols = setOf(RemoteProtocol.WEBSOCKET, RemoteProtocol.LAN, RemoteProtocol.WIFI)
    override val supportedCapabilities = setOf(
        "MOUSE_PAD", "KEYBOARD_TEXT", "PLAY_PAUSE", "NEXT", "PREV", "VOL_UP", "VOL_DOWN",
        "MUTE", "SLIDE_NEXT", "SLIDE_PREV", "CLIPBOARD_SYNC", "FILE_SEND", "SCREEN_SHARE", "LOCK_PC"
    )
    override val minAppVersionCode = 1
    override val requiredPermissions = listOf("INTERNET", "ACCESS_NETWORK_STATE")
    override val integrationTier = IntegrationTier.IMPLEMENTED_UNVERIFIED
    override val knownLimitations = "Windows .NET 8 receiver binary build and physical PC pairing test pending."

    override fun initialize(hardware: HardwareCapabilities): Result<Unit> {
        state = DriverLifecycleState.INITIALIZED
        health = if (hardware.hasWifi || hardware.isOnline) DriverHealthStatus.DEGRADED else DriverHealthStatus.UNAVAILABLE
        return Result.success(Unit)
    }

    override fun connect(device: DeviceEntity, isAuthorized: Boolean): Result<Unit> {
        if (!isAuthorized) return Result.failure(SecurityException("6-digit PIN & HMAC session authorization required."))
        connectedDevices.add(device.id)
        state = DriverLifecycleState.CONNECTED
        health = DriverHealthStatus.DEGRADED
        return Result.success(Unit)
    }

    override suspend fun executeCommand(request: DriverCommandRequest): DriverCommandResult {
        if (!request.isAuthorized) {
            return DriverCommandResult(false, false, "Authorization required before sending Windows Receiver command.", "AUTH_REQUIRED")
        }
        if (!validateCapability(request.commandKey)) {
            return DriverCommandResult(false, false, "Command '${request.commandKey}' unsupported by Windows Receiver driver.", "UNSUPPORTED_CMD")
        }
        return DriverCommandResult(false, false, "Route execution through active CompanionProtocolClient WSS session.", "DELEGATE_TO_TRANSPORT")
    }
}

class AndroidCompanionDriver : BaseBuiltInDriver() {
    override val driverId = "drv_android_companion"
    override val driverName = "Android Companion Driver"
    override val version = "1.0.0"
    override val manufacturer = "All In One Remote"
    override val categories = setOf(IntelligenceCategory.SMART_HOME, IntelligenceCategory.MEDIA_PLAYER)
    override val supportedProtocols = setOf(RemoteProtocol.WEBSOCKET)
    override val supportedCapabilities = setOf(
        "SCREEN_SHARE_CONSENT", "REMOTE_ASSIST", "CLIPBOARD_SYNC", "FILE_SEND", "SESSION_EXTEND"
    )
    override val minAppVersionCode = 1
    override val requiredPermissions = listOf("FOREGROUND_SERVICE_MEDIA_PROJECTION", "POST_NOTIFICATIONS")
    override val integrationTier = IntegrationTier.IMPLEMENTED_UNVERIFIED
    override val knownLimitations = "Requires second Android device and explicit MediaProjection user consent."

    override fun initialize(hardware: HardwareCapabilities): Result<Unit> {
        state = DriverLifecycleState.INITIALIZED
        health = if (hardware.hasWifi) DriverHealthStatus.DEGRADED else DriverHealthStatus.UNAVAILABLE
        return Result.success(Unit)
    }

    override fun connect(device: DeviceEntity, isAuthorized: Boolean): Result<Unit> {
        if (!isAuthorized) return Result.failure(SecurityException("Explicit owner consent required for Companion session."))
        connectedDevices.add(device.id)
        state = DriverLifecycleState.CONNECTED
        return Result.success(Unit)
    }

    override suspend fun executeCommand(request: DriverCommandRequest): DriverCommandResult =
        DriverCommandResult(false, false, "Requires active authenticated MediaProjection companion session.", "DELEGATE_TO_TRANSPORT")
}

class InfraredNecDriver : BaseBuiltInDriver() {
    override val driverId = "drv_infrared_nec"
    override val driverName = "Consumer IR (NEC/RC5) Driver"
    override val version = "1.0.0"
    override val manufacturer = "Universal IR Standard"
    override val categories = setOf(
        IntelligenceCategory.SMART_TV,
        IntelligenceCategory.AIR_CONDITIONER,
        IntelligenceCategory.FAN,
        IntelligenceCategory.PROJECTOR
    )
    override val supportedProtocols = setOf(RemoteProtocol.INFRARED)
    override val supportedCapabilities = setOf(
        "POWER", "VOL_UP", "VOL_DOWN", "MUTE", "CH_UP", "CH_DOWN", "UP", "DOWN",
        "LEFT", "RIGHT", "OK", "BACK", "INPUT", "MENU", "TEMP_UP", "TEMP_DOWN",
        "MODE_COOL", "MODE_HEAT", "MODE_DRY", "FAN_SPEED", "SWING", "TIMER", "TURBO", "LIGHT_TOGGLE"
    )
    override val minAppVersionCode = 1
    override val requiredPermissions = listOf("TRANSMIT_IR")
    override val integrationTier = IntegrationTier.IMPLEMENTED_UNVERIFIED
    override val knownLimitations = "Requires built-in IR blaster or external hub. One-way pulses cannot confirm receipt."

    override fun initialize(hardware: HardwareCapabilities): Result<Unit> {
        val status = IrProfileManager.inspect(hardware)
        state = DriverLifecycleState.INITIALIZED
        health = if (status.hasIrEmitter) DriverHealthStatus.DEGRADED else DriverHealthStatus.UNAVAILABLE
        return Result.success(Unit)
    }

    override fun connect(device: DeviceEntity, isAuthorized: Boolean): Result<Unit> {
        if (health == DriverHealthStatus.UNAVAILABLE) {
            return Result.failure(IllegalStateException(IrProfileManager.EXTERNAL_IR_HUB_GUIDANCE))
        }
        connectedDevices.add(device.id)
        state = DriverLifecycleState.CONNECTED
        return Result.success(Unit)
    }

    override suspend fun executeCommand(request: DriverCommandRequest): DriverCommandResult {
        if (health == DriverHealthStatus.UNAVAILABLE) {
            return DriverCommandResult(false, false, IrProfileManager.EXTERNAL_IR_HUB_GUIDANCE, "NO_IR_HARDWARE")
        }
        if (!validateCapability(request.commandKey)) {
            return DriverCommandResult(false, false, "Unsupported IR command '${request.commandKey}'.", "UNSUPPORTED_CMD")
        }
        return DriverCommandResult(false, false, "IR pulse requires ConsumerIrManager hardware dispatch.", "DELEGATE_TO_TRANSPORT")
    }
}

class LocalLanProtocolDriver : BaseBuiltInDriver() {
    override val driverId = "drv_local_lan"
    override val driverName = "Wi-Fi / LAN / mDNS / SSDP Driver"
    override val version = "1.0.0"
    override val manufacturer = "Local Network Standard"
    override val categories = setOf(
        IntelligenceCategory.SMART_TV,
        IntelligenceCategory.ANDROID_TV,
        IntelligenceCategory.GOOGLE_TV,
        IntelligenceCategory.STREAMING_DEVICE,
        IntelligenceCategory.SMART_HOME,
        IntelligenceCategory.NETWORK_DEVICE
    )
    override val supportedProtocols = setOf(
        RemoteProtocol.WIFI, RemoteProtocol.LAN, RemoteProtocol.MDNS,
        RemoteProtocol.SSDP, RemoteProtocol.UPNP, RemoteProtocol.HTTP_HTTPS
    )
    override val supportedCapabilities = setOf(
        "POWER", "VOL_UP", "VOL_DOWN", "MUTE", "CH_UP", "CH_DOWN", "UP", "DOWN",
        "LEFT", "RIGHT", "OK", "BACK", "HOME", "INPUT", "PLAY_PAUSE", "BRIGHTNESS_UP", "BRIGHTNESS_DOWN"
    )
    override val minAppVersionCode = 1
    override val requiredPermissions = listOf("INTERNET", "ACCESS_WIFI_STATE", "CHANGE_WIFI_MULTICAST_STATE")
    override val integrationTier = IntegrationTier.IMPLEMENTED_UNVERIFIED
    override val knownLimitations = "Discovery is implemented; device-specific remote control requires verified brand pairing/API."

    override fun initialize(hardware: HardwareCapabilities): Result<Unit> {
        state = DriverLifecycleState.INITIALIZED
        health = if (hardware.hasWifi) DriverHealthStatus.DEGRADED else DriverHealthStatus.UNAVAILABLE
        return Result.success(Unit)
    }

    override fun connect(device: DeviceEntity, isAuthorized: Boolean): Result<Unit> {
        if (!isAuthorized) return Result.failure(SecurityException("Explicit device pairing approval required on local LAN."))
        connectedDevices.add(device.id)
        state = DriverLifecycleState.CONNECTED
        return Result.success(Unit)
    }

    override suspend fun executeCommand(request: DriverCommandRequest): DriverCommandResult {
        if (!request.isAuthorized) {
            return DriverCommandResult(false, false, "Device not paired or authorized.", "AUTH_REQUIRED")
        }
        return DriverCommandResult(false, false, "Brand-specific control protocol not yet verified on physical device.", "UNVERIFIED_PROTOCOL")
    }
}

class BluetoothProtocolDriver : BaseBuiltInDriver() {
    override val driverId = "drv_bluetooth"
    override val driverName = "Bluetooth Classic & BLE Driver"
    override val version = "1.0.0"
    override val manufacturer = "Bluetooth SIG"
    override val categories = setOf(
        IntelligenceCategory.MEDIA_PLAYER,
        IntelligenceCategory.SMART_TV,
        IntelligenceCategory.SMART_HOME
    )
    override val supportedProtocols = setOf(RemoteProtocol.BLUETOOTH_CLASSIC, RemoteProtocol.BLUETOOTH_LE)
    override val supportedCapabilities = setOf("VOL_UP", "VOL_DOWN", "MUTE", "PLAY_PAUSE", "NEXT", "PREV", "INPUT")
    override val minAppVersionCode = 1
    override val requiredPermissions = listOf("BLUETOOTH_SCAN", "BLUETOOTH_CONNECT")
    override val integrationTier = IntegrationTier.IMPLEMENTED_UNVERIFIED
    override val knownLimitations = "Requires OS-level Bluetooth bonding and runtime permissions on Android 12+."

    override fun initialize(hardware: HardwareCapabilities): Result<Unit> {
        state = DriverLifecycleState.INITIALIZED
        health = when {
            !hardware.hasBluetooth && !hardware.hasBle -> DriverHealthStatus.UNAVAILABLE
            !hardware.isBluetoothEnabled -> DriverHealthStatus.DEGRADED
            else -> DriverHealthStatus.DEGRADED
        }
        return Result.success(Unit)
    }

    override fun connect(device: DeviceEntity, isAuthorized: Boolean): Result<Unit> {
        if (!isAuthorized) return Result.failure(SecurityException("OS Bluetooth bonding required."))
        connectedDevices.add(device.id)
        state = DriverLifecycleState.CONNECTED
        return Result.success(Unit)
    }

    override suspend fun executeCommand(request: DriverCommandRequest): DriverCommandResult =
        DriverCommandResult(false, false, "Bonded Bluetooth control awaits physical audio/HID hardware verification.", "UNVERIFIED_PROTOCOL")
}

class ManufacturerApiProfileDriver : BaseBuiltInDriver() {
    override val driverId = "drv_manufacturer_profile"
    override val driverName = "Manufacturer API / Bridge Profile"
    override val version = "0.9.0"
    override val manufacturer = "Multi-Vendor (Profile Only)"
    override val categories = setOf(
        IntelligenceCategory.SMART_HOME,
        IntelligenceCategory.AIR_CONDITIONER,
        IntelligenceCategory.SMART_TV
    )
    override val supportedProtocols = setOf(RemoteProtocol.MANUFACTURER_SDK)
    override val supportedCapabilities = setOf("STATUS_READ")
    override val minAppVersionCode = 1
    override val requiredPermissions = listOf("INTERNET")
    override val integrationTier = IntegrationTier.PROFILE_ONLY
    override val knownLimitations = "Profile definition only. Requires official manufacturer SDK, bridge hub, or authorized OAuth token."

    override fun initialize(hardware: HardwareCapabilities): Result<Unit> {
        state = DriverLifecycleState.INITIALIZED
        health = DriverHealthStatus.UNAVAILABLE
        return Result.success(Unit)
    }

    override fun connect(device: DeviceEntity, isAuthorized: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException("Manufacturer SDK / bridge integration is profile-only until configured."))

    override suspend fun executeCommand(request: DriverCommandRequest): DriverCommandResult =
        DriverCommandResult(false, false, "Profile-only integration: official SDK or bridge hardware not configured.", "PROFILE_ONLY")
}

/**
 * Deterministic mock driver strictly for automated unit/Robolectric tests.
 * Never registered in production registries and always tagged MOCK_ONLY.
 */
class MockDeviceDriver(
    override val driverId: String = "drv_mock_test",
    override val driverName: String = "Mock Test Driver",
    override val supportedProtocols: Set<RemoteProtocol> = setOf(RemoteProtocol.WIFI),
    override val supportedCapabilities: Set<String> = setOf("POWER", "VOL_UP", "VOL_DOWN"),
    private val shouldConfirm: Boolean = true,
    private val failNextConnect: Boolean = false,
    override val minAppVersionCode: Int = 1
) : BaseBuiltInDriver() {
    override val version = "0.0.1-mock"
    override val manufacturer = "Mock Lab"
    override val categories = setOf(IntelligenceCategory.SMART_TV, IntelligenceCategory.FAN)
    override val requiredPermissions = emptyList<String>()
    override val integrationTier = IntegrationTier.IMPLEMENTED_UNVERIFIED
    override val knownLimitations = "Simulated test driver only — does NOT control real hardware."
    override val isBuiltIn = false
    override val isMockDriver = true

    var initCount = 0
    var shutdownCount = 0
    val executedCommands = mutableListOf<String>()

    override fun initialize(hardware: HardwareCapabilities): Result<Unit> {
        initCount++
        state = DriverLifecycleState.INITIALIZED
        health = DriverHealthStatus.MOCK_ONLY
        return Result.success(Unit)
    }

    override fun connect(device: DeviceEntity, isAuthorized: Boolean): Result<Unit> {
        if (!isAuthorized) return Result.failure(SecurityException("Mock auth required"))
        if (failNextConnect) {
            state = DriverLifecycleState.FAILED
            health = DriverHealthStatus.ERROR
            return Result.failure(IllegalStateException("Simulated connection failure"))
        }
        connectedDevices.add(device.id)
        state = DriverLifecycleState.CONNECTED
        return Result.success(Unit)
    }

    override fun shutdown() {
        shutdownCount++
        super.shutdown()
    }

    override suspend fun executeCommand(request: DriverCommandRequest): DriverCommandResult {
        if (!request.permissionsGranted) {
            return DriverCommandResult(false, false, "Mock permission denied", "PERMISSION_DENIED")
        }
        if (!request.isAuthorized) {
            return DriverCommandResult(false, false, "Mock pairing/authorization required", "AUTH_REQUIRED")
        }
        if (!validateCapability(request.commandKey)) {
            return DriverCommandResult(false, false, "Unsupported command '${request.commandKey}'", "UNSUPPORTED_CMD")
        }
        executedCommands += "${request.deviceId}:${request.commandKey}"
        return DriverCommandResult(
            executed = true,
            confirmed = shouldConfirm,
            message = if (shouldConfirm) "Simulated command confirmed (mock driver)." else "Simulated command sent without confirmation (mock driver)."
        )
    }
}
