package com.example.screenshare

import android.media.projection.MediaProjection
import android.view.Surface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.atomic.AtomicLong

/**
 * Coordinates the real Phase 04.1 end-to-end H.264 screen streaming pipeline:
 *   Sender:   MediaProjection -> H264ScreenEncoder -> AVSR v1 AES-256-GCM -> LAN TCP / TLS WSS
 *   Receiver: LAN TCP (HMAC + AES-256-GCM) -> BoundedFrameBuffer -> H264VideoDecoder -> Surface
 *
 * Guarantees zero simulated frames, honest error/connection states, and deterministic cleanup.
 */
class LiveVideoPipelineController(
    private val coordinator: ScreenShareSessionCoordinator
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Sender state
    private var encoder: H264ScreenEncoder? = null
    private var senderTransport: VideoFrameSenderTransport? = null
    private var senderKey: ByteArray? = null
    private var senderNoncePrefix: ByteArray? = null
    private val senderSeq = AtomicLong(0L)
    private val sentFrames = AtomicLong(0L)
    private val sentBytes = AtomicLong(0L)
    private val droppedSendFrames = AtomicLong(0L)

    // Receiver state
    private val receiverBuffer = BoundedFrameBuffer(maxFrames = 14, maxBytes = 6 * 1024 * 1024)
    private var receiverSocket: LanEncryptedSocketReceiver? = null
    private var decoderDrainJob: Job? = null
    val decoder = H264VideoDecoder(
        onStats = { stats ->
            coordinator.updateReceiverVideoMetrics { prev ->
                prev.copy(
                    playbackState = when {
                        stats.isPlaying -> ReceiverPlaybackState.PLAYING
                        stats.isConfigured && prev.playbackState == ReceiverPlaybackState.HANDSHAKING ->
                            ReceiverPlaybackState.BUFFERING
                        else -> prev.playbackState
                    },
                    decodedFrames = stats.decodedFrames,
                    renderedFrames = stats.renderedFrames,
                    droppedFrames = stats.droppedFrames + receiverBuffer.stats().droppedFrames,
                    videoWidth = if (stats.width > 0) stats.width else prev.videoWidth,
                    videoHeight = if (stats.height > 0) stats.height else prev.videoHeight
                )
            }
        },
        onError = { err ->
            coordinator.updateReceiverVideoMetrics {
                it.copy(
                    playbackState = ReceiverPlaybackState.ERROR,
                    lastError = err
                )
            }
        }
    )

    fun startSenderPipeline(
        mediaProjection: MediaProjection?,
        profile: StreamProfile,
        receiver: CompatibleReceiver,
        sessionId: String,
        hmacSecretBase64: String
    ) {
        stopSender()
        senderSeq.set(0L)
        sentFrames.set(0L)
        sentBytes.set(0L)
        droppedSendFrames.set(0L)

        if (mediaProjection == null) {
            coordinator.updateSenderVideoMetrics {
                it.copy(
                    encodingState = EncodingState.ERROR,
                    isTransportConnected = false,
                    lastTransportNote = "MediaProjection token unavailable — no real frames can be captured."
                )
            }
            return
        }

        val key = VideoFrameProtocol.deriveSessionVideoKey(sessionId, hmacSecretBase64)
        val noncePrefix = VideoFrameProtocol.newNoncePrefix()
        senderKey = key
        senderNoncePrefix = noncePrefix

        coordinator.updateSenderVideoMetrics {
            it.copy(
                encodingState = EncodingState.INITIALIZING,
                transportEndpoint = receiver.endpoint,
                isTransportConnected = false,
                encodedFrames = 0L,
                sentFrames = 0L,
                bytesSent = 0L,
                droppedSendFrames = 0L,
                lastTransportNote = "Connecting authenticated transport to ${receiver.endpoint}..."
            )
        }

        // 1. Connect real encrypted transport asynchronously (never claim connected until handshake succeeds)
        scope.launch {
            val transport = buildSenderTransport(receiver, sessionId, hmacSecretBase64)
            if (transport == null) {
                coordinator.updateSenderVideoMetrics {
                    it.copy(
                        isTransportConnected = false,
                        lastTransportNote = "Invalid or insecure endpoint '${receiver.endpoint}'. Use host:port for Android LAN or wss:// for Windows/Browser."
                    )
                }
                return@launch
            }
            senderTransport = transport
            when (transport) {
                is LanEncryptedSocketSender -> transport.connect()
                is WssVideoStreamClient -> transport.connect()
            }
        }

        // 2. Start real MediaCodec H.264 encoder attached to MediaProjection VirtualDisplay
        val enc = H264ScreenEncoder(
            onEncodedUnit = { data, ptsUs, width, height, isKey, isConfig, isEos ->
                val activeKey = senderKey ?: return@H264ScreenEncoder
                val prefix = senderNoncePrefix ?: return@H264ScreenEncoder
                val seq = senderSeq.incrementAndGet()
                val packet = runCatching {
                    VideoFrameProtocol.encodeEncryptedFrame(
                        sessionKey = activeKey,
                        noncePrefix = prefix,
                        sequence = seq,
                        presentationTimeUs = ptsUs,
                        width = width,
                        height = height,
                        isKeyframe = isKey,
                        isCodecConfig = isConfig,
                        isEndOfStream = isEos,
                        plaintextPayload = data
                    )
                }.getOrNull() ?: return@H264ScreenEncoder

                val tx = senderTransport
                val sent = tx != null && tx.isConnected() && tx.sendFramePacket(packet)
                if (sent) {
                    val fCount = if (isConfig || isEos) sentFrames.get() else sentFrames.incrementAndGet()
                    val bCount = sentBytes.addAndGet(packet.size.toLong())
                    coordinator.updateSenderVideoMetrics {
                        it.copy(
                            isTransportConnected = true,
                            encodedFrames = encoder?.totalEncodedFrames() ?: fCount,
                            sentFrames = fCount,
                            bytesSent = bCount
                        )
                    }
                } else {
                    val dCount = droppedSendFrames.incrementAndGet()
                    coordinator.updateSenderVideoMetrics {
                        it.copy(
                            isTransportConnected = tx?.isConnected() == true,
                            encodedFrames = encoder?.totalEncodedFrames() ?: 0L,
                            droppedSendFrames = dCount
                        )
                    }
                }
            },
            onError = { msg ->
                coordinator.updateSenderVideoMetrics {
                    it.copy(
                        encodingState = EncodingState.ERROR,
                        lastTransportNote = msg
                    )
                }
            }
        )
        encoder = enc

        val startRes = enc.start(mediaProjection, profile)
        startRes.onSuccess { codecName ->
            coordinator.updateSenderVideoMetrics {
                it.copy(
                    encodingState = EncodingState.ENCODING,
                    codecName = codecName
                )
            }
        }.onFailure { err ->
            coordinator.updateSenderVideoMetrics {
                it.copy(
                    encodingState = EncodingState.ERROR,
                    lastTransportNote = "H.264 encoder unavailable: ${err.localizedMessage ?: err.javaClass.simpleName}"
                )
            }
        }
    }

    private fun buildSenderTransport(
        receiver: CompatibleReceiver,
        sessionId: String,
        hmacSecretBase64: String
    ): VideoFrameSenderTransport? {
        return when (receiver.platform) {
            ReceiverPlatform.ANDROID_COMPANION -> {
                val ep = receiver.endpoint.trim()
                if (!ScreenShareTransportValidator.isValidReceiverHostPort(ep)) return null
                val host = ep.substringBeforeLast(":")
                val port = ep.substringAfterLast(":").toIntOrNull() ?: return null
                LanEncryptedSocketSender(
                    host = host,
                    port = port,
                    sessionId = sessionId,
                    hmacSecretBase64 = hmacSecretBase64,
                    onConnected = { note ->
                        encoder?.requestKeyFrame()
                        coordinator.updateSenderVideoMetrics {
                            it.copy(isTransportConnected = true, lastTransportNote = note)
                        }
                    },
                    onDisconnected = { note ->
                        coordinator.updateSenderVideoMetrics {
                            it.copy(isTransportConnected = false, lastTransportNote = note)
                        }
                    }
                )
            }
            ReceiverPlatform.WINDOWS_RECEIVER, ReceiverPlatform.BROWSER_DASHBOARD -> {
                val wssUrl = VideoHandshakeAuth.normalizeWssVideoUrl(receiver.endpoint) ?: return null
                WssVideoStreamClient(
                    wssUrl = wssUrl,
                    sessionId = sessionId,
                    hmacSecretBase64 = hmacSecretBase64,
                    onConnected = { note ->
                        encoder?.requestKeyFrame()
                        coordinator.updateSenderVideoMetrics {
                            it.copy(
                                isTransportConnected = true,
                                transportEndpoint = wssUrl,
                                lastTransportNote = note
                            )
                        }
                    },
                    onDisconnected = { note ->
                        coordinator.updateSenderVideoMetrics {
                            it.copy(isTransportConnected = false, lastTransportNote = note)
                        }
                    }
                )
            }
        }
    }

    fun requestKeyFrame() {
        encoder?.requestKeyFrame()
    }

    fun updateEncoderBitrate(bitrateKbps: Int) {
        encoder?.updateBitrateKbps(bitrateKbps)
    }

    fun stopSender() {
        val enc = encoder; encoder = null
        enc?.stopAndRelease(emitEos = senderTransport?.isConnected() == true)
        enc?.shutdown()
        val tx = senderTransport; senderTransport = null
        runCatching { tx?.close() }
        senderKey = null
        senderNoncePrefix = null
        coordinator.updateSenderVideoMetrics {
            it.copy(
                encodingState = EncodingState.STOPPED,
                isTransportConnected = false
            )
        }
    }

    // ---- Android Receiver Pipeline ----

    fun attachReceiverSurface(surface: Surface?) {
        decoder.attachSurface(surface)
    }

    fun startReceiverListening(
        sessionId: String,
        hmacSecretBase64: String,
        port: Int = VideoHandshakeAuth.DEFAULT_LAN_VIDEO_PORT
    ): Result<Int> {
        stopReceiver()
        receiverBuffer.clear()
        val localIp = resolveLocalWifiIpv4() ?: "Wi-Fi IP unavailable"

        val rx = LanEncryptedSocketReceiver(
            port = port,
            sessionId = sessionId,
            hmacSecretBase64 = hmacSecretBase64,
            onStatus = { status ->
                coordinator.updateReceiverVideoMetrics {
                    it.copy(
                        playbackState = ReceiverPlaybackState.LISTENING,
                        listeningPort = port,
                        localEndpointHint = "$localIp:$port",
                        lastError = null,
                        compatibilityNote = status
                    )
                }
            },
            onAuthorizedPeer = { peerAddr, compatNote ->
                coordinator.updateReceiverVideoMetrics {
                    it.copy(
                        playbackState = ReceiverPlaybackState.BUFFERING,
                        peerAddress = peerAddr,
                        compatibilityVerified = true,
                        compatibilityNote = compatNote,
                        lastError = null
                    )
                }
            },
            onValidFrame = { frame ->
                receiverBuffer.enqueue(frame)
                coordinator.updateReceiverVideoMetrics {
                    it.copy(receivedFrames = receiverSocket?.receivedFrames() ?: it.receivedFrames + 1L)
                }
            },
            onRejectedFrame = { code, reason ->
                coordinator.updateReceiverVideoMetrics {
                    it.copy(
                        rejectedFrames = receiverSocket?.rejectedFrames() ?: it.rejectedFrames + 1L,
                        lastError = "[$code] $reason"
                    )
                }
            },
            onDisconnected = { note ->
                coordinator.updateReceiverVideoMetrics {
                    it.copy(
                        playbackState = ReceiverPlaybackState.STOPPED,
                        lastError = note
                    )
                }
            }
        )

        val bound = rx.start()
        bound.onSuccess { boundPort ->
            receiverSocket = rx
            coordinator.updateReceiverVideoMetrics {
                it.copy(
                    playbackState = ReceiverPlaybackState.LISTENING,
                    listeningPort = boundPort,
                    localEndpointHint = "$localIp:$boundPort",
                    receivedFrames = 0L,
                    decodedFrames = 0L,
                    renderedFrames = 0L,
                    droppedFrames = 0L,
                    rejectedFrames = 0L,
                    lastError = null
                )
            }
            startReceiverDecodeLoop()
        }.onFailure { err ->
            rx.close()
            coordinator.updateReceiverVideoMetrics {
                it.copy(
                    playbackState = ReceiverPlaybackState.ERROR,
                    lastError = "Unable to bind LAN receiver port $port: ${err.localizedMessage ?: err.javaClass.simpleName}"
                )
            }
        }
        return bound
    }

    private fun startReceiverDecodeLoop() {
        decoderDrainJob?.cancel()
        decoderDrainJob = scope.launch {
            while (isActive) {
                val frame = receiverBuffer.dequeue()
                if (frame != null) {
                    decoder.submitFrame(frame)
                } else {
                    delay(8L)
                }
            }
        }
    }

    fun stopReceiver() {
        decoderDrainJob?.cancel()
        decoderDrainJob = null
        val rx = receiverSocket; receiverSocket = null
        runCatching { rx?.close() }
        receiverBuffer.clear()
        decoder.release()
        coordinator.updateReceiverVideoMetrics {
            it.copy(
                playbackState = ReceiverPlaybackState.IDLE,
                peerAddress = "",
                compatibilityVerified = false
            )
        }
    }

    fun releaseAll() {
        stopSender()
        stopReceiver()
        scope.cancel()
    }

    companion object {
        fun resolveLocalWifiIpv4(): String? = runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        return addr.hostAddress
                    }
                }
            }
            null
        }.getOrNull()
    }
}
