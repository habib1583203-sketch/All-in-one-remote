package com.example.screenshare

/**
 * Deterministic adaptive streaming policy that favors Wi-Fi/LAN transports and scales
 * resolution, FPS, and bitrate down on weak networks, high latency, or low-RAM hardware
 * to preserve CPU, battery, and visual stability.
 */
object AdaptiveStreamPolicy {

    val POWER_SAVER = StreamProfile(
        id = "power_saver",
        label = "Power Saver (480p)",
        width = 854,
        height = 480,
        fps = 15,
        targetBitrateKbps = 900,
        dpi = 160
    )

    val BALANCED_WIFI = StreamProfile(
        id = "balanced_wifi",
        label = "Balanced Wi-Fi (720p)",
        width = 1280,
        height = 720,
        fps = 24,
        targetBitrateKbps = 2_200,
        dpi = 220
    )

    val HIGH_LAN = StreamProfile(
        id = "high_lan",
        label = "High LAN (1080p)",
        width = 1920,
        height = 1080,
        fps = 30,
        targetBitrateKbps = 4_000,
        dpi = 280
    )

    val tiers: List<StreamProfile> = listOf(POWER_SAVER, BALANCED_WIFI, HIGH_LAN)

    fun selectInitialProfile(
        hasWifi: Boolean,
        isLowRamDevice: Boolean = false,
        isLowBandwidthMode: Boolean = false
    ): StreamProfile = when {
        !hasWifi || isLowRamDevice || isLowBandwidthMode -> POWER_SAVER
        else -> BALANCED_WIFI
    }

    fun evaluateQuality(
        latencyMs: Long,
        droppedFrames: Int,
        totalFrames: Int,
        isConnected: Boolean
    ): ConnectionQuality {
        if (!isConnected) return ConnectionQuality.OFFLINE
        val dropRatio = if (totalFrames > 0) droppedFrames.toDouble() / totalFrames.toDouble() else 0.0
        return when {
            latencyMs in 0..45 && dropRatio < 0.02 -> ConnectionQuality.EXCELLENT
            latencyMs in 0..100 && dropRatio < 0.06 -> ConnectionQuality.GOOD
            latencyMs in 0..220 && dropRatio < 0.15 -> ConnectionQuality.FAIR
            else -> ConnectionQuality.POOR
        }
    }

    fun adaptProfile(
        current: StreamProfile,
        telemetry: StreamTelemetry,
        hasWifi: Boolean,
        isLowRamDevice: Boolean = false
    ): StreamProfile {
        if (!hasWifi || isLowRamDevice) return POWER_SAVER
        val idx = tiers.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
        return when (telemetry.quality) {
            ConnectionQuality.POOR, ConnectionQuality.OFFLINE -> tiers[(idx - 1).coerceAtLeast(0)]
            ConnectionQuality.FAIR -> if (idx > 1) tiers[1] else current
            ConnectionQuality.EXCELLENT -> {
                val dropRatio = if (telemetry.totalFrames > 0) {
                    telemetry.droppedFrames.toDouble() / telemetry.totalFrames.toDouble()
                } else 0.0
                if (telemetry.latencyMs <= 30 && dropRatio < 0.01 && idx < tiers.lastIndex) {
                    tiers[idx + 1]
                } else current
            }
            ConnectionQuality.GOOD -> current
        }
    }

    fun transportRecommendation(hasWifi: Boolean): String = if (hasWifi) {
        "Wi-Fi / LAN active (recommended for encrypted low-latency screen sharing)."
    } else {
        "Wi-Fi / LAN unavailable — cellular/weak links may increase latency, data use, and battery drain."
    }
}
