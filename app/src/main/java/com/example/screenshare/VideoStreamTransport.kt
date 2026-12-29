package com.example.screenshare

import com.example.companion.CompanionSessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Shared contract for authenticated, encrypted AVSR v1 video frame sending transports.
 */
interface VideoFrameSenderTransport : Closeable {
    fun isConnected(): Boolean
    fun sendFramePacket(packet: ByteArray): Boolean
}

/**
 * Signed handshake payload exchanged before any video frame is accepted over LAN or WSS.
 */
object VideoHandshakeAuth {
    const val PROTOCOL_VERSION = "1.0.0"
    const val DEFAULT_LAN_VIDEO_PORT = 8445
    private const val MAX_HANDSHAKE_BYTES = 8 * 1024

    fun computeSignatureBase64(canonicalPayload: String, hmacSecretBase64: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(hmacSecretBase64.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return CompanionSessionManager.encodeBase64(mac.doFinal(canonicalPayload.toByteArray(Charsets.UTF_8)))
    }

    fun buildHelloJson(
        sessionId: String,
        role: String,
        hmacSecretBase64: String,
        codecs: List<String> = listOf("h264")
    ): String {
        val nonce = UUID.randomUUID().toString()
        val payload = JSONObject().apply {
            put("protocolVersion", PROTOCOL_VERSION)
            put("sessionId", sessionId)
            put("role", role)
            put("nonce", nonce)
            put("codec", codecs.firstOrNull() ?: "h264")
        }
        val rawPayload = payload.toString()
        val sig = computeSignatureBase64(rawPayload, hmacSecretBase64)
        return JSONObject().apply {
            put("type", "VIDEO_HELLO")
            put("payload", payload)
            put("signature", sig)
        }.toString()
    }

    fun verifyHelloJson(
        rawJson: String,
        expectedSessionId: String,
        hmacSecretBase64: String,
        expectedRole: String
    ): Pair<Boolean, String> {
        if (rawJson.length > MAX_HANDSHAKE_BYTES) {
            return false to "Handshake payload exceeds safe size limit."
        }
        return try {
            val env = JSONObject(rawJson)
            if (env.optString("type") != "VIDEO_HELLO") {
                return false to "Unexpected handshake message type."
            }
            val rawPayload = CompanionSessionManager.extractRawJsonObjectField(rawJson, "payload")
                ?: return false to "Missing handshake payload."
            val providedSig = env.optString("signature")
            val expectedSig = computeSignatureBase64(rawPayload, hmacSecretBase64)
            val sigOk = java.security.MessageDigest.isEqual(
                expectedSig.toByteArray(Charsets.UTF_8),
                providedSig.toByteArray(Charsets.UTF_8)
            )
            if (!sigOk) {
                return false to "Handshake HMAC authentication failed."
            }
            val payload = JSONObject(rawPayload)
            val version = payload.optString("protocolVersion")
            val sessionId = payload.optString("sessionId")
            val role = payload.optString("role")
            val codec = payload.optString("codec")
            val (compatOk, compatMsg) = VideoFrameProtocol.verifyCodecCompatibility(
                senderProtocolVersion = version,
                receiverProtocolVersion = PROTOCOL_VERSION,
                senderCodecs = listOf(codec),
                receiverCodecs = listOf("h264")
            )
            if (!compatOk) return false to compatMsg
            if (sessionId != expectedSessionId) return false to "Session ID mismatch."
            if (!role.equals(expectedRole, ignoreCase = true)) return false to "Unexpected peer role '$role'."
            true to "Authenticated ($compatMsg)"
        } catch (_: Exception) {
            false to "Malformed handshake JSON."
        }
    }

    fun isSecureWssVideoUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        return "wss".equals(uri.scheme, ignoreCase = true) && !uri.host.isNullOrBlank()
    }

