package com.example.engine

import com.example.data.local.DeviceEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.CompatibilityStatus
import com.example.data.model.ConnectionProviderInfo
import com.example.data.model.DeviceApiEndpointSummary
import com.example.data.model.DeviceControlType
import com.example.data.model.DeviceLiveStatus
import com.example.data.model.HardwareCapabilities
import com.example.data.model.ProtocolType
import com.example.data.model.WifiLiveDevice

/**
 * Modular interface for every remote-control transport provider.
 * Providers report honest hardware/OS/auth availability without bypassing pairing or permissions.
 */
interface DeviceConnectionProvider {
    val info: ConnectionProviderInfo
    fun canAttemptConnection(device: DeviceEntity, hardware: HardwareCapabilities): Boolean
    fun describeRequirement(device: DeviceEntity, hardware: HardwareCapabilities): String
}

class IrConnectionProvider(hardware: HardwareCapabilities) : DeviceConnectionProvider {
    override val info = ConnectionProviderInfo(
        id = "provider_ir",
        name = "Infrared (IR)",
        protocol = ProtocolType.INFRARED,
        available = hardware.hasIrEmitter,
        statusLabel = if (hardware.hasIrEmitter) "Available" else "External IR Hub Required",
        requirementNote = if (hardware.hasIrEmitter) {
            "Built-in 38kHz IR blaster ready (one-way line-of-sight; no hardware ack)."
        } else {
            "Phone lacks an IR emitter. Pair a USB-C or Wi-Fi IR hub to control IR TVs, fans, or ACs."
        }
    )

    override fun canAttemptConnection(device: DeviceEntity, hardware: HardwareCapabilities): Boolean =
        hardware.hasIrEmitter && device.compatStatus != CompatibilityStatus.NOT_SUPPORTED.name

    override fun describeRequirement(device: DeviceEntity, hardware: HardwareCapabilities): String =
        info.requirementNote
}

class WifiLocalConnectionProvider(hardware: HardwareCapabilities) : DeviceConnectionProvider {
    override val info = ConnectionProviderInfo(
        id = "provider_wifi_mdns",
        name = "Wi-Fi / mDNS Local LAN",
        protocol = ProtocolType.WIFI_MDNS,
        available = hardware.hasWifi,
        statusLabel = if (hardware.hasWifi) "Available" else "Offline",
        requirementNote = "Same authorized Wi-Fi subnet + device pairing/PIN approval."
    )

    override fun canAttemptConnection(device: DeviceEntity, hardware: HardwareCapabilities): Boolean =
        hardware.hasWifi && device.isPaired && device.address.contains(":")

    override fun describeRequirement(device: DeviceEntity, hardware: HardwareCapabilities): String =
        when {
            !hardware.hasWifi -> "Connect to the authorized Wi-Fi network first."
            !device.isPaired -> "Pairing approval required on target device before control."
            else -> "Ready over local Wi-Fi when device is reachable."
        }
}

class SsdpUpnpConnectionProvider(hardware: HardwareCapabilities) : DeviceConnectionProvider {
    override val info = ConnectionProviderInfo(
        id = "provider_ssdp",
        name = "UPnP / SSDP Discovery",
        protocol = ProtocolType.SSDP_UPNP,
        available = hardware.hasWifi,
        statusLabel = if (hardware.hasWifi) "Available" else "Offline",
        requirementNote = "Discovers TVs and media renderers on LAN; control requires explicit pairing."
    )

    override fun canAttemptConnection(device: DeviceEntity, hardware: HardwareCapabilities): Boolean =
        hardware.hasWifi && device.isPaired

    override fun describeRequirement(device: DeviceEntity, hardware: HardwareCapabilities): String =
        if (device.isPaired) "UPnP endpoint paired on LAN." else "Discovered via SSDP — pair before sending commands."
}

class BluetoothConnectionProvider(hardware: HardwareCapabilities) : DeviceConnectionProvider {
    override val info = ConnectionProviderInfo(
        id = "provider_bt",
        name = "Bluetooth / BLE",
        protocol = ProtocolType.BLUETOOTH,
        available = hardware.hasBluetooth && hardware.isBluetoothEnabled,
        statusLabel = when {
            !hardware.hasBluetooth -> "Unavailable"
            !hardware.isBluetoothEnabled -> "Permission Required"
            else -> "Available"
        },
        requirementNote = "Requires Bluetooth enabled and OS-level device pairing."
    )

    override fun canAttemptConnection(device: DeviceEntity, hardware: HardwareCapabilities): Boolean =
        hardware.hasBluetooth && hardware.isBluetoothEnabled && device.isPaired

    override fun describeRequirement(device: DeviceEntity, hardware: HardwareCapabilities): String =
        when {
            !hardware.hasBluetooth -> "Bluetooth hardware not reported."
            !hardware.isBluetoothEnabled -> "Enable Bluetooth in system settings."
            !device.isPaired -> "Pair this device in Android Bluetooth settings first."
            else -> "OS-paired Bluetooth channel available."
        }
}

