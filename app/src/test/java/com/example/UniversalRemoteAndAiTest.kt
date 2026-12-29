package com.example

import com.example.ai.AiToolEnvironment
import com.example.ai.AiToolOrchestrator
import com.example.data.local.DeviceEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.AiToolCall
import com.example.data.model.CompatibilityStatus
import com.example.data.model.DeviceControlType
import com.example.data.model.DeviceLiveStatus
import com.example.data.model.HardwareCapabilities
import com.example.data.model.ProtocolType
import com.example.data.model.WifiDeviceStatus
import com.example.data.model.WifiDeviceType
import com.example.data.model.WifiLiveDevice
import com.example.data.model.WifiNetworkSnapshot
import com.example.data.model.WifiScanState
import com.example.engine.DeviceControlClassifier
import com.example.engine.DeviceStatusResolver
import com.example.engine.SafeEndpointInspector
import com.example.engine.UniversalConnectionEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalRemoteAndAiTest {

    private val noIrHardware = HardwareCapabilities(
        hasIrEmitter = false,
        hasBluetooth = true,
        isBluetoothEnabled = true,
        hasBle = true,
        hasWifi = true,
        isOnline = true,
        hasMicrophone = true,
        hasSpeechRecognizer = true,
        sdkInt = 36
    )

    private val tvDevice = DeviceEntity(
        id = "dev_tv",
        homeId = "h1",
        roomId = "r1",
        profileId = "tv_samsung_tizen",
        name = "Living Room TV",
        brand = "Samsung",
        model = "QLED",
        category = "ENTERTAINMENT",
        protocol = ProtocolType.WIFI_MDNS.name,
        address = "192.168.1.25:8002",
        compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
        testingStatus = "UNIT_TESTED",
        supportedCommandsCsv = "POWER,VOL_UP,VOL_DOWN,MUTE,UP,DOWN,LEFT,RIGHT,OK,BACK,HOME",
        isOnline = true,
        isPaired = true,
        connectionState = "CONNECTED"
    )

    private val irFanDevice = DeviceEntity(
        id = "dev_fan",
        homeId = "h1",
        roomId = "r1",
        profileId = "fan_ceiling_ir",
        name = "Bedroom Ceiling Fan",
        brand = "Orient",
        model = "Inverter Fan",
        category = "CLIMATE",
        protocol = ProtocolType.INFRARED.name,
        address = "Local IR Blaster",
        compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
        testingStatus = "PENDING_HARDWARE",
        supportedCommandsCsv = "POWER,FAN_SPEED,TIMER,SWING",
        isOnline = false,
        isPaired = false,
        connectionState = "HW_CHECK_REQUIRED"
    )

    private val pcDevice = DeviceEntity(
        id = "dev_pc",
        homeId = "h1",
        roomId = "r1",
        profileId = "pc_windows_receiver",
        name = "Workstation PC",
        brand = "Windows",
        model = "Windows 11 Receiver",
        category = "OTHER",
        protocol = ProtocolType.WINDOWS_RECEIVER.name,
        address = "192.168.1.50:8443",
        compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
        testingStatus = "UNIT_TESTED",
        supportedCommandsCsv = "MOUSE_PAD,KEYBOARD_TEXT,LOCK_PC,VOL_UP,VOL_DOWN",
        isOnline = true,
        isPaired = false,
        connectionState = "AVAILABLE"
    )

    private val activeTvSession = TrustedSessionEntity(
        sessionId = "sess_1",
        deviceId = "dev_tv",
        peerName = "Living Room TV",
        peerRole = "appliance",
        certFingerprint = "AA:BB",
        scopesCsv = "media,volume",
        isTrusted = true,
        isActive = true,
        expiresAt = System.currentTimeMillis() + 60_000L
    )

    private val fakeScannedHost = WifiLiveDevice(
        id = "wifi_1",
        displayName = "Office PC",
        ipAddress = "192.168.1.50",
        macAddress = null,
        manufacturer = "Unknown (Vendor Hidden)",
        deviceType = WifiDeviceType.WINDOWS_RECEIVER,
        status = WifiDeviceStatus.ONLINE,
        openPorts = listOf(8443),
        detectedServices = listOf("api_token=secret123", "_allinone._tcp")
    )

    private fun testEnv(devices: List<DeviceEntity> = listOf(tvDevice, irFanDevice, pcDevice)) =
        object : AiToolEnvironment {
            var scanTriggered = false
            var pairingRequestedFor: String? = null
            var selectedId: String? = null
            override fun devices(): List<DeviceEntity> = devices
            override fun sessions(): List<TrustedSessionEntity> = listOf(activeTvSession)
            override fun hardware(): HardwareCapabilities = noIrHardware
            override fun wifiScanState(): WifiScanState = WifiScanState(
                network = WifiNetworkSnapshot(
                    isConnectedToWifi = true,
                    ssid = "StudioWiFi",
                    gatewayIp = "192.168.1.1",
                    localIp = "192.168.1.15",
                    subnetCidr = "192.168.1.0/24",
                    signalDbm = -58,
                    signalBars = 3,
                    signalLabel = "-58 dBm • Good",
                    securityTypeLabel = "WPA2 / WPA3 Personal"
                ),
                devices = listOf(fakeScannedHost)
            )
            override suspend fun triggerWifiScan(): WifiScanState {
                scanTriggered = true
                return wifiScanState()
            }
            override suspend fun requestDevicePairing(device: DeviceEntity): String {
                pairingRequestedFor = device.id
                return "PIN required"
            }
            override fun selectDevice(deviceId: String) {
                selectedId = deviceId
            }
        }

    @Test
    fun `device control classifier maps tv fan and pc accurately`() {
        assertEquals(DeviceControlType.SMART_TV, DeviceControlClassifier.classify(tvDevice))
        assertEquals(DeviceControlType.FAN, DeviceControlClassifier.classify(irFanDevice))
        assertEquals(DeviceControlType.DESKTOP_PC, DeviceControlClassifier.classify(pcDevice))
    }

    @Test
    fun `device status resolver enforces honest status labels`() {
        assertEquals(
            DeviceLiveStatus.CONTROL_READY,
            DeviceStatusResolver.resolve(tvDevice, noIrHardware, activeTvSession)
        )
        assertEquals(
            DeviceLiveStatus.CONNECTED,
            DeviceStatusResolver.resolve(tvDevice, noIrHardware, null)
        )
        assertEquals(
            DeviceLiveStatus.PERMISSION_REQUIRED,
            DeviceStatusResolver.resolve(irFanDevice, noIrHardware, null)
        )
        assertEquals(
            DeviceLiveStatus.COMPATIBLE,
            DeviceStatusResolver.resolve(irFanDevice, noIrHardware.copy(hasIrEmitter = true), null)
        )
        assertEquals(
            DeviceLiveStatus.AVAILABLE,
            DeviceStatusResolver.resolve(pcDevice, noIrHardware, null)
        )
    }

    @Test
    fun `safe endpoint inspector redacts credentials and preserves endpoint metadata`() {
        assertEquals(
            "[Redacted — sensitive credential omitted]",
            SafeEndpointInspector.sanitizeText("password=hunter2")
        )
        assertEquals(
            "[Redacted — sensitive credential omitted]",
            SafeEndpointInspector.sanitizeText("api_token=secret123")
        )
        val eps = SafeEndpointInspector.endpointsFor(fakeScannedHost)
        assertEquals(1, eps.size)
        assertEquals("wss://", eps.first().scheme)
        assertEquals("192.168.1.50:8443", eps.first().endpoint)
    }

    @Test
    fun `connection engine reports honest IR and vendor API requirements`() {
        val engine = UniversalConnectionEngine(noIrHardware)
        val irProvider = engine.providerFor(ProtocolType.INFRARED.name)
        assertFalse(irProvider.info.available)
        assertTrue(irProvider.info.statusLabel.contains("IR Hub", ignoreCase = true))

        val vendorProvider = engine.providerFor(ProtocolType.MANUFACTURER_API.name)
        assertFalse(vendorProvider.canAttemptConnection(tvDevice, noIrHardware))
    }

    @Test
    fun `ai tool orchestrator executes real wifi scan and reports unavailable mac honestly`() = runTest {
        val env = testEnv()
        val orchestrator = AiToolOrchestrator(env)
        val res = orchestrator.executeSingle(AiToolCall(id = "1", toolName = "scan_wifi"))
        assertTrue(res.succeeded)
        assertTrue(env.scanTriggered)
        assertTrue(res.summary.contains("StudioWiFi"))
        assertTrue(res.details.any { it.contains("MAC hidden") })
    }

    @Test
    fun `ai tool orchestrator requires confirmation for remote actions and blocks unsupported commands`() = runTest {
        val env = testEnv()
        val orchestrator = AiToolOrchestrator(env)

        val valid = orchestrator.executeSingle(
            AiToolCall(id = "1", toolName = "request_remote_action", target = "Living Room TV", action = "MUTE")
        )
        assertTrue(valid.succeeded)
        assertTrue(valid.requiresUserConfirmation)

        val invalid = orchestrator.executeSingle(
            AiToolCall(id = "2", toolName = "request_remote_action", target = "Bedroom Ceiling Fan", action = "CH_UP")
        )
        assertFalse(invalid.succeeded)
        assertTrue(invalid.summary.contains("not supported", ignoreCase = true))
    }

    @Test
    fun `ai tool orchestrator reports honest web search unavailability`() = runTest {
        val env = testEnv()
        val orchestrator = AiToolOrchestrator(env)
        val res = orchestrator.executeSingle(AiToolCall(id = "3", toolName = "web_search", target = "latest news"))
        assertFalse(res.succeeded)
        assertTrue(res.summary.contains("not enabled", ignoreCase = true))
    }
}
