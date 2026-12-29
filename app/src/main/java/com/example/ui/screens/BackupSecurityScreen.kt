package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PowerOff
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.cloud.BackupStatus
import com.example.cloud.CloudBackupRecord
import com.example.cloud.CloudRestorePreview
import com.example.cloud.CloudSyncUiState
import com.example.cloud.CloudUserInfo
import com.example.cloud.GoogleAuthManager
import com.example.cloud.RestoreApplyMode
import com.example.data.local.AppSettings
import com.example.data.local.SecurityLogEntity
import com.example.data.local.TrustedSessionEntity
import com.example.security.Phase09SecurityAuditEngine
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.LuxuryGoldHeroCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.AllInOneMonoStyle
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/**
 * Screen 13 — Dedicated Backup & Security center featuring Google Cloud Sync,
 * SHA-256 restore previews, AES-256-GCM local backups, 2-step confirmation, session
 * revocation, and Owner-gated security audit logs.
 */
@Composable
fun BackupSecurityScreen(
    settings: AppSettings,
    sessions: List<TrustedSessionEntity>,
    securityLogs: List<SecurityLogEntity>,
    cloudUser: CloudUserInfo?,
    syncStatus: CloudSyncUiState,
    pendingSyncCount: Int,
    backupStatus: BackupStatus,
    lastBackupTimestampMs: Long,
    recentBackupRecords: List<CloudBackupRecord>,
    restorePreview: CloudRestorePreview?,
    isRestoringPreview: Boolean,
    onBack: () -> Unit,
    onCloudSignedIn: (FirebaseUser) -> Unit,
    onSignOutCloud: (CredentialManager) -> Unit,
    onPushCloud: () -> Unit,
    onPullCloud: () -> Unit,
    onCreateCloudBackup: () -> Unit,
    onPrepareRestorePreview: () -> Unit,
    onApplyRestorePreview: (RestoreApplyMode) -> Unit,
    onDismissRestorePreview: () -> Unit,
    onToggleTwoStep: (Boolean) -> Unit,
    onSetRetentionDays: (Int) -> Unit,
    onRevokeSession: (TrustedSessionEntity) -> Unit,
    onDisconnectAll: () -> Unit,
    onWipeData: () -> Unit,
    onExportBackup: suspend (String) -> Result<String>,
    onImportBackup: suspend (String, String) -> Result<Int>,
    onNotifyUser: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var passphrase by remember { mutableStateOf("") }
    var showDisconnectConfirm by remember { mutableStateOf(false) }
    var showWipeConfirm by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            val activePass = passphrase
            scope.launch {
                try {
                    onExportBackup(activePass).onSuccess { encrypted ->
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
                    passphrase = ""
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val activePass = passphrase
            scope.launch {
                try {
                    val data = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    }
                    onImportBackup(data, activePass)
                        .onSuccess { count -> onNotifyUser("Restored $count device(s). Re-pair to resume control.") }
                        .onFailure { onNotifyUser("Restore failed: ${it.localizedMessage ?: "Verification failed"}") }
                } finally {
                    passphrase = ""
                }
            }
        }
    }

    val activeSessions = remember(sessions) { sessions.filter { it.isActive } }
    val isBusy = syncStatus is CloudSyncUiState.Syncing
    val canViewAudit = Phase09SecurityAuditEngine.canViewAdminDiagnostics(settings.activeRole)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("backup_security_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryGoldHeroCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GoldIconTile(icon = Icons.Filled.Shield, highlighted = true)
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Zero-Trust Backup & Security",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${activeSessions.size} active session(s) • 2-Step ${if (settings.requireTwoStepSensitive) "Enabled" else "Standard"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPillBadge(
                            label = if (cloudUser != null) "Cloud Connected" else "Local Only",
                            tone = if (cloudUser != null) StatusTone.SUCCESS else StatusTone.INFO,
                            icon = if (cloudUser != null) Icons.Filled.CloudDone else Icons.Filled.CloudOff
                        )
                        StatusPillBadge(
                            label = backupStatus.name.replace('_', ' '),
                            tone = if (backupStatus == BackupStatus.CONFIRMED || backupStatus == BackupStatus.RESTORED) StatusTone.SUCCESS else StatusTone.GOLD
                        )
                    }
                }
            }
        }

        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryCard(highlightBorder = cloudUser != null) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GoldIconTile(icon = Icons.Filled.Backup)
                            Column(Modifier.weight(1f)) {
                                Text("Google Cloud Sync & Backup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    cloudUser?.email ?: "Non-secret device profiles & automations only",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (cloudUser == null) {
                            Button(
                                onClick = {
                                    GoogleAuthManager.onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onAuthSuccess = onCloudSignedIn,
                                        onAuthCancelled = { onNotifyUser("Google Sign-In cancelled.") },
                                        onAuthError = onNotifyUser
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.AccountCircle, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Sign in with Google")
                            }
                        } else {
                            if (lastBackupTimestampMs > 0L) {
                                Text(
                                    "Last backup: ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(lastBackupTimestampMs))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            recentBackupRecords.firstOrNull()?.let { latest ->
                                Text(
                                    "SHA-256: ${latest.sha256Checksum.take(18)}…",
                                    style = AllInOneMonoStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = onCreateCloudBackup,
                                    enabled = !isBusy && !settings.offlineMode,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("backup_screen_now_btn")
                                ) {
                                    Icon(Icons.Filled.CloudUpload, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Backup Now")
                                }
                                OutlinedButton(
                                    onClick = onPrepareRestorePreview,
                                    enabled = !isBusy && !settings.offlineMode,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("backup_screen_restore_btn")
                                ) {
                                    Icon(Icons.Filled.CloudDownload, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Restore Preview")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(onClick = onPushCloud, enabled = !isBusy, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                    Text("Push ($pendingSyncCount)")
                                }
                                OutlinedButton(onClick = onPullCloud, enabled = !isBusy, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                    Text("Pull")
                                }
                                TextButton(onClick = { onSignOutCloud(credentialManager) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text("Sign Out")
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GoldIconTile(icon = Icons.Filled.Lock)
                            Column(Modifier.weight(1f)) {
                                Text("Local Encrypted Backup (AES-256-GCM)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("Works offline with user-chosen passphrase", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = { passphrase = it },
                            label = { Text("Passphrase (min 8 chars)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { exportLauncher.launch("all_in_one_remote_backup.aior") },
                                enabled = passphrase.length >= 8,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("Export") }
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("text/plain", "*/*")) },
                                enabled = passphrase.length >= 8,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Restore, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Import")
                            }
                        }
                    }
                }
            }
        }

        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("2-Step Sensitive Confirmation", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("Always ask before locks, alarms, or PC Lock commands", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = settings.requireTwoStepSensitive, onCheckedChange = onToggleTwoStep)
                        }
                        Text("Log & Audit Retention", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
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
                        Button(
                            onClick = { showDisconnectConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.PowerOff, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Revoke All Sessions (${activeSessions.size})")
                        }
                        OutlinedButton(
                            onClick = { showWipeConfirm = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.DeleteForever, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Clear Local Logs & History", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        if (activeSessions.isNotEmpty()) {
            item {
                ResponsiveContentSlot(maxWidthDp = 760) {
                    SectionHeader(title = "Trusted Peer Sessions", subtitle = "${activeSessions.size} active")
                }
            }
            items(activeSessions, key = { it.sessionId }) { session ->
                ResponsiveContentSlot(maxWidthDp = 760) {
                    LuxuryCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(session.peerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("Scopes: ${session.scopesCsv}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onRevokeSession(session) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("Revoke")
                            }
                        }
                    }
                }
            }
        }

        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                SectionHeader(
                    title = "Security Audit Trail",
                    subtitle = if (canViewAudit) "${securityLogs.size} entry(ies)" else "Owner role required"
                )
            }
        }
        if (canViewAudit) {
            items(securityLogs.take(15), key = { it.id }) { log ->
                ResponsiveContentSlot(maxWidthDp = 760) {
                    LuxuryCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GoldIconTile(icon = Icons.Filled.Security, size = 36.dp, iconSize = 18.dp)
                            Column(Modifier.weight(1f)) {
                                Text("${log.eventType} • ${log.outcome}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(log.details, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.size(24.dp)) }
    }

    if (restorePreview != null) {
        Phase06CloudBackupDialog(
            preview = restorePreview,
            isApplying = isRestoringPreview,
            onApply = onApplyRestorePreview,
            onDismiss = onDismissRestorePreview
        )
    }

    if (showDisconnectConfirm) {
        AlertDialog(
            onDismissRequest = { showDisconnectConfirm = false },
            title = { Text("Revoke All Sessions?") },
            text = { Text("Every trusted and temporary session will terminate immediately.") },
            confirmButton = {
                Button(onClick = { onDisconnectAll(); showDisconnectConfirm = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Disconnect All")
                }
            },
            dismissButton = { TextButton(onClick = { showDisconnectConfirm = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } }
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Clear Local Logs & History?") },
            text = { Text("Removes command history, notifications, and active sessions. Saved devices remain.") },
            confirmButton = {
                Button(onClick = { onWipeData(); showWipeConfirm = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Clear")
                }
            },
            dismissButton = { TextButton(onClick = { showWipeConfirm = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") } }
        )
    }
}
