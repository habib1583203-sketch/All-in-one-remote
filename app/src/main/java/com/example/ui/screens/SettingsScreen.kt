package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PowerOff
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.cloud.BackupStatus
import com.example.cloud.CloudBackupRecord
import com.example.cloud.CloudRestorePreview
import com.example.cloud.CloudSyncAudit
import com.example.cloud.CloudSyncUiState
import com.example.cloud.CloudUserInfo
import com.example.cloud.GoogleAuthManager
import com.example.cloud.RestoreApplyMode
import com.example.core.compat.DeviceCompatibilitySnapshot
import com.example.core.diagnostics.StartupMetricsSnapshot
import com.example.data.local.AppNotificationEntity
import com.example.data.local.AppSettings
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.HomeEntity
import com.example.data.local.PluginEntity
import com.example.data.local.SecurityLogEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.AppLanguage
import com.example.data.model.HardwareCapabilities
import com.example.data.model.UserRole
import com.example.intelligence.DriverDiagnosticReport
import com.example.security.AuditSeverity
import com.example.security.Phase09SecurityAuditEngine
import com.example.security.Phase09SecurityAuditSnapshot
import com.example.ui.components.CommandStatusPill
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.LuxuryGoldHeroCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.statusColors
import com.example.update.UpdateHistoryItem
import com.example.update.UpdateReleaseInfo
import com.example.update.UpdateUiState
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    settings: AppSettings,
    homes: List<HomeEntity>,
    devices: List<DeviceEntity>,
    sessions: List<TrustedSessionEntity>,
    history: List<CommandHistoryEntity>,
    notifications: List<AppNotificationEntity>,
    securityLogs: List<SecurityLogEntity>,
    plugins: List<PluginEntity>,
    diagnostics: List<String>,
    initialTab: Int = 0,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleHighContrast: (Boolean) -> Unit,
    onToggleOffline: (Boolean) -> Unit,
    onToggleLowBandwidth: (Boolean) -> Unit,
    onToggleAi: (Boolean) -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleTwoStep: (Boolean) -> Unit,
    onSelectRole: (UserRole) -> Unit,
    onSetRetentionDays: (Int) -> Unit,
    onAddHome: (String) -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onRevokeSession: (TrustedSessionEntity) -> Unit,
    onDisconnectAll: () -> Unit,
    onMarkNotifsRead: () -> Unit,
    onClearNotifs: () -> Unit,
    onTogglePlugin: (PluginEntity) -> Unit,
    onWipeData: () -> Unit,
    onExportBackup: suspend (String) -> Result<String>,
    onImportBackup: suspend (String, String) -> Result<Int>,
    onNotifyUser: (String) -> Unit,
    cloudUser: CloudUserInfo? = null,
    syncStatus: CloudSyncUiState = CloudSyncUiState.SignedOut,
    pendingSyncCount: Int = 0,
    syncAudit: List<CloudSyncAudit> = emptyList(),
    onCloudSignedIn: (FirebaseUser) -> Unit = {},
    onSignOutCloud: (CredentialManager) -> Unit = {},
    onDeleteCloudAccount: (android.content.Context, CredentialManager) -> Unit = { _, _ -> },
    onPushCloud: () -> Unit = {},
    onPullCloud: () -> Unit = {},
    onFlushQueue: () -> Unit = {},
    backupStatus: BackupStatus = BackupStatus.NEVER_BACKED_UP,
    lastBackupTimestampMs: Long = 0L,
    lastSyncError: String? = null,
    restorePreview: CloudRestorePreview? = null,
    isRestoringPreview: Boolean = false,
    recentBackupRecords: List<CloudBackupRecord> = emptyList(),
    onCreateCloudBackup: () -> Unit = {},
    onPrepareRestorePreview: () -> Unit = {},
    onApplyRestorePreview: (RestoreApplyMode) -> Unit = {},
    onDismissRestorePreview: () -> Unit = {},
    onCancelCloudSync: () -> Unit = {},
    installedVersion: String = "1.0",
    installedVersionCode: Int = 1,
    configuredUpdateRepo: String = "",
    lastUpdateCheckMillis: Long = 0L,
    updateState: UpdateUiState = UpdateUiState.Idle,
    updateHistory: List<UpdateHistoryItem> = emptyList(),
    onCheckUpdates: () -> Unit = {},
    onDownloadUpdate: (UpdateReleaseInfo) -> Unit = {},
    onInstallVerifiedUpdate: (String) -> Unit = {},
    onToggleAutoUpdate: (Boolean) -> Unit = {},
    onSelectUpdateFrequencyHours: (Int) -> Unit = {},
    deviceCompatibility: DeviceCompatibilitySnapshot? = null,
    startupMetrics: StartupMetricsSnapshot? = null,
    hardware: HardwareCapabilities = HardwareCapabilities(),
    driverDiagnostics: List<DriverDiagnosticReport> = emptyList(),
    onSelectHome: (String) -> Unit = {},
    onOpenBackupSecurity: (() -> Unit)? = null,
    onOpenDiagnosticsScreen: (() -> Unit)? = null,
    onOpenLanguageTheme: (() -> Unit)? = null,
    onOpenRoomsScreen: (() -> Unit)? = null,
    onOpenNotificationsScreen: (() -> Unit)? = null,
    onOpenAboutScreen: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var tab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val auditSnapshot = remember(
        context,
        hardware,
        sessions,
        settings,
        cloudUser,
        syncStatus,
        pendingSyncCount,
        backupStatus,
        lastBackupTimestampMs,
        driverDiagnostics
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
    val tabs = listOf("General", "Security", "Health", "Activity", "Plugins & Help", "Updates")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        PrimaryScrollableTabRow(
            selectedTabIndex = tab,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = tab == idx,
                    onClick = { tab = idx },
                    text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_tab_$idx")
                )
            }
        }

        when (tab) {
            0 -> GeneralSettingsTab(
                settings, homes, onSelectTheme, onSelectLanguage, onToggleHighContrast,
                onToggleOffline, onToggleLowBandwidth, onToggleAi, onToggleTts,
                onToggleHaptics, onToggleTwoStep, onSelectRole, onAddHome, onSelectHome,
                cloudUser, syncStatus, pendingSyncCount, syncAudit,
                onCloudSignedIn, onSignOutCloud, onDeleteCloudAccount,
                onPushCloud, onPullCloud, onFlushQueue, onNotifyUser,
                backupStatus, lastBackupTimestampMs, lastSyncError, restorePreview,
                isRestoringPreview, recentBackupRecords, onCreateCloudBackup,
                onPrepareRestorePreview, onApplyRestorePreview, onDismissRestorePreview,
                onCancelCloudSync, onOpenBackupSecurity, onOpenDiagnosticsScreen,
                onOpenLanguageTheme, onOpenRoomsScreen, onOpenNotificationsScreen,
                onOpenAboutScreen
            )
            1 -> SecurityPrivacyTab(
                settings, sessions, securityLogs, onSetRetentionDays, onRevokeSession,
                onDisconnectAll, onWipeData, onExportBackup, onImportBackup, onNotifyUser
            )
            2 -> HealthEnergyTab(
                settings = settings,
                devices = devices,
                diagnostics = diagnostics,
                auditSnapshot = auditSnapshot,
                deviceCompatibility = deviceCompatibility,
                startupMetrics = startupMetrics,
                onRefresh = onRefreshDiagnostics
            )
            3 -> HistoryNotificationsTab(history, notifications, onMarkNotifsRead, onClearNotifs)
            4 -> PluginsHelpTab(plugins, onTogglePlugin)
            5 -> UpdateCenterPanel(
                settings = settings,
                installedVersion = installedVersion,
                installedVersionCode = installedVersionCode,
                configuredRepo = configuredUpdateRepo,
                lastCheckedAtMillis = lastUpdateCheckMillis,
                updateState = updateState,
                history = updateHistory,
                hasActiveSession = sessions.any { it.isActive },
                onCheckNow = onCheckUpdates,
                onDownloadUpdate = onDownloadUpdate,
                onInstallVerified = onInstallVerifiedUpdate,
                onToggleAutoCheck = onToggleAutoUpdate,
                onSelectFrequencyHours = onSelectUpdateFrequencyHours
            )
        }
    }
}

