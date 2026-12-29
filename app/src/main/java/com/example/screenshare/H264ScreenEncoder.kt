package com.example.screenshare

import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Bundle
import android.view.Surface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Real Android MediaProjection -> Surface -> MediaCodec (video/avc H.264) screen encoder.
 * Emits Annex-B codec config (SPS/PPS), keyframes, delta frames, and EOS.
 * Never produces fake/simulated frames when MediaCodec or MediaProjection is unavailable.
 */
class H264ScreenEncoder(
    private val onEncodedUnit: (
        data: ByteArray,
        presentationTimeUs: Long,
        width: Int,
        height: Int,
        isKeyframe: Boolean,
        isCodecConfig: Boolean,
        isEndOfStream: Boolean
    ) -> Unit,
    private val onError: (String) -> Unit
) {
    private val running = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var drainJob: Job? = null

    private var codec: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var virtualDisplay: VirtualDisplay? = null

    private var activeWidth: Int = 0
    private var activeHeight: Int = 0
    private val encodedFrameCount = AtomicLong(0L)
    private val encodedBytesCount = AtomicLong(0L)
    private var cachedCodecConfig: ByteArray? = null

    @Volatile
    var codecDisplayName: String = VideoFrameProtocol.MIME_TYPE_H264
        private set

    fun isEncoding(): Boolean = running.get()
    fun totalEncodedFrames(): Long = encodedFrameCount.get()
    fun totalEncodedBytes(): Long = encodedBytesCount.get()

    /**
     * Initializes MediaCodec H.264 Surface encoder and attaches a MediaProjection VirtualDisplay.
     * Returns Result.failure with an honest reason if hardware/software encoding cannot start.
     */
    fun start(
        mediaProjection: MediaProjection,
        profile: StreamProfile
    ): Result<String> {
        if (running.get()) {
            return Result.success(codecDisplayName)
        }
        // Round dimensions down to even numbers required by H.264 YUV420 encoders
        val width = (profile.width / 2) * 2
        val height = (profile.height / 2) * 2
        if (width < 16 || height < 16 || width > VideoFrameProtocol.MAX_DIMENSION || height > VideoFrameProtocol.MAX_DIMENSION) {
            return Result.failure(IllegalArgumentException("Unsupported encoding dimensions: ${width}x${height}"))
        }
        activeWidth = width
        activeHeight = height
        encodedFrameCount.set(0L)
        encodedBytesCount.set(0L)
        cachedCodecConfig = null

        return try {
            val format = MediaFormat.createVideoFormat(VideoFrameProtocol.MIME_TYPE_H264, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, (profile.targetBitrateKbps * 1000).coerceAtLeast(300_000))
                setInteger(MediaFormat.KEY_FRAME_RATE, profile.fps.coerceIn(5, 60))
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
                }
                setInteger(MediaFormat.KEY_PRIORITY, 0) // real-time
            }

            val encoder = MediaCodec.createEncoderByType(VideoFrameProtocol.MIME_TYPE_H264)
            codecDisplayName = encoder.name
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = encoder.createInputSurface()
            encoder.start()

            val display = mediaProjection.createVirtualDisplay(
                "AllInOneRemoteScreenShare",
                width,
                height,
                profile.dpi.coerceIn(120, 480),
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                surface,
                null,
                null
            ) ?: throw IllegalStateException("Android VirtualDisplay returned null.")

            codec = encoder
            inputSurface = surface
            virtualDisplay = display
            running.set(true)

            drainJob = scope.launch { drainLoop(encoder) }
            Result.success(codecDisplayName)
        } catch (e: Exception) {
            stopAndRelease(emitEos = false)
            Result.failure(e)
        }
    }

    fun requestKeyFrame() {
        val enc = codec ?: return
        if (!running.get()) return
        runCatching {
            val params = Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) }
            enc.setParameters(params)
        }
    }

    fun updateBitrateKbps(bitrateKbps: Int) {
        val enc = codec ?: return
        if (!running.get()) return
        runCatching {
            val params = Bundle().apply {
                putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, (bitrateKbps * 1000).coerceAtLeast(300_000))
            }
            enc.setParameters(params)
        }
    }

    private fun drainLoop(encoder: MediaCodec) {
        val bufferInfo = MediaCodec.BufferInfo()
        try {
            while (running.get() && scope.isActive) {
                val outIndex = encoder.dequeueOutputBuffer(bufferInfo, 25_000L)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = encoder.outputFormat
                        val csd0 = outFormat.getByteBuffer("csd-0")?.let { bb ->
                            val dup = bb.duplicate()
                            ByteArray(dup.remaining()).also { dup.get(it) }
                        }
                        val csd1 = outFormat.getByteBuffer("csd-1")?.let { bb ->
                            val dup = bb.duplicate()
                            ByteArray(dup.remaining()).also { dup.get(it) }
                        }
                        if (csd0 != null && csd0.isNotEmpty()) {
                            val combined = VideoFrameProtocol.combineCsdBuffers(csd0, csd1)
                            cachedCodecConfig = combined
                            encodedBytesCount.addAndGet(combined.size.toLong())
                            onEncodedUnit(
                                combined,
                                0L,
                                activeWidth,
                                activeHeight,
                                false,
                                true,
                                false
                            )
                        }
                    }
                    outIndex >= 0 -> {
                        try {
                            val outBuf = encoder.getOutputBuffer(outIndex)
                            if (outBuf != null && bufferInfo.size > 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val bytes = ByteArray(bufferInfo.size)
                                outBuf.get(bytes)

                                val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                                val isKey = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                                val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                                if (isConfig) {
                                    cachedCodecConfig = bytes
                                } else {
                                    encodedFrameCount.incrementAndGet()
                                }
                                encodedBytesCount.addAndGet(bytes.size.toLong())

                                // Re-send codec config immediately ahead of keyframes if needed by late joiners
                                if (isKey && cachedCodecConfig != null && !isConfig) {
                                    onEncodedUnit(
                                        cachedCodecConfig!!,
                                        bufferInfo.presentationTimeUs.coerceAtLeast(0L),
                                        activeWidth,
                                        activeHeight,
                                        false,
                                        true,
                                        false
                                    )
                                }

                                onEncodedUnit(
                                    bytes,
                                    bufferInfo.presentationTimeUs.coerceAtLeast(0L),
                                    activeWidth,
                                    activeHeight,
                                    isKey,
                                    isConfig,
                                    isEos
                                )
                            }
                        } finally {
                            runCatching { encoder.releaseOutputBuffer(outIndex, false) }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            if (running.get()) {
                onError("H.264 encoder stopped: ${e.localizedMessage ?: e.javaClass.simpleName}")
            }
        }
    }

    /**
     * Stops encoding and releases VirtualDisplay, Surface, and MediaCodec deterministically.
     * Safe to call multiple times from any thread.
     */
    fun stopAndRelease(emitEos: Boolean = true) {
        val wasRunning = running.getAndSet(false)
        if (wasRunning && emitEos) {
            runCatching {
                onEncodedUnit(ByteArray(0), 0L, activeWidth, activeHeight, false, false, true)
            }
        }
        drainJob?.cancel()
        drainJob = null

        val disp = virtualDisplay; virtualDisplay = null
        val surf = inputSurface; inputSurface = null
        val enc = codec; codec = null

        runCatching { disp?.release() }
        runCatching { enc?.stop() }
        runCatching { enc?.release() }
        runCatching { surf?.release() }
    }

    fun shutdown() {
        stopAndRelease(emitEos = false)
        scope.cancel()
    }
}
