package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppSettings
import com.example.ui.components.LuxuryCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.AllInOneMonoStyle
import com.example.ui.theme.statusColors
import com.example.update.UpdateHistoryItem
import com.example.update.UpdateReleaseInfo
import com.example.update.UpdateSeverity
import com.example.update.UpdateUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun UpdateCenterPanel(
    settings: AppSettings,
    installedVersion: String,
    installedVersionCode: Int,
    configuredRepo: String,
    lastCheckedAtMillis: Long,
    updateState: UpdateUiState,
    history: List<UpdateHistoryItem>,
    hasActiveSession: Boolean,
    onCheckNow: () -> Unit,
    onDownloadUpdate: (UpdateReleaseInfo) -> Unit,
    onInstallVerified: (String) -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit,
    onSelectFrequencyHours: (Int) -> Unit
) {
    val sc = MaterialTheme.statusColors

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Installed version overview
        item {
            ResponsiveContentSlot {
                LuxuryCard(highlightBorder = updateState is UpdateUiState.UpdateAvailable || updateState is UpdateUiState.VerifiedReadyToInstall) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                Icon(
                                    Icons.Filled.SystemUpdate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.updates_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Installed: v$installedVersion (build $installedVersionCode)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (hasActiveSession) {
                                StatusPillBadge("Session Active", StatusTone.WARNING)
                            }
                        }

                        Text(
                            text = if (configuredRepo.isNotBlank()) {
                                "Source: Official GitHub Releases (github.com/$configuredRepo)"
                            } else {
                                "Source: GitHub Releases (not configured yet)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = if (lastCheckedAtMillis > 0L) {
                                "Last checked: ${formatUpdateTimestamp(lastCheckedAtMillis)}"
                            } else {
                                "Last checked: Never"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = onCheckNow,
                            enabled = updateState !is UpdateUiState.Checking && updateState !is UpdateUiState.Downloading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("check_updates_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (updateState is UpdateUiState.Checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Checking GitHub Releases…")
                            } else {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.check_for_updates))
                            }
                        }
                    }
                }
            }
        }

        // Current status card
        item {
            ResponsiveContentSlot {
                when (updateState) {
                    UpdateUiState.Idle -> {
                        LuxuryCard {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Updates are verified over HTTPS with SHA-256 checksum, package identity, and signing certificate compatibility before Android prompts installation.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    UpdateUiState.Checking -> Unit

                    is UpdateUiState.NotConfigured -> {
                        LuxuryCard {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = sc.warningFg)
                                    Text("Repository Not Configured", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                }
                                Text(
                                    text = updateState.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    is UpdateUiState.UpToDate -> {
                        LuxuryCard {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = sc.successFg)
                                Column {
                                    Text("You're up to date", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "Version ${updateState.installedVersion} is the latest verified stable release.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    is UpdateUiState.UpdateAvailable -> {
                        UpdateAvailableCard(
                            release = updateState.release,
                            installedVersion = updateState.installedVersion,
                            hasActiveSession = hasActiveSession,
                            onDownload = { onDownloadUpdate(updateState.release) }
                        )
                    }

                    is UpdateUiState.Downloading -> {
                        LuxuryCard(highlightBorder = true) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = "Downloading v${updateState.release.versionName} (${updateState.progressPercent}%)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (updateState.progressPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "${formatBytes(updateState.bytesRead)} / ${if (updateState.totalBytes > 0L) formatBytes(updateState.totalBytes) else "calculating…"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    is UpdateUiState.VerifiedReadyToInstall -> {
                        LuxuryCard(highlightBorder = true) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = sc.successFg)
                                    Text(
                                        text = "Verified & Ready — v${updateState.release.versionName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "Package ID: ${if (updateState.packageVerified) "Verified" else "Unverified"}  •  Signing Cert: ${if (updateState.signatureVerified) "Matched" else "Mismatch"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sc.successFg
                                )
                                Text(
                                    text = "SHA-256: ${updateState.verifiedSha256}",
                                    style = AllInOneMonoStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { onInstallVerified(updateState.apkFilePath) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("install_verified_update_button"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.install_update))
                                }
                                Text(
                                    text = "Android will ask for your final confirmation before installing. Updates never install silently.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    is UpdateUiState.Error -> {
                        LuxuryCard {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = sc.errorFg)
                                    Text("Update Check Issue", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                }
                                Text(
                                    text = updateState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (updateState.canRetry) {
                                    OutlinedButton(
                                        onClick = onCheckNow,
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Retry Check")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Update Preferences
        item {
            ResponsiveContentSlot {
                SectionHeader(title = "Update Preferences", subtitle = "Control automatic checks without interrupting active remote sessions")
                LuxuryCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Automatic Update Checks", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Quietly check GitHub Releases when online and idle.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.autoUpdateEnabled,
                                onCheckedChange = onToggleAutoCheck,
                                modifier = Modifier.testTag("auto_update_switch")
                            )
                        }

                        Text("Check Frequency", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(24 to "Daily", 168 to "Weekly", 0 to "Manual Only").forEach { (hours, label) ->
                                FilterChip(
                                    selected = settings.updateFrequencyHours == hours,
                                    onClick = { onSelectFrequencyHours(hours) },
                                    label = { Text(label) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // History
        item {
            ResponsiveContentSlot {
                SectionHeader(title = "Release Check History", subtitle = "${history.size} cached release record(s)")
            }
        }
        if (history.isEmpty()) {
            item {
                ResponsiveContentSlot {
                    LuxuryCard {
                        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "No releases recorded yet. Tap Check for Updates after configuring your GitHub repository.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            items(history, key = { "${it.versionName}_${it.versionCode}" }) { item ->
                ResponsiveContentSlot {
                    LuxuryCard {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("v${item.versionName} (build ${item.versionCode})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                StatusPillBadge(item.severity.label, severityTone(item.severity))
                            }
                            Text(
                                "${item.releaseDate.ifBlank { "Undated" }} • ${if (item.isSigned) "Signed" else "Unsigned"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (item.notesPreview.isNotBlank()) {
                                Text(
                                    item.notesPreview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun UpdateAvailableCard(
    release: UpdateReleaseInfo,
    installedVersion: String,
    hasActiveSession: Boolean,
    onDownload: () -> Unit
) {
    val sc = MaterialTheme.statusColors
    LuxuryCard(highlightBorder = true) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "New Version Available",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                StatusPillBadge(release.severity.label, severityTone(release.severity))
            }
            Text(
                "v$installedVersion  →  v${release.versionName} (build ${release.versionCode})",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (release.releaseDate.isNotBlank()) {
                Text("Released: ${release.releaseDate}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("What's New", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        release.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!release.isSigned) {
                Text(
                    "Warning: This release is marked UNSIGNED and cannot upgrade an installed signed APK.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sc.warningFg
                )
            }
            if (hasActiveSession) {
                Text(
                    "An active remote session is running. Downloading will wait for your approval and won't interrupt control.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sc.warningFg
                )
            }
            Button(
                onClick = onDownload,
                enabled = release.isSigned,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("download_update_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("${stringResource(R.string.download_update)}${if (release.apkSizeBytes > 0) " (${formatBytes(release.apkSizeBytes)})" else ""}")
            }
        }
    }
}

@Composable
fun UpdateAvailableDialog(
    release: UpdateReleaseInfo,
    installedVersion: String,
    onOpenUpdateCenter: () -> Unit,
    onRemindLater: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onRemindLater,
        icon = { Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            Text(
                stringResource(R.string.update_available_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPillBadge(release.severity.label, severityTone(release.severity))
                Text("Installed: v$installedVersion  •  Latest: v${release.versionName}", style = MaterialTheme.typography.bodyMedium)
                if (release.releaseDate.isNotBlank()) {
                    Text("Release Date: ${release.releaseDate}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    release.releaseNotes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenUpdateCenter,
                modifier = Modifier.heightIn(min = 48.dp).testTag("dialog_view_update_button")
            ) {
                Text("Review & Download")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onRemindLater,
                modifier = Modifier.heightIn(min = 48.dp).testTag("dialog_remind_later_button")
            ) {
                Text(stringResource(R.string.remind_later))
            }
        }
    )
}

private fun severityTone(severity: UpdateSeverity): StatusTone = when (severity) {
    UpdateSeverity.CRITICAL_SECURITY -> StatusTone.ERROR
    UpdateSeverity.IMPORTANT -> StatusTone.WARNING
    UpdateSeverity.NORMAL -> StatusTone.SUCCESS
}

private fun formatUpdateTimestamp(millis: Long): String {
    return runCatching {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
    }.getOrDefault("Unknown")
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb) else String.format(Locale.US, "%.0f KB", kb)
}
