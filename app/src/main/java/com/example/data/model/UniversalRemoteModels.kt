package com.example.data.model

import androidx.compose.runtime.Immutable

/**
 * Adaptive control surface classification for the Universal Remote home screen.
 * Each category renders strictly the controls verified in the device's supported commands.
 */
enum class DeviceControlType(val label: String, val shortLabel: String) {
    SMART_TV("Smart TV", "TV"),
    FAN("Compatible Fan", "Fan"),
    AIR_CONDITIONER("Air Conditioner", "AC"),
    DESKTOP_PC("Desktop PC", "PC"),
    LAPTOP("Laptop", "Laptop"),
    SPEAKER("Smart Speaker", "Audio"),
    LIGHT("Smart Light", "Lights"),
    SECURITY("Security", "Lock"),
    COMPANION("Phone Companion", "Phone"),
    OTHER("Other Device", "Other")
}

/**
 * Honest live device status labels shared across Remote, Devices, AI tools, and Details.
 * Never claims Connected or Control Ready without verified transport and pairing state.
 */
enum class DeviceLiveStatus(val label: String) {
    CONNECTED("Connected"),
    CONTROL_READY("Control Ready"),
    AVAILABLE("Available"),
    DISCOVERED("Discovered"),
    COMPATIBLE("Compatible"),
    PERMISSION_REQUIRED("Permission Required"),
    OFFLINE("Offline"),
    UNKNOWN("Unknown")
}

enum class AiOverlayMode {
    COLLAPSED,
    COMPACT,
    EXPANDED
}

enum class ChatRole {
    USER,
    ASSISTANT,
    TOOL,
    SYSTEM
}

@Immutable
data class ChatAttachment(
    val id: String,
    val displayName: String,
    val mimeType: String = "image/jpeg",
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val byteSize: Long = 0L,
    val localUriString: String? = null
)

@Immutable
data class AiToolCall(
    val id: String,
    val toolName: String,
    val target: String = "",
    val action: String = "",
    val parameter: String = "",
    val reason: String = ""
)

@Immutable
data class AiToolResult(
    val toolName: String,
    val succeeded: Boolean,
    val summary: String,
    val requiresUserConfirmation: Boolean = false,
    val details: List<String> = emptyList()
)

@Immutable
data class ChatMessage(
    val id: String,
    val role: ChatRole,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val modelLabel: String? = null,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val attachment: ChatAttachment? = null,
    val toolResults: List<AiToolResult> = emptyList(),
    val proposedCommands: List<PlannedCommand> = emptyList(),
    val troubleshootingTip: String? = null
)

@Immutable
data class ConnectionProviderInfo(
    val id: String,
    val name: String,
    val protocol: ProtocolType,
    val available: Boolean,
    val statusLabel: String,
    val requirementNote: String
)

@Immutable
data class DeviceApiEndpointSummary(
    val scheme: String,
    val endpoint: String,
    val authMethod: String,
    val notes: String
)
