package com.example.cloud

import com.example.data.local.AppSettings
import com.example.data.local.AutomationEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.DeviceGroupEntity
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Safety limits for cloud and encrypted local backups.
 * Protects memory, Room storage, and Firestore free-tier quotas.
 */
object CloudBackupLimits {
    const val SCHEMA_VERSION = "1.0.0"
    const val MAX_BACKUP_BYTES = 1_048_576 // 1 MiB safety ceiling
    const val MAX_DEVICES = 250
    const val MAX_GROUPS = 100
    const val MAX_AUTOMATIONS = 200
    const val MAX_STRING_LEN = 2048
    const val MAX_ACTIONS_SPEC_LEN = 2048
}

enum class RestoreApplyMode {
    /** Keeps existing local devices & newer/paired local state untouched while adding missing items. */
    MERGE_PROTECT_LOCAL,
    /** Updates metadata (name/room/favorites/routines) from cloud while ALWAYS preserving local pairing/online state. */
    APPLY_CLOUD_METADATA
}

enum class BackupStatus {
    NEVER_BACKED_UP,
    BACKING_UP,
    CONFIRMED,
    FAILED,
    RESTORE_PREVIEW_READY,
    RESTORED,
    CORRUPTED
}

data class CloudBackupRecord(
    val backupId: String,
    val schemaVersion: String,
    val label: String,
    val deviceCount: Int,
    val automationCount: Int,
    val groupCount: Int,
    val sha256Checksum: String,
    val createdAtMs: Long
)

data class CloudBackupSnapshot(
    val schemaVersion: String,
    val devices: List<CloudDeviceProfile>,
    val groups: List<CloudDeviceGroup>,
    val automations: List<CloudAutomation>,
    val preferences: CloudUserPreferences?,
    val sha256Checksum: String,
    val serializedSizeBytes: Int,
    val createdAtMs: Long
)

data class CloudRestorePreview(
    val backupMeta: CloudBackupRecord?,
    val snapshot: CloudBackupSnapshot?,
    val isValid: Boolean,
    val validationError: String? = null,
    val newDevicesCount: Int = 0,
    val existingDevicesCount: Int = 0,
    val protectedLocalDevicesCount: Int = 0,
    val groupsCount: Int = 0,
    val automationsCount: Int = 0,
    val hasPreferences: Boolean = false,
    val checksumMatched: Boolean? = null,
    val warnings: List<String> = emptyList()
)

sealed interface BackupValidationResult {
    data class Valid(val deviceCount: Int, val groupCount: Int, val automationCount: Int) : BackupValidationResult
    data class Rejected(val reason: String) : BackupValidationResult
}

/**
 * Pure Kotlin backup codec, canonical SHA-256 checksum verifier, corruption detector,
 * and non-destructive restore preview builder.
 */
object CloudBackupManager {

    private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
    private val VALID_COMPAT = setOf("TESTED_SUPPORTED", "LIMITED_SUPPORT", "UNVERIFIED", "NOT_SUPPORTED")
    private val VALID_EXEC_MODE = setOf("SEQUENTIAL", "PARALLEL")
    private val VALID_LANGS = setOf("en", "ur", "ps")
    private val VALID_THEMES = setOf("DARK", "LIGHT", "SYSTEM")

    fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** Produces a deterministic canonical JSON representation of non-secret user state for hashing. */
    fun buildCanonicalJson(
        devices: List<CloudDeviceProfile>,
        groups: List<CloudDeviceGroup>,
        automations: List<CloudAutomation>,
        preferences: CloudUserPreferences?
    ): String {
        val root = JSONObject()
        root.put("schemaVersion", CloudBackupLimits.SCHEMA_VERSION)

        val devArr = JSONArray()
        devices.sortedBy { it.id }.forEach { d ->
            devArr.put(JSONObject().apply {
                put("id", d.id)
                put("homeId", d.homeId)
                put("roomId", d.roomId ?: "")
                put("name", CloudPrivacySanitizer.sanitizeText(d.name, 100))
                put("brand", d.brand.take(60))
                put("model", d.model.take(80))
                put("category", d.category.take(40))
                put("protocol", d.protocol.take(40))
                put("address", CloudPrivacySanitizer.sanitizeDeviceAddress(d.address))
                put("compatStatus", d.compatStatus)
                put("supportedCommandsCsv", d.supportedCommandsCsv.take(1024))
                put("favorite", d.favorite)
                put("sensitive", d.sensitive)
                put("revision", d.revision)
            })
        }
        root.put("devices", devArr)

        val grpArr = JSONArray()
        groups.sortedBy { it.id }.forEach { g ->
            grpArr.put(JSONObject().apply {
                put("id", g.id)
                put("homeId", g.homeId)
                put("name", g.name.take(80))
                put("description", CloudPrivacySanitizer.sanitizeText(g.description, 240))
                put("memberDeviceIds", JSONArray(g.memberDeviceIds.sorted().take(50)))
                put("revision", g.revision)
            })
        }
        root.put("groups", grpArr)

        val autoArr = JSONArray()
        automations.sortedBy { it.id }.forEach { a ->
            autoArr.put(JSONObject().apply {
                put("id", a.id)
                put("homeId", a.homeId)
                put("name", a.name.take(80))
                put("description", CloudPrivacySanitizer.sanitizeText(a.description, 240))
                put("triggerType", a.triggerType.take(40))
                put("triggerDetail", a.triggerDetail.take(200))
                put("conditionDetail", a.conditionDetail.take(200))
                put("actionsSpec", a.actionsSpec.take(CloudBackupLimits.MAX_ACTIONS_SPEC_LEN))
                put("executionMode", a.executionMode)
                put("delaySeconds", a.delaySeconds)
                put("enabled", a.enabled)
                put("revision", a.revision)
            })
        }
        root.put("automations", autoArr)

        if (preferences != null) {
            root.put("preferences", JSONObject().apply {
                put("languageCode", preferences.languageCode)
                put("themeMode", preferences.themeMode)
                put("highContrast", preferences.highContrast)
                put("lowBandwidthMode", preferences.lowBandwidthMode)
                put("twoStepSensitive", preferences.twoStepSensitive)
                put("retentionDays", preferences.retentionDays)
                put("revision", preferences.revision)
            })
        }
        return root.toString()
    }

    /** Creates a sanitized snapshot from local Room entities + settings before cloud backup upload. */
    fun snapshotFromLocal(
        settings: AppSettings,
        devices: List<DeviceEntity>,
        groups: List<DeviceGroupEntity>,
        automations: List<AutomationEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): CloudBackupSnapshot {
        val cloudDevices = devices.take(CloudBackupLimits.MAX_DEVICES).map { d ->
            CloudDeviceProfile(
                id = d.id.take(120),
                homeId = d.homeId.take(80).ifBlank { "home_main" },
                roomId = d.roomId?.take(80)?.takeIf { it.isNotBlank() },
                profileId = d.profileId.take(80),
                name = CloudPrivacySanitizer.sanitizeText(d.name, 100).ifBlank { "Device" },
                brand = d.brand.take(60),
                model = d.model.take(80),
                category = d.category.take(40),
                protocol = d.protocol.take(40),
                address = CloudPrivacySanitizer.sanitizeDeviceAddress(d.address),
                compatStatus = if (d.compatStatus.uppercase() in VALID_COMPAT) d.compatStatus.uppercase() else "UNVERIFIED",
                supportedCommandsCsv = d.supportedCommandsCsv.take(1024),
                favorite = d.isFavorite,
                sensitive = d.isSensitive,
                revision = 1L
            )
        }
        val cloudGroups = groups.take(CloudBackupLimits.MAX_GROUPS).map { g ->
            CloudDeviceGroup(
                id = g.groupId.take(120),
                homeId = g.homeId.take(80).ifBlank { "home_main" },
                name = g.name.take(80).ifBlank { "Group" },
                description = CloudPrivacySanitizer.sanitizeText(g.description, 240),
                memberDeviceIds = g.memberDeviceIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(50),
                revision = 1L
            )
        }
        val cloudAutomations = automations.take(CloudBackupLimits.MAX_AUTOMATIONS).map { a ->
            CloudAutomation(
                id = a.id.take(120),
                homeId = a.homeId.take(80).ifBlank { "home_main" },
                name = a.name.take(80).ifBlank { "Routine" },
                description = CloudPrivacySanitizer.sanitizeText(a.description, 240),
                triggerType = a.triggerType.take(40),
                triggerDetail = a.triggerDetail.take(200),
                conditionDetail = a.conditionDetail.take(200),
                actionsSpec = a.actionsSpec.take(CloudBackupLimits.MAX_ACTIONS_SPEC_LEN),
                executionMode = if (a.executionMode.uppercase() in VALID_EXEC_MODE) a.executionMode.uppercase() else "SEQUENTIAL",
                delaySeconds = a.delaySeconds.coerceIn(0, 3600).toLong(),
                enabled = a.isEnabled,
                revision = 1L
            )
        }
        val cloudPrefs = CloudUserPreferences(
            languageCode = if (settings.language.code in VALID_LANGS) settings.language.code else "en",
            themeMode = when (settings.themeMode.name.uppercase()) {
                "LIGHT" -> "LIGHT"
                "SYSTEM" -> "SYSTEM"
                else -> "DARK"
            },
            highContrast = settings.highContrast,
            lowBandwidthMode = settings.lowBandwidthMode,
            twoStepSensitive = settings.requireTwoStepSensitive,
            retentionDays = settings.retentionDays.coerceIn(1, 365).toLong(),
            revision = 1L
        )
        val canonical = buildCanonicalJson(cloudDevices, cloudGroups, cloudAutomations, cloudPrefs)
        return CloudBackupSnapshot(
            schemaVersion = CloudBackupLimits.SCHEMA_VERSION,
            devices = cloudDevices,
            groups = cloudGroups,
            automations = cloudAutomations,
            preferences = cloudPrefs,
            sha256Checksum = sha256Hex(canonical),
            serializedSizeBytes = canonical.toByteArray(Charsets.UTF_8).size,
            createdAtMs = nowMs
        )
    }

