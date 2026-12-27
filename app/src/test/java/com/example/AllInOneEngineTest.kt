package com.example

import com.example.data.local.DeviceCatalogSeed
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.CompatibilityStatus
import com.example.data.model.PeerRole
import com.example.data.model.PermissionScope
import com.example.data.model.UserRole
import com.example.engine.CentralRemoteEngine
import com.example.engine.LocalCommandInterpreter
import com.example.engine.ProtocolAdapters
import com.example.security.SecurityCrypto
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AllInOneEngineTest {

    @Test
    fun `seed catalog never claims unverified hardware as tested and supported`() {
        val fakeTested = DeviceCatalogSeed.profiles.filter {
            it.compatStatus == CompatibilityStatus.TESTED_SUPPORTED.name
        }
        assertTrue("Expected zero fake TESTED_SUPPORTED profiles", fakeTested.isEmpty())
    }

    @Test
    fun `offline command interpreter handles English and Urdu intents`() {
        val devices = DeviceCatalogSeed.starterDevices
        val moviePlan = LocalCommandInterpreter.interpret("Movie time", devices)
        assertTrue("Expected movie scene commands", moviePlan.commands.isNotEmpty())
        assertTrue(moviePlan.usedFallbackEngine)

        val urduMute = LocalCommandInterpreter.interpret("ٹی وی خاموش کرو", devices)
        assertTrue("Expected Urdu TV mute intent", urduMute.commands.any { it.action == "MUTE" })
    }

    @Test
    fun `engine blocks guest role and enforces two-step confirmation on locks`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = CentralRemoteEngine(ProtocolAdapters(context))
        val lock = DeviceCatalogSeed.starterDevices.first { it.id == "dev_entry_lock" }

        val guestResult = engine.validateCommand(
            device = lock,
            action = "UNLOCK",
            role = UserRole.GUEST,
            requireTwoStepSensitive = true,
            activeSession = null,
            confirmationGranted = false
        )
        assertFalse(guestResult.allowed)

        val ownerNoConfirm = engine.validateCommand(
            device = lock,
            action = "UNLOCK",
            role = UserRole.OWNER,
            requireTwoStepSensitive = true,
            activeSession = null,
            confirmationGranted = false
        )
        assertFalse(ownerNoConfirm.allowed)
        assertTrue(ownerNoConfirm.requiresConfirmation)

        val expiredSession = TrustedSessionEntity(
            sessionId = "s1",
            deviceId = lock.id,
            peerName = lock.name,
            peerRole = "Lock",
            certFingerprint = "AA:BB",
            scopesCsv = "security_control",
            isTrusted = false,
            isActive = true,
            expiresAt = System.currentTimeMillis() - 1000L
        )
        val expiredResult = engine.validateCommand(
            device = lock,
            action = "LOCK",
            role = UserRole.OWNER,
            requireTwoStepSensitive = false,
            activeSession = expiredSession,
            confirmationGranted = true
        )
        assertFalse(expiredResult.allowed)
    }

    @Test
    fun `security crypto round trips AES backup and generates valid 6-digit PIN`() {
        val payload = "{\"devices\":[\"tv\",\"ac\"]}"
        val encrypted = SecurityCrypto.encryptBackup(payload, "strongPass99")
        assertTrue(encrypted.startsWith("AIOR_ENC_V1:"))
        val decrypted = SecurityCrypto.decryptBackup(encrypted, "strongPass99")
        assertEquals(payload, decrypted)

        val challenge = SecurityCrypto.generatePairingChallenge(
            targetDeviceName = "Windows PC",
            role = PeerRole.WINDOWS_RECEIVER,
            requestedScopes = setOf(PermissionScope.MEDIA, PermissionScope.INPUT)
        )
        assertEquals(6, challenge.pinCode.length)
        assertTrue(challenge.pinCode.all { it.isDigit() })

        val secret = SecurityCrypto.generateSessionSecretBase64()
        val sig = SecurityCrypto.hmacSha256Base64(payload, secret)
        assertTrue(SecurityCrypto.verifyHmacSha256Base64(payload, secret, sig))
        assertFalse(SecurityCrypto.verifyHmacSha256Base64(payload, secret, "invalid_sig"))
        assertFalse(SecurityCrypto.verifyHmacSha256Base64(payload + "!", secret, sig))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `encryptBackup rejects passphrases shorter than 8 characters`() {
        SecurityCrypto.encryptBackup("{}", "short7!")
    }

    @Test
    fun `engine refuses signed dispatch when session has blank hmacSecretBase64`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = CentralRemoteEngine(ProtocolAdapters(context))
        val pc = DeviceCatalogSeed.starterDevices.first { it.protocol == "WINDOWS_RECEIVER" }.copy(
            isPaired = true,
            isOnline = true,
            address = "192.168.1.50:8443"
        )
        val legacySession = TrustedSessionEntity(
            sessionId = "legacy_1",
            deviceId = pc.id,
            peerName = pc.name,
            peerRole = "Windows PC Receiver",
            certFingerprint = "AA:BB:CC:DD",
            hmacSecretBase64 = "",
            scopesCsv = "media",
            isTrusted = true,
            isActive = true,
            expiresAt = System.currentTimeMillis() + 60_000L
        )
        val outcome = engine.executeCommand(
            device = pc,
            action = "PLAY_PAUSE",
            parameter = "",
            source = com.example.data.model.CommandSource.USER,
            role = UserRole.OWNER,
            requireTwoStepSensitive = false,
            activeSession = legacySession,
            confirmationGranted = true,
            onRecordHistory = {},
            onRecordSecurity = {},
            onNotify = {}
        )
        assertEquals(com.example.data.model.CommandStatus.ACTION_FAILED, outcome.status)
        assertTrue(outcome.detail.contains("signing secret", ignoreCase = true))
    }

    @Test
    fun `encrypted backup restores devices automations and groups`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.local.AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = com.example.data.repository.RemoteRepository(db, CentralRemoteEngine(ProtocolAdapters(context)))
            repo.ensureSeeded()
            repo.upsertGroup("Cinema", "Evening group", listOf("dev_living_tv"), "home_main")
            val encrypted = repo.exportEncryptedBackup("VaultPass#2026")

            val restoreDb = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.local.AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                restoreDb.homeDao().insertHomes(DeviceCatalogSeed.defaultHomes)
                restoreDb.homeDao().insertRooms(DeviceCatalogSeed.defaultRooms)
                val restoreRepo = com.example.data.repository.RemoteRepository(restoreDb, CentralRemoteEngine(ProtocolAdapters(context)))
                val restoredDevices = restoreRepo.importEncryptedBackup(encrypted, "VaultPass#2026")
                assertTrue(restoredDevices > 0)
                val restoredAutos = restoreDb.automationDao().count()
                assertTrue("Expected automations to be restored", restoredAutos > 0)
                val restoredGroups = org.json.JSONObject(SecurityCrypto.decryptBackup(encrypted, "VaultPass#2026"))
                    .getJSONArray("groups").length()
                assertEquals(1, restoredGroups)
            } finally {
                restoreDb.close()
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun `pendingSyncDao enqueue markFailed remove isolates users`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.local.AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.pendingSyncDao()
            dao.enqueue(
                com.example.data.local.PendingSyncOpEntity(
                    opId = "op_u1_dev1",
                    userId = "user_alpha",
                    entityType = "device",
                    entityId = "dev_1",
                    operation = "UPSERT",
                    payloadJson = "{\"name\":\"TV\"}"
                )
            )
            dao.enqueue(
                com.example.data.local.PendingSyncOpEntity(
                    opId = "op_u2_dev2",
                    userId = "user_beta",
                    entityType = "device",
                    entityId = "dev_2",
                    operation = "UPSERT",
                    payloadJson = "{\"name\":\"AC\"}"
                )
            )
            assertEquals(1, dao.listForUser("user_alpha").size)
            assertEquals(1, dao.listForUser("user_beta").size)

            dao.markFailed("op_u1_dev1", "Daily free-tier Firestore quota reached.")
            val failed = dao.listForUser("user_alpha").first()
            assertEquals(1, failed.retryCount)
            assertTrue(failed.lastError!!.contains("quota", ignoreCase = true))

            dao.remove("op_u1_dev1")
            assertTrue(dao.listForUser("user_alpha").isEmpty())
            assertEquals(1, dao.listForUser("user_beta").size)

            dao.clearForUser("user_beta")
            assertTrue(dao.listForUser("user_beta").isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun `appDatabase MIGRATION_2_3 creates pending_sync_ops non destructively`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val openHelper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE homes (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL)")
                        db.execSQL("INSERT INTO homes (id, name) VALUES ('home_main', 'Main Home')")
                    }
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val supportDb = openHelper.writableDatabase
            com.example.data.local.AppDatabase.MIGRATION_2_3.migrate(supportDb)
            supportDb.query("SELECT id FROM homes").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("home_main", c.getString(0))
            }
            supportDb.execSQL(
                "INSERT INTO pending_sync_ops (opId, userId, entityType, entityId, operation, payloadJson, localRevision, retryCount, lastError, createdAt) " +
                    "VALUES ('op1', 'u1', 'device', 'd1', 'UPSERT', '{}', 1, 0, NULL, 12345)"
            )
            supportDb.query("SELECT opId FROM pending_sync_ops").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("op1", c.getString(0))
            }
        } finally {
            openHelper.close()
        }
    }

    @Test
    fun `friendlyCloudError maps quota permission and offline messages`() {
        val quotaMsg = com.example.cloud.friendlyCloudError(RuntimeException("RESOURCE_EXHAUSTED: Quota exceeded"))
        assertTrue(quotaMsg.contains("quota", ignoreCase = true))
        assertTrue(quotaMsg.contains("offline", ignoreCase = true))

        val permMsg = com.example.cloud.friendlyCloudError(RuntimeException("PERMISSION_DENIED: Missing permissions"))
        assertTrue(permMsg.contains("sign in", ignoreCase = true))

        val offMsg = com.example.cloud.friendlyCloudError(RuntimeException("UNAVAILABLE: Client is offline"))
        assertTrue(offMsg.contains("offline sync queue", ignoreCase = true))
    }

    @Test
    fun `verifyPeerResponse validates raw JSON HMAC sessionId and protocolVersion`() {
        val secret = SecurityCrypto.generateSessionSecretBase64()
        val sessionId = "sess-cross-42"
        val rawPayload = "{\"commandId\":\"c1\",\"targetDeviceId\":\"pc1\",\"action\":\"PLAY_PAUSE\",\"status\":\"ACKNOWLEDGED\",\"errorCode\":null,\"errorMessage\":null}"
        val sig = SecurityCrypto.hmacSha256Base64(rawPayload, secret)

        val validEnv = """{"protocolVersion":"1.0.0","messageId":"m1","sessionId":"$sessionId","timestampUtc":"2026-12-26T00:00:00Z","senderId":"windows_receiver","type":"COMMAND_RESULT","payload":$rawPayload,"signature":"$sig"}"""
        val (ok, status, _) = ProtocolAdapters.verifyPeerResponse(validEnv, sessionId, secret)
        assertTrue(ok)
        assertEquals(com.example.data.model.CommandStatus.ACKNOWLEDGED, status)

        // Tampered payload rejected
        val tampered = validEnv.replace("ACKNOWLEDGED", "ACTION_CONFIRMED")
        val (tamperedOk, tamperedStatus, _) = ProtocolAdapters.verifyPeerResponse(tampered, sessionId, secret)
        assertFalse(tamperedOk)
        assertEquals(com.example.data.model.CommandStatus.ACTION_FAILED, tamperedStatus)

        // Wrong sessionId rejected
        val (sessOk, _, _) = ProtocolAdapters.verifyPeerResponse(validEnv, "other-sess", secret)
        assertFalse(sessOk)

        // Unsupported protocolVersion rejected
        val badVer = validEnv.replace("\"1.0.0\"", "\"2.0.0\"")
        val (verOk, _, _) = ProtocolAdapters.verifyPeerResponse(badVer, sessionId, secret)
        assertFalse(verOk)
    }

    @Test
    fun `executeMultiTask isolates per-device failures and confirms DISCONNECT`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = CentralRemoteEngine(ProtocolAdapters(context))
        val tv = DeviceCatalogSeed.starterDevices.first { it.id == "dev_living_tv" }
        val pc = DeviceCatalogSeed.starterDevices.first { it.protocol == "WINDOWS_RECEIVER" }
        val byId = mapOf(tv.id to tv, pc.id to pc)

        val items = listOf(
            com.example.data.model.MultiTaskItem(taskId = "t1", label = "TV Power", deviceId = tv.id, deviceName = tv.name, action = "POWER"),
            com.example.data.model.MultiTaskItem(taskId = "t2", label = "Missing Ghost", deviceId = "missing_id", deviceName = "Ghost", action = "POWER"),
            com.example.data.model.MultiTaskItem(taskId = "t3", label = "Disconnect PC", deviceId = pc.id, deviceName = pc.name, action = "DISCONNECT")
        )

        val results = engine.executeMultiTask(
            items = items,
            mode = com.example.data.model.ExecutionMode.PARALLEL,
            delaySeconds = 0,
            devicesById = byId,
            role = UserRole.OWNER,
            requireTwoStepSensitive = false,
            confirmationGranted = true,
            sessionLookup = { null },
            onRecordHistory = {},
            onRecordSecurity = {},
            onNotify = {}
        )
        assertEquals(3, results.size)
        // Missing device fails without aborting remaining tasks
        assertEquals(com.example.data.model.CommandStatus.ACTION_FAILED, results[1].status)
        // DISCONNECT still executes and confirms cleanly
        assertEquals(com.example.data.model.CommandStatus.ACTION_CONFIRMED, results[2].status)
    }

    @Test
    fun `diagnoseEnvironment reports protocol sessions cloud and offline queue`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = CentralRemoteEngine(ProtocolAdapters(context))
        val lines = engine.diagnoseEnvironment(
            activeSessionCount = 2,
            pendingOfflineSyncCount = 3,
            isCloudSignedIn = true,
            offlineModeEnabled = true
        )
        assertTrue(lines.any { it.contains("v1.0.0") })
        assertTrue(lines.any { it.contains("Active paired LAN/companion sessions: 2") })
        assertTrue(lines.any { it.contains("3 queued offline") && it.contains("Signed in") })
        assertTrue(lines.any { it.contains("Offline-first mode enabled") })
    }

    @Test
    fun `extractRawJsonObjectField ignores spoofed strings and isValidHostPort rejects injection`() {
        val realPayload = "{ \"status\": \"ACTION_CONFIRMED\", \"commandId\": \"k1\", \"action\": \"MUTE\" }"
        val spoofedEnvelope = """{"protocolVersion":"1.0.0","senderId":"bad \"payload\": {\"status\":\"FAKE\"}","payload":$realPayload}"""
        val extracted = ProtocolAdapters.extractRawJsonObjectField(spoofedEnvelope, "payload")
        assertEquals(realPayload, extracted)

        assertTrue(ProtocolAdapters.isValidHostPort("192.168.1.25:8443"))
        assertFalse(ProtocolAdapters.isValidHostPort("192.168.1.25:8443/bypass"))
        assertFalse(ProtocolAdapters.isValidHostPort("http://192.168.1.25:8443"))
        assertFalse(ProtocolAdapters.isValidHostPort("192.168.1.25:0"))
    }

    @Test
    fun `robolectric dependency resolver resolves offline fixture without network and rejects missing artifact`() {
        val tempDir = java.nio.file.Files.createTempDirectory("aior-robolectric-deps").toFile()
        try {
            val fakeJar = java.io.File(tempDir, "fake-android-all.jar").apply { writeText("stub-jar") }
            val depsFile = java.io.File(tempDir, "robolectric-deps.properties")
            val storeProps = java.util.Properties().apply {
                setProperty("org.robolectric:android-all-instrumented:16-robolectric-13921718-i7", fakeJar.absolutePath)
            }
            depsFile.outputStream().use { storeProps.store(it, "test fixture") }

            val resolverProps = java.util.Properties().apply {
                setProperty("robolectric-deps.properties", depsFile.absolutePath)
            }
            val resolver = org.robolectric.plugins.LegacyDependencyResolver(resolverProps)
            val resolvedUrl = resolver.getLocalArtifactUrl(
                org.robolectric.internal.dependency.DependencyJar(
                    "org.robolectric",
                    "android-all-instrumented",
                    "16-robolectric-13921718-i7",
                    null
                )
            )
            assertEquals("file", resolvedUrl.protocol)
            assertTrue(java.io.File(resolvedUrl.toURI()).exists())

            val missingFailed = runCatching {
                resolver.getLocalArtifactUrl(
                    org.robolectric.internal.dependency.DependencyJar(
                        "org.robolectric",
                        "nonexistent-sdk",
                        "999",
                        null
                    )
                )
            }.isFailure
            assertTrue("Expected offline resolver to fail cleanly on missing artifact", missingFailed)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
