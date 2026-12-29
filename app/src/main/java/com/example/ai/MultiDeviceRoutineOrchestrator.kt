package com.example.ai

import com.example.data.local.AutomationEntity
import com.example.data.local.DeviceEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RoutineStepRequest(
    val deviceId: String,
    val deviceName: String,
    val commandKey: String,
    val parameter: String = ""
)

data class RoutineStepOutcome(
    val request: RoutineStepRequest,
    val status: OrchestrationStatus,
    val message: String,
    val requiresConfirmation: Boolean = false
)

enum class RoutineRunOverallStatus {
    COMPLETED,
    PARTIAL_FAILURE,
    FAILED,
    CANCELLED,
    AWAITING_CONFIRMATION,
    EMPTY
}

data class MultiDeviceRoutineReport(
    val routineName: String,
    val overallStatus: RoutineRunOverallStatus,
    val stepOutcomes: List<RoutineStepOutcome>,
    val summary: String,
    val startedAtMs: Long,
    val finishedAtMs: Long
)

/**
 * Coordinates safe multi-device routines and scheduled automation descriptors
 * without bypassing per-device authorization, pairing, capability, or confirmation checks.
 *
 * Preserves Room v3 schema unchanged by storing schedule info in AutomationEntity.triggerType / triggerDetail.
 */
class MultiDeviceRoutineOrchestrator(
    private val orchestrator: CentralAiCommandOrchestrator,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val _activeProgress = MutableStateFlow<String?>(null)
    val activeProgress: StateFlow<String?> = _activeProgress.asStateFlow()

    /** Parses AutomationEntity.actionsSpec ("devId:ACTION:PARAM|...") into step requests. */
    fun parseActionsSpec(
        actionsSpec: String,
        devicesById: Map<String, DeviceEntity>
    ): List<RoutineStepRequest> = actionsSpec.split("|")
        .mapNotNull { raw ->
            val parts = raw.split(":")
            if (parts.size < 2) return@mapNotNull null
            val devId = parts[0].trim()
            val action = parts[1].trim().uppercase()
            val param = parts.getOrNull(2).orEmpty().trim()
            if (devId.isEmpty() || action.isEmpty()) return@mapNotNull null
            RoutineStepRequest(
                deviceId = devId,
                deviceName = devicesById[devId]?.name ?: devId,
                commandKey = action,
                parameter = param
            )
        }

    /** Executes steps independently with duplicate prevention, cancellation, and partial failure reporting. */
    suspend fun executeRoutine(
        routineName: String,
        steps: List<RoutineStepRequest>,
        userConfirmed: Boolean = false,
        permissionGranted: Boolean = true,
        onStepProgress: ((Int, Int, RoutineStepOutcome) -> Unit)? = null
    ): MultiDeviceRoutineReport {
        val started = clockMs()
        if (steps.isEmpty()) {
            return MultiDeviceRoutineReport(
                routineName = routineName,
                overallStatus = RoutineRunOverallStatus.EMPTY,
                stepOutcomes = emptyList(),
                summary = "No valid actions configured for '$routineName'.",
                startedAtMs = started,
                finishedAtMs = clockMs()
            )
        }

        val seenKeys = mutableSetOf<String>()
        val outcomes = mutableListOf<RoutineStepOutcome>()
        var cancelled = false

        try {
            for ((index, req) in steps.withIndex()) {
                currentCoroutineContext().ensureActive()
                val dedupeKey = "${req.deviceId}:${req.commandKey.uppercase()}:${req.parameter.uppercase()}"
                if (!seenKeys.add(dedupeKey)) {
                    val skipped = RoutineStepOutcome(
                        request = req,
                        status = OrchestrationStatus.REJECTED,
                        message = "Skipped duplicate step for ${req.deviceName} → ${req.commandKey}."
                    )
                    outcomes += skipped
                    onStepProgress?.invoke(index + 1, steps.size, skipped)
                    continue
                }

                _activeProgress.value = "Running ${index + 1}/${steps.size}: ${req.deviceName} → ${req.commandKey}"
                val result = orchestrator.validateAndExecuteExact(
                    deviceId = req.deviceId,
                    commandKey = req.commandKey,
                    parameter = req.parameter,
                    executeIfAllowed = true,
                    userConfirmed = userConfirmed,
                    permissionGranted = permissionGranted,
                    idempotencyKey = "routine:$routineName:$dedupeKey:$started"
                )

                val stepOutcome = RoutineStepOutcome(
                    request = req,
                    status = result.status,
                    message = result.summary,
                    requiresConfirmation = result.status == OrchestrationStatus.NEEDS_CONFIRMATION
                )
                outcomes += stepOutcome
                onStepProgress?.invoke(index + 1, steps.size, stepOutcome)
            }
        } catch (_: CancellationException) {
            cancelled = true
        } finally {
            _activeProgress.value = null
        }

        val finished = clockMs()
        val executedCount = outcomes.count { it.status == OrchestrationStatus.EXECUTED }
        val confirmCount = outcomes.count { it.status == OrchestrationStatus.NEEDS_CONFIRMATION }
        val failedCount = outcomes.count {
            it.status == OrchestrationStatus.FAILED ||
                it.status == OrchestrationStatus.REJECTED ||
                it.status == OrchestrationStatus.UNSUPPORTED
        }

        val overall = when {
            cancelled -> RoutineRunOverallStatus.CANCELLED
            confirmCount > 0 && executedCount == 0 && failedCount == 0 -> RoutineRunOverallStatus.AWAITING_CONFIRMATION
            executedCount == steps.size -> RoutineRunOverallStatus.COMPLETED
            executedCount == 0 && failedCount > 0 -> RoutineRunOverallStatus.FAILED
            else -> RoutineRunOverallStatus.PARTIAL_FAILURE
        }

        val summary = buildString {
            append("$routineName — ${overall.name.replace('_', ' ')}: ")
            append("$executedCount/${steps.size} executed")
            if (failedCount > 0) append(", $failedCount failed/blocked")
            if (confirmCount > 0) append(", $confirmCount awaiting confirmation")
            if (cancelled) append(" (cancelled)")
        }

        return MultiDeviceRoutineReport(
            routineName = routineName,
            overallStatus = overall,
            stepOutcomes = outcomes,
            summary = summary,
            startedAtMs = started,
            finishedAtMs = finished
        )
    }

    /** Formats a human-readable schedule summary for an AutomationEntity without altering Room schema. */
    fun formatScheduleDescription(automation: AutomationEntity): String {
        val status = if (automation.isEnabled) "Enabled" else "Paused"
        return when (automation.triggerType.uppercase()) {
            "SCHEDULE" -> "Scheduled (${automation.triggerDetail.ifBlank { "Manual time" }}) • $status"
            "MANUAL" -> "Manual Trigger • $status"
            else -> "${automation.triggerType}: ${automation.triggerDetail.ifBlank { "User trigger" }} • $status"
        }
    }

    /** Checks whether a HH:mm scheduled routine matches the current hour/minute safely. */
    fun isScheduleDue(automation: AutomationEntity, hour24: Int, minute: Int): Boolean {
        if (!automation.isEnabled || !automation.triggerType.equals("SCHEDULE", ignoreCase = true)) {
            return false
        }
        val match = Regex("(\\d{1,2}):(\\d{2})").find(automation.triggerDetail) ?: return false
        val schedHour = match.groupValues[1].toIntOrNull() ?: return false
        val schedMinute = match.groupValues[2].toIntOrNull() ?: return false
        return schedHour == hour24 && schedMinute == minute
    }
}