    fun normalizeWssVideoUrl(rawEndpointOrUrl: String): String? {
        val trimmed = rawEndpointOrUrl.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("wss://", ignoreCase = true)) {
            return if (isSecureWssVideoUrl(trimmed)) trimmed else null
        }
        if (trimmed.startsWith("https://", ignoreCase = true)) {
            val converted = "wss://" + trimmed.substring("https://".length).trimEnd('/') + "/v1/video"
            return if (isSecureWssVideoUrl(converted)) converted else null
        }
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("ws://", ignoreCase = true)) {
            return null // Reject unencrypted transports strictly
        }
        if (ScreenShareTransportValidator.isValidReceiverHostPort(trimmed)) {
            val candidate = "wss://$trimmed/v1/video"
            return if (isSecureWssVideoUrl(candidate)) candidate else null
        }
        return null
    }
}

/**
 * Direct Android-to-Android LAN TCP sender carrying authenticated HMAC handshake followed
 * strictly by AES-256-GCM encrypted AVSR v1 binary frames (4-byte length prefix).
 */
class LanEncryptedSocketSender(
    private val host: String,
    private val port: Int,
    private val sessionId: String,
    private val hmacSecretBase64: String,
    private val onConnected: (String) -> Unit,
    private val onDisconnected: (String) -> Unit
) : VideoFrameSenderTransport {
    private val connected = AtomicBoolean(false)
    private val sendLock = Any()
    private var socket: Socket? = null
    private var outStream: DataOutputStream? = null

    fun connect(timeoutMs: Int = 4_000): Result<Unit> {
        return try {
            val sock = Socket()
            sock.tcpNoDelay = true
            sock.soTimeout = timeoutMs
            sock.connect(InetSocketAddress(host, port), timeoutMs)

            val output = DataOutputStream(sock.getOutputStream())
            val input = DataInputStream(sock.getInputStream())

            // Send authenticated HMAC-SHA256 handshake before any video frame
            val helloBytes = VideoHandshakeAuth.buildHelloJson(
                sessionId = sessionId,
                role = "sender",
                hmacSecretBase64 = hmacSecretBase64
            ).toByteArray(Charsets.UTF_8)
            output.writeInt(helloBytes.size)
            output.write(helloBytes)
            output.flush()

            val ackLen = input.readInt()
            if (ackLen <= 0 || ackLen > 4096) {
                throw IllegalStateException("Invalid handshake ACK length.")
            }
            val ackBytes = ByteArray(ackLen)
            input.readFully(ackBytes)
            val ackJson = JSONObject(String(ackBytes, Charsets.UTF_8))
            if (!ackJson.optBoolean("accepted", false)) {
                val reason = ackJson.optString("reason", "Receiver rejected session.")
                throw SecurityException(reason)
            }

            synchronized(sendLock) {
                socket = sock
                outStream = output
                connected.set(true)
            }
            onConnected("Connected to $host:$port (AES-256-GCM + HMAC handshake verified).")
            Result.success(Unit)
        } catch (e: Exception) {
            close()
            val msg = "LAN video connect failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
            onDisconnected(msg)
            Result.failure(e)
        }
    }

    override fun isConnected(): Boolean = connected.get()

    override fun sendFramePacket(packet: ByteArray): Boolean {
        if (!connected.get()) return false
        if (packet.size > VideoFrameProtocol.MAX_PACKET_BYTES) return false
        return try {
            synchronized(sendLock) {
                val out = outStream ?: return false
                out.writeInt(packet.size)
                out.write(packet)
                out.flush()
            }
            true
        } catch (e: Exception) {
            close()
            onDisconnected("LAN video transport closed: ${e.localizedMessage ?: "peer disconnected"}")
            false
        }
    }

    override fun close() {
        val wasConnected = connected.getAndSet(false)
        synchronized(sendLock) {
            runCatching { outStream?.close() }
            runCatching { socket?.close() }
            outStream = null
            socket = null
        }
        if (wasConnected) {
            onDisconnected("Video transport closed.")
        }
    }
}

/**
 * Direct Android-to-Android LAN receiver listening on a user-activated local port,
 * enforcing signed HMAC handshake, AES-256-GCM frame decryption, strict replay checks,
 * and bounded keyframe-aware buffering before handing frames to H264VideoDecoder.
 */
