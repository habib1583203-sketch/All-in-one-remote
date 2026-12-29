package com.example.data.repository

import androidx.room.withTransaction
import com.example.cloud.BackupValidationResult
import com.example.cloud.CloudBackupLimits
import com.example.cloud.CloudBackupManager
import com.example.cloud.CloudPrivacySanitizer
import com.example.data.local.AppDatabase
import com.example.data.local.AppNotificationEntity
import com.example.data.local.AutomationEntity
import com.example.data.local.AutomationRunEntity
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.CustomRemoteLayoutEntity
import com.example.data.local.DeviceCatalogSeed
import com.example.data.local.DeviceEntity
import com.example.data.local.DeviceGroupEntity
import com.example.data.local.DeviceProfileEntity
import com.example.data.local.HomeEntity
import com.example.data.local.PluginEntity
import com.example.data.local.RoomEntity
import com.example.data.local.SecurityLogEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.CommandExecutionResult
import com.example.data.model.CommandSource
import com.example.data.model.CommandStatus
import com.example.data.model.CompatibilityStatus
import com.example.data.model.DiscoveredDevice
import com.example.data.model.ExecutionMode
import com.example.data.model.MultiTaskItem
import com.example.data.model.PairingChallenge
import com.example.data.model.PermissionScope
import com.example.data.model.PeerRole
import com.example.data.model.TestingStatus
import com.example.data.model.UserRole
import com.example.engine.CentralRemoteEngine
import com.example.security.SecurityCrypto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class RemoteRepository(
    private val db: AppDatabase,
    val engine: CentralRemoteEngine
) {
    val homes: Flow<List<HomeEntity>> = db.homeDao().observeHomes()
    val rooms: Flow<List<RoomEntity>> = db.homeDao().observeRooms()
    val profiles: Flow<List<DeviceProfileEntity>> = db.deviceProfileDao().observeProfiles()
    val devices: Flow<List<DeviceEntity>> = db.deviceDao().observeDevices()
    val sessions: Flow<List<TrustedSessionEntity>> = db.sessionDao().observeSessions()
    val groups: Flow<List<DeviceGroupEntity>> = db.groupDao().observeGroups()
    val customLayouts: Flow<List<CustomRemoteLayoutEntity>> = db.customLayoutDao().observeLayouts()
    val commandHistory: Flow<List<CommandHistoryEntity>> = db.commandHistoryDao().observeHistory()
    val automations: Flow<List<AutomationEntity>> = db.automationDao().observeAutomations()
    val automationRuns: Flow<List<AutomationRunEntity>> = db.automationDao().observeRuns()
    val notifications: Flow<List<AppNotificationEntity>> = db.notificationDao().observeNotifications()
    val securityLogs: Flow<List<SecurityLogEntity>> = db.securityLogDao().observeLogs()
    val plugins: Flow<List<PluginEntity>> = db.pluginDao().observePlugins()

    suspend fun ensureSeeded() {
        if (db.deviceProfileDao().count() == 0) {
            db.homeDao().insertHomes(DeviceCatalogSeed.defaultHomes)
            db.homeDao().insertRooms(DeviceCatalogSeed.defaultRooms)
            db.deviceProfileDao().insertAll(DeviceCatalogSeed.profiles)
        }
        if (db.deviceDao().count() == 0) {
            db.deviceDao().insertAll(DeviceCatalogSeed.starterDevices)
        }
        if (db.automationDao().count() == 0) {
            db.automationDao().insertAll(DeviceCatalogSeed.presetAutomations)
        }
        if (db.pluginDao().count() == 0) {
            db.pluginDao().insertAll(DeviceCatalogSeed.declarativePlugins)
        }
        db.sessionDao().purgeExpired(System.currentTimeMillis())
    }

    suspend fun addHome(name: String) {
        db.homeDao().insertHome(
            HomeEntity(id = "home_${UUID.randomUUID().toString().take(8)}", name = name.trim())
        )
    }

    suspend fun deleteHome(id: String) = db.homeDao().deleteHome(id)

    suspend fun addRoom(homeId: String, name: String) {
        val clean = name.trim().take(60)
        if (clean.isEmpty()) return
        db.homeDao().insertRoom(
            RoomEntity(
                id = "room_${UUID.randomUUID().toString().take(8)}",
                homeId = homeId,
                name = clean
            )
        )
    }

    suspend fun renameRoom(roomId: String, newName: String): Boolean {
        val clean = newName.trim().take(60)
        if (clean.isEmpty()) return false
        db.homeDao().renameRoom(roomId, clean)
        return true
    }

    /** Safely removes a room only when no devices are currently assigned to it. */
    suspend fun deleteEmptyRoom(roomId: String): Boolean {
        val assigned = db.deviceDao().observeDevices().first().any { it.roomId == roomId }
        if (assigned) return false
        db.homeDao().deleteRoom(roomId)
        return true
    }

    suspend fun renameDevice(deviceId: String, newName: String): Boolean {
        val clean = newName.trim().take(80)
        if (clean.isEmpty()) return false
        db.deviceDao().renameDevice(deviceId, clean)
        return true
    }

    suspend fun assignDeviceRoom(deviceId: String, roomId: String?) {
        db.deviceDao().assignRoom(deviceId, roomId?.takeIf { it.isNotBlank() })
    }

    suspend fun deleteCommandHistoryEntry(id: String) {
        db.commandHistoryDao().deleteById(id)
    }

    suspend fun clearCommandHistory() {
        db.commandHistoryDao().clearAll()
    }

    suspend fun addDeviceFromProfile(
        profile: DeviceProfileEntity,
        customName: String,
        homeId: String,
        roomId: String?,
        address: String
    ): DeviceEntity {
        val device = DeviceEntity(
            id = "dev_${UUID.randomUUID().toString().take(8)}",
            homeId = homeId,
            roomId = roomId,
            profileId = profile.profileId,
            name = customName.ifBlank { "${profile.brand} ${profile.model}" },
            brand = profile.brand,
            model = profile.model,
            category = profile.category,
            protocol = profile.protocol,
            address = address.ifBlank { "Manual Profile — Unpaired" },
            compatStatus = profile.compatStatus,
            testingStatus = profile.testingStatus,
            supportedCommandsCsv = profile.commandsCsv,
            isSensitive = profile.category == "SECURITY",
            connectionState = "DISCONNECTED"
        )
        db.deviceDao().upsert(device)
        db.securityLogDao().insert(
            SecurityLogEntity(
                id = UUID.randomUUID().toString(),
                eventType = "DEVICE_ADDED",
                actor = "User",
                targetId = device.id,
                outcome = "SUCCESS",
                details = "Added ${device.name} (${device.compatStatus})"
            )
        )
        return device
    }

    suspend fun addDiscoveredDevice(
        peer: DiscoveredDevice,
        homeId: String,
        roomId: String?
    ): DeviceEntity {
        val protocolName = when (peer.role) {
            PeerRole.WINDOWS_RECEIVER -> "WINDOWS_RECEIVER"
            PeerRole.ANDROID_COMPANION -> "ANDROID_COMPANION"
            else -> peer.protocol.name
        }
        val commandsCsv = when (peer.role) {
            PeerRole.WINDOWS_RECEIVER ->
                "MOUSE_PAD,KEYBOARD_TEXT,PLAY_PAUSE,NEXT,PREV,VOL_UP,VOL_DOWN,MUTE,SLIDE_NEXT,SLIDE_PREV,CLIPBOARD_SYNC,FILE_SEND,LOCK_PC,STATUS_READ,DISCONNECT"
            PeerRole.ANDROID_COMPANION ->
                "SCREEN_SHARE_CONSENT,REMOTE_ASSIST,CLIPBOARD_SYNC,FILE_SEND,STATUS_READ,DISCONNECT"
            else -> "POWER,VOL_UP,VOL_DOWN,MUTE,PLAY_PAUSE,STATUS_READ,DISCONNECT"
        }
        val device = DeviceEntity(
            id = "dev_${peer.id.replace(Regex("[^a-zA-Z0-9_]"), "_").take(28)}",
            homeId = homeId,
            roomId = roomId,
            profileId = "discovered_${peer.protocol.name.lowercase()}",
            name = peer.name.ifBlank { "Discovered Peer" },
            brand = peer.role.label,
            model = peer.protocol.displayLabel,
            category = if (peer.role == PeerRole.APPLIANCE) "ENTERTAINMENT" else "OTHER",
            protocol = protocolName,
            address = peer.address,
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            supportedCommandsCsv = commandsCsv,
            isFavorite = false,
            isOnline = false,
            isPaired = false,
            isSensitive = peer.role != PeerRole.APPLIANCE,
            connectionState = "DISCOVERED_UNPAIRED"
        )
        db.deviceDao().upsert(device)
        db.securityLogDao().insert(
            SecurityLogEntity(
                id = UUID.randomUUID().toString(),
                eventType = "DISCOVERED_PEER_ADDED",
                actor = "User",
                targetId = device.id,
                outcome = "UNPAIRED",
                details = "Added ${device.name} (${peer.address}) from ${peer.protocol.displayLabel}; pairing still required."
            )
        )
        return device
    }

    suspend fun toggleFavorite(deviceId: String, isFavorite: Boolean) =
        db.deviceDao().setFavorite(deviceId, isFavorite)

    /** Updates a device's user-friendly name and optional room assignment safely without schema changes. */
    suspend fun updateDeviceIdentity(deviceId: String, friendlyName: String, roomId: String?): DeviceEntity? {
        val current = db.deviceDao().getById(deviceId) ?: return null
        val cleanName = friendlyName.trim().take(48).ifBlank { current.name }
        val updated = current.copy(name = cleanName, roomId = roomId)
        db.deviceDao().upsert(updated)
        db.securityLogDao().insert(
            SecurityLogEntity(
                id = UUID.randomUUID().toString(),
                eventType = "DEVICE_RENAMED",
                actor = "User",
                targetId = deviceId,
                outcome = "SUCCESS",
                details = "Updated friendly name to '$cleanName' (room=${roomId ?: "unassigned"})."
            )
        )
        return updated
    }

    suspend fun deleteDevice(deviceId: String) {
        db.withTransaction {
            db.sessionDao().getActiveForDevice(deviceId)?.let { active ->
                db.sessionDao().revoke(active.sessionId)
            }
            db.deviceDao().deleteById(deviceId)
            db.securityLogDao().insert(
                SecurityLogEntity(
                    id = UUID.randomUUID().toString(),
                    eventType = "DEVICE_REMOVED",
                    actor = "User",
                    targetId = deviceId,
                    outcome = "SUCCESS",
                    details = "Device and associated sessions removed."
                )
            )
        }
    }

    suspend fun saveCustomLayout(deviceId: String, orderedButtons: List<String>) {
        db.customLayoutDao().upsert(
            CustomRemoteLayoutEntity(
                id = "layout_$deviceId",
                deviceId = deviceId,
                buttonOrderCsv = orderedButtons.joinToString(",")
            )
        )
    }

    suspend fun upsertGroup(name: String, description: String, memberIds: List<String>, homeId: String) {
        db.groupDao().upsert(
            DeviceGroupEntity(
                groupId = "grp_${UUID.randomUUID().toString().take(8)}",
                homeId = homeId,
                name = name.trim(),
                description = description.trim(),
                memberDeviceIdsCsv = memberIds.joinToString(",")
            )
        )
    }

    suspend fun deleteGroup(groupId: String) = db.groupDao().delete(groupId)

    suspend fun approvePairingSession(
        device: DeviceEntity,
        challenge: PairingChallenge,
        approvedScopes: Set<PermissionScope>,
        trustPermanently: Boolean,
        durationHours: Long
    ) {
        val session = TrustedSessionEntity(
            sessionId = UUID.randomUUID().toString(),
            deviceId = device.id,
            peerName = device.name,
            peerRole = challenge.role.label,
            certFingerprint = challenge.certFingerprint,
            hmacSecretBase64 = SecurityCrypto.generateSessionSecretBase64(),
            scopesCsv = approvedScopes.joinToString(",") { it.key },
            isTrusted = trustPermanently,
            isActive = true,
            expiresAt = System.currentTimeMillis() + durationHours * 3_600_000L
        )
        db.withTransaction {
            db.sessionDao().upsert(session)
            db.deviceDao().updatePaired(device.id, paired = true, state = "PAIRED_LOCAL", online = false)
            db.securityLogDao().insert(
                SecurityLogEntity(
                    id = UUID.randomUUID().toString(),
                    eventType = "PAIRING_APPROVED",
                    actor = "Owner",
                    targetId = device.id,
                    outcome = "AUTHORIZED",
                    details = "Scopes=${approvedScopes.joinToString { it.key }}, Trusted=$trustPermanently"
                )
            )
        }
    }

    suspend fun revokeSession(session: TrustedSessionEntity) {
        db.withTransaction {
            db.sessionDao().revoke(session.sessionId)
            db.deviceDao().updatePaired(session.deviceId, paired = false, state = "DISCONNECTED", online = false)
            db.securityLogDao().insert(
                SecurityLogEntity(
                    id = UUID.randomUUID().toString(),
                    eventType = "SESSION_REVOKED",
                    actor = "Owner",
                    targetId = session.deviceId,
                    outcome = "DISCONNECTED",
                    details = "Revoked session for ${session.peerName}"
                )
            )
        }
    }

    suspend fun updateDeviceDiagnosticState(
        deviceId: String,
        online: Boolean,
        connectionState: String,
        detail: String
    ) {
        db.withTransaction {
            db.deviceDao().updateConnection(
                id = deviceId,
                state = connectionState,
                online = online,
                seenAt = if (online) System.currentTimeMillis() else 0L
            )
            db.securityLogDao().insert(
                SecurityLogEntity(
                    id = UUID.randomUUID().toString(),
                    eventType = "DEVICE_DIAGNOSTIC",
                    actor = "Owner",
                    targetId = deviceId,
                    outcome = if (online) "REACHABLE" else "UNREACHABLE",
                    details = detail
                )
            )
        }
    }

    suspend fun disconnectAllSessions() {
        db.withTransaction {
            val current = db.deviceDao().observeDevices().first()
            db.sessionDao().revokeAll()
            current.forEach { d ->
                db.deviceDao().updateConnection(d.id, state = "DISCONNECTED", online = false, seenAt = d.lastSeenAt)
            }
            db.securityLogDao().insert(
                SecurityLogEntity(
                    id = UUID.randomUUID().toString(),
                    eventType = "DISCONNECT_ALL",
                    actor = "Owner",
                    targetId = "ALL",
                    outcome = "REVOKED",
                    details = "All active peer sessions terminated."
                )
            )
            db.notificationDao().insert(
                AppNotificationEntity(
                    id = UUID.randomUUID().toString(),
                    severity = "INFO",
                    title = "All Sessions Disconnected",
                    body = "Every trusted and temporary connection has been revoked.",
                    relatedDeviceId = null
                )
            )
        }
    }

    suspend fun sendCommand(
        device: DeviceEntity,
        action: String,
        parameter: String = "",
        source: CommandSource = CommandSource.USER,
        role: UserRole = UserRole.OWNER,
        requireTwoStepSensitive: Boolean = true,
        confirmationGranted: Boolean = false
    ): CommandExecutionResult {
        val activeSession = db.sessionDao().getActiveForDevice(device.id)
        return engine.executeCommand(
            device = device,
            action = action,
            parameter = parameter,
            source = source,
            role = role,
            requireTwoStepSensitive = requireTwoStepSensitive,
            activeSession = activeSession,
            confirmationGranted = confirmationGranted,
            onRecordHistory = { db.commandHistoryDao().insert(it) },
            onRecordSecurity = { db.securityLogDao().insert(it) },
            onNotify = { db.notificationDao().insert(it) }
        )
    }

    suspend fun runAutomation(
        automation: AutomationEntity,
        devicesList: List<DeviceEntity>,
        role: UserRole,
        requireTwoStepSensitive: Boolean,
        confirmationGranted: Boolean
    ): AutomationRunEntity {
        val started = System.currentTimeMillis()
        val byId = devicesList.associateBy { it.id }
        val items = automation.actionsSpec.split("|")
            .mapNotNull { raw ->
                val parts = raw.split(":")
                if (parts.size < 2) return@mapNotNull null
                val devId = parts[0]
                val action = parts[1]
                val param = parts.getOrNull(2).orEmpty()
                val dev = byId[devId]
                MultiTaskItem(
                    taskId = UUID.randomUUID().toString(),
                    label = "${dev?.name ?: devId} → $action",
                    deviceId = devId,
                    deviceName = dev?.name ?: devId,
                    action = action,
                    parameter = param
                )
            }

        val mode = ExecutionMode.entries.firstOrNull { it.name == automation.executionMode }
            ?: ExecutionMode.SEQUENTIAL
        val results = engine.executeMultiTask(
            items = items,
            mode = mode,
            delaySeconds = automation.delaySeconds,
            devicesById = byId,
            role = role,
            requireTwoStepSensitive = requireTwoStepSensitive,
            confirmationGranted = confirmationGranted,
            sessionLookup = { db.sessionDao().getActiveForDevice(it) },
            onRecordHistory = { db.commandHistoryDao().insert(it) },
            onRecordSecurity = { db.securityLogDao().insert(it) },
            onNotify = { db.notificationDao().insert(it) }
        )

        val failedCount = results.count { it.status == CommandStatus.ACTION_FAILED }
        val overallStatus = when {
            results.isEmpty() -> "NO_ACTIONS"
            failedCount == 0 -> "COMPLETED"
            failedCount == results.size -> "FAILED"
            else -> "PARTIAL_FAILURE"
        }
        val summary = results.joinToString(" • ") { "${it.deviceName}: ${it.status.displayLabel}" }
        val run = AutomationRunEntity(
            id = UUID.randomUUID().toString(),
            automationId = automation.id,
            automationName = automation.name,
            status = overallStatus,
            resultsSummary = summary.ifBlank { "No actions configured." },
            startedAt = started,
            finishedAt = System.currentTimeMillis()
        )
        db.automationDao().insertRun(run)
        db.automationDao().updateLastRun(automation.id, run.finishedAt, overallStatus)
        return run
    }

    suspend fun saveAutomation(automation: AutomationEntity) = db.automationDao().upsert(automation)
    suspend fun setAutomationEnabled(id: String, enabled: Boolean) = db.automationDao().setEnabled(id, enabled)
    suspend fun deleteAutomation(id: String) = db.automationDao().delete(id)
    suspend fun markNotificationsRead() = db.notificationDao().markAllRead()
    suspend fun clearNotifications() = db.notificationDao().clearAll()
    suspend fun setPluginEnabled(pluginId: String, enabled: Boolean) = db.pluginDao().setEnabled(pluginId, enabled)

    suspend fun purgeHistoryOlderThan(days: Int) {
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        db.commandHistoryDao().purgeOlderThan(cutoff)
        db.securityLogDao().purgeOlderThan(cutoff)
    }

    suspend fun wipeAllUserData() {
        db.withTransaction {
            db.sessionDao().revokeAll()
            db.commandHistoryDao().clearAll()
            db.automationDao().clearRuns()
            db.notificationDao().clearAll()
            db.securityLogDao().clearAll()
            db.securityLogDao().insert(
                SecurityLogEntity(
                    id = UUID.randomUUID().toString(),
                    eventType = "DATA_WIPE",
                    actor = "Owner",
                    targetId = "LOCAL_DB",
                    outcome = "CLEARED",
                    details = "History, runs, notifications, and active sessions cleared."
                )
            )
        }
    }

    suspend fun exportEncryptedBackup(passphrase: String): String {
        val root = JSONObject().apply {
            put("version", "1.0.0")
            put("exportedAt", System.currentTimeMillis())
            put("devices", JSONArray().apply {
                db.deviceDao().observeDevices().first().forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id)
                        put("homeId", d.homeId)
                        put("roomId", d.roomId ?: "")
                        put("profileId", d.profileId)
                        put("name", d.name)
                        put("brand", d.brand)
                        put("model", d.model)
                        put("category", d.category)
                        put("protocol", d.protocol)
                        put("address", d.address)
                        put("compatStatus", d.compatStatus)
                        put("testingStatus", d.testingStatus)
                        put("supportedCommandsCsv", d.supportedCommandsCsv)
                        put("isFavorite", d.isFavorite)
                        put("isSensitive", d.isSensitive)
                    })
                }
            })
            put("automations", JSONArray().apply {
                db.automationDao().observeAutomations().first().forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id)
                        put("homeId", a.homeId)
                        put("name", a.name)
                        put("description", a.description)
                        put("triggerType", a.triggerType)
                        put("triggerDetail", a.triggerDetail)
                        put("conditionDetail", a.conditionDetail)
                        put("actionsSpec", a.actionsSpec)
                        put("executionMode", a.executionMode)
                        put("delaySeconds", a.delaySeconds)
                        put("isEnabled", a.isEnabled)
                    })
                }
            })
            put("groups", JSONArray().apply {
                db.groupDao().observeGroups().first().forEach { g ->
                    put(JSONObject().apply {
                        put("groupId", g.groupId)
                        put("homeId", g.homeId)
                        put("name", g.name)
                        put("description", g.description)
                        put("memberDeviceIdsCsv", g.memberDeviceIdsCsv)
                    })
                }
            })
        }
        val encrypted = SecurityCrypto.encryptBackup(root.toString(), passphrase)
        db.securityLogDao().insert(
            SecurityLogEntity(
                id = UUID.randomUUID().toString(),
                eventType = "BACKUP_EXPORT",
                actor = "Owner",
                targetId = "SAF_FILE",
                outcome = "ENCRYPTED_AES256",
                details = "Encrypted backup generated locally."
            )
        )
        return encrypted
    }

    suspend fun importEncryptedBackup(encrypted: String, passphrase: String): Int {
        val plain = SecurityCrypto.decryptBackup(encrypted, passphrase)
        when (val validation = CloudBackupManager.validateLocalBackupJson(plain)) {
            is BackupValidationResult.Rejected -> {
                throw IllegalArgumentException("Backup validation failed: ${validation.reason}")
            }
            is BackupValidationResult.Valid -> Unit
        }
        val root = JSONObject(plain)
        var restored = 0
        var preservedPairedCount = 0
        var autoCount = 0
        var groupCount = 0

        db.withTransaction {
            val existingById = db.deviceDao().observeDevices().first().associateBy { it.id }
            val devArr = root.optJSONArray("devices")
            if (devArr != null) {
                for (i in 0 until devArr.length()) {
                    val o = devArr.getJSONObject(i)
                    val id = o.getString("id").trim()
                    val existing = existingById[id]
                    if (existing?.isPaired == true) preservedPairedCount++
                    db.deviceDao().upsert(
                        DeviceEntity(
                            id = id,
                            homeId = o.optString("homeId", existing?.homeId ?: "home_main")
                                .ifBlank { existing?.homeId ?: "home_main" }.take(64),
                            roomId = o.optString("roomId").takeIf { it.isNotBlank() }?.take(64)
                                ?: existing?.roomId,
                            profileId = o.optString("profileId", existing?.profileId ?: "ir_tv_generic")
                                .ifBlank { "ir_tv_generic" }.take(80),
                            name = CloudPrivacySanitizer.sanitizeText(o.getString("name"), 120)
                                .ifBlank { existing?.name ?: "Restored Device" },
                            brand = CloudPrivacySanitizer.sanitizeText(o.optString("brand"), 80),
                            model = CloudPrivacySanitizer.sanitizeText(o.optString("model"), 80),
                            category = o.optString("category", "OTHER").take(40),
                            protocol = o.optString("protocol", "UNKNOWN").take(40),
                            address = CloudPrivacySanitizer.sanitizeDeviceAddress(o.optString("address")).take(120),
                            compatStatus = o.optString("compatStatus", existing?.compatStatus ?: "UNVERIFIED").take(32),
                            testingStatus = existing?.testingStatus ?: o.optString("testingStatus", "PENDING_HARDWARE").take(32),
                            supportedCommandsCsv = o.optString("supportedCommandsCsv").take(1024),
                            isFavorite = o.optBoolean("isFavorite", existing?.isFavorite ?: false),
                            isSensitive = o.optBoolean("isSensitive", existing?.isSensitive ?: false),
                            // Never drop an existing local pairing or fabricate online status for new devices
                            isPaired = existing?.isPaired ?: false,
                            isOnline = existing?.isOnline ?: false,
                            connectionState = existing?.connectionState ?: "RESTORED_UNVERIFIED",
                            lastSeenAt = existing?.lastSeenAt ?: 0L
                        )
                    )
                    restored++
                }
            }
            val autoArr = root.optJSONArray("automations")
            if (autoArr != null) {
                for (i in 0 until autoArr.length()) {
                    val o = autoArr.getJSONObject(i)
                    db.automationDao().upsert(
                        AutomationEntity(
                            id = o.getString("id").trim(),
                            homeId = o.optString("homeId", "home_main").ifBlank { "home_main" }.take(64),
                            name = CloudPrivacySanitizer.sanitizeText(o.getString("name"), 120),
                            description = CloudPrivacySanitizer.sanitizeText(o.optString("description"), 400),
                            triggerType = o.optString("triggerType", "MANUAL").take(32),
                            triggerDetail = CloudPrivacySanitizer.sanitizeText(o.optString("triggerDetail"), 240),
                            conditionDetail = CloudPrivacySanitizer.sanitizeText(o.optString("conditionDetail"), 240),
                            actionsSpec = CloudPrivacySanitizer.sanitizeText(
                                o.optString("actionsSpec"),
                                CloudBackupLimits.MAX_ACTIONS_SPEC_LEN
                            ),
                            executionMode = o.optString("executionMode", "SEQUENTIAL").take(24),
                            delaySeconds = o.optInt("delaySeconds", 0).coerceIn(0, 3600),
                            isEnabled = o.optBoolean("isEnabled", false)
                        )
                    )
                    autoCount++
                }
            }
            val groupArr = root.optJSONArray("groups")
            if (groupArr != null) {
                for (i in 0 until groupArr.length()) {
                    val o = groupArr.getJSONObject(i)
                    db.groupDao().upsert(
                        DeviceGroupEntity(
                            groupId = o.getString("groupId").trim(),
                            homeId = o.optString("homeId", "home_main").ifBlank { "home_main" }.take(64),
                            name = CloudPrivacySanitizer.sanitizeText(o.getString("name"), 120),
                            description = CloudPrivacySanitizer.sanitizeText(o.optString("description"), 300),
                            memberDeviceIdsCsv = o.optString("memberDeviceIdsCsv").take(2048)
                        )
                    )
                    groupCount++
                }
            }
            db.securityLogDao().insert(
                SecurityLogEntity(
                    id = UUID.randomUUID().toString(),
                    eventType = "BACKUP_IMPORT",
                    actor = "Owner",
                    targetId = "SAF_FILE",
                    outcome = "RESTORED",
                    details = "Restored $restored device(s), $autoCount automation(s), and $groupCount group(s); preserved $preservedPairedCount paired device(s)."
                )
            )
        }
        return restored
    }
}
