package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.example.ai.VoiceUiState
import com.example.data.local.AppSettings
import com.example.data.local.AutomationEntity
import com.example.data.local.AutomationRunEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.HomeEntity
import com.example.data.local.RoomEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities
import com.example.ui.navigation.AllInOneBottomBar
import com.example.ui.navigation.MainDestination
import com.example.ui.screens.AiVoiceScreen
import com.example.ui.screens.AutomationScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AllInOneRemoteTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.viewmodel.AiUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UiResponsiveAndPolishTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleHardware = HardwareCapabilities(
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
        ),
        DeviceEntity(
            id = "dev_pc",
            homeId = "home_main",
            roomId = "room_office",
            profileId = "prof_pc",
            name = "Studio PC",
            brand = "Windows",
            model = "Receiver .NET 8",
            category = "OTHER",
            protocol = "WINDOWS_RECEIVER",
            address = "192.168.1.50:8443",
            compatStatus = CompatibilityStatus.TESTED_SUPPORTED.name,
            testingStatus = "UNIT_TESTED",
            supportedCommandsCsv = "POWER,LOCK_PC,MOUSE_PAD,KEYBOARD_TEXT",
            isFavorite = false,
            isOnline = false,
            isPaired = false,
            connectionState = "DISCONNECTED"
        )
    )

    private val sampleSessions = listOf(
        TrustedSessionEntity(
            sessionId = "sess_tv_1",
            deviceId = "dev_tv",
            peerName = "Living Room TV",
            peerRole = "appliance",
            certFingerprint = "AB:CD:12:34",
            scopesCsv = "media,volume",
            isTrusted = true,
            isActive = true,
            expiresAt = System.currentTimeMillis() + 3_600_000L
        )
    )

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h800dp")
    fun `compact 360dp bottom navigation displays all four destinations without clipping`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                Box(modifier = Modifier.width(360.dp)) {
                    AllInOneBottomBar(
                        currentTab = MainDestination.REMOTE,
                        onSelect = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        MainDestination.entries.forEach { dest ->
            val node = composeRule.onNodeWithTag("nav_${dest.route}")
            node.assertIsDisplayed()
            node.assertWidthIsAtLeast(48.dp)
            node.assertHeightIsAtLeast(48.dp)
        }

        val navActivityBounds = composeRule.onNodeWithTag("nav_activity").getUnclippedBoundsInRoot()
        val labelBounds = composeRule.onNodeWithText("Activity", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Activity slot (${navActivityBounds.width}) to accommodate full label (${labelBounds.width})",
            navActivityBounds.width >= labelBounds.width
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp")
    fun `ai screen displays clear provider availability indicators across online and offline modes`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                AiVoiceScreen(
                    settings = AppSettings(aiEnabled = true, offlineMode = false),
                    hardware = sampleHardware,
                    aiState = AiUiState.Idle,
                    useOfflineMode = false,
                    voiceState = VoiceUiState(),
                    onToggleOfflineMode = {},
                    onSubmitPrompt = { _, _ -> },
                    onFallbackOffline = {},
                    onStartVoice = {},
                    onStopVoice = {},
                    onExecutePlanned = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ai_provider_status_strip").assertIsDisplayed()
        composeRule.onNodeWithText("Active: Gemini Cloud AI (Firebase)").assertIsDisplayed()
        composeRule.onNodeWithText("Gemini Cloud: Available").assertIsDisplayed()
        composeRule.onNodeWithText("App Check: Enforced").assertIsDisplayed()
        composeRule.onNodeWithText("Offline Engine: Ready").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp")
    fun `automation screen displays enabled paused and last run activity visibility`() {
        val automations = listOf(
            AutomationEntity(
                id = "auto_movie",
                homeId = "home_main",
                name = "Movie Night",
                description = "Dims lights and sets TV audio",
                triggerType = "MANUAL",
                triggerDetail = "Tap to start",
                conditionDetail = "TV paired",
                actionsSpec = "dev_tv:POWER:ON",
                isEnabled = true,
                lastRunStatus = "COMPLETED",
                lastRunAt = System.currentTimeMillis()
            ),
            AutomationEntity(
                id = "auto_sleep",
                homeId = "home_main",
                name = "Goodnight",
                description = "Locks doors and turns off media",
                triggerType = "TIME",
                triggerDetail = "Daily 23:30",
                conditionDetail = "Home idle",
                actionsSpec = "dev_tv:POWER:OFF",
                isEnabled = false
            )
        )
        val runs = listOf(
            AutomationRunEntity(
                id = "run_1",
                automationId = "auto_movie",
                automationName = "Movie Night",
                status = "COMPLETED",
                resultsSummary = "1/1 device confirmed",
                startedAt = 1_700_000_000_000L,
                finishedAt = 1_700_000_000_180L
            )
        )

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.LIGHT) {
                AutomationScreen(
                    homeId = "home_main",
                    devices = sampleDevices,
                    automations = automations,
                    runs = runs,
                    onRunAutomation = {},
                    onToggleAutomation = {},
                    onSaveAutomation = {},
                    onDeleteAutomation = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("automation_summary_strip").assertIsDisplayed()
        composeRule.onNodeWithText("1 Active").assertIsDisplayed()
        composeRule.onNodeWithText("1 Paused").assertIsDisplayed()
        composeRule.onNodeWithText("1 Recorded Run(s)").assertIsDisplayed()
        composeRule.onNodeWithText("Enabled").assertIsDisplayed()
        composeRule.onNodeWithText("Last Run: COMPLETED").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_auto_auto_sleep").assertExists()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp")
    fun `devices screen clearly shows connection state pairing status and granted permission scopes`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.LIGHT) {
                DevicesScreen(
                    devices = sampleDevices,
                    rooms = listOf(RoomEntity("room_living", "home_main", "Living Room")),
                    profiles = emptyList(),
                    groups = emptyList(),
                    discovered = emptyList(),
                    discoveryStatus = "Idle",
                    isScanning = false,
                    activeChallenge = null,
                    sessions = sampleSessions,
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

        composeRule.onNodeWithText("1/2 Online").assertIsDisplayed()
        composeRule.onNodeWithText("1/2 Paired").assertIsDisplayed()
        composeRule.onNodeWithText("Online • CONNECTED").assertIsDisplayed()
        composeRule.onNodeWithText("Paired").assertIsDisplayed()
        composeRule.onNodeWithText("Granted Scopes (2): media, volume").assertIsDisplayed()
        composeRule.onNodeWithTag("pair_device_dev_pc").assertExists()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w840dp-h600dp")
    fun `settings and home screens organize sections cleanly on tablet cream and gold theme`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.LIGHT) {
                SettingsScreen(
                    settings = AppSettings(themeMode = AppThemeMode.LIGHT),
                    homes = listOf(HomeEntity("home_main", "Main Residence", isDefault = true)),
                    devices = sampleDevices,
                    sessions = sampleSessions,
                    history = emptyList(),
                    notifications = emptyList(),
                    securityLogs = emptyList(),
                    plugins = emptyList(),
                    diagnostics = listOf("Wi-Fi connected"),
                    onSelectTheme = {},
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
                    onAddHome = {},
                    onRefreshDiagnostics = {},
                    onRevokeSession = {},
                    onDisconnectAll = {},
                    onMarkNotifsRead = {},
                    onClearNotifs = {},
                    onTogglePlugin = {},
                    onWipeData = {},
                    onExportBackup = { Result.success("") },
                    onImportBackup = { _, _ -> Result.success(0) },
                    onNotifyUser = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Account & Cloud Sync").assertIsDisplayed()
        composeRule.onNodeWithText("Appearance & Region").assertIsDisplayed()
        composeRule.onNodeWithTag("fixed_visual_identity_label").assertIsDisplayed()
        composeRule.onNodeWithText("Graphite • Clean White • Champagne Gold").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w840dp-h600dp")
    fun `home dashboard constrains cards and displays status pills on expanded width`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                HomeDashboardScreen(
                    settings = AppSettings(themeMode = AppThemeMode.DARK_GOLD),
                    hardware = sampleHardware,
                    homes = listOf(HomeEntity("home_main", "Main Residence", isDefault = true)),
                    devices = sampleDevices,
                    sessions = sampleSessions,
                    automations = emptyList(),
                    history = emptyList(),
                    notifications = emptyList(),
                    aiUseOffline = false,
                    companionActive = true,
                    onSelectHome = {},
                    onOpenRemote = {},
                    onQuickPower = {},
                    onRunAutomation = {},
                    onNavigateDevices = {},
                    onNavigateAi = {},
                    onNavigateAutomation = {},
                    onOpenNotifications = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Network: Online").assertIsDisplayed()
        composeRule.onNodeWithText("AI: Gemini Cloud Ready").assertIsDisplayed()
        composeRule.onNodeWithText("Companion: Active").assertIsDisplayed()
        composeRule.onNodeWithTag("home_dashboard_screen")
            .performScrollToNode(hasTestTag("home_ecosystem_hub_card"))
        composeRule.onNodeWithTag("home_ecosystem_hub_card").assertIsDisplayed()
    }
}
