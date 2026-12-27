package com.example.companion

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

enum class CompanionScope(val key: String, val label: String) {
    SCREEN_SHARE_CONSENT("screen_share", "Screen Share (Per-Session Consent)"),
    REMOTE_ASSIST_VIEW("view", "Remote Assist Status View"),
    CLIPBOARD_SHARE("clipboard", "Clipboard Share (User-Triggered)"),
    FILE_TRANSFER("file_transfer", "Authorized File Transfer (SAF)")
}

data class CompanionSession(
    val sessionId: String = UUID.randomUUID().toString(),
    val controllerName: String,
    val hmacSecretBase64: String,
    val grantedScopes: Set<CompanionScope>,
    val mediaProjectionApproved: Boolean = false,
    val expiresAtMs: Long,
    val isActive: Boolean = true
)

/**
 * Integrated Android Phone Companion session authority inside the unified All In One Remote app.
 * - Screen sharing ALWAYS requires per-session MediaProjection consent + visible notification.
 * - Input injection is never performed silently or via accessibility bypasses.
 * - Enforces rotating single-use PIN, constant-time HMAC verification, and replay protection.
 */
class CompanionSessionManager {
    private val rng = SecureRandom()
    private val seenMessageIds = linkedSetOf<String>()
    private val _auditLog = mutableListOf<String>()

    private var pendingPin: String? = null
    private var pendingPinExpiresMs: Long = 0L
    private var failedAttempts: Int = 0
    private var activeSession: CompanionSession? = null

    fun auditLog(): List<String> = synchronized(_auditLog) { _auditLog.toList() }

    fun generatePairingPin(ttlSeconds: Long = 120L): String {
        val pin = (rng.nextInt(900_000) + 100_000).toString()
        pendingPin = pin
        pendingPinExpiresMs = System.currentTimeMillis() + ttlSeconds * 1000L
        failedAttempts = 0
        record("Generated single-use pairing PIN (TTL ${ttlSeconds}s).")
        return pin
    }

    fun approveSession(
        submittedPin: String,
        controllerName: String,
        scopes: Set<CompanionScope>,
        durationMinutes: Long = 30L
    ): CompanionSession? {
        val now = System.currentTimeMillis()
        val expected = pendingPin
        if (expected == null || now > pendingPinExpiresMs) {
            record("Rejected pairing: PIN missing or expired.")
            return null
        }
        val match = MessageDigest.isEqual(
            submittedPin.trim().toByteArray(Charsets.UTF_8),
            expected.toByteArray(Charsets.UTF_8)
        )
        if (!match) {
            failedAttempts++
            record("Rejected invalid pairing PIN attempt #$failedAttempts from $controllerName.")
            if (failedAttempts >= 5) {
                pendingPin = null
                record("Pairing PIN invalidated after 5 failed attempts.")
            }
            return null
        }
        pendingPin = null
        failedAttempts = 0
        seenMessageIds.clear()

        val secretBytes = ByteArray(32).also(rng::nextBytes)
        val secretB64 = encodeBase64(secretBytes)
        val clamped = durationMinutes.coerceIn(5L, 240L)
        return CompanionSession(
            controllerName = controllerName.ifBlank { "Authorized Controller" },
            hmacSecretBase64 = secretB64,
            grantedScopes = scopes,
            mediaProjectionApproved = false,
            expiresAtMs = now + clamped * 60_000L,
            isActive = true
        ).also {
            activeSession = it
            record("Session approved for ${it.controllerName} (${scopes.joinToString { s -> s.key }}).")
        }
    }

    data class EnvelopeCheckResult(
        val authenticated: Boolean,
        val authorized: Boolean,
        val reason: String
    )

    fun verifyEnvelope(
        sessionId: String,
        messageId: String,
        rawPayloadJson: String,
        signatureBase64: String,
        requiredScopeKey: String,
        protocolVersion: String = PROTOCOL_VERSION,
        action: String = ""
    ): Pair<Boolean, String> {
        val res = verifyEnvelopeDetailed(
            sessionId, messageId, rawPayloadJson, signatureBase64, requiredScopeKey, protocolVersion, action
        )
        return res.authorized to res.reason
    }

