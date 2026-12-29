package com.example.ai

import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import kotlinx.coroutines.TimeoutCancellationException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Typed classification for real Gemini / Firebase AI Logic failures.
 * Never fabricates success and never exposes credentials, keys, or raw tokens.
 */
enum class AiErrorCategory(val label: String) {
    MISSING_CONFIG("Missing Configuration"),
    APP_CHECK_DENIED("App Check Blocked"),
    QUOTA_EXCEEDED("Quota / Rate Limited"),
    NETWORK_UNAVAILABLE("Network Unavailable"),
    TIMEOUT("Request Timed Out"),
    SERVICE_UNAVAILABLE("Service Unavailable"),
    INVALID_REQUEST("Invalid Request"),
    EMPTY_RESPONSE("Empty Response"),
    OFFLINE_MODE("Offline Mode"),
    UNKNOWN("AI Error")
}

data class ClassifiedAiError(
    val category: AiErrorCategory,
    val userMessage: String,
    val troubleshootingStep: String,
    val isRetryable: Boolean,
    val canFallbackModel: Boolean,
    val canFallbackOffline: Boolean = true
)

/**
 * Classifies exceptions thrown by Firebase AI Logic or network layers into honest,
 * actionable, secret-free error descriptors.
 */
object AiErrorClassifier {

    private val REDACT_KEY_REGEX = Regex(
        "(?i)(AIza[0-9A-Za-z_\\-]{10,}|Bearer\\s+[0-9A-Za-z._\\-]+|api[_-]?key[\"']?\\s*[:=]\\s*[\"']?[^\\s\"']+)"
    )

    private val QUOTA_STATUS_REGEX = Regex("\\b429\\b")
    private val UNAVAILABLE_STATUS_REGEX = Regex("\\b(?:502|503|504)\\b")
    private val AUTH_CONFIG_STATUS_REGEX = Regex("\\b(?:401|403)\\b")
    private val BAD_REQUEST_STATUS_REGEX = Regex("\\b400\\b")

    /** Removes anything resembling an API key or bearer token before logging or showing UI text. */
    fun sanitize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return REDACT_KEY_REGEX.replace(raw, "[REDACTED]").take(280)
    }

    fun classify(error: Throwable): ClassifiedAiError {
        val rawMsg = sanitize(error.message)
        val lower = rawMsg.lowercase()

        return when {
            error is TimeoutCancellationException ||
                error is RequestTimeoutException ||
                error is SocketTimeoutException -> ClassifiedAiError(
                category = AiErrorCategory.TIMEOUT,
                userMessage = "Gemini AI request timed out before receiving a reply.",
                troubleshootingStep = "Check your internet speed, retry, or use the Local Offline Engine.",
                isRetryable = true,
                canFallbackModel = true
            )

            error is QuotaExceededException ||
                QUOTA_STATUS_REGEX.containsMatchIn(lower) ||
                "resource_exhausted" in lower ||
                "resource exhausted" in lower ||
                "quota" in lower ||
                "rate limit" in lower ||
                "too many requests" in lower -> ClassifiedAiError(
                category = AiErrorCategory.QUOTA_EXCEEDED,
                userMessage = "Gemini AI quota or rate limit was reached.",
                troubleshootingStep = "Wait briefly before retrying or switch to the Local Offline Engine (zero quota used).",
                isRetryable = true,
                canFallbackModel = true
            )

            error is UnknownHostException ||
                error is IOException ||
                "unable to resolve host" in lower ||
                "failed to connect" in lower ||
                "network is unreachable" in lower -> ClassifiedAiError(
                category = AiErrorCategory.NETWORK_UNAVAILABLE,
                userMessage = "Unable to reach Gemini Cloud AI because the network is unavailable.",
                troubleshootingStep = "Reconnect to Wi-Fi or mobile data, or continue with the Local Offline Engine.",
                isRetryable = true,
                canFallbackModel = false
            )

            "app check" in lower || "appcheck" in lower || "placeholder" in lower && "token" in lower -> ClassifiedAiError(
                category = AiErrorCategory.APP_CHECK_DENIED,
                userMessage = "Firebase App Check rejected this request (HTTP 403).",
                troubleshootingStep = "Register this device's debug App Check token in Firebase Console or verify release reCAPTCHA config. No API key was leaked.",
                isRetryable = false,
                canFallbackModel = false
            )

            "google-services" in lower ||
                "firebaseapp is not initialized" in lower ||
                "default firebaseapp" in lower ||
                "not configured" in lower ||
                "api_key_invalid" in lower ||
                "api key not valid" in lower ||
                "api not enabled" in lower ||
                "permission_denied" in lower && "firebase" in lower -> ClassifiedAiError(
                category = AiErrorCategory.MISSING_CONFIG,
                userMessage = "Firebase AI Logic is not fully configured for this build or project.",
                troubleshootingStep = "Verify google-services.json, Firebase AI Logic API enablement, and App Check registration.",
                isRetryable = false,
                canFallbackModel = false
            )

            AUTH_CONFIG_STATUS_REGEX.containsMatchIn(lower) -> ClassifiedAiError(
                category = AiErrorCategory.APP_CHECK_DENIED,
                userMessage = "Gemini Cloud AI denied authorization for this request.",
                troubleshootingStep = "Check Firebase App Check enrollment and project configuration. Retry will not bypass authorization.",
                isRetryable = false,
                canFallbackModel = false
            )

            error is ServerException && (
                UNAVAILABLE_STATUS_REGEX.containsMatchIn(lower) ||
                    "unavailable" in lower ||
                    "overloaded" in lower ||
                    "high demand" in lower ||
                    "deadline exceeded" in lower
                ) -> ClassifiedAiError(
                category = AiErrorCategory.SERVICE_UNAVAILABLE,
                userMessage = "Gemini AI service is temporarily unavailable or under high demand.",
                troubleshootingStep = "The app can try the lighter fallback model or switch to the Local Offline Engine.",
                isRetryable = true,
                canFallbackModel = true
            )

            UNAVAILABLE_STATUS_REGEX.containsMatchIn(lower) ||
                "temporarily unavailable" in lower ||
                "service unavailable" in lower ||
                "overloaded" in lower -> ClassifiedAiError(
                category = AiErrorCategory.SERVICE_UNAVAILABLE,
                userMessage = "Gemini AI service is temporarily unavailable.",
                troubleshootingStep = "Try again shortly or continue offline.",
                isRetryable = true,
                canFallbackModel = true
            )

            BAD_REQUEST_STATUS_REGEX.containsMatchIn(lower) ||
                "invalid argument" in lower ||
                "invalid_argument" in lower -> ClassifiedAiError(
                category = AiErrorCategory.INVALID_REQUEST,
                userMessage = "The request could not be processed by Gemini AI.",
                troubleshootingStep = "Try rephrasing your command or removing any unsupported attachment.",
                isRetryable = false,
                canFallbackModel = false
            )

            "empty" in lower && "response" in lower -> ClassifiedAiError(
                category = AiErrorCategory.EMPTY_RESPONSE,
                userMessage = "Gemini returned an empty response.",
                troubleshootingStep = "Retry your message or run with the Local Offline Engine.",
                isRetryable = true,
                canFallbackModel = false
            )

            else -> ClassifiedAiError(
                category = AiErrorCategory.UNKNOWN,
                userMessage = rawMsg.ifBlank { "Gemini AI request failed unexpectedly." },
                troubleshootingStep = "Check connectivity or continue using the Local Offline Engine.",
                isRetryable = false,
                canFallbackModel = false
            )
        }
    }
}