class LanEncryptedSocketReceiver(
    private val port: Int = VideoHandshakeAuth.DEFAULT_LAN_VIDEO_PORT,
    private val sessionId: String,
    private val hmacSecretBase64: String,
    private val onStatus: (String) -> Unit,
    private val onAuthorizedPeer: (peerAddress: String, compatNote: String) -> Unit,
    private val onValidFrame: (VideoFrameProtocol.DecodedVideoFrame) -> Unit,
    private val onRejectedFrame: (code: String, reason: String) -> Unit,
    private val onDisconnected: (String) -> Unit
) : Closeable {
    private val active = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var clientSocket: Socket? = null
    private var acceptJob: Job? = null
    private val rejectedCount = AtomicLong(0L)
    private val receivedCount = AtomicLong(0L)

    fun start(): Result<Int> {
        if (active.get()) return Result.success(serverSocket?.localPort ?: port)
        return try {
            val srv = ServerSocket()
            srv.reuseAddress = true
            srv.bind(InetSocketAddress(port))
            serverSocket = srv
            active.set(true)
            val boundPort = srv.localPort
            onStatus("Listening on LAN port $boundPort for authorized H.264 sender…")
            acceptJob = scope.launch { acceptLoop(srv) }
            Result.success(boundPort)
        } catch (e: Exception) {
            close()
            Result.failure(e)
        }
    }

    fun receivedFrames(): Long = receivedCount.get()
    fun rejectedFrames(): Long = rejectedCount.get()

    private fun acceptLoop(srv: ServerSocket) {
        val videoKey = VideoFrameProtocol.deriveSessionVideoKey(sessionId, hmacSecretBase64)
        try {
            while (active.get() && scope.isActive) {
                val client = srv.accept()
                client.tcpNoDelay = true
                client.soTimeout = 10_000
                clientSocket = client
                handleClient(client, videoKey)
            }
        } catch (e: Exception) {
            if (active.get()) {
                onDisconnected("Receiver stopped: ${e.localizedMessage ?: "socket closed"}")
            }
        }
    }

    private fun handleClient(client: Socket, videoKey: ByteArray) {
        val peerAddr = client.inetAddress?.hostAddress ?: "unknown"
        var lastSequence = 0L
        try {
            val input = DataInputStream(client.getInputStream())
            val output = DataOutputStream(client.getOutputStream())

            val helloLen = input.readInt()
            if (helloLen <= 0 || helloLen > 8192) {
                sendAck(output, false, "Invalid handshake size.")
                onRejectedFrame("BAD_HANDSHAKE", "Invalid handshake length from $peerAddr.")
                return
            }
            val helloBytes = ByteArray(helloLen)
            input.readFully(helloBytes)
            val (ok, reason) = VideoHandshakeAuth.verifyHelloJson(
                rawJson = String(helloBytes, Charsets.UTF_8),
                expectedSessionId = sessionId,
                hmacSecretBase64 = hmacSecretBase64,
                expectedRole = "sender"
            )
            sendAck(output, ok, reason)
            if (!ok) {
                onRejectedFrame("UNAUTHORIZED_PEER", reason)
                return
            }

            onAuthorizedPeer(peerAddr, reason)
            client.soTimeout = 15_000

            while (active.get()) {
                val frameLen = input.readInt()
                if (frameLen < VideoFrameProtocol.HEADER_SIZE || frameLen > VideoFrameProtocol.MAX_PACKET_BYTES) {
                    rejectedCount.incrementAndGet()
                    onRejectedFrame("FRAME_SIZE", "Rejected invalid frame packet size ($frameLen bytes).")
                    break
                }
                val packet = ByteArray(frameLen)
                input.readFully(packet)

                when (val result = VideoFrameProtocol.decodeAndVerifyFrame(packet, videoKey, lastSequence)) {
                    is VideoFrameProtocol.FrameValidationResult.Valid -> {
                        lastSequence = result.frame.header.sequence
                        receivedCount.incrementAndGet()
                        onValidFrame(result.frame)
                        if (result.frame.header.isEndOfStream) break
                    }
                    is VideoFrameProtocol.FrameValidationResult.Rejected -> {
                        rejectedCount.incrementAndGet()
                        onRejectedFrame(result.code, result.reason)
                    }
                }
            }
        } catch (e: Exception) {
            if (active.get()) {
                onDisconnected("Sender $peerAddr disconnected: ${e.localizedMessage ?: "stream ended"}")
            }
        } finally {
            runCatching { client.close() }
            if (clientSocket === client) clientSocket = null
        }
    }

    private fun sendAck(output: DataOutputStream, accepted: Boolean, reason: String) {
        val ack = JSONObject().apply {
            put("type", "VIDEO_ACK")
            put("accepted", accepted)
            put("reason", reason)
        }.toString().toByteArray(Charsets.UTF_8)
        runCatching {
            output.writeInt(ack.size)
            output.write(ack)
            output.flush()
        }
    }

    override fun close() {
        active.set(false)
        acceptJob?.cancel()
        acceptJob = null
        runCatching { clientSocket?.close() }
        runCatching { serverSocket?.close() }
        clientSocket = null
        serverSocket = null
        scope.cancel()
    }
}

