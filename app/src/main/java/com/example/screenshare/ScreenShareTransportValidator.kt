package com.example.screenshare

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import androidx.core.content.ContextCompat
import com.example.companion.CompanionScreenShareService
import java.net.URI

/**
 * Helper validating receiver endpoints (Windows Receiver WSS & Browser HTTPS/WSS)
 * and safely bridging Android MediaProjection consent results into the foreground service
 * and ScreenShareSessionCoordinator.
 */
object ScreenShareTransportValidator {

    fun isSecureBrowserReceiverUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        return (scheme == "https" || scheme == "wss") && !uri.host.isNullOrBlank()
    }

    fun isValidReceiverHostPort(endpoint: String): Boolean {
        val trimmed = endpoint.trim()
        if (!trimmed.contains(":") || trimmed.contains("..")) return false
        val port = trimmed.substringAfterLast(":").toIntOrNull() ?: return false
        val host = trimmed.substringBeforeLast(":")
        return host.isNotBlank() && port in 1..65535
    }

    fun startForegroundIndicator(context: Context) {
        runCatching {
            val intent = Intent(context, CompanionScreenShareService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }
    }

    fun stopForegroundIndicator(context: Context) {
        runCatching {
            context.stopService(Intent(context, CompanionScreenShareService::class.java))
        }
    }

    fun obtainMediaProjectionSafely(
        context: Context,
        resultCode: Int,
        resultData: Intent?
    ): MediaProjection? {
        if (resultData == null) return null
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            ?: return null
        return runCatching { manager.getMediaProjection(resultCode, resultData) }.getOrNull()
    }
}
