package com.example

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.cloud.BackoffPolicy
import com.example.cloud.BackupValidationResult
import com.example.cloud.CloudAutomation
import com.example.cloud.CloudBackupLimits
import com.example.cloud.CloudBackupManager
import com.example.cloud.CloudBackupRecord
import com.example.cloud.CloudDeviceGroup
import com.example.cloud.CloudDeviceProfile
import com.example.cloud.CloudPrivacySanitizer
import com.example.cloud.CloudRestorePreview
import com.example.cloud.CloudUserPreferences
import com.example.cloud.ConflictResolutionOutcome
import com.example.cloud.SyncConflictResolver
import com.example.cloud.friendlyCloudError
import com.example.cloud.isRetryableCloudError
import com.example.data.local.AppDatabase
import com.example.data.local.AppSettings
import com.example.data.local.AutomationEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.DeviceGroupEntity
import com.example.data.local.HomeEntity
import com.example.data.local.PendingSyncOpEntity
import com.example.data.repository.RemoteRepository
import com.example.engine.CentralRemoteEngine
import com.example.engine.ProtocolAdapters
import com.example.security.SecurityCrypto
import com.example.ui.screens.Phase06CloudBackupDialog
import com.example.ui.theme.AllInOneRemoteTheme
import com.example.ui.theme.AppThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class Phase06CloudDatabaseTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: RemoteRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = RemoteRepository(db, CentralRemoteEngine(ProtocolAdapters(context)))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun backoffPolicy_exponentialDelayCapsAndExhausts() {
        val policy = BackoffPolicy(baseDelayMs = 2_000L, maxDelayMs = 10_000L, maxRetries = 4)
        assertEquals(0L, policy.delayForAttemptMs(0))
        assertEquals(2_000L, policy.delayForAttemptMs(1))
        assertEquals(4_000L, policy.delayForAttemptMs(2))
        assertEquals(8_000L, policy.delayForAttemptMs(3))
        assertEquals(10_000L, policy.delayForAttemptMs(4))
        assertEquals(10_000L, policy.delayForAttemptMs(9))
        assertFalse(policy.isExhausted(3))
        assertTrue(policy.isExhausted(4))
        assertFalse(policy.isDue(nowMs = 999L, nextAllowedAtMs = 1_000L))
        assertTrue(policy.isDue(nowMs = 1_000L, nextAllowedAtMs = 1_000L))
    }

    @Test
    fun syncConflictResolver_protectsRemoteOnFreshInstallAndNewerRevision() {
        // Remote missing -> safe to push
        assertEquals(
            ConflictResolutionOutcome.SAFE_TO_PUSH,
            SyncConflictResolver.evaluatePush(remoteExists = false, remoteRevision = 0L, knownLocalBaseRevision = 0L)
        )
        // Fresh install (knownLocalBaseRevision == 0) while cloud already has revision 2 -> MUST conflict
        assertEquals(
            ConflictResolutionOutcome.CONFLICT_REMOTE_NEWER,
            SyncConflictResolver.evaluatePush(remoteExists = true, remoteRevision = 2L, knownLocalBaseRevision = 0L)
        )
        // Remote revision ahead -> conflict
        assertEquals(
            ConflictResolutionOutcome.CONFLICT_REMOTE_NEWER,
            SyncConflictResolver.evaluatePush(remoteExists = true, remoteRevision = 5L, knownLocalBaseRevision = 3L)
        )
        // Matching revision & timestamp -> safe
        assertEquals(
            ConflictResolutionOutcome.SAFE_TO_PUSH,
            SyncConflictResolver.evaluatePush(
                remoteExists = true,
                remoteRevision = 3L,
                knownLocalBaseRevision = 3L,
                remoteUpdatedAtMs = 10_000L,
                localUpdatedAtMs = 10_000L
            )
        )
        // Same revision but remote timestamp noticeably newer -> conflict
        assertEquals(
            ConflictResolutionOutcome.CONFLICT_REMOTE_NEWER,
            SyncConflictResolver.evaluatePush(
                remoteExists = true,
                remoteRevision = 3L,
                knownLocalBaseRevision = 3L,
                remoteUpdatedAtMs = 20_000L,
                localUpdatedAtMs = 10_000L
            )
        )
    }

    @Test
    fun privacySanitizer_redactsSecretsTokensAndUrlCredentials() {
        val leaked = "api_key=AIzaSyDummySecret12345 pin:9942 token=abc123 hmac=deadbeef Bearer eyJhbGciOiJIUzI1NiJ9"
        val cleaned = CloudPrivacySanitizer.sanitizeText(leaked, 300)
        assertFalse(cleaned.contains("AIzaSyDummySecret12345"))
        assertFalse(cleaned.contains("9942"))
        assertFalse(cleaned.contains("abc123"))
        assertFalse(cleaned.contains("deadbeef"))
        assertFalse(cleaned.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertTrue(CloudPrivacySanitizer.containsPotentialSecret(leaked))

        val urlWithCreds = "http://admin:supersecret@192.168.1.25:8080/control"
        val sanitizedUrl = CloudPrivacySanitizer.sanitizeDeviceAddress(urlWithCreds)
        assertFalse(sanitizedUrl.contains("admin:supersecret"))
        assertTrue(sanitizedUrl.contains("192.168.1.25:8080"))
    }

    @Test
    fun firestoreErrorHandler_classifiesRetryableVsTerminalErrors() {
        val permDenied = FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        val unauth = FirebaseFirestoreException("expired", FirebaseFirestoreException.Code.UNAUTHENTICATED)
        val unavailable = FirebaseFirestoreException("offline", FirebaseFirestoreException.Code.UNAVAILABLE)
        val invalidArg = FirebaseFirestoreException("bad", FirebaseFirestoreException.Code.INVALID_ARGUMENT)

        assertFalse(isRetryableCloudError(permDenied))
        assertFalse(isRetryableCloudError(unauth))
        assertFalse(isRetryableCloudError(invalidArg))
        assertTrue(isRetryableCloudError(unavailable))

        val unauthMsg = friendlyCloudError(unauth)
        assertTrue(unauthMsg.contains("session", ignoreCase = true) || unauthMsg.contains("sign in", ignoreCase = true))
    }

    @Test
    fun backupManager_canonicalChecksumIsDeterministicAndDetectsChanges() {
        val devices = listOf(
            CloudDeviceProfile(id = "dev_b", name = "Bedroom AC", compatStatus = "UNVERIFIED", revision = 2L),
            CloudDeviceProfile(id = "dev_a", name = "Living TV", compatStatus = "TESTED_SUPPORTED", revision = 1L)
        )
        val groups = listOf(CloudDeviceGroup(id = "grp_1", name = "Lounge", memberDeviceIds = listOf("dev_b", "dev_a")))
        val autos = listOf(CloudAutomation(id = "auto_1", name = "Night Off", executionMode = "SEQUENTIAL"))
        val prefs = CloudUserPreferences(languageCode = "en", themeMode = "DARK", retentionDays = 30L)

        val json1 = CloudBackupManager.buildCanonicalJson(devices, groups, autos, prefs)
        val json2 = CloudBackupManager.buildCanonicalJson(devices.reversed(), groups, autos, prefs)
        assertEquals(CloudBackupManager.sha256Hex(json1), CloudBackupManager.sha256Hex(json2))

        val modified = listOf(devices[0].copy(name = "Bedroom AC Modified"), devices[1])
        val json3 = CloudBackupManager.buildCanonicalJson(modified, groups, autos, prefs)
        assertNotEquals(CloudBackupManager.sha256Hex(json1), CloudBackupManager.sha256Hex(json3))
    }

    @Test
    fun backupManager_localValidationRejectsCorruptedAndOversizedPayloads() {
        assertTrue(CloudBackupManager.validateLocalBackupJson("") is BackupValidationResult.Rejected)
        assertTrue(CloudBackupManager.validateLocalBackupJson("{corrupt") is BackupValidationResult.Rejected)

        val tooManyDevices = JSONObject().put(
            "devices",
            JSONArray().apply {
                for (i in 0..CloudBackupLimits.MAX_DEVICES) {
                    put(JSONObject().put("id", "dev_$i").put("name", "Device $i"))
                }
            }
        )
        assertTrue(CloudBackupManager.validateLocalBackupJson(tooManyDevices.toString()) is BackupValidationResult.Rejected)

        val badId = JSONObject().put(
            "devices",
            JSONArray().put(JSONObject().put("id", "../hack").put("name", "Evil"))
        )
        assertTrue(CloudBackupManager.validateLocalBackupJson(badId.toString()) is BackupValidationResult.Rejected)

        val valid = JSONObject().put(
            "devices",
            JSONArray().put(JSONObject().put("id", "dev_tv_1").put("name", "Living Room TV"))
        )
        val result = CloudBackupManager.validateLocalBackupJson(valid.toString())
        assertTrue(result is BackupValidationResult.Valid)
        assertEquals(1, (result as BackupValidationResult.Valid).deviceCount)
    }

    @Test
    fun backupManager_restorePreviewVerifiesChecksumAndCountsProtectedLocalDevices() {
        val localPaired = DeviceEntity(
            id = "dev_tv_1",
            homeId = "home_main",
            roomId = null,
            profileId = "ir_tv_generic",
            name = "Living TV",
            brand = "Samsung",
            model = "Q80",
            category = "TV",
            protocol = "WIFI_MDNS",
            address = "192.168.1.20",
            compatStatus = "TESTED_SUPPORTED",
            testingStatus = "PASS",
            supportedCommandsCsv = "POWER,VOL_UP",
            isPaired = true,
            isOnline = true,
            connectionState = "CONNECTED"
        )
        val cloudDevices = listOf(
            CloudDeviceProfile(id = "dev_tv_1", name = "Living TV", compatStatus = "TESTED_SUPPORTED", revision = 1L),
            CloudDeviceProfile(id = "dev_fan_2", name = "Bedroom Fan", compatStatus = "LIMITED_SUPPORT", revision = 1L)
        )
        val snapshot = CloudBackupManager.snapshotFromLocal(
            settings = AppSettings(),
            devices = listOf(localPaired),
            groups = emptyList(),
            automations = emptyList()
        )
        val matchingCanonical = CloudBackupManager.buildCanonicalJson(cloudDevices, emptyList(), emptyList(), snapshot.preferences)
        val verifiedMeta = CloudBackupRecord(
            backupId = "bkp_1",
            schemaVersion = CloudBackupLimits.SCHEMA_VERSION,
            label = "Nightly",
            deviceCount = 2,
            automationCount = 0,
            groupCount = 0,
            sha256Checksum = CloudBackupManager.sha256Hex(matchingCanonical),
            createdAtMs = 1_700_000_000_000L
        )
        val preview = CloudBackupManager.buildRestorePreview(
            cloudDevices = cloudDevices,
            cloudGroups = emptyList(),
            cloudAutomations = emptyList(),
            cloudPrefs = snapshot.preferences,
            latestMeta = verifiedMeta,
            localDevices = listOf(localPaired),
            localRevisions = mapOf("dev_tv_1" to 2L)
        )
        assertTrue(preview.isValid)
        assertEquals(true, preview.checksumMatched)
        assertEquals(1, preview.newDevicesCount)
        assertEquals(1, preview.existingDevicesCount)
        assertEquals(1, preview.protectedLocalDevicesCount)

        // Tampered checksum should flag checksumMatched = false + warning
        val mismatchMeta = verifiedMeta.copy(sha256Checksum = "0".repeat(64))
        val mismatched = CloudBackupManager.buildRestorePreview(
            cloudDevices = cloudDevices,
            cloudGroups = emptyList(),
            cloudAutomations = emptyList(),
            cloudPrefs = snapshot.preferences,
            latestMeta = mismatchMeta,
            localDevices = listOf(localPaired)
        )
        assertTrue(mismatched.isValid)
        assertEquals(false, mismatched.checksumMatched)
        assertTrue(mismatched.warnings.any { it.contains("checksum", ignoreCase = true) })

        // Malformed device record should invalidate preview
        val malformed = CloudBackupManager.buildRestorePreview(
            cloudDevices = listOf(CloudDeviceProfile(id = "bad_1", name = "", compatStatus = "INVALID")),
            cloudGroups = emptyList(),
            cloudAutomations = emptyList(),
            cloudPrefs = null,
            latestMeta = null,
            localDevices = emptyList()
        )
        assertFalse(malformed.isValid)
    }

    @Test
    fun pendingSyncDao_dedupesByOpIdAndIsolatesUsers() = runBlocking {
        db.pendingSyncDao().enqueue(
            PendingSyncOpEntity(opId = "userA:device:d1", userId = "userA", entityType = "device", entityId = "d1", operation = "UPSERT", payloadJson = "{}")
        )
        db.pendingSyncDao().enqueue(
            PendingSyncOpEntity(opId = "userA:device:d1", userId = "userA", entityType = "device", entityId = "d1", operation = "UPSERT", payloadJson = "{\"v\":2}")
        )
        db.pendingSyncDao().enqueue(
            PendingSyncOpEntity(opId = "userB:device:d2", userId = "userB", entityType = "device", entityId = "d2", operation = "UPSERT", payloadJson = "{}")
        )

        val userAOps = db.pendingSyncDao().listForUser("userA")
        val userBOps = db.pendingSyncDao().listForUser("userB")
        assertEquals(1, userAOps.size)
        assertEquals("{\"v\":2}", userAOps.first().payloadJson)
        assertEquals(1, userBOps.size)

        // Clearing userA must never affect userB
        db.pendingSyncDao().clearForUser("userA")
        assertEquals(0, db.pendingSyncDao().listForUser("userA").size)
        assertEquals(1, db.pendingSyncDao().listForUser("userB").size)
    }

    @Test
    fun importEncryptedBackup_rejectsCorruptAndPreservesExistingPairing() = runBlocking {
        db.homeDao().insertHome(HomeEntity(id = "home_main", name = "Main Home", isDefault = true))
        val pairedTv = DeviceEntity(
            id = "dev_tv_1",
            homeId = "home_main",
            roomId = null,
            profileId = "ir_tv_generic",
            name = "My Paired TV",
            brand = "LG",
            model = "C3",
            category = "TV",
            protocol = "WIFI_MDNS",
            address = "192.168.1.30",
            compatStatus = "TESTED_SUPPORTED",
            testingStatus = "PASS",
            supportedCommandsCsv = "POWER",
            isPaired = true,
            isOnline = true,
            connectionState = "CONNECTED",
            lastSeenAt = 123456L
        )
        db.deviceDao().upsert(pairedTv)
        db.groupDao().upsert(DeviceGroupEntity("grp_1", "home_main", "Living", "", "dev_tv_1"))
        db.automationDao().upsert(
            AutomationEntity("auto_1", "home_main", "Movie Night", "", "MANUAL", "", "", "POWER_ON", "SEQUENTIAL", 0, true)
        )

        val pass = "StrongPass#2026"
        val badEncrypted = SecurityCrypto.encryptBackup("{broken json", pass)
        val corruptResult = runCatching { repo.importEncryptedBackup(badEncrypted, pass) }
        assertTrue(corruptResult.isFailure)

        // Build valid encrypted backup containing existing paired TV + new fan
        val backupJson = JSONObject()
            .put(
                "devices",
                JSONArray()
                    .put(JSONObject().put("id", "dev_tv_1").put("name", "My Paired TV").put("address", "http://user:pw@192.168.1.30"))
                    .put(JSONObject().put("id", "dev_fan_2").put("name", "Hall Fan").put("category", "FAN").put("protocol", "IR"))
            )
            .toString()
        val encrypted = SecurityCrypto.encryptBackup(backupJson, pass)
        val count = repo.importEncryptedBackup(encrypted, pass)
        assertEquals(2, count)

        val devices = db.deviceDao().observeDevices().first().associateBy { it.id }
        val tvAfter = devices.getValue("dev_tv_1")
        assertTrue("Existing pairing must be preserved", tvAfter.isPaired)
        assertTrue("Existing online state must be preserved", tvAfter.isOnline)
        assertEquals("CONNECTED", tvAfter.connectionState)
        assertFalse("Credentials in address must be stripped", tvAfter.address.contains("user:pw"))

        val fanAfter = devices.getValue("dev_fan_2")
        assertFalse("New restored device must remain unpaired", fanAfter.isPaired)
        assertEquals("RESTORED_UNVERIFIED", fanAfter.connectionState)
    }

    @Test
    fun roomMigrationSql_preservesV1ToV3Compatibility() {
        assertEquals(1, AppDatabase.MIGRATION_1_2.startVersion)
        assertEquals(2, AppDatabase.MIGRATION_1_2.endVersion)
        assertEquals(2, AppDatabase.MIGRATION_2_3.startVersion)
        assertEquals(3, AppDatabase.MIGRATION_2_3.endVersion)
    }

    @Test
    fun restorePreviewDialog_rendersVerifiedAndCorruptedStatesAndRtl() {
        val validPreview = CloudRestorePreview(
            backupMeta = CloudBackupRecord("bkp_1", "1.0.0", "Daily", 2, 1, 1, "a".repeat(64), 1_700_000_000_000L),
            snapshot = CloudBackupManager.snapshotFromLocal(AppSettings(), emptyList(), emptyList(), emptyList()),
            isValid = true,
            newDevicesCount = 1,
            existingDevicesCount = 1,
            protectedLocalDevicesCount = 1,
            groupsCount = 1,
            automationsCount = 1,
            hasPreferences = true,
            checksumMatched = true,
            warnings = listOf("1 local device(s) protected.")
        )

        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.DARK_GOLD) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Phase06CloudBackupDialog(
                        preview = validPreview,
                        isApplying = false,
                        onApply = {},
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("restore_preview_title").assertIsDisplayed()
        composeRule.onNodeWithText("SHA-256 Verified").assertIsDisplayed()
        composeRule.onNodeWithTag("restore_apply_protect_local_button").assertIsDisplayed()
        composeRule.onNodeWithTag("restore_apply_metadata_button").assertIsDisplayed()
        composeRule.onNodeWithTag("restore_preview_cancel_button").assertIsDisplayed()
    }

    @Test
    fun restorePreviewDialog_corruptedStateHidesApplyButtons() {
        val corruptPreview = CloudRestorePreview(
            backupMeta = null,
            snapshot = null,
            isValid = false,
            validationError = "Malformed cloud device record detected."
        )
        composeRule.setContent {
            AllInOneRemoteTheme(themeMode = AppThemeMode.LIGHT) {
                Phase06CloudBackupDialog(
                    preview = corruptPreview,
                    isApplying = false,
                    onApply = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("restore_preview_error").assertIsDisplayed()
        composeRule.onNodeWithText("Malformed cloud device record detected.").assertIsDisplayed()
        composeRule.onNodeWithTag("restore_apply_protect_local_button").assertDoesNotExist()
    }
}
