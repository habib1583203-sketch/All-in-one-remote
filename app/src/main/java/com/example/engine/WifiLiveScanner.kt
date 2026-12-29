package com.example.engine

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.data.model.DiscoveredDevice
import com.example.data.model.PeerRole
import com.example.data.model.ProtocolType
import com.example.data.model.WifiDeviceStatus
import com.example.data.model.WifiDeviceType
import com.example.data.model.WifiLiveDevice
import com.example.data.model.WifiNetworkSnapshot
import com.example.data.model.WifiScanFilter
import com.example.data.model.WifiScanSort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

data class ObservedLanHost(
    val ipAddress: String,
    val hostName: String? = null,
    val displayName: String? = null,
    val macAddress: String? = null,
    val serverBanner: String? = null,
    val detectedServices: List<String> = emptyList(),
    val openPorts: List<Int> = emptyList(),
    val discoverySources: List<String> = emptyList(),
    val isReachable: Boolean? = true,
    val latencyMs: Long? = null
)

/**
 * Pure, hardware-independent logic for CIDR bounding, manufacturer inference,
 * host classification, status transitions (Online / Offline / Unknown), filtering, and sorting.
 */
object WifiScannerLogic {

    private val IPV4_REGEX = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

    private val OUI_VENDOR_PREFIXES = mapOf(
        "00:17:88" to "Philips Hue / Signify",
        "00:0C:29" to "VMware",
        "00:15:5D" to "Microsoft Hyper-V",
        "00:50:56" to "VMware",
        "04:18:D6" to "Ubiquiti Networks",
        "18:E8:29" to "Ubiquiti Networks",
        "24:5A:4C" to "Ubiquiti Networks",
        "74:83:C2" to "Ubiquiti Networks",
        "28:6C:07" to "Xiaomi",
        "34:CE:00" to "Xiaomi",
        "64:09:80" to "Xiaomi",
        "B8:27:EB" to "Raspberry Pi",
        "DC:A6:32" to "Raspberry Pi",
        "E4:5F:01" to "Raspberry Pi",
        "2C:F0:5D" to "Micro-Star (MSI)",
        "04:D4:C4" to "ASUSTek",
        "10:C3:7B" to "ASUSTek",
        "2C:FD:A1" to "ASUSTek",
        "38:D5:47" to "ASUSTek",
        "50:E5:49" to "GIGABYTE",
        "18:31:BF" to "ASUSTek",
        "50:C7:BF" to "TP-Link",
        "84:16:F9" to "TP-Link",
        "98:DA:C4" to "TP-Link",
        "B0:95:75" to "TP-Link",
        "C0:06:C3" to "TP-Link",
        "E8:94:F6" to "TP-Link",
        "14:CC:20" to "TP-Link",
        "20:E5:2A" to "Netgear",
        "28:C6:8E" to "Netgear",
        "A0:04:60" to "Netgear",
        "C0:3F:0E" to "Netgear",
        "00:1A:79" to "Linksys",
        "14:91:82" to "Belkin / Linksys",
        "54:AF:97" to "Apple",
        "3C:22:FB" to "Apple",
        "A4:83:E7" to "Apple",
        "F0:18:98" to "Apple",
        "1C:36:BB" to "Apple",
        "00:1E:C2" to "Apple",
        "30:FD:38" to "Google",
        "54:60:09" to "Google",
        "94:EB:2C" to "Google",
        "F4:F5:D8" to "Google",
        "D8:6C:63" to "Google",
        "B4:7C:9C" to "Amazon",
        "44:65:0D" to "Amazon",
        "FC:65:DE" to "Amazon",
        "00:16:6C" to "Samsung",
        "24:4B:81" to "Samsung",
        "50:CC:F8" to "Samsung",
        "8C:71:F8" to "Samsung",
        "CC:07:AB" to "Samsung",
        "E4:7D:BD" to "Samsung",
        "00:E0:91" to "LG Electronics",
        "14:C9:13" to "LG Electronics",
        "A8:23:FE" to "LG Electronics",
        "00:1D:BA" to "Sony",
        "04:5D:4B" to "Sony",
        "AC:9B:0A" to "Sony",
        "B8:3E:59" to "Roku",
        "D8:31:34" to "Roku",
        "DC:3A:5E" to "Roku",
        "00:0E:58" to "Sonos",
        "5C:AA:FD" to "Sonos",
        "78:28:CA" to "Sonos",
        "24:0A:C4" to "Espressif IoT",
        "30:AE:A4" to "Espressif IoT",
        "84:CC:A8" to "Espressif IoT",
        "EC:FA:BC" to "Espressif IoT",
        "00:80:77" to "Brother",
        "30:05:5C" to "Brother",
        "00:26:AB" to "Epson",
        "44:D2:44" to "Epson",
        "00:1E:8F" to "Canon",
        "3C:A9:F4" to "Intel",
        "8C:EC:4B" to "Dell",
        "F8:CA:B8" to "Dell",
        "00:21:5A" to "HP",
        "3C:D9:2B" to "HP",
        "98:FA:9B" to "Lenovo"
    )

