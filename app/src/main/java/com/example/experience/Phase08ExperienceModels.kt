package com.example.experience

import androidx.compose.runtime.Immutable
import com.example.data.local.AutomationEntity
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.TrustedSessionEntity
import com.example.intelligence.DriverDiagnosticReport
import com.example.intelligence.DriverHealthStatus
import com.example.remote.CommandMappings

/**
 * Phase 08 — Pure, deterministic domain helpers for:
 * - Personalized Dashboard snapshot (real state only, zero invented counts)
 * - Smart Scene / Routine pre-flight validation & honest partial-failure summary
 * - Activity & Command History filtering
 * - Notification permission & event-dedupe policy
 * - Safe Update Metadata validation
 */
@Immutable
data class DashboardSnapshot(
    val totalDevices: Int,
    val connectedDevices: Int,
    val pairedDevices: Int,
    val favoriteDevices: Int,
    val availableRemotes: Int,
    val recentlyUsedDevices: List<DeviceEntity>,
    val discoveryStatusLabel: String,
    val lastActivityLabel: String,
    val isOffline: Boolean,
    val healthyDriversCount: Int,
    val degradedOrUnavailableDriversCount: Int
)

object DashboardStateBuilder {

    fun build(
        devices: List<DeviceEntity>,
        sessions: List<TrustedSessionEntity>,
        history: List<CommandHistoryEntity>,
        driverDiagnostics: List<DriverDiagnosticReport>,
        discoveryStatus: String,
        isOfflineMode: Boolean,
        hasNetwork: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): DashboardSnapshot {
        val activeSessionIds = sessions
            .filter { it.isActive && it.expiresAt > nowMs }
            .map { it.deviceId }
            .toSet()

        val recentDeviceIds = history
            .sortedByDescending { it.timestamp }
            .map { it.deviceId }
            .distinct()
            .take(5)
        val devicesById = devices.associateBy { it.id }
        val recentlyUsed = recentDeviceIds.mapNotNull { devicesById[it] }
            .ifEmpty { devices.filter { it.lastSeenAt > 0L }.sortedByDescending { it.lastSeenAt }.take(5) }

        val lastEntry = history.maxByOrNull { it.timestamp }
        val lastActivity = if (lastEntry != null) {
            "${lastEntry.deviceName} • ${lastEntry.action} (${lastEntry.status})"
        } else {
            "No activity yet"
        }

        val healthy = driverDiagnostics.count { it.driverHealth == DriverHealthStatus.HEALTHY }
        val degradedOrUnavailable = driverDiagnostics.count { it.driverHealth != DriverHealthStatus.HEALTHY }

        return DashboardSnapshot(
            totalDevices = devices.size,
            connectedDevices = devices.count { it.isOnline || it.id in activeSessionIds },
            pairedDevices = devices.count { it.isPaired },
            favoriteDevices = devices.count { it.isFavorite },
            availableRemotes = devices.count { CommandMappings.verifiedCommandsFor(it).isNotEmpty() },
            recentlyUsedDevices = recentlyUsed,
            discoveryStatusLabel = discoveryStatus.ifBlank { "Idle" },
            lastActivityLabel = lastActivity,
            isOffline = isOfflineMode || !hasNetwork,
            healthyDriversCount = healthy,
            degradedOrUnavailableDriversCount = degradedOrUnavailable
        )
    }
}

@Immutable
data class SceneStepValidation(
    val deviceId: String,
    val deviceName: String,
    val commandKey: String,
    val parameter: String,
    val isValid: Boolean,
    val requiresConfirmation: Boolean,
    val issueReason: String? = null
)

@Immutable
data class SceneValidationResult(
    val automationId: String,
    val sceneName: String,
    val steps: List<SceneStepValidation>,
    val canRunAll: Boolean,
    val hasPartialIssues: Boolean,
    val requiresConfirmation: Boolean,
    val summary: String
)

object SceneValidator {

