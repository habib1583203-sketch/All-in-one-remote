package com.example.companion

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Signed WebSocket client matching /shared-contracts/protocol-v1.schema.json (v1.0.0).
 */
class CompanionProtocolClient(
    private val sessionManager: CompanionSessionManager
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()
    private var socket: WebSocket? = null

    fun connect(
        hostPort: String,
        onStatus: (String) -> Unit,
        onEnvelopeResult: (Boolean, String) -> Unit
    ) {
        val trimmedHostPort = hostPort.trim()
        if (!CompanionSessionManager.isValidHostPort(trimmedHostPort)) {
            onStatus("Invalid controller endpoint. Expected host:port (e.g. 192.168.1.50:8443).")
            return
        }
        val url = "wss://$trimmedHostPort/v1/session"
        val req = Request.Builder().url(url).build()
        socket = httpClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                onStatus("Connected to $url (waiting for signed requests)")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (!isWithinEnvelopeLimit(text)) {
                    onEnvelopeResult(false, "Envelope rejected: exceeds 64 KB safety limit.")
                    webSocket.close(1009, "Envelope too large")
                    return
                }
                try {
                    val env = JSONObject(text)
                    val sessionId = env.optString("sessionId", "").trim()
                    val messageId = env.optString("messageId", "").trim()
                    val signature = env.optString("signature", "").trim()
                    if (sessionId.isBlank() || messageId.isBlank() || signature.isBlank()) {
                        onEnvelopeResult(false, "Envelope missing required authentication fields.")
                        webSocket.close(1008, "Invalid envelope")
                        return
                    }
                    val rawPayload = CompanionSessionManager.extractRawJsonObjectField(text, "payload")
                        ?: run {
                            onEnvelopeResult(false, "Missing payload object in envelope.")
                            webSocket.close(1008, "Missing payload")
                            return
                        }
                    val payloadObj = JSONObject(rawPayload)
                    val activeSecret = sessionManager.currentSession()?.hmacSecretBase64
                    val action = payloadObj.optString("action", "")
                    val reqScope = payloadObj.optString("requiredScope", "view")
                    val check = sessionManager.verifyEnvelopeDetailed(
                        sessionId = sessionId,
                        messageId = messageId,
                        rawPayloadJson = rawPayload,
                        signatureBase64 = signature,
                        requiredScopeKey = reqScope,
                        protocolVersion = env.optString("protocolVersion", ""),
                        action = action
                    )
                    onEnvelopeResult(check.authorized, check.reason)
                    if (check.authenticated && activeSecret != null) {
                        sendAck(
                            ws = webSocket,
                            hmacSecret = activeSecret,
                            sessionId = sessionId,
                            commandId = payloadObj.optString("commandId"),
                            targetDeviceId = payloadObj.optString("targetDeviceId", "android_companion"),
                            action = action,
                            requiredScope = reqScope,
                            ok = check.authorized,
                            detail = check.reason
                        )
                    } else if (!check.authenticated) {
                        webSocket.close(1008, check.reason)
                        return
                    }
                    if (check.authorized && action.equals("DISCONNECT", ignoreCase = true)) {
                        webSocket.close(1000, "Disconnected")
                    }
                } catch (_: Exception) {
                    onEnvelopeResult(false, "Malformed protocol envelope rejected.")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                onStatus("Disconnected: ${t.localizedMessage ?: "TLS/host unreachable"}")
            }
        })
    }

    private fun sendAck(
        ws: WebSocket,
        hmacSecret: String,
        sessionId: String,
        commandId: String,
        targetDeviceId: String,
        action: String,
        requiredScope: String,
        ok: Boolean,
        detail: String
    ) {
        val isDisconnect = ok && action.equals("DISCONNECT", ignoreCase = true)
        val payload = JSONObject().apply {
            put("commandId", commandId)
            put("targetDeviceId", targetDeviceId)
            put("action", action)
            put("parameters", JSONObject())
            put("requiredScope", requiredScope)
            put("requiresConfirmation", false)
            put("status", when {
                isDisconnect -> "ACTION_CONFIRMED"
                ok -> "ACKNOWLEDGED"
                else -> "ACTION_FAILED"
            })
            put("errorCode", if (ok) JSONObject.NULL else "COMPANION_DENIED")
            put("errorMessage", if (ok) JSONObject.NULL else detail)
        }
        val payloadStr = payload.toString()
        val mac = Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec(hmacSecret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        }
        val sig = CompanionSessionManager.encodeBase64(mac.doFinal(payloadStr.toByteArray(Charsets.UTF_8)))
        val isoUtc = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        val env = JSONObject().apply {
            put("protocolVersion", CompanionSessionManager.PROTOCOL_VERSION)
            put("messageId", UUID.randomUUID().toString())
            put("sessionId", sessionId)
            put("timestampUtc", isoUtc)
            put("senderId", "android_companion")
            put("type", if (ok) "COMMAND_ACK" else "ERROR")
            put("payload", payload)
            put("signature", sig)
        }
        ws.send(env.toString())
    }

    fun disconnect(shutdownClient: Boolean = false) {
        socket?.close(1000, "Owner disconnected")
        socket = null
        if (shutdownClient) {
            runCatching { httpClient.dispatcher.executorService.shutdown() }
            runCatching { httpClient.connectionPool.evictAll() }
        }
    }

    companion object {
        const val MAX_ENVELOPE_BYTES = 64 * 1024

        fun isWithinEnvelopeLimit(rawText: String): Boolean =
            rawText.toByteArray(Charsets.UTF_8).size <= MAX_ENVELOPE_BYTES
    }
}
