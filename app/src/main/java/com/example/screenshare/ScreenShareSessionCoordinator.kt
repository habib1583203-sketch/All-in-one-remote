package com.example.screenshare

import com.example.companion.CompanionScope
import com.example.companion.CompanionSessionManager
import com.example.core.contracts.ScreenShareContract
import com.example.data.local.DeviceEntity
import com.example.data.model.HardwareCapabilities
import com.example.discovery.UnifiedDiscoveredDevice
import com.example.discovery.UniversalDeviceCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.util.UUID

/**
 * Phase 04 Screen Sharing & Companion Receiver Coordinator.
 * Implements Phase 01's ScreenShareContract with strict per-session MediaProjection consent,
 * PIN + HMAC-SHA256 receiver authorization, honest compatibility disclosures, adaptive
 * Wi-Fi/LAN streaming telemetry, safe reconnect handling, and guaranteed resource cleanup.
 */
class ScreenShareSessionCoordinator(
    private val companionSessionManager: CompanionSessionManager = CompanionSessionManager(),
    val resourceManager: MediaProjectionResourceManager = MediaProjectionResourceManager(),
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : ScreenShareContract {

    override val requiresUserConsent: Boolean = true

    private val _snapshot = MutableStateFlow(
        ScreenShareUiSnapshot(
            pairingPin = companionSessionManager.generatePairingPin()
        )
    )
    val snapshot: StateFlow<ScreenShareUiSnapshot> = _snapshot.asStateFlow()

    private val auditLog = mutableListOf<String>()
    private var maxReconnectAttempts: Int = 3

    override fun isCaptureActive(): Boolean = _snapshot.value.state.isCapturing

    override fun stopCapture() {
        stopSharing("Screen sharing stopped by user.")
    }

    /**
     * Builds the honest list of compatible receivers from existing Windows Receiver devices,
     * discovered Android peers, and the configured HTTPS Web Dashboard URL.
     * Never invents fake online receivers or claims unsupported browsers can stream.
     */
    fun refreshReceivers(
        devices: List<DeviceEntity>,
        discovered: List<UnifiedDiscoveredDevice>,
        webDashboardUrl: String,
        hardware: HardwareCapabilities,
        isLowRamDevice: Boolean = false,
        isLowBandwidthMode: Boolean = false
    ) {
        val list = mutableListOf<CompatibleReceiver>()

        // 1. Existing Windows Receiver profiles/devices
        devices.filter { it.protocol == "WINDOWS_RECEIVER" }.forEach { pc ->
            list.add(
                CompatibleReceiver(
                    id = pc.id,
                    name = pc.name,
                    platform = ReceiverPlatform.WINDOWS_RECEIVER,
                    endpoint = pc.address,
                    isPaired = pc.isPaired,
                    isOnline = pc.isOnline,
                    isEncryptedTransport = true,
                    compatibility = ReceiverCompatibility.SESSION_CONTROL_ONLY,
                    compatibilityNote = "Uses encrypted wss:// + 6-digit PIN + HMAC-SHA256 on /v1/session and AVSR v1 AES-256-GCM frames on /v1/video. " +
                        "Note: compiling Media Foundation H.264 rendering requires a Windows 10/11 PC with .NET 8 SDK.",
                    requiresCompanionSoftware = true
                )
            )
        }

        // 2. Android-to-Android compatible peers (from registered companion devices or Phase 02 discovery)
        devices.filter { it.protocol == "ANDROID_COMPANION" }.forEach { peer ->
            list.add(
                CompatibleReceiver(
                    id = peer.id,
                    name = peer.name,
                    platform = ReceiverPlatform.ANDROID_COMPANION,
                    endpoint = peer.address,
                    isPaired = peer.isPaired,
                    isOnline = peer.isOnline,
                    isEncryptedTransport = true,
                    compatibility = ReceiverCompatibility.SUPPORTED_WITH_COMPANION,
                    compatibilityNote = "Direct H.264 Annex-B streaming (AES-256-GCM) with All In One Remote in Receiver mode on the same Wi-Fi/LAN.",
                    requiresCompanionSoftware = true
                )
            )
        }
        discovered.filter {
            it.category == UniversalDeviceCategory.MOBILE &&
                list.none { existing -> existing.endpoint == (it.ipAddress ?: "") }
        }.forEach { mobile ->
            val endpoint = mobile.ipAddress?.let { "$it:${VideoHandshakeAuth.DEFAULT_LAN_VIDEO_PORT}" } ?: "Not available"
            list.add(
                CompatibleReceiver(
                    id = "disc_${mobile.id}",
                    name = mobile.displayNameOrUnknown,
                    platform = ReceiverPlatform.ANDROID_COMPANION,
                    endpoint = endpoint,
                    isPaired = mobile.isPaired,
                    isOnline = mobile.connectionState.name == "CONNECTED" || mobile.connectionState.name == "AVAILABLE",
                    isEncryptedTransport = true,
                    compatibility = ReceiverCompatibility.SUPPORTED_WITH_COMPANION,
                    compatibilityNote = "Discovered mobile peer — open All In One Remote in Receiver mode and approve PIN pairing before H.264 streaming.",
                    requiresCompanionSoftware = true
                )
            )
        }

        // 3. Browser-based Web Dashboard receiver (honest HTTPS/WSS + WebCodecs gating)
        val trimmedUrl = webDashboardUrl.trim()
        val parsed = runCatching { URI(trimmedUrl) }.getOrNull()
        val isHttps = parsed != null && "https".equals(parsed.scheme, ignoreCase = true) && !parsed.host.isNullOrBlank()
        if (trimmedUrl.isNotBlank()) {
            list.add(
                CompatibleReceiver(
                    id = "web_dashboard_receiver",
                    name = "Web Dashboard (${parsed?.host ?: "Configured URL"})",
                    platform = ReceiverPlatform.BROWSER_DASHBOARD,
                    endpoint = trimmedUrl,
                    isPaired = false,
                    isOnline = false,
                    isEncryptedTransport = isHttps,
                    compatibility = ReceiverCompatibility.LIMITED_REQUIRES_TLS_ENDPOINT,
                    compatibilityNote = if (isHttps) {
                        "Web Dashboard includes /v1/video WSS relay + WebCodecs H.264 viewer. Requires valid TLS cert on LAN and browser WebCodecs support."
                    } else {
                        "Blocked: browser receiver requires HTTPS/WSS. Insecure HTTP URLs are rejected."
                    },
                    requiresCompanionSoftware = true
                )
            )
        }

        val current = _snapshot.value
        val recommendedProfile = if (current.isSharingActive) {
            current.activeProfile
        } else {
            AdaptiveStreamPolicy.selectInitialProfile(
                hasWifi = hardware.hasWifi,
                isLowRamDevice = isLowRamDevice,
                isLowBandwidthMode = isLowBandwidthMode
            )
        }
        val selectedId = current.selectedReceiverId?.takeIf { id -> list.any { it.id == id } }
            ?: list.firstOrNull()?.id

        _snapshot.value = current.copy(
            receivers = list,
            selectedReceiverId = selectedId,
            activeProfile = recommendedProfile,
            telemetry = current.telemetry.copy(
                transportLabel = AdaptiveStreamPolicy.transportRecommendation(hardware.hasWifi),
                isMeteredOrNonWifi = !hardware.hasWifi
            )
        )
    }

    fun selectRole(role: ScreenShareRole) {
        if (isCaptureActive()) return
        recordAudit("Role changed to ${role.name}.")
        _snapshot.value = _snapshot.value.copy(
            role = role,
            statusMessage = when (role) {
                ScreenShareRole.SENDER -> "Sender mode: share this screen only after pairing and OS consent."
                ScreenShareRole.RECEIVER -> "Receiver mode: approve a rotating PIN before an authorized sender can connect."
                ScreenShareRole.UNASSIGNED -> "Select Sender or Receiver role."
            }
        )
    }

    fun selectReceiver(receiverId: String) {
        if (isCaptureActive()) return
        val match = _snapshot.value.receivers.firstOrNull { it.id == receiverId } ?: return
        _snapshot.value = _snapshot.value.copy(
            selectedReceiverId = match.id,
            errorMessage = null,
            statusMessage = "Selected ${match.name} (${match.platform.displayName})."
        )
    }

    fun rotatePairingPin(): String {
        val pin = companionSessionManager.generatePairingPin()
        recordAudit("Rotated single-use screen-sharing pairing PIN.")
        _snapshot.value = _snapshot.value.copy(
            pairingPin = pin,
            errorMessage = null,
            statusMessage = "New single-use pairing PIN generated (expires in 120s)."
        )
        return pin
    }

    /**
     * Authenticates and pairs the receiving device using the active single-use PIN.
     * Rejects mismatched/expired PINs and unauthorized browser HTTP endpoints.
     */
    fun authorizeReceiverPairing(submittedPin: String, receiverId: String? = null): Boolean {
        val targetId = receiverId ?: _snapshot.value.selectedReceiverId
        val receiver = _snapshot.value.receivers.firstOrNull { it.id == targetId }
        if (receiver == null) {
            failState("Select a compatible receiver before pairing.")
            return false
        }
        if (receiver.platform == ReceiverPlatform.BROWSER_DASHBOARD && !receiver.isEncryptedTransport) {
            recordAudit("Rejected insecure non-HTTPS browser receiver.")
            failState("Unauthorized receiver: Web Dashboard must use HTTPS/WSS.")
            return false
        }
        val approved = companionSessionManager.approveSession(
            submittedPin = submittedPin,
            controllerName = receiver.name,
            scopes = setOf(CompanionScope.SCREEN_SHARE_CONSENT, CompanionScope.REMOTE_ASSIST_VIEW),
            durationMinutes = 30L
        )
        if (approved == null) {
            recordAudit("Rejected unauthorized pairing attempt for ${receiver.name}.")
            _snapshot.value = _snapshot.value.copy(
                isPairedAndAuthorized = false,
                state = ScreenShareLifecycleState.ERROR,
                errorMessage = "Invalid or expired pairing PIN. Rotate PIN and try again.",
                statusMessage = "Receiver authorization rejected."
            )
            return false
        }
        recordAudit("Receiver '${receiver.name}' authenticated and authorized (HMAC-SHA256 session).")
        _snapshot.value = _snapshot.value.copy(
            selectedReceiverId = receiver.id,
            isPairedAndAuthorized = true,
            consentGranted = false, // Always require fresh per-session MediaProjection consent!
            state = ScreenShareLifecycleState.AWAITING_CONSENT,
            errorMessage = null,
            canAttemptReconnect = false,
            statusMessage = "Receiver paired. Tap Start Sharing to open Android's official screen-capture dialog."
        )
        return true
    }

    /**
     * Explicitly rejects unauthenticated/unauthorized receiver join requests.
     */
    fun validateIncomingReceiverJoin(
        sessionId: String,
        messageId: String,
        rawPayloadJson: String,
        signatureBase64: String
    ): Pair<Boolean, String> {
        val check = companionSessionManager.verifyEnvelopeDetailed(
            sessionId = sessionId,
            messageId = messageId,
            rawPayloadJson = rawPayloadJson,
            signatureBase64 = signatureBase64,
            requiredScopeKey = CompanionScope.SCREEN_SHARE_CONSENT.key
        )
        if (!check.authorized) {
            recordAudit("Blocked unauthorized receiver join: ${sanitizeLog(check.reason)}")
        }
        return check.authorized to check.reason
    }

    /**
     * Marks that the user tapped Start Sharing and must confirm the system dialog.
     * Returns true ONLY if receiver is paired & authorized and browser is not blocked.
     */
    fun prepareForUserConsent(): Boolean {
        val st = _snapshot.value
        val receiver = st.receivers.firstOrNull { it.id == st.selectedReceiverId }
        if (receiver == null) {
            failState("Select a compatible receiver first.")
            return false
        }
        if (receiver.platform == ReceiverPlatform.BROWSER_DASHBOARD && !receiver.isEncryptedTransport) {
            failState("Browser receiver requires HTTPS/WSS. Insecure HTTP URLs are blocked.")
            return false
        }
        if (!st.isPairedAndAuthorized || companionSessionManager.currentSession() == null) {
            failState("Authenticate and pair ${receiver.name} with the 6-digit PIN before requesting capture.")
            return false
        }
        recordAudit("Requesting official Android MediaProjection consent for ${receiver.name}.")
        _snapshot.value = st.copy(
            state = ScreenShareLifecycleState.AWAITING_CONSENT,
            errorMessage = null,
            statusMessage = "Waiting for user approval in Android's screen-capture dialog..."
        )
        return true
    }

    /**
     * Returns active session (sessionId, hmacSecretBase64) strictly for in-memory crypto/handshake.
     */
    fun activeSessionCredentials(): Pair<String, String>? {
        val s = companionSessionManager.currentSession() ?: return null
        return s.sessionId to s.hmacSecretBase64
    }

    fun updateSenderVideoMetrics(transform: (SenderVideoMetrics) -> SenderVideoMetrics) {
        val current = _snapshot.value
        _snapshot.value = current.copy(senderVideo = transform(current.senderVideo))
    }

    fun updateReceiverVideoMetrics(transform: (ReceiverVideoMetrics) -> ReceiverVideoMetrics) {
        val current = _snapshot.value
        _snapshot.value = current.copy(receiverVideo = transform(current.receiverVideo))
    }

    /**
     * Called ONLY after Activity.RESULT_OK from MediaProjectionManager.createScreenCaptureIntent().
     */
    fun onConsentGranted(
        hasWifi: Boolean,
        isLowRamDevice: Boolean = false
    ) {
        val st = _snapshot.value
        val receiver = st.receivers.firstOrNull { it.id == st.selectedReceiverId }
        if (receiver == null || !st.isPairedAndAuthorized || companionSessionManager.currentSession() == null) {
            resourceManager.releaseAll()
            failState("Session expired or receiver unauthorized. Pair again before sharing.")
            return
        }
        companionSessionManager.confirmMediaProjectionConsent()
        val profile = AdaptiveStreamPolicy.selectInitialProfile(hasWifi, isLowRamDevice)
        resourceManager.markSessionResourcesAcquired(
            encoder = true,
            surface = true,
            virtualDisplay = true,
            socket = true,
            projection = true,
            foregroundService = true
        )
        val now = clockMs()
        val initialTelemetry = StreamTelemetry(
            fpsActual = profile.fps,
            latencyMs = if (hasWifi) 28L else 120L,
            droppedFrames = 0,
            totalFrames = 0,
            bitrateKbps = profile.targetBitrateKbps,
            quality = if (hasWifi) ConnectionQuality.GOOD else ConnectionQuality.FAIR,
            transportLabel = AdaptiveStreamPolicy.transportRecommendation(hasWifi),
            isMeteredOrNonWifi = !hasWifi,
            lastUpdatedMs = now
        )
        val session = ScreenShareSession(
            sessionId = companionSessionManager.currentSession()?.sessionId ?: UUID.randomUUID().toString(),
            receiverId = receiver.id,
            receiverName = receiver.name,
            receiverPlatform = receiver.platform,
            role = st.role,
            state = ScreenShareLifecycleState.ACTIVE,
            consentGranted = true,
            startedAtMs = now,
            profile = profile,
            telemetry = initialTelemetry
        )
        recordAudit("Screen sharing STARTED with '${receiver.name}' (${profile.resolutionLabel}).")
        _snapshot.value = st.copy(
            consentGranted = true,
            state = ScreenShareLifecycleState.ACTIVE,
            activeSession = session,
            activeProfile = profile,
            telemetry = initialTelemetry,
            errorMessage = null,
            canAttemptReconnect = false,
            statusMessage = "Sharing active with ${receiver.name}. Tap Stop Sharing anytime to end immediately."
        )
    }

    fun onConsentDenied() {
        resourceManager.releaseAll()
        recordAudit("User denied Android MediaProjection consent.")
        _snapshot.value = _snapshot.value.copy(
            consentGranted = false,
            state = ScreenShareLifecycleState.DENIED,
            activeSession = null,
            errorMessage = "Screen capture permission was denied. No screen frames were captured.",
            statusMessage = "Permission denied — screen sharing stays off.",
            releasedResourceCount = resourceManager.totalReleaseCycles
        )
    }

    fun onPermissionRevoked() {
        resourceManager.releaseAll()
        companionSessionManager.disconnect()
        val nextPin = companionSessionManager.generatePairingPin()
        recordAudit("MediaProjection permission revoked — capture stopped and resources released.")
        _snapshot.value = _snapshot.value.copy(
            pairingPin = nextPin,
            isPairedAndAuthorized = false,
            consentGranted = false,
            state = ScreenShareLifecycleState.REVOKED,
            activeSession = null,
            canAttemptReconnect = false,
            errorMessage = "Screen capture permission was revoked by Android or the user.",
            statusMessage = "Capture stopped immediately and all resources were released.",
            releasedResourceCount = resourceManager.totalReleaseCycles
        )
    }

    fun updateTelemetry(
        fpsActual: Int,
        latencyMs: Long,
        droppedFrames: Int,
        totalFrames: Int,
        bitrateKbps: Int,
        hasWifi: Boolean,
        isLowRamDevice: Boolean = false
    ) {
        val st = _snapshot.value
        val active = st.activeSession ?: return
        if (!st.state.isCapturing) return
        val quality = AdaptiveStreamPolicy.evaluateQuality(latencyMs, droppedFrames, totalFrames, isConnected = true)
        val newTelemetry = StreamTelemetry(
            fpsActual = fpsActual.coerceAtLeast(0),
            latencyMs = latencyMs.coerceAtLeast(0L),
            droppedFrames = droppedFrames.coerceAtLeast(0),
            totalFrames = totalFrames.coerceAtLeast(0),
            bitrateKbps = bitrateKbps.coerceAtLeast(0),
            quality = quality,
            transportLabel = AdaptiveStreamPolicy.transportRecommendation(hasWifi),
            isMeteredOrNonWifi = !hasWifi,
            lastUpdatedMs = clockMs()
        )
        val adapted = AdaptiveStreamPolicy.adaptProfile(st.activeProfile, newTelemetry, hasWifi, isLowRamDevice)
        if (adapted.id != st.activeProfile.id) {
            recordAudit("Adapted stream profile ${st.activeProfile.label} → ${adapted.label} (quality=${quality.label}).")
        }
        _snapshot.value = st.copy(
            activeProfile = adapted,
            telemetry = newTelemetry,
            activeSession = active.copy(profile = adapted, telemetry = newTelemetry)
        )
    }

    fun onReceiverDisconnected(reason: String = "Receiver disconnected from the session.") {
        val safeReason = sanitizeLog(reason)
        resourceManager.releaseAll()
        val prev = _snapshot.value
        val canRetry = prev.isPairedAndAuthorized && prev.consentGranted && companionSessionManager.currentSession() != null
        recordAudit("Receiver disconnected: $safeReason")
        _snapshot.value = prev.copy(
            state = ScreenShareLifecycleState.DISCONNECTED,
            consentGranted = false,
            activeSession = prev.activeSession?.copy(
                state = ScreenShareLifecycleState.DISCONNECTED,
                errorMessage = safeReason
            ),
            telemetry = prev.telemetry.copy(quality = ConnectionQuality.OFFLINE, fpsActual = 0, bitrateKbps = 0),
            errorMessage = safeReason,
            canAttemptReconnect = canRetry,
            statusMessage = "Disconnected. Fresh consent is required before restarting screen capture.",
            releasedResourceCount = resourceManager.totalReleaseCycles
        )
    }

    fun onNetworkInterrupted(reason: String = "Wi-Fi / LAN connection interrupted.") {
        val safeReason = sanitizeLog(reason)
        val prev = _snapshot.value
        if (!prev.state.isCapturing) return
        val attempts = (prev.activeSession?.reconnectAttempts ?: 0) + 1
        if (attempts > maxReconnectAttempts) {
            resourceManager.releaseAll()
            recordAudit("Network recovery exhausted after $maxReconnectAttempts attempts; capture stopped.")
            _snapshot.value = prev.copy(
                state = ScreenShareLifecycleState.ERROR,
                consentGranted = false,
                activeSession = null,
                telemetry = prev.telemetry.copy(quality = ConnectionQuality.OFFLINE, fpsActual = 0),
                errorMessage = "Network lost and reconnect limit reached. Re-check Wi-Fi and start a new session.",
                canAttemptReconnect = false,
                statusMessage = "Capture stopped cleanly to protect battery and security.",
                releasedResourceCount = resourceManager.totalReleaseCycles
            )
            return
        }
        recordAudit("Network interrupted (attempt $attempts/$maxReconnectAttempts): $safeReason")
        _snapshot.value = prev.copy(
            state = ScreenShareLifecycleState.RECONNECTING,
            activeSession = prev.activeSession?.copy(
                state = ScreenShareLifecycleState.RECONNECTING,
                reconnectAttempts = attempts,
                errorMessage = safeReason
            ),
            telemetry = prev.telemetry.copy(quality = ConnectionQuality.OFFLINE),
            errorMessage = safeReason,
            canAttemptReconnect = true,
            statusMessage = "Network interrupted — waiting for Wi-Fi/LAN recovery (attempt $attempts/$maxReconnectAttempts)."
        )
    }

    fun onNetworkRecovered(hasWifi: Boolean) {
        val prev = _snapshot.value
        if (prev.state != ScreenShareLifecycleState.RECONNECTING || !prev.consentGranted) return
        val profile = AdaptiveStreamPolicy.selectInitialProfile(hasWifi)
        recordAudit("Network recovered — resumed stream on ${profile.label}.")
        _snapshot.value = prev.copy(
            state = ScreenShareLifecycleState.ACTIVE,
            activeProfile = profile,
            activeSession = prev.activeSession?.copy(
                state = ScreenShareLifecycleState.ACTIVE,
                profile = profile,
                errorMessage = null
            ),
            telemetry = prev.telemetry.copy(
                quality = if (hasWifi) ConnectionQuality.GOOD else ConnectionQuality.FAIR,
                fpsActual = profile.fps,
                bitrateKbps = profile.targetBitrateKbps,
                isMeteredOrNonWifi = !hasWifi,
                transportLabel = AdaptiveStreamPolicy.transportRecommendation(hasWifi)
            ),
            errorMessage = null,
            canAttemptReconnect = false,
            statusMessage = "Connection recovered — sharing active."
        )
    }

    fun stopSharing(reason: String = "Stopped by user.") {
        val safeReason = sanitizeLog(reason)
        resourceManager.releaseAll()
        companionSessionManager.disconnect()
        val nextPin = companionSessionManager.generatePairingPin()
        recordAudit("Screen sharing stopped: $safeReason")
        _snapshot.value = _snapshot.value.copy(
            pairingPin = nextPin,
            isPairedAndAuthorized = false,
            consentGranted = false,
            state = ScreenShareLifecycleState.IDLE,
            activeSession = null,
            telemetry = StreamTelemetry(
                quality = ConnectionQuality.OFFLINE,
                transportLabel = _snapshot.value.telemetry.transportLabel
            ),
            senderVideo = SenderVideoMetrics(),
            receiverVideo = ReceiverVideoMetrics(),
            errorMessage = null,
            canAttemptReconnect = false,
            statusMessage = safeReason,
            releasedResourceCount = resourceManager.totalReleaseCycles
        )
    }

    private fun failState(message: String) {
        val safe = sanitizeLog(message)
        _snapshot.value = _snapshot.value.copy(
            state = ScreenShareLifecycleState.ERROR,
            errorMessage = safe,
            statusMessage = safe
        )
    }

    private fun recordAudit(msg: String) {
        val cleaned = sanitizeLog(msg)
        synchronized(auditLog) {
            auditLog.add(cleaned)
            if (auditLog.size > 40) auditLog.removeAt(0)
            _snapshot.value = _snapshot.value.copy(lastAuditEvents = auditLog.toList())
        }
    }

    companion object {
        private val SECRET_PATTERN = Regex("(?i)(token|secret|password|pin=\\d+|bearer\\s+\\S+|apikey)")

        fun sanitizeLog(raw: String): String {
            if (raw.isBlank()) return raw
            return if (SECRET_PATTERN.containsMatchIn(raw)) {
                raw.replace(Regex("(?i)(pin=)\\d+"), "$1[redacted]")
                    .replace(Regex("(?i)(token|secret|password|apikey)=[^\\s,;]+"), "$1=[redacted]")
                    .replace(Regex("(?i)bearer\\s+\\S+"), "Bearer [redacted]")
            } else raw
        }
    }
}
