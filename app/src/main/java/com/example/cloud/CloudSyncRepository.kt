package com.example.cloud

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.AppSettings
import com.example.data.local.AutomationEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.DeviceGroupEntity
import com.example.data.local.HomeEntity
import com.example.data.local.PendingSyncOpEntity
import com.example.data.model.AppLanguage
import com.example.ui.theme.AppThemeMode
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

private const val SYNC_TAG = "CloudSyncRepository"
private const val APP_ROOT = "apps/all_in_one_remote/users"
private const val REVISIONS_PREFS = "cloud_sync_revisions"

data class CloudUserInfo(
    val uid: String,
    val displayName: String,
    val email: String?
)

data class SyncSummary(
    val pushedCount: Int = 0,
    val pulledCount: Int = 0,
    val conflictCount: Int = 0,
    val queuedCount: Int = 0,
    val message: String = ""
)

sealed interface CloudSyncUiState {
    data object SignedOut : CloudSyncUiState
    data object Idle : CloudSyncUiState
    data class Syncing(val message: String) : CloudSyncUiState
    data class Success(val summary: SyncSummary) : CloudSyncUiState
    data class Error(val message: String) : CloudSyncUiState
}

/**
 * Owner-isolated Firestore Cloud Sync repository.
 *
 * Security & Quota Guarantees:
 * - Always uses the provisioned named Firestore database (never default).
 * - All reads/writes live under /apps/all_in_one_remote/users/{uid}.
 * - Fails fast if unauthenticated (no anonymous auth).
 * - Never uploads hmacSecretBase64, pairing PINs, or plaintext backup payloads.
 * - Uses FieldValue.serverTimestamp() and omits null optional keys.
 * - Tracks per-document revisions locally for conflict detection.
 */
