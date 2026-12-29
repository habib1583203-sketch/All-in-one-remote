package com.example.intelligence

import com.example.remote.CommandMappings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/**
 * Security & reliability guard for Phase 07 device command execution.
 * Enforces:
 * - Explicit pairing/session authorization
 * - Command parameter validation
 * - Duplicate command suppression (idempotency window)
 * - Sliding-window per-device rate limiting
 * - Bounded retry limits
 * - Connection timeout & cooperative cancellation
 */
data class GuardDecision(
    val allowed: Boolean,
    val code: String,
    val reason: String
)

class SecureCommandGuard(
    private val duplicateWindowMs: Long = 750L,
    private val maxCommandsPerWindow: Int = 10,
    private val rateWindowMs: Long = 5_000L,
    private val maxRetriesPerDevice: Int = 3,
    private val defaultTimeoutMs: Long = 3_500L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val lock = Any()
    private val lastCommandAt = HashMap<String, Long>()
    private val commandTimestampsByDevice = HashMap<String, ArrayDeque<Long>>()
    private val failureCounts = HashMap<String, Int>()

    private val allowedCommandRegex = Regex("^[A-Z0-9_]{2,40}$")

    fun evaluate(
        deviceId: String,
        commandKey: String,
        parameter: String = "",
        isPaired: Boolean,
        hasActiveSession: Boolean,
        requiresPairing: Boolean
    ): GuardDecision {
        val now = clockMs()
        val normCmd = commandKey.trim().uppercase()

        if (deviceId.isBlank()) {
            return GuardDecision(false, "INVALID_DEVICE", "Missing target device ID.")
        }
        if (!allowedCommandRegex.matches(normCmd)) {
            return GuardDecision(false, "INVALID_COMMAND", "Command '$normCmd' contains invalid characters.")
        }

        // Validate parameters for safety
        if (parameter.length > 160 || parameter.any { it == '\u0000' || it == '\r' || it == '\n' }) {
            return GuardDecision(false, "INVALID_PARAMETER", "Command parameter rejected due to unsafe characters or length.")
        }
        if (normCmd == "SET_TEMP" && parameter.isNotBlank()) {
            val temp = parameter.filter { it.isDigit() || it == '-' }.toIntOrNull()
            if (temp == null || temp !in CommandMappings.AC_MIN_TEMP_C..CommandMappings.AC_MAX_TEMP_C) {
                return GuardDecision(
                    false,
                    "INVALID_PARAMETER",
                    "Temperature must be between ${CommandMappings.AC_MIN_TEMP_C}°C and ${CommandMappings.AC_MAX_TEMP_C}°C."
                )
            }
        }

        // Immediate safe disconnect bypasses duplicate/rate/pairing guards
        if (normCmd == "DISCONNECT") {
            return GuardDecision(true, "OK", "Safe disconnect permitted.")
        }

        if (requiresPairing && (!isPaired || !hasActiveSession)) {
            return GuardDecision(false, "PAIRING_REQUIRED", "Explicit device pairing and active authorized session required.")
        }

        synchronized(lock) {
            // Duplicate suppression
            val dedupeKey = "$deviceId:$normCmd:${parameter.trim()}"
            val prevAt = lastCommandAt[dedupeKey]
            if (prevAt != null && (now - prevAt) < duplicateWindowMs) {
                return GuardDecision(false, "DUPLICATE_COMMAND", "Duplicate command suppressed to prevent double execution.")
            }

            // Sliding-window rate limit
            val deque = commandTimestampsByDevice.getOrPut(deviceId) { ArrayDeque() }
            while (deque.isNotEmpty() && (now - deque.first()) >= rateWindowMs) {
                deque.removeFirst()
            }
            if (deque.size >= maxCommandsPerWindow) {
                return GuardDecision(false, "RATE_LIMITED", "Too many commands sent to this device. Please wait a moment.")
            }

            lastCommandAt[dedupeKey] = now
            deque.addLast(now)
        }

        return GuardDecision(true, "OK", "Command passed security validation.")
    }

    fun canRetry(deviceId: String): Boolean =
        synchronized(lock) { (failureCounts[deviceId] ?: 0) < maxRetriesPerDevice }

    fun recordFailure(deviceId: String): Int = synchronized(lock) {
        val updated = (failureCounts[deviceId] ?: 0) + 1
        failureCounts[deviceId] = updated
        updated
    }

    fun recordSuccess(deviceId: String) {
        synchronized(lock) {
            failureCounts.remove(deviceId)
        }
    }

    fun resetDevice(deviceId: String) {
        synchronized(lock) {
            failureCounts.remove(deviceId)
            commandTimestampsByDevice.remove(deviceId)
            lastCommandAt.keys.removeAll { it.startsWith("$deviceId:") }
        }
    }

    suspend fun <T> withBoundedTimeout(
        timeoutMs: Long = defaultTimeoutMs,
        block: suspend () -> T
    ): Result<T> = try {
        Result.success(withTimeout(timeoutMs) { block() })
    } catch (te: TimeoutCancellationException) {
        Result.failure(te)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }
}
