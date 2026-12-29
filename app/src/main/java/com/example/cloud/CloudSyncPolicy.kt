package com.example.cloud

import kotlin.math.min
import kotlin.math.pow

/**
 * Bounded exponential backoff policy for offline sync queue retries.
 * Conserves free-tier Firestore quota and prevents retry storms.
 */
data class BackoffPolicy(
    val baseDelayMs: Long = 2_000L,
    val maxDelayMs: Long = 60_000L,
    val maxRetries: Int = 5
) {
    /** Computes capped exponential backoff delay for retry attempt N (1-indexed). */
    fun delayForAttemptMs(retryCount: Int): Long {
        if (retryCount <= 0) return 0L
        val exp = 2.0.pow((retryCount - 1).coerceAtMost(10).toDouble()).toLong()
        return min(maxDelayMs, baseDelayMs * exp)
    }

    fun isExhausted(retryCount: Int): Boolean = retryCount >= maxRetries

    fun isDue(nowMs: Long, nextAllowedAtMs: Long): Boolean = nowMs >= nextAllowedAtMs
}

enum class ConflictResolutionOutcome {
    SAFE_TO_PUSH,
    CONFLICT_REMOTE_NEWER,
    CONFLICT_LOCAL_NEWER,
    IDENTICAL_REVISION
}

/**
 * Pure conflict-detection evaluator that protects newer remote data even on fresh installs
 * where local knownRevision == 0. Never silently overwrites newer cloud records.
 */
object SyncConflictResolver {

    fun evaluatePush(
        remoteExists: Boolean,
        remoteRevision: Long,
        knownLocalBaseRevision: Long,
        remoteUpdatedAtMs: Long? = null,
        localUpdatedAtMs: Long? = null
    ): ConflictResolutionOutcome {
        if (!remoteExists) return ConflictResolutionOutcome.SAFE_TO_PUSH

        // Fresh install or local cache cleared while cloud already holds data:
        // Do not overwrite cloud blindly without explicit merge/pull first.
        if (knownLocalBaseRevision <= 0L && remoteRevision >= 1L) {
            return ConflictResolutionOutcome.CONFLICT_REMOTE_NEWER
        }

        if (remoteRevision > knownLocalBaseRevision) {
            return ConflictResolutionOutcome.CONFLICT_REMOTE_NEWER
        }

        if (remoteUpdatedAtMs != null && localUpdatedAtMs != null && remoteUpdatedAtMs > localUpdatedAtMs + 1_000L) {
            return ConflictResolutionOutcome.CONFLICT_REMOTE_NEWER
        }

        return ConflictResolutionOutcome.SAFE_TO_PUSH
    }
}

/**
 * Strips secrets, passwords, pairing PINs, session keys, bearer tokens, and private credentials
 * before any metadata is sent to Firestore or recorded in diagnostics.
 */
object CloudPrivacySanitizer {

    private val SECRET_VALUE_REGEX = Regex(
        "(?i)(password|passwd|pwd|secret|token|hmac|pin|apikey|api_key|bearer)\\s*[:=]\\s*[^\\s,&;]+"
    )
    private val GOOGLE_KEY_REGEX = Regex("AIza[0-9A-Za-z_\\-]{10,}")
    private val BEARER_REGEX = Regex("(?i)Bearer\\s+[0-9A-Za-z._\\-]+")

    fun sanitizeText(raw: String, maxLen: Int = 160): String {
        if (raw.isBlank()) return ""
        return raw
            .replace(SECRET_VALUE_REGEX, "$1=[REDACTED]")
            .replace(GOOGLE_KEY_REGEX, "[REDACTED]")
            .replace(BEARER_REGEX, "Bearer [REDACTED]")
            .trim()
            .take(maxLen)
    }

    /** Rejects addresses containing credentials or raw query tokens from being uploaded. */
    fun sanitizeDeviceAddress(raw: String): String {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return ""
        val withoutUserInfo = cleaned.replace(Regex("(://)[^/@\\s]+@"), "$1")
        return sanitizeText(withoutUserInfo, 160)
    }

    /** Returns true if text appears to contain an unsafe credential that should not leave the device. */
    fun containsPotentialSecret(raw: String): Boolean =
        SECRET_VALUE_REGEX.containsMatchIn(raw) ||
            GOOGLE_KEY_REGEX.containsMatchIn(raw) ||
            BEARER_REGEX.containsMatchIn(raw)
}
