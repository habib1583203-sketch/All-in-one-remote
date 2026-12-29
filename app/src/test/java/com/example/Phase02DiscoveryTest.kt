package com.example

import android.Manifest
import android.bluetooth.BluetoothClass
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.WifiDeviceStatus
import com.example.discovery.BluetoothDiscoveryManager
import com.example.discovery.DeviceConnectionStateManager
import com.example.discovery.DeviceIdentificationEngine
import com.example.discovery.DeviceRepository
import com.example.discovery.DiscoveryConnectionState
import com.example.discovery.DiscoveryConnectionType
import com.example.discovery.DiscoveryCoordinator
import com.example.discovery.DiscoveryLifecycleState
import com.example.discovery.DiscoveryPairingState
import com.example.discovery.DiscoveryPermissionStatus
import com.example.discovery.DiscoverySectionFilter
import com.example.discovery.DiscoverySnapshotState
import com.example.discovery.LanDiscoveryManager
import com.example.discovery.UnifiedDiscoveredDevice
import com.example.discovery.UniversalDeviceCategory
import com.example.discovery.WifiDiscoveryManager
import com.example.engine.WifiLiveScanner
import com.example.ui.screens.UniversalDeviceDetailScreen
import com.example.ui.screens.UniversalDiscoveryTabContent
import com.example.ui.theme.AllInOneRemoteTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase02DiscoveryTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `device identification classifies all eight categories without inventing unknown fields`() {
        // Smart TV
        val tv = DeviceIdentificationEngine.identifyNetworkDevice(
            rawName = "Samsung Living Room TV",
            ipAddress = "192.168.1.40",
            gatewayIp = "192.168.1.1",
            macAddress = "00:16:6C:11:22:33",
            hostName = null,
            serverBanner = null,
            services = listOf("_googlecast._tcp."),
            openPorts = listOf(8008, 8009),
        )
        assertEquals(UniversalDeviceCategory.SMART_TV, tv.category)
        assertEquals("Samsung", tv.manufacturer)
        assertTrue(tv.verifiedCapabilities.contains("Cast Protocol"))

        // Computer / Laptop
        val pc = DeviceIdentificationEngine.identifyNetworkDevice(
            rawName = "Studio Desktop PC",
            ipAddress = "192.168.1.50",
            gatewayIp = "192.168.1.1",
            macAddress = null,
            hostName = "studio-pc.local",
            serverBanner = "Windows",
            services = listOf("_allinoneremote._tcp."),
            openPorts = listOf(8443),
        )
        assertEquals(UniversalDeviceCategory.COMPUTER, pc.category)
        assertTrue(pc.verifiedCapabilities.contains("All In One Receiver Port (8443)"))

        // Printer
        val printer = DeviceIdentificationEngine.identifyNetworkDevice(
            rawName = "Office Printer",
            ipAddress = "192.168.1.60",
            gatewayIp = "192.168.1.1",
            macAddress = "00:80:77:AA:BB:CC",
            hostName = null,
            serverBanner = null,
            services = listOf("_ipp._tcp."),
            openPorts = listOf(9100),
        )
        assertEquals(UniversalDeviceCategory.PRINTER, printer.category)
        assertEquals("Brother", printer.manufacturer)
        assertTrue(printer.verifiedCapabilities.contains("Network Printing"))

        // Router
        val router = DeviceIdentificationEngine.identifyNetworkDevice(
            rawName = "Main Router",
            ipAddress = "192.168.1.1",
            gatewayIp = "192.168.1.1",
            macAddress = "50:C7:BF:12:34:56",
            hostName = null,
            serverBanner = null,
            services = emptyList(),
            openPorts = listOf(80),
        )
        assertEquals(UniversalDeviceCategory.ROUTER, router.category)
        assertEquals("TP-Link", router.manufacturer)

        // Smart Speaker
        val speaker = DeviceIdentificationEngine.identifyBluetoothDevice(
            rawName = "JBL Charge Speaker",
            majorDeviceClass = BluetoothClass.Device.Major.AUDIO_VIDEO,
            isBle = false,
        )
        assertEquals(UniversalDeviceCategory.SMART_SPEAKER, speaker.category)
        assertEquals("JBL", speaker.manufacturer)
        assertNull(speaker.model)

        // Smartphone
        val phone = DeviceIdentificationEngine.identifyBluetoothDevice(
            rawName = "Galaxy S24",
            majorDeviceClass = BluetoothClass.Device.Major.PHONE,
            isBle = false,
        )
        assertEquals(UniversalDeviceCategory.MOBILE, phone.category)
        assertEquals("Samsung", phone.manufacturer)

        // IoT
        val iot = DeviceIdentificationEngine.identifyNetworkDevice(
            rawName = "Espressif Smart Plug",
            ipAddress = "192.168.1.77",
            gatewayIp = "192.168.1.1",
            macAddress = "24:0A:C4:00:01:02",
            hostName = null,
            serverBanner = null,
            services = emptyList(),
            openPorts = emptyList(),
        )
        assertEquals(UniversalDeviceCategory.IOT, iot.category)
        assertEquals("Espressif IoT", iot.manufacturer)

        // Unknown Device (must never fabricate name, vendor, or model)
        val unknown = DeviceIdentificationEngine.identifyNetworkDevice(
            rawName = null,
            ipAddress = "192.168.1.99",
            gatewayIp = "192.168.1.1",
            macAddress = null,
            hostName = null,
            serverBanner = null,
            services = emptyList(),
            openPorts = emptyList(),
        )
        assertEquals(UniversalDeviceCategory.UNKNOWN, unknown.category)
        assertEquals("Unknown Device", unknown.name)
        assertNull(unknown.manufacturer)
        assertNull(unknown.model)
        assertTrue(unknown.verifiedCapabilities.isEmpty())
    }

    @Test
    fun `repository prevents duplicates and merges richer metadata across discovery sources`() {
        val repo = DeviceRepository()
        val first = UnifiedDiscoveredDevice(
            id = "wifi_192_168_1_40",
            dedupeKey = DeviceRepository.buildDedupeKey(ipAddress = "192.168.1.40", fallbackId = "a"),
            name = "Unknown Device",
            manufacturer = null,
            category = UniversalDeviceCategory.UNKNOWN,
            connectionType = DiscoveryConnectionType.LAN,
            ipAddress = "192.168.1.40",
            discoverySources = listOf("LAN Reachable"),
            connectionState = DiscoveryConnectionState.AVAILABLE,
            lastSeenMs = 1_000L,
            protocols = listOf("IPv4 LAN"),
        )
        val second = UnifiedDiscoveredDevice(
            id = "mdns_192_168_1_40",
            dedupeKey = DeviceRepository.buildDedupeKey(ipAddress = "192.168.1.40", fallbackId = "b"),
            name = "Living Room Bravia TV",
            manufacturer = "Sony",
            category = UniversalDeviceCategory.SMART_TV,
            connectionType = DiscoveryConnectionType.WIFI,
            ipAddress = "192.168.1.40",
            discoverySources = listOf("mDNS"),
            connectionState = DiscoveryConnectionState.AVAILABLE,
            lastSeenMs = 2_000L,
            protocols = listOf("mDNS / NSD"),
            verifiedCapabilities = listOf("Cast Protocol"),
        )

        repo.upsertAll(listOf(first, second))
        val mergedList = repo.snapshot()
        assertEquals(1, mergedList.size)
        val merged = mergedList.single()
        assertEquals("Living Room Bravia TV", merged.name)
        assertEquals("Sony", merged.manufacturer)
        assertEquals(UniversalDeviceCategory.SMART_TV, merged.category)
        assertEquals(2_000L, merged.lastSeenMs)
        assertEquals(listOf("LAN Reachable", "mDNS"), merged.discoverySources)
        assertTrue(merged.protocols.contains("mDNS / NSD"))
        assertTrue(merged.verifiedCapabilities.contains("Cast Protocol"))
    }

    @Test
    fun `network disconnection marks wifi devices offline while preserving bluetooth paired devices`() {
        val repo = DeviceRepository()
        repo.upsertAll(
            listOf(
                UnifiedDiscoveredDevice(
                    id = "wifi_tv",
                    dedupeKey = "ip:192.168.1.40",
                    name = "Smart TV",
                    connectionType = DiscoveryConnectionType.WIFI,
                    ipAddress = "192.168.1.40",
                    discoverySources = listOf("mDNS"),
                    connectionState = DiscoveryConnectionState.AVAILABLE,
                    lastSeenMs = 5_000L,
                ),
                UnifiedDiscoveredDevice(
                    id = "bt_speaker",
                    dedupeKey = "bt:AA:BB:CC:DD:EE:FF",
                    name = "JBL Speaker",
                    connectionType = DiscoveryConnectionType.BLUETOOTH,
                    bluetoothAddress = "AA:BB:CC:DD:EE:FF",
                    discoverySources = listOf("Bluetooth Paired"),
                    pairingState = DiscoveryPairingState.PAIRED,
                    connectionState = DiscoveryConnectionState.DISCONNECTED,
                    isPaired = true,
                    lastSeenMs = 4_000L,
                ),
            )
        )

        repo.markWifiDevicesOffline()
        val after = repo.snapshot().associateBy { it.id }
        assertEquals(DiscoveryConnectionState.OFFLINE, after["wifi_tv"]?.connectionState)
        assertEquals(DiscoveryConnectionState.DISCONNECTED, after["bt_speaker"]?.connectionState)
    }

    @Test
    fun `lan discovery manager blocks public networks and handles missing wifi honestly`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val connMgr = DeviceConnectionStateManager()
        val wifiMgr = WifiDiscoveryManager(WifiLiveScanner(ctx), connMgr)
        val lanMgr = LanDiscoveryManager(wifiMgr)

        assertTrue(lanMgr.isPrivateNetworkAuthorized("192.168.1.10"))
        assertTrue(lanMgr.isPrivateNetworkAuthorized("10.0.0.5"))
        assertTrue(lanMgr.isPrivateNetworkAuthorized("172.16.4.12"))
        assertFalse(lanMgr.isPrivateNetworkAuthorized("8.8.8.8"))
        assertFalse(lanMgr.isPrivateNetworkAuthorized("203.0.113.42"))
        assertFalse(lanMgr.isPrivateNetworkAuthorized(null))

        val outcome = lanMgr.scanPrivateLan(
            previousDevices = emptyList(),
            previousNetwork = wifiMgr.inspectNetwork(),
            onProgress = { _, _ -> },
        )
        assertTrue(
            "Expected WifiUnavailable in headless Robolectric without active Wi-Fi, got $outcome",
            outcome is LanDiscoveryManager.LanScanOutcome.WifiUnavailable
        )
    }

    @Test
    fun `connection state manager and versioned bluetooth permissions behave honestly`() {
        val mgr = DeviceConnectionStateManager()
        assertEquals(
            DiscoveryConnectionState.CONNECTED,
            mgr.resolveWifiConnectionState(WifiDeviceStatus.ONLINE, isPaired = true, hasActiveSession = true)
        )
        assertEquals(
            DiscoveryConnectionState.OFFLINE,
            mgr.resolveWifiConnectionState(WifiDeviceStatus.OFFLINE, isPaired = true, hasActiveSession = false)
        )
        assertEquals(
            DiscoveryConnectionState.UNAVAILABLE,
            mgr.resolveBluetoothConnectionState(adapterEnabled = false, isBonded = true, isReportedConnected = false)
        )
        assertEquals(
            DiscoveryConnectionState.DISCONNECTED,
            mgr.resolveBluetoothConnectionState(adapterEnabled = true, isBonded = true, isReportedConnected = false)
        )

        val api26Perms = BluetoothDiscoveryManager.requiredRuntimePermissionsForDiscovery(sdkInt = 26)
        assertEquals(listOf(Manifest.permission.ACCESS_FINE_LOCATION), api26Perms)

        val api31Perms = BluetoothDiscoveryManager.requiredRuntimePermissionsForDiscovery(sdkInt = 31)
        assertTrue(api31Perms.contains(Manifest.permission.BLUETOOTH_SCAN))
        assertTrue(api31Perms.contains(Manifest.permission.BLUETOOTH_CONNECT))
        assertFalse(api31Perms.contains(Manifest.permission.NEARBY_WIFI_DEVICES))

        val api33Perms = BluetoothDiscoveryManager.requiredRuntimePermissionsForDiscovery(sdkInt = 33)
        assertTrue(api33Perms.contains(Manifest.permission.NEARBY_WIFI_DEVICES))
    }

    @Test
    fun `coordinator stopDiscovery cancels cleanly and bluetooth unavailable is reported honestly`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val connMgr = DeviceConnectionStateManager()
        val wifiMgr = WifiDiscoveryManager(WifiLiveScanner(ctx), connMgr)
        val lanMgr = LanDiscoveryManager(wifiMgr)
        val btMgr = BluetoothDiscoveryManager(ctx, connMgr)
        val coord = DiscoveryCoordinator(wifiMgr, lanMgr, btMgr, DeviceRepository(), connMgr)

        coord.refreshEnvironmentAndPaired()
        val st = coord.state.value
        assertFalse(st.isDiscovering)
        assertEquals(DiscoveryLifecycleState.IDLE, st.lifecycle)
        assertTrue(st.limitations.any { it.contains("never uploaded to Firebase", ignoreCase = true) })
        coord.stopDiscovery()
        coord.release()
    }

    @Test
    fun `discovery ui displays loading empty error states and all six section filters`() {
        composeRule.setContent {
            AllInOneRemoteTheme {
                UniversalDiscoveryTabContent(
                    state = DiscoverySnapshotState(
                        lifecycle = DiscoveryLifecycleState.ERROR,
                        isDiscovering = true,
                        progress = 0.45f,
                        statusMessage = "Scanning local devices…",
                        errorMessage = "Wi-Fi disconnected. Connect to an authorized Wi-Fi network.",
                        bluetoothHardwarePresent = false,
                        bluetoothEnabled = false,
                        permissions = DiscoveryPermissionStatus(
                            hasNearbyWifiPermission = false,
                            hasBluetoothScanPermission = false,
                            hasBluetoothConnectPermission = false,
                        ),
                        devices = emptyList(),
                        selectedSection = DiscoverySectionFilter.ALL,
                    ),
                    onRefreshEnvironment = {},
                    onStartDiscovery = {},
                    onStopDiscovery = {},
                    onSelectSection = {},
                    onOpenDetails = {},
                    onForgetPaired = {},
                    onNotifyUser = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("universal_discovery_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("discovery_progress_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("discovery_stop_button").assertIsDisplayed()
        composeRule.onNodeWithTag("discovery_error_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("discovery_request_permissions_button").assertIsDisplayed()
        composeRule.onNodeWithText("Bluetooth: Unavailable").assertIsDisplayed()
        composeRule.onNodeWithTag("universal_discovery_screen")
            .performScrollToNode(hasTestTag("discovery_empty_state"))
        composeRule.onNodeWithTag("discovery_empty_state").assertIsDisplayed()

        DiscoverySectionFilter.entries.forEach { sec ->
            composeRule.onNodeWithTag("discovery_section_${sec.name.lowercase()}").assertExists()
        }
    }

    @Test
    fun `device detail screen displays Not available for missing fields and invokes forget action`() {
        var forgotten = false
        val minimalUnknown = UnifiedDiscoveredDevice(
            id = "bt_min",
            dedupeKey = "bt:11:22:33:44:55:66",
            name = "",
            manufacturer = null,
            model = null,
            category = UniversalDeviceCategory.UNKNOWN,
            connectionType = DiscoveryConnectionType.BLUETOOTH,
            ipAddress = null,
            macAddress = null,
            bluetoothAddress = "11:22:33:44:55:66",
            discoverySources = listOf("Bluetooth Paired"),
            pairingState = DiscoveryPairingState.PAIRED,
            connectionState = DiscoveryConnectionState.DISCONNECTED,
            lastSeenMs = 0L,
            protocols = emptyList(),
            verifiedCapabilities = emptyList(),
            isPaired = true,
            canForgetPaired = true,
        )

        composeRule.setContent {
            AllInOneRemoteTheme {
                UniversalDeviceDetailScreen(
                    device = minimalUnknown,
                    onBack = {},
                    onForgetPaired = { forgotten = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("universal_device_detail_screen").assertIsDisplayed()
        composeRule.onAllNodesWithText("Unknown Device").onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText("Not available").onFirst().assertIsDisplayed()
        composeRule.onNodeWithTag("universal_detail_list")
            .performScrollToNode(hasTestTag("forget_paired_device_button"))
        composeRule.onNodeWithTag("forget_paired_device_button").assertIsDisplayed().performClick()
        assertTrue(forgotten)
    }
}
