package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.local.DeviceEntity
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities
import com.example.data.model.ProtocolType
import com.example.discovery.DiscoveryConnectionType
import com.example.discovery.UnifiedDiscoveredDevice
import com.example.discovery.UniversalDeviceCategory
import com.example.intelligence.CapabilityNegotiator
import com.example.intelligence.CompatibilityEvaluation
import com.example.intelligence.DeviceIntelligenceEngine
import com.example.intelligence.DriverCommandRequest
import com.example.intelligence.DriverHealthStatus
import com.example.intelligence.DriverLifecycleState
import com.example.intelligence.DriverRegistry
import com.example.intelligence.IdentificationConfidence
import com.example.intelligence.IntegrationTier
import com.example.intelligence.IntelligenceCategory
import com.example.intelligence.ManufacturerRegistry
import com.example.intelligence.MockDeviceDriver
import com.example.intelligence.SecureCommandGuard
import com.example.remote.RemoteProtocol
import com.example.ui.screens.Phase07DriverDiagnosticsTab
import com.example.ui.theme.AllInOneRemoteTheme
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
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
class Phase07DeviceIntelligenceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleDevice(
        id: String = "dev_1",
        profileId: String = "tv_samsung_tizen",
        name: String = "Living Room Samsung TV",
        brand: String = "Samsung",
        model: String = "Q80C",
        category: String = "ENTERTAINMENT",
        protocol: String = ProtocolType.WIFI_MDNS.name,
        commandsCsv: String = "POWER,VOL_UP,VOL_DOWN,INPUT",
        compatStatus: String = CompatibilityStatus.UNVERIFIED.name,
        testingStatus: String = "PENDING_HARDWARE",
        isPaired: Boolean = false,
        isOnline: Boolean = false
    ) = DeviceEntity(
        id = id,
        homeId = "home_main",
        roomId = null,
        profileId = profileId,
        name = name,
        brand = brand,
        model = model,
        category = category,
        protocol = protocol,
        address = "192.168.1.40",
        compatStatus = compatStatus,
        testingStatus = testingStatus,
        supportedCommandsCsv = commandsCsv,
        isPaired = isPaired,
        isOnline = isOnline,
        connectionState = if (isOnline) "ONLINE" else "OFFLINE"
    )

    @Test
    fun manufacturerRegistry_containsAllRequestedGlobalBrandsWithoutFalseClaims() {
        val expected = listOf(
            "Samsung", "LG", "Sony", "TCL", "Hisense", "Xiaomi",
            "Panasonic", "Philips", "Haier", "Daikin", "Gree", "Midea", "Mitsubishi Electric"
        )
        val names = ManufacturerRegistry.allProfiles.map { it.displayName }
        expected.forEach { brand ->
            assertTrue("Expected manufacturer $brand in registry", brand in names)
        }
        // None of the third-party profiles may claim VERIFIED_WORKING without physical proof
        assertTrue(
            ManufacturerRegistry.allProfiles.none { it.integrationTier == IntegrationTier.VERIFIED_WORKING }
        )
        // Unknown strings must return null instead of inventing a manufacturer
        assertNull(ManufacturerRegistry.matchManufacturer("Unknown Device", "", null))
        assertNull(ManufacturerRegistry.matchManufacturer("Not available"))
        assertEquals("Samsung", ManufacturerRegistry.matchManufacturer("Samsung QLED TV")?.displayName)
        assertEquals("Mitsubishi Electric", ManufacturerRegistry.matchManufacturer("MELCloud unit")?.displayName)
    }

    @Test
    fun intelligenceEngine_unknownDeviceStaysUnknownWithZeroFabricatedData() {
        val unknown = UnifiedDiscoveredDevice(
            id = "u1",
            dedupeKey = "ip:192.168.1.99",
            name = "",
            manufacturer = null,
            model = null,
            category = UniversalDeviceCategory.UNKNOWN,
            connectionType = DiscoveryConnectionType.WIFI,
            ipAddress = "192.168.1.99"
        )
        val profile = DeviceIntelligenceEngine.buildProfileForDiscovered(unknown)
        assertEquals(IntelligenceCategory.UNKNOWN, profile.category)
        assertEquals(IdentificationConfidence.UNKNOWN, profile.identificationConfidence)
        assertEquals("Not available", profile.manufacturerDisplay)
        assertEquals("Not available", profile.modelDisplay)
        assertTrue(profile.supportedCommands.isEmpty())
        assertTrue(profile.isUnknownOrPartial)
    }

    @Test
    fun intelligenceEngine_confidenceScoringReflectsActualEvidence() {
        val hw = HardwareCapabilities(hasWifi = true, isOnline = true)
        val registry = DriverRegistry.createDefaultBuiltIn()

        val high = DeviceIntelligenceEngine.buildProfileFor(sampleDevice(), hw, registry)
        assertEquals(IdentificationConfidence.HIGH, high.identificationConfidence)

        val partial = DeviceIntelligenceEngine.buildProfileFor(
            sampleDevice(profileId = "custom", brand = "Unknown", model = "Unknown", name = "Mystery Box"),
            hw,
            registry
        )
        assertTrue(partial.isUnknownOrPartial)
        assertEquals("Not available", partial.manufacturerDisplay)
        assertEquals("Not available", partial.modelDisplay)
    }

    @Test
    fun compatibilityEvaluation_neverInventsPercentagesAndShowsHonestLabel() {
        val hw = HardwareCapabilities(hasWifi = true, isOnline = true, hasIrEmitter = false)
        val registry = DriverRegistry.createDefaultBuiltIn()
        val dev = sampleDevice()
        val profile = DeviceIntelligenceEngine.buildProfileFor(dev, hw, registry)
        val entry = registry.findBestDriver(RemoteProtocol.MDNS, profile.category)

        val eval = DeviceIntelligenceEngine.evaluateCompatibility(
            device = dev,
            profile = profile,
            hardware = hw,
            driverEntry = entry,
            hasActiveSession = false,
            permissionGranted = true
        )
        assertFalse(eval.isVerified)
        assertEquals(CompatibilityEvaluation.UNVERIFIED_LABEL, eval.statusLabel)
        assertFalse("Summary must never invent fake percentage", eval.summary.contains("%"))
        assertTrue(eval.missingRequirements.isNotEmpty())
    }

    @Test
    fun driverRegistry_enforcesTrustVersionMockIsolationAndSafeDisableUninstall() {
        val prodRegistry = DriverRegistry(appVersionCode = 1, allowMockDrivers = false)
        val mockDriver = MockDeviceDriver()

        // Mock driver blocked in production mode
        assertTrue(prodRegistry.register(mockDriver, isTrustedSource = true).isFailure)
        // Untrusted source always blocked
        assertTrue(prodRegistry.register(MockDeviceDriver(), isTrustedSource = false).isFailure)

        // Test mode allows mock driver registration
        val testRegistry = DriverRegistry(appVersionCode = 1, allowMockDrivers = true)
        assertTrue(testRegistry.register(mockDriver, isTrustedSource = true).isSuccess)

        val hw = HardwareCapabilities(hasWifi = true)
        mockDriver.initialize(hw)
        assertEquals(DriverLifecycleState.INITIALIZED, mockDriver.lifecycleState)
        assertEquals(DriverHealthStatus.MOCK_ONLY, mockDriver.healthStatus)

        // Disable shuts down safely
        assertTrue(testRegistry.setEnabled(mockDriver.driverId, false))
        assertFalse(testRegistry.isEnabled(mockDriver.driverId))
        assertEquals(1, mockDriver.shutdownCount)

        // Uninstall removes cleanly
        assertTrue(testRegistry.uninstall(mockDriver.driverId))
        assertNull(testRegistry.getEntry(mockDriver.driverId))

        // Minimum app version compatibility enforced
        val futureDriver = MockDeviceDriver(driverId = "drv_future", minAppVersionCode = 999)
        assertTrue(testRegistry.register(futureDriver, isTrustedSource = true).isFailure)
    }

    @Test
    fun mockDriver_handlesLifecycleAuthPermissionsUnsupportedAndFailure() = runBlocking {
        val hw = HardwareCapabilities(hasWifi = true)
        val failing = MockDeviceDriver(failNextConnect = true)
        failing.initialize(hw)
        assertTrue(failing.connect(sampleDevice(isPaired = true, isOnline = true), isAuthorized = true).isFailure)
        assertEquals(DriverLifecycleState.FAILED, failing.lifecycleState)
        assertEquals(DriverHealthStatus.ERROR, failing.healthStatus)

        val ok = MockDeviceDriver(shouldConfirm = false)
        ok.initialize(hw)
        assertTrue(ok.connect(sampleDevice(isPaired = true, isOnline = true), isAuthorized = false).isFailure)
        assertTrue(ok.connect(sampleDevice(isPaired = true, isOnline = true), isAuthorized = true).isSuccess)

        // Permission denied
        val permDenied = ok.executeCommand(DriverCommandRequest("dev_1", "POWER", isAuthorized = true, permissionsGranted = false))
        assertFalse(permDenied.executed)
        assertEquals("PERMISSION_DENIED", permDenied.errorCode)

        // Unsupported command
        val unsupported = ok.executeCommand(DriverCommandRequest("dev_1", "BREW_COFFEE", isAuthorized = true, permissionsGranted = true))
        assertFalse(unsupported.executed)
        assertEquals("UNSUPPORTED_CMD", unsupported.errorCode)

        // Unconfirmed command must NEVER report confirmed = true
        val unconfirmed = ok.executeCommand(DriverCommandRequest("dev_1", "POWER", isAuthorized = true, permissionsGranted = true))
        assertTrue(unconfirmed.executed)
        assertFalse(unconfirmed.confirmed)

        ok.disconnect("dev_1")
        assertEquals(DriverLifecycleState.DISCONNECTED, ok.lifecycleState)
    }

    @Test
    fun capabilityNegotiator_enforcesAll7StepsForTvAcFanAndOfflineStates() {
        val registry = DriverRegistry(appVersionCode = 1, allowMockDrivers = true)
        val mockWifi = MockDeviceDriver(
            driverId = "drv_mock_wifi",
            supportedProtocols = setOf(RemoteProtocol.MDNS, RemoteProtocol.WIFI),
            supportedCapabilities = setOf("POWER", "VOL_UP", "FAN_SPEED")
        )
        mockWifi.initialize(HardwareCapabilities(hasWifi = true))
        registry.register(mockWifi, isTrustedSource = true)

        val hwOnline = HardwareCapabilities(hasWifi = true, isOnline = true, hasIrEmitter = false)

        // Fan with only POWER and FAN_SPEED when paired & online -> only those 2 enabled
        val fan = sampleDevice(
            id = "fan_1",
            name = "Bedroom Fan",
            brand = "Xiaomi",
            model = "Smart Fan",
            category = "CLIMATE",
            protocol = ProtocolType.WIFI_MDNS.name,
            commandsCsv = "POWER,FAN_SPEED",
            isPaired = true,
            isOnline = true
        )
        val fanReady = CapabilityNegotiator.negotiate(fan, hwOnline, registry, hasActiveSession = true, permissionGranted = true)
        assertEquals(listOf("POWER", "FAN_SPEED"), fanReady.enabledControls.map { it.commandKey })
        assertTrue(fanReady.disabledControls.isEmpty())

        // Unpaired -> all disabled
        val fanUnpaired = CapabilityNegotiator.negotiate(fan.copy(isPaired = false), hwOnline, registry, hasActiveSession = false, permissionGranted = true)
        assertTrue(fanUnpaired.enabledControls.isEmpty())
        assertEquals(2, fanUnpaired.disabledControls.size)

        // Permission denied -> all disabled
        val fanNoPerm = CapabilityNegotiator.negotiate(fan, hwOnline, registry, hasActiveSession = true, permissionGranted = false)
        assertTrue(fanNoPerm.enabledControls.isEmpty())

        // Offline -> all disabled
        val fanOffline = CapabilityNegotiator.negotiate(fan.copy(isOnline = false), hwOnline, registry, hasActiveSession = true, permissionGranted = true)
        assertTrue(fanOffline.enabledControls.isEmpty())

        // IR device when phone lacks IR emitter -> honestly disabled
        val defaultReg = DriverRegistry.createDefaultBuiltIn()
        val irTv = sampleDevice(
            id = "tv_ir",
            profileId = "ir_tv_generic",
            name = "IR TV",
            protocol = ProtocolType.INFRARED.name,
            commandsCsv = "POWER,VOL_UP"
        )
        val irResult = CapabilityNegotiator.negotiate(irTv, hwOnline, defaultReg, hasActiveSession = false, permissionGranted = true)
        assertTrue(irResult.enabledControls.isEmpty())
        assertTrue(irResult.overallStatusMessage.contains("IR", ignoreCase = true))
    }

    @Test
    fun protocolAudit_reportsMatterAsPlannedAndIrHardwareHonestly() {
        val noIrHw = HardwareCapabilities(hasWifi = true, hasIrEmitter = false, hasBluetooth = false, hasBle = false)
        val reports = DeviceIntelligenceEngine.auditAllProtocols(noIrHw)
        val ir = reports.first { it.protocolId == "infrared" }
        val matter = reports.first { it.protocolId == "matter_thread" }

        assertFalse(ir.hardwareAvailable)
        assertTrue(ir.knownLimitations.contains("No IR blaster", ignoreCase = true))
        assertEquals(IntegrationTier.PLANNED, matter.implementationStatus)
        assertFalse(matter.hardwareAvailable)
    }

    @Test
    fun secureCommandGuard_enforcesPairingParamsDuplicatesRateLimitRetriesAndTimeout() = runBlocking {
        var now = 1_000L
        val guard = SecureCommandGuard(
            duplicateWindowMs = 500L,
            maxCommandsPerWindow = 3,
            rateWindowMs = 2_000L,
            maxRetriesPerDevice = 2,
            defaultTimeoutMs = 100L,
            clockMs = { now }
        )

        // Pairing required
        assertEquals("PAIRING_REQUIRED", guard.evaluate("d1", "POWER", isPaired = false, hasActiveSession = false, requiresPairing = true).code)
        // Invalid parameter (out-of-range AC temperature)
        assertEquals("INVALID_PARAMETER", guard.evaluate("d1", "SET_TEMP", "45", isPaired = true, hasActiveSession = true, requiresPairing = true).code)
        // Control chars rejected
        assertEquals("INVALID_PARAMETER", guard.evaluate("d1", "KEYBOARD_TEXT", "hi\r\n", isPaired = true, hasActiveSession = true, requiresPairing = true).code)
        // Valid first command
        assertTrue(guard.evaluate("d1", "VOL_UP", isPaired = true, hasActiveSession = true, requiresPairing = true).allowed)
        // Immediate duplicate suppressed
        assertEquals("DUPLICATE_COMMAND", guard.evaluate("d1", "VOL_UP", isPaired = true, hasActiveSession = true, requiresPairing = true).code)
        // Distinct commands fill rate window
        now += 600L
        assertTrue(guard.evaluate("d1", "VOL_DOWN", isPaired = true, hasActiveSession = true, requiresPairing = true).allowed)
        assertTrue(guard.evaluate("d1", "MUTE", isPaired = true, hasActiveSession = true, requiresPairing = true).allowed)
        assertEquals("RATE_LIMITED", guard.evaluate("d1", "POWER", isPaired = true, hasActiveSession = true, requiresPairing = true).code)
        // Safe DISCONNECT bypasses rate limit
        assertTrue(guard.evaluate("d1", "DISCONNECT", isPaired = false, hasActiveSession = false, requiresPairing = true).allowed)

        // Retry limits
        assertTrue(guard.canRetry("d1"))
        guard.recordFailure("d1")
        assertTrue(guard.canRetry("d1"))
        guard.recordFailure("d1")
        assertFalse(guard.canRetry("d1"))
        guard.recordSuccess("d1")
        assertTrue(guard.canRetry("d1"))

        // Bounded timeout
        val timedOut = guard.withBoundedTimeout(timeoutMs = 50L) {
            delay(500L)
            "late"
        }
        assertTrue(timedOut.isFailure)
    }

    @Test
    fun driverDiagnosticsTab_rendersDevicesProtocolsBrandsAndRtl() {
        val hw = HardwareCapabilities(hasWifi = true, isOnline = true, hasIrEmitter = false)
        val registry = DriverRegistry.createDefaultBuiltIn()
        val diagnostics = DeviceIntelligenceEngine.buildDiagnostics(
            devices = listOf(sampleDevice()),
            sessions = emptyList(),
            hardware = hw,
            driverRegistry = registry
        )
        val protocols = DeviceIntelligenceEngine.auditAllProtocols(hw)
        var toggled: Pair<String, Boolean>? = null

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Phase07DriverDiagnosticsTab(
                        diagnostics = diagnostics,
                        protocolReports = protocols,
                        manufacturerProfiles = ManufacturerRegistry.allProfiles,
                        onToggleDriverEnabled = { id, en -> toggled = id to en },
                        onRefresh = {}
                    )
                }
            }
        }

        composeRule.onNodeWithText("Living Room Samsung TV").assertIsDisplayed()
        composeRule.onNodeWithText(CompatibilityEvaluation.UNVERIFIED_LABEL).assertIsDisplayed()
        composeRule.onNodeWithTag("driver_toggle_dev_1").performClick()
        assertNotNull(toggled)

        composeRule.onNodeWithTag("driver_section_protocols").performClick()
        composeRule.onNodeWithText("Infrared (IR)").assertIsDisplayed()

        composeRule.onNodeWithTag("driver_section_brands").performClick()
        composeRule.onNodeWithText("Samsung").assertIsDisplayed()
    }
}
