package com.example.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class CompanionSessionManagerTest {

    private fun sign(payload: String, secret: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return Base64.getEncoder().encodeToString(mac.doFinal(payload.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun pinLockoutInvalidatesAfterFiveWrongAttempts() {
        val mgr = CompanionSessionManager()
        val pin = mgr.generatePairingPin(ttlSeconds = 120)
        val wrong = if (pin == "123456") "654321" else "123456"

        repeat(5) {
            assertNull(mgr.approveSession(wrong, "Attacker", setOf(CompanionScope.REMOTE_ASSIST_VIEW)))
        }
        assertNull(mgr.approveSession(pin, "Owner", setOf(CompanionScope.REMOTE_ASSIST_VIEW)))
    }

    @Test
    fun verifyEnvelopeChecksVersionSignatureReplayScopeAndDisconnect() {
        val mgr = CompanionSessionManager()
        val pin = mgr.generatePairingPin(ttlSeconds = 120)
        val session = mgr.approveSession(
            submittedPin = pin,
            controllerName = "Main Phone",
            scopes = setOf(CompanionScope.REMOTE_ASSIST_VIEW, CompanionScope.SCREEN_SHARE_CONSENT),
            durationMinutes = 30
        )
        assertNotNull(session)
        session!!

        // Screen share requires explicit per-session MediaProjection consent
        assertFalse(mgr.canShareScreen())
        mgr.confirmMediaProjectionConsent()
        assertTrue(mgr.canShareScreen())

        val payload = "{\"commandId\":\"c1\",\"action\":\"STATUS_READ\",\"status\":\"SUBMITTED\"}"
        val sig = sign(payload, session.hmacSecretBase64)

        // Wrong protocolVersion rejected
        val (badVerOk, _) = mgr.verifyEnvelope(
            session.sessionId, "m0", payload, sig, "view", protocolVersion = "0.9.0"
        )
        assertFalse(badVerOk)

        // Tampered signature rejected
        val (badSigOk, _) = mgr.verifyEnvelope(
            session.sessionId, "m1", payload, "invalid", "view"
        )
        assertFalse(badSigOk)

        // Valid authorized envelope accepted
        val (ok, _) = mgr.verifyEnvelope(session.sessionId, "m1", payload, sig, "view")
        assertTrue(ok)

        // Replay rejected
        val (replayOk, _) = mgr.verifyEnvelope(session.sessionId, "m1", payload, sig, "view")
        assertFalse(replayOk)

        // Unapproved scope rejected
        val (scopeOk, _) = mgr.verifyEnvelope(session.sessionId, "m2", payload, sig, "file_transfer")
        assertFalse(scopeOk)

        // Authorized DISCONNECT terminates session immediately
        val dcPayload = "{\"commandId\":\"c2\",\"action\":\"DISCONNECT\",\"status\":\"SUBMITTED\"}"
        val dcSig = sign(dcPayload, session.hmacSecretBase64)
        val (dcOk, dcMsg) = mgr.verifyEnvelope(
            session.sessionId, "m3", dcPayload, dcSig, "view", action = "DISCONNECT"
        )
        assertTrue(dcOk)
        assertEquals("Session disconnected cleanly.", dcMsg)
        assertNull(mgr.currentSession())
        assertFalse(mgr.canShareScreen())
    }

    @Test
    fun verifyEnvelopeDetailedPreventsSigningOracleAndExtractsTopLevelPayload() {
        val mgr = CompanionSessionManager()
        val pin = mgr.generatePairingPin(ttlSeconds = 120)
        val session = mgr.approveSession(
            submittedPin = pin,
            controllerName = "Main Phone",
            scopes = setOf(CompanionScope.REMOTE_ASSIST_VIEW),
            durationMinutes = 30
        )!!

        // Spoofed "payload" text inside senderId must be ignored by top-level extractor
        val realPayload = "{ \"status\": \"SUBMITTED\", \"action\": \"STATUS_READ\", \"commandId\": \"c9\" }"
        val envelope = """{"protocolVersion":"1.0.0","senderId":"fake \"payload\": {\"x\":1}","payload":$realPayload}"""
        val extracted = CompanionSessionManager.extractRawJsonObjectField(envelope, "payload")
        assertEquals(realPayload, extracted)

        // Invalid HMAC must return authenticated=false (never sign ERROR reply with session key)
        val forged = mgr.verifyEnvelopeDetailed(session.sessionId, "m10", realPayload, "AAAA", "view")
        assertFalse(forged.authenticated)
        assertFalse(forged.authorized)

        // Valid HMAC with unapproved scope returns authenticated=true, authorized=false
        val validSig = sign(realPayload, session.hmacSecretBase64)
        val scopeDenied = mgr.verifyEnvelopeDetailed(session.sessionId, "m11", realPayload, validSig, "file_transfer")
        assertTrue(scopeDenied.authenticated)
        assertFalse(scopeDenied.authorized)

        // Strict host:port validation blocks URL/path injection
        assertTrue(CompanionSessionManager.isValidHostPort("192.168.1.50:8443"))
        assertTrue(CompanionSessionManager.isValidHostPort("pc.local:8443"))
        assertFalse(CompanionSessionManager.isValidHostPort("192.168.1.50:8443/evil?x=1"))
        assertFalse(CompanionSessionManager.isValidHostPort("wss://192.168.1.50:8443"))
        assertFalse(CompanionSessionManager.isValidHostPort("192.168.1.50:99999"))
        assertFalse(CompanionSessionManager.isValidHostPort("192.168..1:8443"))
    }
}
