package com.example.screenshare

import android.media.MediaCodec
import android.media.MediaFormat
import android.view.Surface
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Real Android MediaCodec (video/avc H.264) decoder rendering directly onto a SurfaceView Surface.
 * Buffers SPS/PPS codec config, waits for a clean keyframe before feeding delta frames,
 * handles dynamic resolution changes, and releases all codec resources safely.
 */
class H264VideoDecoder(
    private val onStats: (DecoderStats) -> Unit = {},
    private val onError: (String) -> Unit = {}
) {
    data class DecoderStats(
        val isConfigured: Boolean = false,
        val isPlaying: Boolean = false,
        val width: Int = 0,
        val height: Int = 0,
        val decodedFrames: Long = 0L,
        val renderedFrames: Long = 0L,
        val droppedFrames: Long = 0L,
        val lastFrameAtMs: Long = 0L
    )

    private val lock = Any()
    private val configured = AtomicBoolean(false)
    private var codec: MediaCodec? = null
    private var targetSurface: Surface? = null
    private var configuredWidth: Int = 0
    private var configuredHeight: Int = 0
    private var awaitingKeyframe: Boolean = true
    private var lastCodecConfig: ByteArray? = null

    private val decodedCount = AtomicLong(0L)
    private val renderedCount = AtomicLong(0L)
    private val droppedCount = AtomicLong(0L)
    @Volatile private var lastFrameMs = 0L

    fun attachSurface(surface: Surface?) {
        synchronized(lock) {
            if (targetSurface === surface) return
            targetSurface = surface
            if (surface == null) {
                releaseCodecLocked()
            } else if (lastCodecConfig != null && configuredWidth > 0 && configuredHeight > 0) {
                configureLocked(configuredWidth, configuredHeight, lastCodecConfig!!)
            }
        }
    }

    /**
     * Feeds a validated, decrypted AVSR v1 video frame into the MediaCodec H.264 decoder.
     */
    fun submitFrame(frame: VideoFrameProtocol.DecodedVideoFrame) {
        val header = frame.header
        if (header.isEndOfStream) {
            synchronized(lock) {
                awaitingKeyframe = true
                emitStatsLocked(isPlaying = false)
            }
            return
        }

        synchronized(lock) {
            if (header.isCodecConfig) {
                val dimsChanged = header.width > 0 && header.height > 0 &&
                    (header.width != configuredWidth || header.height != configuredHeight)
                lastCodecConfig = frame.payload.copyOf()
                if (header.width > 0 && header.height > 0) {
                    configuredWidth = header.width
                    configuredHeight = header.height
                }
                val surf = targetSurface
                if (surf != null && surf.isValid && (!configured.get() || dimsChanged)) {
                    configureLocked(
                        configuredWidth.coerceAtLeast(16),
                        configuredHeight.coerceAtLeast(16),
                        frame.payload
                    )
                }
                return
            }

            if (awaitingKeyframe && !header.isKeyframe) {
                droppedCount.incrementAndGet()
                emitStatsLocked(isPlaying = false)
                return
            }

            if (header.isKeyframe) {
                val surf = targetSurface
                if (!configured.get() && surf != null && surf.isValid) {
                    val w = if (header.width > 0) header.width else configuredWidth.coerceAtLeast(1280)
                    val h = if (header.height > 0) header.height else configuredHeight.coerceAtLeast(720)
                    configureLocked(w, h, lastCodecConfig ?: frame.payload)
                }
                awaitingKeyframe = false
            }

            val decoder = codec ?: run {
                droppedCount.incrementAndGet()
                emitStatsLocked(isPlaying = false)
                return
            }

            try {
                val inIdx = decoder.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val inBuf = decoder.getInputBuffer(inIdx)
                    if (inBuf != null && frame.payload.size <= inBuf.capacity()) {
                        inBuf.clear()
                        inBuf.put(frame.payload)
                        val codecFlags = if (header.isKeyframe) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                        decoder.queueInputBuffer(
                            inIdx,
                            0,
                            frame.payload.size,
                            header.presentationTimeUs.coerceAtLeast(0L),
                            codecFlags
                        )
                        decodedCount.incrementAndGet()
                    } else {
                        decoder.queueInputBuffer(inIdx, 0, 0, 0L, 0)
                        droppedCount.incrementAndGet()
                    }
                } else {
                    droppedCount.incrementAndGet()
                }
                drainDecoderOutputLocked(decoder)
            } catch (e: Exception) {
                onError("H.264 decoder error: ${e.localizedMessage ?: e.javaClass.simpleName}")
                releaseCodecLocked()
            }
        }
    }

    private fun configureLocked(width: Int, height: Int, csdBytes: ByteArray) {
        releaseCodecLocked()
        val surf = targetSurface ?: return
        if (!surf.isValid) return
        try {
            val w = (width / 2) * 2
            val h = (height / 2) * 2
            val format = MediaFormat.createVideoFormat(VideoFrameProtocol.MIME_TYPE_H264, w, h).apply {
                setByteBuffer("csd-0", ByteBuffer.wrap(csdBytes))
            }
            val decoder = MediaCodec.createDecoderByType(VideoFrameProtocol.MIME_TYPE_H264)
            decoder.configure(format, surf, null, 0)
            decoder.start()
            codec = decoder
            configuredWidth = w
            configuredHeight = h
            configured.set(true)
            awaitingKeyframe = true
            emitStatsLocked(isPlaying = false)
        } catch (e: Exception) {
            releaseCodecLocked()
            onError("Failed to initialize H.264 decoder: ${e.localizedMessage ?: e.javaClass.simpleName}")
        }
    }

    private fun drainDecoderOutputLocked(decoder: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        var iterations = 0
        while (iterations < 6) {
            iterations++
            val outIdx = decoder.dequeueOutputBuffer(info, 2_000L)
            if (outIdx >= 0) {
                val shouldRender = info.size > 0
                runCatching { decoder.releaseOutputBuffer(outIdx, shouldRender) }
                if (shouldRender) {
                    renderedCount.incrementAndGet()
                    lastFrameMs = System.currentTimeMillis()
                    emitStatsLocked(isPlaying = true)
                }
            } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val fmt = decoder.outputFormat
                if (fmt.containsKey(MediaFormat.KEY_WIDTH)) {
                    configuredWidth = fmt.getInteger(MediaFormat.KEY_WIDTH)
                }
                if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) {
                    configuredHeight = fmt.getInteger(MediaFormat.KEY_HEIGHT)
                }
            } else {
                break
            }
        }
    }

    private fun emitStatsLocked(isPlaying: Boolean) {
        onStats(
            DecoderStats(
                isConfigured = configured.get(),
                isPlaying = isPlaying,
                width = configuredWidth,
                height = configuredHeight,
                decodedFrames = decodedCount.get(),
                renderedFrames = renderedCount.get(),
                droppedFrames = droppedCount.get(),
                lastFrameAtMs = lastFrameMs
            )
        )
    }

    private fun releaseCodecLocked() {
        configured.set(false)
        awaitingKeyframe = true
        val dec = codec; codec = null
        runCatching { dec?.stop() }
        runCatching { dec?.release() }
    }

    fun release() {
        synchronized(lock) {
            releaseCodecLocked()
            targetSurface = null
            lastCodecConfig = null
            decodedCount.set(0L)
            renderedCount.set(0L)
            droppedCount.set(0L)
            lastFrameMs = 0L
            emitStatsLocked(isPlaying = false)
        }
    }
}
