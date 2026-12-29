package com.example

import com.example.data.model.PeerRole
import com.example.data.model.WifiDeviceStatus
import com.example.data.model.WifiDeviceType
import com.example.data.model.WifiLiveDevice
import com.example.data.model.WifiScanFilter
import com.example.data.model.WifiScanSort
import com.example.engine.ObservedLanHost
import com.example.engine.WifiScannerLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiLiveScannerTest {

    @Test
    fun `isPrivateLanIpv4 accepts RFC1918 and rejects public or malformed addresses`() {
        assertTrue(WifiScannerLogic.isPrivateLanIpv4("192.168.1.42"))
        assertTrue(WifiScannerLogic.isPrivateLanIpv4("10.12.0.5"))
        assertTrue(WifiScannerLogic.isPrivateLanIpv4("172.16.0.1"))
        assertTrue(WifiScannerLogic.isPrivateLanIpv4("172.31.255.254"))

        assertFalse(WifiScannerLogic.isPrivateLanIpv4("8.8.8.8"))
        assertFalse(WifiScannerLogic.isPrivateLanIpv4("172.32.0.1"))
        assertFalse(WifiScannerLogic.isPrivateLanIpv4("192.0.2.1"))
        assertFalse(WifiScannerLogic.isPrivateLanIpv4("999.168.1.1"))
        assertFalse(WifiScannerLogic.isPrivateLanIpv4(null))
    }

    @Test
    fun `buildBoundedIpv4ScanTargets caps large subnets to local 254 hosts puts gateway first and skips self`() {
        val targets = WifiScannerLogic.buildBoundedIpv4ScanTargets(
            localIp = "10.0.5.42",
            prefixLength = 16,
            gatewayIp = "10.0.5.1"
        )
        assertEquals(253, targets.size)
        assertEquals("10.0.5.1", targets.first())
        assertFalse(targets.contains("10.0.5.42"))
        assertTrue(targets.all { it.startsWith("10.0.5.") })

        // Never scans public subnets
        assertTrue(
            WifiScannerLogic.buildBoundedIpv4ScanTargets(
                localIp = "1.1.1.5",
                prefixLength = 24,
                gatewayIp = "1.1.1.1"
            ).isEmpty()
        )
    }

    @Test
    fun `inferManufacturer maps real OUI prefixes banners and honestly reports hidden vendors`() {
        assertEquals(
            "Philips Hue / Signify",
            WifiScannerLogic.inferManufacturer("00:17:88:11:22:33", null, null, emptyList())
        )
        assertEquals(
            "Samsung Electronics",
            WifiScannerLogic.inferManufacturer(null, "Linux/4.0 UPnP/1.0 Samsung-TV", null, emptyList())
        )
        assertEquals(
            "Microsoft / Windows Host",
            WifiScannerLogic.inferManufacturer(null, null, "studio-pc.local", listOf("_allinoneremote._tcp:8443"))
        )
        assertTrue(
            WifiScannerLogic.inferManufacturer(null, null, null, emptyList()).startsWith("Unknown")
        )
    }

    @Test
    fun `classifyDeviceType identifies gateway ecosystem hosts TVs printers and generic hosts`() {
        val (pcType, pcRole) = WifiScannerLogic.classifyDeviceType(
            ip = "192.168.1.50",
            gatewayIp = "192.168.1.1",
            hostName = "studio-pc",
            serverBanner = null,
            services = listOf("_allinoneremote._tcp:8443"),
            openPorts = listOf(8443)
        )
        assertEquals(WifiDeviceType.WINDOWS_RECEIVER, pcType)
        assertEquals(PeerRole.WINDOWS_RECEIVER, pcRole)

        val (webType, webRole) = WifiScannerLogic.classifyDeviceType(
            ip = "192.168.1.51",
            gatewayIp = "192.168.1.1",
            hostName = "remote-web",
            serverBanner = null,
            services = listOf("HTTPS Web Dashboard (:8444)"),
            openPorts = listOf(8444)
        )
        assertEquals(WifiDeviceType.WEB_DASHBOARD, webType)
        assertEquals(PeerRole.WEB_DASHBOARD, webRole)

        val (gwType, gwRole) = WifiScannerLogic.classifyDeviceType(
            ip = "192.168.1.1",
            gatewayIp = "192.168.1.1",
            hostName = null,
            serverBanner = null,
            services = emptyList(),
            openPorts = listOf(80)
        )
        assertEquals(WifiDeviceType.ROUTER_GATEWAY, gwType)
        assertNull(gwRole)

        val (printerType, _) = WifiScannerLogic.classifyDeviceType(
            ip = "192.168.1.80",
            gatewayIp = "192.168.1.1",
            hostName = "brother-hl",
            serverBanner = null,
            services = emptyList(),
            openPorts = listOf(9100)
        )
        assertEquals(WifiDeviceType.PRINTER, printerType)
    }

    @Test
    fun `mergeScanResults transitions online to offline while preserving lastSeen and handles unknown status`() {
        val t1 = 1_700_000_000_000L
        val firstScan = WifiScannerLogic.mergeScanResults(
            previous = emptyList(),
            observed = listOf(
                ObservedLanHost("192.168.1.1", displayName = "Gateway", isReachable = true, latencyMs = 3L),
                ObservedLanHost("192.168.1.50", displayName = "Windows Receiver", openPorts = listOf(8443), isReachable = true, latencyMs = 8L),
                ObservedLanHost("192.168.1.99", displayName = "Unverified mDNS", isReachable = null)
            ),
            gatewayIp = "192.168.1.1",
            scanTimestampMs = t1,
            sameSubnetAsBefore = false
        )
        assertEquals(3, firstScan.size)
        assertEquals(WifiDeviceStatus.ONLINE, firstScan.first { it.ipAddress == "192.168.1.50" }.status)
        assertEquals(WifiDeviceStatus.UNKNOWN, firstScan.first { it.ipAddress == "192.168.1.99" }.status)

        val t2 = t1 + 30_000L
        val secondScan = WifiScannerLogic.mergeScanResults(
            previous = firstScan,
            observed = listOf(
                ObservedLanHost("192.168.1.1", displayName = "Gateway", isReachable = true, latencyMs = 4L)
            ),
            gatewayIp = "192.168.1.1",
            scanTimestampMs = t2,
            sameSubnetAsBefore = true
        )
        val offlinePc = secondScan.first { it.ipAddress == "192.168.1.50" }
        assertEquals(WifiDeviceStatus.OFFLINE, offlinePc.status)
        assertEquals(t1, offlinePc.lastSeenMs)
        assertEquals(t2, secondScan.first { it.ipAddress == "192.168.1.1" }.lastSeenMs)
    }

    @Test
    fun `filterAndSortDevices sorts numerically by IP searches accurately and filters status and type`() {
        val sample = listOf(
            WifiLiveDevice(
                id = "a",
                displayName = "Zebra Printer",
                ipAddress = "192.168.1.10",
                manufacturer = "Brother",
                deviceType = WifiDeviceType.PRINTER,
                status = WifiDeviceStatus.OFFLINE,
                lastSeenMs = 100L
            ),
            WifiLiveDevice(
                id = "b",
                displayName = "Alpha Windows PC",
                ipAddress = "192.168.1.2",
                manufacturer = "Microsoft / Windows Host",
                deviceType = WifiDeviceType.WINDOWS_RECEIVER,
                status = WifiDeviceStatus.ONLINE,
                lastSeenMs = 300L,
                ecosystemRole = PeerRole.WINDOWS_RECEIVER
            ),
            WifiLiveDevice(
                id = "c",
                displayName = "Mystery Host",
                ipAddress = "192.168.1.20",
                manufacturer = "Unknown (Vendor Hidden)",
                deviceType = WifiDeviceType.NETWORK_HOST,
                status = WifiDeviceStatus.UNKNOWN,
                lastSeenMs = 200L
            )
        )

        val sortedByIp = WifiScannerLogic.filterAndSortDevices(sample, "", WifiScanFilter.ALL, null, WifiScanSort.IP_ASC)
        assertEquals(listOf("192.168.1.2", "192.168.1.10", "192.168.1.20"), sortedByIp.map { it.ipAddress })

        val onlineOnly = WifiScannerLogic.filterAndSortDevices(sample, "", WifiScanFilter.ONLINE, null, WifiScanSort.NAME_ASC)
        assertEquals(1, onlineOnly.size)
        assertEquals("Alpha Windows PC", onlineOnly.first().displayName)

        val searchBrother = WifiScannerLogic.filterAndSortDevices(sample, "brother", WifiScanFilter.ALL, null, WifiScanSort.STATUS)
        assertEquals(1, searchBrother.size)
        assertEquals("Zebra Printer", searchBrother.first().displayName)

        val discovered = WifiScannerLogic.toDiscoveredDevice(sample[1])
        assertTrue(discovered.requiresPairingApproval)
        assertEquals(PeerRole.WINDOWS_RECEIVER, discovered.role)
    }

    @Test
    fun `isSameWifiNetwork isolates different networks sharing identical subnet and keeps unavailable MACs null`() {
        val cafeNetwork = com.example.data.model.WifiNetworkSnapshot(
            isConnectedToWifi = true,
            ssid = "Cafe-Guest",
            bssid = "aa:bb:cc:dd:ee:22",
            gatewayIp = "192.168.1.1",
            localIp = "192.168.1.104",
            subnetCidr = "192.168.1.0/24"
        )
        assertFalse(
            WifiScannerLogic.isSameWifiNetwork(
                prevBssid = "11:22:33:44:55:66",
                prevSsid = "Studio-5G",
                prevGatewayIp = "192.168.1.1",
                prevSubnetCidr = "192.168.1.0/24",
                curr = cafeNetwork
            )
        )

        val merged = WifiScannerLogic.mergeScanResults(
            previous = emptyList(),
            observed = listOf(ObservedLanHost(ipAddress = "192.168.1.44", macAddress = null, isReachable = true)),
            gatewayIp = "192.168.1.1",
            scanTimestampMs = 1_700_000_000_000L,
            sameSubnetAsBefore = true
        )
        assertNull(merged.first().macAddress)
        assertTrue(merged.first().macStatusNote.contains("Unavailable"))
    }
}
