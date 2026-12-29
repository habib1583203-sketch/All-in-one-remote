package com.example.core.diagnostics

import android.os.SystemClock
import androidx.compose.runtime.Immutable
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@Immutable
data class StartupMetricsSnapshot(
    val coldStartToComposeMs: Long?,
    val firstFrameRenderMs: Long?,
    val lastWarmResumeMs: Long?,
    val appCheckInitMs: Long?,
    val backgroundInitMs: Long?,
    val heapUsedMb: Long,
    val heapMaxMb: Long,
    val totalDeviceRamMb: Long,
    val isLowRamDevice: Boolean,
    val trimMemoryEvents: Int,
    val lastTrimMemoryLevel: Int?,
    val phaseTimings: Map<String, Long>,
    val startupErrors: List<String>,
) {
    fun toDisplaySummary(): String = buildString {
        appendLine("Cold start -> UI mount: ${coldStartToComposeMs?.let { "${it} ms" } ?: "Not measured yet"}")
        appendLine("First frame rendered: ${firstFrameRenderMs?.let { "${it} ms" } ?: "Not measured yet"}")
        appendLine("Last warm resume: ${lastWarmResumeMs?.let { "${it} ms" } ?: "None yet"}")
        appendLine("App Check init: ${appCheckInitMs?.let { "${it} ms" } ?: "Not measured yet"}")
        appendLine("Background init: ${backgroundInitMs?.let { "${it} ms" } ?: "Pending"}")
        appendLine("Heap memory: $heapUsedMb MB used / $heapMaxMb MB max")
        if (totalDeviceRamMb > 0L) {
            appendLine("Device RAM: $totalDeviceRamMb MB (Low-RAM flag: $isLowRamDevice)")
        }
        appendLine("Memory trim callbacks: $trimMemoryEvents${lastTrimMemoryLevel?.let { " (last level $it)" } ?: ""}")
        if (startupErrors.isEmpty()) {
            append("Startup errors: None")
        } else {
            append("Startup errors (${startupErrors.size}): ${startupErrors.last()}")
        }
    }
}

/**
 * Real, local-only, privacy-safe startup & memory telemetry tracker.
 * Collects zero PII and transmits zero external analytics.
 */
object StartupMetrics {
    private val processCreateElapsedMs = AtomicLong(-1L)
    private val coldStartToComposeMs = AtomicLong(-1L)
    private val firstFrameRenderMs = AtomicLong(-1L)
    private val lastWarmResumeMs = AtomicLong(-1L)
    private val appCheckInitMs = AtomicLong(-1L)
    private val backgroundInitMs = AtomicLong(-1L)
    private val totalDeviceRamMb = AtomicLong(0L)
    private val trimMemoryCount = AtomicInteger(0)
    private val lastTrimLevel = AtomicInteger(-1)
    @Volatile private var lowRamFlag: Boolean = false
    @Volatile private var warmResumeStartElapsedMs: Long = -1L

    private val phaseTimings = LinkedHashMap<String, Long>()
    private val startupErrors = CopyOnWriteArrayList<String>()

    fun nowElapsedMs(): Long = try {
        SystemClock.elapsedRealtime()
    } catch (_: Throwable) {
        System.currentTimeMillis()
    }

    fun markProcessCreateStart(elapsedMs: Long = nowElapsedMs()) {
        processCreateElapsedMs.compareAndSet(-1L, elapsedMs)
    }

    fun recordColdStartComposeMounted(elapsedMs: Long = nowElapsedMs()) {
        val start = processCreateElapsedMs.get()
        if (start >= 0L) {
            coldStartToComposeMs.compareAndSet(-1L, (elapsedMs - start).coerceAtLeast(0L))
        }
    }

    fun recordFirstFrameRendered(elapsedMs: Long = nowElapsedMs()) {
        val start = processCreateElapsedMs.get()
        if (start >= 0L) {
            firstFrameRenderMs.compareAndSet(-1L, (elapsedMs - start).coerceAtLeast(0L))
        }
    }

    fun markWarmResumeStart(elapsedMs: Long = nowElapsedMs()) {
        warmResumeStartElapsedMs = elapsedMs
    }

    fun recordWarmResumeComplete(elapsedMs: Long = nowElapsedMs()) {
        val start = warmResumeStartElapsedMs
        if (start >= 0L) {
            lastWarmResumeMs.set((elapsedMs - start).coerceAtLeast(0L))
            warmResumeStartElapsedMs = -1L
        }
    }

    fun recordAppCheckInit(durationMs: Long) {
        appCheckInitMs.set(durationMs.coerceAtLeast(0L))
        recordPhaseTiming("app_check_init", durationMs)
    }

    fun recordBackgroundInit(durationMs: Long) {
        backgroundInitMs.set(durationMs.coerceAtLeast(0L))
        recordPhaseTiming("background_init", durationMs)
    }

    fun recordDeviceMemory(totalRamMb: Long, isLowRamDevice: Boolean) {
        totalDeviceRamMb.set(totalRamMb.coerceAtLeast(0L))
        lowRamFlag = isLowRamDevice
    }

    fun recordTrimMemory(level: Int) {
        trimMemoryCount.incrementAndGet()
        lastTrimLevel.set(level)
    }

    fun recordPhaseTiming(label: String, durationMs: Long) {
        synchronized(phaseTimings) {
            phaseTimings[label] = durationMs.coerceAtLeast(0L)
        }
    }

    fun recordStartupError(label: String, message: String) {
        val safeMsg = "$label: ${message.take(180)}"
        if (startupErrors.size < 20) {
            startupErrors.add(safeMsg)
        }
    }

    fun snapshot(): StartupMetricsSnapshot {
        val rt = Runtime.getRuntime()
        val heapUsedMb = ((rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)) / (1024L * 1024L)
        val heapMaxMb = rt.maxMemory().coerceAtLeast(0L) / (1024L * 1024L)
        val timingsCopy = synchronized(phaseTimings) { LinkedHashMap(phaseTimings) }
        return StartupMetricsSnapshot(
            coldStartToComposeMs = coldStartToComposeMs.get().takeIf { it >= 0L },
            firstFrameRenderMs = firstFrameRenderMs.get().takeIf { it >= 0L },
            lastWarmResumeMs = lastWarmResumeMs.get().takeIf { it >= 0L },
            appCheckInitMs = appCheckInitMs.get().takeIf { it >= 0L },
            backgroundInitMs = backgroundInitMs.get().takeIf { it >= 0L },
            heapUsedMb = heapUsedMb,
            heapMaxMb = heapMaxMb,
            totalDeviceRamMb = totalDeviceRamMb.get(),
            isLowRamDevice = lowRamFlag,
            trimMemoryEvents = trimMemoryCount.get(),
            lastTrimMemoryLevel = lastTrimLevel.get().takeIf { it >= 0 },
            phaseTimings = timingsCopy,
            startupErrors = startupErrors.toList(),
        )
    }

    fun resetForTesting() {
        processCreateElapsedMs.set(-1L)
        coldStartToComposeMs.set(-1L)
        firstFrameRenderMs.set(-1L)
        lastWarmResumeMs.set(-1L)
        appCheckInitMs.set(-1L)
        backgroundInitMs.set(-1L)
        totalDeviceRamMb.set(0L)
        trimMemoryCount.set(0)
        lastTrimLevel.set(-1)
        lowRamFlag = false
        warmResumeStartElapsedMs = -1L
        synchronized(phaseTimings) { phaseTimings.clear() }
        startupErrors.clear()
    }
}