    fun verifyEnvelopeDetailed(
        sessionId: String,
        messageId: String,
        rawPayloadJson: String,
        signatureBase64: String,
        requiredScopeKey: String,
        protocolVersion: String = PROTOCOL_VERSION,
        action: String = ""
    ): EnvelopeCheckResult {
        if (protocolVersion != PROTOCOL_VERSION) {
            record("Rejected envelope with unsupported protocolVersion='$protocolVersion'.")
            return EnvelopeCheckResult(false, false, "Unsupported protocol version.")
        }
        val session = currentSession()
            ?: return EnvelopeCheckResult(false, false, "No active or unexpired session.")
        if (session.sessionId != sessionId) {
            return EnvelopeCheckResult(false, false, "Session ID mismatch.")
        }

        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(session.hmacSecretBase64.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val expectedSig = encodeBase64(
            mac.doFinal(rawPayloadJson.toByteArray(Charsets.UTF_8))
        )
        val sigOk = MessageDigest.isEqual(
            expectedSig.toByteArray(Charsets.UTF_8),
            signatureBase64.toByteArray(Charsets.UTF_8)
        )
        if (!sigOk) {
            record("Rejected envelope with invalid HMAC signature.")
            return EnvelopeCheckResult(false, false, "Invalid HMAC signature.")
        }
        if (messageId.isBlank() || messageId in seenMessageIds) {
            record("Rejected replayed messageId=$messageId.")
            return EnvelopeCheckResult(false, false, "Replay detected.")
        }
        if (seenMessageIds.size >= MAX_SEEN_MESSAGE_IDS) {
            seenMessageIds.iterator().let { it.next(); it.remove() }
        }
        seenMessageIds.add(messageId)

        if (action.equals("DISCONNECT", ignoreCase = true)) {
            disconnect()
            return EnvelopeCheckResult(true, true, "Session disconnected cleanly.")
        }
        val scope = CompanionScope.entries.firstOrNull { it.key == requiredScopeKey }
        if (scope == null || scope !in session.grantedScopes) {
            record("Blocked action requiring unapproved scope '$requiredScopeKey'.")
            return EnvelopeCheckResult(true, false, "Scope '$requiredScopeKey' not approved.")
        }
        return EnvelopeCheckResult(true, true, "Authorized.")
    }

    fun confirmMediaProjectionConsent() {
        val s = currentSession() ?: return
        if (CompanionScope.SCREEN_SHARE_CONSENT in s.grantedScopes) {
            activeSession = s.copy(mediaProjectionApproved = true)
            record("Owner granted per-session MediaProjection screen share consent.")
        }
    }

    fun canShareScreen(): Boolean {
        val s = currentSession() ?: return false
        return CompanionScope.SCREEN_SHARE_CONSENT in s.grantedScopes && s.mediaProjectionApproved
    }

    fun disconnect() {
        activeSession?.let { record("Disconnected session for ${it.controllerName}.") }
        activeSession = activeSession?.copy(isActive = false, mediaProjectionApproved = false)
        seenMessageIds.clear()
        pendingPin = null
    }

    fun currentSession(): CompanionSession? = activeSession?.takeIf {
        it.isActive && System.currentTimeMillis() < it.expiresAtMs
    }

    private fun record(msg: String) {
        synchronized(_auditLog) {
            _auditLog.add("[${System.currentTimeMillis()}] $msg")
            if (_auditLog.size > 200) _auditLog.removeAt(0)
        }
    }

    companion object {
        const val PROTOCOL_VERSION = "1.0.0"
        private const val MAX_SEEN_MESSAGE_IDS = 1000
        private val HOST_PORT_REGEX = Regex("^[a-zA-Z0-9.-]+:([0-9]{1,5})$")

        fun isValidHostPort(hostPort: String): Boolean {
            val trimmed = hostPort.trim()
            val match = HOST_PORT_REGEX.matchEntire(trimmed) ?: return false
            val port = match.groupValues[1].toIntOrNull() ?: return false
            return port in 1..65535 && !trimmed.contains("..")
        }

        private const val BASE64_ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

        fun encodeBase64(bytes: ByteArray): String {
            if (bytes.isEmpty()) return ""
            val out = StringBuilder(((bytes.size + 2) / 3) * 4)
            var i = 0
            while (i < bytes.size) {
                val b0 = bytes[i].toInt() and 0xFF
                val hasB1 = i + 1 < bytes.size
                val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
                val hasB2 = i + 2 < bytes.size
                val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0
                val triple = (b0 shl 16) or (b1 shl 8) or b2
                out.append(BASE64_ALPHABET[(triple ushr 18) and 0x3F])
                out.append(BASE64_ALPHABET[(triple ushr 12) and 0x3F])
                out.append(if (hasB1) BASE64_ALPHABET[(triple ushr 6) and 0x3F] else '=')
                out.append(if (hasB2) BASE64_ALPHABET[triple and 0x3F] else '=')
                i += 3
            }
            return out.toString()
        }

        fun extractRawJsonObjectField(json: String, fieldName: String): String? {
            var i = 0
            while (i < json.length && json[i].isWhitespace()) i++
            if (i >= json.length || json[i] != '{') return null
            i++
            while (i < json.length) {
                while (i < json.length && (json[i].isWhitespace() || json[i] == ',')) i++
                if (i >= json.length || json[i] == '}') return null
                if (json[i] != '"') return null
                val keyStart = i + 1
                var keyEnd = keyStart
                var escaped = false
                while (keyEnd < json.length) {
                    val ch = json[keyEnd]
                    if (escaped) escaped = false
                    else if (ch == '\\') escaped = true
                    else if (ch == '"') break
                    keyEnd++
                }
                if (keyEnd >= json.length) return null
                val key = json.substring(keyStart, keyEnd)
                i = keyEnd + 1
                while (i < json.length && json[i].isWhitespace()) i++
                if (i >= json.length || json[i] != ':') return null
                i++
                while (i < json.length && json[i].isWhitespace()) i++
                if (i >= json.length) return null
                if (json[i] == '{') {
                    val objStart = i
                    val objEnd = findMatchingBrace(json, i) ?: return null
                    if (key == fieldName) return json.substring(objStart, objEnd + 1)
                    i = objEnd + 1
                } else {
                    i = skipJsonValue(json, i) ?: return null
                }
            }
            return null
        }

        private fun findMatchingBrace(json: String, openIdx: Int): Int? {
            var depth = 0
            var inString = false
            var escaped = false
            for (pos in openIdx until json.length) {
                val ch = json[pos]
                if (escaped) escaped = false
                else if (ch == '\\' && inString) escaped = true
                else if (ch == '"') inString = !inString
                else if (!inString) {
                    if (ch == '{') depth++
                    else if (ch == '}') {
                        depth--
                        if (depth == 0) return pos
                    }
                }
            }
            return null
        }

        private fun skipJsonValue(json: String, startIdx: Int): Int? {
            val ch = json[startIdx]
            if (ch == '"') {
                var pos = startIdx + 1
                var escaped = false
                while (pos < json.length) {
                    val c = json[pos]
                    if (escaped) escaped = false
                    else if (c == '\\') escaped = true
                    else if (c == '"') return pos + 1
                    pos++
                }
                return null
            }
            if (ch == '[') {
                var depth = 0
                var inString = false
                var escaped = false
                for (pos in startIdx until json.length) {
                    val c = json[pos]
                    if (escaped) escaped = false
                    else if (c == '\\' && inString) escaped = true
                    else if (c == '"') inString = !inString
                    else if (!inString) {
                        if (c == '[') depth++
                        else if (c == ']') {
                            depth--
                            if (depth == 0) return pos + 1
                        }
                    }
                }
                return null
            }
            var pos = startIdx
            while (pos < json.length && json[pos] != ',' && json[pos] != '}' && json[pos] != ']') pos++
            return pos
        }
    }
}
