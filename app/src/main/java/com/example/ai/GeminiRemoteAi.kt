package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.local.DeviceEntity
import com.example.data.model.AiPlanResult
import com.example.data.model.AiToolCall
import com.example.data.model.AiToolResult
import com.example.data.model.AppLanguage
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRole
import com.example.data.model.PlannedCommand
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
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
import java.util.UUID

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

data class AiToolPlan(
    val summary: String,
    val toolCalls: List<AiToolCall>,
    val proposedCommands: List<PlannedCommand>,
    val troubleshootingTip: String?,
    val modelUsed: String
)

/**
 * Conversational Gemini AI layer via Firebase AI Logic (no embedded API key).
 * Supports multi-turn chat, multimodal image understanding, structured tool planning,
 * and automatic failover from gemini-4-hydrogen (LOW) to gemini-3.5-flash-lite (MINIMAL).
 */
class GeminiRemoteAi {

    private val planSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Concise explanation of the proposed plan or answer"),
            "toolCalls" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "toolName" to Schema.string(
                            description = "One of: scan_wifi, list_wifi_info, discover_devices, find_compatible_tv_fan, get_connection_info, get_device_details, explain_supported_controls, troubleshoot_connection, request_device_connection, request_remote_action, web_search"
                        ),
                        "target" to Schema.string(description = "Optional target device name or IP"),
                        "action" to Schema.string(description = "Optional remote command key"),
                        "parameter" to Schema.string(description = "Optional parameter value"),
                        "reason" to Schema.string(description = "Why this tool is needed")
                    )
                ),
                description = "Read-only or confirmation-gated tools to invoke using real app data"
            ),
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
        optionalProperties = listOf("toolCalls", "troubleshootingTip")
    )

    private val systemPrompt = content {
        text(
            "You are the friendly, expert conversational AI assistant inside ALL IN ONE REMOTE. " +
                "You help with everyday Q&A, explanations, image analysis, troubleshooting, Wi-Fi inspection, " +
                "and universal remote control. " +
                "HONESTY & SAFETY RULES: " +
                "1. Never pretend a command already executed, a device is online/connected, or a scan happened unless real tool results in context confirm it. " +
                "2. Never invent MAC addresses, passwords, tokens, or API secrets. " +
                "3. Never claim live Google Search grounding ran unless tool output confirms it; state honestly when web search is unavailable. " +
                "4. Always require explicit user confirmation before executing remote or sensitive actions. " +
                "5. Keep answers clear, concise, and natural in the user's language (English, Urdu, Roman Urdu, Pashto, Roman Pashto, or whatever language the user writes)."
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
        val classified = AiErrorClassifier.classify(e)
        if (!classified.canFallbackModel) return false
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
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            val info = AiErrorClassifier.classify(e)
            Log.w(TAG, "Primary model hit transient error (${info.category.name}); failing over to $FALLBACK_MODEL_NAME")
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, FALLBACK_MODEL_NAME) }
    }

    private fun buildHistoryContent(messages: List<ChatMessage>): List<Content> =
        messages
            .filter { !it.isStreaming && !it.isError && it.text.isNotBlank() && (it.role == ChatRole.USER || it.role == ChatRole.ASSISTANT) }
            .takeLast(14)
            .map { msg ->
                val roleName = if (msg.role == ChatRole.USER) "user" else "model"
                content(role = roleName) {
                    text(msg.text.take(2000))
                }
            }

    /**
     * Multi-turn conversational streaming turn with optional attached Photo Picker Bitmap
     * and real tool-execution results grounded into context.
     */
    suspend fun streamConversationTurn(
        history: List<ChatMessage>,
        userText: String,
        attachedBitmap: Bitmap?,
        devices: List<DeviceEntity>,
        toolResults: List<AiToolResult>,
        language: AppLanguage,
        onChunk: (String) -> Unit
    ): Pair<String, String> {
        val deviceContext = if (devices.isEmpty()) {
            "No devices registered yet."
        } else {
            devices.joinToString("\n") {
                "- ${it.name} [${it.category}, ${it.protocol}, compat=${it.compatStatus}, online=${it.isOnline}, paired=${it.isPaired}, cmds=${it.supportedCommandsCsv}]"
            }
        }
        val toolContext = if (toolResults.isEmpty()) {
            ""
        } else {
            "\n\nREAL APP TOOL RESULTS (use these exact facts — never invent extra details):\n" +
                toolResults.joinToString("\n") { r ->
                    val detailLines = if (r.details.isNotEmpty()) "\n  " + r.details.joinToString("\n  ") else ""
                    "- [${r.toolName} ok=${r.succeeded}] ${r.summary}$detailLines"
                }
        }
        val promptBody = buildString {
            append("Preferred Language: ${language.label} (match user's message language if different).\n")
            append("Registered Devices:\n$deviceContext")
            append(toolContext)
            append("\n\nUser Message: $userText")
        }

        val chatHistory = buildHistoryContent(history)
        val turnContent = content(role = "user") {
            if (attachedBitmap != null) {
                image(attachedBitmap)
            }
            text(promptBody)
        }

        return runWithFallback(primaryChatModel, fallbackChatModel) { model, usedName ->
            val sb = StringBuilder()
            val chat = model.startChat(history = chatHistory)
            chat.sendMessageStream(turnContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onChunk(sb.toString())
                }
            }
            sb.toString() to usedName
        }
    }

    suspend fun streamAnswer(
        prompt: String,
        devices: List<DeviceEntity>,
        language: AppLanguage,
        onChunk: (String) -> Unit
    ): Pair<String, String> = streamConversationTurn(
        history = emptyList(),
        userText = prompt,
        attachedBitmap = null,
        devices = devices,
        toolResults = emptyList(),
        language = language,
        onChunk = onChunk
    )

    suspend fun planToolsAndCommands(
        request: String,
        devices: List<DeviceEntity>,
        language: AppLanguage
    ): AiToolPlan {
        val deviceContext = devices.joinToString("\n") {
            "- Name=\"${it.name}\" Protocol=${it.protocol} Sensitive=${it.isSensitive} Compat=${it.compatStatus} Commands=[${it.supportedCommandsCsv}]"
        }
        val prompt = """
            Respond in ${language.label}.
            Available Devices:
            $deviceContext

            User Request: "$request"
            Select any helpful real app tools from the allowed list (empty array if general Q&A).
            Propose safe device commands strictly matching exact device names and supported commands.
            Mark locks, alarms, garage, or PC-lock actions as isSensitive=true.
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
        val summary = json.optString("summary", "Generated plan.")
        val tip = json.optString("troubleshootingTip").takeIf { it.isNotBlank() }

        val toolArr = json.optJSONArray("toolCalls")
        val tools = buildList {
            if (toolArr != null) {
                for (i in 0 until toolArr.length()) {
                    val obj = toolArr.getJSONObject(i)
                    val tName = obj.optString("toolName").trim()
                    if (tName in AiToolOrchestrator.SUPPORTED_TOOLS) {
                        add(
                            AiToolCall(
                                id = "tool_${UUID.randomUUID().toString().take(8)}",
                                toolName = tName,
                                target = obj.optString("target"),
                                action = obj.optString("action"),
                                parameter = obj.optString("parameter"),
                                reason = obj.optString("reason")
                            )
                        )
                    }
                }
            }
        }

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

        return AiToolPlan(
            summary = summary,
            toolCalls = tools,
            proposedCommands = commands,
            troubleshootingTip = tip,
            modelUsed = modelUsed
        )
    }

    suspend fun planCommands(
        request: String,
        devices: List<DeviceEntity>,
        language: AppLanguage
    ): AiPlanResult {
        val planned = planToolsAndCommands(request, devices, language)
        return AiPlanResult(
            summary = planned.summary,
            commands = planned.proposedCommands,
            usedFallbackEngine = false,
            modelUsed = planned.modelUsed,
            troubleshootingTip = planned.troubleshootingTip
        )
    }
}
