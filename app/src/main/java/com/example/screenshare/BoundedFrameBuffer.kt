package com.example.screenshare

import java.util.ArrayDeque

/**
 * Thread-safe bounded queue for encoded video frames with keyframe-aware backpressure.
 * Preserves CODEC_CONFIG (SPS/PPS) and drops delta frames on overflow rather than causing
 * unbounded memory growth or decoder corruption.
 */
class BoundedFrameBuffer(
    private val maxFrames: Int = 12,
    private val maxBytes: Int = 6 * 1024 * 1024
) {
    private val lock = Any()
    private val queue = ArrayDeque<VideoFrameProtocol.DecodedVideoFrame>()
    private var queuedBytes = 0

    var latestCodecConfig: VideoFrameProtocol.DecodedVideoFrame? = null
        private set

    var droppedFrames: Int = 0
        private set

    var totalEnqueued: Long = 0L
        private set

    var totalDequeued: Long = 0L
        private set

    var awaitingKeyframe: Boolean = true
        private set

    data class BufferStats(
        val queuedFrames: Int,
        val queuedBytes: Int,
        val droppedFrames: Int,
        val totalEnqueued: Long,
        val totalDequeued: Long,
        val awaitingKeyframe: Boolean
    )

    fun enqueue(frame: VideoFrameProtocol.DecodedVideoFrame): Boolean {
        synchronized(lock) {
            totalEnqueued++

            if (frame.header.isCodecConfig) {
                latestCodecConfig = frame
                queue.addLast(frame)
                queuedBytes += frame.payload.size
                trimIfNeeded()
                return true
            }

            if (frame.header.isEndOfStream) {
                queue.addLast(frame)
                return true
            }

            // Do not feed delta frames until a clean keyframe arrives
            if (awaitingKeyframe && !frame.header.isKeyframe) {
                droppedFrames++
                return false
            }

            if (frame.header.isKeyframe) {
                awaitingKeyframe = false
            }

            // Enforce frame count and byte budget by dropping oldest delta frames first
            while (queue.size >= maxFrames || (queuedBytes + frame.payload.size) > maxBytes) {
                val dropped = dropOldestNonConfigLocked()
                if (!dropped) {
                    if (frame.header.isKeyframe) {
                        // Replace stale queued video frames so the fresh keyframe can be shown
                        val oldSize = queue.size
                        clearKeepConfigLocked()
                        droppedFrames += oldSize
                        break
                    } else {
                        droppedFrames++
                        awaitingKeyframe = true
                        return false
                    }
                }
            }

            queue.addLast(frame)
            queuedBytes += frame.payload.size
            return true
        }
    }

    fun dequeue(): VideoFrameProtocol.DecodedVideoFrame? {
        synchronized(lock) {
            val next = queue.pollFirst() ?: return null
            queuedBytes = (queuedBytes - next.payload.size).coerceAtLeast(0)
            totalDequeued++
            return next
        }
    }

    fun clear() {
        synchronized(lock) {
            queue.clear()
            queuedBytes = 0
            latestCodecConfig = null
            awaitingKeyframe = true
        }
    }

    fun stats(): BufferStats = synchronized(lock) {
        BufferStats(
            queuedFrames = queue.size,
            queuedBytes = queuedBytes,
            droppedFrames = droppedFrames,
            totalEnqueued = totalEnqueued,
            totalDequeued = totalDequeued,
            awaitingKeyframe = awaitingKeyframe
        )
    }

    private fun dropOldestNonConfigLocked(): Boolean {
        val iter = queue.iterator()
        while (iter.hasNext()) {
            val candidate = iter.next()
            if (!candidate.header.isCodecConfig) {
                iter.remove()
                queuedBytes = (queuedBytes - candidate.payload.size).coerceAtLeast(0)
                droppedFrames++
                if (candidate.header.isKeyframe) {
                    awaitingKeyframe = true
                }
                return true
            }
        }
        return false
    }

    private fun clearKeepConfigLocked() {
        val configs = queue.filter { it.header.isCodecConfig }
        queue.clear()
        queuedBytes = 0
        configs.forEach {
            queue.addLast(it)
            queuedBytes += it.payload.size
        }
    }

    private fun trimIfNeeded() {
        while (queue.size > maxFrames) {
            if (!dropOldestNonConfigLocked()) break
        }
    }
}