    fun parseIpv4Octets(ip: String?): IntArray? {
        if (ip.isNullOrBlank()) return null
        val match = IPV4_REGEX.matchEntire(ip.trim()) ?: return null
        val parts = IntArray(4)
        for (i in 0..3) {
            val v = match.groupValues[i + 1].toIntOrNull() ?: return null
            if (v !in 0..255) return null
            parts[i] = v
        }
        return parts
    }

    fun isPrivateLanIpv4(ip: String?): Boolean {
        val o = parseIpv4Octets(ip) ?: return false
        return when {
            o[0] == 10 -> true
            o[0] == 172 && o[1] in 16..31 -> true
            o[0] == 192 && o[1] == 168 -> true
            else -> false
        }
    }

    fun computeSubnetCidr(ip: String?, prefixLength: Int): String? {
        val o = parseIpv4Octets(ip) ?: return null
        val clampedPrefix = prefixLength.coerceIn(8, 30)
        val raw = (o[0] shl 24) or (o[1] shl 16) or (o[2] shl 8) or o[3]
        val mask = (-1) shl (32 - clampedPrefix)
        val net = raw and mask
        return "${(net ushr 24) and 0xFF}.${(net ushr 16) and 0xFF}.${(net ushr 8) and 0xFF}.${net and 0xFF}/$clampedPrefix"
    }

    /**
     * Generates safe, private-LAN-only target IPv4 addresses strictly capped to the local /24 slice
     * (at most 254 hosts), putting gateway and common ecosystem receiver offsets first.
     */
    fun buildBoundedIpv4ScanTargets(
        localIp: String?,
        prefixLength: Int,
        gatewayIp: String?
    ): List<String> {
        val o = parseIpv4Octets(localIp) ?: return emptyList()
        if (!isPrivateLanIpv4(localIp)) return emptyList()
        val effectivePrefix = prefixLength.coerceIn(24, 30)
        val raw = (o[0] shl 24) or (o[1] shl 16) or (o[2] shl 8) or o[3]
        val mask = (-1) shl (32 - effectivePrefix)
        val networkAddr = raw and mask
        val broadcastAddr = networkAddr or mask.inv()
        val hostCount = (broadcastAddr - networkAddr - 1).coerceIn(0, 254)
        if (hostCount <= 0) return emptyList()

        val targets = LinkedHashSet<String>(hostCount)
        if (isPrivateLanIpv4(gatewayIp) && gatewayIp != localIp) {
            targets.add(gatewayIp!!)
        }
        val selfStr = "${o[0]}.${o[1]}.${o[2]}.${o[3]}"
        for (offset in 1..hostCount) {
            val addr = networkAddr + offset
            val candidate = "${(addr ushr 24) and 0xFF}.${(addr ushr 16) and 0xFF}.${(addr ushr 8) and 0xFF}.${addr and 0xFF}"
            if (candidate != selfStr) {
                targets.add(candidate)
            }
        }
        return targets.toList()
    }

    fun rssiToSignalBars(rssiDbm: Int?): Int? {
        val rssi = rssiDbm ?: return null
        if (rssi <= -127 || rssi >= 0) return null
        return when {
            rssi >= -55 -> 4
            rssi >= -67 -> 3
            rssi >= -75 -> 2
            rssi >= -85 -> 1
            else -> 0
        }
    }

    fun rssiToDescription(rssiDbm: Int?): String {
        val rssi = rssiDbm ?: return "Unavailable"
        if (rssi <= -127 || rssi >= 0) return "Unavailable"
        val quality = when (rssiToSignalBars(rssi) ?: 0) {
            4 -> "Excellent"
            3 -> "Good"
            2 -> "Fair"
            1 -> "Weak"
            else -> "Very Weak"
        }
        return "$rssi dBm • $quality"
    }

    fun inferManufacturer(
        macAddress: String?,
        serverBanner: String?,
        hostName: String?,
        services: List<String>
    ): String {
        if (!macAddress.isNullOrBlank()) {
            val normalized = macAddress.uppercase().replace('-', ':')
            if (normalized.length >= 8) {
                val oui = normalized.substring(0, 8)
                OUI_VENDOR_PREFIXES[oui]?.let { return it }
            }
        }
        val combined = listOfNotNull(serverBanner, hostName, services.joinToString(" ")).joinToString(" ").lowercase()
        return when {
            "microsoft" in combined || "windows" in combined || "allinoneremote" in combined -> "Microsoft / Windows Host"
            "samsung" in combined -> "Samsung Electronics"
            "lg" in combined || "webos" in combined -> "LG Electronics"
            "sony" in combined || "bravia" in combined -> "Sony"
            "apple" in combined || "airplay" in combined || "macbook" in combined || "iphone" in combined -> "Apple"
            "google" in combined || "chromecast" in combined || "nest" in combined -> "Google"
            "roku" in combined -> "Roku"
            "sonos" in combined -> "Sonos"
            "philips" in combined || "hue" in combined -> "Philips / Signify"
            "tp-link" in combined || "tplink" in combined -> "TP-Link"
            "asus" in combined -> "ASUS"
            "netgear" in combined -> "Netgear"
            "ubiquiti" in combined || "unifi" in combined -> "Ubiquiti"
            "brother" in combined -> "Brother"
            "epson" in combined -> "Epson"
            "canon" in combined -> "Canon"
            "hp " in combined || "hewlett" in combined -> "HP"
            "xiaomi" in combined || "mi-" in combined -> "Xiaomi"
            "espressif" in combined || "esp" in combined -> "Espressif IoT"
            else -> "Unknown (Vendor Hidden)"
        }
    }

