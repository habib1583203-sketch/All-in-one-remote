package com.example.engine

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.ConsumerIrManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.example.data.model.CommandStatus
import com.example.data.model.DiscoveredDevice
import com.example.data.model.HardwareCapabilities
import com.example.data.model.PeerRole
import com.example.data.model.ProtocolType
import com.example.security.SecurityCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Real Android native connectivity, hardware inspection, and signed WebSocket envelope adapters.
 * Never fabricates discovered devices or fake hardware acknowledgments.
 */
class ProtocolAdapters(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .writeTimeout(2500, TimeUnit.MILLISECONDS)
        .build()

    fun inspectHardware(): HardwareCapabilities {
        val irManager = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
        val hasIr = try {
            irManager?.hasIrEmitter() == true
        } catch (_: Exception) {
            false
        }

        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val btAdapter = btManager?.adapter
        val hasBt = btAdapter != null
        val btEnabled = try {
            btAdapter?.isEnabled == true
        } catch (_: SecurityException) {
            false
        }
        val hasBle = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)

        val conn = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = conn?.activeNetwork
        val caps = conn?.getNetworkCapabilities(network)
        val hasWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val isOnline = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        val hasMic = context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
        val hasSpeech = try {
            SpeechRecognizer.isRecognitionAvailable(context)
        } catch (_: Exception) {
            false
        }

        return HardwareCapabilities(
            hasIrEmitter = hasIr,
            hasBluetooth = hasBt,
            isBluetoothEnabled = btEnabled,
            hasBle = hasBle,
            hasWifi = hasWifi,
            isOnline = isOnline,
            hasMicrophone = hasMic,
            hasSpeechRecognizer = hasSpeech,
            sdkInt = Build.VERSION.SDK_INT
        )
    }

    /**
     * Real Android ConsumerIrManager pulse transmitter (38kHz NEC-style frame).
     */
    fun transmitIrCommand(action: String): Pair<Boolean, String> {
        val irManager = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
            ?: return false to "Android ConsumerIrManager service unavailable on this device."
        if (!irManager.hasIrEmitter()) {
            return false to "No built-in IR blaster detected. Attach an external USB-C or Wi-Fi IR bridge."
        }
        return try {
            val codeByte = (action.hashCode() and 0xFF)
            val pattern = buildNecPattern(address = 0x04, command = codeByte)
            irManager.transmit(38_000, pattern)
            true to "IR 38kHz pulse transmitted (one-way; target cannot confirm receipt)."
        } catch (e: Exception) {
            false to "IR transmit error: ${e.localizedMessage ?: "Unknown failure"}"
        }
    }

    private fun buildNecPattern(address: Int, command: Int): IntArray {
        val pulses = mutableListOf(9000, 4500)
        val bytes = intArrayOf(address and 0xFF, (address.inv()) and 0xFF, command and 0xFF, (command.inv()) and 0xFF)
        for (b in bytes) {
            for (bit in 0..7) {
                pulses.add(560)
                pulses.add(if (((b shr bit) and 1) == 1) 1690 else 560)
            }
        }
        pulses.add(560)
        return pulses.toIntArray()
    }

    /**
     * Real Android NsdManager (mDNS / DNS-SD) discovery WITH service endpoint resolution.
     */
    @Suppress("DEPRECATION")
    suspend fun discoverWifiMdns(timeoutMs: Long = 3_000L): Pair<List<DiscoveredDevice>, String> =
        withContext(Dispatchers.IO) {
            val found = mutableListOf<DiscoveredDevice>()
            val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
                ?: return@withContext emptyList<DiscoveredDevice>() to "NsdManager unavailable."

            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onServiceLost(service: NsdServiceInfo) {}
                override fun onServiceFound(service: NsdServiceInfo) {
                    val role = if (service.serviceType.contains("allinoneremote")) {
                        PeerRole.WINDOWS_RECEIVER
                    } else {
                        PeerRole.APPLIANCE
                    }
                    try {
                        nsd.resolveService(service, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                                addDiscovered(info, role, "${info.serviceType} (unresolved)")
                            }
                            override fun onServiceResolved(info: NsdServiceInfo) {
                                val host = info.host?.hostAddress
                                val endpoint = if (!host.isNullOrBlank() && info.port > 0) "$host:${info.port}" else info.serviceType
                                addDiscovered(info, role, endpoint)
                            }
                        })
                    } catch (_: Exception) {
                        addDiscovered(service, role, service.serviceType)
                    }
                }

                private fun addDiscovered(service: NsdServiceInfo, role: PeerRole, endpoint: String) {
                    synchronized(found) {
                        val id = "mdns_${service.serviceName}_${service.serviceType}"
                        if (found.none { it.id == id }) {
                            found.add(
                                DiscoveredDevice(
                                    id = id,
                                    name = service.serviceName,
                                    protocol = ProtocolType.WIFI_MDNS,
                                    address = endpoint,
                                    port = service.port.takeIf { it > 0 },
                                    role = role,
                                    detail = "Resolved via mDNS; explicit pairing approval required."
                                )
                            )
                        }
                    }
                }
            }

            val multicastLock = acquireMulticastLock("aior_mdns_scan")
            try {
                nsd.discoverServices("_allinoneremote._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
                delay(timeoutMs)
            } catch (e: Exception) {
                return@withContext emptyList<DiscoveredDevice>() to
                    "mDNS scan stopped: ${e.localizedMessage ?: "Permission or Wi-Fi unavailable"}"
            } finally {
                try {
                    nsd.stopServiceDiscovery(listener)
                } catch (_: Exception) {
                }
                releaseMulticastLock(multicastLock)
            }

            val summary = if (found.isEmpty()) {
                "mDNS scan completed: 0 compatible services replied on LAN."
            } else {
                "Found ${found.size} resolved LAN service(s). Verify identity before pairing."
            }
            found.toList() to summary
        }

    /**
     * Real SSDP (UPnP M-SEARCH) UDP multicast probe.
     */
    suspend fun discoverSsdp(timeoutMs: Long = 1_800L): Pair<List<DiscoveredDevice>, String> =
        withContext(Dispatchers.IO) {
            val found = mutableListOf<DiscoveredDevice>()
            val multicastLock = acquireMulticastLock("aior_ssdp_scan")
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket()
                socket.soTimeout = 700
                val group = InetAddress.getByName("239.255.255.250")
                val query = buildString {
                    append("M-SEARCH * HTTP/1.1\r\n")
                    append("HOST: 239.255.255.250:1900\r\n")
                    append("MAN: \"ssdp:discover\"\r\n")
                    append("MX: 1\r\n")
                    append("ST: ssdp:all\r\n\r\n")
                }.toByteArray(Charsets.UTF_8)
                socket.send(DatagramPacket(query, query.size, group, 1900))

                val endAt = System.currentTimeMillis() + timeoutMs
                val buffer = ByteArray(2048)
                while (System.currentTimeMillis() < endAt) {
                    try {
                        val resp = DatagramPacket(buffer, buffer.size)
                        socket.receive(resp)
                        val ip = resp.address.hostAddress ?: continue
                        val body = String(resp.data, 0, resp.length, Charsets.UTF_8)
                        val serverLine = body.lineSequence()
                            .firstOrNull { it.startsWith("SERVER:", ignoreCase = true) }
                            ?.substringAfter(":")?.trim() ?: "UPnP Device"
                        val id = "ssdp_$ip"
                        if (found.none { it.id == id }) {
                            found.add(
                                DiscoveredDevice(
                                    id = id,
                                    name = serverLine.take(36),
                                    protocol = ProtocolType.SSDP_UPNP,
                                    address = "$ip:${resp.port}",
                                    port = resp.port,
                                    detail = "UPnP responder (authorization required)"
                                )
                            )
                        }
                    } catch (_: Exception) {
                    }
                }
            } catch (e: Exception) {
                return@withContext emptyList<DiscoveredDevice>() to
                    "SSDP probe unavailable: ${e.localizedMessage ?: "Network blocked"}"
            } finally {
                socket?.close()
                releaseMulticastLock(multicastLock)
            }

            val note = if (found.isEmpty()) {
                "SSDP scan completed: 0 UPnP devices responded."
            } else {
                "SSDP found ${found.size} responder(s)."
            }
            found to note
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

    /**
     * Real Bluetooth LE scanner (API 31+ requires BLUETOOTH_SCAN).
     */
    @SuppressLint("MissingPermission")
    suspend fun discoverBle(timeoutMs: Long = 2_500L): Pair<List<DiscoveredDevice>, String> =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val scanOk = ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.BLUETOOTH_SCAN
                ) == PackageManager.PERMISSION_GRANTED
                if (!scanOk) {
                    return@withContext emptyList<DiscoveredDevice>() to
                        "BLUETOOTH_SCAN permission is required for BLE discovery."
                }
            }
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = btManager?.adapter
                ?: return@withContext emptyList<DiscoveredDevice>() to "No Bluetooth hardware present."
            if (!adapter.isEnabled) {
                return@withContext emptyList<DiscoveredDevice>() to "Bluetooth is disabled."
            }
            val scanner = adapter.bluetoothLeScanner
                ?: return@withContext emptyList<DiscoveredDevice>() to "BLE scanner unavailable."

            val found = mutableListOf<DiscoveredDevice>()
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val dev = result.device ?: return
                    val addr = dev.address ?: return
                    val name = try { dev.name } catch (_: SecurityException) { null } ?: "BLE Device"
                    synchronized(found) {
                        val id = "ble_$addr"
                        if (found.none { it.id == id }) {
                            found.add(
                                DiscoveredDevice(
                                    id = id,
                                    name = name,
                                    protocol = ProtocolType.BLE,
                                    address = addr,
                                    detail = "RSSI ${result.rssi} dBm • Requires explicit pairing"
                                )
                            )
                        }
                    }
                }
            }
            try {
                scanner.startScan(callback)
                delay(timeoutMs)
            } catch (e: Exception) {
                return@withContext emptyList<DiscoveredDevice>() to
                    "BLE scan failed: ${e.localizedMessage ?: "Permission or OS limit"}"
            } finally {
                try {
                    scanner.stopScan(callback)
                } catch (_: Exception) {
                }
            }
            val summary = if (found.isEmpty()) "BLE scan completed: 0 nearby advertisers." else "Found ${found.size} BLE device(s)."
            found.toList() to summary
        }

    /**
     * Reads OS-bonded Bluetooth devices when BLUETOOTH_CONNECT is granted.
     */
    @SuppressLint("MissingPermission")
    fun listBondedBluetooth(): Pair<List<DiscoveredDevice>, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val granted = ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return emptyList<DiscoveredDevice>() to
                    "Bluetooth Connect permission is required to inspect paired Bluetooth devices."
            }
        }
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
            ?: return emptyList<DiscoveredDevice>() to "No Bluetooth radio on this device."
        if (!adapter.isEnabled) {
            return emptyList<DiscoveredDevice>() to "Bluetooth is currently turned off."
        }
        return try {
            val devices = adapter.bondedDevices.orEmpty().map { bt ->
                DiscoveredDevice(
                    id = "bt_${bt.address}",
                    name = bt.name ?: "Bluetooth Device",
                    protocol = ProtocolType.BLUETOOTH,
                    address = bt.address,
                    detail = "OS-bonded Bluetooth device"
                )
            }
            val msg = if (devices.isEmpty()) {
                "No OS-bonded Bluetooth devices found."
            } else {
                "Found ${devices.size} OS-bonded Bluetooth device(s)."
            }
            devices to msg
        } catch (_: SecurityException) {
            emptyList<DiscoveredDevice>() to "Bluetooth permission denied by OS."
        }
    }

    /**
     * Transmits an authenticated HMAC-SHA256 JSON message envelope matching
     * /shared-contracts/protocol-v1.schema.json over encrypted WebSocket (wss://).
     */
    suspend fun sendSignedEnvelope(
        hostPort: String,
        sessionId: String,
        hmacSecret: String,
        commandId: String,
        targetDeviceId: String,
        action: String,
        parameter: String,
        requiredScope: String,
        requiresConfirmation: Boolean,
        timeoutMs: Long = 3_000L
    ): Pair<CommandStatus, String> = withContext(Dispatchers.IO) {
        val payloadObj = JSONObject().apply {
            put("commandId", commandId)
            put("targetDeviceId", targetDeviceId)
            put("action", action)
            put("parameters", JSONObject().apply {
                if (parameter.isNotBlank()) put("value", parameter)
            })
            put("requiredScope", requiredScope)
            put("requiresConfirmation", requiresConfirmation)
            put("status", CommandStatus.SUBMITTED.name)
            put("errorCode", JSONObject.NULL)
            put("errorMessage", JSONObject.NULL)
        }
        val payloadString = payloadObj.toString()
        val signature = SecurityCrypto.hmacSha256Base64(payloadString, hmacSecret)
        val isoUtc = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())

        val envelope = JSONObject().apply {
            put("protocolVersion", "1.0.0")
            put("messageId", UUID.randomUUID().toString())
            put("sessionId", sessionId)
            put("timestampUtc", isoUtc)
            put("senderId", "android_main")
            put("type", "COMMAND_REQUEST")
            put("payload", payloadObj)
            put("signature", signature)
        }.toString()

        val trimmedHostPort = hostPort.trim()
        if (!isValidHostPort(trimmedHostPort)) {
            return@withContext CommandStatus.ACTION_FAILED to
                "Invalid peer endpoint '$hostPort' (expected host:port)."
        }
        val wsUrl = "wss://$trimmedHostPort/v1/session"
        val request = Request.Builder().url(wsUrl).build()

        val result = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Pair<CommandStatus, String>> { cont ->
                val ws = httpClient.newWebSocket(request, object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        webSocket.send(envelope)
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        try {
                            val (ok, st, msg) = verifyPeerResponse(text, sessionId, hmacSecret)
                            if (cont.isActive) {
                                cont.resume(if (ok) st to msg else CommandStatus.ACTION_FAILED to msg)
                            }
                        } catch (_: Exception) {
                            if (cont.isActive) {
                                cont.resume(CommandStatus.ACTION_FAILED to "Invalid JSON response from peer.")
                            }
                        } finally {
                            webSocket.close(1000, "done")
                        }
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        if (cont.isActive) {
                            cont.resume(
                                CommandStatus.ACTION_FAILED to
                                    "WSS connection failed (${t.localizedMessage ?: "TLS/host unreachable"})."
                            )
                        }
                    }
                })
                cont.invokeOnCancellation { ws.cancel() }
            }
        }
        result ?: (CommandStatus.ACTION_FAILED to "Timed out waiting for peer acknowledgment at $wsUrl.")
    }

    companion object {
        /**
         * Verifies a signed protocol-v1.0.0 peer reply using the exact raw JSON slice of "payload"
         * so key ordering differences between Kotlin/C#/JS serializers cannot break HMAC verification.
         */
        internal fun verifyPeerResponse(
            rawEnvelopeJson: String,
            expectedSessionId: String,
            hmacSecret: String
        ): Triple<Boolean, CommandStatus, String> {
            val resp = JSONObject(rawEnvelopeJson)
            val version = resp.optString("protocolVersion", "")
            if (version != "1.0.0") {
                return Triple(false, CommandStatus.ACTION_FAILED, "Unsupported peer protocol version '$version'.")
            }
            val respSession = resp.optString("sessionId", "")
            if (respSession != expectedSessionId) {
                return Triple(false, CommandStatus.ACTION_FAILED, "Peer response sessionId mismatch.")
            }
            val rawPayload = extractRawJsonObjectField(rawEnvelopeJson, "payload")
                ?: return Triple(false, CommandStatus.ACTION_FAILED, "Missing payload object in peer response.")
            val providedSig = resp.optString("signature", "")
            if (!SecurityCrypto.verifyHmacSha256Base64(rawPayload, hmacSecret, providedSig)) {
                return Triple(false, CommandStatus.ACTION_FAILED, "Rejected peer response with invalid HMAC signature.")
            }
            val p = JSONObject(rawPayload)
            val stStr = p.optString("status", CommandStatus.ACKNOWLEDGED.name)
            val st = CommandStatus.entries.firstOrNull { it.name == stStr } ?: CommandStatus.ACKNOWLEDGED
            val errMsg = p.optString("errorMessage").takeIf { it.isNotBlank() && it != "null" }
            return Triple(true, st, errMsg ?: "Verified peer reply: ${st.displayLabel}.")
        }

        private val HOST_PORT_REGEX = Regex("^[a-zA-Z0-9.-]+:([0-9]{1,5})$")

        internal fun isValidHostPort(hostPort: String): Boolean {
            val trimmed = hostPort.trim()
            val match = HOST_PORT_REGEX.matchEntire(trimmed) ?: return false
            val port = match.groupValues[1].toIntOrNull() ?: return false
            return port in 1..65535 && !trimmed.contains("..")
        }

        /**
         * Extracts the exact raw JSON object text for a TOP-LEVEL key (depth 1 only) without
         * re-serializing it, preventing nested string matches from spoofing the payload slice.
         */
        internal fun extractRawJsonObjectField(json: String, fieldName: String): String? {
            var i = 0
            while (i < json.length && json[i].isWhitespace()) i++
            if (i >= json.length || json[i] != '{') return null
            i++
            while (i < json.length) {
                while (i < json.length && (json[i].isWhitespace() || json[i] == ',')) i++
                if (i >= json.length || json[i] == '}') return null
                if (json[i] != '"') return null
                val keyStart = i + 1
                var keyEnd = keyStart
                var escaped = false
                while (keyEnd < json.length) {
                    val ch = json[keyEnd]
                    if (escaped) escaped = false
                    else if (ch == '\\') escaped = true
                    else if (ch == '"') break
                    keyEnd++
                }
                if (keyEnd >= json.length) return null
                val key = json.substring(keyStart, keyEnd)
                i = keyEnd + 1
                while (i < json.length && json[i].isWhitespace()) i++
                if (i >= json.length || json[i] != ':') return null
                i++
                while (i < json.length && json[i].isWhitespace()) i++
                if (i >= json.length) return null
                if (json[i] == '{') {
                    val objStart = i
                    val objEnd = findMatchingBrace(json, i) ?: return null
                    if (key == fieldName) return json.substring(objStart, objEnd + 1)
                    i = objEnd + 1
                } else {
                    i = skipJsonValue(json, i) ?: return null
                }
            }
            return null
        }

        private fun findMatchingBrace(json: String, openIdx: Int): Int? {
            var depth = 0
            var inString = false
            var escaped = false
            for (pos in openIdx until json.length) {
                val ch = json[pos]
                if (escaped) escaped = false
                else if (ch == '\\' && inString) escaped = true
                else if (ch == '"') inString = !inString
                else if (!inString) {
                    if (ch == '{') depth++
                    else if (ch == '}') {
                        depth--
                        if (depth == 0) return pos
                    }
                }
            }
            return null
        }

        private fun skipJsonValue(json: String, startIdx: Int): Int? {
            val ch = json[startIdx]
            if (ch == '"') {
                var pos = startIdx + 1
                var escaped = false
                while (pos < json.length) {
                    val c = json[pos]
                    if (escaped) escaped = false
                    else if (c == '\\') escaped = true
                    else if (c == '"') return pos + 1
                    pos++
                }
                return null
            }
            if (ch == '[') {
                var depth = 0
                var inString = false
                var escaped = false
                for (pos in startIdx until json.length) {
                    val c = json[pos]
                    if (escaped) escaped = false
                    else if (c == '\\' && inString) escaped = true
                    else if (c == '"') inString = !inString
                    else if (!inString) {
                        if (c == '[') depth++
                        else if (c == ']') {
                            depth--
                            if (depth == 0) return pos + 1
                        }
                    }
                }
                return null
            }
            var pos = startIdx
            while (pos < json.length && json[pos] != ',' && json[pos] != '}' && json[pos] != ']') pos++
            return pos
        }
    }

    suspend fun pingHost(host: String, port: Int, timeoutMs: Int = 1_200): Pair<Boolean, Long> =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), timeoutMs)
                }
                true to (System.currentTimeMillis() - start)
            } catch (_: Exception) {
                false to (System.currentTimeMillis() - start)
            }
        }
}
