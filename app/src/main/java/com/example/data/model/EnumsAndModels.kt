package com.example.data.model

import androidx.compose.runtime.Immutable

enum class DeviceCategory(val label: String) {
    ENTERTAINMENT("Entertainment"),
    CLIMATE("Climate"),
    LIGHTING("Lighting"),
    APPLIANCES("Appliances"),
    SECURITY("Security"),
    OTHER("Other")
}

enum class CompatibilityStatus(val displayLabel: String) {
    TESTED_SUPPORTED("Tested and Supported"),
    LIMITED_SUPPORT("Limited Support"),
    UNVERIFIED("Unverified"),
    NOT_SUPPORTED("Not Supported")
}

enum class TestingStatus(val displayLabel: String) {
    UNIT_TESTED("Protocol Unit-Tested"),
    PENDING_HARDWARE("Pending Physical Hardware"),
    LIMITED_API("OS/Bridge Restricted"),
    NOT_IMPLEMENTED("Hardware Unsupported")
}

enum class ProtocolType(val displayLabel: String, val requiresBridge: Boolean = false) {
    WIFI_MDNS("Wi-Fi / mDNS"),
    SSDP_UPNP("UPnP / SSDP"),
    BLUETOOTH("Bluetooth Classic"),
    BLE("Bluetooth LE"),
    INFRARED("Infrared (IR)"),
    EXTERNAL_IR("External IR Bridge", true),
    WINDOWS_RECEIVER("Windows PC Receiver"),
    ANDROID_COMPANION("Android Companion"),
    MATTER("Matter", true),
    THREAD("Thread", true),
    ZIGBEE("Zigbee Bridge", true),
    ZWAVE("Z-Wave Bridge", true),
    HDMI_CEC("HDMI-CEC Bridge", true),
    MANUFACTURER_API("Manufacturer API"),
    ETHERNET("Ethernet LAN")
}

enum class CommandStatus(val displayLabel: String) {
    SUBMITTED("Submitted"),
    SENT("Sent"),
    ACKNOWLEDGED("Acknowledged"),
    ACTION_CONFIRMED("Confirmed"),
    ACTION_FAILED("Failed")
}

enum class CommandSource(val label: String) {
    USER("Manual"),
    AI("Gemini AI"),
    LOCAL_AI("Offline Parser"),
    VOICE("Voice"),
    AUTOMATION("Automation"),
    MULTI_TASK("Multi-Device")
}

enum class PermissionScope(val key: String, val label: String, val isSensitive: Boolean = false) {
    VIEW("view", "View Device Status"),
    MEDIA("media", "Media & Playback"),
    VOLUME("volume", "Volume & Mute"),
    INPUT("input", "Mouse / Keyboard Input"),
    CLIMATE("climate", "Climate & Fan Control"),
    LIGHTING("lighting", "Lighting & Dimmer"),
    POWER("power", "Power & Sleep", true),
    CLIPBOARD("clipboard", "Clipboard Sharing", true),
    FILE_TRANSFER("file_transfer", "Authorized File Transfer", true),
    SCREEN_SHARE("screen_share", "Screen Sharing (Consent)", true),
    SECURITY_CONTROL("security_control", "Locks / Alarms / Garage", true),
    ADMIN("admin", "Admin & Pairing", true)
}

enum class PeerRole(val key: String, val label: String) {
    ANDROID_MAIN("main", "Android Main"),
    WINDOWS_RECEIVER("windows_receiver", "Windows PC Receiver"),
    ANDROID_COMPANION("android_companion", "Android Phone Companion"),
    WEB_DASHBOARD("web_dashboard", "Web Dashboard"),
    APPLIANCE("appliance", "Smart Device")
}

enum class UserRole(val key: String, val label: String) {
    OWNER("owner", "Owner (Full)"),
    FAMILY("family", "Family Member"),
    GUEST("guest", "Guest (Temporary)")
}

enum class AppLanguage(val code: String, val label: String, val nativeLabel: String, val isRtl: Boolean) {
    ENGLISH("en", "English", "English", false),
    URDU("ur", "Urdu", "اردو", true),
    PASHTO("ps", "Pashto", "پښتو", true);

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

enum class ExecutionMode(val key: String, val label: String) {
    PARALLEL("parallel", "Parallel"),
    SEQUENTIAL("sequential", "Sequential")
}

@Immutable
data class HardwareCapabilities(
    val hasIrEmitter: Boolean = false,
    val hasBluetooth: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val hasBle: Boolean = false,
    val hasWifi: Boolean = false,
    val isOnline: Boolean = false,
    val hasMicrophone: Boolean = false,
    val hasSpeechRecognizer: Boolean = false,
    val sdkInt: Int = 0
)

@Immutable
data class DiscoveredDevice(
    val id: String,
    val name: String,
    val protocol: ProtocolType,
    val address: String,
    val port: Int? = null,
    val role: PeerRole = PeerRole.APPLIANCE,
    val certHint: String? = null,
    val detail: String = "",
    val requiresPairingApproval: Boolean = true,
    val discoveredAtMs: Long = System.currentTimeMillis()
)

@Immutable
data class PairingChallenge(
    val targetDeviceName: String,
    val role: PeerRole,
    val pinCode: String,
    val nonce: String,
    val certFingerprint: String,
    val qrPayload: String,
    val expiresAtMs: Long,
    val requestedScopes: Set<PermissionScope>
)

@Immutable
data class CommandExecutionResult(
    val commandId: String,
    val deviceId: String,
    val deviceName: String,
    val action: String,
    val status: CommandStatus,
    val detail: String,
    val latencyMs: Long = 0L,
    val requiresUserConfirmation: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

@Immutable
data class PlannedCommand(
    val targetDeviceName: String,
    val action: String,
    val parameter: String = "",
    val rationale: String = "",
    val isSensitive: Boolean = false
)

@Immutable
data class AiPlanResult(
    val summary: String,
    val commands: List<PlannedCommand>,
    val usedFallbackEngine: Boolean = false,
    val modelUsed: String = "Local Offline Engine",
    val troubleshootingTip: String? = null
)

@Immutable
data class MultiTaskItem(
    val taskId: String,
    val label: String,
    val deviceId: String,
    val deviceName: String,
    val action: String,
    val parameter: String = "",
    val status: CommandStatus = CommandStatus.SUBMITTED,
    val resultDetail: String = "Queued",
    val attempts: Int = 0
)
