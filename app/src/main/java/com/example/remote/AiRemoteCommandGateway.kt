package com.example.remote

import com.example.data.local.DeviceEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.CommandSource
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities

/**
 * Phase 03 safe structured command interface prepared for future Gemini AI integration.
 * Does NOT implement full Gemini automation (deferred to later phase).
 *
 * Strictly enforces the 6-step validation pipeline:
 * 1. Identify intended device
 * 2. Check device connection state
 * 3. Check supported capabilities
 * 4. Check pairing/authorization
 * 5. Ask for confirmation when required
 * 6. Execute and report real success or failure
 */
class AiRemoteCommandGateway(
    private val engine: UniversalRemoteControlEngine,
    private val devicesProvider: () -> List<DeviceEntity>,
    private val sessionsProvider: () -> List<TrustedSessionEntity>,
    private val hardwareProvider: () -> HardwareCapabilities,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {

    /**
     * Parses a concise structured user phrase into a candidate AiRemoteIntent without
     * invoking any LLM network calls. Returns null when the intent is ambiguous.
     */
    fun parseSimpleIntent(prompt: String, selectedDeviceId: String? = null): AiRemoteIntent? {
        val lower = prompt.trim().lowercase()
        if (lower.isEmpty()) return null
        return when {
            "turn on" in lower && "tv" in lower -> AiRemoteIntent(
                rawPrompt = prompt,
                targetDeviceId = selectedDeviceId,
                targetDeviceName = "TV",
                commandKey = "POWER",
                parameter = "ON"
            )
            ("increase" in lower || "warmer" in lower || "raise" in lower) &&
                ("ac" in lower || "temp" in lower) -> AiRemoteIntent(
                rawPrompt = prompt,
                targetDeviceId = selectedDeviceId,
                targetDeviceName = "AC",
                commandKey = "TEMP_UP",
                parameter = "+1"
            )
            ("decrease" in lower || "cooler" in lower || "lower" in lower) &&
                ("ac" in lower || "temp" in lower) -> AiRemoteIntent(
                rawPrompt = prompt,
                targetDeviceId = selectedDeviceId,
                targetDeviceName = "AC",
                commandKey = "TEMP_DOWN",
                parameter = "-1"
            )
            "pause" in lower && ("pc" in lower || "computer" in lower || "media" in lower) -> AiRemoteIntent(
                rawPrompt = prompt,
                targetDeviceId = selectedDeviceId,
                targetDeviceName = "PC",
                commandKey = "PLAY_PAUSE",
                parameter = "PAUSE"
            )
            "turn off" in lower && ("light" in lower || "bulb" in lower || "lamp" in lower) -> AiRemoteIntent(
                rawPrompt = prompt,
                targetDeviceId = selectedDeviceId,
                targetDeviceName = "light",
                commandKey = "POWER",
                parameter = "OFF"
            )
            else -> null
        }
    }

    suspend fun validateAndOptionallyExecute(
        intent: AiRemoteIntent,
        executeIfAllowed: Boolean = false,
        userConfirmed: Boolean = false,
        requireTwoStepConfirmation: Boolean = true,
        permissionGranted: Boolean = true
    ): AiRemoteValidationResult {
        val steps = mutableListOf<AiValidationStep>()
        val devices = devicesProvider()
        val now = clockMs()

        // Step 1: Identify intended device
        val resolvedDevice = resolveTargetDevice(intent, devices)
        if (resolvedDevice == null) {
            steps.add(AiValidationStep(1, "Identify device", false, "No matching device found."))
            return AiRemoteValidationResult(
                intent = intent,
                resolvedDeviceId = null,
                resolvedDeviceName = null,
                allowed = false,
                requiresConfirmation = false,
                steps = steps,
                summary = "Blocked: target device could not be identified."
            )
        }
        steps.add(AiValidationStep(1, "Identify device", true, "Matched '${resolvedDevice.name}'."))

        val hardware = hardwareProvider()
        val activeSession = sessionsProvider().firstOrNull {
            it.deviceId == resolvedDevice.id && it.isActive && it.expiresAt > now
        }
        val adapter = ProtocolAdapterRegistry.selectBestAdapter(
            device = resolvedDevice,
            hardware = hardware,
            hasActiveSession = activeSession != null,
            permissionGranted = permissionGranted
        )

        // Step 2: Check device connection state / hardware availability
        val connectionOk = when {
            resolvedDevice.compatStatus == CompatibilityStatus.NOT_SUPPORTED.name -> false
            adapter.protocol == RemoteProtocol.INFRARED -> hardware.hasIrEmitter
            else -> resolvedDevice.isOnline && adapter.isAvailable
        }
        steps.add(
            AiValidationStep(
                2,
                "Check connection",
                connectionOk,
                if (connectionOk) "${adapter.protocol.displayName} connection available."
                else adapter.detail.ifBlank { "${resolvedDevice.name} is offline or unavailable." }
            )
        )

        // Step 3: Check supported capability
        val normalizedCmd = intent.commandKey.trim().uppercase()
        val capabilityOk = resolvedDevice.compatStatus != CompatibilityStatus.NOT_SUPPORTED.name &&
            CommandMappings.isCommandVerified(resolvedDevice, normalizedCmd)
        steps.add(
            AiValidationStep(
                3,
                "Check capability",
                capabilityOk,
                if (capabilityOk) "'$normalizedCmd' is verified for ${resolvedDevice.model}."
                else "'$normalizedCmd' is not supported by ${resolvedDevice.model}."
            )
        )

        // Step 4: Check authorization & pairing
        val authOk = when {
            !permissionGranted -> false
            adapter.protocol == RemoteProtocol.INFRARED -> true
            adapter.protocol == RemoteProtocol.WEBSOCKET -> resolvedDevice.isPaired && activeSession != null
            else -> resolvedDevice.isPaired
        }
        steps.add(
            AiValidationStep(
                4,
                "Check authorization",
                authOk,
                if (authOk) "Device pairing and permissions satisfied."
                else "Explicit pairing, active session, or permission is required."
            )
        )

        // Step 5: Ask for confirmation when required
        val isSensitive = CommandMappings.isSensitiveCommand(normalizedCmd, resolvedDevice.isSensitive)
        val needsConfirmation = (isSensitive || requireTwoStepConfirmation) && !userConfirmed
        steps.add(
            AiValidationStep(
                5,
                "Confirmation gate",
                !needsConfirmation,
                if (needsConfirmation) "User confirmation required before AI triggers '$normalizedCmd' on ${resolvedDevice.name}."
                else "Confirmed and eligible for execution."
            )
        )

        val preflightOk = connectionOk && capabilityOk && authOk
        if (!preflightOk) {
            val firstFailure = steps.firstOrNull { !it.passed }?.detail ?: "Validation failed."
            return AiRemoteValidationResult(
                intent = intent,
                resolvedDeviceId = resolvedDevice.id,
                resolvedDeviceName = resolvedDevice.name,
                allowed = false,
                requiresConfirmation = false,
                steps = steps,
                summary = "Blocked: $firstFailure"
            )
        }

        if (needsConfirmation) {
            return AiRemoteValidationResult(
                intent = intent,
                resolvedDeviceId = resolvedDevice.id,
                resolvedDeviceName = resolvedDevice.name,
                allowed = false,
                requiresConfirmation = true,
                steps = steps,
                summary = "Confirmation required: ${resolvedDevice.name} → $normalizedCmd."
            )
        }

        if (!executeIfAllowed) {
            steps.add(AiValidationStep(6, "Execute command", true, "Preflight passed (not executed)."))
            return AiRemoteValidationResult(
                intent = intent,
                resolvedDeviceId = resolvedDevice.id,
                resolvedDeviceName = resolvedDevice.name,
                allowed = true,
                requiresConfirmation = false,
                steps = steps,
                summary = "Validated and ready: ${resolvedDevice.name} → $normalizedCmd."
            )
        }

        // Step 6: Execute and report real success or failure
        val outcome = engine.execute(
            request = RemoteCommandRequest(
                deviceId = resolvedDevice.id,
                commandKey = normalizedCmd,
                parameter = intent.parameter,
                source = CommandSource.AI,
                userConfirmed = userConfirmed,
                permissionGranted = permissionGranted,
                isAiInitiated = true
            ),
            requireTwoStepSensitive = requireTwoStepConfirmation
        )
        val execPassed = outcome.status == RemoteOutcomeStatus.SENT ||
            outcome.status == RemoteOutcomeStatus.CONFIRMED
        steps.add(AiValidationStep(6, "Execute command", execPassed, outcome.message))

        return AiRemoteValidationResult(
            intent = intent,
            resolvedDeviceId = resolvedDevice.id,
            resolvedDeviceName = resolvedDevice.name,
            allowed = execPassed,
            requiresConfirmation = outcome.requiresConfirmation,
            steps = steps,
            summary = outcome.message,
            outcome = outcome
        )
    }

    private fun resolveTargetDevice(intent: AiRemoteIntent, devices: List<DeviceEntity>): DeviceEntity? {
        if (!intent.targetDeviceId.isNullOrBlank()) {
            devices.firstOrNull { it.id == intent.targetDeviceId }?.let { return it }
        }
        val nameHint = intent.targetDeviceName?.trim()?.lowercase().orEmpty()
        if (nameHint.isEmpty()) return null
        devices.firstOrNull { it.name.equals(nameHint, ignoreCase = true) }?.let { return it }
        devices.firstOrNull { it.name.lowercase().contains(nameHint) }?.let { return it }
        return when (nameHint) {
            "tv" -> devices.firstOrNull { CommandMappings.classifyArchetype(it) == RemoteArchetype.TV }
            "ac" -> devices.firstOrNull { CommandMappings.classifyArchetype(it) == RemoteArchetype.AC }
            "fan" -> devices.firstOrNull { CommandMappings.classifyArchetype(it) == RemoteArchetype.FAN }
            "pc", "computer", "laptop" -> devices.firstOrNull { CommandMappings.classifyArchetype(it) == RemoteArchetype.PC }
            "light", "bulb", "lamp" -> devices.firstOrNull {
                CommandMappings.classifyArchetype(it) == RemoteArchetype.SMART_HOME &&
                    CommandMappings.smartHomeSubtype(it) == SmartHomeSubtype.BULB
            }
            else -> null
        }
    }
}
