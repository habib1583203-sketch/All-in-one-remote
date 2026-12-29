package com.example.engine

import com.example.data.local.AppNotificationEntity
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.SecurityLogEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.CommandExecutionResult
import com.example.data.model.CommandSource
import com.example.data.model.CommandStatus
import com.example.data.model.CompatibilityStatus
import com.example.data.model.ExecutionMode
import com.example.data.model.MultiTaskItem
import com.example.data.model.PermissionScope
import com.example.data.model.ProtocolType
import com.example.data.model.UserRole
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import java.util.UUID

/**
 * Central Remote Engine uniting the 12 core architectural modules:
 * 1. Device Manager       2. Connection Manager   3. Protocol Manager
 * 4. Command Engine       5. Permission Manager   6. Compatibility Manager
 * 7. Multi-Task Engine    8. Result Manager       9. Profile Database (via Repo)
 * 10. Automation Engine  11. Notification Manager 12. Diagnostic Engine
 */
class CentralRemoteEngine(private val adapters: ProtocolAdapters) {

    data class ValidationOutcome(
        val allowed: Boolean,
        val requiresConfirmation: Boolean = false,
        val failureReason: String? = null
    )

    // Module 5 & 6: Permission Manager + Compatibility Manager
    fun validateCommand(
        device: DeviceEntity,
        action: String,
        role: UserRole,
        requireTwoStepSensitive: Boolean,
        activeSession: TrustedSessionEntity?,
        confirmationGranted: Boolean
    ): ValidationOutcome {
        // Never allow unsupported actions
        val supported = device.supportedCommandsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (device.compatStatus == CompatibilityStatus.NOT_SUPPORTED.name) {
            return ValidationOutcome(
                allowed = false,
                failureReason = "${device.name} is marked Not Supported (requires external bridge hardware)."
            )
        }
        if (action !in supported && action != "STATUS_READ" && action != "DISCONNECT") {
            return ValidationOutcome(
                allowed = false,
                failureReason = "Action '$action' is not supported by ${device.model}."
            )
        }

        // Guest & Family RBAC checks
        val requiredScope = scopeForAction(action)
        if (role == UserRole.GUEST && requiredScope.isSensitive) {
            return ValidationOutcome(
                allowed = false,
                failureReason = "Guest role is blocked from sensitive scope: ${requiredScope.label}."
            )
        }

        // Session scope check for paired PC/Companion devices
        if (activeSession != null) {
            if (!activeSession.isActive || activeSession.expiresAt <= System.currentTimeMillis()) {
                return ValidationOutcome(
                    allowed = false,
                    failureReason = "Session expired or revoked. Re-pair ${device.name}."
                )
            }
            val grantedScopes = activeSession.scopesCsv.split(",").map { it.trim() }
            if (requiredScope.key !in grantedScopes && action != "DISCONNECT") {
                return ValidationOutcome(
                    allowed = false,
                    failureReason = "Permission scope '${requiredScope.label}' not granted for this session."
                )
            }
        }

        // Sensitive action 2-step confirmation gate
        val sensitive = device.isSensitive || requiredScope.isSensitive ||
            action in setOf("UNLOCK", "ARM_AWAY", "DISARM", "LOCK_PC", "OPEN")
        if (sensitive && requireTwoStepSensitive && !confirmationGranted) {
            return ValidationOutcome(
                allowed = false,
                requiresConfirmation = true,
                failureReason = "Explicit confirmation required for sensitive action '$action' on ${device.name}."
            )
        }

        return ValidationOutcome(allowed = true)
    }