class WindowsReceiverConnectionProvider(hardware: HardwareCapabilities) : DeviceConnectionProvider {
    override val info = ConnectionProviderInfo(
        id = "provider_windows_receiver",
        name = "Authorized Windows Receiver",
        protocol = ProtocolType.WINDOWS_RECEIVER,
        available = hardware.hasWifi,
        statusLabel = if (hardware.hasWifi) "Available" else "Offline",
        requirementNote = "WSS + TLS fingerprint + 6-digit PIN + HMAC-SHA256 scoped session."
    )

    override fun canAttemptConnection(device: DeviceEntity, hardware: HardwareCapabilities): Boolean =
        hardware.hasWifi && device.isPaired && device.isOnline && device.address.contains(":")

    override fun describeRequirement(device: DeviceEntity, hardware: HardwareCapabilities): String =
        when {
            !hardware.hasWifi -> "Connect phone and PC to the same authorized LAN."
            !device.isPaired -> "Enter the 6-digit PIN shown in the Windows Receiver app."
            !device.isOnline -> "Start the Windows Receiver service on your PC."
            else -> "Authenticated WSS session ready."
        }
}

class ManufacturerApiConnectionProvider : DeviceConnectionProvider {
    override val info = ConnectionProviderInfo(
        id = "provider_vendor_api",
        name = "Manufacturer Local/Cloud API",
        protocol = ProtocolType.MANUFACTURER_API,
        available = false,
        statusLabel = "Permission Required",
        requirementNote = "Requires owner-configured vendor credentials/token; never bypassed."
    )

    override fun canAttemptConnection(device: DeviceEntity, hardware: HardwareCapabilities): Boolean = false

    override fun describeRequirement(device: DeviceEntity, hardware: HardwareCapabilities): String =
        "Configure the official vendor integration or local token before controlling ${device.name}."
}

class SmartHomeHubConnectionProvider(private val protocol: ProtocolType) : DeviceConnectionProvider {
    override val info = ConnectionProviderInfo(
        id = "provider_hub_${protocol.name.lowercase()}",
        name = "${protocol.displayLabel} Bridge",
        protocol = protocol,
        available = false,
        statusLabel = "Permission Required",
        requirementNote = "Requires a paired external ${protocol.displayLabel} hub/border router on LAN."
    )

    override fun canAttemptConnection(device: DeviceEntity, hardware: HardwareCapabilities): Boolean = false

    override fun describeRequirement(device: DeviceEntity, hardware: HardwareCapabilities): String =
        "External ${protocol.displayLabel} bridge hardware is required to control ${device.name}."
}

class UniversalConnectionEngine(hardware: HardwareCapabilities) {
    val providers: List<DeviceConnectionProvider> = listOf(
        WindowsReceiverConnectionProvider(hardware),
        WifiLocalConnectionProvider(hardware),
        SsdpUpnpConnectionProvider(hardware),
        BluetoothConnectionProvider(hardware),
        IrConnectionProvider(hardware),
        ManufacturerApiConnectionProvider(),
        SmartHomeHubConnectionProvider(ProtocolType.MATTER),
        SmartHomeHubConnectionProvider(ProtocolType.ZIGBEE),
        SmartHomeHubConnectionProvider(ProtocolType.ZWAVE),
        SmartHomeHubConnectionProvider(ProtocolType.THREAD)
    )

    fun providerFor(protocolName: String): DeviceConnectionProvider {
        val protocol = ProtocolType.entries.firstOrNull { it.name == protocolName } ?: ProtocolType.WIFI_MDNS
        return providers.firstOrNull { it.info.protocol == protocol }
            ?: WifiLocalConnectionProvider(HardwareCapabilities())
    }
}

/**
 * Classifies registered devices into clean adaptive remote archetypes.
 */
object DeviceControlClassifier {
    fun classify(device: DeviceEntity): DeviceControlType {
        val blob = "${device.name} ${device.model} ${device.brand} ${device.profileId} ${device.category}".lowercase()
        return when {
            device.protocol == ProtocolType.WINDOWS_RECEIVER.name && "laptop" in blob -> DeviceControlType.LAPTOP
            device.protocol == ProtocolType.WINDOWS_RECEIVER.name || "desktop" in blob || "windows pc" in blob || "workstation" in blob ->
                DeviceControlType.DESKTOP_PC
            device.protocol == ProtocolType.ANDROID_COMPANION.name || "companion" in blob -> DeviceControlType.COMPANION
            "fan" in blob -> DeviceControlType.FAN
            "ac" in blob || "air conditioner" in blob || "thermostat" in blob || "hvac" in blob || "split" in blob ->
                DeviceControlType.AIR_CONDITIONER
            "speaker" in blob || "soundbar" in blob || "audio" in blob || "bose" in blob || "jbl" in blob ->
                DeviceControlType.SPEAKER
            device.category == "LIGHTING" || "light" in blob || "bulb" in blob || "hue" in blob || "lamp" in blob ->
                DeviceControlType.LIGHT
            device.category == "SECURITY" || "lock" in blob || "alarm" in blob || "camera" in blob ->
                DeviceControlType.SECURITY
            "laptop" in blob || "notebook" in blob || "macbook" in blob -> DeviceControlType.LAPTOP
            "tv" in blob || "television" in blob || "oled" in blob || "qled" in blob || "projector" in blob ||
                device.category == "ENTERTAINMENT" -> DeviceControlType.SMART_TV
            else -> DeviceControlType.OTHER
        }
    }