    fun classifyDeviceType(
        ip: String,
        gatewayIp: String?,
        hostName: String?,
        serverBanner: String?,
        services: List<String>,
        openPorts: List<Int>
    ): Pair<WifiDeviceType, PeerRole?> {
        val text = listOfNotNull(hostName, serverBanner, services.joinToString(" ")).joinToString(" ").lowercase()
        return when {
            "_allinoneremote" in text || 8443 in openPorts || "windows" in text && "receiver" in text ->
                WifiDeviceType.WINDOWS_RECEIVER to PeerRole.WINDOWS_RECEIVER
            8444 in openPorts || "web dashboard" in text || "all-in-one-web" in text ->
                WifiDeviceType.WEB_DASHBOARD to PeerRole.WEB_DASHBOARD
            "_allinoneremote_companion" in text || "android companion" in text ->
                WifiDeviceType.ANDROID_COMPANION to PeerRole.ANDROID_COMPANION
            ip == gatewayIp ->
                WifiDeviceType.ROUTER_GATEWAY to null
            "_ipp" in text || 9100 in openPorts || 631 in openPorts || "printer" in text || "brother" in text || "epson" in text || "canon" in text ->
                WifiDeviceType.PRINTER to null
            "_googlecast" in text || "_airplay" in text || 8008 in openPorts || 8009 in openPorts || 8001 in openPorts || 8002 in openPorts ||
                "tv" in text || "bravia" in text || "webos" in text || "roku" in text || "sonos" in text || "chromecast" in text ->
                WifiDeviceType.SMART_TV_MEDIA to PeerRole.APPLIANCE
            "hue" in text || "espressif" in text || "thermostat" in text || "smart" in text || "iot" in text || "camera" in text || 554 in openPorts ->
                WifiDeviceType.SMART_APPLIANCE to PeerRole.APPLIANCE
            else -> WifiDeviceType.NETWORK_HOST to null
        }
    }

    fun isSameWifiNetwork(
        prevBssid: String?,
        prevSsid: String?,
        prevGatewayIp: String?,
        prevSubnetCidr: String?,
        curr: WifiNetworkSnapshot
    ): Boolean {
        if (!curr.isConnectedToWifi || prevSubnetCidr == null || curr.subnetCidr == null) return false
        if (prevSubnetCidr != curr.subnetCidr) return false
        if (!prevBssid.isNullOrBlank() && !curr.bssid.isNullOrBlank()) {
            return prevBssid.equals(curr.bssid, ignoreCase = true)
        }
        if (!prevSsid.isNullOrBlank() && !curr.ssid.isNullOrBlank()) {
            return prevSsid == curr.ssid
        }
        if (!prevGatewayIp.isNullOrBlank() && !curr.gatewayIp.isNullOrBlank()) {
            return prevGatewayIp == curr.gatewayIp
        }
        return true
    }

