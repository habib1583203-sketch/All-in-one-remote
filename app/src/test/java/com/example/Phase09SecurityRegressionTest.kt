package com.example

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.cloud.BackoffPolicy
import com.example.cloud.BackupValidationResult
import com.example.cloud.CloudBackupManager
import com.example.cloud.CloudPrivacySanitizer
import com.example.cloud.CloudSyncRepository
import com.example.cloud.ConflictResolutionOutcome
import com.example.cloud.SyncConflictResolver
import com.example.companion.CompanionProtocolClient
import com.example.companion.CompanionScope
import com.example.companion.CompanionSessionManager
import com.example.core.compat.DeviceCompatibility
import com.example.core.compat.OemBucket
import com.example.data.local.AppDatabase
import com.example.data.local.AppSettings
import com.example.data.local.DeviceEntity
import com.example.data.local.HomeEntity
import com.example.data.local.SecurityLogEntity
import com.example.data.model.CommandSource
import com.example.data.model.CommandStatus
import com.example.data.model.HardwareCapabilities
import com.example.data.model.PeerRole
import com.example.data.model.PermissionScope
import com.example.data.model.UserRole
import com.example.data.repository.RemoteRepository
import com.example.discovery.BluetoothDiscoveryManager
import com.example.engine.CentralRemoteEngine
import com.example.engine.ProtocolAdapters
import com.example.engine.SafeEndpointInspector
import com.example.intelligence.SecureCommandGuard
import com.example.screenshare.VideoHandshakeAuth
import com.example.screenshare.WssVideoStreamClient
import com.example.security.AuditSeverity
import com.example.security.Phase09SecurityAuditEngine
import com.example.security.SecurityCrypto
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AllInOneRemoteTheme
import com.example.ui.theme.AppThemeMode
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class Phase09SecurityRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: RemoteRepository
    private lateinit var adapters: ProtocolAdapters
    private lateinit var engine: CentralRemoteEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        adapters = ProtocolAdapters(context)
        engine = CentralRemoteEngine(adapters)
        repo = RemoteRepository(db, engine)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `companion protocol rejects oversized envelopes tampered hmac replay and pin brute force`() {
        val oversized = "a".repeat(CompanionProtocolClient.MAX_ENVELOPE_BYTES + 1)
        assertFalse(CompanionProtocolClient.isWithinEnvelopeLimit(oversized))
        assertTrue(CompanionProtocolClient.isWithinEnvelopeLimit("{\"ok\":true}"))

        val mgr = CompanionSessionManager()
        val pin = mgr.generatePairingPin(ttlSeconds = 60L)
        repeat(5) {
            assertNull(mgr.approveSession("000000", "BruteForce", setOf(CompanionScope.REMOTE_ASSIST_VIEW)))
        }
        // Locked out even if correct PIN submitted after 5 failures
        assertNull(mgr.approveSession(pin, "ValidController", setOf(CompanionScope.REMOTE_ASSIST_VIEW)))

        val freshPin = mgr.generatePairingPin(ttlSeconds = 60L)
        val session = mgr.approveSession(freshPin, "PhoneController", setOf(CompanionScope.REMOTE_ASSIST_VIEW))
        assertNotNull(session)
        session!!

        val payload = """{"action":"STATUS_READ"}"""
        val sig = VideoHandshakeAuth.computeSignatureBase64(payload, session.hmacSecretBase64)

        // Valid envelope succeeds once
        val (ok1, _) = mgr.verifyEnvelope(
            sessionId = session.sessionId,
            messageId = "msg-1",
            rawPayloadJson = payload,
            signatureBase64 = sig,
            requiredScopeKey = CompanionScope.REMOTE_ASSIST_VIEW.key
        )
        assertTrue(ok1)

        // Replay rejected
        val (replayOk, replayReason) = mgr.verifyEnvelope(
            sessionId = session.sessionId,
            messageId = "msg-1",
            rawPayloadJson = payload,
            signatureBase64 = sig,
            requiredScopeKey = CompanionScope.REMOTE_ASSIST_VIEW.key
        )
        assertFalse(replayOk)
        assertTrue(replayReason.contains("Replay", ignoreCase = true))

        // Unapproved scope rejected
        val (scopeOk, scopeReason) = mgr.verifyEnvelope(
            sessionId = session.sessionId,
            messageId = "msg-2",
            rawPayloadJson = payload,
            signatureBase64 = sig,
            requiredScopeKey = CompanionScope.SCREEN_SHARE_CONSENT.key
        )
        assertFalse(scopeOk)
        assertTrue(scopeReason.contains("Scope", ignoreCase = true))

        // Bad HMAC rejected
        val (hmacOk, _) = mgr.verifyEnvelope(
            sessionId = session.sessionId,
            messageId = "msg-3",
            rawPayloadJson = payload,
            signatureBase64 = "bad-sig==",
            requiredScopeKey = CompanionScope.REMOTE_ASSIST_VIEW.key
        )
        assertFalse(hmacOk)
    }

    @Test
    fun `video transport and sanitizers enforce tls redact secrets and bound handshakes`() {
        val statuses = mutableListOf<String>()
        val client = WssVideoStreamClient(
            wssUrl = "ws://192.168.1.55:8445/stream",
            sessionId = "sess-1",
            hmacSecretBase64 = "dGVzdA==",
            onConnected = { statuses += it },
            onDisconnected = { statuses += it }
        )
        assertTrue(client.connect().isFailure)
        assertTrue(statuses.any { it.contains("wss://", ignoreCase = true) })
        client.close()

        val giant = "{".repeat(9000)
        val (okGiant, _) = VideoHandshakeAuth.verifyHelloJson(
            rawJson = giant,
            expectedSessionId = "s",
            hmacSecretBase64 = "k",
            expectedRole = "sender"
        )
        assertFalse(okGiant)

        assertTrue(SafeEndpointInspector.sanitizeText("Authorization: Bearer secret123").contains("Redacted"))
        val scrubbed = CloudPrivacySanitizer.sanitizeText("key=AIzaSyTestFakeKey123456 token=abc999")
        assertFalse(scrubbed.contains("AIzaSyTestFakeKey123456"))
        assertFalse(scrubbed.contains("abc999"))
    }

    @Test
    fun `secure command guard enforces input limits rate limit retries timeout and cancellation`() = runBlocking {
        var clock = 10_000L
        val guard = SecureCommandGuard(
            duplicateWindowMs = 500L,
            maxCommandsPerWindow = 3,
            rateWindowMs = 5_000L,
            maxRetriesPerDevice = 2,
            clockMs = { clock }
        )

        // Control chars / injection rejected
        val crlf = guard.evaluate("dev1", "VOLUME_UP", "10\r\nINJECT", isPaired = true, hasActiveSession = true, requiresPairing = true)
        assertFalse(crlf.allowed)
        assertEquals("INVALID_PARAMETER", crlf.code)

        // Out-of-range AC temperature rejected
        val badTemp = guard.evaluate("dev1", "SET_TEMP", "99", isPaired = true, hasActiveSession = true, requiresPairing = true)
        assertFalse(badTemp.allowed)
        assertEquals("INVALID_PARAMETER", badTemp.code)

        // Unpaired rejected
        val unpaired = guard.evaluate("dev1", "POWER", "", isPaired = false, hasActiveSession = false, requiresPairing = true)
        assertFalse(unpaired.allowed)
        assertEquals("PAIRING_REQUIRED", unpaired.code)

        // Rate limit & duplicate suppression
        assertTrue(guard.evaluate("dev1", "POWER", "", isPaired = true, hasActiveSession = true, requiresPairing = true).allowed)
        val dup = guard.evaluate("dev1", "POWER", "", isPaired = true, hasActiveSession = true, requiresPairing = true)
        assertFalse(dup.allowed)
        assertEquals("DUPLICATE_COMMAND", dup.code)

        clock += 600L
        assertTrue(guard.evaluate("dev1", "VOLUME_UP", "", isPaired = true, hasActiveSession = true, requiresPairing = true).allowed)
        clock += 600L
        assertTrue(guard.evaluate("dev1", "VOLUME_DOWN", "", isPaired = true, hasActiveSession = true, requiresPairing = true).allowed)
        clock += 600L
        val rateLimited = guard.evaluate("dev1", "MUTE", "", isPaired = true, hasActiveSession = true, requiresPairing = true)
        assertFalse(rateLimited.allowed)
        assertEquals("RATE_LIMITED", rateLimited.code)

        // Retry limit bounded
        assertTrue(guard.canRetry("dev1"))
        guard.recordFailure("dev1")
        guard.recordFailure("dev1")
        assertFalse(guard.canRetry("dev1"))

        // Timeout returns Result.failure while CancellationException is rethrown
        val timeoutRes = guard.withBoundedTimeout(timeoutMs = 20L) {
            delay(300L)
            "never"
        }
        assertTrue(timeoutRes.isFailure)

        var propagatedCancel = false
        try {
            guard.withBoundedTimeout<Unit> {
                throw CancellationException("Parent cancelled")
            }
        } catch (_: CancellationException) {
            propagatedCancel = true
        }
        assertTrue(propagatedCancel)
    }

    @Test
    fun `remote repository transactions delete device with session revocation and guard encryption corruption`() = runBlocking {
        db.homeDao().insertHome(HomeEntity("home_main", "Home", isDefault = true))
        val dev = DeviceEntity(
            id = "dev_tx_1",
            homeId = "home_main",
            roomId = null,
            profileId = "prof_1",
            name = "Bedroom TV",
            brand = "Samsung",
            model = "Q60",
            category = "TV",
            protocol = "WIFI_WS",
            address = "192.168.1.40:8002",
            compatStatus = "SUPPORTED",
            testingStatus = "VERIFIED",
            supportedCommandsCsv = "POWER,VOL_UP,MUTE",
            isSensitive = false,
            connectionState = "DISCONNECTED"
        )
        db.deviceDao().upsert(dev)
        val challenge = SecurityCrypto.generatePairingChallenge(
            targetDeviceName = dev.name,
            role = PeerRole.APPLIANCE,
            requestedScopes = setOf(PermissionScope.MEDIA)
        )
        repo.approvePairingSession(dev, challenge, setOf(PermissionScope.MEDIA), true, 12L)
        assertNotNull(db.sessionDao().getActiveForDevice(dev.id))

        // Atomic device deletion must also revoke its active session
        repo.deleteDevice(dev.id)
        assertNull(db.sessionDao().getActiveForDevice(dev.id))
        assertTrue(db.deviceDao().observeDevices().first().none { it.id == dev.id })

        // Expired session at boundary rejected cleanly
        val now = System.currentTimeMillis()
        val expChallenge = SecurityCrypto.generatePairingChallenge(
            targetDeviceName = "Lock",
            role = PeerRole.APPLIANCE,
            requestedScopes = setOf(PermissionScope.POWER)
        )
        db.deviceDao().upsert(dev)
        repo.approvePairingSession(dev, expChallenge, setOf(PermissionScope.POWER), false, 1L)
        val activeSess = db.sessionDao().getActiveForDevice(dev.id)!!
        val expiredBoundary = activeSess.copy(expiresAt = now)
        val cmdRes = engine.executeCommand(
            device = dev.copy(isPaired = true),
            action = "POWER",
            parameter = "",
            source = CommandSource.USER,
            role = UserRole.GUEST,
            requireTwoStepSensitive = true,
            activeSession = expiredBoundary,
            confirmationGranted = false,
            onRecordHistory = {},
            onRecordSecurity = {},
            onNotify = {}
        )
        assertEquals(CommandStatus.ACTION_FAILED, cmdRes.status)

        // Wrong passphrase or corrupted backup fails closed
        val encrypted = SecurityCrypto.encryptBackup("{\"devices\":[]}", "StrongPass123!")
        var decryptFailed = false
        try {
            SecurityCrypto.decryptBackup(encrypted, "WrongPass999!")
        } catch (_: Exception) {
            decryptFailed = true
        }
        assertTrue(decryptFailed)
        assertTrue(CloudBackupManager.validateLocalBackupJson("{corrupted-json") is BackupValidationResult.Rejected)
    }

    @Test
    fun `cloud sync enforces fail-closed auth bounded backoff and conflict protection`() {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val syncRepo = CloudSyncRepository(context, db)
        assertTrue(syncRepo.verifyAuthenticatedSession().isFailure)

        val backoff = BackoffPolicy(baseDelayMs = 2_000L, maxDelayMs = 16_000L, maxRetries = 4)
        assertEquals(2_000L, backoff.delayForAttemptMs(1))
        assertEquals(4_000L, backoff.delayForAttemptMs(2))
        assertEquals(16_000L, backoff.delayForAttemptMs(5))
        assertTrue(backoff.isExhausted(4))

        assertEquals(
            ConflictResolutionOutcome.CONFLICT_REMOTE_NEWER,
            SyncConflictResolver.evaluatePush(remoteExists = true, remoteRevision = 2L, knownLocalBaseRevision = 0L)
        )
    }

    @Test
    fun `android 11 to 16 permission requirements and compatibility notes are accurate`() {
        val api30 = BluetoothDiscoveryManager.requiredRuntimePermissionsForDiscovery(Build.VERSION_CODES.R)
        assertEquals(listOf(Manifest.permission.ACCESS_FINE_LOCATION), api30)

        val api31 = BluetoothDiscoveryManager.requiredRuntimePermissionsForDiscovery(Build.VERSION_CODES.S)
        assertTrue(api31.contains(Manifest.permission.BLUETOOTH_SCAN))
        assertTrue(api31.contains(Manifest.permission.BLUETOOTH_CONNECT))
        assertFalse(api31.contains(Manifest.permission.NEARBY_WIFI_DEVICES))

        val api36 = BluetoothDiscoveryManager.requiredRuntimePermissionsForDiscovery(36)
        assertTrue(api36.contains(Manifest.permission.BLUETOOTH_SCAN))
        assertTrue(api36.contains(Manifest.permission.BLUETOOTH_CONNECT))
        assertTrue(api36.contains(Manifest.permission.NEARBY_WIFI_DEVICES))

        val ownerPerms30 = Phase09SecurityAuditEngine.inspectPermissions(context, Build.VERSION_CODES.R)
        assertFalse(ownerPerms30.any { it.permission == Manifest.permission.BLUETOOTH_SCAN })
        val ownerPerms36 = Phase09SecurityAuditEngine.inspectPermissions(context, 36)
        assertTrue(ownerPerms36.any { it.permission == Manifest.permission.NEARBY_WIFI_DEVICES })
        assertTrue(ownerPerms36.any { it.permission == Manifest.permission.POST_NOTIFICATIONS })

        val huaweiNotes = DeviceCompatibility.buildCompatibilityNotes(
            apiLevel = 33,
            oemBucket = OemBucket.HUAWEI,
            hasGooglePlayServices = false,
            isLowRamDevice = true,
            totalRamMb = 2048L,
            hasIrEmitter = false
        )
        assertTrue(huaweiNotes.any { it.contains("Huawei", ignoreCase = true) })
        assertTrue(huaweiNotes.any { it.contains("Lightweight visual mode", ignoreCase = true) })
    }

    @Test
    fun `diagnostics and security tabs gate admin info for guest`() {
        val guestSnap = Phase09SecurityAuditEngine.inspectAppPosture(
            context = context,
            hardware = HardwareCapabilities(sdkInt = 35),
            sessions = emptyList(),
            settings = AppSettings(activeRole = UserRole.GUEST),
            cloudUser = null,
            syncStatus = com.example.cloud.CloudSyncUiState.SignedOut,
            pendingSyncCount = 0,
            backupStatus = com.example.cloud.BackupStatus.NEVER_BACKED_UP,
            lastBackupTimestampMs = 0L,
            driverDiagnostics = emptyList()
        )
        assertFalse(guestSnap.adminDiagnosticsAllowed)
        assertFalse(guestSnap.checks.any { it.isAdminDetail })

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                SettingsScreen(
                    settings = AppSettings(activeRole = UserRole.GUEST),
                    homes = listOf(HomeEntity("home_main", "Home", isDefault = true)),
                    devices = emptyList(),
                    sessions = emptyList(),
                    history = emptyList(),
                    notifications = emptyList(),
                    securityLogs = listOf(
                        SecurityLogEntity("log_1", "PAIRING_APPROVED", "Owner", "dev_1", "AUTHORIZED", "Test")
                    ),
                    plugins = emptyList(),
                    diagnostics = listOf("Wi-Fi ready"),
                    initialTab = 1,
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
        composeRule.onNodeWithTag("security_privacy_list").performScrollToNode(hasTestTag("admin_diagnostics_restricted_banner"))
        composeRule.onNodeWithTag("admin_diagnostics_restricted_banner").assertIsDisplayed()
    }

    @Test
    fun `health tab renders live security permission posture card for owner`() {
        val ownerSnap = Phase09SecurityAuditEngine.inspectAppPosture(
            context = context,
            hardware = HardwareCapabilities(sdkInt = 35, hasWifi = true, isOnline = false, hasBluetooth = true, isBluetoothEnabled = true),
            sessions = emptyList(),
            settings = AppSettings(activeRole = UserRole.OWNER),
            cloudUser = null,
            syncStatus = com.example.cloud.CloudSyncUiState.SignedOut,
            pendingSyncCount = 0,
            backupStatus = com.example.cloud.BackupStatus.NEVER_BACKED_UP,
            lastBackupTimestampMs = 0L,
            driverDiagnostics = emptyList()
        )
        assertTrue(ownerSnap.adminDiagnosticsAllowed)
        assertTrue(ownerSnap.checks.any { it.id == "crypto_replay" && it.severity == AuditSeverity.PASS })

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                SettingsScreen(
                    settings = AppSettings(activeRole = UserRole.OWNER),
                    homes = listOf(HomeEntity("home_main", "Home", isDefault = true)),
                    devices = emptyList(),
                    sessions = emptyList(),
                    history = emptyList(),
                    notifications = emptyList(),
                    securityLogs = emptyList(),
                    plugins = emptyList(),
                    diagnostics = listOf("Wi-Fi ready"),
                    initialTab = 2,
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
        composeRule.onNodeWithTag("phase09_security_posture_card").assertIsDisplayed()
        composeRule.onNodeWithText("Security, Permissions & Reliability").assertIsDisplayed()
    }
}