@Composable
private fun GeneralSettingsTab(
    settings: AppSettings,
    homes: List<HomeEntity>,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleHighContrast: (Boolean) -> Unit,
    onToggleOffline: (Boolean) -> Unit,
    onToggleLowBandwidth: (Boolean) -> Unit,
    onToggleAi: (Boolean) -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleTwoStep: (Boolean) -> Unit,
    onSelectRole: (UserRole) -> Unit,
    onAddHome: (String) -> Unit,
    onSelectHome: (String) -> Unit,
    cloudUser: CloudUserInfo?,
    syncStatus: CloudSyncUiState,
    pendingSyncCount: Int,
    syncAudit: List<CloudSyncAudit>,
    onCloudSignedIn: (FirebaseUser) -> Unit,
    onSignOutCloud: (CredentialManager) -> Unit,
    onDeleteCloudAccount: (android.content.Context, CredentialManager) -> Unit,
    onPushCloud: () -> Unit,
    onPullCloud: () -> Unit,
    onFlushQueue: () -> Unit,
    onNotifyUser: (String) -> Unit,
    backupStatus: BackupStatus,
    lastBackupTimestampMs: Long,
    lastSyncError: String?,
    restorePreview: CloudRestorePreview?,
    isRestoringPreview: Boolean,
    recentBackupRecords: List<CloudBackupRecord>,
    onCreateCloudBackup: () -> Unit,
    onPrepareRestorePreview: () -> Unit,
    onApplyRestorePreview: (RestoreApplyMode) -> Unit,
    onDismissRestorePreview: () -> Unit,
    onCancelCloudSync: () -> Unit,
    onOpenBackupSecurity: (() -> Unit)? = null,
    onOpenDiagnosticsScreen: (() -> Unit)? = null,
    onOpenLanguageTheme: (() -> Unit)? = null,
    onOpenRoomsScreen: (() -> Unit)? = null,
    onOpenNotificationsScreen: (() -> Unit)? = null,
    onOpenAboutScreen: (() -> Unit)? = null
) {
    var newHomeName by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.testTag("settings_general_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ResponsiveContentSlot {
                if (onOpenBackupSecurity != null || onOpenDiagnosticsScreen != null || onOpenLanguageTheme != null) {
                    LuxuryGoldHeroCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GoldIconTile(icon = Icons.Filled.Tune, highlighted = true)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Control Center & Preferences",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Role: ${settings.activeRole.label} • ${settings.language.nativeLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            onOpenLanguageTheme?.let {
                                OutlinedButton(onClick = it, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Icon(Icons.Filled.Palette, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Theme & Language")
                                }
                            }
                            onOpenBackupSecurity?.let {
                                OutlinedButton(onClick = it, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Icon(Icons.Filled.Backup, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Backup & Security")
                                }
                            }
                            onOpenDiagnosticsScreen?.let {
                                OutlinedButton(onClick = it, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Icon(Icons.Filled.Speed, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Diagnostics")
                                }
                            }
                            onOpenRoomsScreen?.let {
                                OutlinedButton(onClick = it, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Icon(Icons.Filled.MeetingRoom, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Rooms")
                                }
                            }
                            onOpenNotificationsScreen?.let {
                                OutlinedButton(onClick = it, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Icon(Icons.Filled.Notifications, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Notifications")
                                }
                            }
                            onOpenAboutScreen?.let {
                                OutlinedButton(onClick = it, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Icon(Icons.Filled.Info, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("About App")
                                }
                            }
                        }
                    }
                }
                SectionHeader(
                    title = "Account & Cloud Sync",
                    subtitle = "Private Google-authenticated backup of non-secret profiles & preferences"
                )
                CloudSyncAccountCard(
                    cloudUser = cloudUser,
                    syncStatus = syncStatus,
                    pendingSyncCount = pendingSyncCount,
                    syncAudit = syncAudit,
                    isOfflineMode = settings.offlineMode,
                    backupStatus = backupStatus,
                    lastBackupTimestampMs = lastBackupTimestampMs,
                    lastSyncError = lastSyncError,
                    recentBackupRecords = recentBackupRecords,
                    onCloudSignedIn = onCloudSignedIn,
                    onSignOutCloud = onSignOutCloud,
                    onDeleteCloudAccount = onDeleteCloudAccount,
                    onPushCloud = onPushCloud,
                    onPullCloud = onPullCloud,
                    onFlushQueue = onFlushQueue,
                    onCreateCloudBackup = onCreateCloudBackup,
                    onPrepareRestorePreview = onPrepareRestorePreview,
                    onCancelCloudSync = onCancelCloudSync,
                    onNotifyUser = onNotifyUser
                )
                if (restorePreview != null) {
                    Phase06CloudBackupDialog(
                        preview = restorePreview,
                        isApplying = isRestoringPreview,
                        onApply = onApplyRestorePreview,
                        onDismiss = onDismissRestorePreview
                    )
                }
            }
        }
        item {
            ResponsiveContentSlot {
                SectionHeader(
                    title = "Appearance & Region",
                    subtitle = "Theme palette, accessibility contrast, and global RTL languages"
                )
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Palette, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Visual Identity & Theme", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "Graphite • Clean White • Champagne Gold",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.testTag("fixed_visual_identity_label")
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onSelectTheme(mode) },
                                    label = { Text(mode.label) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("theme_mode_${mode.storageKey}")
                                )
                            }
                        }
                        SwitchSettingRow("High-Contrast Accessibility", "Sharper outlines & stronger ink contrast", settings.highContrast, onToggleHighContrast)

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Language, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Global Language & RTL", style = MaterialTheme.typography.titleMedium)
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = settings.language == lang,
                                    onClick = { onSelectLanguage(lang) },
                                    label = { Text(lang.nativeLabel) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_lang_${lang.code}")
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            ResponsiveContentSlot {
                SectionHeader(
                    title = "Control & Intelligence",
                    subtitle = "Access role, AI provider routing, and tactile safety behavior"
                )
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Tune, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Active User Role", style = MaterialTheme.typography.titleMedium)
                        }
                        Text("Guest accounts cannot execute sensitive locks, power, or pairing actions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UserRole.entries.forEach { role ->
                                FilterChip(
                                    selected = settings.activeRole == role,
                                    onClick = { onSelectRole(role) },
                                    label = { Text(role.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        SwitchSettingRow("Offline-Only Mode", "Use local command engine exclusively", settings.offlineMode, onToggleOffline)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow("Low-Bandwidth Mode", "Minimize payload & streaming overhead", settings.lowBandwidthMode, onToggleLowBandwidth)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow("Optional Gemini AI", "Route requests through Firebase AI Logic", settings.aiEnabled, onToggleAi)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow("Text-to-Speech Replies", "Speak AI & offline feedback", settings.ttsEnabled, onToggleTts)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow("Haptic Remote Keys", "Tactile vibration feedback", settings.hapticsEnabled, onToggleHaptics)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchSettingRow("2-Step Sensitive Confirmation", "Prompt before locks/alarms/PC lock", settings.requireTwoStepSensitive, onToggleTwoStep)
                    }
                }
            }
        }
        item {
            ResponsiveContentSlot {
                SectionHeader(
                    title = "Homes & Locations",
                    subtitle = "${homes.size} configured control location(s)"
                )
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Home, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Registered Locations", style = MaterialTheme.typography.titleMedium)
                        }
                        homes.forEach { h ->
                            val isSelected = h.id == settings.activeHomeId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { onSelectHome(h.id) },
                                        modifier = Modifier.testTag("home_select_${h.id}")
                                    )
                                    Text(
                                        text = h.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                                if (isSelected) {
                                    StatusPillBadge(label = "Active", tone = StatusTone.GOLD)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newHomeName,
                                onValueChange = { newHomeName = it },
                                label = { Text("Add location") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("add_home_input")
                            )
                            Button(
                                onClick = {
                                    val trimmed = newHomeName.trim()
                                    if (trimmed.isNotEmpty()) {
                                        onAddHome(trimmed)
                                        newHomeName = ""
                                    }
                                },
                                enabled = newHomeName.isNotBlank(),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("add_home_button")
                            ) { Text("Add") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecurityPrivacyTab(
    settings: AppSettings,
    sessions: List<TrustedSessionEntity>,
    securityLogs: List<SecurityLogEntity>,
    onSetRetentionDays: (Int) -> Unit,
    onRevokeSession: (TrustedSessionEntity) -> Unit,
    onDisconnectAll: () -> Unit,
    onWipeData: () -> Unit,
    onExportBackup: suspend (String) -> Result<String>,
    onImportBackup: suspend (String, String) -> Result<Int>,
    onNotifyUser: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showWipeConfirm by remember { mutableStateOf(false) }
    var showDisconnectAllConfirm by remember { mutableStateOf(false) }
    var pendingExportPassphrase by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            val passphrase = pendingExportPassphrase
            scope.launch {
                try {
                    val res = onExportBackup(passphrase)
                    res.onSuccess { encrypted ->
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openOutputStream(uri)?.use {
                                it.write(encrypted.toByteArray(Charsets.UTF_8))
                            }
                        }
                        onNotifyUser("AES-256 encrypted backup saved.")
                    }.onFailure {
                        onNotifyUser("Backup failed: ${it.localizedMessage ?: "Invalid backup state"}")
                    }
                } finally {
                    pendingExportPassphrase = ""
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val passphrase = pendingExportPassphrase
            scope.launch {
                try {
                    val data = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    }
                    val res = onImportBackup(data, passphrase)
                    res.onSuccess { count -> onNotifyUser("Restored $count device(s). Re-pair to resume control.") }
                        .onFailure { onNotifyUser("Restore failed: ${it.localizedMessage ?: "Verification failed"}") }
                } finally {
                    pendingExportPassphrase = ""
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.testTag("security_privacy_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ResponsiveContentSlot {
                LuxuryCard(highlightBorder = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.PrivacyTip, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Privacy Dashboard", style = MaterialTheme.typography.titleMedium)
                        }
                        Text("• All devices, pairings, and logs stored locally in Room SQLite.\n• No hidden remote access or background microphone capture.\n• Gemini AI uses Firebase App Check with zero embedded API keys.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Data Retention Policy:", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(7, 30, 90).forEach { days ->
                                FilterChip(
                                    selected = settings.retentionDays == days,
                                    onClick = { onSetRetentionDays(days) },
                                    label = { Text("${days}d") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            ResponsiveContentSlot {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Security, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Active & Trusted Sessions (${sessions.count { it.isActive }})", style = MaterialTheme.typography.titleMedium)
                        }
                        val active = sessions.filter { it.isActive }
                        if (active.isEmpty()) {
                            Text("No active peer sessions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            active.forEach { s ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${s.peerName} (${s.peerRole})", style = MaterialTheme.typography.titleSmall)
                                        Text("Scopes: ${s.scopesCsv}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(onClick = { onRevokeSession(s) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text("Revoke")
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = { showDisconnectAllConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("disconnect_all_button")
                        ) {
                            Icon(Icons.Filled.PowerOff, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Disconnect All Sessions")
                        }
                    }
                }
            }
        }
        item {
            ResponsiveContentSlot {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Backup, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Encrypted Backup & Restore (AES-256-GCM)", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedTextField(
                            value = pendingExportPassphrase,
                            onValueChange = { pendingExportPassphrase = it },
                            label = { Text("Backup Passphrase (min 8 chars)") },
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { exportLauncher.launch("all_in_one_remote_backup.aior") },
                                enabled = pendingExportPassphrase.length >= 8,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("Export") }
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("text/plain", "*/*")) },
                                enabled = pendingExportPassphrase.length >= 8,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Restore, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Restore")
                            }
                        }
                        OutlinedButton(
                            onClick = { showWipeConfirm = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.DeleteForever, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete Local Logs & History", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
        val canViewAdminAudit = Phase09SecurityAuditEngine.canViewAdminDiagnostics(settings.activeRole)
        item {
            ResponsiveContentSlot {
                SectionHeader(
                    title = "Security Audit Log",
                    subtitle = if (canViewAdminAudit) "${securityLogs.size} recorded event(s)" else "Owner access required"
                )
            }
        }
        if (!canViewAdminAudit) {
            item {
                ResponsiveContentSlot {
                    LuxuryCard {
                        Column(
                            Modifier
                                .padding(16.dp)
                                .testTag("admin_diagnostics_restricted_banner"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusPillBadge(label = "Restricted • ${settings.activeRole.label}", tone = StatusTone.WARNING)
                            Text(
                                text = "Security audit log entries and crypto inspection details require Owner role.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            items(securityLogs.take(20), key = { it.id }) { log ->
                ResponsiveContentSlot {
                    LuxuryCard {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${log.eventType} • ${log.outcome}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(log.details, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    if (showDisconnectAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDisconnectAllConfirm = false },
            title = { Text("Disconnect All Sessions?") },
            text = { Text("Every trusted and temporary connection will be revoked immediately.") },
            confirmButton = {
                Button(onClick = { onDisconnectAll(); showDisconnectAllConfirm = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Disconnect All")
                }
            },
            dismissButton = { TextButton(onClick = { showDisconnectAllConfirm = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } }
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Clear Local Logs & History?") },
            text = { Text("Removes command history, automation runs, notifications, and active sessions. Device profiles remain.") },
            confirmButton = {
                Button(onClick = { onWipeData(); showWipeConfirm = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Clear Logs")
                }
            },
            dismissButton = { TextButton(onClick = { showWipeConfirm = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } }
        )
    }
}

@Composable
private fun HealthEnergyTab(
    settings: AppSettings,
    devices: List<DeviceEntity>,
    diagnostics: List<String>,
    auditSnapshot: Phase09SecurityAuditSnapshot,
    deviceCompatibility: DeviceCompatibilitySnapshot? = null,
    startupMetrics: StartupMetricsSnapshot? = null,
    onRefresh: () -> Unit
) {
    val metered = devices.filter { it.energyWatts != null }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            ResponsiveContentSlot {
                LuxuryCard(highlightBorder = true) {
                    Column(
                        Modifier
                            .padding(16.dp)
                            .testTag("phase09_security_posture_card"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Security, null, tint = MaterialTheme.colorScheme.primary)
                                Text("Security, Permissions & Reliability", style = MaterialTheme.typography.titleMedium)
                            }
                            IconButton(onClick = onRefresh) {
                                Icon(Icons.Filled.Refresh, "Refresh posture diagnostics")
                            }
                        }

                        Text("Auth: ${auditSnapshot.authSummary}", style = MaterialTheme.typography.bodySmall)
                        Text("Cloud Sync: ${auditSnapshot.syncSummary}", style = MaterialTheme.typography.bodySmall)
                        Text("Backup: ${auditSnapshot.backupSummary}", style = MaterialTheme.typography.bodySmall)
                        Text("Sessions: ${auditSnapshot.sessionSummary}", style = MaterialTheme.typography.bodySmall)
                        Text("Drivers: ${auditSnapshot.driverHealthSummary}", style = MaterialTheme.typography.bodySmall)
                        Text("Network: ${auditSnapshot.networkSummary}", style = MaterialTheme.typography.bodySmall)

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("Security Posture Checks", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        auditSnapshot.checks.forEach { check ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(check.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text(check.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPillBadge(
                                    label = check.severity.name,
                                    tone = when (check.severity) {
                                        AuditSeverity.PASS -> StatusTone.SUCCESS
                                        AuditSeverity.INFO -> StatusTone.INFO
                                        AuditSeverity.WARNING, AuditSeverity.RESTRICTED -> StatusTone.WARNING
                                    }
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("Runtime Permission Status", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        auditSnapshot.permissions.forEach { perm ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text("${perm.label} (${perm.apiRangeLabel})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(perm.purpose, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPillBadge(
                                    label = if (perm.isGranted) "Granted" else if (perm.isRequiredForCoreFeature) "Needed" else "Optional",
                                    tone = when {
                                        perm.isGranted -> StatusTone.SUCCESS
                                        perm.isRequiredForCoreFeature -> StatusTone.WARNING
                                        else -> StatusTone.INFO
                                    }
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("Verification Boundaries", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        auditSnapshot.knownLimitations.forEach { limitation ->
                            Text("• $limitation", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (!auditSnapshot.adminDiagnosticsAllowed) {
            item {
                ResponsiveContentSlot {
                    LuxuryCard {
                        Column(
                            Modifier
                                .padding(16.dp)
                                .testTag("health_admin_restricted_banner"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusPillBadge(label = "Restricted • ${settings.activeRole.label}", tone = StatusTone.WARNING)
                            Text(
                                text = "Startup metrics and deep internal diagnostics require Owner role.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            item {
                ResponsiveContentSlot {
                    LuxuryCard(highlightBorder = true) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.HealthAndSafety, null, tint = MaterialTheme.colorScheme.primary)
                                    Text("Startup & Memory Diagnostics", style = MaterialTheme.typography.titleMedium)
                                }
                                IconButton(onClick = onRefresh) { Icon(Icons.Filled.Refresh, "Re-run diagnostics") }
                            }
                            if (startupMetrics != null) {
                                Text(
                                    text = startupMetrics.toDisplaySummary(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("startup_metrics_summary")
                                )
                            } else {
                                Text(
                                    text = "Startup metrics available when launched from app runtime.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (deviceCompatibility != null) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Text("Compatibility Profile", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "${deviceCompatibility.shortSummary}\n" +
                                        "Tier: ${deviceCompatibility.performanceTier.label}\n" +
                                        "GMS: ${deviceCompatibility.gmsStatusLabel}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                deviceCompatibility.compatibilityNotes.forEach { note ->
                                    Text("• $note", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            item {
                ResponsiveContentSlot {
                    LuxuryCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Device Health & Network Diagnostics", style = MaterialTheme.typography.titleMedium)
                            diagnostics.forEach { line ->
                                Text("• $line", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        item {
            ResponsiveContentSlot {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Energy Monitor", style = MaterialTheme.typography.titleMedium)
                        if (metered.isEmpty()) {
                            Text(
                                "No live energy-metering smart plugs paired yet. Wattage figures are shown only when reported by real compatible hardware.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            metered.forEach { d ->
                                Text("${d.name}: ${d.energyWatts} W", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
        item {
            ResponsiveContentSlot {
                SectionHeader(title = "Firmware & Verification Status")
            }
        }
        items(devices, key = { it.id }) { d ->
            ResponsiveContentSlot {
                LuxuryCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(d.name, style = MaterialTheme.typography.titleSmall)
                            Text("Firmware: ${d.firmwareVersion} • ${d.testingStatus}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        CompatibilityBadge(d.compatStatus)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryNotificationsTab(
    history: List<CommandHistoryEntity>,
    notifications: List<AppNotificationEntity>,
    onMarkRead: () -> Unit,
    onClearNotifs: () -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            ResponsiveContentSlot {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Notifications, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Notifications (${notifications.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    Row {
                        TextButton(
                            onClick = onMarkRead,
                            enabled = notifications.any { !it.isRead },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Mark Read") }
                        TextButton(
                            onClick = onClearNotifs,
                            enabled = notifications.isNotEmpty(),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Clear") }
                    }
                }
            }
        }
        if (notifications.isEmpty()) {
            item {
                ResponsiveContentSlot {
                    LuxuryCard {
                        Text("No alerts.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            items(notifications.take(15), key = { it.id }) { n ->
                ResponsiveContentSlot {
                    LuxuryCard {
                        Column(Modifier.padding(14.dp)) {
                            Text(n.title, style = MaterialTheme.typography.titleSmall, fontWeight = if (n.isRead) FontWeight.Normal else FontWeight.Bold)
                            Text(n.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item {
            ResponsiveContentSlot {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.History, null, tint = MaterialTheme.colorScheme.primary)
                    Text("Command History (${history.size})", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        items(history.take(30), key = { it.id }) { h ->
            ResponsiveContentSlot {
                LuxuryCard {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${h.deviceName} → ${h.action}", style = MaterialTheme.typography.titleSmall)
                            Text(h.errorReason ?: "${h.source} • ${h.latencyMs}ms", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        CommandStatusPill(h.status)
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginsHelpTab(
    plugins: List<PluginEntity>,
    onTogglePlugin: (PluginEntity) -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            ResponsiveContentSlot {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Extension, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Declarative Plugin Manager", style = MaterialTheme.typography.titleMedium)
                        }
                        Text("Play-Policy safe: plugins are read-only JSON device/protocol descriptors. No external executable code (.dex/.jar/.so) is ever downloaded or executed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        items(plugins, key = { it.pluginId }) { p ->
            ResponsiveContentSlot {
                LuxuryCard {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${p.name} v${p.version}", style = MaterialTheme.typography.titleSmall)
                            Text(p.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            StatusPillBadge(
                                label = if (p.signatureVerified) "Verified Manifest" else "Community Manifest",
                                tone = if (p.signatureVerified) StatusTone.SUCCESS else StatusTone.WARNING
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(checked = p.isEnabled, onCheckedChange = { onTogglePlugin(p) })
                    }
                }
            }
        }
        item {
            ResponsiveContentSlot {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.AutoMirrored.Filled.HelpOutline, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Ecosystem & Troubleshooting Guide", style = MaterialTheme.typography.titleMedium)
                        }
                        Text("• Unified Android App: Main Remote + Built-in Phone Companion Mode (Single APK, MediaProjection consent in Devices → Ecosystem Hub).\n• Windows PC Receiver: Source in /windows-receiver/ (.NET 8 SDK required on Windows).\n• Web Dashboard: Source in /web-dashboard/ (Token-authenticated React/TypeScript SPA launched cleanly from Ecosystem Hub).\n• IR Missing? Use a USB-C or Wi-Fi IR hub.\n• Offline / AI Quota Hit? Switch to Local Offline Engine automatically.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudSyncAccountCard(
    cloudUser: CloudUserInfo?,
    syncStatus: CloudSyncUiState,
    pendingSyncCount: Int,
    syncAudit: List<CloudSyncAudit>,
    isOfflineMode: Boolean,
    backupStatus: BackupStatus,
    lastBackupTimestampMs: Long,
    lastSyncError: String?,
    recentBackupRecords: List<CloudBackupRecord>,
    onCloudSignedIn: (FirebaseUser) -> Unit,
    onSignOutCloud: (CredentialManager) -> Unit,
    onDeleteCloudAccount: (android.content.Context, CredentialManager) -> Unit,
    onPushCloud: () -> Unit,
    onPullCloud: () -> Unit,
    onFlushQueue: () -> Unit,
    onCreateCloudBackup: () -> Unit,
    onPrepareRestorePreview: () -> Unit,
    onCancelCloudSync: () -> Unit,
    onNotifyUser: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sc = MaterialTheme.statusColors
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    val isBusy = syncStatus is CloudSyncUiState.Syncing

    LuxuryCard(highlightBorder = cloudUser != null) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (cloudUser != null) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = if (cloudUser != null) sc.successFg else MaterialTheme.colorScheme.primary
                )
                Column(Modifier.weight(1f)) {
                    Text("Cloud Sync & Google Account", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (cloudUser != null) "Private Firestore space active (Spark free tier)"
                        else "Optional — local/offline mode works without sign-in",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (cloudUser == null) {
                Text(
                    "Sign in with Google to sync non-secret device profiles, groups, automations, preferences, and SHA-256 backup checksums. Pairing PINs and HMAC keys never leave this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        GoogleAuthManager.onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            scope = scope,
                            onAuthSuccess = onCloudSignedIn,
                            onAuthCancelled = { onNotifyUser("Google Sign-In cancelled. Local mode remains active.") },
                            onAuthError = { onNotifyUser(it) }
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("google_sign_in_button")
                ) {
                    Icon(Icons.Filled.AccountCircle, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign in with Google")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(cloudUser.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            cloudUser.email ?: "UID: ${cloudUser.uid.take(10)}…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = { showSignOutConfirm = true },
                        enabled = !isBusy,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("cloud_sign_out_button")
                    ) { Text("Sign Out") }
                }

                val statusText = when (syncStatus) {
                    is CloudSyncUiState.Syncing -> syncStatus.message
                    is CloudSyncUiState.Success -> syncStatus.summary.message
                    is CloudSyncUiState.Error -> syncStatus.message
                    else -> "Ready to sync • $pendingSyncCount queued offline"
                }
                Text(
                    statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = when (syncStatus) {
                        is CloudSyncUiState.Error -> MaterialTheme.colorScheme.error
                        is CloudSyncUiState.Success -> sc.successFg
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPillBadge(
                        label = if (isOfflineMode) "Offline Mode" else "Cloud Enabled",
                        tone = if (isOfflineMode) StatusTone.WARNING else StatusTone.SUCCESS
                    )
                    val (bkpLabel, bkpTone) = when (backupStatus) {
                        BackupStatus.CONFIRMED -> "Backup Confirmed" to StatusTone.SUCCESS
                        BackupStatus.BACKING_UP -> "Backing Up…" to StatusTone.INFO
                        BackupStatus.RESTORED -> "Restored" to StatusTone.SUCCESS
                        BackupStatus.RESTORE_PREVIEW_READY -> "Preview Ready" to StatusTone.INFO
                        BackupStatus.FAILED -> "Backup Failed" to StatusTone.ERROR
                        BackupStatus.CORRUPTED -> "Backup Corrupted" to StatusTone.ERROR
                        BackupStatus.NEVER_BACKED_UP -> "No Backup Yet" to StatusTone.WARNING
                    }
                    StatusPillBadge(label = bkpLabel, tone = bkpTone)
                }

                val lastBackupLabel = if (lastBackupTimestampMs > 0L) {
                    val fmt = java.text.DateFormat.getDateTimeInstance(
                        java.text.DateFormat.SHORT,
                        java.text.DateFormat.SHORT
                    ).format(java.util.Date(lastBackupTimestampMs))
                    "Last confirmed backup: $fmt"
                } else {
                    "Last confirmed backup: Never"
                }
                Text(
                    lastBackupLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("cloud_last_backup_text")
                )

                if (!lastSyncError.isNullOrBlank()) {
                    Text(
                        "Last error: $lastSyncError",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("cloud_last_error_text")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onPushCloud,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("cloud_push_button")
                    ) {
                        Icon(Icons.Filled.CloudUpload, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Push")
                    }
                    OutlinedButton(
                        onClick = onPullCloud,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("cloud_pull_button")
                    ) {
                        Icon(Icons.Filled.CloudDownload, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pull")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onCreateCloudBackup,
                        enabled = !isBusy && !isOfflineMode,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("cloud_backup_now_button")
                    ) {
                        Icon(Icons.Filled.Backup, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Backup Now")
                    }
                    OutlinedButton(
                        onClick = onPrepareRestorePreview,
                        enabled = !isBusy && !isOfflineMode,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("cloud_restore_preview_button")
                    ) {
                        Icon(Icons.Filled.Restore, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore")
                    }
                }

                if (isBusy) {
                    OutlinedButton(
                        onClick = onCancelCloudSync,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cloud_cancel_sync_button")
                    ) {
                        Icon(Icons.Filled.Cancel, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cancel Sync")
                    }
                }

                OutlinedButton(
                    onClick = onFlushQueue,
                    enabled = !isBusy && pendingSyncCount > 0,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cloud_flush_queue_button")
                ) {
                    Icon(Icons.Filled.CloudQueue, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Flush Offline Queue ($pendingSyncCount)")
                }

                if (recentBackupRecords.isNotEmpty()) {
                    val latest = recentBackupRecords.first()
                    Text(
                        "Latest backup snapshot: ${latest.deviceCount} device(s), ${latest.groupCount} group(s), ${latest.automationCount} automation(s) • SHA-256 ${latest.sha256Checksum.take(10)}…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (syncAudit.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Recent Sync Audit", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        syncAudit.take(3).forEach { entry ->
                            Text(
                                "• ${entry.outcome}: ${entry.detail}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cloud_delete_account_button")
                ) {
                    Icon(Icons.Filled.DeleteForever, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete Cloud Account & Data", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Sign Out?") },
            text = { Text("Cloud sync will pause. Your local devices, pairings, and offline remote control remain intact.") },
            confirmButton = {
                Button(
                    onClick = { onSignOutCloud(credentialManager); showSignOutConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Sign Out") }
            },
            dismissButton = { TextButton(onClick = { showSignOutConfirm = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Cloud Account & Data?") },
            text = { Text("You will be asked to re-authenticate with Google. All synced cloud profiles, groups, automations, preferences, backup metadata, and audit logs will be permanently deleted.") },
            confirmButton = {
                Button(
                    onClick = { onDeleteCloudAccount(context, credentialManager); showDeleteConfirm = false },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_delete_cloud_account_button")
                ) { Text("Re-Auth & Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
