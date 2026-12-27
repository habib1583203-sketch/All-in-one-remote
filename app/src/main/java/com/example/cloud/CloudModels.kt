package com.example.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val preferredLanguage: String = "en",
    val themeMode: String = "DARK",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudDeviceProfile(
    @DocumentId val id: String = "",
    val homeId: String = "home_main",
    val roomId: String? = null,
    val profileId: String = "",
    val name: String = "",
    val brand: String = "",
    val model: String = "",
    val category: String = "OTHER",
    val protocol: String = "WIFI_MDNS",
    val address: String = "",
    val compatStatus: String = "UNVERIFIED",
    val supportedCommandsCsv: String = "",
    val favorite: Boolean = false,
    val sensitive: Boolean = false,
    val revision: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudDeviceGroup(
    @DocumentId val id: String = "",
    val homeId: String = "home_main",
    val name: String = "",
    val description: String = "",
    val memberDeviceIds: List<String> = emptyList(),
    val revision: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudAutomation(
    @DocumentId val id: String = "",
    val homeId: String = "home_main",
    val name: String = "",
    val description: String = "",
    val triggerType: String = "MANUAL",
    val triggerDetail: String = "",
    val conditionDetail: String = "",
    val actionsSpec: String = "",
    val executionMode: String = "SEQUENTIAL",
    val delaySeconds: Long = 0L,
    val enabled: Boolean = true,
    val revision: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudUserPreferences(
    @DocumentId val id: String = "",
    val languageCode: String = "en",
    val themeMode: String = "DARK",
    val highContrast: Boolean = false,
    val lowBandwidthMode: Boolean = false,
    val twoStepSensitive: Boolean = true,
    val retentionDays: Long = 30L,
    val revision: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudBackupMeta(
    @DocumentId val id: String = "",
    val schemaVersion: String = "1.0.0",
    val label: String? = null,
    val deviceCount: Long = 0L,
    val automationCount: Long = 0L,
    val groupCount: Long = 0L,
    val sha256Checksum: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudSyncAudit(
    @DocumentId val id: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val outcome: String = "PUSHED",
    val detail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
