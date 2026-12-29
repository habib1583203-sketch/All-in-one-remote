package com.example.ai

import com.example.data.local.DeviceEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.CommandSource
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities
import com.example.data.model.UserRole
import com.example.remote.CommandMappings
import com.example.remote.ProtocolAdapterRegistry
import com.example.remote.RemoteCommandOutcome
import com.example.remote.RemoteCommandRequest
import com.example.remote.RemoteOutcomeStatus
import com.example.remote.RemoteProtocol
import com.example.remote.UniversalRemoteControlEngine
import kotlinx.coroutines.CancellationException

/**
 * Trace record for each stage of the 11-step Central AI Command Orchestrator.
 */
data class OrchestrationStep(
    val number: Int,
    val title: String,
    val passed: Boolean,
    val detail: String
)

enum class OrchestrationStatus {
    NEEDS_CLARIFICATION,
    NEEDS_CONFIRMATION,
    EXECUTED,
    PARTIAL_FAILURE,
    REJECTED,
    UNSUPPORTED,
    FAILED,
    CANCELLED
}

data class PendingAiCommandConfirmation(
    val id: String,
    val deviceId: String,
    val deviceName: String,
    val commandKey: String,
    val parameter: String,
    val reason: String,
    val detectedLanguage: DetectedLanguage,
    val isSensitive: Boolean,
    val createdAtMs: Long
)

data class OrchestrationResult(
    val status: OrchestrationStatus,
    val detectedLanguage: DetectedLanguage,
    val summary: String,
    val steps: List<OrchestrationStep>,
    val targetDevice: DeviceEntity? = null,
    val clarificationCandidates: List<DeviceEntity> = emptyList(),
    val confirmationRequest: PendingAiCommandConfirmation? = null,
    val remoteOutcome: RemoteCommandOutcome? = null,
    val parsedIntent: ParsedNaturalIntent
)

/**
 * Central Phase 05 AI Command Orchestrator enforcing the strict 11-step pipeline:
 *  1. Receive request
 *  2. Detect language & intent
 *  3. Identify target device
 *  4. Verify real discovery/connection state
 *  5. Check supported capabilities
 *  6. Validate parameters
 *  7. Check role & authorization
 *  8. Require confirmation for sensitive/disruptive actions (or two-step mode)
 *  9. Execute via UniversalRemoteControlEngine (with duplicate-command guard)
 * 10. Verify execution result honestly
 * 11. Report honest summary
 *
 * AI can NEVER bypass authorization, pairing, hardware availability, or confirmation gates.
 */