    fun mergeScanResults(
        previous: List<WifiLiveDevice>,
        observed: List<ObservedLanHost>,
        gatewayIp: String?,
        scanTimestampMs: Long,
        sameSubnetAsBefore: Boolean
    ): List<WifiLiveDevice> {
        val prevByIp = if (sameSubnetAsBefore) previous.associateBy { it.ipAddress } else emptyMap()
        val observedByIp = observed.groupBy { it.ipAddress }
        val result = linkedMapOf<String, WifiLiveDevice>()

        observedByIp.forEach { (ip, records) ->
            val prior = prevByIp[ip]
            val mergedHostName = records.mapNotNull { it.hostName }.firstOrNull() ?: prior?.hostName
            val mergedServer = records.mapNotNull { it.serverBanner }.firstOrNull()
            val mergedMac = records.mapNotNull { it.macAddress }.firstOrNull() ?: prior?.macAddress
            val mergedServices = (records.flatMap { it.detectedServices } + prior?.detectedServices.orEmpty()).distinct()
            val mergedPorts = (records.flatMap { it.openPorts } + prior?.openPorts.orEmpty()).distinct().sorted()
            val mergedSources = records.flatMap { it.discoverySources }.distinct()
            val anyOnline = records.any { it.isReachable == true || it.openPorts.isNotEmpty() }
            val anyExplicitOffline = records.any { it.isReachable == false }
            val status = when {
                anyOnline -> WifiDeviceStatus.ONLINE
                anyExplicitOffline -> WifiDeviceStatus.OFFLINE
                else -> WifiDeviceStatus.UNKNOWN
            }
            val (deviceType, ecoRole) = classifyDeviceType(
                ip = ip,
                gatewayIp = gatewayIp,
                hostName = mergedHostName,
                serverBanner = mergedServer,
                services = mergedServices,
                openPorts = mergedPorts
            )
            val fallbackName = when (deviceType) {
                WifiDeviceType.ROUTER_GATEWAY -> "Wi-Fi Gateway Router"
                WifiDeviceType.WINDOWS_RECEIVER -> "Windows PC Receiver ($ip)"
                WifiDeviceType.WEB_DASHBOARD -> "Web Dashboard ($ip)"
                WifiDeviceType.ANDROID_COMPANION -> "Android Companion ($ip)"
                WifiDeviceType.SMART_TV_MEDIA -> "Smart TV / Media ($ip)"
                WifiDeviceType.PRINTER -> "Network Printer ($ip)"
                WifiDeviceType.SMART_APPLIANCE -> "Smart Appliance ($ip)"
                WifiDeviceType.NETWORK_HOST -> "LAN Host ($ip)"
            }
            val chosenName = records.mapNotNull { it.displayName?.takeIf { n -> n.isNotBlank() && n != ip } }
                .firstOrNull()
                ?: mergedHostName?.takeIf { it.isNotBlank() && it != ip }
                ?: prior?.displayName?.takeIf { it.isNotBlank() }
                ?: fallbackName
            val manufacturer = inferManufacturer(mergedMac, mergedServer, mergedHostName, mergedServices)
            val suggestedEndpoint = when (ecoRole) {
                PeerRole.WEB_DASHBOARD -> "https://$ip:${mergedPorts.firstOrNull { it == 8444 || it == 443 } ?: 8444}"
                PeerRole.WINDOWS_RECEIVER -> "$ip:${mergedPorts.firstOrNull { it == 8443 } ?: 8443}"
                else -> if (mergedPorts.isNotEmpty()) "$ip:${mergedPorts.first()}" else ip
            }
            val macNote = if (!mergedMac.isNullOrBlank()) {
                if (ip == gatewayIp) "Router BSSID reported by Android Wi-Fi" else "Supplied by local protocol response"
            } else {
                "Unavailable (Android 11+ OS privacy restriction)"
            }
            val notes = buildList {
                if (mergedMac == null) {
                    add("MAC address hidden by Android 11+ SELinux / ARP restrictions.")
                }
                if (manufacturer.startsWith("Unknown")) {
                    add("Manufacturer could not be identified because MAC/UPnP/mDNS banner was not exposed.")
                }
                if (status == WifiDeviceStatus.UNKNOWN) {
                    add("Host verification was incomplete (firewalled probe or unresolved service).")
                }
            }
            result[ip] = WifiLiveDevice(
                id = "wifi_${ip.replace('.', '_')}",
                displayName = chosenName,
                hostName = mergedHostName,
                ipAddress = ip,
                macAddress = mergedMac,
                macStatusNote = macNote,
                manufacturer = manufacturer,
                deviceType = deviceType,
                status = status,
                firstSeenMs = prior?.firstSeenMs ?: scanTimestampMs,
                lastSeenMs = if (status == WifiDeviceStatus.ONLINE) scanTimestampMs else (prior?.lastSeenMs ?: scanTimestampMs),
                latencyMs = records.mapNotNull { it.latencyMs }.minOrNull(),
                detectedServices = mergedServices,
                openPorts = mergedPorts,
                ecosystemRole = ecoRole,
                suggestedEndpoint = suggestedEndpoint,
                discoverySources = mergedSources,
                detectionLimitations = notes
            )
        }

        // Preserve previously discovered hosts on the same subnet that did not reply as OFFLINE
        prevByIp.forEach { (ip, prior) ->
            if (ip !in result) {
                result[ip] = prior.copy(
                    status = WifiDeviceStatus.OFFLINE,
                    latencyMs = null,
                    detectionLimitations = (prior.detectionLimitations + "No response during latest scan; marked Offline while preserving last-seen time.").distinct()
                )
            }
        }

        return result.values.toList()
    }

    fun filterAndSortDevices(
        devices: List<WifiLiveDevice>,
        query: String,
        statusFilter: WifiScanFilter,
        typeFilter: WifiDeviceType?,
        sortBy: WifiScanSort
    ): List<WifiLiveDevice> {
        val q = query.trim().lowercase()
        val filtered = devices.filter { d ->
            val statusOk = when (statusFilter) {
                WifiScanFilter.ALL -> true
                WifiScanFilter.ONLINE -> d.status == WifiDeviceStatus.ONLINE
                WifiScanFilter.OFFLINE -> d.status == WifiDeviceStatus.OFFLINE
                WifiScanFilter.UNKNOWN -> d.status == WifiDeviceStatus.UNKNOWN
            }
            val typeOk = typeFilter == null || d.deviceType == typeFilter
            val queryOk = q.isEmpty() ||
                d.displayName.lowercase().contains(q) ||
                d.ipAddress.lowercase().contains(q) ||
                (d.macAddress?.lowercase()?.contains(q) == true) ||
                d.manufacturer.lowercase().contains(q) ||
                (d.hostName?.lowercase()?.contains(q) == true) ||
                d.deviceType.label.lowercase().contains(q) ||
                d.detectedServices.any { it.lowercase().contains(q) }
            statusOk && typeOk && queryOk
        }

        return when (sortBy) {
            WifiScanSort.STATUS -> filtered.sortedWith(
                compareBy<WifiLiveDevice> { statusRank(it.status) }.thenBy { ipv4SortableKey(it.ipAddress) }
            )
            WifiScanSort.IP_ASC -> filtered.sortedBy { ipv4SortableKey(it.ipAddress) }
            WifiScanSort.NAME_ASC -> filtered.sortedBy { it.displayName.lowercase() }
            WifiScanSort.LAST_SEEN_DESC -> filtered.sortedByDescending { it.lastSeenMs }
            WifiScanSort.TYPE -> filtered.sortedWith(
                compareBy<WifiLiveDevice> { it.deviceType.label }.thenBy { ipv4SortableKey(it.ipAddress) }
            )
        }
    }