    // Module 4 & 8: Command Engine + Result Verification Manager
    suspend fun executeCommand(
        device: DeviceEntity,
        action: String,
        parameter: String,
        source: CommandSource,
        role: UserRole,
        requireTwoStepSensitive: Boolean,
        activeSession: TrustedSessionEntity?,
        confirmationGranted: Boolean,
        onRecordHistory: suspend (CommandHistoryEntity) -> Unit,
        onRecordSecurity: suspend (SecurityLogEntity) -> Unit,
        onNotify: suspend (AppNotificationEntity) -> Unit
    ): CommandExecutionResult {
        val commandId = UUID.randomUUID().toString()
        val start = System.currentTimeMillis()

        val validation = validateCommand(
            device = device,
            action = action,
            role = role,
            requireTwoStepSensitive = requireTwoStepSensitive,
            activeSession = activeSession,
            confirmationGranted = confirmationGranted
        )

        if (!validation.allowed) {
            val status = if (validation.requiresConfirmation) CommandStatus.SUBMITTED else CommandStatus.ACTION_FAILED
            val reason = validation.failureReason ?: "Blocked by policy."
            if (!validation.requiresConfirmation) {
                onRecordHistory(
                    CommandHistoryEntity(
                        id = UUID.randomUUID().toString(),
                        commandId = commandId,
                        deviceId = device.id,
                        deviceName = device.name,
                        source = source.label,
                        action = action,
                        parameter = parameter,
                        status = status.name,
                        errorReason = reason,
                        latencyMs = System.currentTimeMillis() - start
                    )
                )
                onRecordSecurity(
                    SecurityLogEntity(
                        id = UUID.randomUUID().toString(),
                        eventType = "COMMAND_BLOCKED",
                        actor = "${role.label}/${source.label}",
                        targetId = device.id,
                        outcome = "DENIED",
                        details = reason
                    )
                )
            }
            return CommandExecutionResult(
                commandId = commandId,
                deviceId = device.id,
                deviceName = device.name,
                action = action,
                status = status,
                detail = reason,
                latencyMs = System.currentTimeMillis() - start,
                requiresUserConfirmation = validation.requiresConfirmation
            )
        }

        // Route honestly to protocol adapter
        val protocol = ProtocolType.entries.firstOrNull { it.name == device.protocol } ?: ProtocolType.WIFI_MDNS
        val (status, detail) = when {
            action == "DISCONNECT" -> {
                CommandStatus.ACTION_CONFIRMED to "Local session disconnected cleanly."
            }
            protocol == ProtocolType.INFRARED -> {
                val (sent, msg) = adapters.transmitIrCommand(action)
                if (sent) CommandStatus.SENT to msg else CommandStatus.ACTION_FAILED to msg
            }
            protocol.requiresBridge -> {
                CommandStatus.ACTION_FAILED to
                    "${protocol.displayLabel} requires a paired external bridge hub before commands can be delivered."
            }
            !device.isPaired || !device.isOnline -> {
                CommandStatus.ACTION_FAILED to
                    "${device.name} is offline/unpaired. Discover and approve pairing before sending '$action'."
            }
            else -> {
                // Transmit real HMAC-signed JSON envelope matching protocol-v1.schema.json over wss://
                val hostPort = device.address.trim()
                val portText = hostPort.substringAfterLast(":", "")
                val portInt = portText.toIntOrNull()
                val validEndpoint = hostPort.contains(":") && portInt != null && portInt in 1..65535
                if (!validEndpoint) {
                    CommandStatus.ACTION_FAILED to "No valid host:port endpoint stored for ${device.name}."
                } else if (activeSession == null || activeSession.hmacSecretBase64.isBlank()) {
                    CommandStatus.ACTION_FAILED to "No active session signing secret for ${device.name}. Re-pair first."
                } else {
                    val requiredScope = scopeForAction(action)
                    adapters.sendSignedEnvelope(
                        hostPort = hostPort,
                        sessionId = activeSession.sessionId,
                        hmacSecret = activeSession.hmacSecretBase64,
                        commandId = commandId,
                        targetDeviceId = device.id,
                        action = action,
                        parameter = parameter,
                        requiredScope = requiredScope.key,
                        requiresConfirmation = device.isSensitive || requiredScope.isSensitive
                    )
                }
            }
        }

        val latency = System.currentTimeMillis() - start
        onRecordHistory(
            CommandHistoryEntity(
                id = UUID.randomUUID().toString(),
                commandId = commandId,
                deviceId = device.id,
                deviceName = device.name,
                source = source.label,
                action = action,
                parameter = parameter,
                status = status.name,
                errorReason = if (status == CommandStatus.ACTION_FAILED) detail else null,
                latencyMs = latency
            )
        )

        if (status == CommandStatus.ACTION_FAILED) {
            onNotify(
                AppNotificationEntity(
                    id = UUID.randomUUID().toString(),
                    severity = "WARNING",
                    title = "${device.name}: $action failed",
                    body = detail,
                    relatedDeviceId = device.id
                )
            )
        }

        return CommandExecutionResult(
            commandId = commandId,
            deviceId = device.id,
            deviceName = device.name,
            action = action,
            status = status,
            detail = detail,
            latencyMs = latency
        )
    }

