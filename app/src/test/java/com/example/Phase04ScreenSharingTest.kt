package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.companion.CompanionSessionManager
import com.example.data.local.DeviceEntity
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities
import com.example.data.model.ProtocolType
import com.example.discovery.DiscoveryConnectionState
import com.example.discovery.DiscoveryConnectionType
import com.example.discovery.UnifiedDiscoveredDevice
import com.example.discovery.UniversalDeviceCategory
import com.example.screenshare.AdaptiveStreamPolicy
import com.example.screenshare.ConnectionQuality
import com.example.screenshare.MediaProjectionResourceManager
import com.example.screenshare.ReceiverCompatibility
import com.example.screenshare.ReceiverPlatform
import com.example.screenshare.ScreenShareLifecycleState
import com.example.screenshare.ScreenShareResourceHooks
import com.example.screenshare.ScreenShareRole
import com.example.screenshare.ScreenShareSessionCoordinator
import com.example.screenshare.ScreenShareTransportValidator
import com.example.ui.screens.ActiveScreenShareBanner
import com.example.ui.screens.ScreenShareScreen
import com.example.ui.theme.AllInOneRemoteTheme
import com.example.ui.theme.AppThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.Closeable

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class Phase04ScreenSharingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val hwWifi = HardwareCapabilities(
        hasWifi = true,
        isOnline = true,
        hasBluetooth = true,
        isBluetoothEnabled = true,
        sdkInt = 36
    )

    private val hwNoWifi = hwWifi.copy(hasWifi = false)

    private val windowsPc = DeviceEntity(
        id = "dev_win_pc",
        homeId = "h1",
        roomId = "r1",
        profileId = "win_pc",
        name = "Studio Windows PC",
        brand = "Windows",
        model = "Receiver v1",
        category = "OTHER",
        protocol = ProtocolType.WINDOWS_RECEIVER.name,
        address = "192.168.1.50:8443",
        compatStatus = CompatibilityStatus.TESTED_SUPPORTED.name,
        testingStatus = "UNIT_TESTED",
        supportedCommandsCsv = "PLAY_PAUSE,STATUS_READ,DISCONNECT",
        isOnline = true,
        isPaired = true
    )

    private val androidPeer = UnifiedDiscoveredDevice(
        id = "peer_android_1",
        dedupeKey = "ip:192.168.1.60",
        name = "Pixel Tablet Companion",
        category = UniversalDeviceCategory.MOBILE,
        connectionType = DiscoveryConnectionType.WIFI,
        ipAddress = "192.168.1.60",
        connectionState = DiscoveryConnectionState.AVAILABLE,
        lastSeenMs = 1_000L
    )

    @Test
    fun `pairing authentication and unauthorized receiver rejection enforce security`() {
        val coord = ScreenShareSessionCoordinator()
        coord.refreshReceivers(
            devices = listOf(windowsPc),
            discovered = listOf(androidPeer),
            webDashboardUrl = "http://192.168.1.10:8787", // insecure HTTP should be rejected!
            hardware = hwWifi
        )

        val receivers = coord.snapshot.value.receivers
        assertEquals(3, receivers.size)
        val web = receivers.first { it.platform == ReceiverPlatform.BROWSER_DASHBOARD }
        assertFalse(web.isEncryptedTransport)
        assertEquals(ReceiverCompatibility.LIMITED_REQUIRES_TLS_ENDPOINT, web.compatibility)

        // Reject insecure HTTP browser receiver pairing
        val webPin = coord.snapshot.value.pairingPin
        assertFalse(coord.authorizeReceiverPairing(webPin, web.id))
        assertFalse(coord.snapshot.value.isPairedAndAuthorized)

        // Reject wrong PIN
        assertFalse(coord.authorizeReceiverPairing("000000", windowsPc.id))
        assertFalse(coord.snapshot.value.isPairedAndAuthorized)

        // Approve valid PIN for compatible Android receiver
        val validPin = coord.rotatePairingPin()
        assertTrue(coord.authorizeReceiverPairing(validPin, "disc_${androidPeer.id}"))
        assertTrue(coord.snapshot.value.isPairedAndAuthorized)
        assertEquals(ScreenShareLifecycleState.AWAITING_CONSENT, coord.snapshot.value.state)
        assertFalse(coord.snapshot.value.consentGranted)

        // Reject unauthorized join envelope with bad HMAC
        val (joinOk, reason) = coord.validateIncomingReceiverJoin(
            sessionId = "fake_session",
            messageId = "msg_1",
            rawPayloadJson = """{"commandId":"1","action":"START","status":"SUBMITTED"}""",
            signatureBase64 = "bad_sig"
        )
        assertFalse(joinOk)
        assertTrue(reason.isNotBlank())
    }

    @Test
    fun `session lifecycle handles consent granted denied revoked and resource cleanup`() {
        val releasedEvents = mutableListOf<String>()
        var socketClosed = false
        val resources = MediaProjectionResourceManager(
            hooks = ScreenShareResourceHooks(
                onReleaseEncoder = { releasedEvents.add("encoder") },
                onReleaseVirtualDisplay = { releasedEvents.add("virtual_display") },
                onReleaseSurface = { releasedEvents.add("surface") },
                onCloseTransportSocket = { releasedEvents.add("socket") },
                onStopMediaProjection = { releasedEvents.add("media_projection") },
                onStopForegroundService = { releasedEvents.add("foreground_service") }
            )
        )
        resources.attachTransportCloseable(Closeable { socketClosed = true })

        val coord = ScreenShareSessionCoordinator(
            companionSessionManager = CompanionSessionManager(),
            resourceManager = resources
        )
        coord.refreshReceivers(listOf(windowsPc), emptyList(), "", hwWifi)
        assertTrue(coord.requiresUserConsent)

        // Cannot prepare consent without pairing first
        assertFalse(coord.prepareForUserConsent())

        // Pair -> Denied
        val pin1 = coord.rotatePairingPin()
        assertTrue(coord.authorizeReceiverPairing(pin1, windowsPc.id))
        assertTrue(coord.prepareForUserConsent())
        coord.onConsentDenied()
        assertEquals(ScreenShareLifecycleState.DENIED, coord.snapshot.value.state)
        assertFalse(coord.isCaptureActive())

        // Pair -> Granted -> Active
        val pin2 = coord.rotatePairingPin()
        assertTrue(coord.authorizeReceiverPairing(pin2, windowsPc.id))
        assertTrue(coord.prepareForUserConsent())
        coord.onConsentGranted(hasWifi = true, isLowRamDevice = false)
        assertEquals(ScreenShareLifecycleState.ACTIVE, coord.snapshot.value.state)
        assertTrue(coord.isCaptureActive())

        // Permission revoked triggers immediate stop and full idempotent resource cleanup
        coord.onPermissionRevoked()
        assertEquals(ScreenShareLifecycleState.REVOKED, coord.snapshot.value.state)
        assertFalse(coord.isCaptureActive())
        assertTrue(socketClosed)
        assertFalse(resources.hasActiveResources())
        assertTrue(
            releasedEvents.containsAll(
                listOf("encoder", "virtual_display", "surface", "socket", "media_projection", "foreground_service")
            )
        )

        // Calling releaseAll again is idempotent
        assertTrue(resources.releaseAll().isEmpty())
    }

    @Test
    fun `receiver disconnect and network interruption recovery adapt stream quality safely`() {
        val coord = ScreenShareSessionCoordinator()
        coord.refreshReceivers(listOf(windowsPc), emptyList(), "", hwWifi)
        val pin = coord.rotatePairingPin()
        coord.authorizeReceiverPairing(pin, windowsPc.id)
        coord.onConsentGranted(hasWifi = true)

        // Weak telemetry steps down quality from Balanced (720p) -> Power Saver (480p)
        coord.updateTelemetry(
            fpsActual = 12,
            latencyMs = 310L,
            droppedFrames = 20,
            totalFrames = 80,
            bitrateKbps = 700,
            hasWifi = true
        )
        assertEquals(ConnectionQuality.POOR, coord.snapshot.value.telemetry.quality)
        assertEquals(AdaptiveStreamPolicy.POWER_SAVER.id, coord.snapshot.value.activeProfile.id)

        // Network interruption enters RECONNECTING, recovery resumes cleanly
        coord.onNetworkInterrupted("Wi-Fi dropped briefly.")
        assertEquals(ScreenShareLifecycleState.RECONNECTING, coord.snapshot.value.state)
        assertTrue(coord.snapshot.value.canAttemptReconnect)

        coord.onNetworkRecovered(hasWifi = true)
        assertEquals(ScreenShareLifecycleState.ACTIVE, coord.snapshot.value.state)

        // Receiver disconnect releases resources and requires fresh consent
        coord.onReceiverDisconnected("Windows Receiver closed.")
        assertEquals(ScreenShareLifecycleState.DISCONNECTED, coord.snapshot.value.state)
        assertFalse(coord.snapshot.value.consentGranted)

        // Exhausting reconnect limit stops cleanly
        val pin2 = coord.rotatePairingPin()
        coord.authorizeReceiverPairing(pin2, windowsPc.id)
        coord.onConsentGranted(hasWifi = true)
        repeat(4) { coord.onNetworkInterrupted("Persistent LAN outage.") }
        assertEquals(ScreenShareLifecycleState.ERROR, coord.snapshot.value.state)
        assertFalse(coord.isCaptureActive())
    }

    @Test
    fun `transport validator rejects insecure browser URLs and redacts secrets from logs`() {
        assertTrue(ScreenShareTransportValidator.isSecureBrowserReceiverUrl("https://192.168.1.50:8444"))
        assertTrue(ScreenShareTransportValidator.isSecureBrowserReceiverUrl("wss://192.168.1.50:8443/v1/session"))
        assertFalse(ScreenShareTransportValidator.isSecureBrowserReceiverUrl("http://192.168.1.50:8787"))
        assertFalse(ScreenShareTransportValidator.isSecureBrowserReceiverUrl("ws://192.168.1.50:8443"))
        assertTrue(ScreenShareTransportValidator.isValidReceiverHostPort("192.168.1.50:8443"))
        assertFalse(ScreenShareTransportValidator.isValidReceiverHostPort("bad_endpoint"))

        val redacted = ScreenShareSessionCoordinator.sanitizeLog("Bearer abcdefg token=supersecret pin=123456")
        assertFalse(redacted.contains("abcdefg"))
        assertFalse(redacted.contains("supersecret"))
        assertFalse(redacted.contains("123456"))
    }

    @Test
    fun `adaptive policy prefers low CPU power saver on non-Wi-Fi and low-RAM devices`() {
        assertEquals(
            AdaptiveStreamPolicy.POWER_SAVER,
            AdaptiveStreamPolicy.selectInitialProfile(hasWifi = false)
        )
        assertEquals(
            AdaptiveStreamPolicy.POWER_SAVER,
            AdaptiveStreamPolicy.selectInitialProfile(hasWifi = true, isLowRamDevice = true)
        )
        assertEquals(
            AdaptiveStreamPolicy.BALANCED_WIFI,
            AdaptiveStreamPolicy.selectInitialProfile(hasWifi = true, isLowRamDevice = false)
        )
    }

    @Test
    fun `screen share UI shows compatible receivers disclosures and global stop control`() {
        val coord = ScreenShareSessionCoordinator()
        coord.refreshReceivers(
            devices = listOf(windowsPc),
            discovered = listOf(androidPeer),
            webDashboardUrl = "https://192.168.1.10:8444",
            hardware = hwNoWifi
        )

        val uiSnapshot = coord.snapshot.value
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                ScreenShareScreen(
                    snapshot = uiSnapshot,
                    hasWifi = false,
                    onBack = {},
                    onRefreshReceivers = {},
                    onSelectRole = { coord.selectRole(it) },
                    onSelectReceiver = { coord.selectReceiver(it) },
                    onRotatePin = { coord.rotatePairingPin() },
                    onAuthorizePairing = { coord.authorizeReceiverPairing(it) },
                    onPrepareConsent = { coord.prepareForUserConsent() },
                    onConsentGranted = { _, _ -> },
                    onConsentDenied = {},
                    onStopSharing = { coord.stopSharing() },
                    onNotifyUser = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("screen_share_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("screen_share_start_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("screen_share_screen")
            .performScrollToNode(hasTestTag("screen_share_receivers_card"))
        composeRule.onNodeWithTag("receiver_item_${windowsPc.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("screen_share_screen")
            .performScrollToNode(hasTestTag("screen_share_privacy_card"))
        composeRule.onNodeWithTag("screen_share_privacy_card").assertIsDisplayed()
    }

    @Test
    fun `active screen share banner displays visible indicator and stop button`() {
        val coord = ScreenShareSessionCoordinator()
        coord.refreshReceivers(listOf(windowsPc), emptyList(), "", hwWifi)
        val pin = coord.rotatePairingPin()
        coord.authorizeReceiverPairing(pin, windowsPc.id)
        coord.onConsentGranted(hasWifi = true)

        val activeSnapshot = coord.snapshot.value
        var stopped = false
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.LIGHT) {
                ActiveScreenShareBanner(
                    state = activeSnapshot,
                    onStopSharing = { stopped = true },
                    onOpenDetails = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("active_screen_share_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Screen Sharing Active").assertIsDisplayed()
        composeRule.onNodeWithTag("global_stop_sharing_button").assertIsEnabled().performClick()
        assertTrue(stopped)
    }
}