    private fun statusRank(status: WifiDeviceStatus): Int = when (status) {
        WifiDeviceStatus.ONLINE -> 0
        WifiDeviceStatus.UNKNOWN -> 1
        WifiDeviceStatus.OFFLINE -> 2
    }

    private fun ipv4SortableKey(ip: String): Long {
        val o = parseIpv4Octets(ip) ?: return Long.MAX_VALUE
        return (o[0].toLong() shl 24) or (o[1].toLong() shl 16) or (o[2].toLong() shl 8) or o[3].toLong()
    }

    fun toDiscoveredDevice(host: WifiLiveDevice): DiscoveredDevice {
        val protocol = when {
            host.ecosystemRole == PeerRole.WINDOWS_RECEIVER -> ProtocolType.WINDOWS_RECEIVER
            host.ecosystemRole == PeerRole.ANDROID_COMPANION -> ProtocolType.ANDROID_COMPANION
            host.detectedServices.any { it.contains("SSDP", ignoreCase = true) } -> ProtocolType.SSDP_UPNP
            else -> ProtocolType.WIFI_MDNS
        }
        val port = when (host.ecosystemRole) {
            PeerRole.WINDOWS_RECEIVER -> host.openPorts.firstOrNull { it == 8443 } ?: 8443
            PeerRole.WEB_DASHBOARD -> host.openPorts.firstOrNull { it == 8444 || it == 443 } ?: 8444
            else -> host.openPorts.firstOrNull()
        }
        val address = if (port != null) "${host.ipAddress}:$port" else host.ipAddress
        return DiscoveredDevice(
            id = host.id,
            name = host.displayName,
            protocol = protocol,
            address = address,
            port = port,
            role = host.ecosystemRole ?: PeerRole.APPLIANCE,
            detail = "${host.deviceType.label} • ${host.manufacturer} • ${host.status.label} (Pairing PIN required)",
            requiresPairingApproval = true,
            discoveredAtMs = host.lastSeenMs
        )
    }
}

/**
 * Android hardware-backed Wi-Fi Network & LAN scanner.
 * Strictly scopes discovery to the currently connected authorized private Wi-Fi subnet,
 * never manufactures fake hosts or MAC addresses, and cleans up callbacks and MulticastLocks reliably.
 */
class WifiLiveScanner(private val context: Context) {

    @Volatile
    private var latestCallbackWifiInfo: WifiInfo? = null

    @Volatile
    private var registeredCallback: ConnectivityManager.NetworkCallback? = null

