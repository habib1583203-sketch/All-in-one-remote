package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.cloud.BackupStatus
import com.example.cloud.CloudSyncUiState
import com.example.cloud.CloudUserInfo
import com.example.core.diagnostics.StartupMetricsSnapshot
import com.example.data.local.AppSettings
import com.example.data.local.DeviceEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.HardwareCapabilities
import com.example.intelligence.DriverDiagnosticReport
import com.example.intelligence.DriverHealthStatus
import com.example.screenshare.ScreenShareUiSnapshot
import com.example.security.AuditSeverity
import com.example.security.Phase09SecurityAuditEngine
import com.example.ui.components.AnimatedConnectionDot
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.LuxuryGoldHeroCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import java.text.DateFormat
import java.util.Date

private data class DiagnosticCheckCardModel(
    val title: String,
    val statusLabel: String,
    val detail: String,
    val tone: StatusTone,
    val icon: ImageVector
)

/**
 * Screen 14 — Dedicated Connection Diagnostics screen presenting real-time
 * capability & subsystem health checks across network, cloud AI, discovery,
 * Bluetooth/BLE, Wi-Fi/IR, drivers, screen sharing, and security posture.
 */
@Composable
fun ConnectionDiagnosticsScreen(
    settings: AppSettings,
    hardware: HardwareCapabilities,
    devices: List<DeviceEntity>,
    sessions: List<TrustedSessionEntity>,
    driverDiagnostics: List<DriverDiagnosticReport>,
    screenShareState: ScreenShareUiSnapshot,
    cloudUser: CloudUserInfo?,
    syncStatus: CloudSyncUiState,
    pendingSyncCount: Int,
    backupStatus: BackupStatus,
    lastBackupTimestampMs: Long,
    startupMetrics: StartupMetricsSnapshot?,
    discoveryStatus: String,
    onBack: () -> Unit,
    onRunFullTest: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var lastTestRunAt by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val auditSnapshot = remember(
        context, hardware, sessions, settings, cloudUser, syncStatus, pendingSyncCount, backupStatus, lastBackupTimestampMs, driverDiagnostics
    ) {
        Phase09SecurityAuditEngine.inspectAppPosture(
            context = context,
            hardware = hardware,
            sessions = sessions,
            settings = settings,
            cloudUser = cloudUser,
            syncStatus = syncStatus,
            pendingSyncCount = pendingSyncCount,
            backupStatus = backupStatus,
            lastBackupTimestampMs = lastBackupTimestampMs,
            driverDiagnostics = driverDiagnostics
        )
    }

    val healthyDrivers = driverDiagnostics.count { it.driverHealth == DriverHealthStatus.HEALTHY }
    val checks = remember(hardware, settings, devices, sessions, driverDiagnostics, screenShareState, discoveryStatus) {
        listOf(
            DiagnosticCheckCardModel(
                title = "Internet & Transport",
                statusLabel = if (hardware.isOnline) "Online" else "Offline",
                detail = if (hardware.isOnline) "Live IP network connectivity detected" else "No active internet connection — local/offline engine ready",
                tone = if (hardware.isOnline) StatusTone.SUCCESS else StatusTone.WARNING,
                icon = Icons.Filled.Wifi
            ),
            DiagnosticCheckCardModel(
                title = "Firebase Auth & Gemini AI",
                statusLabel = when {
                    !settings.aiEnabled -> "Disabled"
                    settings.offlineMode -> "Offline Only"
                    hardware.isOnline -> "Cloud Ready"
                    else -> "Fallback Ready"
                },
                detail = if (settings.aiEnabled && !settings.offlineMode && hardware.isOnline) {
                    "Firebase AI Logic + App Check configured; zero embedded API keys"
                } else {
                    "Local deterministic engine handling English, Urdu, and Pashto prompts"
                },
                tone = if (settings.aiEnabled && hardware.isOnline && !settings.offlineMode) StatusTone.SUCCESS else StatusTone.GOLD,
                icon = Icons.Filled.AutoAwesome
            ),
            DiagnosticCheckCardModel(
                title = "Device Discovery Engine",
                statusLabel = "Ready",
                detail = discoveryStatus.ifBlank { "mDNS, SSDP, Bluetooth, and BLE scanners available with runtime permissions" },
                tone = StatusTone.INFO,
                icon = Icons.Filled.Radar
            ),
            DiagnosticCheckCardModel(
                title = "Bluetooth & BLE Stack",
                statusLabel = if (hardware.hasBluetooth) "Hardware Present" else "Unavailable",
                detail = "BT classic: ${hardware.hasBluetooth} • BLE LE: ${hardware.hasBle}",
                tone = if (hardware.hasBluetooth) StatusTone.SUCCESS else StatusTone.WARNING,
                icon = Icons.Filled.Bluetooth
            ),
            DiagnosticCheckCardModel(
                title = "Wi-Fi & IR Blaster",
                statusLabel = if (hardware.hasWifi) "Wi-Fi Ready" else "Wi-Fi Off",
                detail = "IR Emitter: ${if (hardware.hasIrEmitter) "Built-in hardware detected" else "No onboard IR blaster (USB-C/Wi-Fi hub needed for IR)"}",
                tone = if (hardware.hasWifi) StatusTone.SUCCESS else StatusTone.WARNING,
                icon = Icons.Filled.SettingsRemote
            ),
            DiagnosticCheckCardModel(
                title = "Protocol Drivers & Remotes",
                statusLabel = "$healthyDrivers/${driverDiagnostics.size} Healthy",
                detail = "${devices.size} configured device(s) • ${sessions.count { it.isActive }} active session(s)",
                tone = if (healthyDrivers > 0) StatusTone.SUCCESS else StatusTone.INFO,
                icon = Icons.Filled.Memory
            ),
            DiagnosticCheckCardModel(
                title = "Screen Sharing Pipeline",
                statusLabel = screenShareState.state.label,
                detail = "Role: ${screenShareState.role.label} • H.264 MediaCodec + AES-256-GCM AVSR v1",
                tone = if (screenShareState.isSharingActive) StatusTone.SUCCESS else StatusTone.GOLD,
                icon = Icons.Filled.CastConnected
            )
        )
    }

    val lastFormatted = remember(lastTestRunAt) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(lastTestRunAt))
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("connection_diagnostics_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryGoldHeroCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            GoldIconTile(icon = Icons.Filled.Speed, highlighted = true)
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("All Systems Diagnostics", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    AnimatedConnectionDot(isOnline = hardware.isOnline || hardware.hasWifi)
                                }
                                Text(
                                    "Last checked: $lastFormatted",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    Button(
                        onClick = {
                            onRunFullTest()
                            lastTestRunAt = System.currentTimeMillis()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("diagnostics_run_full_test_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Run Full Test")
                    }
                }
            }
        }

        items(checks) { check ->
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GoldIconTile(icon = check.icon, highlighted = check.tone == StatusTone.SUCCESS)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(check.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                StatusPillBadge(label = check.statusLabel, tone = check.tone)
                            }
                            Text(check.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                SectionHeader(title = "Security Posture Checks", subtitle = "${auditSnapshot.checks.size} check(s)")
            }
        }
        items(auditSnapshot.checks) { sec ->
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(sec.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(sec.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPillBadge(
                            label = sec.severity.name,
                            tone = when (sec.severity) {
                                AuditSeverity.PASS -> StatusTone.SUCCESS
                                AuditSeverity.INFO -> StatusTone.INFO
                                AuditSeverity.WARNING, AuditSeverity.RESTRICTED -> StatusTone.WARNING
                            },
                            icon = Icons.Filled.CheckCircle
                        )
                    }
                }
            }
        }

        if (auditSnapshot.adminDiagnosticsAllowed && startupMetrics != null) {
            item {
                ResponsiveContentSlot(maxWidthDp = 760) {
                    LuxuryCard(highlightBorder = true) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GoldIconTile(icon = Icons.Filled.HealthAndSafety)
                                Text("Owner Startup & Memory Telemetry", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Text(startupMetrics.toDisplaySummary(), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.size(24.dp)) }
    }
}