    fun validateScene(
        automation: AutomationEntity,
        devices: List<DeviceEntity>,
        sessions: List<TrustedSessionEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): SceneValidationResult {
        val devicesById = devices.associateBy { it.id }
        val activeSessions = sessions.filter { it.isActive && it.expiresAt > nowMs }.map { it.deviceId }.toSet()
        val rawSteps = automation.actionsSpec
            .split("|")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val validated = rawSteps.map { raw ->
            val parts = raw.split(":")
            val devId = parts.getOrNull(0)?.trim().orEmpty()
            val cmd = parts.getOrNull(1)?.trim()?.uppercase().orEmpty()
            val param = parts.getOrNull(2)?.trim().orEmpty()
            val device = devicesById[devId]

            when {
                device == null -> SceneStepValidation(
                    deviceId = devId,
                    deviceName = "Missing Device",
                    commandKey = cmd,
                    parameter = param,
                    isValid = false,
                    requiresConfirmation = false,
                    issueReason = "Device '$devId' is no longer in your device list."
                )
                !CommandMappings.isCommandVerified(device, cmd) -> SceneStepValidation(
                    deviceId = devId,
                    deviceName = device.name,
                    commandKey = cmd,
                    parameter = param,
                    isValid = false,
                    requiresConfirmation = false,
                    issueReason = "Command '$cmd' is not verified for ${device.name}."
                )
                device.protocol != "INFRARED" && (!device.isPaired || devId !in activeSessions) -> SceneStepValidation(
                    deviceId = devId,
                    deviceName = device.name,
                    commandKey = cmd,
                    parameter = param,
                    isValid = false,
                    requiresConfirmation = CommandMappings.isSensitiveCommand(cmd, device.isSensitive),
                    issueReason = "${device.name} requires explicit pairing and active authorization."
                )
                else -> SceneStepValidation(
                    deviceId = devId,
                    deviceName = device.name,
                    commandKey = cmd,
                    parameter = param,
                    isValid = true,
                    requiresConfirmation = CommandMappings.isSensitiveCommand(cmd, device.isSensitive)
                )
            }
        }

        val failedCount = validated.count { !it.isValid }
        val okCount = validated.count { it.isValid }
        val needsConfirm = validated.any { it.requiresConfirmation }
        val summary = when {
            validated.isEmpty() -> "Scene contains no commands."
            failedCount == 0 -> "All $okCount step(s) passed validation."
            okCount == 0 -> "Scene cannot run: all $failedCount step(s) failed validation."
            else -> "Partial validation: $okCount ready, $failedCount blocked."
        }

        return SceneValidationResult(
            automationId = automation.id,
            sceneName = automation.name,
            steps = validated,
            canRunAll = validated.isNotEmpty() && failedCount == 0,
            hasPartialIssues = failedCount > 0 && okCount > 0,
            requiresConfirmation = needsConfirm,
            summary = summary
        )
    }

    fun summarizeExecution(succeeded: Int, failed: Int, cancelled: Boolean): String = when {
        cancelled -> "Scene cancelled after $succeeded completed step(s) and $failed failed step(s)."
        failed == 0 && succeeded > 0 -> "Scene completed: $succeeded step(s) succeeded."
        succeeded == 0 -> "Scene failed: $failed step(s) could not be completed."
        else -> "Partial result: $succeeded succeeded, $failed failed. Review failed devices."
    }
}

enum class ActivityOutcomeFilter(val label: String) {
    ALL("All"),
    SUCCESS("Success"),
    FAILED("Failed")
}

object ActivityHistoryFilter {
    fun filter(
        entries: List<CommandHistoryEntity>,
        query: String,
        deviceFilterId: String?,
        outcomeFilter: ActivityOutcomeFilter
    ): List<CommandHistoryEntity> {
        val q = query.trim().lowercase()
        return entries.filter { item ->
            val matchesQuery = q.isEmpty() ||
                item.deviceName.lowercase().contains(q) ||
                item.action.lowercase().contains(q) ||
                item.errorReason.orEmpty().lowercase().contains(q)
            val matchesDevice = deviceFilterId.isNullOrBlank() || item.deviceId == deviceFilterId
            val isSuccess = item.status == "ACTION_CONFIRMED" || item.status == "SENT" || item.status == "ACKNOWLEDGED"
            val matchesOutcome = when (outcomeFilter) {
                ActivityOutcomeFilter.ALL -> true
                ActivityOutcomeFilter.SUCCESS -> isSuccess
                ActivityOutcomeFilter.FAILED -> !isSuccess
            }
            matchesQuery && matchesDevice && matchesOutcome
        }
    }
}

object NotificationEventPolicy {
    fun shouldPostNotification(
        permissionGranted: Boolean,
        userOptInEnabled: Boolean,
        eventKey: String,
        lastPostedByKey: Map<String, Long>,
        nowMs: Long = System.currentTimeMillis(),
        cooldownMs: Long = 30_000L
    ): Boolean {
        if (!permissionGranted || !userOptInEnabled || eventKey.isBlank()) return false
        val prev = lastPostedByKey[eventKey] ?: return true
        return (nowMs - prev) >= cooldownMs
    }
}

object AppUpdateMetadataPolicy {
    data class UpdateCheckSummary(
        val configured: Boolean,
        val updateAvailable: Boolean,
        val label: String
    )

    fun evaluate(
        configuredRepo: String,
        installedVersionCode: Int,
        latestVersionCode: Int?,
        latestVersionName: String?
    ): UpdateCheckSummary {
        if (configuredRepo.isBlank()) {
            return UpdateCheckSummary(
                configured = false,
                updateAvailable = false,
                label = "Update checking not configured."
            )
        }
        if (latestVersionCode == null || latestVersionName.isNullOrBlank()) {
            return UpdateCheckSummary(
                configured = true,
                updateAvailable = false,
                label = "No verified release metadata available."
            )
        }
        val available = latestVersionCode > installedVersionCode
        return UpdateCheckSummary(
            configured = true,
            updateAvailable = available,
            label = if (available) "Update available: v$latestVersionName" else "Up to date"
        )
    }
}
