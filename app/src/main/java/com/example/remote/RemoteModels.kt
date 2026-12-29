package com.example.remote

import androidx.compose.runtime.Immutable
import com.example.data.model.CommandSource

/**
 * Phase 03 canonical remote-control device archetypes.
 */
enum class RemoteArchetype(val displayName: String) {
    TV("TV / Media Box"),
    AC("Air Conditioner"),
    FAN("Fan"),
    PC("PC / Laptop"),
    SMART_HOME("Smart Home"),
    UNKNOWN("Device")
}

/**
 * Smart-home sub-classification so only verified category controls are surfaced.
 */
enum class SmartHomeSubtype(val displayName: String) {
    BULB("Smart Light / Bulb"),
    PLUG("Smart Plug"),
    SWITCH("Smart Switch"),
    SPEAKER("Smart Speaker"),
    SENSOR("Sensor / Telemetry"),
    IOT("Compatible IoT Device")
}

/**
 * Modular protocol adapter identifiers required in Phase 03.
 */
enum class RemoteProtocol(
    val id: String,
    val displayName: String,
    val requiresHardwareRadio: Boolean = false,
    val requiresExternalBridge: Boolean = false,
    val requiresExplicitPairing: Boolean = true,
    val encryptedByDefault: Boolean = false
) {
    INFRARED("infrared", "Infrared (IR)", requiresHardwareRadio = true, requiresExplicitPairing = false),
    WIFI("wifi", "Wi-Fi", requiresHardwareRadio = true, encryptedByDefault = true),
    LAN("lan", "Local LAN", requiresHardwareRadio = true, encryptedByDefault = true),
    HTTP_HTTPS("http_https", "HTTP / HTTPS API", encryptedByDefault = true),
    WEBSOCKET("websocket", "WebSocket (WSS)", encryptedByDefault = true),
    UPNP("upnp", "UPnP"),
    SSDP("ssdp", "SSDP"),
    MDNS("mdns", "mDNS / NSD"),
    BLUETOOTH_CLASSIC("bluetooth_classic", "Bluetooth Classic", requiresHardwareRadio = true),
    BLUETOOTH_LE("bluetooth_le", "Bluetooth LE", requiresHardwareRadio = true),
    MANUFACTURER_SDK("manufacturer_sdk", "Manufacturer SDK / API", requiresExternalBridge = false, encryptedByDefault = true)
}

enum class ProtocolAdapterStatus(val label: String) {
    READY("Ready"),
    PAIRING_REQUIRED("Pairing Required"),
    PERMISSION_REQUIRED("Permission Required"),
    HARDWARE_UNAVAILABLE("Hardware Unavailable"),
    EXTERNAL_HUB_REQUIRED("External IR Hub Required"),
    BRIDGE_REQUIRED("Bridge Hub Required"),
    OFFLINE("Offline")
}

@Immutable
data class ProtocolAdapterDescriptor(
    val protocol: RemoteProtocol,
    val status: ProtocolAdapterStatus,
    val isAvailable: Boolean,
    val requiresAuthOrPairing: Boolean,
    val detail: String,
    val securityNote: String
)

@Immutable
data class IrHardwareStatus(
    val hasIrEmitter: Boolean,
    val statusLabel: String,
    val guidance: String,
    val carrierFrequenciesHz: List<Int> = emptyList(),
    val requiresExternalHub: Boolean = !hasIrEmitter
)

@Immutable
data class RemoteDeviceRecord(
    val deviceId: String,
    val name: String,
    val brand: String,
    val model: String,
    val archetype: RemoteArchetype,
    val smartHomeSubtype: SmartHomeSubtype? = null,
    val connectionTypeLabel: String,
    val supportedProtocols: List<RemoteProtocol>,
    val verifiedCommands: List<String>,
    val connectionStateLabel: String,
    val isOnline: Boolean,
    val isPaired: Boolean,
    val isAuthorized: Boolean,
    val isFavorite: Boolean,
    val isSensitive: Boolean,
    val lastConnectionTimeMs: Long,
    val address: String,
    val isUnsupported: Boolean = false
)

@Immutable
data class ActiveRemoteSession(
    val deviceId: String,
    val deviceName: String,
    val protocol: RemoteProtocol,
    val connectedAtMs: Long,
    val isEncrypted: Boolean,
    val scopes: Set<String> = emptySet()
)

enum class RemoteOutcomeStatus(val displayLabel: String) {
    SENT("Sent"),
    CONFIRMED("Confirmed"),
    FAILED("Failed"),
    CONFIRMATION_REQUIRED("Confirmation Required"),
    UNSUPPORTED("Unsupported"),
    PERMISSION_DENIED("Permission Denied"),
    PAIRING_REQUIRED("Pairing Required"),
    DEVICE_OFFLINE("Device Offline"),
    DISCONNECTED("Disconnected")
}

@Immutable
data class RemoteCommandRequest(
    val deviceId: String,
    val commandKey: String,
    val parameter: String = "",
    val source: CommandSource = CommandSource.USER,
    val userConfirmed: Boolean = false,
    val permissionGranted: Boolean = true,
    val isAiInitiated: Boolean = false
)

@Immutable
data class RemoteCommandOutcome(
    val commandId: String,
    val deviceId: String,
    val deviceName: String,
    val commandKey: String,
    val parameter: String,
    val protocolUsed: RemoteProtocol?,
    val status: RemoteOutcomeStatus,
    val message: String,
    val latencyMs: Long = 0L,
    val requiresConfirmation: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

@Immutable
data class AiRemoteIntent(
    val rawPrompt: String,
    val targetDeviceId: String? = null,
    val targetDeviceName: String? = null,
    val commandKey: String,
    val parameter: String = ""
)

@Immutable
data class AiValidationStep(
    val step: Int,
    val title: String,
    val passed: Boolean,
    val detail: String
)

@Immutable
data class AiRemoteValidationResult(
    val intent: AiRemoteIntent,
    val resolvedDeviceId: String?,
    val resolvedDeviceName: String?,
    val allowed: Boolean,
    val requiresConfirmation: Boolean,
    val steps: List<AiValidationStep>,
    val summary: String,
    val outcome: RemoteCommandOutcome? = null
)