    /** Validates raw JSON backup string (used by local AES-256 restore too) before writing to Room. */
    fun validateLocalBackupJson(rawJson: String): BackupValidationResult {
        val bytes = rawJson.toByteArray(Charsets.UTF_8).size
        if (bytes == 0) return BackupValidationResult.Rejected("Backup payload is empty.")
        if (bytes > CloudBackupLimits.MAX_BACKUP_BYTES) {
            return BackupValidationResult.Rejected("Backup exceeds maximum allowed size (${CloudBackupLimits.MAX_BACKUP_BYTES / 1024} KB).")
        }
        val root = try {
            JSONObject(rawJson)
        } catch (_: Exception) {
            return BackupValidationResult.Rejected("Backup JSON is corrupted or truncated.")
        }
        val devArr = root.optJSONArray("devices") ?: JSONArray()
        val autoArr = root.optJSONArray("automations") ?: JSONArray()
        val grpArr = root.optJSONArray("groups") ?: JSONArray()
        if (devArr.length() > CloudBackupLimits.MAX_DEVICES) {
            return BackupValidationResult.Rejected("Backup contains too many devices (${devArr.length()} > ${CloudBackupLimits.MAX_DEVICES}).")
        }
        if (autoArr.length() > CloudBackupLimits.MAX_AUTOMATIONS) {
            return BackupValidationResult.Rejected("Backup contains too many automations (${autoArr.length()} > ${CloudBackupLimits.MAX_AUTOMATIONS}).")
        }
        if (grpArr.length() > CloudBackupLimits.MAX_GROUPS) {
            return BackupValidationResult.Rejected("Backup contains too many groups (${grpArr.length()} > ${CloudBackupLimits.MAX_GROUPS}).")
        }
        for (i in 0 until devArr.length()) {
            val o = devArr.optJSONObject(i) ?: return BackupValidationResult.Rejected("Corrupted device entry at index $i.")
            val id = o.optString("id")
            val name = o.optString("name")
            if (!VALID_ID_REGEX.matches(id) || name.isBlank() || name.length > 120) {
                return BackupValidationResult.Rejected("Invalid device ID or name at index $i.")
            }
        }
        for (i in 0 until autoArr.length()) {
            val o = autoArr.optJSONObject(i) ?: return BackupValidationResult.Rejected("Corrupted automation entry at index $i.")
            val id = o.optString("id")
            if (!VALID_ID_REGEX.matches(id)) return BackupValidationResult.Rejected("Invalid automation ID at index $i.")
        }
        for (i in 0 until grpArr.length()) {
            val o = grpArr.optJSONObject(i) ?: return BackupValidationResult.Rejected("Corrupted group entry at index $i.")
            val id = o.optString("groupId")
            if (!VALID_ID_REGEX.matches(id)) return BackupValidationResult.Rejected("Invalid group ID at index $i.")
        }
        return BackupValidationResult.Valid(devArr.length(), grpArr.length(), autoArr.length())
    }