class CentralAiCommandOrchestrator(
    private val engine: UniversalRemoteControlEngine,
    private val devicesProvider: () -> List<DeviceEntity>,
    private val sessionsProvider: () -> List<TrustedSessionEntity>,
    private val hardwareProvider: () -> HardwareCapabilities,
    private val roleProvider: () -> UserRole = { UserRole.OWNER },
    private val requireTwoStepSensitiveProvider: () -> Boolean = { true },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val duplicateWindowMs: Long = 2_500L
) {
    private val recentExecutions = LinkedHashMap<String, Long>()

    companion object {
        private const val AC_MIN_TEMP_C = 16
        private const val AC_MAX_TEMP_C = 30
        private val TEMP_VALUE_REGEX = Regex("^(\\d{1,2})\\s*°?[cC]?$")
        private val FAN_SPEED_ALLOWED = setOf("1", "2", "3", "4", "5", "LOW", "MED", "MEDIUM", "HIGH", "AUTO")
    }

    /**
     * Validates a natural language request (and executes ONLY when allowed, unambiguous,
     * authorized, confirmed when required, and executeIfAllowed == true).
     */
    suspend fun process(
        rawPrompt: String,
        selectedDeviceId: String? = null,
        executeIfAllowed: Boolean = false,
        userConfirmed: Boolean = false,
        permissionGranted: Boolean = true,
        idempotencyKey: String? = null
    ): OrchestrationResult {
        val now = clockMs()
        val steps = mutableListOf<OrchestrationStep>()

        // Step 1: Receive request
        val trimmed = rawPrompt.trim()
        if (trimmed.isEmpty()) {
            steps += OrchestrationStep(1, "Receive request", false, "Empty command received.")
            val emptyIntent = NaturalLanguageIntentEngine.parse("", emptyList())
            return OrchestrationResult(
                status = OrchestrationStatus.REJECTED,
                detectedLanguage = DetectedLanguage.ENGLISH,
                summary = "Blocked: command text is empty.",
                steps = steps,
                parsedIntent = emptyIntent
            )
        }
        steps += OrchestrationStep(1, "Receive request", true, "Received ${trimmed.length} character(s).")

        // Step 2: Detect language & intent
        val devices = devicesProvider()
        val parsed = NaturalLanguageIntentEngine.parse(trimmed, devices, selectedDeviceId)
        val typoNote = if (parsed.correctedTypos.isNotEmpty()) {
            " (normalized: ${parsed.correctedTypos.joinToString(", ")})"
        } else ""
        steps += OrchestrationStep(
            2,
            "Detect language & intent",
            true,
            "${parsed.detectedLanguage.displayLabel} • ${parsed.kind.name}$typoNote"
        )

        if (parsed.kind != NlIntentKind.DEVICE_COMMAND || parsed.commandKey == null) {
            return OrchestrationResult(
                status = OrchestrationStatus.NEEDS_CLARIFICATION,
                detectedLanguage = parsed.detectedLanguage,
                summary = parsed.clarificationPrompt ?: "No single remote command extracted (routed to conversational/tool layer).",
                steps = steps,
                parsedIntent = parsed
            )
        }

        val commandKey = parsed.commandKey.trim().uppercase()

        // Step 3: Identify target device
        return when (val match = parsed.matchOutcome ?: DeviceMatchOutcome.NotFound(parsed.deviceQueryHint)) {
            is DeviceMatchOutcome.NotFound -> {
                steps += OrchestrationStep(3, "Identify target device", false, "No matching device for '${match.queryHint}'.")
                OrchestrationResult(
                    status = OrchestrationStatus.REJECTED,
                    detectedLanguage = parsed.detectedLanguage,
                    summary = "Target device '${match.queryHint}' was not found. Discover or register it first.",
                    steps = steps,
                    parsedIntent = parsed
                )
            }
            is DeviceMatchOutcome.Ambiguous -> {
                steps += OrchestrationStep(
                    3,
                    "Identify target device",
                    false,
                    "Ambiguous: ${match.candidates.size} devices matched (${match.candidates.joinToString { it.name }})."
                )
                OrchestrationResult(
                    status = OrchestrationStatus.NEEDS_CLARIFICATION,
                    detectedLanguage = parsed.detectedLanguage,
                    summary = parsed.clarificationPrompt ?: match.reason,
                    steps = steps,
                    clarificationCandidates = match.candidates,
                    parsedIntent = parsed
                )
            }
            is DeviceMatchOutcome.Unambiguous -> {
                validateAndRunResolved(
                    device = match.device,
                    commandKey = commandKey,
                    parameter = parsed.parameter,
                    parsed = parsed,
                    steps = steps,
                    executeIfAllowed = executeIfAllowed,
                    userConfirmed = userConfirmed,
                    permissionGranted = permissionGranted,
                    idempotencyKey = idempotencyKey,
                    nowMs = now
                )
            }
        }
    }

    /** Executes an explicit confirmed device command directly through the same 11-step safeguards. */
    suspend fun executeConfirmed(
        deviceId: String,
        commandKey: String,
        parameter: String = "",
        detectedLanguage: DetectedLanguage = DetectedLanguage.ENGLISH,
        permissionGranted: Boolean = true,
        idempotencyKey: String? = null
    ): OrchestrationResult = validateAndExecuteExact(
        deviceId = deviceId,
        commandKey = commandKey,
        parameter = parameter,
        detectedLanguage = detectedLanguage,
        executeIfAllowed = true,
        userConfirmed = true,
        permissionGranted = permissionGranted,
        idempotencyKey = idempotencyKey
    )

    /** Validates and optionally executes an exact device commandKey & parameter through all 11 safeguards. */
    suspend fun validateAndExecuteExact(
        deviceId: String,
        commandKey: String,
        parameter: String = "",
        detectedLanguage: DetectedLanguage = DetectedLanguage.ENGLISH,
        executeIfAllowed: Boolean = true,
        userConfirmed: Boolean = false,
        permissionGranted: Boolean = true,
        idempotencyKey: String? = null
    ): OrchestrationResult {
        val now = clockMs()
        val steps = mutableListOf(
            OrchestrationStep(1, "Receive request", true, if (userConfirmed) "Confirmed execution request." else "Structured routine step request."),
            OrchestrationStep(2, "Detect language & intent", true, "${detectedLanguage.displayLabel} • DEVICE_COMMAND")
        )
        val device = devicesProvider().firstOrNull { it.id == deviceId }
        val parsed = ParsedNaturalIntent(
            rawText = "$commandKey $parameter".trim(),
            normalizedText = "$commandKey $parameter".trim().lowercase(),
            detectedLanguage = detectedLanguage,
            kind = NlIntentKind.DEVICE_COMMAND,
            commandKey = commandKey.trim().uppercase(),
            parameter = parameter,
            confidence = 1f,
            matchOutcome = device?.let { DeviceMatchOutcome.Unambiguous(it) } ?: DeviceMatchOutcome.NotFound(deviceId)
        )
        if (device == null) {
            steps += OrchestrationStep(3, "Identify target device", false, "Device $deviceId is no longer registered.")
            return OrchestrationResult(
                status = OrchestrationStatus.REJECTED,
                detectedLanguage = detectedLanguage,
                summary = "Device is no longer available.",
                steps = steps,
                parsedIntent = parsed
            )
        }
        return validateAndRunResolved(
            device = device,
            commandKey = commandKey.trim().uppercase(),
            parameter = parameter,
            parsed = parsed,
            steps = steps,
            executeIfAllowed = executeIfAllowed,
            userConfirmed = userConfirmed,
            permissionGranted = permissionGranted,
            idempotencyKey = idempotencyKey,
            nowMs = now
        )
    }

    private suspend fun validateAndRunResolved(
        device: DeviceEntity,
        commandKey: String,
        parameter: String,
        parsed: ParsedNaturalIntent,
        steps: MutableList<OrchestrationStep>,
        executeIfAllowed: Boolean,
        userConfirmed: Boolean,
        permissionGranted: Boolean,
        idempotencyKey: String?,
        nowMs: Long
    ): OrchestrationResult {
        steps += OrchestrationStep(3, "Identify target device", true, "Matched '${device.name}' (${device.model}).")

        val hardware = hardwareProvider()
        val activeSession = sessionsProvider().firstOrNull {
            it.deviceId == device.id && it.isActive && it.expiresAt > nowMs
        }
        val adapter = ProtocolAdapterRegistry.selectBestAdapter(
            device = device,
            hardware = hardware,
            hasActiveSession = activeSession != null,
            permissionGranted = permissionGranted
        )

        // Step 4: Verify real discovery / connection state
        val connectionOk = when {
            device.compatStatus == CompatibilityStatus.NOT_SUPPORTED.name -> false
            adapter.protocol == RemoteProtocol.INFRARED -> hardware.hasIrEmitter
            else -> device.isOnline && adapter.isAvailable
        }
        steps += OrchestrationStep(
            4,
            "Verify connection state",
            connectionOk,
            if (connectionOk) "${adapter.protocol.displayName} available."
            else adapter.detail.ifBlank { "${device.name} is offline or hardware unavailable." }
        )

        // Step 5: Check supported capabilities
        val capabilityOk = device.compatStatus != CompatibilityStatus.NOT_SUPPORTED.name &&
            CommandMappings.isCommandVerified(device, commandKey)
        steps += OrchestrationStep(
            5,
            "Check supported capabilities",
            capabilityOk,
            if (capabilityOk) "'$commandKey' verified for ${device.model}."
            else "'$commandKey' is not supported by ${device.name}."
        )
        if (!capabilityOk) {
            return OrchestrationResult(
                status = OrchestrationStatus.UNSUPPORTED,
                detectedLanguage = parsed.detectedLanguage,
                summary = "Unsupported: '${device.name}' does not advertise support for '$commandKey'.",
                steps = steps,
                targetDevice = device,
                parsedIntent = parsed
            )
        }

        // Step 6: Validate parameters
        val paramValidation = validateParameter(commandKey, parameter)
        steps += OrchestrationStep(6, "Validate parameters", paramValidation.first, paramValidation.second)
        if (!paramValidation.first) {
            return OrchestrationResult(
                status = OrchestrationStatus.REJECTED,
                detectedLanguage = parsed.detectedLanguage,
                summary = "Invalid parameter: ${paramValidation.second}",
                steps = steps,
                targetDevice = device,
                parsedIntent = parsed
            )
        }

        // Step 7: Check authorization / role / permissions
        val role = roleProvider()
        val isSensitive = CommandMappings.isSensitiveCommand(commandKey, device.isSensitive)
        val roleAllowed = when (role) {
            UserRole.GUEST -> !isSensitive
            UserRole.OWNER, UserRole.FAMILY -> true
        }
        val pairingAllowed = when {
            adapter.protocol == RemoteProtocol.INFRARED -> true
            adapter.protocol == RemoteProtocol.WEBSOCKET -> device.isPaired && activeSession != null
            else -> device.isPaired
        }
        val authOk = permissionGranted && roleAllowed && pairingAllowed
        val authDetail = when {
            !permissionGranted -> "Required runtime or device permission is denied."
            !roleAllowed -> "Current role (${role.label}) is not authorized to send '$commandKey'."
            !pairingAllowed -> "Device requires explicit pairing and an active trusted session."
            else -> "Role (${role.label}), pairing, and permissions verified."
        }
        steps += OrchestrationStep(7, "Check authorization", authOk, authDetail)
        if (!authOk) {
            return OrchestrationResult(
                status = OrchestrationStatus.REJECTED,
                detectedLanguage = parsed.detectedLanguage,
                summary = "Blocked: $authDetail",
                steps = steps,
                targetDevice = device,
                parsedIntent = parsed
            )
        }

        if (!connectionOk) {
            return OrchestrationResult(
                status = OrchestrationStatus.FAILED,
                detectedLanguage = parsed.detectedLanguage,
                summary = "Unavailable: ${steps.last { it.number == 4 }.detail}",
                steps = steps,
                targetDevice = device,
                parsedIntent = parsed
            )
        }

        // Step 8: Request confirmation for sensitive/disruptive actions or two-step policy
        val isDisruptive = commandKey in setOf("POWER", "LOCK_PC", "LOCK", "UNLOCK", "DISCONNECT") &&
            (parameter.equals("OFF", ignoreCase = true) || commandKey != "POWER")
        val requiresConfirmation = (isSensitive || isDisruptive || requireTwoStepSensitiveProvider()) && !userConfirmed
        steps += OrchestrationStep(
            8,
            "Confirmation gate",
            !requiresConfirmation,
            if (requiresConfirmation) "Explicit user confirmation required before executing '$commandKey' on ${device.name}."
            else "Confirmed and authorized."
        )
        if (requiresConfirmation || !executeIfAllowed) {
            val req = PendingAiCommandConfirmation(
                id = "aic_${device.id}_$commandKey",
                deviceId = device.id,
                deviceName = device.name,
                commandKey = commandKey,
                parameter = parameter,
                reason = if (isSensitive) {
                    "Sensitive action: confirm sending '$commandKey' ${parameter.ifBlank { "" }} to ${device.name}.".trim()
                } else {
                    "Review & confirm: send '$commandKey' ${parameter.ifBlank { "" }} to ${device.name}?".trim()
                },
                detectedLanguage = parsed.detectedLanguage,
                isSensitive = isSensitive,
                createdAtMs = nowMs
            )
            return OrchestrationResult(
                status = OrchestrationStatus.NEEDS_CONFIRMATION,
                detectedLanguage = parsed.detectedLanguage,
                summary = req.reason,
                steps = steps,
                targetDevice = device,
                confirmationRequest = req,
                parsedIntent = parsed
            )
        }

        // Step 9: Duplicate-command guard + execute through UniversalRemoteControlEngine
        val dedupeKey = idempotencyKey ?: "${device.id}:$commandKey:${parameter.trim().uppercase()}"
        synchronized(recentExecutions) {
            val prev = recentExecutions[dedupeKey]
            if (prev != null && nowMs - prev < duplicateWindowMs) {
                steps += OrchestrationStep(9, "Execute via remote engine", false, "Duplicate command suppressed within ${duplicateWindowMs}ms.")
                return OrchestrationResult(
                    status = OrchestrationStatus.REJECTED,
                    detectedLanguage = parsed.detectedLanguage,
                    summary = "Duplicate command prevented for ${device.name} → $commandKey.",
                    steps = steps,
                    targetDevice = device,
                    parsedIntent = parsed
                )
            }
            recentExecutions[dedupeKey] = nowMs
            if (recentExecutions.size > 64) {
                val oldest = recentExecutions.entries.first().key
                recentExecutions.remove(oldest)
            }
        }

        val outcome = try {
            engine.execute(
                request = RemoteCommandRequest(
                    deviceId = device.id,
                    commandKey = commandKey,
                    parameter = parameter,
                    source = CommandSource.AI,
                    userConfirmed = userConfirmed,
                    permissionGranted = permissionGranted,
                    isAiInitiated = true
                ),
                requireTwoStepSensitive = requireTwoStepSensitiveProvider()
            )
        } catch (e: CancellationException) {
            steps += OrchestrationStep(9, "Execute via remote engine", false, "Cancelled by user.")
            return OrchestrationResult(
                status = OrchestrationStatus.CANCELLED,
                detectedLanguage = parsed.detectedLanguage,
                summary = "Command cancelled before completion.",
                steps = steps,
                targetDevice = device,
                parsedIntent = parsed
            )
        }

        val transportSucceeded = outcome.status == RemoteOutcomeStatus.SENT ||
            outcome.status == RemoteOutcomeStatus.CONFIRMED ||
            (commandKey == "DISCONNECT" && outcome.status == RemoteOutcomeStatus.DISCONNECTED)
        steps += OrchestrationStep(9, "Execute via remote engine", transportSucceeded, outcome.message)

        // Step 10: Verify execution result honestly
        val verified = outcome.status == RemoteOutcomeStatus.CONFIRMED ||
            (transportSucceeded && outcome.protocolUsed != RemoteProtocol.INFRARED)
        val verifyDetail = when {
            outcome.status == RemoteOutcomeStatus.CONFIRMED -> "Device acknowledged command execution."
            outcome.status == RemoteOutcomeStatus.SENT && outcome.protocolUsed == RemoteProtocol.INFRARED ->
                "IR signal sent (one-way transport cannot verify physical device state)."
            transportSucceeded -> "Dispatched to ${device.name}; awaiting device telemetry if supported."
            else -> "Execution did not succeed: ${outcome.status.displayLabel}."
        }
        steps += OrchestrationStep(10, "Verify result", verified || transportSucceeded, verifyDetail)

        // Step 11: Honest final report
        val finalStatus = when {
            transportSucceeded -> OrchestrationStatus.EXECUTED
            outcome.status == RemoteOutcomeStatus.CONFIRMATION_REQUIRED -> OrchestrationStatus.NEEDS_CONFIRMATION
            outcome.status == RemoteOutcomeStatus.UNSUPPORTED -> OrchestrationStatus.UNSUPPORTED
            outcome.status == RemoteOutcomeStatus.PERMISSION_DENIED ||
                outcome.status == RemoteOutcomeStatus.PAIRING_REQUIRED -> OrchestrationStatus.REJECTED
            else -> OrchestrationStatus.FAILED
        }
        steps += OrchestrationStep(11, "Report honest result", transportSucceeded, outcome.message)

        return OrchestrationResult(
            status = finalStatus,
            detectedLanguage = parsed.detectedLanguage,
            summary = if (outcome.status == RemoteOutcomeStatus.SENT && outcome.protocolUsed == RemoteProtocol.INFRARED) {
                "${outcome.message} (IR is one-way — physical response cannot be confirmed automatically.)"
            } else {
                outcome.message
            },
            steps = steps,
            targetDevice = device,
            remoteOutcome = outcome,
            parsedIntent = parsed
        )
    }

    private fun validateParameter(commandKey: String, rawParam: String): Pair<Boolean, String> {
        val param = rawParam.trim()
        return when (commandKey) {
            "TEMP_SET" -> {
                val m = TEMP_VALUE_REGEX.matchEntire(param)
                val value = m?.groupValues?.get(1)?.toIntOrNull()
                if (value == null) {
                    false to "Temperature must be a valid Celsius number (e.g., 22C)."
                } else if (value !in AC_MIN_TEMP_C..AC_MAX_TEMP_C) {
                    false to "Temperature $value°C is outside safe AC range ($AC_MIN_TEMP_C–$AC_MAX_TEMP_C°C)."
                } else {
                    true to "Validated AC target temperature: $value°C."
                }
            }
            "FAN_SPEED" -> {
                if (param.isEmpty() || param.uppercase() in FAN_SPEED_ALLOWED) {
                    true to "Fan speed '${param.ifBlank { "cycle" }}' accepted."
                } else {
                    false to "Unsupported fan speed '$param'. Use 1–5, LOW, MEDIUM, HIGH, or AUTO."
                }
            }
            "POWER" -> {
                if (param.isEmpty() || param.uppercase() in setOf("ON", "OFF", "TOGGLE")) {
                    true to "Power parameter '${param.ifBlank { "TOGGLE" }}' accepted."
                } else {
                    false to "Invalid POWER parameter '$param'. Use ON, OFF, or TOGGLE."
                }
            }
            else -> true to if (param.isEmpty()) "No parameter required." else "Parameter validated."
        }
    }
}
