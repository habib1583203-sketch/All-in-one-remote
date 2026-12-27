package com.example.update

enum class UpdateSeverity(val label: String) {
    NORMAL("Normal"),
    IMPORTANT("Important"),
    CRITICAL_SECURITY("Critical Security");

    companion object {
        fun fromRaw(raw: String?): UpdateSeverity = when (raw?.trim()?.uppercase()) {
            "CRITICAL_SECURITY", "CRITICAL", "SECURITY" -> CRITICAL_SECURITY
            "IMPORTANT", "HIGH" -> IMPORTANT
            else -> NORMAL
        }
    }
}

data class UpdateReleaseInfo(
    val versionName: String,
    val versionCode: Int,
    val releaseDate: String,
    val releaseNotes: String,
    val apkAssetUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long = 0L,
    val expectedSha256: String? = null,
    val severity: UpdateSeverity = UpdateSeverity.NORMAL,
    val isSigned: Boolean = true,
    val isPrerelease: Boolean = false,
    val htmlUrl: String = ""
)

data class UpdateHistoryItem(
    val versionName: String,
    val versionCode: Int,
    val releaseDate: String,
    val severity: UpdateSeverity,
    val isSigned: Boolean,
    val checkedAtMillis: Long,
    val notesPreview: String
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class NotConfigured(val reason: String) : UpdateUiState
    data class UpToDate(val installedVersion: String, val checkedAtMillis: Long) : UpdateUiState
    data class UpdateAvailable(
        val release: UpdateReleaseInfo,
        val installedVersion: String,
        val installedVersionCode: Int
    ) : UpdateUiState
    data class Downloading(
        val release: UpdateReleaseInfo,
        val progressPercent: Int,
        val bytesRead: Long,
        val totalBytes: Long
    ) : UpdateUiState
    data class VerifiedReadyToInstall(
        val release: UpdateReleaseInfo,
        val apkFilePath: String,
        val verifiedSha256: String,
        val packageVerified: Boolean,
        val signatureVerified: Boolean
    ) : UpdateUiState
    data class Error(
        val message: String,
        val canRetry: Boolean = true
    ) : UpdateUiState
}