class CloudSyncRepository(
    private val context: Context,
    private val db: FirebaseFirestore,
    private val localDb: AppDatabase
) {
    constructor(context: Context, localDb: AppDatabase) : this(
        context = context.applicationContext,
        db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id)),
        localDb = localDb
    )

    private val revisionPrefs by lazy {
        context.getSharedPreferences(REVISIONS_PREFS, Context.MODE_PRIVATE)
    }

    private fun userDocRef(userId: String) =
        db.collection("apps").document("all_in_one_remote")
            .collection("users").document(userId)

    private fun requireUserId(): String {
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Please sign in with Google to use cloud sync.")
        }
        return uid
    }

    private fun sanitizeDocId(raw: String, prefix: String = "id"): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        return cleaned.ifBlank { "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(12)}" }
    }

    private fun normalizeLang(code: String): String = when (code.lowercase()) {
        "ur" -> "ur"
        "ps" -> "ps"
        else -> "en"
    }

    private fun normalizeTheme(mode: String): String = when (mode.uppercase()) {
        "LIGHT" -> "LIGHT"
        "SYSTEM" -> "SYSTEM"
        else -> "DARK"
    }

    private fun normalizeCompat(status: String): String = when (status.uppercase()) {
        "TESTED_SUPPORTED", "LIMITED_SUPPORT", "UNVERIFIED", "NOT_SUPPORTED" -> status.uppercase()
        else -> "UNVERIFIED"
    }

    private fun normalizeExecutionMode(mode: String): String = when (mode.uppercase()) {
        "PARALLEL" -> "PARALLEL"
        else -> "SEQUENTIAL"
    }

    private fun revKey(userId: String, entityType: String, docId: String) =
        "$userId|$entityType|$docId"

    private fun getKnownRevision(userId: String, entityType: String, docId: String): Long =
        revisionPrefs.getLong(revKey(userId, entityType, docId), 0L)

    private fun setKnownRevision(userId: String, entityType: String, docId: String, revision: Long) {
        revisionPrefs.edit().putLong(revKey(userId, entityType, docId), revision).apply()
    }

    private fun clearRevisionsForUser(userId: String) {
        val editor = revisionPrefs.edit()
        revisionPrefs.all.keys.filter { it.startsWith("$userId|") }.forEach { editor.remove(it) }
        editor.apply()
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    suspend fun syncUserProfile(
        displayName: String,
        email: String?,
        languageCode: String,
        themeMode: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val path = "$APP_ROOT/$uid"
        val docRef = userDocRef(uid)
        val existing = docRef.get().await()
        val safeName = displayName.trim().ifBlank { "Remote User" }.take(80)
        val safeEmail = email?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
        val safeLang = normalizeLang(languageCode)
        val safeTheme = normalizeTheme(themeMode)

        if (!existing.exists()) {
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "displayName" to safeName,
                "email" to safeEmail,
                "preferredLanguage" to safeLang,
                "themeMode" to safeTheme,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
        } else {
            val updates = mutableMapOf<String, Any?>(
                "displayName" to safeName,
                "email" to safeEmail,
                "preferredLanguage" to safeLang,
                "themeMode" to safeTheme,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.update(updates).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "$APP_ROOT/${Firebase.auth.currentUser?.uid}")
        Result.failure(e)
    }

    private suspend fun writeSyncAudit(
        userId: String,
        entityType: String,
        entityId: String,
        outcome: String,
        detail: String
    ) {
        val eventId = sanitizeDocId("evt_${UUID.randomUUID().toString().replace("-", "").take(16)}", "evt")
        val path = "$APP_ROOT/$userId/syncAudit/$eventId"
        try {
            val map = mapOf(
                "entityType" to entityType.take(40),
                "entityId" to sanitizeDocId(entityId, "doc"),
                "outcome" to outcome,
                "detail" to detail.take(300),
                "createdAt" to FieldValue.serverTimestamp()
            )
            userDocRef(userId).collection("syncAudit").document(eventId).set(map).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
        }
    }

    suspend fun pushAllLocalState(
        settings: AppSettings,
        devices: List<DeviceEntity>,
        groups: List<DeviceGroupEntity>,
        automations: List<AutomationEntity>
    ): Result<SyncSummary> = try {
        val uid = requireUserId()
        var pushed = 0
        var conflicts = 0

        // Ensure profile doc exists/stays updated
        val currentUser = Firebase.auth.currentUser
        syncUserProfile(
            displayName = currentUser?.displayName ?: currentUser?.email?.substringBefore("@") ?: "Remote User",
            email = currentUser?.email,
            languageCode = settings.language.code,
            themeMode = settings.themeMode.name
        ).getOrThrow()

        // Push preferences ('app')
        when (pushPreferencesInternal(uid, settings)) {
            PushOutcome.PUSHED -> pushed++
            PushOutcome.CONFLICT -> conflicts++
        }

        // Push devices (strictly non-secret metadata only)
        for (device in devices) {
            when (pushDeviceInternal(uid, device)) {
                PushOutcome.PUSHED -> pushed++
                PushOutcome.CONFLICT -> conflicts++
            }
        }

        // Push groups
        for (group in groups) {
            when (pushGroupInternal(uid, group)) {
                PushOutcome.PUSHED -> pushed++
                PushOutcome.CONFLICT -> conflicts++
            }
        }

        // Push automations
        for (automation in automations) {
            when (pushAutomationInternal(uid, automation)) {
                PushOutcome.PUSHED -> pushed++
                PushOutcome.CONFLICT -> conflicts++
            }
        }

        val summary = SyncSummary(
            pushedCount = pushed,
            conflictCount = conflicts,
            message = buildString {
                append("Pushed $pushed item(s) to your private cloud space.")
                if (conflicts > 0) append(" $conflicts conflict(s) kept remote version (see Sync Audit).")
            }
        )
        Result.success(summary)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "$APP_ROOT/${Firebase.auth.currentUser?.uid}")
        Result.failure(e)
    }

    private enum class PushOutcome { PUSHED, CONFLICT }

    private suspend fun pushPreferencesInternal(uid: String, settings: AppSettings): PushOutcome {
        val docRef = userDocRef(uid).collection("preferences").document("app")
        val existing = docRef.get().await()
        val knownRev = getKnownRevision(uid, "preference", "app")
        val remoteRev = existing.getLong("revision") ?: 0L

        if (existing.exists() && knownRev > 0L && remoteRev > knownRev) {
            writeSyncAudit(
                userId = uid,
                entityType = "preference",
                entityId = "app",
                outcome = "CONFLICT_REMOTE_WINS",
                detail = "Remote revision $remoteRev newer than local $knownRev"
            )
            return PushOutcome.CONFLICT
        }

        val nextRev = (if (existing.exists()) maxOf(remoteRev, knownRev) + 1L else 1L).coerceAtMost(1_000_000L)
        if (!existing.exists()) {
            docRef.set(
                mapOf(
                    "languageCode" to normalizeLang(settings.language.code),
                    "themeMode" to normalizeTheme(settings.themeMode.name),
                    "highContrast" to settings.highContrast,
                    "lowBandwidthMode" to settings.lowBandwidthMode,
                    "twoStepSensitive" to settings.requireTwoStepSensitive,
                    "retentionDays" to settings.retentionDays.coerceIn(1, 365).toLong(),
                    "revision" to nextRev,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.update(
                mapOf(
                    "languageCode" to normalizeLang(settings.language.code),
                    "themeMode" to normalizeTheme(settings.themeMode.name),
                    "highContrast" to settings.highContrast,
                    "lowBandwidthMode" to settings.lowBandwidthMode,
                    "twoStepSensitive" to settings.requireTwoStepSensitive,
                    "retentionDays" to settings.retentionDays.coerceIn(1, 365).toLong(),
                    "revision" to nextRev,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        setKnownRevision(uid, "preference", "app", nextRev)
        return PushOutcome.PUSHED
    }

    private suspend fun pushDeviceInternal(uid: String, device: DeviceEntity): PushOutcome {
        val docId = sanitizeDocId(device.id, "dev")
        val docRef = userDocRef(uid).collection("devices").document(docId)
        val existing = docRef.get().await()
        val knownRev = getKnownRevision(uid, "device", docId)
        val remoteRev = existing.getLong("revision") ?: 0L

        if (existing.exists() && knownRev > 0L && remoteRev > knownRev) {
            writeSyncAudit(
                userId = uid,
                entityType = "device",
                entityId = docId,
                outcome = "CONFLICT_REMOTE_WINS",
                detail = "Skipped overwrite for '${device.name}' (remote rev $remoteRev > local $knownRev)"
            )
            return PushOutcome.CONFLICT
        }

        val nextRev = (if (existing.exists()) maxOf(remoteRev, knownRev) + 1L else 1L).coerceAtMost(1_000_000L)
        val baseMap = mutableMapOf<String, Any?>(
            "homeId" to device.homeId.take(80).takeIf { it.isNotBlank() },
            "roomId" to device.roomId?.take(80)?.takeIf { it.isNotBlank() },
            "profileId" to device.profileId.take(80).takeIf { it.isNotBlank() },
            "name" to device.name.trim().ifBlank { "Device" }.take(100),
            "brand" to device.brand.take(60),
            "model" to device.model.take(80),
            "category" to device.category.take(40),
            "protocol" to device.protocol.take(40),
            "address" to device.address.take(160),
            "compatStatus" to normalizeCompat(device.compatStatus),
            "supportedCommandsCsv" to device.supportedCommandsCsv.take(1024),
            "favorite" to device.isFavorite,
            "sensitive" to device.isSensitive,
            "revision" to nextRev,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!existing.exists()) {
            baseMap["createdAt"] = FieldValue.serverTimestamp()
            docRef.set(baseMap.filterValues { it != null }).await()
        } else {
            docRef.update(baseMap.filterValues { it != null }).await()
        }
        setKnownRevision(uid, "device", docId, nextRev)
        return PushOutcome.PUSHED
    }

    private suspend fun pushGroupInternal(uid: String, group: DeviceGroupEntity): PushOutcome {
        val docId = sanitizeDocId(group.groupId, "grp")
        val docRef = userDocRef(uid).collection("groups").document(docId)
        val existing = docRef.get().await()
        val knownRev = getKnownRevision(uid, "group", docId)
        val remoteRev = existing.getLong("revision") ?: 0L

        if (existing.exists() && knownRev > 0L && remoteRev > knownRev) {
            writeSyncAudit(
                userId = uid,
                entityType = "group",
                entityId = docId,
                outcome = "CONFLICT_REMOTE_WINS",
                detail = "Skipped overwrite for group '${group.name}' (remote rev $remoteRev > local $knownRev)"
            )
            return PushOutcome.CONFLICT
        }

        val memberIds = group.memberDeviceIdsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(50)
        val nextRev = (if (existing.exists()) maxOf(remoteRev, knownRev) + 1L else 1L).coerceAtMost(1_000_000L)
        val baseMap = mutableMapOf<String, Any?>(
            "homeId" to group.homeId.take(80).takeIf { it.isNotBlank() },
            "name" to group.name.trim().ifBlank { "Group" }.take(80),
            "description" to group.description.take(240),
            "memberDeviceIds" to memberIds,
            "revision" to nextRev,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!existing.exists()) {
            baseMap["createdAt"] = FieldValue.serverTimestamp()
            docRef.set(baseMap.filterValues { it != null }).await()
        } else {
            docRef.update(baseMap.filterValues { it != null }).await()
        }
        setKnownRevision(uid, "group", docId, nextRev)
        return PushOutcome.PUSHED
    }

    private suspend fun pushAutomationInternal(uid: String, automation: AutomationEntity): PushOutcome {
        val docId = sanitizeDocId(automation.id, "auto")
        val docRef = userDocRef(uid).collection("automations").document(docId)
        val existing = docRef.get().await()
        val knownRev = getKnownRevision(uid, "automation", docId)
        val remoteRev = existing.getLong("revision") ?: 0L

        if (existing.exists() && knownRev > 0L && remoteRev > knownRev) {
            writeSyncAudit(
                userId = uid,
                entityType = "automation",
                entityId = docId,
                outcome = "CONFLICT_REMOTE_WINS",
                detail = "Skipped overwrite for automation '${automation.name}' (remote rev $remoteRev > local $knownRev)"
            )
            return PushOutcome.CONFLICT
        }

        val nextRev = (if (existing.exists()) maxOf(remoteRev, knownRev) + 1L else 1L).coerceAtMost(1_000_000L)
        val baseMap = mutableMapOf<String, Any?>(
            "homeId" to automation.homeId.take(80).takeIf { it.isNotBlank() },
            "name" to automation.name.trim().ifBlank { "Automation" }.take(80),
            "description" to automation.description.take(240),
            "triggerType" to automation.triggerType.take(40),
            "triggerDetail" to automation.triggerDetail.take(200),
            "conditionDetail" to automation.conditionDetail.take(200),
            "actionsSpec" to automation.actionsSpec.take(2048),
            "executionMode" to normalizeExecutionMode(automation.executionMode),
            "delaySeconds" to automation.delaySeconds.coerceIn(0, 3600).toLong(),
            "enabled" to automation.isEnabled,
            "revision" to nextRev,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!existing.exists()) {
            baseMap["createdAt"] = FieldValue.serverTimestamp()
            docRef.set(baseMap.filterValues { it != null }).await()
        } else {
            docRef.update(baseMap.filterValues { it != null }).await()
        }
        setKnownRevision(uid, "automation", docId, nextRev)
        return PushOutcome.PUSHED
    }

    /**
     * Pulls owner's cloud devices, groups, automations, and preferences into local Room.
     * Cloud-pulled devices ALWAYS reset to unpaired/offline until explicitly paired locally.
     */
    suspend fun pullCloudState(
        applyPreferences: suspend (AppLanguage, AppThemeMode, Boolean, Boolean, Boolean, Int) -> Unit
    ): Result<SyncSummary> = try {
        val uid = requireUserId()
        val userRef = userDocRef(uid)
        val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        var pulled = 0

        // Ensure a fallback home exists for FK safety
        val localHomes = localDb.homeDao().observeHomes().first()
        val fallbackHomeId = localHomes.firstOrNull()?.id ?: "home_main".also { id ->
            localDb.homeDao().insertHome(HomeEntity(id = id, name = "Main Home", isDefault = true))
        }
        val knownHomeIds = localHomes.map { it.id }.toSet() + fallbackHomeId
        val knownRoomIds = localDb.homeDao().observeRooms().first().map { it.id }.toSet()

        // Pull devices
        val deviceSnap = userRef.collection("devices").get().await()
        for (doc in deviceSnap.documents) {
            val model = doc.toObject(CloudDeviceProfile::class.java, est) ?: continue
            val homeId = model.homeId.takeIf { it in knownHomeIds } ?: fallbackHomeId
            val roomId = model.roomId?.takeIf { it in knownRoomIds }
            localDb.deviceDao().upsert(
                DeviceEntity(
                    id = doc.id,
                    homeId = homeId,
                    roomId = roomId,
                    profileId = model.profileId.ifBlank { "cloud_synced" },
                    name = model.name.ifBlank { "Cloud Device" },
                    brand = model.brand,
                    model = model.model,
                    category = model.category,
                    protocol = model.protocol,
                    address = model.address,
                    compatStatus = model.compatStatus,
                    testingStatus = "Synced from cloud — re-pair locally to control",
                    supportedCommandsCsv = model.supportedCommandsCsv,
                    isFavorite = model.favorite,
                    isOnline = false,
                    isPaired = false,
                    isSensitive = model.sensitive,
                    connectionState = "CLOUD_SYNCED_UNPAIRED",
                    createdAt = model.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                )
            )
            setKnownRevision(uid, "device", doc.id, model.revision)
            pulled++
        }

        // Pull groups
        val groupSnap = userRef.collection("groups").get().await()
        for (doc in groupSnap.documents) {
            val model = doc.toObject(CloudDeviceGroup::class.java, est) ?: continue
            val homeId = model.homeId.takeIf { it in knownHomeIds } ?: fallbackHomeId
            localDb.groupDao().upsert(
                DeviceGroupEntity(
                    groupId = doc.id,
                    homeId = homeId,
                    name = model.name.ifBlank { "Group" },
                    description = model.description,
                    memberDeviceIdsCsv = model.memberDeviceIds.joinToString(","),
                    createdAt = model.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                )
            )
            setKnownRevision(uid, "group", doc.id, model.revision)
            pulled++
        }

        // Pull automations
        val autoSnap = userRef.collection("automations").get().await()
        for (doc in autoSnap.documents) {
            val model = doc.toObject(CloudAutomation::class.java, est) ?: continue
            val homeId = model.homeId.takeIf { it in knownHomeIds } ?: fallbackHomeId
            localDb.automationDao().upsert(
                AutomationEntity(
                    id = doc.id,
                    homeId = homeId,
                    name = model.name.ifBlank { "Automation" },
                    description = model.description,
                    triggerType = model.triggerType,
                    triggerDetail = model.triggerDetail,
                    conditionDetail = model.conditionDetail,
                    actionsSpec = model.actionsSpec,
                    executionMode = model.executionMode,
                    delaySeconds = model.delaySeconds.toInt(),
                    isEnabled = model.enabled,
                    isPreset = false
                )
            )
            setKnownRevision(uid, "automation", doc.id, model.revision)
            pulled++
        }

        // Pull preferences
        val prefDoc = userRef.collection("preferences").document("app").get().await()
        if (prefDoc.exists()) {
            val model = prefDoc.toObject(CloudUserPreferences::class.java, est)
            if (model != null) {
                val lang = AppLanguage.entries.firstOrNull { it.code == model.languageCode } ?: AppLanguage.ENGLISH
                val theme = when (model.themeMode.uppercase()) {
                    "LIGHT" -> AppThemeMode.LIGHT
                    "SYSTEM" -> AppThemeMode.SYSTEM
                    else -> AppThemeMode.DARK_GOLD
                }
                applyPreferences(
                    lang,
                    theme,
                    model.highContrast,
                    model.lowBandwidthMode,
                    model.twoStepSensitive,
                    model.retentionDays.toInt().coerceIn(1, 365)
                )
                setKnownRevision(uid, "preference", "app", model.revision)
                pulled++
            }
        }

        writeSyncAudit(
            userId = uid,
            entityType = "sync",
            entityId = "pull_all",
            outcome = "PULLED",
            detail = "Pulled $pulled record(s) from private cloud namespace"
        )

        Result.success(
            SyncSummary(
                pulledCount = pulled,
                message = "Pulled $pulled record(s). Cloud devices require local re-pairing before control."
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, "$APP_ROOT/${Firebase.auth.currentUser?.uid}")
        Result.failure(e)
    }

    /**
     * Records immutable SHA-256 backup metadata ONLY (no plaintext data or passphrase).
     */
    suspend fun recordBackupMeta(
        deviceCount: Int,
        automationCount: Int,
        groupCount: Int,
        encryptedPayload: String,
        label: String? = "Manual encrypted export"
    ): Result<Unit> = try {
        val uid = requireUserId()
        val backupId = sanitizeDocId("bkp_${System.currentTimeMillis()}", "bkp")
        val checksum = sha256Hex(encryptedPayload)
        val payload = mutableMapOf<String, Any?>(
            "schemaVersion" to "1.0.0",
            "label" to label?.take(80)?.takeIf { it.isNotBlank() },
            "deviceCount" to deviceCount.coerceIn(0, 10_000).toLong(),
            "automationCount" to automationCount.coerceIn(0, 10_000).toLong(),
            "groupCount" to groupCount.coerceIn(0, 10_000).toLong(),
            "sha256Checksum" to checksum,
            "createdAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        userDocRef(uid).collection("backupMeta").document(backupId).set(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "$APP_ROOT/${Firebase.auth.currentUser?.uid}/backupMeta")
        Result.failure(e)
    }

    suspend fun enqueueDeviceOp(userId: String, device: DeviceEntity, operation: String = "UPSERT") {
        val docId = sanitizeDocId(device.id, "dev")
        val json = JSONObject().apply {
            put("id", docId)
            put("homeId", device.homeId)
            put("roomId", device.roomId ?: "")
            put("profileId", device.profileId)
            put("name", device.name)
            put("brand", device.brand)
            put("model", device.model)
            put("category", device.category)
            put("protocol", device.protocol)
            put("address", device.address)
            put("compatStatus", device.compatStatus)
            put("supportedCommandsCsv", device.supportedCommandsCsv)
            put("favorite", device.isFavorite)
            put("sensitive", device.isSensitive)
        }
        val rev = getKnownRevision(userId, "device", docId).coerceAtLeast(1L).toInt()
        localDb.pendingSyncDao().enqueue(
            PendingSyncOpEntity(
                opId = "dev_$docId",
                userId = userId,
                entityType = "device",
                entityId = docId,
                operation = operation,
                payloadJson = json.toString(),
                localRevision = rev
            )
        )
    }

    suspend fun enqueueGroupOp(userId: String, group: DeviceGroupEntity, operation: String = "UPSERT") {
        val docId = sanitizeDocId(group.groupId, "grp")
        val members = JSONArray(group.memberDeviceIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() })
        val json = JSONObject().apply {
            put("groupId", docId)
            put("homeId", group.homeId)
            put("name", group.name)
            put("description", group.description)
            put("memberDeviceIds", members)
        }
        val rev = getKnownRevision(userId, "group", docId).coerceAtLeast(1L).toInt()
        localDb.pendingSyncDao().enqueue(
            PendingSyncOpEntity(
                opId = "grp_$docId",
                userId = userId,
                entityType = "group",
                entityId = docId,
                operation = operation,
                payloadJson = json.toString(),
                localRevision = rev
            )
        )
    }

    suspend fun enqueueAutomationOp(userId: String, automation: AutomationEntity, operation: String = "UPSERT") {
        val docId = sanitizeDocId(automation.id, "auto")
        val json = JSONObject().apply {
            put("id", docId)
            put("homeId", automation.homeId)
            put("name", automation.name)
            put("description", automation.description)
            put("triggerType", automation.triggerType)
            put("triggerDetail", automation.triggerDetail)
            put("conditionDetail", automation.conditionDetail)
            put("actionsSpec", automation.actionsSpec)
            put("executionMode", automation.executionMode)
            put("delaySeconds", automation.delaySeconds)
            put("enabled", automation.isEnabled)
        }
        val rev = getKnownRevision(userId, "automation", docId).coerceAtLeast(1L).toInt()
        localDb.pendingSyncDao().enqueue(
            PendingSyncOpEntity(
                opId = "auto_$docId",
                userId = userId,
                entityType = "automation",
                entityId = docId,
                operation = operation,
                payloadJson = json.toString(),
                localRevision = rev
            )
        )
    }

    suspend fun enqueueRawOp(
        userId: String,
        entityType: String,
        entityId: String,
        operation: String,
        payloadJson: String = "{}"
    ) {
        val safeId = sanitizeDocId(entityId, entityType.take(4))
        localDb.pendingSyncDao().enqueue(
            PendingSyncOpEntity(
                opId = "${entityType}_$safeId",
                userId = userId,
                entityType = entityType,
                entityId = safeId,
                operation = operation,
                payloadJson = payloadJson,
                localRevision = getKnownRevision(userId, entityType, safeId).coerceAtLeast(1L).toInt()
            )
        )
    }

    fun observePendingQueueCount(userId: String): Flow<Int> =
        localDb.pendingSyncDao().observeForUser(userId).map { it.size }

    suspend fun flushOfflineQueue(): Result<SyncSummary> = try {
        val uid = requireUserId()
        val ops = localDb.pendingSyncDao().listForUser(uid)
        var pushed = 0
        var conflicts = 0
        var failed = 0

        for (op in ops) {
            try {
                when (op.operation.uppercase()) {
                    "DELETE" -> {
                        val collection = when (op.entityType) {
                            "device" -> "devices"
                            "group" -> "groups"
                            "automation" -> "automations"
                            else -> null
                        }
                        if (collection != null) {
                            userDocRef(uid).collection(collection)
                                .document(sanitizeDocId(op.entityId))
                                .delete()
                                .await()
                            pushed++
                        }
                        localDb.pendingSyncDao().remove(op.opId)
                    }
                    else -> {
                        val json = JSONObject(op.payloadJson)
                        val outcome = when (op.entityType) {
                            "device" -> pushDeviceInternal(
                                uid,
                                DeviceEntity(
                                    id = op.entityId,
                                    homeId = json.optString("homeId", "home_main"),
                                    roomId = json.optString("roomId").takeIf { it.isNotBlank() },
                                    profileId = json.optString("profileId", "custom"),
                                    name = json.optString("name", "Device"),
                                    brand = json.optString("brand", ""),
                                    model = json.optString("model", ""),
                                    category = json.optString("category", "OTHER"),
                                    protocol = json.optString("protocol", "WIFI_MDNS"),
                                    address = json.optString("address", ""),
                                    compatStatus = json.optString("compatStatus", "UNVERIFIED"),
                                    testingStatus = "Queued sync",
                                    supportedCommandsCsv = json.optString("supportedCommandsCsv", ""),
                                    isFavorite = json.optBoolean("favorite", false),
                                    isSensitive = json.optBoolean("sensitive", false)
                                )
                            )
                            "group" -> {
                                val arr = json.optJSONArray("memberDeviceIds") ?: JSONArray()
                                val members = (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
                                pushGroupInternal(
                                    uid,
                                    DeviceGroupEntity(
                                        groupId = op.entityId,
                                        homeId = json.optString("homeId", "home_main"),
                                        name = json.optString("name", "Group"),
                                        description = json.optString("description", ""),
                                        memberDeviceIdsCsv = members.joinToString(",")
                                    )
                                )
                            }
                            "automation" -> pushAutomationInternal(
                                uid,
                                AutomationEntity(
                                    id = op.entityId,
                                    homeId = json.optString("homeId", "home_main"),
                                    name = json.optString("name", "Automation"),
                                    description = json.optString("description", ""),
                                    triggerType = json.optString("triggerType", "MANUAL"),
                                    triggerDetail = json.optString("triggerDetail", ""),
                                    conditionDetail = json.optString("conditionDetail", ""),
                                    actionsSpec = json.optString("actionsSpec", ""),
                                    executionMode = json.optString("executionMode", "SEQUENTIAL"),
                                    delaySeconds = json.optInt("delaySeconds", 0),
                                    isEnabled = json.optBoolean("enabled", true)
                                )
                            )
                            else -> PushOutcome.PUSHED
                        }
                        if (outcome == PushOutcome.CONFLICT) conflicts++ else pushed++
                        localDb.pendingSyncDao().remove(op.opId)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed++
                localDb.pendingSyncDao().markFailed(op.opId, friendlyCloudError(e).take(200))
                handleFirestoreError(e, OperationType.WRITE, "$APP_ROOT/$uid/${op.entityType}/${op.entityId}")
            }
        }

        val remaining = localDb.pendingSyncDao().listForUser(uid).size
        val summary = SyncSummary(
            pushedCount = pushed,
            conflictCount = conflicts,
            queuedCount = remaining,
            message = buildString {
                append("Flushed queue: $pushed synced")
                if (conflicts > 0) append(", $conflicts conflict(s)")
                if (failed > 0) append(", $failed kept for retry")
                append(".")
            }
        )
        Result.success(summary)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "$APP_ROOT/${Firebase.auth.currentUser?.uid}")
        Result.failure(e)
    }

    /**
     * Bounded real-time listener (limit 20) for owner's sync audit log.
     */
    fun observeSyncAudit(userId: String): Flow<List<CloudSyncAudit>> {
        val path = "$APP_ROOT/$userId/syncAudit"
        val query = userDocRef(userId)
            .collection("syncAudit")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(20)

        return query.snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(CloudSyncAudit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }
            .catch { error ->
                Log.w(SYNC_TAG, "Sync audit listener ended: ${error.message}")
                handleFirestoreError(error, OperationType.LIST, path)
                emit(emptyList())
            }
    }

    /**
     * Deletes all documents in every subcollection under the owner's namespace
     * plus the profile document and local offline sync queue.
     */
    suspend fun deleteAllUserCloudData(userId: String): Result<Unit> = try {
        val userRef = userDocRef(userId)
        val subcollections = listOf("devices", "groups", "automations", "preferences", "backupMeta", "syncAudit")
        for (col in subcollections) {
            val snap = userRef.collection(col).get().await()
            for (doc in snap.documents) {
                doc.reference.delete().await()
            }
        }
        userRef.delete().await()
        localDb.pendingSyncDao().clearForUser(userId)
        clearRevisionsForUser(userId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "$APP_ROOT/$userId")
        Result.failure(e)
    }
}
