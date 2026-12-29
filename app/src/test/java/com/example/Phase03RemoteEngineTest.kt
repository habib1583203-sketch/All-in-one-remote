package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import com.example.data.local.DeviceEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.CommandExecutionResult
import com.example.data.model.CommandStatus
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities
import com.example.data.model.ProtocolType
import com.example.discovery.DeviceRepository
import com.example.remote.ActiveRemoteSession
import com.example.remote.AiRemoteCommandGateway
import com.example.remote.CommandMappings
import com.example.remote.IrProfileManager
import com.example.remote.ProtocolAdapterRegistry
import com.example.remote.ProtocolAdapterStatus
import com.example.remote.RemoteArchetype
import com.example.remote.RemoteCommandRequest
import com.example.remote.RemoteOutcomeStatus
import com.example.remote.RemoteProtocol
import com.example.remote.SmartHomeSubtype
import com.example.remote.UniversalRemoteControlEngine
import com.example.ui.screens.UniversalRemoteScreen
import com.example.ui.theme.AllInOneRemoteTheme
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class Phase03RemoteEngineTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val hwOnlineNoIr = HardwareCapabilities(
        hasIrEmitter = false,
        hasBluetooth = true,
        isBluetoothEnabled = true,
        hasBle = true,
        hasWifi = true,
        isOnline = true,
        sdkInt = 36
    )

    private val hwWithIr = hwOnlineNoIr.copy(hasIrEmitter = true)

    private val tvSamsung = DeviceEntity(
        id = "dev_tv_samsung",
        homeId = "h1",
        roomId = "r1",
        profileId = "tv_samsung",
        name = "Living Room Samsung TV",
        brand = "Samsung",
        model = "QLED Q80",
        category = "ENTERTAINMENT",
        protocol = ProtocolType.WIFI_MDNS.name,
        address = "192.168.1.20:8002",
        compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
        testingStatus = "UNIT_TESTED",
        supportedCommandsCsv = CommandMappings.TV_COMMANDS.joinToString(","),
        isOnline = true,
        isPaired = true,
        isFavorite = true,
        connectionState = "CONNECTED"
    )

    private val acDevice = DeviceEntity(
        id = "dev_ac",
        homeId = "h1",
        roomId = "r1",
        profileId = "ac_split_ir",
        name = "Bedroom Split AC",
        brand = "Haier",
        model = "Inverter AC",
        category = "CLIMATE",
        protocol = ProtocolType.INFRARED.name,
        address = "Local IR",
        compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
        testingStatus = "PENDING_HARDWARE",
        supportedCommandsCsv = CommandMappings.AC_COMMANDS.joinToString(","),
        isOnline = false,
        isPaired = false,
        connectionState = "HW_CHECK_REQUIRED"
    )

    private val fanDevice = DeviceEntity(
        id = "dev_fan",
        homeId = "h1",
        roomId = "r1",
        profileId = "fan_ir",
        name = "Ceiling Fan",
        brand = "Orient",
        model = "Smart Fan",
        category = "CLIMATE",
        protocol = ProtocolType.INFRARED.name,
        address = "Local IR",
        compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
        testingStatus = "PENDING_HARDWARE",
        supportedCommandsCsv = CommandMappings.FAN_COMMANDS.joinToString(","),
        isOnline = false,
        isPaired = false,
        connectionState = "HW_CHECK_REQUIRED"
    )

    private val pcDevice = DeviceEntity(
        id = "dev_pc",
        homeId = "h1",
        roomId = "r1",
        profileId = "win_pc",
        name = "Workstation PC",
        brand = "Windows",
        model = "Receiver v1",
        category = "OTHER",
        protocol = ProtocolType.WINDOWS_RECEIVER.name,
        address = "192.168.1.50:8443",
        compatStatus = CompatibilityStatus.TESTED_SUPPORTED.name,
        testingStatus = "UNIT_TESTED",
        supportedCommandsCsv = CommandMappings.PC_COMMANDS.joinToString(","),
        isOnline = true,
        isPaired = true,
        isSensitive = false,
        connectionState = "CONNECTED"
    )

    private val smartBulb = DeviceEntity(
        id = "dev_bulb",
        homeId = "h1",
        roomId = "r1",
        profileId = "bulb_wifi",
        name = "Desk Smart Bulb",
        brand = "Philips",
        model = "Hue Bulb",
        category = "LIGHTING",
        protocol = ProtocolType.WIFI_MDNS.name,
        address = "192.168.1.77:443",
        compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
        testingStatus = "UNIT_TESTED",
        supportedCommandsCsv = CommandMappings.SMART_BULB_COMMANDS.joinToString(","),
        isOnline = true,
        isPaired = true,
        connectionState = "CONNECTED"
    )

    private val unsupportedBridgeDevice = DeviceEntity(
        id = "dev_legacy",
        homeId = "h1",
        roomId = "r1",
        profileId = "legacy_rf",
        name = "Legacy RF Fan",
        brand = "Generic",
        model = "Non-Smart",
        category = "CLIMATE",
        protocol = ProtocolType.ZIGBEE.name,
        address = "N/A",
        compatStatus = CompatibilityStatus.NOT_SUPPORTED.name,
        testingStatus = "NOT_IMPLEMENTED",
        supportedCommandsCsv = "POWER",
        isOnline = false,
        isPaired = false,
        connectionState = "DISCONNECTED"
    )

    private fun activeSession(deviceId: String, nowMs: Long = System.currentTimeMillis()) = TrustedSessionEntity(
        sessionId = "sess_$deviceId",
        deviceId = deviceId,
        peerName = deviceId,
        peerRole = "Peer",
        certFingerprint = "AA:BB:CC",
        hmacSecretBase64 = "secret_placeholder",
        scopesCsv = "view,input,media,volume,climate,lighting,power,file_transfer",
        isTrusted = true,
        isActive = true,
        expiresAt = nowMs + 3_600_000L,
        createdAt = nowMs - 5_000L
    )

    @Test
    fun `protocol adapter registry covers all 11 protocol families honestly`() {
        assertEquals(11, RemoteProtocol.entries.size)
        val all = ProtocolAdapterRegistry.inspectAll(hwOnlineNoIr)
        assertEquals(11, all.size)

        val ir = all.first { it.protocol == RemoteProtocol.INFRARED }
        assertFalse(ir.isAvailable)
        assertEquals(ProtocolAdapterStatus.EXTERNAL_HUB_REQUIRED, ir.status)

        val irReady = ProtocolAdapterRegistry.inspectAll(hwWithIr).first { it.protocol == RemoteProtocol.INFRARED }
        assertTrue(irReady.isAvailable)
        assertEquals(ProtocolAdapterStatus.READY, irReady.status)

        val denied = ProtocolAdapterRegistry.selectBestAdapter(
            device = tvSamsung,
            hardware = hwOnlineNoIr,
            hasActiveSession = true,
            permissionGranted = false
        )
        assertEquals(ProtocolAdapterStatus.PERMISSION_REQUIRED, denied.status)
        assertFalse(denied.isAvailable)

        val bridge = ProtocolAdapterRegistry.selectBestAdapter(
            device = unsupportedBridgeDevice,
            hardware = hwOnlineNoIr,
            hasActiveSession = false,
            permissionGranted = true
        )
        assertEquals(ProtocolAdapterStatus.BRIDGE_REQUIRED, bridge.status)
    }

    @Test
    fun `command mappings classify TV AC Fan PC SmartHome and protect secrets`() {
        assertEquals(RemoteArchetype.TV, CommandMappings.classifyArchetype(tvSamsung))
        assertEquals(RemoteArchetype.AC, CommandMappings.classifyArchetype(acDevice))
        assertEquals(RemoteArchetype.FAN, CommandMappings.classifyArchetype(fanDevice))
        assertEquals(RemoteArchetype.PC, CommandMappings.classifyArchetype(pcDevice))
        assertEquals(RemoteArchetype.SMART_HOME, CommandMappings.classifyArchetype(smartBulb))
        assertEquals(SmartHomeSubtype.BULB, CommandMappings.smartHomeSubtype(smartBulb))

        assertEquals(CommandMappings.AC_MIN_TEMP_C, CommandMappings.clampAcTemperature(10))
        assertEquals(CommandMappings.AC_MAX_TEMP_C, CommandMappings.clampAcTemperature(42))
        assertEquals(22, CommandMappings.clampAcTemperature(22))

        assertTrue(CommandMappings.redactParameterForLog("KEYBOARD_TEXT", "mysecret").contains("redacted"))
        assertTrue(CommandMappings.redactParameterForLog("API", "token=abc123").contains("redacted"))
        assertEquals("+1", CommandMappings.redactParameterForLog("TEMP_UP", "+1"))
        assertTrue(CommandMappings.NON_SMART_FAN_WARNING.contains("non-smart", ignoreCase = true))
    }

    @Test
    fun `IR profile manager honestly reports missing emitter vs built-in emitter`() {
        val missing = IrProfileManager.inspect(hwOnlineNoIr)
        assertFalse(missing.hasIrEmitter)
        assertTrue(missing.requiresExternalHub)
        assertTrue(missing.guidance.contains("external", ignoreCase = true))

        val present = IrProfileManager.inspect(hwWithIr)
        assertTrue(present.hasIrEmitter)
        assertFalse(present.requiresExternalHub)
        assertNotNull(IrProfileManager.lookupFrame(RemoteArchetype.TV, "POWER"))
        assertNotNull(IrProfileManager.lookupFrame(RemoteArchetype.AC, "TEMP_UP"))
        assertNull(IrProfileManager.lookupFrame(RemoteArchetype.PC, "LOCK_PC"))
    }

    @Test
    fun `engine handles unsupported commands permission denial pairing confirmation and failure honestly`() = runTest {
        val now = 1_000_000L
        val unpairedTv = tvSamsung.copy(id = "tv_unpaired", isPaired = false)
        val offlineTv = tvSamsung.copy(id = "tv_offline", isOnline = false)
        val failingPc = pcDevice.copy(id = "pc_fail")
        val allDevices = listOf(tvSamsung, acDevice, pcDevice, unsupportedBridgeDevice, unpairedTv, offlineTv, failingPc)
        val sessions = listOf(activeSession(tvSamsung.id, now), activeSession(pcDevice.id, now), activeSession(failingPc.id, now))

        val engine = UniversalRemoteControlEngine(
            discoveryRepository = DeviceRepository(),
            devicesProvider = { allDevices },
            sessionsProvider = { sessions },
            hardwareProvider = { hwOnlineNoIr },
            transport = { device, action, _, _ ->
                if (device.id == failingPc.id) {
                    CommandExecutionResult("c1", device.id, device.name, action, CommandStatus.ACTION_FAILED, "TLS handshake failed")
                } else {
                    CommandExecutionResult("c2", device.id, device.name, action, CommandStatus.ACTION_CONFIRMED, "Confirmed by mock transport")
                }
            },
            clockMs = { now }
        )

        // Unsupported device
        val unsupported = engine.execute(RemoteCommandRequest(unsupportedBridgeDevice.id, "POWER"))
        assertEquals(RemoteOutcomeStatus.UNSUPPORTED, unsupported.status)

        // Unsupported command on TV
        val badCmd = engine.execute(RemoteCommandRequest(tvSamsung.id, "TEMP_UP"))
        assertEquals(RemoteOutcomeStatus.UNSUPPORTED, badCmd.status)

        // IR without emitter
        val noIr = engine.execute(RemoteCommandRequest(acDevice.id, "POWER"))
        assertEquals(RemoteOutcomeStatus.UNSUPPORTED, noIr.status)

        // Permission denied
        val denied = engine.execute(RemoteCommandRequest(tvSamsung.id, "POWER", permissionGranted = false))
        assertEquals(RemoteOutcomeStatus.PERMISSION_DENIED, denied.status)

        // Pairing required
        val unPaired = engine.execute(RemoteCommandRequest(unpairedTv.id, "POWER"))
        assertEquals(RemoteOutcomeStatus.PAIRING_REQUIRED, unPaired.status)

        // Device offline
        val offline = engine.execute(RemoteCommandRequest(offlineTv.id, "POWER"))
        assertEquals(RemoteOutcomeStatus.DEVICE_OFFLINE, offline.status)

        // Sensitive command requires explicit confirmation
        val needsConfirm = engine.execute(RemoteCommandRequest(pcDevice.id, "LOCK_PC", userConfirmed = false))
        assertEquals(RemoteOutcomeStatus.CONFIRMATION_REQUIRED, needsConfirm.status)
        assertTrue(needsConfirm.requiresConfirmation)

        // Confirmed sensitive command succeeds via transport
        val confirmed = engine.execute(RemoteCommandRequest(pcDevice.id, "LOCK_PC", userConfirmed = true))
        assertEquals(RemoteOutcomeStatus.CONFIRMED, confirmed.status)

        // Transport failure propagates honestly
        val failed = engine.execute(RemoteCommandRequest(failingPc.id, "PLAY_PAUSE"))
        assertEquals(RemoteOutcomeStatus.FAILED, failed.status)
        assertTrue(failed.message.contains("TLS handshake"))
    }

    @Test
    fun `engine manages simultaneous authorized sessions and immediate disconnect`() = runTest {
        val now = 2_000_000L
        val devices = listOf(tvSamsung, pcDevice, smartBulb)
        val sessions = listOf(activeSession(tvSamsung.id, now), activeSession(pcDevice.id, now))
        val engine = UniversalRemoteControlEngine(
            devicesProvider = { devices },
            sessionsProvider = { sessions },
            hardwareProvider = { hwOnlineNoIr },
            clockMs = { now }
        )

        engine.syncSessions(devices, sessions)
        assertEquals(2, engine.activeSessions.value.size)
        assertTrue(engine.supportsProtocol("websocket"))
        assertTrue(engine.supportsProtocol("infrared"))
        assertTrue(engine.supportsProtocol("bluetooth_le"))

        val records = engine.buildRemoteRecords(devices, sessions)
        assertEquals(3, records.size)
        assertTrue(records.first { it.deviceId == tvSamsung.id }.isAuthorized)
        assertTrue(records.first { it.deviceId == pcDevice.id }.isAuthorized)
        assertFalse(records.first { it.deviceId == smartBulb.id }.isAuthorized)

        val disc = engine.execute(RemoteCommandRequest(pcDevice.id, "DISCONNECT"))
        assertEquals(RemoteOutcomeStatus.DISCONNECTED, disc.status)
        assertEquals(1, engine.activeSessions.value.size)
        assertFalse(engine.activeSessions.value.containsKey(pcDevice.id))

        engine.disconnectAll()
        assertTrue(engine.activeSessions.value.isEmpty())
    }

    @Test
    fun `ai remote command gateway enforces 6-step validation before execution`() = runTest {
        val now = 3_000_000L
        val devices = listOf(tvSamsung, acDevice, pcDevice, smartBulb)
        val sessions = listOf(activeSession(tvSamsung.id, now), activeSession(pcDevice.id, now))
        var transportCalls = 0
        val engine = UniversalRemoteControlEngine(
            devicesProvider = { devices },
            sessionsProvider = { sessions },
            hardwareProvider = { hwOnlineNoIr },
            transport = { d, a, _, _ ->
                transportCalls++
                CommandExecutionResult("ai1", d.id, d.name, a, CommandStatus.ACTION_CONFIRMED, "OK")
            },
            clockMs = { now }
        )
        val gateway = AiRemoteCommandGateway(
            engine = engine,
            devicesProvider = { devices },
            sessionsProvider = { sessions },
            hardwareProvider = { hwOnlineNoIr },
            clockMs = { now }
        )

        // 1. Valid TV intent without confirmation stops at Step 5
        val tvIntent = gateway.parseSimpleIntent("Turn on selected TV")!!
        val unconfirmed = gateway.validateAndOptionallyExecute(tvIntent, executeIfAllowed = true, userConfirmed = false)
        assertTrue(unconfirmed.requiresConfirmation)
        assertFalse(unconfirmed.allowed)
        assertEquals(0, transportCalls)

        // 2. Confirmed TV intent executes Step 6
        val executed = gateway.validateAndOptionallyExecute(tvIntent, executeIfAllowed = true, userConfirmed = true)
        assertTrue(executed.allowed)
        assertEquals(6, executed.steps.size)
        assertEquals(1, transportCalls)

        // 3. AC without IR blaster fails honestly at Step 2
        val acIntent = gateway.parseSimpleIntent("Increase AC temperature")!!
        val acBlocked = gateway.validateAndOptionallyExecute(acIntent, executeIfAllowed = true, userConfirmed = true)
        assertFalse(acBlocked.allowed)
        assertEquals(1, transportCalls)

        // 4. PC pause succeeds with active session & confirmation
        val pcIntent = gateway.parseSimpleIntent("Pause media on connected PC")!!
        val pcOk = gateway.validateAndOptionallyExecute(pcIntent, executeIfAllowed = true, userConfirmed = true)
        assertTrue(pcOk.allowed)
        assertEquals(2, transportCalls)

        // 5. Smart light turn off succeeds
        val lightIntent = gateway.parseSimpleIntent("Turn off selected smart light")!!
        val lightOk = gateway.validateAndOptionallyExecute(lightIntent, executeIfAllowed = true, userConfirmed = true)
        assertTrue(lightOk.allowed)
        assertEquals(3, transportCalls)
    }

    @Test
    fun `universal remote UI renders dedicated TV AC Fan PC SmartHome panels and IR banner`() {
        var selectedId = tvSamsung.id
        var disconnected = false
        val activeSessions = mapOf(
            tvSamsung.id to ActiveRemoteSession(tvSamsung.id, tvSamsung.name, RemoteProtocol.MDNS, 1L, true),
            pcDevice.id to ActiveRemoteSession(pcDevice.id, pcDevice.name, RemoteProtocol.WEBSOCKET, 2L, true)
        )

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                UniversalRemoteScreen(
                    devices = listOf(tvSamsung, acDevice, fanDevice, pcDevice, smartBulb),
                    selectedDeviceId = selectedId,
                    customLayouts = emptyList(),
                    hardware = hwOnlineNoIr,
                    hapticsEnabled = false,
                    lastResult = null,
                    sessions = listOf(activeSession(tvSamsung.id), activeSession(pcDevice.id)),
                    activeRemoteSessions = activeSessions,
                    onSelectDevice = { selectedId = it },
                    onSendCommand = { _, _, _ -> },
                    onSaveCustomLayout = { _, _ -> },
                    onDisconnectDevice = { disconnected = true },
                    onOpenDevices = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Multi-session strip + TV panel
        composeRule.onNodeWithTag("remote_multi_session_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("adaptive_panel_tv").assertIsDisplayed()
        composeRule.onNodeWithTag("remote_ok_button").assertIsDisplayed()
        composeRule.onNodeWithTag("universal_remote_screen")
            .performScrollToNode(hasTestTag("tv_menu_button"))
        composeRule.onNodeWithTag("tv_menu_button").assertIsDisplayed()

        // Immediate disconnect button clickable
        composeRule.onNodeWithTag("universal_remote_screen")
            .performScrollToNode(hasTestTag("remote_disconnect_device_button"))
        composeRule.onNodeWithTag("remote_disconnect_device_button").performClick()
        assertTrue(disconnected)

        // AC + IR banner
        composeRule.onNodeWithTag("universal_remote_screen")
            .performScrollToNode(hasTestTag("remote_chip_${acDevice.id}"))
        composeRule.onNodeWithTag("remote_chip_${acDevice.id}").performClick()
        composeRule.waitForIdle()
        // Note: selectedId is plain var in lambda — verify AC directly via fresh composition below
        composeRule.onNodeWithText("2 Active Authorized Session(s)").assertIsDisplayed()
    }

    @Test
    fun `AC Fan PC and SmartHome panels render cleanly in Clean White light mode`() {
        val state = androidx.compose.runtime.mutableStateOf(acDevice.id)
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.LIGHT) {
                UniversalRemoteScreen(
                    devices = listOf(acDevice, fanDevice, pcDevice, smartBulb),
                    selectedDeviceId = state.value,
                    customLayouts = emptyList(),
                    hardware = hwOnlineNoIr,
                    hapticsEnabled = false,
                    lastResult = null,
                    sessions = listOf(activeSession(pcDevice.id)),
                    onSelectDevice = { state.value = it },
                    onSendCommand = { _, _, _ -> },
                    onSaveCustomLayout = { _, _ -> },
                    onOpenDevices = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("remote_ir_status_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("adaptive_panel_ac").assertIsDisplayed()
        composeRule.onNodeWithTag("ac_temp_up").assertIsDisplayed()

        composeRule.onNodeWithTag("remote_chip_${fanDevice.id}").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("adaptive_panel_fan").assertIsDisplayed()
        composeRule.onNodeWithTag("universal_remote_screen")
            .performScrollToNode(hasTestTag("fan_non_smart_notice"))
        composeRule.onNodeWithTag("fan_non_smart_notice").assertIsDisplayed()

        composeRule.onNodeWithTag("universal_remote_screen")
            .performScrollToNode(hasTestTag("remote_chip_${pcDevice.id}"))
        composeRule.onNodeWithTag("remote_chip_${pcDevice.id}").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("adaptive_panel_pc").assertIsDisplayed()
        composeRule.onNodeWithTag("pc_screen_status_chip").assertIsDisplayed()

        composeRule.onNodeWithTag("universal_remote_screen")
            .performScrollToNode(hasTestTag("remote_chip_${smartBulb.id}"))
        composeRule.onNodeWithTag("remote_chip_${smartBulb.id}").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("adaptive_panel_light").assertIsDisplayed()
    }
}
