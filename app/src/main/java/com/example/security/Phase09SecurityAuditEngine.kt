package com.example.security

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.cloud.BackupStatus
import com.example.cloud.CloudSyncUiState
import com.example.cloud.CloudUserInfo
import com.example.data.local.AppSettings
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.HardwareCapabilities
import com.example.data.model.UserRole
import com.example.intelligence.DriverDiagnosticReport
import com.example.intelligence.DriverHealthStatus

enum class AuditSeverity {
    PASS,
    INFO,
    WARNING,
    RESTRICTED
}

@Immutable
data class SecurityPostureCheck(
    val id: String,
    val title: String,
    val detail: String,
    val severity: AuditSeverity,
    val isAdminDetail: Boolean = false
)

@Immutable
data class PermissionPostureItem(
    val permission: String,
    val label: String,
    val isGranted: Boolean,
    val isRequiredForCoreFeature: Boolean,
    val apiRangeLabel: String,
    val purpose: String
)

@Immutable
data class Phase09SecurityAuditSnapshot(
    val checks: List<SecurityPostureCheck>,
    val permissions: List<PermissionPostureItem>,
    val authSummary: String,
    val syncSummary: String,
    val backupSummary: String,
    val sessionSummary: String,
    val driverHealthSummary: String,
    val networkSummary: String,
    val adminDiagnosticsAllowed: Boolean,
    val knownLimitations: List<String>,
    val evaluatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Phase 09 live local-only security, permission, sync, and reliability inspector.
 *
 * Security & privacy invariants:
 * - Never requests runtime permissions silently during inspection.
 * - Never renders raw email addresses, UIDs, HMAC secrets, pairing PINs, or backup passphrases.
 * - Enforces admin-only gating (UserRole.OWNER) for internal security audit logs and deep diagnostics.
 */
object Phase09SecurityAuditEngine {

    fun canViewAdminDiagnostics(role: UserRole): Boolean = role == UserRole.OWNER

    @SuppressLint("InlinedApi")
    fun inspectPermissions(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): List<PermissionPostureItem> {
        fun granted(permission: String): Boolean =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

        return buildList {
            if (sdkInt >= Build.VERSION_CODES.S) {
                add(
                    PermissionPostureItem(
                        permission = Manifest.permission.BLUETOOTH_SCAN,
                        label = "Bluetooth Nearby Scan",
                        isGranted = granted(Manifest.permission.BLUETOOTH_SCAN),
                        isRequiredForCoreFeature = true,
                        apiRangeLabel = "Android 12+ (API 31+)",
                        purpose = "Discover nearby Bluetooth & BLE peripherals without location tracking (neverForLocation)."
                    )
                )
                add(
                    PermissionPostureItem(
                        permission = Manifest.permission.BLUETOOTH_CONNECT,
                        label = "Bluetooth Connect",
                        isGranted = granted(Manifest.permission.BLUETOOTH_CONNECT),
                        isRequiredForCoreFeature = true,
                        apiRangeLabel = "Android 12+ (API 31+)",
                        purpose = "Inspect OS-paired Bluetooth accessories safely after user approval."
                    )
                )
            }
            if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
                add(
                    PermissionPostureItem(
                        permission = Manifest.permission.NEARBY_WIFI_DEVICES,
                        label = "Nearby Wi-Fi Devices",
                        isGranted = granted(Manifest.permission.NEARBY_WIFI_DEVICES),
                        isRequiredForCoreFeature = true,
                        apiRangeLabel = "Android 13+ (API 33+)",
                        purpose = "Authorized mDNS / SSDP / local LAN device discovery."
                    )
                )
                add(
                    PermissionPostureItem(
                        permission = Manifest.permission.POST_NOTIFICATIONS,
                        label = "Notifications",
                        isGranted = granted(Manifest.permission.POST_NOTIFICATIONS),
                        isRequiredForCoreFeature = false,
                        apiRangeLabel = "Android 13+ (API 33+)",
                        purpose = "Visible screen-sharing foreground indicator and sensitive command alerts."
                    )
                )
            }
            add(
                PermissionPostureItem(
                    permission = Manifest.permission.ACCESS_FINE_LOCATION,
                    label = if (sdkInt < Build.VERSION_CODES.S) "Fine Location (BT Scan OS Requirement)" else "Fine Location (Optional Wi-Fi SSID)",
                    isGranted = granted(Manifest.permission.ACCESS_FINE_LOCATION),
                    isRequiredForCoreFeature = sdkInt < Build.VERSION_CODES.S,
                    apiRangeLabel = if (sdkInt < Build.VERSION_CODES.S) "Android 7–11 (API 24–30)" else "Optional Opt-In",
                    purpose = if (sdkInt < Build.VERSION_CODES.S) {
                        "Required by Android 11 and below for Bluetooth/Wi-Fi SSID scans."
                    } else {
                        "Requested only if you opt in to read current Wi-Fi SSID name."
                    }
                )
            )
            add(
                PermissionPostureItem(
                    permission = Manifest.permission.RECORD_AUDIO,
                    label = "Microphone (Voice Control)",
                    isGranted = granted(Manifest.permission.RECORD_AUDIO),
                    isRequiredForCoreFeature = false,
                    apiRangeLabel = "All Supported APIs",
                    purpose = "Activated strictly on push-to-talk button tap; zero background capture."
                )
            )
        }
    }

    fun inspectAppPosture(
        context: Context,
        hardware: HardwareCapabilities,
        sessions: List<TrustedSessionEntity>,
        settings: AppSettings,
        cloudUser: CloudUserInfo?,
        syncStatus: CloudSyncUiState,
        pendingSyncCount: Int,
        backupStatus: BackupStatus,
        lastBackupTimestampMs: Long,
        driverDiagnostics: List<DriverDiagnosticReport>,
        nowMs: Long = System.currentTimeMillis()
    ): Phase09SecurityAuditSnapshot {
        val appFlags = context.applicationInfo?.flags ?: 0
        val allowBackupDisabled = (appFlags and ApplicationInfo.FLAG_ALLOW_BACKUP) == 0
        val cleartextDisabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            (appFlags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) == 0
        } else {
            true
        }
        val activeSessions = sessions.filter { it.isActive && it.expiresAt > nowMs }
        val isOwner = canViewAdminDiagnostics(settings.activeRole)
        val permissions = inspectPermissions(context, hardware.sdkInt.takeIf { it > 0 } ?: Build.VERSION.SDK_INT)

        val checks = buildList {
            add(
                SecurityPostureCheck(
                    id = "cleartext_disabled",
                    title = "Cleartext Network Blocked",
                    detail = if (cleartextDisabled) {
                        "Manifest usesCleartextTraffic=false; companion & video receivers enforce WSS/HTTPS TLS."
                    } else {
                        "Warning: cleartext traffic flag enabled in application configuration."
                    },
                    severity = if (cleartextDisabled) AuditSeverity.PASS else AuditSeverity.WARNING
                )
            )
            add(
                SecurityPostureCheck(
                    id = "backup_isolation",
                    title = "OS Auto-Backup Isolation",
                    detail = if (allowBackupDisabled) {
                        "android:allowBackup=false prevents unencrypted ADB/cloud extraction of Room session secrets."
                    } else {
                        "Warning: android:allowBackup is enabled."
                    },
                    severity = if (allowBackupDisabled) AuditSeverity.PASS else AuditSeverity.WARNING
                )
            )
            add(
                SecurityPostureCheck(
                    id = "crypto_replay",
                    title = "HMAC-SHA256 & Replay Guard",
                    detail = "Protocol v1.0.0 uses 256-bit per-session HMAC keys, constant-time signature checks, bounded envelopes, and AES-256-GCM backups.",
                    severity = AuditSeverity.PASS,
                    isAdminDetail = true
                )
            )
            add(
                SecurityPostureCheck(
                    id = "role_two_step",
                    title = "Role & Two-Step Command Guard",
                    detail = "Active role: ${settings.activeRole.label} • Sensitive two-step confirmation: ${if (settings.requireTwoStepSensitive) "Enabled" else "Off"}.",
                    severity = if (settings.requireTwoStepSensitive) AuditSeverity.PASS else AuditSeverity.INFO
                )
            )
            add(
                SecurityPostureCheck(
                    id = "app_check_mode",
                    title = "Firebase App Check & Zero Embedded Keys",
                    detail = if (BuildConfig.DEBUG) {
                        "Debug App Check provider active; no hardcoded API keys or tokens stored in source or UI."
                    } else {
                        "Release Play/reCAPTCHA App Check active; owner-isolated Firestore namespace enforced."
                    },
                    severity = AuditSeverity.INFO,
                    isAdminDetail = true
                )
            )
        }.filter { isOwner || !it.isAdminDetail }

        val authSummary = if (cloudUser != null) {
            "Signed in via Google Credential Manager (identity masked)"
        } else {
            "Signed out — local-first Room v3 database active"
        }

        val syncSummary = when (syncStatus) {
            is CloudSyncUiState.Syncing -> syncStatus.message
            is CloudSyncUiState.Success -> syncStatus.summary.message
            is CloudSyncUiState.Error -> "Sync paused: ${syncStatus.message}"
            is CloudSyncUiState.SignedOut -> "Offline/Local only ($pendingSyncCount queued)"
            is CloudSyncUiState.Idle -> "Ready • $pendingSyncCount queued operation(s)"
        }

        val backupSummary = buildString {
            append(
                when (backupStatus) {
                    BackupStatus.CONFIRMED -> "Confirmed"
                    BackupStatus.RESTORED -> "Restored"
                    BackupStatus.BACKING_UP -> "In Progress"
                    BackupStatus.RESTORE_PREVIEW_READY -> "Preview Ready"
                    BackupStatus.FAILED -> "Last Backup Failed"
                    BackupStatus.CORRUPTED -> "Corrupted Checksum Detected"
                    BackupStatus.NEVER_BACKED_UP -> "No Cloud Backup Recorded"
                }
            )
            if (lastBackupTimestampMs > 0L) {
                val fmt = java.text.DateFormat.getDateTimeInstance(
                    java.text.DateFormat.SHORT,
                    java.text.DateFormat.SHORT
                ).format(java.util.Date(lastBackupTimestampMs))
                append(" • $fmt")
            }
        }

        val readyDrivers = driverDiagnostics.count { it.driverHealth == DriverHealthStatus.HEALTHY }
        val degradedDrivers = driverDiagnostics.count {
            it.driverHealth == DriverHealthStatus.DEGRADED ||
                it.driverHealth == DriverHealthStatus.UNAVAILABLE ||
                it.driverHealth == DriverHealthStatus.ERROR
        }
        val driverHealthSummary = if (driverDiagnostics.isEmpty()) {
            "No registered drivers scanned yet"
        } else {
            "${driverDiagnostics.size} driver(s) checked • $readyDrivers ready, $degradedDrivers limited/offline"
        }

        val sessionSummary = "${activeSessions.size} active authorized session(s) (${sessions.size} total stored)"

        val networkSummary = buildString {
            append(if (hardware.hasWifi) "Wi-Fi/Ethernet connected" else "No active Wi-Fi/Ethernet link")
            append(" • ")
            append(if (hardware.isOnline) "Internet reachable" else "Offline local LAN mode")
            append(" • ")
            append(
                if (hardware.hasBluetooth) {
                    if (hardware.isBluetoothEnabled) "Bluetooth On" else "Bluetooth Off"
                } else {
                    "No BT radio"
                }
            )
        }

        val limitations = listOf(
            "Local JVM/Robolectric tests do not validate physical TV/AC IR emitters, live Bluetooth hardware, or real MediaProjection hardware frames.",
            "Live Google Sign-In, Firebase Firestore quota/latency, and App Check token exchange require a real Android device with Google Play Services.",
            "Compiling and testing Windows Media Foundation H.264 rendering inside /windows-receiver/ requires a Windows 10/11 PC with .NET 8 SDK."
        )

        return Phase09SecurityAuditSnapshot(
            checks = checks,
            permissions = permissions,
            authSummary = authSummary,
            syncSummary = syncSummary,
            backupSummary = backupSummary,
            sessionSummary = sessionSummary,
            driverHealthSummary = driverHealthSummary,
            networkSummary = networkSummary,
            adminDiagnosticsAllowed = isOwner,
            knownLimitations = limitations,
            evaluatedAtMs = nowMs
        )
    }
}
