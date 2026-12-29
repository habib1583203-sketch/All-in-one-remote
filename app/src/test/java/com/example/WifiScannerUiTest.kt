package com.example

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.data.model.PeerRole
import com.example.data.model.WifiDeviceStatus
import com.example.data.model.WifiDeviceType
import com.example.data.model.WifiLiveDevice
import com.example.data.model.WifiNetworkSnapshot
import com.example.data.model.WifiScanFilter
import com.example.data.model.WifiScanSort
import com.example.data.model.WifiScanState
import com.example.ui.screens.DevicesScreen
import com.example.ui.theme.AllInOneRemoteTheme
import com.example.ui.theme.AppThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WifiScannerUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val connectedNetwork = WifiNetworkSnapshot(
        isConnectedToWifi = true,
        ssid = "Studio-5G",
        ssidStatusNote = "Verified connected Wi-Fi SSID",
        gatewayIp = "192.168.1.1",
        localIp = "192.168.1.24",
        subnetCidr = "192.168.1.0/24",
        signalDbm = -54,
        signalBars = 4,
        signalLabel = "-54 dBm • Excellent",
        frequencyMhz = 5180,
        linkSpeedMbps = 866,
        hasLocationPermission = true,
        isLocationEnabled = true,
        hasNearbyWifiPermission = true,
        limitations = listOf(
            "Android 11+ (API 30+) blocks reading neighbor ARP/MAC tables for privacy."
        )
    )

    private val sampleHosts = listOf(
        WifiLiveDevice(
            id = "wifi_192_168_1_50",
            displayName = "Windows Studio Receiver",
            hostName = "studio-pc.local",
            ipAddress = "192.168.1.50",
            macAddress = null,
            macStatusNote = "Unavailable (Android 11+ OS privacy restriction)",
            manufacturer = "Microsoft / Windows Host",
            deviceType = WifiDeviceType.WINDOWS_RECEIVER,
            status = WifiDeviceStatus.ONLINE,
            firstSeenMs = 1_700_000_000_000L,
            lastSeenMs = 1_700_000_060_000L,
            latencyMs = 7L,
            detectedServices = listOf("WSS Windows Receiver (:8443)"),
            openPorts = listOf(8443),
            ecosystemRole = PeerRole.WINDOWS_RECEIVER,
            suggestedEndpoint = "192.168.1.50:8443",
            discoverySources = listOf("mDNS", "LAN Reachable"),
            detectionLimitations = listOf("MAC address hidden by Android 11+ OS restrictions.")
        ),
        WifiLiveDevice(
            id = "wifi_192_168_1_55",
            displayName = "Remote Web Portal",
            ipAddress = "192.168.1.55",
            manufacturer = "Unknown (Vendor Hidden)",
            deviceType = WifiDeviceType.WEB_DASHBOARD,
            status = WifiDeviceStatus.OFFLINE,
            firstSeenMs = 1_700_000_000_000L,
            lastSeenMs = 1_700_000_010_000L,
            openPorts = listOf(8444),
            ecosystemRole = PeerRole.WEB_DASHBOARD,
            suggestedEndpoint = "https://192.168.1.55:8444"
        )
    )

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp")
    fun `wifi scanner shows metadata controls touch targets and navigates to separate detail screen`() {
        var selectedDetail: String? = null
        var autoRefreshSet: Int? = null
        var searchEntered = ""

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                DevicesScreen(
                    devices = emptyList(),
                    rooms = emptyList(),
                    profiles = emptyList(),
                    groups = emptyList(),
                    discovered = emptyList(),
                    discoveryStatus = "Idle",
                    isScanning = false,
                    activeChallenge = null,
                    initialTab = 2,
                    wifiScanState = WifiScanState(
                        network = connectedNetwork,
                        devices = sampleHosts,
                        isScanning = false,
                        lastScanCompletedMs = 1_700_000_060_000L,
                        scanStageMessage = "Scan complete: 1 online • 2 total device(s).",
                        selectedDetailDeviceId = selectedDetail
                    ),
                    onOpenRemote = {},
                    onToggleFavorite = {},
                    onDeleteDevice = {},
                    onAddFromProfile = { _, _, _, _ -> },
                    onCreateGroup = { _, _, _ -> },
                    onDeleteGroup = {},
                    onScanWifi = {},
                    onScanSsdp = {},
                    onScanBluetooth = {},
                    onScanBle = {},
                    onAddDiscovered = {},
                    onRequestPairing = {},
                    onApprovePairing = { _, _, _, _ -> },
                    onDismissPairing = {},
                    onSetWifiAutoRefresh = { autoRefreshSet = it },
                    onWifiSearchChange = { searchEntered = it },
                    onSelectWifiDetailDevice = { selectedDetail = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Network header details
        composeRule.onNodeWithText("Studio-5G").assertIsDisplayed()
        composeRule.onNodeWithText("192.168.1.1").assertIsDisplayed()
        composeRule.onNodeWithText("192.168.1.0/24").assertIsDisplayed()

        // Touch target check & auto-refresh toggle
        composeRule.onNodeWithTag("wifi_scan_now_button").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("wifi_autorefresh_30").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(30, autoRefreshSet)

        // Device cards and search input
        composeRule.onNodeWithTag("wifi_scanner_list")
            .performScrollToNode(hasTestTag("wifi_device_card_wifi_192_168_1_50"))
        composeRule.onNodeWithText("Windows Studio Receiver").assertIsDisplayed()
        composeRule.onNodeWithText("192.168.1.50").assertIsDisplayed()

        // Tap device card -> triggers selection callback for detail screen
        composeRule.onNodeWithTag("wifi_device_card_wifi_192_168_1_50").performClick()
        assertEquals("wifi_192_168_1_50", selectedDetail)

        composeRule.onNodeWithTag("wifi_scanner_list")
            .performScrollToNode(hasTestTag("wifi_search_input"))
        composeRule.onNodeWithTag("wifi_search_input").performTextInput("Studio")
        assertTrue(searchEntered.contains("Studio"))
    }

    @Test
    @Config(sdk = [36], qualifiers = "w840dp-h600dp")
    fun `wifi device detail screen shows ecosystem actions honest restrictions and returns on back`() {
        var backPressed = false
        var pairedHost: String? = null
        var webPrefilled: String? = null

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.LIGHT) {
                DevicesScreen(
                    devices = emptyList(),
                    rooms = emptyList(),
                    profiles = emptyList(),
                    groups = emptyList(),
                    discovered = emptyList(),
                    discoveryStatus = "Idle",
                    isScanning = false,
                    activeChallenge = null,
                    initialTab = 2,
                    wifiScanState = WifiScanState(
                        network = connectedNetwork.copy(
                            ssid = null,
                            hasLocationPermission = false,
                            ssidStatusNote = "SSID hidden"
                        ),
                        devices = sampleHosts,
                        selectedDetailDeviceId = "wifi_192_168_1_55"
                    ),
                    onOpenRemote = {},
                    onToggleFavorite = {},
                    onDeleteDevice = {},
                    onAddFromProfile = { _, _, _, _ -> },
                    onCreateGroup = { _, _, _ -> },
                    onDeleteGroup = {},
                    onScanWifi = {},
                    onScanSsdp = {},
                    onScanBluetooth = {},
                    onScanBle = {},
                    onAddDiscovered = {},
                    onRequestPairing = {},
                    onApprovePairing = { _, _, _, _ -> },
                    onDismissPairing = {},
                    onSelectWifiDetailDevice = { if (it == null) backPressed = true },
                    onImportAndPairWifiDevice = { pairedHost = it.ipAddress },
                    onPrefillWebDashboardFromWifi = { webPrefilled = it.suggestedEndpoint }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("wifi_device_detail_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Remote Web Portal").assertIsDisplayed()
        composeRule.onNodeWithText("192.168.1.55").assertIsDisplayed()
        composeRule.onNodeWithTag("wifi_detail_list")
            .performScrollToNode(hasText("Port 8444"))
        composeRule.onNodeWithText("Port 8444").assertIsDisplayed()

        composeRule.onNodeWithTag("wifi_detail_list")
            .performScrollToNode(hasTestTag("wifi_detail_prefill_web_button"))
        composeRule.onNodeWithTag("wifi_detail_prefill_web_button").performClick()
        assertEquals("https://192.168.1.55:8444", webPrefilled)

        composeRule.onNodeWithTag("wifi_detail_list")
            .performScrollToNode(hasTestTag("wifi_detail_pair_button"))
        composeRule.onNodeWithTag("wifi_detail_pair_button").performClick()
        assertEquals("192.168.1.55", pairedHost)

        composeRule.onNodeWithTag("wifi_detail_back_button").performClick()
        assertTrue(backPressed)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp")
    fun `wifi scanner shows honest permission and disconnected states without fake devices`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.LIGHT) {
                DevicesScreen(
                    devices = emptyList(),
                    rooms = emptyList(),
                    profiles = emptyList(),
                    groups = emptyList(),
                    discovered = emptyList(),
                    discoveryStatus = "Idle",
                    isScanning = false,
                    activeChallenge = null,
                    initialTab = 2,
                    wifiScanState = WifiScanState(
                        network = WifiNetworkSnapshot(
                            isConnectedToWifi = false,
                            ssid = null,
                            ssidStatusNote = "Not connected to Wi-Fi."
                        ),
                        devices = emptyList(),
                        statusFilter = WifiScanFilter.ALL,
                        sortBy = WifiScanSort.STATUS
                    ),
                    onOpenRemote = {},
                    onToggleFavorite = {},
                    onDeleteDevice = {},
                    onAddFromProfile = { _, _, _, _ -> },
                    onCreateGroup = { _, _, _ -> },
                    onDeleteGroup = {},
                    onScanWifi = {},
                    onScanSsdp = {},
                    onScanBluetooth = {},
                    onScanBle = {},
                    onAddDiscovered = {},
                    onRequestPairing = {},
                    onApprovePairing = { _, _, _, _ -> },
                    onDismissPairing = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("wifi_scanner_list")
            .performScrollToNode(hasText("Recheck Wi-Fi"))
        composeRule.onAllNodesWithText("Wi-Fi Disconnected").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("Recheck Wi-Fi").assertIsDisplayed()
    }
}
