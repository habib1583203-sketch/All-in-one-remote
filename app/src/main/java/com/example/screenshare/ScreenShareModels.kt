package com.example.screenshare

import androidx.compose.runtime.Immutable

/**
 * Phase 04 — Screen Sharing & Companion Receivers domain models.
 */
enum class ScreenShareRole(val label: String) {
    SENDER("Sender (Share this screen)"),
    RECEIVER("Receiver (View compatible peer)"),
    UNASSIGNED("Not Selected")
}

enum class ReceiverPlatform(val displayName: String) {
    ANDROID_COMPANION("Android Companion"),
    WINDOWS_RECEIVER("Windows PC Receiver"),
    BROWSER_DASHBOARD("Web Dashboard (Browser)")
}

enum class ReceiverCompatibility(val badgeLabel: String) {
    SUPPORTED_WITH_COMPANION("Android-to-Android H.264 Ready"),
    SESSION_CONTROL_ONLY("Windows Video Protocol Added (.NET 8 Build Pending)"),
    LIMITED_REQUIRES_TLS_ENDPOINT("WSS + WebCodecs Receiver (TLS Cert Required)")
}

enum class EncodingState(val label: String) {
    IDLE("Encoder Idle"),
    INITIALIZING("Initializing H.264"),
    ENCODING("Encoding H.264"),
    STOPPED("Encoder Stopped"),
    ERROR("Encoder Error")
}

enum class ReceiverPlaybackState(val label: String) {
    IDLE("Idle"),
    LISTENING("Listening for Sender"),
    HANDSHAKING("Verifying Auth & Codec"),
    BUFFERING("Waiting for Keyframe"),
    PLAYING("Live Video Playing"),
    STOPPED("Stopped"),
    ERROR("Playback Error")
}

enum class ScreenShareLifecycleState(val label: String) {
    IDLE("Idle"),
    PAIRING("Pairing"),
    AWAITING_CONSENT("Consent Required"),
    STARTING("Starting"),
    ACTIVE("Sharing Active"),
    RECONNECTING("Reconnecting"),
    STOPPING("Stopping"),
    DENIED("Permission Denied"),
    REVOKED("Permission Revoked"),
    DISCONNECTED("Receiver Disconnected"),
    ERROR("Error");

    val isCapturing: Boolean
        get() = this == STARTING || this == ACTIVE || this == RECONNECTING
}

enum class ConnectionQuality(val label: String) {
    EXCELLENT("Excellent"),
    GOOD("Good"),
    FAIR("Fair"),
    POOR("Poor"),
    OFFLINE("Offline")
}

@Immutable
data class StreamProfile(
    val id: String,
    val label: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val targetBitrateKbps: Int,
    val dpi: Int = 240
) {
    val resolutionLabel: String get() = "${width}x${height} @ ${fps}fps"
}

@Immutable
data class StreamTelemetry(
    val fpsActual: Int = 0,
    val latencyMs: Long = 0L,
    val droppedFrames: Int = 0,
    val totalFrames: Int = 0,
    val bitrateKbps: Int = 0,
    val quality: ConnectionQuality = ConnectionQuality.OFFLINE,
    val transportLabel: String = "No active transport",
    val isMeteredOrNonWifi: Boolean = false,
    val lastUpdatedMs: Long = 0L
)

@Immutable
data class SenderVideoMetrics(
    val encodingState: EncodingState = EncodingState.IDLE,
    val codecName: String = VideoFrameProtocol.MIME_TYPE_H264,
    val isTransportConnected: Boolean = false,
    val transportEndpoint: String = "",
    val encodedFrames: Long = 0L,
    val sentFrames: Long = 0L,
    val bytesSent: Long = 0L,
    val droppedSendFrames: Long = 0L,
    val lastTransportNote: String = "No live video transport connected."
)

@Immutable
data class ReceiverVideoMetrics(
    val playbackState: ReceiverPlaybackState = ReceiverPlaybackState.IDLE,
    val listeningPort: Int = VideoHandshakeAuth.DEFAULT_LAN_VIDEO_PORT,
    val localEndpointHint: String = "",
    val peerAddress: String = "",
    val compatibilityVerified: Boolean = false,
    val compatibilityNote: String = "",
    val receivedFrames: Long = 0L,
    val decodedFrames: Long = 0L,
    val renderedFrames: Long = 0L,
    val droppedFrames: Long = 0L,
    val rejectedFrames: Long = 0L,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val lastError: String? = null
)

@Immutable
data class CompatibleReceiver(
    val id: String,
    val name: String,
    val platform: ReceiverPlatform,
    val endpoint: String,
    val isPaired: Boolean,
    val isOnline: Boolean,
    val isEncryptedTransport: Boolean,
    val compatibility: ReceiverCompatibility,
    val compatibilityNote: String,
    val requiresCompanionSoftware: Boolean = true
)

@Immutable
data class ScreenShareSession(
    val sessionId: String,
    val receiverId: String,
    val receiverName: String,
    val receiverPlatform: ReceiverPlatform,
    val role: ScreenShareRole,
    val state: ScreenShareLifecycleState,
    val consentGranted: Boolean,
    val startedAtMs: Long? = null,
    val profile: StreamProfile = AdaptiveStreamPolicy.BALANCED_WIFI,
    val telemetry: StreamTelemetry = StreamTelemetry(),
    val reconnectAttempts: Int = 0,
    val errorMessage: String? = null
)

@Immutable
data class ScreenShareUiSnapshot(
    val role: ScreenShareRole = ScreenShareRole.SENDER,
    val state: ScreenShareLifecycleState = ScreenShareLifecycleState.IDLE,
    val pairingPin: String = "",
    val isPairedAndAuthorized: Boolean = false,
    val consentGranted: Boolean = false,
    val selectedReceiverId: String? = null,
    val receivers: List<CompatibleReceiver> = emptyList(),
    val activeSession: ScreenShareSession? = null,
    val activeProfile: StreamProfile = AdaptiveStreamPolicy.BALANCED_WIFI,
    val telemetry: StreamTelemetry = StreamTelemetry(),
    val senderVideo: SenderVideoMetrics = SenderVideoMetrics(),
    val receiverVideo: ReceiverVideoMetrics = ReceiverVideoMetrics(),
    val statusMessage: String = "Select a compatible receiver, pair with PIN, then grant screen-capture consent.",
    val errorMessage: String? = null,
    val canAttemptReconnect: Boolean = false,
    val lastAuditEvents: List<String> = emptyList(),
    val releasedResourceCount: Int = 0
) {
    val isSharingActive: Boolean get() = state.isCapturing
}