    fun supportedActionsFor(device: DeviceEntity): List<String> =
        device.supportedCommandsCsv.split(",")
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }
            .distinct()
}

/**
 * Computes honest, consistent live status labels across every surface.
 */
object DeviceStatusResolver {
    fun resolve(
        device: DeviceEntity,
        hardware: HardwareCapabilities,
        activeSession: TrustedSessionEntity?
    ): DeviceLiveStatus {
        val sessionValid = activeSession != null &&
            activeSession.isActive &&
            activeSession.expiresAt > System.currentTimeMillis()
        val protocol = ProtocolType.entries.firstOrNull { it.name == device.protocol } ?: ProtocolType.WIFI_MDNS
        return when {
            device.compatStatus == CompatibilityStatus.NOT_SUPPORTED.name -> DeviceLiveStatus.UNKNOWN
            protocol == ProtocolType.INFRARED && !hardware.hasIrEmitter -> DeviceLiveStatus.PERMISSION_REQUIRED
            protocol.requiresBridge && !device.isPaired -> DeviceLiveStatus.PERMISSION_REQUIRED
            protocol == ProtocolType.MANUFACTURER_API && !device.isPaired -> DeviceLiveStatus.PERMISSION_REQUIRED
            device.isOnline && device.isPaired && sessionValid -> DeviceLiveStatus.CONTROL_READY
            device.isOnline && device.isPaired -> DeviceLiveStatus.CONNECTED
            device.isOnline && !device.isPaired -> DeviceLiveStatus.AVAILABLE
            protocol == ProtocolType.INFRARED && hardware.hasIrEmitter -> DeviceLiveStatus.COMPATIBLE
            device.address.startsWith("10.") ||
                device.address.startsWith("192.168.") ||
                device.address.startsWith("172.") -> DeviceLiveStatus.DISCOVERED
            device.connectionState.equals("OFFLINE", ignoreCase = true) ||
                device.connectionState.equals("DISCONNECTED", ignoreCase = true) -> DeviceLiveStatus.OFFLINE
            else -> DeviceLiveStatus.UNKNOWN
        }
    }
}

/**
 * Ensures device API details never leak secrets, tokens, passwords, or private keys.
 */
object SafeEndpointInspector {
    private val SENSITIVE_KEY_REGEX = Regex(
        "(?i)(password|passwd|secret|token|apikey|api_key|private[_-]?key|authorization|cookie|bearer)"
    )

    fun sanitizeText(raw: String): String {
        if (raw.isBlank()) return raw
        if (SENSITIVE_KEY_REGEX.containsMatchIn(raw)) {
            return "[Redacted — sensitive credential omitted]"
        }
        return raw
    }

    fun endpointsFor(device: WifiLiveDevice): List<DeviceApiEndpointSummary> {
        val base = device.ipAddress
        val endpoints = mutableListOf<DeviceApiEndpointSummary>()
        device.openPorts.sorted().forEach { port ->
            val summary = when (port) {
                8443 -> DeviceApiEndpointSummary(
                    scheme = "wss://",
                    endpoint = sanitizeText("$base:$port"),
                    authMethod = "TLS + 6-digit PIN + HMAC-SHA256",
                    notes = "Authorized All In One Remote Receiver channel"
                )
                8444 -> DeviceApiEndpointSummary(
                    scheme = "https://",
                    endpoint = sanitizeText("$base:$port"),
                    authMethod = "HTTPS Session",
                    notes = "Web Dashboard management endpoint"
                )
                443 -> DeviceApiEndpointSummary(
                    scheme = "https://",
                    endpoint = sanitizeText("$base:$port"),
                    authMethod = "TLS",
                    notes = "Encrypted local service endpoint"
                )
                80, 8080 -> DeviceApiEndpointSummary(
                    scheme = "http://",
                    endpoint = sanitizeText("$base:$port"),
                    authMethod = "Unverified / Local Only",
                    notes = "Read-only info probe; verify device auth before pairing"
                )
                8001, 8002 -> DeviceApiEndpointSummary(
                    scheme = if (port == 8002) "wss://" else "ws://",
                    endpoint = sanitizeText("$base:$port"),
                    authMethod = "On-TV Approval Prompt",
                    notes = "Possible Smart TV local WebSocket endpoint"
                )
                else -> DeviceApiEndpointSummary(
                    scheme = "tcp://",
                    endpoint = sanitizeText("$base:$port"),
                    authMethod = "Unverified",
                    notes = "Open local service port detected during authorized scan"
                )
            }
            endpoints.add(summary)
        }
        return endpoints
    }
}
