package com.example.remote

import com.example.core.contracts.RemoteControlEngineContract
import com.example.data.local.DeviceEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.CommandExecutionResult
import com.example.data.model.CommandStatus
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities
import com.example.discovery.DeviceRepository
import com.example.discovery.DiscoveryConnectionState
import com.example.discovery.UnifiedDiscoveredDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Injectable command transport delegate so unit tests remain deterministic
 * while production routes straight into RemoteRepository / CentralRemoteEngine.
 */
fun interface RemoteCommandTransport {
    suspend fun send(
        device: DeviceEntity,
        action: String,
        parameter: String,
        confirmed: Boolean
    ): CommandExecutionResult
}

/**
 * Phase 03 Universal Remote Control Engine.
 * Implements Phase 01's RemoteControlEngineContract and integrates cleanly with
 * Phase 02's DeviceRepository without expanding cloud databases or Room schema.
 */
class UniversalRemoteControlEngine(
    private val discoveryRepository: DeviceRepository? = null,
    private val devicesProvider: () -> List<DeviceEntity> = { emptyList() },
    private val sessionsProvider: () -> List<TrustedSessionEntity> = { emptyList() },
    private val hardwareProvider: () -> HardwareCapabilities = { HardwareCapabilities() },
    private val transport: RemoteCommandTransport? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : RemoteControlEngineContract {

    override val engineId: String = "universal_remote_engine_v3"

    private val _activeSessions = MutableStateFlow<Map<String, ActiveRemoteSession>>(emptyMap())
    val activeSessions: StateFlow<Map<String, ActiveRemoteSession>> = _activeSessions.asStateFlow()

    private val _lastConnectionTimes = MutableStateFlow<Map<String, Long>>(emptyMap())
    val lastConnectionTimes: StateFlow<Map<String, Long>> = _lastConnectionTimes.asStateFlow()

    private val _lastOutcome = MutableStateFlow<RemoteCommandOutcome?>(null)
    val lastOutcome: StateFlow<RemoteCommandOutcome?> = _lastOutcome.asStateFlow()

    override fun supportsProtocol(protocolId: String): Boolean {
        val norm = protocolId.trim().lowercase()
        return RemoteProtocol.entries.any { it.id == norm || it.name.lowercase() == norm }
    }

    override suspend fun dispatchCommand(deviceId: String, commandKey: String): Result<Unit> {
        val outcome = execute(
            RemoteCommandRequest(
                deviceId = deviceId,
                commandKey = commandKey
            )
        )
        return when (outcome.status) {
            RemoteOutcomeStatus.SENT,
            RemoteOutcomeStatus.CONFIRMED,
            RemoteOutcomeStatus.DISCONNECTED -> Result.success(Unit)
            else -> Result.failure(IllegalStateException(outcome.message))
        }
    }

    /**
     * Synchronizes simultaneous active authorized sessions from trusted Room sessions
     * so multiple compatible devices can be tracked independently.
     */
    fun syncSessions(
        devices: List<DeviceEntity>,
        sessions: List<TrustedSessionEntity>
    ) {
        val now = clockMs()
        val devicesById = devices.associateBy { it.id }
        val updated = LinkedHashMap<String, ActiveRemoteSession>()
        val times = _lastConnectionTimes.value.toMutableMap()

        sessions.filter { it.isActive && it.expiresAt > now }.forEach { s ->
            val d = devicesById[s.deviceId] ?: return@forEach
            val protocol = ProtocolAdapterRegistry.resolvePrimaryProtocol(d)
            val scopes = s.scopesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            updated[d.id] = ActiveRemoteSession(
                deviceId = d.id,
                deviceName = d.name,
                protocol = protocol,
                connectedAtMs = s.createdAt,
                isEncrypted = protocol.encryptedByDefault,
                scopes = scopes
            )
            times[d.id] = maxOf(times[d.id] ?: 0L, d.lastSeenAt, s.createdAt)
        }
        _activeSessions.value = updated
        _lastConnectionTimes.value = times
    }

    /**
     * Builds unified Phase 03 RemoteDeviceRecord entries from registered Room devices
     * enriched with Phase 02 discovered metadata (without fabricating capabilities).
     */
    fun buildRemoteRecords(
        devices: List<DeviceEntity> = devicesProvider(),
        sessions: List<TrustedSessionEntity> = sessionsProvider(),
        discovered: List<UnifiedDiscoveredDevice> = discoveryRepository?.snapshot().orEmpty()
    ): List<RemoteDeviceRecord> {
        val now = clockMs()
        val activeByDevice = sessions
            .filter { it.isActive && it.expiresAt > now }
            .associateBy { it.deviceId }
        val lastTimes = _lastConnectionTimes.value

        return devices.map { d ->
            val archetype = CommandMappings.classifyArchetype(d)
            val subtype = if (archetype == RemoteArchetype.SMART_HOME) {
                CommandMappings.smartHomeSubtype(d)
            } else null
            val verified = CommandMappings.verifiedCommandsFor(d)
            val matchedDiscovered = discovered.firstOrNull { disc ->
                val ip = disc.ipAddress
                (!ip.isNullOrBlank() && d.address.contains(ip)) ||
                    disc.name.equals(d.name, ignoreCase = true)
            }
            val session = activeByDevice[d.id]
            val online = d.isOnline ||
                matchedDiscovered?.connectionState == DiscoveryConnectionState.CONNECTED ||
                matchedDiscovered?.connectionState == DiscoveryConnectionState.AVAILABLE
            val protocol = ProtocolAdapterRegistry.resolvePrimaryProtocol(d)
            RemoteDeviceRecord(
                deviceId = d.id,
                name = d.name,
                brand = d.brand,
                model = d.model,
                archetype = archetype,
                smartHomeSubtype = subtype,
                connectionTypeLabel = protocol.displayName,
                supportedProtocols = ProtocolAdapterRegistry.supportedProtocolsFor(d),
                verifiedCommands = verified,
                connectionStateLabel = when {
                    d.compatStatus == CompatibilityStatus.NOT_SUPPORTED.name -> "Unsupported"
                    online && d.isPaired && session != null -> "Control Ready"
                    online && d.isPaired -> "Connected"
                    d.isPaired -> "Paired (Offline)"
                    online -> "Available (Pairing Required)"
                    else -> d.connectionState.replace("_", " ").lowercase()
                        .replaceFirstChar { it.uppercase() }
                },
                isOnline = online,
                isPaired = d.isPaired,
                isAuthorized = session != null,
                isFavorite = d.isFavorite,
                isSensitive = d.isSensitive,
                lastConnectionTimeMs = maxOf(lastTimes[d.id] ?: 0L, d.lastSeenAt, matchedDiscovered?.lastSeenMs ?: 0L),
                address = d.address,
                isUnsupported = d.compatStatus == CompatibilityStatus.NOT_SUPPORTED.name
            )
        }
    }

    /**
     * Full Phase 03 gated command execution pipeline.
     * Validates: device existence -> support -> capability -> protocol/hardware/permission
     * -> pairing/authorization -> sensitive-action confirmation -> honest transport dispatch.
     */
    suspend fun execute(
        request: RemoteCommandRequest,
        requireTwoStepSensitive: Boolean = true
    ): RemoteCommandOutcome {
        val started = clockMs()
        val commandId = UUID.randomUUID().toString()
        val normalizedCmd = request.commandKey.trim().uppercase()
        val device = devicesProvider().firstOrNull { it.id == request.deviceId }
            ?: return recordOutcome(
                RemoteCommandOutcome(
                    commandId = commandId,
                    deviceId = request.deviceId,
                    deviceName = "Unknown Device",
                    commandKey = normalizedCmd,
                    parameter = CommandMappings.redactParameterForLog(normalizedCmd, request.parameter),
                    protocolUsed = null,
                    status = RemoteOutcomeStatus.FAILED,
                    message = "Target device was not found in the local device registry.",
                    latencyMs = clockMs() - started,
                    timestampMs = started
                )
            )

        val hardware = hardwareProvider()
        val activeSession = sessionsProvider().firstOrNull {
            it.deviceId == device.id && it.isActive && it.expiresAt > started
        }
        val adapter = ProtocolAdapterRegistry.selectBestAdapter(
            device = device,
            hardware = hardware,
            hasActiveSession = activeSession != null,
            permissionGranted = request.permissionGranted
        )

        // Immediate local disconnect never gets blocked by offline/pairing checks
        if (normalizedCmd == "DISCONNECT") {
            disconnectDevice(device.id)
            return recordOutcome(
                RemoteCommandOutcome(
                    commandId = commandId,
                    deviceId = device.id,
                    deviceName = device.name,
                    commandKey = normalizedCmd,
                    parameter = "",
                    protocolUsed = adapter.protocol,
                    status = RemoteOutcomeStatus.DISCONNECTED,
                    message = "Disconnected local control session for ${device.name}.",
                    latencyMs = clockMs() - started,
                    timestampMs = started
                )
            )
        }

        // 1. Unsupported device check
        if (device.compatStatus == CompatibilityStatus.NOT_SUPPORTED.name) {
            return recordOutcome(
                outcome(commandId, device, normalizedCmd, request.parameter, adapter.protocol,
                    RemoteOutcomeStatus.UNSUPPORTED,
                    "${device.name} is not supported wirelessly without compatible bridge hardware.",
                    started)
            )
        }

        // 2. Capability verification
        if (!CommandMappings.isCommandVerified(device, normalizedCmd)) {
            return recordOutcome(
                outcome(commandId, device, normalizedCmd, request.parameter, adapter.protocol,
                    RemoteOutcomeStatus.UNSUPPORTED,
                    "Command '$normalizedCmd' is not verified for ${device.model}.",
                    started)
            )
        }

        // 3. Protocol / hardware / permission readiness
        if (!adapter.isAvailable) {
            val status = when (adapter.status) {
                ProtocolAdapterStatus.PERMISSION_REQUIRED -> RemoteOutcomeStatus.PERMISSION_DENIED
                ProtocolAdapterStatus.PAIRING_REQUIRED -> RemoteOutcomeStatus.PAIRING_REQUIRED
                ProtocolAdapterStatus.OFFLINE -> RemoteOutcomeStatus.DEVICE_OFFLINE
                ProtocolAdapterStatus.EXTERNAL_HUB_REQUIRED,
                ProtocolAdapterStatus.BRIDGE_REQUIRED,
                ProtocolAdapterStatus.HARDWARE_UNAVAILABLE -> RemoteOutcomeStatus.UNSUPPORTED
                ProtocolAdapterStatus.READY -> RemoteOutcomeStatus.FAILED
            }
            return recordOutcome(
                outcome(commandId, device, normalizedCmd, request.parameter, adapter.protocol, status, adapter.detail, started)
            )
        }

        // 4. Online / pairing gate for non-IR transports
        if (adapter.protocol != RemoteProtocol.INFRARED) {
            if (!device.isPaired) {
                return recordOutcome(
                    outcome(commandId, device, normalizedCmd, request.parameter, adapter.protocol,
                        RemoteOutcomeStatus.PAIRING_REQUIRED,
                        "Explicit pairing approval is required for ${device.name} before sending '$normalizedCmd'.",
                        started)
                )
            }
            if (!device.isOnline) {
                return recordOutcome(
                    outcome(commandId, device, normalizedCmd, request.parameter, adapter.protocol,
                        RemoteOutcomeStatus.DEVICE_OFFLINE,
                        "${device.name} is currently offline or unreachable on the authorized network.",
                        started)
                )
            }
        }

        // 5. Sensitive-action confirmation gate
        val sensitive = CommandMappings.isSensitiveCommand(normalizedCmd, device.isSensitive)
        if ((sensitive || request.isAiInitiated) && requireTwoStepSensitive && !request.userConfirmed && sensitive) {
            return recordOutcome(
                outcome(commandId, device, normalizedCmd, request.parameter, adapter.protocol,
                    RemoteOutcomeStatus.CONFIRMATION_REQUIRED,
                    "Explicit user confirmation required before executing '$normalizedCmd' on ${device.name}.",
                    started, requiresConfirmation = true)
            )
        }

        // 6. Dispatch via real transport (no fake success if transport missing)
        val delegate = transport
            ?: return recordOutcome(
                outcome(commandId, device, normalizedCmd, request.parameter, adapter.protocol,
                    RemoteOutcomeStatus.FAILED,
                    "Command transport adapter is unavailable.",
                    started)
            )

        val result = delegate.send(
            device = device,
            action = normalizedCmd,
            parameter = request.parameter,
            confirmed = request.userConfirmed
        )
        val mappedStatus = when {
            result.requiresUserConfirmation -> RemoteOutcomeStatus.CONFIRMATION_REQUIRED
            result.status == CommandStatus.ACTION_CONFIRMED -> RemoteOutcomeStatus.CONFIRMED
            result.status == CommandStatus.SENT || result.status == CommandStatus.ACKNOWLEDGED -> RemoteOutcomeStatus.SENT
            else -> RemoteOutcomeStatus.FAILED
        }
        if (mappedStatus == RemoteOutcomeStatus.CONFIRMED || mappedStatus == RemoteOutcomeStatus.SENT) {
            val times = _lastConnectionTimes.value.toMutableMap()
            times[device.id] = clockMs()
            _lastConnectionTimes.value = times
        }

        return recordOutcome(
            outcome(
                commandId = result.commandId.ifBlank { commandId },
                device = device,
                commandKey = normalizedCmd,
                parameter = request.parameter,
                protocol = adapter.protocol,
                status = mappedStatus,
                message = result.detail,
                startedMs = started,
                requiresConfirmation = result.requiresUserConfirmation
            )
        )
    }

    fun disconnectDevice(deviceId: String) {
        _activeSessions.value = _activeSessions.value - deviceId
    }

    fun disconnectAll() {
        _activeSessions.value = emptyMap()
    }

    private fun outcome(
        commandId: String,
        device: DeviceEntity,
        commandKey: String,
        parameter: String,
        protocol: RemoteProtocol?,
        status: RemoteOutcomeStatus,
        message: String,
        startedMs: Long,
        requiresConfirmation: Boolean = false
    ): RemoteCommandOutcome = RemoteCommandOutcome(
        commandId = commandId,
        deviceId = device.id,
        deviceName = device.name,
        commandKey = commandKey,
        parameter = CommandMappings.redactParameterForLog(commandKey, parameter),
        protocolUsed = protocol,
        status = status,
        message = message,
        latencyMs = (clockMs() - startedMs).coerceAtLeast(0L),
        requiresConfirmation = requiresConfirmation,
        timestampMs = clockMs()
    )

    private fun recordOutcome(result: RemoteCommandOutcome): RemoteCommandOutcome {
        _lastOutcome.value = result
        return result
    }
}