/**
 * TLS-only OkHttp WebSocket sender for Windows Receiver & HTTPS/WSS Web Dashboard /v1/video.
 * Rejects ws:// and http:// endpoints strictly.
 */
class WssVideoStreamClient(
    private val wssUrl: String,
    private val sessionId: String,
    private val hmacSecretBase64: String,
    private val onConnected: (String) -> Unit,
    private val onDisconnected: (String) -> Unit
) : VideoFrameSenderTransport {
    private val connected = AtomicBoolean(false)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private var socket: WebSocket? = null

    fun connect(): Result<Unit> {
        if (!VideoHandshakeAuth.isSecureWssVideoUrl(wssUrl)) {
            val err = SecurityException("Insecure video receiver URL rejected; wss:// is required.")
            onDisconnected(err.message ?: "wss:// required")
            return Result.failure(err)
        }
        return try {
            val req = Request.Builder().url(wssUrl).build()
            socket = httpClient.newWebSocket(req, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val hello = VideoHandshakeAuth.buildHelloJson(
                        sessionId = sessionId,
                        role = "sender",
                        hmacSecretBase64 = hmacSecretBase64
                    )
                    webSocket.send(hello)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (text.length > 8192) {
                        webSocket.close(1009, "Handshake ACK too large")
                        return
                    }
                    val ack = runCatching { JSONObject(text) }.getOrNull() ?: return
                    if (ack.optString("type") != "VIDEO_ACK") return
                    if (ack.optBoolean("accepted", false)) {
                        connected.set(true)
                        onConnected("Connected & authenticated over TLS WSS to $wssUrl.")
                    } else {
                        val reason = ack.optString("reason", "Server rejected video handshake.")
                        connected.set(false)
                        webSocket.close(1008, reason)
                        onDisconnected("WSS video rejected: $reason")
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    connected.set(false)
                    onDisconnected("WSS video closed ($code): ${reason.ifBlank { "closed" }}")
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    connected.set(false)
                    onDisconnected("WSS video failed: ${t.localizedMessage ?: "TLS/host unreachable"}")
                }
            })
            Result.success(Unit)
        } catch (e: Exception) {
            close()
            Result.failure(e)
        }
    }

    override fun isConnected(): Boolean = connected.get()

    override fun sendFramePacket(packet: ByteArray): Boolean {
        if (!connected.get()) return false
        if (packet.size > VideoFrameProtocol.MAX_PACKET_BYTES) return false
        val ws = socket ?: return false
        return ws.send(packet.toByteString(0, packet.size))
    }

    override fun close() {
        connected.set(false)
        socket?.close(1000, "Stream ended")
        socket = null
        runCatching { httpClient.dispatcher.executorService.shutdown() }
        runCatching { httpClient.connectionPool.evictAll() }
    }
}
