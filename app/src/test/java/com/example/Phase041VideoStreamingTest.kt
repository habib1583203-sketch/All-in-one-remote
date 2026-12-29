package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.model.HardwareCapabilities
import com.example.screenshare.BoundedFrameBuffer
import com.example.screenshare.LanEncryptedSocketReceiver
import com.example.screenshare.LanEncryptedSocketSender
import com.example.screenshare.ReceiverPlaybackState
import com.example.screenshare.ReceiverVideoMetrics
import com.example.screenshare.ScreenShareRole
import com.example.screenshare.ScreenShareSessionCoordinator
import com.example.screenshare.VideoFrameProtocol
import com.example.screenshare.VideoHandshakeAuth
import com.example.ui.screens.ScreenShareScreen
import com.example.ui.theme.AllInOneRemoteTheme
import com.example.ui.theme.AppThemeMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class Phase041VideoStreamingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sessionId = "sess-p041-loopback"
    private val hmacSecret = "dGVzdC1obWFjLXNlY3JldC1mb3ItcGhhc2UtMDQxLWtleQ=="

    @Test
    fun `AVSR v1 encrypts decrypts and rejects tampered replayed wrong-key and malformed packets`() {
        val key = VideoFrameProtocol.deriveSessionVideoKey(sessionId, hmacSecret)
        val prefix = byteArrayOf(0x10, 0x20, 0x30, 0x40)
        val spsPps = VideoFrameProtocol.combineCsdBuffers(
            byteArrayOf(0x00, 0x00, 0x00, 0x01, 0x67, 0x42, 0xE0.toByte(), 0x1E),
            byteArrayOf(0x00, 0x00, 0x00, 0x01, 0x68, 0xCE.toByte(), 0x38, 0x80.toByte())
        )

        val packet = VideoFrameProtocol.encodeEncryptedFrame(
            sessionKey = key,
            noncePrefix = prefix,
            sequence = 1L,
            presentationTimeUs = 33_333L,
            width = 1280,
            height = 720,
            isKeyframe = false,
            isCodecConfig = true,
            isEndOfStream = false,
            plaintextPayload = spsPps
        )

        // Valid decode
        val ok = VideoFrameProtocol.decodeAndVerifyFrame(packet, key, 0L)
        assertTrue(ok is VideoFrameProtocol.FrameValidationResult.Valid)
        val frame = (ok as VideoFrameProtocol.FrameValidationResult.Valid).frame
        assertTrue(frame.header.isCodecConfig)
        assertTrue(frame.header.isEncrypted)
        assertEquals(1280, frame.header.width)
        assertEquals(720, frame.header.height)
        assertArrayEquals(spsPps, frame.payload)

        // Replay rejected
        val replay = VideoFrameProtocol.decodeAndVerifyFrame(packet, key, 1L)
        assertEquals("REPLAY_OR_ORDER", (replay as VideoFrameProtocol.FrameValidationResult.Rejected).code)

        // Header AAD tampering rejected
        val tamperedHeader = packet.copyOf()
        tamperedHeader[24] = (tamperedHeader[24].toInt() xor 0x01).toByte()
        val badAad = VideoFrameProtocol.decodeAndVerifyFrame(tamperedHeader, key, 0L)
        assertEquals("AUTH_FAILED", (badAad as VideoFrameProtocol.FrameValidationResult.Rejected).code)

        // Wrong key rejected
        val wrongKey = VideoFrameProtocol.deriveSessionVideoKey("other", "other-secret")
        val wrongKeyRes = VideoFrameProtocol.decodeAndVerifyFrame(packet, wrongKey, 0L)
        assertEquals("AUTH_FAILED", (wrongKeyRes as VideoFrameProtocol.FrameValidationResult.Rejected).code)

        // Unencrypted flag rejected
        val unencrypted = packet.copyOf()
        unencrypted[6] = (unencrypted[6].toInt() and VideoFrameProtocol.FLAG_ENCRYPTED_AES_GCM.inv()).toByte()
        val noEncRes = VideoFrameProtocol.decodeAndVerifyFrame(unencrypted, key, 0L)
        assertEquals("UNENCRYPTED", (noEncRes as VideoFrameProtocol.FrameValidationResult.Rejected).code)

        // Truncated & bad magic rejected
        assertEquals(
            "TRUNCATED",
            (VideoFrameProtocol.decodeAndVerifyFrame(byteArrayOf(1, 2, 3), key, 0L)
                as VideoFrameProtocol.FrameValidationResult.Rejected).code
        )
        val badMagic = packet.copyOf()
        badMagic[0] = 0x58
        assertEquals(
            "BAD_MAGIC",
            (VideoFrameProtocol.decodeAndVerifyFrame(badMagic, key, 0L)
                as VideoFrameProtocol.FrameValidationResult.Rejected).code
        )
    }

    @Test
    fun `bounded frame buffer preserves codec config waits for keyframe and drops oldest deltas`() {
        val buf = BoundedFrameBuffer(maxFrames = 3, maxBytes = 1024)
        fun mkFrame(seq: Long, key: Boolean = false, cfg: Boolean = false, size: Int = 10): VideoFrameProtocol.DecodedVideoFrame {
            var flags = VideoFrameProtocol.FLAG_ENCRYPTED_AES_GCM
            if (key) flags = flags or VideoFrameProtocol.FLAG_KEYFRAME
            if (cfg) flags = flags or VideoFrameProtocol.FLAG_CODEC_CONFIG
            return VideoFrameProtocol.DecodedVideoFrame(
                header = VideoFrameProtocol.FrameHeader(1, 1, flags, seq, seq * 1000L, 640, 360, size + 16),
                payload = ByteArray(size) { seq.toByte() }
            )
        }

        // Config preserved; delta before keyframe dropped
        assertTrue(buf.enqueue(mkFrame(1, cfg = true)))
        assertFalse(buf.enqueue(mkFrame(2)))
        assertTrue(buf.enqueue(mkFrame(3, key = true)))
        assertTrue(buf.enqueue(mkFrame(4)))
        assertTrue(buf.enqueue(mkFrame(5))) // triggers drop of oldest non-config frame (keyframe #3)

        val first = buf.dequeue()
        assertNotNull(first)
        assertTrue(first!!.header.isCodecConfig)
        assertTrue(buf.stats().droppedFrames >= 2)

        buf.clear()
        assertNull(buf.dequeue())
        assertTrue(buf.stats().awaitingKeyframe)
    }

    @Test
    fun `handshake auth enforces HMAC codec compatibility and strict wss url gating`() {
        val hello = VideoHandshakeAuth.buildHelloJson(sessionId, "sender", hmacSecret, listOf("h264"))
        assertTrue(VideoHandshakeAuth.verifyHelloJson(hello, sessionId, hmacSecret, "sender").first)
        assertFalse(VideoHandshakeAuth.verifyHelloJson(hello, "wrong-session", hmacSecret, "sender").first)
        assertFalse(VideoHandshakeAuth.verifyHelloJson(hello, sessionId, "wrong-secret", "sender").first)
        assertFalse(VideoHandshakeAuth.verifyHelloJson(hello, sessionId, hmacSecret, "viewer").first)

        val (compatOk, _) = VideoFrameProtocol.verifyCodecCompatibility("1.0.0", "1.0.0", listOf("h264"), listOf("h264"))
        assertTrue(compatOk)
        val (compatFail, _) = VideoFrameProtocol.verifyCodecCompatibility("1.0.0", "1.0.0", listOf("vp9"), listOf("h264"))
        assertFalse(compatFail)

        assertEquals("wss://192.168.1.50:8444/v1/video", VideoHandshakeAuth.normalizeWssVideoUrl("https://192.168.1.50:8444"))
        assertEquals("wss://192.168.1.50:8443/v1/video", VideoHandshakeAuth.normalizeWssVideoUrl("192.168.1.50:8443"))
        assertNull(VideoHandshakeAuth.normalizeWssVideoUrl("http://192.168.1.50:8787"))
        assertNull(VideoHandshakeAuth.normalizeWssVideoUrl("ws://192.168.1.50:8787/v1/video"))
    }

    @Test
    fun `LAN encrypted socket sender and receiver authenticate transfer frames reject replay and clean up`() {
        val received = mutableListOf<VideoFrameProtocol.DecodedVideoFrame>()
        val rejected = AtomicInteger(0)
        val peerAuthorized = CountDownLatch(1)
        val eosReceived = CountDownLatch(1)
        val lastError = AtomicReference<String?>(null)

        val receiver = LanEncryptedSocketReceiver(
            port = 0, // ephemeral loopback port
            sessionId = sessionId,
            hmacSecretBase64 = hmacSecret,
            onStatus = {},
            onAuthorizedPeer = { _, _ -> peerAuthorized.countDown() },
            onValidFrame = { frame ->
                synchronized(received) { received.add(frame) }
                if (frame.header.isEndOfStream) eosReceived.countDown()
            },
            onRejectedFrame = { _, reason ->
                rejected.incrementAndGet()
                lastError.set(reason)
            },
            onDisconnected = {}
        )

        val boundPort = receiver.start().getOrThrow()
        assertTrue(boundPort > 0)

        try {
            // 1. Unauthorized sender with wrong secret must fail handshake
            val attacker = LanEncryptedSocketSender(
                host = "127.0.0.1",
                port = boundPort,
                sessionId = sessionId,
                hmacSecretBase64 = "wrong-secret-base64==",
                onConnected = {},
                onDisconnected = {}
            )
            assertTrue(attacker.connect(timeoutMs = 2000).isFailure)
            assertFalse(attacker.isConnected())
            attacker.close()

            // 2. Authorized sender transmits config + keyframe + delta + replayed + tampered + EOS
            val sender = LanEncryptedSocketSender(
                host = "127.0.0.1",
                port = boundPort,
                sessionId = sessionId,
                hmacSecretBase64 = hmacSecret,
                onConnected = {},
                onDisconnected = {}
            )
            assertTrue(sender.connect(timeoutMs = 2000).isSuccess)
            assertTrue(peerAuthorized.await(2, TimeUnit.SECONDS))

            val key = VideoFrameProtocol.deriveSessionVideoKey(sessionId, hmacSecret)
            val prefix = VideoFrameProtocol.newNoncePrefix()
            val cfgPkt = VideoFrameProtocol.encodeEncryptedFrame(
                key, prefix, 1L, 0L, 1280, 720, false, true, false,
                byteArrayOf(0x00, 0x00, 0x00, 0x01, 0x67, 0x42, 0xE0.toByte(), 0x1E)
            )
            val keyPkt = VideoFrameProtocol.encodeEncryptedFrame(
                key, prefix, 2L, 16_667L, 1280, 720, true, false, false,
                byteArrayOf(0x00, 0x00, 0x00, 0x01, 0x65, 0x88.toByte(), 0x84.toByte())
            )
            val tampered = keyPkt.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 0xFF).toByte() }
            val eosPkt = VideoFrameProtocol.encodeEncryptedFrame(
                key, prefix, 3L, 33_333L, 1280, 720, false, false, true, ByteArray(0)
            )

            assertTrue(sender.sendFramePacket(cfgPkt))
            assertTrue(sender.sendFramePacket(keyPkt))
            assertTrue(sender.sendFramePacket(keyPkt))   // replay -> rejected
            assertTrue(sender.sendFramePacket(tampered)) // bad GCM tag -> rejected
            assertTrue(sender.sendFramePacket(eosPkt))

            assertTrue(eosReceived.await(3, TimeUnit.SECONDS))
            synchronized(received) {
                assertEquals(3, received.size) // cfg + key + eos
                assertTrue(received[0].header.isCodecConfig)
                assertTrue(received[1].header.isKeyframe)
                assertTrue(received[2].header.isEndOfStream)
            }
            assertTrue(rejected.get() >= 3) // attacker handshake + replay + tampered
            sender.close()
        } finally {
            receiver.close()
        }
    }

    @Test
    fun `screen share UI renders honest sender pipeline and receiver viewer cards`() {
        val coord = ScreenShareSessionCoordinator()
        coord.refreshReceivers(emptyList(), emptyList(), "", HardwareCapabilities(hasWifi = true, isOnline = true))
        coord.selectRole(ScreenShareRole.RECEIVER)
        coord.updateReceiverVideoMetrics {
            ReceiverVideoMetrics(
                playbackState = ReceiverPlaybackState.IDLE,
                localEndpointHint = "192.168.1.40:8445"
            )
        }
        val rxSnapshot = coord.snapshot.value

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                ScreenShareScreen(
                    snapshot = rxSnapshot,
                    hasWifi = true,
                    onBack = {},
                    onRefreshReceivers = {},
                    onSelectRole = {},
                    onSelectReceiver = {},
                    onRotatePin = {},
                    onAuthorizePairing = { false },
                    onPrepareConsent = { false },
                    onConsentGranted = { _, _ -> },
                    onConsentDenied = {},
                    onStopSharing = {},
                    onNotifyUser = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("receiver_video_viewer_card").assertIsDisplayed()
        composeRule.onNodeWithTag("receiver_surface_view").assertIsDisplayed()
        composeRule.onNodeWithTag("receiver_start_listening_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("receiver_playback_badge").assertIsDisplayed()
    }
}
