package com.example.screenshare

import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.view.Surface
import java.io.Closeable

/**
 * Injectable cleanup hooks so both production runtime and JVM unit tests can verify
 * that encoders, surfaces, virtual displays, sockets, MediaProjection callbacks, and
 * foreground services are released promptly without leaks.
 */
data class ScreenShareResourceHooks(
    val onReleaseEncoder: () -> Unit = {},
    val onReleaseSurface: () -> Unit = {},
    val onReleaseVirtualDisplay: () -> Unit = {},
    val onCloseTransportSocket: () -> Unit = {},
    val onStopMediaProjection: () -> Unit = {},
    val onStopForegroundService: () -> Unit = {}
)

/**
 * Owns and safely releases all Android MediaProjection / streaming resources.
 * Release is idempotent and guaranteed to run in deterministic order so sockets and
 * encoders never keep capturing after stop, revoke, error, or disconnect.
 */
class MediaProjectionResourceManager(
    private var hooks: ScreenShareResourceHooks = ScreenShareResourceHooks()
) {
    private val lock = Any()
    private var encoderActive = false
    private var surfaceActive = false
    private var virtualDisplayActive = false
    private var socketActive = false
    private var projectionActive = false
    private var foregroundServiceActive = false

    private var nativeProjection: MediaProjection? = null
    private var nativeCallback: MediaProjection.Callback? = null
    private var nativeDisplay: VirtualDisplay? = null
    private var nativeImageReader: ImageReader? = null
    private var nativeSurface: Surface? = null
    private var closeableSocket: Closeable? = null

    @Volatile
    var totalReleaseCycles: Int = 0
        private set

    @Volatile
    var lastReleasedLabels: List<String> = emptyList()
        private set

    fun updateHooks(newHooks: ScreenShareResourceHooks) {
        synchronized(lock) {
            hooks = newHooks
        }
    }

    fun markSessionResourcesAcquired(
        encoder: Boolean = false,
        surface: Boolean = false,
        virtualDisplay: Boolean = false,
        socket: Boolean = false,
        projection: Boolean = false,
        foregroundService: Boolean = false
    ) {
        synchronized(lock) {
            encoderActive = encoderActive || encoder
            surfaceActive = surfaceActive || surface
            virtualDisplayActive = virtualDisplayActive || virtualDisplay
            socketActive = socketActive || socket
            projectionActive = projectionActive || projection
            foregroundServiceActive = foregroundServiceActive || foregroundService
        }
    }

    fun attachNativeProjection(
        projection: MediaProjection,
        onSystemRevoked: () -> Unit
    ) {
        synchronized(lock) {
            nativeProjection = projection
            projectionActive = true
            val cb = object : MediaProjection.Callback() {
                override fun onStop() {
                    releaseAll()
                    onSystemRevoked()
                }
            }
            nativeCallback = cb
            runCatching { projection.registerCallback(cb, null) }
        }
    }

    fun attachNativeCaptureTargets(
        display: VirtualDisplay?,
        imageReader: ImageReader?,
        surface: Surface?
    ) {
        synchronized(lock) {
            nativeDisplay = display
            nativeImageReader = imageReader
            nativeSurface = surface
            if (display != null) virtualDisplayActive = true
            if (surface != null || imageReader != null) surfaceActive = true
        }
    }

    fun attachTransportCloseable(closeable: Closeable?) {
        synchronized(lock) {
            closeableSocket = closeable
            if (closeable != null) socketActive = true
        }
    }

    fun hasActiveResources(): Boolean = synchronized(lock) {
        encoderActive || surfaceActive || virtualDisplayActive ||
            socketActive || projectionActive || foregroundServiceActive
    }

    /**
     * Releases all acquired encoders, surfaces, virtual displays, sockets, MediaProjection,
     * and foreground service notifications safely and idempotently.
     */
    fun releaseAll(): List<String> {
        val released = mutableListOf<String>()
        val h: ScreenShareResourceHooks
        val proj: MediaProjection?
        val cb: MediaProjection.Callback?
        val disp: VirtualDisplay?
        val reader: ImageReader?
        val surf: Surface?
        val sock: Closeable?
        val relEncoder: Boolean
        val relSurface: Boolean
        val relDisplay: Boolean
        val relSocket: Boolean
        val relProj: Boolean
        val relService: Boolean

        synchronized(lock) {
            h = hooks
            proj = nativeProjection; nativeProjection = null
            cb = nativeCallback; nativeCallback = null
            disp = nativeDisplay; nativeDisplay = null
            reader = nativeImageReader; nativeImageReader = null
            surf = nativeSurface; nativeSurface = null
            sock = closeableSocket; closeableSocket = null

            relEncoder = encoderActive; encoderActive = false
            relSurface = surfaceActive; surfaceActive = false
            relDisplay = virtualDisplayActive; virtualDisplayActive = false
            relSocket = socketActive; socketActive = false
            relProj = projectionActive; projectionActive = false
            relService = foregroundServiceActive; foregroundServiceActive = false
        }

        if (relEncoder) {
            runCatching { h.onReleaseEncoder() }
            released.add("encoder")
        }
        if (relDisplay) {
            runCatching { disp?.release() }
            runCatching { h.onReleaseVirtualDisplay() }
            released.add("virtual_display")
        }
        if (relSurface) {
            runCatching { surf?.release() }
            runCatching { reader?.close() }
            runCatching { h.onReleaseSurface() }
            released.add("surface")
        }
        if (relSocket) {
            runCatching { sock?.close() }
            runCatching { h.onCloseTransportSocket() }
            released.add("socket")
        }
        if (relProj) {
            if (proj != null && cb != null) {
                runCatching { proj.unregisterCallback(cb) }
            }
            runCatching { proj?.stop() }
            runCatching { h.onStopMediaProjection() }
            released.add("media_projection")
        }
        if (relService) {
            runCatching { h.onStopForegroundService() }
            released.add("foreground_service")
        }

        if (released.isNotEmpty()) {
            totalReleaseCycles++
            lastReleasedLabels = released.toList()
        }
        return released
    }
}