    fun startObservingWifiCapabilities(onChanged: () -> Unit) {
        if (registeredCallback != null) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        val cb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    latestCallbackWifiInfo = caps.transportInfo as? WifiInfo
                    onChanged()
                }
                override fun onLost(network: Network) {
                    latestCallbackWifiInfo = null
                    onChanged()
                }
            }
        } else {
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    @Suppress("DEPRECATION")
                    latestCallbackWifiInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        caps.transportInfo as? WifiInfo
                    } else null
                    onChanged()
                }
                override fun onLost(network: Network) {
                    latestCallbackWifiInfo = null
                    onChanged()
                }
            }
        }
        try {
            cm.registerNetworkCallback(request, cb)
            registeredCallback = cb
        } catch (_: Exception) {
        }
    }

    fun release() {
        val cb = registeredCallback ?: return
        registeredCallback = null
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        try {
            cm.unregisterNetworkCallback(cb)
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun inspectWifiNetwork(): WifiNetworkSnapshot {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val hasLocationPerm = hasFine || hasCoarse
        val hasNearby = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) ==
                PackageManager.PERMISSION_GRANTED
        } else true
        val isLocationOn = isSystemLocationEnabled()

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(activeNetwork)
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val linkProps = cm?.getLinkProperties(activeNetwork)

        if (!isWifi) {
            return WifiNetworkSnapshot(
                isConnectedToWifi = false,
                ssid = null,
                ssidStatusNote = "Not connected to Wi-Fi. Connect to an authorized Wi-Fi network to scan LAN devices.",
                hasLocationPermission = hasLocationPerm,
                isLocationEnabled = isLocationOn,
                hasNearbyWifiPermission = hasNearby,
                limitations = listOf(
                    "Active transport is not Wi-Fi (or device is offline).",
                    "Cellular and external networks are never scanned for privacy and authorization safety."
                )
            )
        }

        val ipv4Link = linkProps?.linkAddresses?.firstOrNull {
            it.address is Inet4Address && !it.address.isLoopbackAddress
        }
        val localIp = ipv4Link?.address?.hostAddress
        val prefixLen = ipv4Link?.prefixLength ?: 24
        val cidr = WifiScannerLogic.computeSubnetCidr(localIp, prefixLen)
        val gatewayIp = resolveGatewayIp(linkProps)

        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val capWifi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (caps.transportInfo as? WifiInfo) ?: latestCallbackWifiInfo
        } else null
        val fallbackWifi = try {
            wifiManager?.connectionInfo
        } catch (_: Exception) {
            null
        }
        val wifiInfo = capWifi ?: fallbackWifi

        val rawRssi = wifiInfo?.rssi?.takeIf { it > -127 && it < 0 }
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                caps.signalStrength.takeIf { it > -127 && it < 0 }
            } else null

        val rawSsid = wifiInfo?.ssid?.trim()?.trim('"')
        val cleanSsid = rawSsid?.takeIf {
            it.isNotBlank() &&
                !it.equals("<unknown ssid>", ignoreCase = true) &&
                !it.equals("0x", ignoreCase = true)
        }
        val ssidNote = when {
            cleanSsid != null -> "Verified connected Wi-Fi SSID"
            !hasLocationPerm -> "SSID hidden by Android OS — grant foreground Location permission to display network name"
            !isLocationOn -> "SSID hidden by Android OS — enable system Location toggle to reveal Wi-Fi name"
            else -> "SSID unavailable from Android connectivity service"
        }
        val rawBssid = wifiInfo?.bssid?.takeIf {
            it.isNotBlank() && it != "02:00:00:00:00:00"
        }
        val freq = wifiInfo?.frequency?.takeIf { it > 0 }
        val linkSpeed = wifiInfo?.linkSpeed?.takeIf { it > 0 }
        val securityLabel = resolveSecurityTypeLabel(wifiInfo)

        val limitations = buildList {
            if (cleanSsid == null) {
                add(ssidNote)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add("Android 11+ (API 30+) blocks reading neighbor ARP/MAC tables for privacy; MAC is shown only when exposed via router BSSID or peer protocol headers.")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNearby) {
                add("NEARBY_WIFI_DEVICES permission is not granted yet; mDNS Wi-Fi discovery may be restricted.")
            }
            add("Scanning is strictly limited to the local authorized /24 subnet; router AP isolation or host firewalls may conceal sleeping devices.")
        }

        return WifiNetworkSnapshot(
            isConnectedToWifi = true,
            ssid = cleanSsid,
            ssidStatusNote = ssidNote,
            bssid = rawBssid,
            gatewayIp = gatewayIp,
            localIp = localIp,
            subnetCidr = cidr,
            prefixLength = prefixLen,
            signalDbm = rawRssi,
            signalBars = WifiScannerLogic.rssiToSignalBars(rawRssi),
            signalLabel = WifiScannerLogic.rssiToDescription(rawRssi),
            frequencyMhz = freq,
            linkSpeedMbps = linkSpeed,
            securityTypeLabel = securityLabel,
            hasLocationPermission = hasLocationPerm,
            isLocationEnabled = isLocationOn,
            hasNearbyWifiPermission = hasNearby,
            limitations = limitations
        )
    }

    private fun resolveSecurityTypeLabel(wifiInfo: WifiInfo?): String {
        if (wifiInfo == null) return "Unavailable (OS restricted)"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return "Unavailable (Android 12+ required)"
        return when (wifiInfo.currentSecurityType) {
            WifiInfo.SECURITY_TYPE_OPEN -> "Open (Unencrypted)"
            WifiInfo.SECURITY_TYPE_WEP -> "WEP (Legacy)"
            WifiInfo.SECURITY_TYPE_PSK -> "WPA2 / WPA3 Personal"
            WifiInfo.SECURITY_TYPE_EAP -> "WPA2 Enterprise (EAP)"
            WifiInfo.SECURITY_TYPE_SAE -> "WPA3 Personal (SAE)"
            WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT -> "WPA3 Enterprise 192-bit"
            WifiInfo.SECURITY_TYPE_OWE -> "Enhanced Open (OWE)"
            WifiInfo.SECURITY_TYPE_WAPI_PSK -> "WAPI PSK"
            WifiInfo.SECURITY_TYPE_WAPI_CERT -> "WAPI Cert"
            WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE -> "WPA3 Enterprise"
            else -> "Unavailable (OS restricted)"
        }
    }

    private fun resolveGatewayIp(linkProperties: LinkProperties?): String? {
        if (linkProperties == null) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            linkProperties.dhcpServerAddress?.hostAddress?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return linkProperties.routes
            .firstOrNull { route ->
                val gw = route.gateway
                route.isDefaultRoute && gw is Inet4Address && !gw.isAnyLocalAddress
            }
            ?.gateway
            ?.hostAddress
    }

    @Suppress("DEPRECATION")
    private fun isSystemLocationEnabled(): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try { lm?.isLocationEnabled == true } catch (_: Exception) { false }
        } else {
            try {
                Settings.Secure.getInt(context.contentResolver, Settings.Secure.LOCATION_MODE, 0) !=
                    Settings.Secure.LOCATION_MODE_OFF
            } catch (_: Exception) {
                false
            }
        }
    }

    /**
     * Performs a real, cooperative LAN scan over the connected authorized Wi-Fi network:
     * 1) Captures Wi-Fi snapshot & Gateway metadata
     * 2) Runs mDNS (NsdManager) + SSDP UPnP multicast probes
     * 3) Bounded parallel IPv4 /24 private-subnet reachability + ecosystem service port probes
     */
    suspend fun scanConnectedWifi(
        previousDevices: List<WifiLiveDevice>,
        previousNetwork: WifiNetworkSnapshot,
        onProgress: (Float, String) -> Unit
    ): Pair<WifiNetworkSnapshot, List<WifiLiveDevice>> = withContext(Dispatchers.IO) {
        onProgress(0.05f, "Inspecting active Wi-Fi interface and permissions…")
        val snapshot = inspectWifiNetwork()
        val nowMs = System.currentTimeMillis()
        val sameNetwork = WifiScannerLogic.isSameWifiNetwork(
            prevBssid = previousNetwork.bssid,
            prevSsid = previousNetwork.ssid,
            prevGatewayIp = previousNetwork.gatewayIp,
            prevSubnetCidr = previousNetwork.subnetCidr,
            curr = snapshot
        )

        if (!snapshot.isConnectedToWifi || !WifiScannerLogic.isPrivateLanIpv4(snapshot.localIp)) {
            val offlineUpdated = if (sameNetwork) {
                previousDevices.map { it.copy(status = WifiDeviceStatus.OFFLINE, latencyMs = null) }
            } else emptyList()
            val reason = if (!snapshot.isConnectedToWifi) {
                "Wi-Fi disconnected. Connect to an authorized Wi-Fi network to scan."
            } else {
                "Active Wi-Fi address (${snapshot.localIp ?: "unknown"}) is not a private LAN subnet."
            }
            onProgress(1f, reason)
            return@withContext snapshot to offlineUpdated
        }

        val observed = mutableListOf<ObservedLanHost>()

        // Gateway record when router BSSID / IP is known
        snapshot.gatewayIp?.let { gw ->
            observed.add(
                ObservedLanHost(
                    ipAddress = gw,
                    displayName = "Wi-Fi Gateway Router",
                    macAddress = snapshot.bssid,
                    discoverySources = listOf("Android LinkProperties"),
                    isReachable = true
                )
            )
        }

        onProgress(0.18f, "Scanning mDNS & UPnP SSDP services…")
        val multicastLock = acquireMulticastLock("aior_wifi_live_scan")
        try {
            coroutineScope {
                val mdnsJob = async { discoverMdnsHosts() }
                val ssdpJob = async { discoverSsdpHosts() }
                observed.addAll(mdnsJob.await())
                observed.addAll(ssdpJob.await())
            }
        } finally {
            releaseMulticastLock(multicastLock)
        }

        val targets = WifiScannerLogic.buildBoundedIpv4ScanTargets(
            localIp = snapshot.localIp,
            prefixLength = snapshot.prefixLength,
            gatewayIp = snapshot.gatewayIp
        )
        if (targets.isEmpty()) {
            onProgress(1f, "Scan complete.")
            val merged = WifiScannerLogic.mergeScanResults(
                previous = previousDevices,
                observed = observed,
                gatewayIp = snapshot.gatewayIp,
                scanTimestampMs = nowMs,
                sameSubnetAsBefore = sameNetwork
            )
            return@withContext snapshot to merged
        }

        onProgress(0.32f, "Probing ${targets.size} addresses in ${snapshot.subnetCidr ?: "local subnet"}…")
        val semaphore = Semaphore(32)
        val completed = AtomicInteger(0)
        val total = targets.size

        val probedHosts = coroutineScope {
            targets.map { ip ->
                async {
                    semaphore.withPermit {
                        ensureActive()
                        val res = probeSingleHost(ip)
                        val done = completed.incrementAndGet()
                        if (done % 16 == 0 || done == total) {
                            val pct = 0.32f + (done.toFloat() / total.toFloat()) * 0.65f
                            onProgress(pct.coerceIn(0.32f, 0.97f), "Scanning local hosts ($done/$total)…")
                        }
                        res
                    }
                }
            }.awaitAll().filterNotNull()
        }

        observed.addAll(probedHosts)
        val finalList = WifiScannerLogic.mergeScanResults(
            previous = previousDevices,
            observed = observed,
            gatewayIp = snapshot.gatewayIp,
            scanTimestampMs = nowMs,
            sameSubnetAsBefore = sameNetwork
        )
        val onlineCount = finalList.count { it.status == WifiDeviceStatus.ONLINE }
        onProgress(1f, "Scan complete: $onlineCount online host(s) detected on ${snapshot.subnetCidr}.")
        snapshot to finalList
    }

    @Suppress("DEPRECATION")
    private suspend fun discoverMdnsHosts(): List<ObservedLanHost> = withContext(Dispatchers.IO) {
        val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return@withContext emptyList()
        val serviceTypes = listOf(
            "_allinoneremote._tcp.",
            "_http._tcp.",
            "_googlecast._tcp.",
            "_airplay._tcp.",
            "_ipp._tcp."
        )
        val collected = mutableListOf<ObservedLanHost>()
        val listeners = mutableListOf<NsdManager.DiscoveryListener>()
        try {
            serviceTypes.forEach { stype ->
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(serviceType: String) {}
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                    override fun onDiscoveryStopped(serviceType: String) {}
                    override fun onServiceLost(service: NsdServiceInfo) {}
                    override fun onServiceFound(service: NsdServiceInfo) {
                        try {
                            nsd.resolveService(service, object : NsdManager.ResolveListener {
                                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                                override fun onServiceResolved(info: NsdServiceInfo) {
                                    val hostIp = (info.host as? Inet4Address)?.hostAddress
                                        ?: info.host?.hostAddress?.takeIf { !it.contains(':') }
                                        ?: return
                                    val port = info.port.takeIf { it > 0 }
                                    synchronized(collected) {
                                        collected.add(
                                            ObservedLanHost(
                                                ipAddress = hostIp,
                                                hostName = info.host?.canonicalHostName?.takeIf { it != hostIp },
                                                displayName = info.serviceName,
                                                detectedServices = listOf("${info.serviceType}:${port ?: 0}"),
                                                openPorts = listOfNotNull(port),
                                                discoverySources = listOf("mDNS"),
                                                isReachable = true
                                            )
                                        )
                                    }
                                }
                            })
                        } catch (_: Exception) {
                        }
                    }
                }
                listeners.add(listener)
                try {
                    nsd.discoverServices(stype, NsdManager.PROTOCOL_DNS_SD, listener)
                } catch (_: Exception) {
                }
            }
            delay(1_100L)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        } finally {
            listeners.forEach { l ->
                try { nsd.stopServiceDiscovery(l) } catch (_: Exception) {}
            }
        }
        collected.toList()
    }

    private suspend fun discoverSsdpHosts(): List<ObservedLanHost> = withContext(Dispatchers.IO) {
        val found = mutableListOf<ObservedLanHost>()
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket()
            socket.soTimeout = 450
            val group = InetAddress.getByName("239.255.255.250")
            val query = ("M-SEARCH * HTTP/1.1\r\n" +
                "HOST: 239.255.255.250:1900\r\n" +
                "MAN: \"ssdp:discover\"\r\n" +
                "MX: 1\r\n" +
                "ST: ssdp:all\r\n\r\n").toByteArray(Charsets.UTF_8)
            socket.send(DatagramPacket(query, query.size, group, 1900))
            val endAt = System.currentTimeMillis() + 1_100L
            val buf = ByteArray(2048)
            while (System.currentTimeMillis() < endAt) {
                try {
                    val resp = DatagramPacket(buf, buf.size)
                    socket.receive(resp)
                    val ip = (resp.address as? Inet4Address)?.hostAddress ?: continue
                    val body = String(resp.data, 0, resp.length, Charsets.UTF_8)
                    val server = body.lineSequence()
                        .firstOrNull { it.startsWith("SERVER:", ignoreCase = true) }
                        ?.substringAfter(":")?.trim()
                    val st = body.lineSequence()
                        .firstOrNull { it.startsWith("ST:", ignoreCase = true) }
                        ?.substringAfter(":")?.trim()
                    found.add(
                        ObservedLanHost(
                            ipAddress = ip,
                            displayName = server?.substringBefore("/")?.trim()?.takeIf { it.isNotBlank() },
                            serverBanner = server,
                            detectedServices = listOfNotNull("UPnP/SSDP", st),
                            openPorts = listOfNotNull(resp.port.takeIf { it > 0 }),
                            discoverySources = listOf("SSDP"),
                            isReachable = true
                        )
                    )
                } catch (_: Exception) {
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        } finally {
            socket?.close()
        }
        found
    }

    private fun probeSingleHost(ip: String): ObservedLanHost? {
        val startMs = System.currentTimeMillis()
        val addr = try { InetAddress.getByName(ip) } catch (_: Exception) { return null }
        val reachable = try { addr.isReachable(180) } catch (_: Exception) { false }

        val portsToCheck = intArrayOf(8443, 8444, 443, 80, 8008, 9100, 445, 554)
        val openPorts = mutableListOf<Int>()
        for (port in portsToCheck) {
            if (isTcpPortOpen(ip, port, timeoutMs = 150)) {
                openPorts.add(port)
            }
        }
        if (!reachable && openPorts.isEmpty()) return null

        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val resolvedName = try {
            addr.canonicalHostName.takeIf { !it.isNullOrBlank() && it != ip }
        } catch (_: Exception) {
            null
        }
        val services = openPorts.map { port ->
            when (port) {
                8443 -> "WSS Windows Receiver (:8443)"
                8444 -> "HTTPS Web Dashboard (:8444)"
                443 -> "HTTPS (:443)"
                80 -> "HTTP (:80)"
                8008 -> "Cast/Media (:8008)"
                9100 -> "RAW Print (:9100)"
                445 -> "SMB File Share (:445)"
                554 -> "RTSP Stream (:554)"
                else -> "TCP (:$port)"
            }
        }
        return ObservedLanHost(
            ipAddress = ip,
            hostName = resolvedName,
            detectedServices = services,
            openPorts = openPorts,
            discoverySources = listOf(if (reachable) "LAN Reachable" else "TCP Port Probe"),
            isReachable = true,
            latencyMs = latency
        )
    }

    private fun isTcpPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(ip, port), timeoutMs)
        }
        true
    } catch (_: Exception) {
        false
    }

    private fun acquireMulticastLock(tag: String): WifiManager.MulticastLock? = try {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wm?.createMulticastLock(tag)?.apply {
            setReferenceCounted(false)
            acquire()
        }
    } catch (_: Exception) {
        null
    }

    private fun releaseMulticastLock(lock: WifiManager.MulticastLock?) {
        try {
            if (lock?.isHeld == true) lock.release()
        } catch (_: Exception) {
        }
    }
}
