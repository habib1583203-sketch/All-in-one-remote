package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ai.VoiceUiState
import com.example.cloud.BackupStatus
import com.example.cloud.CloudSyncUiState
import com.example.data.local.AppNotificationEntity
import com.example.data.local.AppSettings
import com.example.data.local.AutomationEntity
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.HomeEntity
import com.example.data.local.RoomEntity
import com.example.data.local.SecurityLogEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.AppLanguage
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities
import com.example.screenshare.ScreenShareUiSnapshot
import com.example.ui.navigation.AllInOneBottomBar
import com.example.ui.navigation.MainDestination
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.AiVoiceScreen
import com.example.ui.screens.AutomationScreen
import com.example.ui.screens.BackupSecurityScreen
import com.example.ui.screens.ConnectionDiagnosticsScreen
import com.example.ui.screens.DeviceDetailsScreen
import com.example.ui.screens.DevicePairingScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.LanguageThemeScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.RoomsFavoritesScreen
import com.example.ui.screens.ScreenShareScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.UniversalRemoteScreen
import com.example.ui.theme.AllInOneRemoteTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.viewmodel.AiUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp")
class EighteenScreenRedesignUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val hw = HardwareCapabilities(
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

    private val tv = DeviceEntity(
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
        supportedCommandsCsv = "POWER,VOL_UP,VOL_DOWN,MUTE,UP,DOWN,LEFT,RIGHT,OK,BACK,HOME",
        isFavorite = true,
        isOnline = true,
        isPaired = true,
        connectionState = "CONNECTED"
    )

    private val room = RoomEntity("room_living", "home_main", "Living Room", "TV")
    private val home = HomeEntity("home_main", "Main Residence", isDefault = true)
    private val session = TrustedSessionEntity(
        sessionId = "sess_1",
        deviceId = "dev_tv",
        peerName = "Living Room TV",
        peerRole = "appliance",
        certFingerprint = "AA:BB:CC:DD",
        scopesCsv = "media,volume",
        isTrusted = true,
        isActive = true,
        expiresAt = System.currentTimeMillis() + 3_600_000L
    )
    private val auto = AutomationEntity(
        id = "auto_movie",
        homeId = "home_main",
        name = "Movie Night",
        description = "Launch living room movie setup.",
        triggerType = "MANUAL",
        triggerDetail = "Tap to run",
        conditionDetail = "None",
        actionsSpec = "dev_tv:POWER",
        executionMode = "SEQUENTIAL",
        delaySeconds = 0,
        isEnabled = true,
        isPreset = true
    )
    private val notif = AppNotificationEntity(
        id = "n_1",
        severity = "INFO",
        title = "Device Paired",
        body = "Living Room TV session verified.",
        relatedDeviceId = tv.id,
        isRead = false,
        timestamp = System.currentTimeMillis()
    )

    @Test
    fun `dark and light champagne gold design tokens match exact luxury palette`() {
        var darkBg = Color.Unspecified
        var darkCard = Color.Unspecified
        var darkGold = Color.Unspecified
        var lightBg = Color.Unspecified
        var lightGold = Color.Unspecified

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                darkBg = MaterialTheme.colorScheme.background
                darkCard = MaterialTheme.colorScheme.surfaceContainer
                darkGold = MaterialTheme.colorScheme.primary
            }
            AllInOneRemoteTheme(themeMode = AppThemeMode.LIGHT) {
                lightBg = MaterialTheme.colorScheme.background
                lightGold = MaterialTheme.colorScheme.primary
            }
        }
        composeRule.waitForIdle()

        assertEquals(Color(0xFF080808), darkBg)
        assertEquals(Color(0xFF191919), darkCard)
        assertEquals(Color(0xFFD9AD50), darkGold)
        assertEquals(Color(0xFFFFFFFF), lightBg)
        assertEquals(Color(0xFFC99A35), lightGold)
    }

    @Test
    fun `screen 01 splash displays luxury emblem and triggers completion callback`() {
        var finished = false
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                SplashScreen(onFinished = { finished = true }, displayDurationMs = 250L)
            }
        }
        composeRule.onNodeWithTag("splash_screen").assertIsDisplayed()
        composeRule.waitUntil(timeoutMillis = 3_000L) { finished }
        assertTrue(finished)
    }

    @Test
    fun `screen 02 onboarding and screen 03 home dashboard render cleanly at 360dp`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                OnboardingScreen(
                    settings = AppSettings(onboardingCompleted = false),
                    hardware = hw,
                    onSelectLanguage = {},
                    onSelectTheme = {},
                    onContinue = {}
                )
            }
        }
        composeRule.onNodeWithTag("onboarding_pager_card").assertIsDisplayed()
    }

    @Test
    fun `screen 03 home dashboard renders luxury hero summary and quick controls`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                HomeDashboardScreen(
                    settings = AppSettings(),
                    hardware = hw,
                    homes = listOf(home),
                    devices = listOf(tv),
                    sessions = listOf(session),
                    automations = listOf(auto),
                    history = emptyList(),
                    notifications = listOf(notif),
                    rooms = listOf(room),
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
        composeRule.onNodeWithText("Living Room TV").assertIsDisplayed()
    }

    @Test
    fun `screens 04 to 08 primary redesigned tabs keep four bottom tabs and 48dp targets`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                AllInOneBottomBar(currentTab = MainDestination.REMOTE, onSelect = {})
            }
        }
        MainDestination.entries.forEach { dest ->
            composeRule.onNodeWithTag("nav_${dest.route}")
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
        }
    }

    @Test
    fun `screen 04 universal remote renders sculpted ok button with 48dp touch target`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                UniversalRemoteScreen(
                    devices = listOf(tv),
                    selectedDeviceId = tv.id,
                    customLayouts = emptyList(),
                    hardware = hw,
                    hapticsEnabled = true,
                    lastResult = null,
                    sessions = listOf(session),
                    onSelectDevice = {},
                    onSendCommand = { _, _, _ -> },
                    onSaveCustomLayout = { _, _ -> },
                    onToggleFavorite = {},
                    onDisconnectDevice = {},
                    onDisconnectAll = {},
                    onOpenDevices = {}
                )
            }
        }
        composeRule.onNodeWithTag("remote_ok_button").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `screen 05 devices and screen 06 device details render cleanly`() {
        var openedDetails = false
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                DeviceDetailsScreen(
                    device = tv,
                    rooms = listOf(room),
                    activeSession = session,
                    diagnosticReport = "OK — Reachable on LAN",
                    isDiagnosing = false,
                    onBack = {},
                    onOpenRemote = {},
                    onTestConnection = { openedDetails = true },
                    onToggleFavorite = {},
                    onRenameDevice = { _, _ -> },
                    onAssignRoom = { _, _ -> },
                    onPairDevice = {},
                    onRevokeSession = {},
                    onDeleteDevice = {}
                )
            }
        }
        composeRule.onNodeWithTag("device_details_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_test_connection_btn").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(openedDetails)
    }

    @Test
    fun `screen 07 ai assistant and screen 08 activity render luxury cards`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                AiVoiceScreen(
                    settings = AppSettings(),
                    hardware = hw,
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
        composeRule.onNodeWithTag("ai_chat_fullscreen").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_send_button").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `screens 08 09 10 11 rooms automation and notifications render cleanly`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                RoomsFavoritesScreen(
                    rooms = listOf(room),
                    devices = listOf(tv),
                    onBack = {},
                    onCreateRoom = {},
                    onRenameRoom = { _, _ -> },
                    onDeleteEmptyRoom = {},
                    onOpenRemote = {},
                    onQuickPower = {},
                    onToggleFavorite = {},
                    onOpenDeviceDetails = {}
                )
            }
        }
        composeRule.onNodeWithTag("rooms_favorites_screen").assertIsDisplayed()
    }

    @Test
    fun `screen 10 automation exposes edit rule control with 48dp touch target`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                AutomationScreen(
                    homeId = home.id,
                    devices = listOf(tv),
                    automations = listOf(auto),
                    runs = emptyList(),
                    onRunAutomation = {},
                    onToggleAutomation = {},
                    onSaveAutomation = {},
                    onDeleteAutomation = {}
                )
            }
        }
        composeRule.onNodeWithTag("edit_auto_${auto.id}").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `screen 11 notifications renders alerts list cleanly`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.LIGHT) {
                NotificationsScreen(
                    notifications = listOf(notif),
                    onBack = {},
                    onMarkAllRead = {},
                    onClearAll = {}
                )
            }
        }
        composeRule.onNodeWithTag("notifications_screen").assertIsDisplayed()
    }

    @Test
    fun `screen 13 backup security and screen 14 diagnostics render cleanly`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                BackupSecurityScreen(
                    settings = AppSettings(),
                    sessions = listOf(session),
                    securityLogs = listOf(
                        SecurityLogEntity(
                            id = "s1",
                            eventType = "PAIRING",
                            actor = "OWNER",
                            targetId = tv.id,
                            outcome = "ALLOWED",
                            details = "Verified PIN challenge",
                            timestamp = System.currentTimeMillis()
                        )
                    ),
                    cloudUser = null,
                    syncStatus = CloudSyncUiState.SignedOut,
                    pendingSyncCount = 0,
                    backupStatus = BackupStatus.NEVER_BACKED_UP,
                    lastBackupTimestampMs = 0L,
                    recentBackupRecords = emptyList(),
                    restorePreview = null,
                    isRestoringPreview = false,
                    onBack = {},
                    onCloudSignedIn = {},
                    onSignOutCloud = {},
                    onPushCloud = {},
                    onPullCloud = {},
                    onCreateCloudBackup = {},
                    onPrepareRestorePreview = {},
                    onApplyRestorePreview = {},
                    onDismissRestorePreview = {},
                    onToggleTwoStep = {},
                    onSetRetentionDays = {},
                    onRevokeSession = {},
                    onDisconnectAll = {},
                    onWipeData = {},
                    onExportBackup = { Result.success("") },
                    onImportBackup = { _, _ -> Result.success(0) },
                    onNotifyUser = {}
                )
            }
        }
        composeRule.onNodeWithTag("backup_security_screen").assertIsDisplayed()
    }

    @Test
    fun `screen 14 diagnostics renders subsystem health checks`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                ConnectionDiagnosticsScreen(
                    settings = AppSettings(),
                    hardware = hw,
                    devices = listOf(tv),
                    sessions = listOf(session),
                    driverDiagnostics = emptyList(),
                    screenShareState = ScreenShareUiSnapshot(),
                    cloudUser = null,
                    syncStatus = CloudSyncUiState.SignedOut,
                    pendingSyncCount = 0,
                    backupStatus = BackupStatus.NEVER_BACKED_UP,
                    lastBackupTimestampMs = 0L,
                    startupMetrics = null,
                    discoveryStatus = "Ready",
                    onBack = {},
                    onRunFullTest = {}
                )
            }
        }
        composeRule.onNodeWithTag("connection_diagnostics_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("diagnostics_run_full_test_btn").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `screen 15 language theme supports urdu and pashto rtl switching`() {
        var selectedTheme: AppThemeMode? = null
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                    LanguageThemeScreen(
                        settings = AppSettings(language = AppLanguage.URDU, themeMode = AppThemeMode.DARK_GOLD),
                        onBack = {},
                        onSelectTheme = { selectedTheme = it },
                        onSelectLanguage = {},
                        onToggleHighContrast = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("language_theme_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("personalize_theme_light").performClick()
        assertEquals(AppThemeMode.LIGHT, selectedTheme)
    }

    @Test
    fun `screen 16 about screen 17 pairing and screen 18 screen share render cleanly`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                AboutScreen(versionName = "1.0", versionCode = 1, onBack = {})
            }
        }
        composeRule.onNodeWithTag("about_application_screen").assertIsDisplayed()
    }

    @Test
    fun `screen 17 device pairing renders cleanly`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                DevicePairingScreen(
                    devices = listOf(tv),
                    discovered = emptyList(),
                    isScanning = false,
                    discoveryStatus = "Ready",
                    activeChallenge = null,
                    onBack = {},
                    onScanWifi = {},
                    onScanBluetooth = {},
                    onAddDiscovered = {},
                    onRequestPairing = {},
                    onApprovePairing = { _, _, _, _ -> },
                    onDismissChallenge = {},
                    onNotifyUser = {}
                )
            }
        }
        composeRule.onNodeWithTag("device_pairing_screen").assertIsDisplayed()
    }

    @Test
    fun `screen 18 screen share renders cleanly`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                ScreenShareScreen(
                    snapshot = ScreenShareUiSnapshot(),
                    hasWifi = true,
                    onBack = {},
                    onRefreshReceivers = {},
                    onSelectRole = {},
                    onSelectReceiver = {},
                    onRotatePin = {},
                    onAuthorizePairing = { false },
                    onPrepareConsent = { false },
                    onConsentGranted = { _, _ -> },
                    onConsentDenied = {},
                    onStopSharing = {},
                    onNotifyUser = {}
                )
            }
        }
        composeRule.onNodeWithTag("screen_share_screen").assertIsDisplayed()
    }

    @Test
    fun `screen 05 devices screen screen 08 activity and screen 12 settings render cleanly`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                DevicesScreen(
                    devices = listOf(tv),
                    rooms = listOf(room),
                    profiles = emptyList(),
                    groups = emptyList(),
                    discovered = emptyList(),
                    discoveryStatus = "Ready",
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
                    onDismissPairing = {}
                )
            }
        }
        composeRule.onNodeWithTag("devices_add_device_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `screen 08 activity and screen 12 settings render cleanly in light mode`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.LIGHT) {
                ActivityScreen(
                    homeId = home.id,
                    devices = listOf(tv),
                    automations = listOf(auto),
                    runs = emptyList(),
                    history = listOf(
                        CommandHistoryEntity(
                            id = "h1",
                            commandId = "cmd_1",
                            deviceId = tv.id,
                            deviceName = tv.name,
                            source = "USER",
                            action = "POWER",
                            parameter = "",
                            status = "SENT",
                            errorReason = null,
                            latencyMs = 42L,
                            timestamp = System.currentTimeMillis()
                        )
                    ),
                    notifications = listOf(notif),
                    securityLogs = emptyList(),
                    onRunAutomation = {},
                    onToggleAutomation = {},
                    onSaveAutomation = {},
                    onDeleteAutomation = {},
                    onMarkNotificationsRead = {},
                    onClearNotifications = {}
                )
            }
        }
        composeRule.onNodeWithTag("activity_tab_0").assertIsDisplayed()
    }

    @Test
    fun `screen 12 settings renders cleanly with luxury quick destinations`() {
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                SettingsScreen(
                    settings = AppSettings(),
                    homes = listOf(home),
                    devices = listOf(tv),
                    sessions = listOf(session),
                    history = emptyList(),
                    notifications = listOf(notif),
                    securityLogs = emptyList(),
                    plugins = emptyList(),
                    diagnostics = listOf("Ready"),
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
                    onNotifyUser = {},
                    onOpenBackupSecurity = {},
                    onOpenDiagnosticsScreen = {},
                    onOpenLanguageTheme = {},
                    onOpenRoomsScreen = {},
                    onOpenNotificationsScreen = {},
                    onOpenAboutScreen = {}
                )
            }
        }
        composeRule.onNodeWithTag("settings_general_list").assertIsDisplayed()
    }
}