    /**
     * Validates a cloud backup snapshot against schema limits, expected backupMeta checksum,
     * and current local Room records to produce a safe preview before any local write occurs.
     */
    fun buildRestorePreview(
        cloudDevices: List<CloudDeviceProfile>,
        cloudGroups: List<CloudDeviceGroup>,
        cloudAutomations: List<CloudAutomation>,
        cloudPrefs: CloudUserPreferences?,
        latestMeta: CloudBackupRecord?,
        localDevices: List<DeviceEntity>,
        localRevisions: Map<String, Long> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): CloudRestorePreview {
        val warnings = mutableListOf<String>()

        if (cloudDevices.size > CloudBackupLimits.MAX_DEVICES ||
            cloudGroups.size > CloudBackupLimits.MAX_GROUPS ||
            cloudAutomations.size > CloudBackupLimits.MAX_AUTOMATIONS
        ) {
            return CloudRestorePreview(
                backupMeta = latestMeta,
                snapshot = null,
                isValid = false,
                validationError = "Cloud backup exceeds safe record limits and was rejected."
            )
        }

        // Validate every record's integrity
        val invalidDevice = cloudDevices.firstOrNull { it.id.isBlank() || it.name.isBlank() || it.compatStatus.uppercase() !in VALID_COMPAT }
        if (invalidDevice != null) {
            return CloudRestorePreview(
                backupMeta = latestMeta,
                snapshot = null,
                isValid = false,
                validationError = "Malformed cloud device record detected ('${invalidDevice.id.take(24)}')."
            )
        }
        if (cloudPrefs != null && (cloudPrefs.languageCode !in VALID_LANGS || cloudPrefs.themeMode.uppercase() !in VALID_THEMES)) {
            warnings += "Cloud preferences contain unrecognized locale/theme values; safe defaults will be used."
        }

        val canonical = buildCanonicalJson(cloudDevices, cloudGroups, cloudAutomations, cloudPrefs)
        val sizeBytes = canonical.toByteArray(Charsets.UTF_8).size
        if (sizeBytes > CloudBackupLimits.MAX_BACKUP_BYTES) {
            return CloudRestorePreview(
                backupMeta = latestMeta,
                snapshot = null,
                isValid = false,
                validationError = "Cloud backup payload exceeds ${CloudBackupLimits.MAX_BACKUP_BYTES / 1024} KB safety limit."
            )
        }

        val computedSha = sha256Hex(canonical)
        val checksumMatched: Boolean? = if (latestMeta != null && latestMeta.sha256Checksum.length == 64) {
            val match = latestMeta.sha256Checksum.equals(computedSha, ignoreCase = true)
            if (!match) {
                warnings += "Cloud state changed since the last backup snapshot checksum. Review carefully before restoring."
            }
            match
        } else {
            null
        }

        val localById = localDevices.associateBy { it.id }
        var newCount = 0
        var existingCount = 0
        var protectedLocal = 0
        cloudDevices.forEach { cd ->
            val local = localById[cd.id]
            if (local == null) {
                newCount++
            } else {
                existingCount++
                val baseRev = localRevisions[cd.id] ?: 0L
                if (local.isPaired || (baseRev > 0L && cd.revision < baseRev)) {
                    protectedLocal++
                }
            }
        }
        if (protectedLocal > 0) {
            warnings += "$protectedLocal local device(s) have active pairing or newer local changes and will be protected."
        }

        val snapshot = CloudBackupSnapshot(
            schemaVersion = CloudBackupLimits.SCHEMA_VERSION,
            devices = cloudDevices,
            groups = cloudGroups,
            automations = cloudAutomations,
            preferences = cloudPrefs,
            sha256Checksum = computedSha,
            serializedSizeBytes = sizeBytes,
            createdAtMs = nowMs
        )

        return CloudRestorePreview(
            backupMeta = latestMeta,
            snapshot = snapshot,
            isValid = true,
            newDevicesCount = newCount,
            existingDevicesCount = existingCount,
            protectedLocalDevicesCount = protectedLocal,
            groupsCount = cloudGroups.size,
            automationsCount = cloudAutomations.size,
            hasPreferences = cloudPrefs != null,
            checksumMatched = checksumMatched,
            warnings = warnings
        )
    }
}
