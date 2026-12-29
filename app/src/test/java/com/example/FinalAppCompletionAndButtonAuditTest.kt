package com.example

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppPreferences
import com.example.data.local.AppSettings
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.HomeEntity
import com.example.data.local.RoomEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.AppLanguage
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities
import com.example.data.model.UserRole
import com.example.ui.navigation.AllInOneAppShell
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UniversalRemoteScreen
import com.example.ui.theme.AllInOneRemoteTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class FinalAppCompletionAndButtonAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleHw = HardwareCapabilities(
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

    private val sampleDevices = listOf(
        DeviceEntity(
            id = "dev_tv",
            homeId = "home_main",
            roomId = "room_living",
            profileId = "prof_tv",
            name = "Living Room TV",
            brand = "Samsung",
            model = "QLED Q80",
            category = "ENTERTAINMENT",
            protocol = "WIFI_MDNS",
            address = "192.168.1.40:8002",
            compatStatus = CompatibilityStatus.TESTED_SUPPORTED.name,
            testingStatus = "UNIT_TESTED",
            supportedCommandsCsv = "POWER,VOL_UP,VOL_DOWN,MUTE",
            isFavorite = true,
            isOnline = true,
            isPaired = true,
            connectionState = "CONNECTED"
        )
    )

    @Test
    fun `theme switching applies black and gold and clean white and gold palettes accurately`() {
        var currentMode by mutableStateOf(AppThemeMode.DARK_GOLD)
        var capturedBg: Color = Color.Unspecified
        var capturedPrimary: Color = Color.Unspecified

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = currentMode) {
                capturedBg = MaterialTheme.colorScheme.background
                capturedPrimary = MaterialTheme.colorScheme.primary
            }
        }
        composeRule.waitForIdle()
        val darkBg = capturedBg
        val darkGold = capturedPrimary

        composeRule.runOnUiThread {
            currentMode = AppThemeMode.LIGHT
        }
        composeRule.waitForIdle()
        val lightBg = capturedBg
        val lightGold = capturedPrimary

        assertEquals(Color(0xFF080808), darkBg)
        assertEquals(Color(0xFFFFFFFF), lightBg)
        assertNotEquals(darkBg, lightBg)
        assertNotEquals(darkGold, lightGold)
    }

    @Test
    fun `settings and onboarding theme chips and active home selector invoke callbacks reliably`() {
        var selectedTheme by mutableStateOf(AppThemeMode.DARK_GOLD)
        var selectedHomeId by mutableStateOf("home_main")
        val addedHomes = mutableListOf<String>()

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = selectedTheme) {
                SettingsScreen(
                    settings = AppSettings(themeMode = selectedTheme, activeHomeId = selectedHomeId),
                    homes = listOf(
                        HomeEntity("home_main", "Main Residence", isDefault = true),
                        HomeEntity("home_studio", "Studio Loft", isDefault = false)
                    ),
                    devices = sampleDevices,
                    sessions = emptyList(),
                    history = emptyList(),
                    notifications = emptyList(),
                    securityLogs = emptyList(),
                    plugins = emptyList(),
                    diagnostics = emptyList(),
                    onSelectTheme = { selectedTheme = it },
                    onSelectLanguage = {},
                    onToggleHighContrast = {},
                    onToggleOffline = {},
                    onToggleLowBandwidth = {},
                    onToggleAi = {},
                    onToggleTts = {},
                    onToggleHaptics = {},
                    onToggleTwoStep = {},
                    onSelectRole = {},
                    onSetRetentionDays = {},
                    onAddHome = { addedHomes.add(it) },
                    onRefreshDiagnostics = {},
                    onRevokeSession = {},
                    onDisconnectAll = {},
                    onMarkNotifsRead = {},
                    onClearNotifs = {},
                    onTogglePlugin = {},
                    onWipeData = {},
                    onExportBackup = { Result.success("") },
                    onImportBackup = { _, _ -> Result.success(0) },
                    onNotifyUser = {},
                    onSelectHome = { selectedHomeId = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_general_list").performScrollToIndex(1)
        composeRule.onNodeWithTag("theme_mode_light").performScrollTo().performClick()
        assertEquals(AppThemeMode.LIGHT, selectedTheme)

        composeRule.onNodeWithTag("theme_mode_system").performScrollTo().performClick()
        assertEquals(AppThemeMode.SYSTEM, selectedTheme)

        composeRule.onNodeWithTag("settings_general_list").performScrollToIndex(3)
        composeRule.onNodeWithTag("home_select_home_studio").performScrollTo().performClick()
        assertEquals("home_studio", selectedHomeId)

        composeRule.onNodeWithTag("add_home_input").performScrollTo().performTextInput("Beach House")
        composeRule.onNodeWithTag("add_home_button").performScrollTo().performClick()
        assertEquals(listOf("Beach House"), addedHomes)
    }

    @Test
    fun `onboarding theme palette selector updates active theme callback`() {
        var pickedTheme = AppThemeMode.DARK_GOLD
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = pickedTheme) {
                OnboardingScreen(
                    settings = AppSettings(themeMode = pickedTheme),
                    hardware = sampleHw,
                    onSelectLanguage = {},
                    onSelectTheme = { pickedTheme = it },
                    onContinue = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("onboard_theme_light").performScrollTo().performClick()
        assertEquals(AppThemeMode.LIGHT, pickedTheme)
    }

    @Test
    fun `app preferences persist all settings reliably across recreated instances`() {
        runBlocking {
            val context: Context = ApplicationProvider.getApplicationContext()
            val prefs1 = AppPreferences(context)
            try {
                prefs1.setOnboardingCompleted(true)
                prefs1.setThemeMode(AppThemeMode.LIGHT)
                prefs1.setLanguage(AppLanguage.URDU)
                prefs1.setHighContrast(true)
                prefs1.setOfflineMode(true)
                prefs1.setLowBandwidthMode(true)
                prefs1.setAiEnabled(false)
                prefs1.setTtsEnabled(false)
                prefs1.setHapticsEnabled(false)
                prefs1.setTwoStepSensitive(false)
                prefs1.setActiveRole(UserRole.GUEST)
                prefs1.setActiveHomeId("home_office")
                prefs1.setRetentionDays(90)
                prefs1.setAutoUpdateEnabled(false)
                prefs1.setUpdateFrequencyHours(168)

                val prefs2 = AppPreferences(context)
                val restored = prefs2.settingsFlow.first()
                assertTrue(restored.onboardingCompleted)
                assertEquals(AppThemeMode.LIGHT, restored.themeMode)
                assertEquals(AppLanguage.URDU, restored.language)
                assertTrue(restored.highContrast)
                assertTrue(restored.offlineMode)
                assertTrue(restored.lowBandwidthMode)
                assertEquals(false, restored.aiEnabled)
                assertEquals(false, restored.ttsEnabled)
                assertEquals(false, restored.hapticsEnabled)
                assertEquals(false, restored.requireTwoStepSensitive)
                assertEquals(UserRole.GUEST, restored.activeRole)
                assertEquals("home_office", restored.activeHomeId)
                assertEquals(90, restored.retentionDays)
                assertEquals(false, restored.autoUpdateEnabled)
                assertEquals(168, restored.updateFrequencyHours)
            } finally {
                // Restore defaults so subsequent tests in the same process stay isolated
                prefs1.setOnboardingCompleted(false)
                prefs1.setThemeMode(AppThemeMode.DARK_GOLD)
                prefs1.setLanguage(AppLanguage.ENGLISH)
                prefs1.setHighContrast(false)
                prefs1.setOfflineMode(false)
                prefs1.setLowBandwidthMode(false)
                prefs1.setAiEnabled(true)
                prefs1.setTtsEnabled(true)
                prefs1.setHapticsEnabled(true)
                prefs1.setTwoStepSensitive(true)
                prefs1.setActiveRole(UserRole.OWNER)
                prefs1.setActiveHomeId("home_main")
                prefs1.setRetentionDays(30)
                prefs1.setAutoUpdateEnabled(true)
                prefs1.setUpdateFrequencyHours(24)
            }
        }
    }

    @Test
    fun `remote screen guards in-flight duplicate actions and exposes reconnect diagnostics button`() {
        var reconnectClicks = 0
        var powerClicks = 0
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                UniversalRemoteScreen(
                    devices = sampleDevices,
                    selectedDeviceId = "dev_tv",
                    customLayouts = emptyList(),
                    hardware = sampleHw,
                    hapticsEnabled = false,
                    lastResult = null,
                    sessions = listOf(
                        TrustedSessionEntity(
                            sessionId = "s1",
                            deviceId = "dev_tv",
                            peerName = "Living Room TV",
                            peerRole = "Appliance",
                            certFingerprint = "AA:BB",
                            scopesCsv = "media,volume",
                            isTrusted = true,
                            isActive = true,
                            expiresAt = System.currentTimeMillis() + 3_600_000L
                        )
                    ),
                    onSelectDevice = {},
                    onSendCommand = { _, action, _ -> if (action == "POWER") powerClicks++ },
                    onSaveCustomLayout = { _, _ -> },
                    onOpenDevices = {},
                    inFlightCommandKeys = setOf("dev_tv:POWER"),
                    isDiagnosingSelected = false,
                    onReconnectDevice = { reconnectClicks++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("remote_command_progress").assertIsDisplayed()
        composeRule.onNodeWithTag("remote_power_button").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("remote_reconnect_device_button").performScrollTo().performClick()
        assertEquals(0, powerClicks)
        assertEquals(1, reconnectClicks)
    }

    @Test
    fun `devices screen exposes details dialog, diagnostics reconnect button, and room actions`() {
        var diagnosedDeviceId: String? = null
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                DevicesScreen(
                    devices = sampleDevices,
                    rooms = listOf(RoomEntity("room_living", "home_main", "Living Room")),
                    profiles = emptyList(),
                    groups = emptyList(),
                    discovered = emptyList(),
                    discoveryStatus = "Idle",
                    isScanning = false,
                    activeChallenge = null,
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
                    deviceDiagnosticReports = mapOf("dev_tv" to "TCP probe timed out on offline test network."),
                    onDiagnoseReconnect = { diagnosedDeviceId = it.id }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("device_connect_btn_dev_tv").performClick()
        assertEquals("dev_tv", diagnosedDeviceId)

        diagnosedDeviceId = null
        composeRule.onNodeWithTag("device_details_btn_dev_tv").performClick()
        composeRule.onNodeWithTag("device_details_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Protocol: WIFI_MDNS").assertIsDisplayed()
        composeRule.onNodeWithTag("dialog_test_connection_btn").performClick()
        assertEquals("dev_tv", diagnosedDeviceId)
    }

    @Test
    fun `activity screen opens command entry details dialog and supports single entry delete`() {
        var deletedEntryId: String? = null
        val sampleHistory = listOf(
            CommandHistoryEntity(
                id = "hist_1",
                commandId = "cmd_1",
                deviceId = "dev_tv",
                deviceName = "Living Room TV",
                source = "USER",
                action = "VOL_UP",
                parameter = "STEP_1",
                status = "ACTION_FAILED",
                errorReason = "Device endpoint unreachable",
                latencyMs = 42L,
                timestamp = 1_700_000_000_000L
            )
        )
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.LIGHT) {
                ActivityScreen(
                    homeId = "home_main",
                    devices = sampleDevices,
                    automations = emptyList(),
                    runs = emptyList(),
                    history = sampleHistory,
                    notifications = emptyList(),
                    securityLogs = emptyList(),
                    initialTab = 1,
                    onRunAutomation = {},
                    onToggleAutomation = {},
                    onSaveAutomation = {},
                    onDeleteAutomation = {},
                    onMarkNotificationsRead = {},
                    onClearNotifications = {},
                    onDeleteHistoryEntry = { deletedEntryId = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("history_item_hist_1").performClick()
        composeRule.onNodeWithTag("history_detail_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Device ID: dev_tv").assertIsDisplayed()
        composeRule.onNodeWithText("Latency: 42 ms").assertIsDisplayed()
        composeRule.onNodeWithTag("history_detail_delete_button").performClick()
        assertEquals("hist_1", deletedEntryId)
    }

    @Test
    fun `app shell supports urdu rtl layout direction and localized strings without clipping`() {
        val app: Application = ApplicationProvider.getApplicationContext()
        val prefs = AppPreferences(app)
        runBlocking {
            prefs.setOnboardingCompleted(true)
            prefs.setLanguage(AppLanguage.URDU)
            prefs.setThemeMode(AppThemeMode.DARK_GOLD)
        }
        try {
            val vm = MainViewModel(app)

            composeRule.setContent {
                AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                    AllInOneAppShell(viewModel = vm)
                }
            }
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodesWithText("ریموٹ", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }

            val urduTabNode = composeRule.onNodeWithText("ریموٹ", useUnmergedTree = true).fetchSemanticsNode()
            assertEquals(LayoutDirection.Rtl, urduTabNode.layoutInfo.layoutDirection)
            composeRule.onNodeWithText("ریموٹ", useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNodeWithText("ڈیوائسز", useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNodeWithText("اے آئی", useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNodeWithText("سرگرمی", useUnmergedTree = true).assertIsDisplayed()
        } finally {
            runBlocking {
                prefs.setLanguage(AppLanguage.ENGLISH)
                prefs.setOnboardingCompleted(false)
            }
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h640dp")
    fun `discovery controls remain accessible and properly sized on compact phones`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                DevicesScreen(
                    devices = sampleDevices,
                    rooms = emptyList(),
                    profiles = emptyList(),
                    groups = emptyList(),
                    discovered = emptyList(),
                    discoveryStatus = "Ready on Android 11",
                    isScanning = false,
                    activeChallenge = null,
                    initialTab = 3,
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

        listOf("scan_mdns_button", "scan_ssdp_button", "scan_bt_button", "scan_ble_button").forEach { tag ->
            composeRule.onNodeWithTag(tag).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        }
    }
}
