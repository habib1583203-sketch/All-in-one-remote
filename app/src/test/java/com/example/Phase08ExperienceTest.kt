package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.i18n.MultilingualTextPolicy
import com.example.data.local.AppDatabase
import com.example.data.local.AutomationEntity
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.HomeEntity
import com.example.data.local.RoomEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.HardwareCapabilities
import com.example.data.repository.RemoteRepository
import com.example.engine.CentralRemoteEngine
import com.example.engine.ProtocolAdapters
import com.example.experience.ActivityHistoryFilter
import com.example.experience.ActivityOutcomeFilter
import com.example.experience.AppUpdateMetadataPolicy
import com.example.experience.DashboardStateBuilder
import com.example.experience.NotificationEventPolicy
import com.example.experience.SceneValidator
import com.example.intelligence.CompatibilityEvaluation
import com.example.intelligence.DriverDiagnosticReport
import com.example.intelligence.DriverHealthStatus
import com.example.intelligence.DriverLifecycleState
import com.example.intelligence.IntegrationTier
import com.example.intelligence.IntelligenceCategory
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.Phase08ClearHistoryDialog
import com.example.ui.screens.Phase08DashboardSummaryCard
import com.example.ui.screens.Phase08ManageRoomsContent
import com.example.ui.screens.Phase08RemoveDeviceDialog
import com.example.ui.theme.AllInOneRemoteTheme
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class Phase08ExperienceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var repo: RemoteRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = RemoteRepository(db, CentralRemoteEngine(ProtocolAdapters(context)))
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun sampleDevice(
        id: String = "dev_tv",
        name: String = "Living Room TV",
        roomId: String? = "room_1",
        protocol: String = "INFRARED",
        isPaired: Boolean = false,
        isOnline: Boolean = false,
        isFavorite: Boolean = false,
        isSensitive: Boolean = false,
        commandsCsv: String = "POWER,VOL_UP,VOL_DOWN,MUTE"
    ) = DeviceEntity(
        id = id,
        homeId = "home_main",
        roomId = roomId,
        profileId = "tv_generic_ir",
        name = name,
        brand = "Samsung",
        model = "Q80C",
        category = "ENTERTAINMENT",
        protocol = protocol,
        address = "ir://samsung",
        compatStatus = "SUPPORTED",
        testingStatus = "VERIFIED",
        supportedCommandsCsv = commandsCsv,
        isPaired = isPaired,
        isOnline = isOnline,
        isFavorite = isFavorite,
        isSensitive = isSensitive,
        lastSeenAt = 1_000L
    )

    private fun sampleHistory(
        id: String,
        deviceId: String = "dev_tv",
        deviceName: String = "Living Room TV",
        action: String = "POWER",
        status: String = "ACTION_CONFIRMED",
        timestamp: Long = 2_000L,
        errorReason: String? = null
    ) = CommandHistoryEntity(
        id = id,
        commandId = "cmd_$id",
        deviceId = deviceId,
        deviceName = deviceName,
        source = "REMOTE_UI",
        action = action,
        parameter = "",
        status = status,
        latencyMs = 18L,
        errorReason = errorReason,
        timestamp = timestamp
    )

    @Test
    fun dashboardStateBuilder_computesRealCountsAndDriverHealth() {
        val now = 10_000L
        val devices = listOf(
            sampleDevice(id = "d1", name = "TV", isFavorite = true, isOnline = true),
            sampleDevice(id = "d2", name = "AC", protocol = "WIFI_MDNS", isPaired = true)
        )
        val sessions = listOf(
            TrustedSessionEntity(
                sessionId = "s1",
                deviceId = "d2",
                peerName = "AC",
                peerRole = "RECEIVER",
                certFingerprint = "fp_test",
                scopesCsv = "CONTROL",
                createdAt = now - 1000L,
                expiresAt = now + 60_000L,
                isActive = true
            )
        )
        val history = listOf(
            sampleHistory(id = "h1", deviceId = "d2", deviceName = "AC", action = "POWER", timestamp = 5_000L),
            sampleHistory(id = "h2", deviceId = "d1", deviceName = "TV", action = "MUTE", timestamp = 3_000L)
        )
        val compat = CompatibilityEvaluation(
            isVerified = true,
            integrationTier = IntegrationTier.VERIFIED_WORKING,
            statusLabel = "Verified",
            summary = "Ready",
            factors = emptyList(),
            missingRequirements = emptyList()
        )
        val diagnostics = listOf(
            DriverDiagnosticReport(
                deviceId = "d1",
                deviceName = "TV",
                detectedManufacturer = "Samsung",
                verifiedModel = "Q80C",
                category = IntelligenceCategory.SMART_TV,
                connectionMethod = "INFRARED",
                driverId = "ir_drv",
                driverName = "IR Driver",
                driverVersion = "1.0.0",
                supportedCapabilities = listOf("POWER"),
                requiredHardware = "IR Blaster",
                permissionStatus = "Granted",
                pairingStatus = "Not Required",
                driverHealth = DriverHealthStatus.HEALTHY,
                lifecycleState = DriverLifecycleState.CONNECTED,
                lastSuccessfulCommand = "MUTE",
                lastCommandTimestampMs = 3_000L,
                verificationStatus = IntegrationTier.VERIFIED_WORKING,
                compatibility = compat,
                knownLimitations = "None",
                isDriverEnabled = true
            ),
            DriverDiagnosticReport(
                deviceId = "d2",
                deviceName = "AC",
                detectedManufacturer = "LG",
                verifiedModel = "Dual Inverter",
                category = IntelligenceCategory.AIR_CONDITIONER,
                connectionMethod = "WIFI_MDNS",
                driverId = "wifi_drv",
                driverName = "Wi-Fi Driver",
                driverVersion = "1.0.0",
                supportedCapabilities = listOf("POWER"),
                requiredHardware = "Wi-Fi",
                permissionStatus = "Granted",
                pairingStatus = "Paired",
                driverHealth = DriverHealthStatus.DEGRADED,
                lifecycleState = DriverLifecycleState.DISCONNECTED,
                lastSuccessfulCommand = "POWER",
                lastCommandTimestampMs = 5_000L,
                verificationStatus = IntegrationTier.IMPLEMENTED_UNVERIFIED,
                compatibility = compat.copy(isVerified = false, integrationTier = IntegrationTier.IMPLEMENTED_UNVERIFIED),
                knownLimitations = "Offline",
                isDriverEnabled = true
            )
        )

        val snapshot = DashboardStateBuilder.build(
            devices = devices,
            sessions = sessions,
            history = history,
            driverDiagnostics = diagnostics,
            discoveryStatus = "Scanning LAN",
            isOfflineMode = true,
            hasNetwork = true,
            nowMs = now
        )

        assertEquals(2, snapshot.totalDevices)
        assertEquals(2, snapshot.connectedDevices) // d1 online + d2 active session
        assertEquals(1, snapshot.pairedDevices)
        assertEquals(1, snapshot.favoriteDevices)
        assertEquals(2, snapshot.availableRemotes)
        assertEquals("d2", snapshot.recentlyUsedDevices.first().id)
        assertEquals("Scanning LAN", snapshot.discoveryStatusLabel)
        assertTrue(snapshot.isOffline)
        assertEquals(1, snapshot.healthyDriversCount)
        assertEquals(1, snapshot.degradedOrUnavailableDriversCount)
        assertTrue(snapshot.lastActivityLabel.contains("AC"))
    }

    @Test
    fun repository_roomAndDeviceAndHistoryManagement_worksAndProtectsNonEmptyRoom() = runBlocking {
        db.homeDao().insertHome(HomeEntity(id = "home_main", name = "Main Home"))
        repo.addRoom("home_main", "Bedroom")
        val roomsAfterAdd = repo.rooms.first()
        assertEquals(1, roomsAfterAdd.size)
        val roomId = roomsAfterAdd.first().id

        assertTrue(repo.renameRoom(roomId, "Master Bedroom"))
        assertFalse(repo.renameRoom(roomId, "   "))
        assertEquals("Master Bedroom", repo.rooms.first().first().name)

        db.deviceDao().upsert(sampleDevice(id = "dev_a", name = "Old Name", roomId = roomId))
        assertTrue(repo.renameDevice("dev_a", "Smart TV"))
        assertEquals("Smart TV", repo.devices.first().first().name)

        // Cannot delete room while device is still assigned
        assertFalse(repo.deleteEmptyRoom(roomId))
        assertEquals(1, repo.rooms.first().size)

        // Move device to Unassigned, then empty room can be deleted safely
        repo.assignDeviceRoom("dev_a", null)
        assertEquals(null, repo.devices.first().first().roomId)
        assertTrue(repo.deleteEmptyRoom(roomId))
        assertTrue(repo.rooms.first().isEmpty())

        // History single delete & clear all
        db.commandHistoryDao().insert(sampleHistory("h1"))
        db.commandHistoryDao().insert(sampleHistory("h2"))
        assertEquals(2, repo.commandHistory.first().size)
        repo.deleteCommandHistoryEntry("h1")
        assertEquals(1, repo.commandHistory.first().size)
        assertEquals("h2", repo.commandHistory.first().first().id)
        repo.clearCommandHistory()
        assertTrue(repo.commandHistory.first().isEmpty())
    }

    @Test
    fun sceneValidator_checksMissingDeviceUnverifiedPairingSensitiveAndPartialOutcomes() {
        val now = 20_000L
        val irTv = sampleDevice(id = "tv1", protocol = "INFRARED", commandsCsv = "POWER,MUTE")
        val wifiLock = sampleDevice(id = "lock1", name = "Front Door", protocol = "WIFI_MDNS", isPaired = false, isSensitive = true, commandsCsv = "POWER,UNLOCK")
        val auto = AutomationEntity(
            id = "auto1",
            homeId = "home_main",
            name = "Night Mode",
            description = "Test scene",
            triggerType = "MANUAL",
            triggerDetail = "Tap",
            conditionDetail = "None",
            actionsSpec = "tv1:POWER|tv1:BOGUS|lock1:UNLOCK|missing_id:POWER",
            executionMode = "SEQUENTIAL",
            isEnabled = true
        )

        val result = SceneValidator.validateScene(auto, listOf(irTv, wifiLock), emptyList(), nowMs = now)
        assertFalse(result.canRunAll)
        assertTrue(result.hasPartialIssues)
        assertTrue(result.requiresConfirmation)
        assertEquals(4, result.steps.size)
        assertTrue(result.steps[0].isValid)
        assertFalse(result.steps[1].isValid)
        assertFalse(result.steps[2].isValid)
        assertFalse(result.steps[3].isValid)

        assertTrue(SceneValidator.summarizeExecution(2, 1, false).contains("Partial result"))
        assertTrue(SceneValidator.summarizeExecution(1, 0, true).contains("cancelled"))
        assertTrue(SceneValidator.summarizeExecution(3, 0, false).contains("completed"))
    }

    @Test
    fun activityHistoryFilter_filtersByQueryDeviceAndOutcome() {
        val entries = listOf(
            sampleHistory("h1", deviceId = "tv", deviceName = "Samsung TV", action = "POWER", status = "ACTION_CONFIRMED"),
            sampleHistory("h2", deviceId = "ac", deviceName = "Bedroom AC", action = "TEMP_UP", status = "ACTION_FAILED", errorReason = "Timeout")
        )

        assertEquals(1, ActivityHistoryFilter.filter(entries, "timeout", null, ActivityOutcomeFilter.ALL).size)
        assertEquals(1, ActivityHistoryFilter.filter(entries, "", "tv", ActivityOutcomeFilter.SUCCESS).size)
        assertEquals(0, ActivityHistoryFilter.filter(entries, "", "tv", ActivityOutcomeFilter.FAILED).size)
        assertEquals(1, ActivityHistoryFilter.filter(entries, "", null, ActivityOutcomeFilter.FAILED).size)
    }

    @Test
    fun notificationAndUpdatePolicies_enforcePermissionsCooldownAndBlankRepo() {
        val now = 100_000L
        assertFalse(NotificationEventPolicy.shouldPostNotification(false, true, "k", emptyMap(), now))
        assertFalse(NotificationEventPolicy.shouldPostNotification(true, false, "k", emptyMap(), now))
        assertTrue(NotificationEventPolicy.shouldPostNotification(true, true, "k", emptyMap(), now))
        assertFalse(NotificationEventPolicy.shouldPostNotification(true, true, "k", mapOf("k" to now - 5_000L), now))
        assertTrue(NotificationEventPolicy.shouldPostNotification(true, true, "k", mapOf("k" to now - 35_000L), now))

        val unconfigured = AppUpdateMetadataPolicy.evaluate("", 1, null, null)
        assertFalse(unconfigured.configured)
        assertEquals("Update checking not configured.", unconfigured.label)
        assertTrue(AppUpdateMetadataPolicy.evaluate("owner/repo", 1, 2, "1.1.0").updateAvailable)
        assertFalse(AppUpdateMetadataPolicy.evaluate("owner/repo", 2, 2, "1.1.0").updateAvailable)
    }

    @Test
    fun multilingualPolicy_includesUrduRomanUrduPashtoAndRomanPashto() {
        val langs = MultilingualTextPolicy.supportedAiLanguages
        assertTrue(langs.any { it == "English" })
        assertTrue(langs.any { it.startsWith("Urdu") })
        assertTrue(langs.any { it == "Roman Urdu" })
        assertTrue(langs.any { it.startsWith("Pashto") })
        assertTrue(langs.any { it == "Roman Pashto" })
    }

    @Test
    fun dashboardSummaryCard_rendersInRtlDarkGold() {
        val snapshot = DashboardStateBuilder.build(
            devices = listOf(sampleDevice(isFavorite = true, isOnline = true)),
            sessions = emptyList(),
            history = listOf(sampleHistory("h1")),
            driverDiagnostics = emptyList(),
            discoveryStatus = "Idle",
            isOfflineMode = true,
            hasNetwork = false
        )
        var openedDrivers = false
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                    Phase08DashboardSummaryCard(
                        snapshot = snapshot,
                        onOpenDevices = {},
                        onOpenDrivers = { openedDrivers = true }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("phase08_dashboard_card").assertIsDisplayed()
        composeRule.onNodeWithText("Offline Mode").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_open_drivers").performClick()
        assertTrue(openedDrivers)
    }

    @Test
    fun manageRoomsDialog_blocksDeletingNonEmptyRoomAndAllowsCreate() {
        var createdName = ""
        val rooms = listOf(
            RoomEntity(id = "r1", homeId = "home_main", name = "Living Room"),
            RoomEntity(id = "r2", homeId = "home_main", name = "Storage")
        )
        val devices = listOf(sampleDevice(id = "d1", roomId = "r1"))

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.LIGHT) {
                Phase08ManageRoomsContent(
                    rooms = rooms,
                    devices = devices,
                    onCreateRoom = { createdName = it },
                    onRenameRoom = { _, _ -> },
                    onDeleteEmptyRoom = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("delete_room_r1").assertIsNotEnabled()
        composeRule.onNodeWithTag("manage_rooms_new_input").performTextReplacement("Kitchen")
        composeRule.onNodeWithTag("manage_rooms_add_btn").performClick()
        assertEquals("Kitchen", createdName)
    }

    @Test
    fun removeAndClearDialogs_showHonestSafetyCopy() {
        var confirmed = false
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                Phase08RemoveDeviceDialog(
                    device = sampleDevice(name = "Bedroom TV"),
                    onConfirmRemove = { confirmed = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithText("does NOT unpair", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("cloud backups are NOT", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_remove_device_btn").performClick()
        assertTrue(confirmed)
    }

    @Test
    fun clearHistoryDialog_confirmsDeletion() {
        var cleared = false
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                Phase08ClearHistoryDialog(
                    entryCount = 4,
                    onConfirmClear = { cleared = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithText("4 local command log", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_clear_history_btn").performClick()
        assertTrue(cleared)
    }

    @Test
    fun activityScreen_commandsTabFiltersSearchAndOutcome() {
        val entries = listOf(
            sampleHistory("h1", deviceName = "Samsung TV", action = "POWER", status = "ACTION_CONFIRMED"),
            sampleHistory("h2", deviceName = "LG AC", action = "TEMP_UP", status = "ACTION_FAILED", errorReason = "Unreachable")
        )
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                ActivityScreen(
                    homeId = "home_main",
                    devices = listOf(sampleDevice()),
                    automations = emptyList(),
                    runs = emptyList(),
                    history = entries,
                    notifications = emptyList(),
                    securityLogs = emptyList(),
                    initialTab = 1,
                    onRunAutomation = {},
                    onToggleAutomation = {},
                    onSaveAutomation = {},
                    onDeleteAutomation = {},
                    onMarkNotificationsRead = {},
                    onClearNotifications = {}
                )
            }
        }
        composeRule.onNodeWithTag("history_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("history_outcome_FAILED").performClick()
        composeRule.onNodeWithText("LG AC → TEMP_UP").assertIsDisplayed()
    }
}
