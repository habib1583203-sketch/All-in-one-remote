package com.example.ai

import android.util.Log
import com.example.data.local.DeviceEntity
import com.example.data.model.AiPlanResult
import com.example.data.model.AppLanguage
import com.example.data.model.PlannedCommand
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiRemoteAi"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

/**
 * Optional Gemini AI intelligence layer via Firebase AI Logic (no embedded API key).
 * Pairs gemini-4-hydrogen (LOW thinking) with automatic failover to gemini-3.5-flash-lite (MINIMAL).
 */
class GeminiRemoteAi {

    private val planSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Concise explanation of the proposed plan or troubleshooting answer"),
            "commands" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "targetDeviceName" to Schema.string(description = "Exact device name from the provided list"),
                        "action" to Schema.string(description = "Supported command key for that device"),
                        "parameter" to Schema.string(description = "Optional parameter value such as ON, OFF, 24C, or empty string"),
                        "rationale" to Schema.string(description = "Why this command is proposed"),
                        "isSensitive" to Schema.boolean(description = "True for locks, alarms, garage, or PC lock actions")
                    )
                ),
                description = "Ordered list of safe device commands requiring user review"
            ),
            "troubleshootingTip" to Schema.string(description = "Optional helpful tip or hardware limitation note")
        ),
        optionalProperties = listOf("troubleshootingTip")
    )

    private val systemPrompt = content {
        text(
            "You are the optional AI assistant inside ALL IN ONE REMOTE. " +
                "Never pretend a command already executed or a device is verified if it is Unverified or offline. " +
                "Never bypass user permissions or sensitive-action confirmations. " +
                "Only propose commands using exact targetDeviceName and supported action keys provided in context. " +
                "Respond in the user's selected language (English, Urdu, or Pashto)."
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private fun createPlanModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val primaryChatModel by lazy { createChatModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW) }
    private val fallbackChatModel by lazy { createChatModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL) }
    private val primaryPlanModel by lazy { createPlanModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW) }
    private val fallbackPlanModel by lazy { createPlanModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL) }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, PRIMARY_MODEL_NAME) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over to $FALLBACK_MODEL_NAME", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, FALLBACK_MODEL_NAME) }
    }

    suspend fun streamAnswer(
        prompt: String,
        devices: List<DeviceEntity>,
        language: AppLanguage,
        onChunk: (String) -> Unit
    ): Pair<String, String> {
        val deviceContext = devices.joinToString("\n") {
            "- ${it.name} [${it.category}, ${it.protocol}, status=${it.compatStatus}, online=${it.isOnline}, commands=${it.supportedCommandsCsv}]"
        }
        val fullPrompt = "Language: ${language.label}\nRegistered Devices:\n$deviceContext\n\nUser Question: $prompt"

        return runWithFallback(primaryChatModel, fallbackChatModel) { model, usedName ->
            val sb = StringBuilder()
            model.generateContentStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onChunk(sb.toString())
                }
            }
            sb.toString() to usedName
        }
    }

    suspend fun planCommands(
        request: String,
        devices: List<DeviceEntity>,
        language: AppLanguage
    ): AiPlanResult {
        val deviceContext = devices.joinToString("\n") {
            "- Name=\"${it.name}\" Protocol=${it.protocol} Sensitive=${it.isSensitive} Compat=${it.compatStatus} Commands=[${it.supportedCommandsCsv}]"
        }
        val prompt = """
            Respond in ${language.label}.
            Available Devices:
            $deviceContext
            
            User Request: "$request"
            Return a safe structured plan strictly matching the schema. Mark locks/alarms/garage/PC-lock as isSensitive=true.
        """.trimIndent()

        val (jsonText, modelUsed) = runWithFallback(primaryPlanModel, fallbackPlanModel) { model, name ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString() to name
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Gemini returned an empty structured response.")
        }

        val json = JSONObject(jsonText)
        val summary = json.optString("summary", "Generated command plan.")
        val tip = json.optString("troubleshootingTip").takeIf { it.isNotBlank() }
        val arr = json.optJSONArray("commands")
        val commands = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        PlannedCommand(
                            targetDeviceName = obj.optString("targetDeviceName"),
                            action = obj.optString("action"),
                            parameter = obj.optString("parameter"),
                            rationale = obj.optString("rationale"),
                            isSensitive = obj.optBoolean("isSensitive", false)
                        )
                    )
                }
            }
        }

        return AiPlanResult(
            summary = summary,
            commands = commands,
            usedFallbackEngine = false,
            modelUsed = modelUsed,
            troubleshootingTip = tip
        )
    }
}
