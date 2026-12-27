package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "homes")
data class HomeEntity(
    @PrimaryKey val id: String,
    val name: String,
    val timezone: String = "UTC",
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "rooms",
    foreignKeys = [
        ForeignKey(
            entity = HomeEntity::class,
            parentColumns = ["id"],
            childColumns = ["homeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("homeId")]
)
data class RoomEntity(
    @PrimaryKey val id: String,
    val homeId: String,
    val name: String,
    val iconKey: String = "living",
    val sortOrder: Int = 0
)

@Entity(tableName = "device_profiles")
data class DeviceProfileEntity(
    @PrimaryKey val profileId: String,
    val brand: String,
    val manufacturer: String,
    val model: String,
    val category: String,
    val protocol: String,
    val commandsCsv: String,
    val requiredHardware: String,
    val connectionRequirements: String,
    val compatStatus: String,
    val testingStatus: String,
    val evidenceNote: String,
    val version: String = "1.0.0",
    val lastTestedDate: String = "Not tested on physical hardware"
)

@Entity(
    tableName = "devices",
    foreignKeys = [
        ForeignKey(
            entity = HomeEntity::class,
            parentColumns = ["id"],
            childColumns = ["homeId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = RoomEntity::class,
            parentColumns = ["id"],
            childColumns = ["roomId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("homeId"), Index("roomId")]
)
data class DeviceEntity(
    @PrimaryKey val id: String,
    val homeId: String,
    val roomId: String?,
    val profileId: String,
    val name: String,
    val brand: String,
    val model: String,
    val category: String,
    val protocol: String,
    val address: String,
    val compatStatus: String,
    val testingStatus: String,
    val supportedCommandsCsv: String,
    val isFavorite: Boolean = false,
    val isOnline: Boolean = false,
    val isPaired: Boolean = false,
    val isSensitive: Boolean = false,
    val connectionState: String = "DISCONNECTED",
    val firmwareVersion: String = "Unknown",
    val energyWatts: Double? = null,
    val healthScore: Int = 0,
    val lastSeenAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "trusted_sessions",
    foreignKeys = [
        ForeignKey(
            entity = DeviceEntity::class,
            parentColumns = ["id"],
            childColumns = ["deviceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("deviceId")]
)
data class TrustedSessionEntity(
    @PrimaryKey val sessionId: String,
    val deviceId: String,
    val peerName: String,
    val peerRole: String,
    val certFingerprint: String,
    val hmacSecretBase64: String = "",
    val scopesCsv: String,
    val isTrusted: Boolean = false,
    val isActive: Boolean = true,
    val expiresAt: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "device_groups")
data class DeviceGroupEntity(
    @PrimaryKey val groupId: String,
    val homeId: String,
    val name: String,
    val description: String = "",
    val memberDeviceIdsCsv: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_remote_layouts")
data class CustomRemoteLayoutEntity(
    @PrimaryKey val id: String,
    val deviceId: String,
    val buttonOrderCsv: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "command_history")
data class CommandHistoryEntity(
    @PrimaryKey val id: String,
    val commandId: String,
    val deviceId: String,
    val deviceName: String,
    val source: String,
    val action: String,
    val parameter: String,
    val status: String,
    val errorReason: String?,
    val latencyMs: Long,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "automations")
data class AutomationEntity(
    @PrimaryKey val id: String,
    val homeId: String,
    val name: String,
    val description: String,
    val triggerType: String,
    val triggerDetail: String,
    val conditionDetail: String,
    val actionsSpec: String,
    val executionMode: String = "SEQUENTIAL",
    val delaySeconds: Int = 0,
    val isEnabled: Boolean = true,
    val isPreset: Boolean = false,
    val lastRunAt: Long? = null,
    val lastRunStatus: String? = null
)

@Entity(tableName = "automation_runs")
data class AutomationRunEntity(
    @PrimaryKey val id: String,
    val automationId: String,
    val automationName: String,
    val status: String,
    val resultsSummary: String,
    val startedAt: Long,
    val finishedAt: Long
)

@Entity(tableName = "notifications")
data class AppNotificationEntity(
    @PrimaryKey val id: String,
    val severity: String,
    val title: String,
    val body: String,
    val relatedDeviceId: String?,
    val isRead: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "security_logs")
data class SecurityLogEntity(
    @PrimaryKey val id: String,
    val eventType: String,
    val actor: String,
    val targetId: String,
    val outcome: String,
    val details: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "plugin_registry")
data class PluginEntity(
    @PrimaryKey val pluginId: String,
    val name: String,
    val version: String,
    val protocol: String,
    val description: String,
    val capabilitiesCsv: String,
    val isEnabled: Boolean = false,
    val signatureVerified: Boolean = false,
    val compatStatus: String = "UNVERIFIED"
)

@Entity(tableName = "pending_sync_ops")
data class PendingSyncOpEntity(
    @PrimaryKey val opId: String,
    val userId: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val payloadJson: String,
    val localRevision: Int = 1,
    val retryCount: Int = 0,
    val lastError: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