    // Module 7: Multi-Task Engine with failure isolation
    suspend fun executeMultiTask(
        items: List<MultiTaskItem>,
        mode: ExecutionMode,
        delaySeconds: Int,
        devicesById: Map<String, DeviceEntity>,
        role: UserRole,
        requireTwoStepSensitive: Boolean,
        confirmationGranted: Boolean,
        sessionLookup: suspend (String) -> TrustedSessionEntity?,
        onRecordHistory: suspend (CommandHistoryEntity) -> Unit,
        onRecordSecurity: suspend (SecurityLogEntity) -> Unit,
        onNotify: suspend (AppNotificationEntity) -> Unit
    ): List<MultiTaskItem> = coroutineScope {
        suspend fun runOne(item: MultiTaskItem): MultiTaskItem {
            val device = devicesById[item.deviceId]
                ?: return item.copy(
                    status = CommandStatus.ACTION_FAILED,
                    resultDetail = "Device no longer exists.",
                    attempts = item.attempts + 1
                )
            val result = executeCommand(
                device = device,
                action = item.action,
                parameter = item.parameter,
                source = CommandSource.MULTI_TASK,
                role = role,
                requireTwoStepSensitive = requireTwoStepSensitive,
                activeSession = sessionLookup(device.id),
                confirmationGranted = confirmationGranted,
                onRecordHistory = onRecordHistory,
                onRecordSecurity = onRecordSecurity,
                onNotify = onNotify
            )
            return item.copy(
                status = result.status,
                resultDetail = result.detail,
                attempts = item.attempts + 1
            )
        }

        when (mode) {
            ExecutionMode.PARALLEL -> items.map { async { runOne(it) } }.awaitAll()
            ExecutionMode.SEQUENTIAL -> buildList {
                items.forEachIndexed { idx, item ->
                    if (idx > 0 && delaySeconds > 0) delay(delaySeconds * 1000L)
                    add(runOne(item))
                }
            }
        }
    }

    // Module 12: Diagnostic Engine
    fun diagnoseEnvironment(
        activeSessionCount: Int = 0,
        pendingOfflineSyncCount: Int = 0,
        isCloudSignedIn: Boolean = false,
        offlineModeEnabled: Boolean = false
    ): List<String> {
        val hw = adapters.inspectHardware()
        return buildList {
            add("Protocol contract: v1.0.0 (mutual HMAC-SHA256 + replay guard)")
            add("Android API ${hw.sdkInt}: " + if (hw.isOnline) "Internet reachable" else "Offline (local mode ready)")
            add(
                if (offlineModeEnabled) "Offline-first mode enabled — using local command interpreter"
                else "Hybrid mode active — Gemini cloud AI available when online"
            )
            add(
                if (isCloudSignedIn) "Cloud Sync: Signed in (Firestore owner-isolated; $pendingOfflineSyncCount queued offline)"
                else "Cloud Sync: Signed out (local Room DB active; $pendingOfflineSyncCount queued offline)"
            )
            add("Active paired LAN/companion sessions: $activeSessionCount")
            add(if (hw.hasWifi) "Wi-Fi/Ethernet LAN active" else "No active Wi-Fi/Ethernet transport")
            add(
                if (hw.hasIrEmitter) "IR blaster hardware detected (38kHz supported)"
                else "No built-in IR blaster — external USB-C/Wi-Fi IR bridge required"
            )
            add(
                if (hw.hasBluetooth) {
                    if (hw.isBluetoothEnabled) "Bluetooth radio enabled" else "Bluetooth radio present but disabled"
                } else "No Bluetooth hardware reported"
            )
            add(if (hw.hasBle) "Bluetooth LE supported" else "Bluetooth LE unavailable")
            add(
                if (hw.hasSpeechRecognizer) "On-device SpeechRecognizer available"
                else "Speech recognition service unavailable on this image"
            )
        }
    }

    private fun scopeForAction(action: String): PermissionScope = when (action) {
        "LOCK", "UNLOCK", "ARM_AWAY", "DISARM", "OPEN", "CLOSE" -> PermissionScope.SECURITY_CONTROL
        "POWER", "LOCK_PC" -> PermissionScope.POWER
        "VOL_UP", "VOL_DOWN", "MUTE" -> PermissionScope.VOLUME
        "PLAY_PAUSE", "NEXT", "PREV", "CH_UP", "CH_DOWN", "INPUT" -> PermissionScope.MEDIA
        "MOUSE_PAD", "KEYBOARD_TEXT", "UP", "DOWN", "LEFT", "RIGHT", "OK", "BACK", "HOME", "MENU",
        "SLIDE_NEXT", "SLIDE_PREV" -> PermissionScope.INPUT
        "TEMP_UP", "TEMP_DOWN", "MODE_COOL", "MODE_HEAT", "MODE_DRY", "FAN_SPEED", "SWING", "TURBO",
        "TIMER" -> PermissionScope.CLIMATE
        "BRIGHTNESS_UP", "BRIGHTNESS_DOWN", "COLOR_TEMP", "RGB_PRESET", "SCENE",
        "LIGHT_TOGGLE" -> PermissionScope.LIGHTING
        "CLIPBOARD_SYNC" -> PermissionScope.CLIPBOARD
        "FILE_SEND" -> PermissionScope.FILE_TRANSFER
        "SCREEN_SHARE", "SCREEN_SHARE_CONSENT", "REMOTE_ASSIST" -> PermissionScope.SCREEN_SHARE
        "DISCONNECT" -> PermissionScope.VIEW
        else -> PermissionScope.VIEW
    }
}
