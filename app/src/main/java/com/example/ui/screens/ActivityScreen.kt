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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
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
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AppNotificationEntity
import com.example.data.local.AutomationEntity
import com.example.data.local.AutomationRunEntity
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.SecurityLogEntity
import com.example.data.local.TrustedSessionEntity
import com.example.experience.ActivityHistoryFilter
import com.example.experience.ActivityOutcomeFilter
import com.example.intelligence.DriverDiagnosticReport
import com.example.intelligence.ManufacturerProfile
import com.example.intelligence.ProtocolCapabilityReport
import com.example.ui.components.AnimatedConnectionDot
import com.example.ui.components.CommandStatusPill
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Consolidated Activity hub keeping the bottom navigation clean at 4 items while
 * preserving complete Automations, Command History, Notifications, Security Logs, and Drivers.
 */
@Composable
fun ActivityScreen(
    homeId: String,
    devices: List<DeviceEntity>,
    automations: List<AutomationEntity>,
    runs: List<AutomationRunEntity>,
    history: List<CommandHistoryEntity>,
    notifications: List<AppNotificationEntity>,
    securityLogs: List<SecurityLogEntity>,
    initialTab: Int = 0,
    onRunAutomation: (AutomationEntity) -> Unit,
    onToggleAutomation: (AutomationEntity) -> Unit,
    onSaveAutomation: (AutomationEntity) -> Unit,
    onDeleteAutomation: (String) -> Unit,
    onMarkNotificationsRead: () -> Unit,
    onClearNotifications: () -> Unit,
    driverDiagnostics: List<DriverDiagnosticReport> = emptyList(),
    protocolReports: List<ProtocolCapabilityReport> = emptyList(),
    manufacturerProfiles: List<ManufacturerProfile> = emptyList(),
    onToggleDriverEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onRefreshDriverDiagnostics: () -> Unit = {},
    sessions: List<TrustedSessionEntity> = emptyList(),
    onDeleteHistoryEntry: (String) -> Unit = {},
    onClearCommandHistory: () -> Unit = {}
) {
    val tabs = listOf("Automations", "Commands", "Alerts (${notifications.count { !it.isRead }})", "Security", "Drivers")
    var selectedTab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, tabs.lastIndex)) }
    var historyQuery by remember { mutableStateOf("") }
    var historyOutcome by remember { mutableStateOf(ActivityOutcomeFilter.ALL) }
    var historyDeviceFilterId by remember { mutableStateOf<String?>(null) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var selectedHistoryItem by remember { mutableStateOf<CommandHistoryEntity?>(null) }

    val filteredHistory = remember(history, historyQuery, historyDeviceFilterId, historyOutcome) {
        ActivityHistoryFilter.filter(history, historyQuery, historyDeviceFilterId, historyOutcome)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        PrimaryScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            edgePadding = 12.dp,
            modifier = Modifier.testTag("activity_tab_row")
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            text = label,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("activity_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> AutomationScreen(
                homeId = homeId,
                devices = devices,
                automations = automations,
                runs = runs,
                onRunAutomation = onRunAutomation,
                onToggleAutomation = onToggleAutomation,
                onSaveAutomation = onSaveAutomation,
                onDeleteAutomation = onDeleteAutomation,
                sessions = sessions
            )

            1 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    ResponsiveContentSlot {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = historyQuery,
                                    onValueChange = { historyQuery = it },
                                    placeholder = { Text("Search command history") },
                                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("history_search_input")
                                )
                                OutlinedButton(
                                    onClick = { showClearHistoryDialog = true },
                                    enabled = history.isNotEmpty(),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("history_clear_button")
                                ) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear command history")
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ActivityOutcomeFilter.entries.forEach { outcome ->
                                    FilterChip(
                                        selected = historyOutcome == outcome,
                                        onClick = { historyOutcome = outcome },
                                        label = { Text(outcome.label) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("history_outcome_${outcome.name}")
                                    )
                                }
                            }
                            val distinctDevices = remember(history) {
                                history.map { it.deviceId to it.deviceName }.distinctBy { it.first }
                            }
                            if (distinctDevices.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = historyDeviceFilterId == null,
                                        onClick = { historyDeviceFilterId = null },
                                        label = { Text("All Devices") },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                    distinctDevices.forEach { (id, name) ->
                                        FilterChip(
                                            selected = historyDeviceFilterId == id,
                                            onClick = { historyDeviceFilterId = id },
                                            label = { Text(name) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredHistory.isEmpty()) {
                    item {
                        ResponsiveContentSlot {
                            EmptyStatePanel(
                                icon = Icons.Filled.History,
                                title = if (history.isEmpty()) "No Commands Sent Yet" else "No Matching Commands",
                                body = if (history.isEmpty()) {
                                    "Every command validated or transmitted by the Central Remote Engine is logged here with latency and status."
                                } else {
                                    "Try clearing your search or status/device filters to view all logged commands."
                                }
                            )
                        }
                    }
                } else {
                    items(filteredHistory.take(80), key = { it.id }) { item ->
                        ResponsiveContentSlot {
                            LuxuryCard(
                                onClick = { selectedHistoryItem = item },
                                modifier = Modifier.testTag("history_item_${item.id}")
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            GoldIconTile(
                                                icon = Icons.Filled.History,
                                                size = 36.dp,
                                                iconSize = 18.dp,
                                                highlighted = item.status == "ACTION_CONFIRMED" || item.status == "ACKNOWLEDGED"
                                            )
                                            Text(
                                                text = "${item.deviceName} → ${item.action}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        CommandStatusPill(item.status)
                                        IconButton(
                                            onClick = { onDeleteHistoryEntry(item.id) },
                                            modifier = Modifier.testTag("delete_history_${item.id}")
                                        ) {
                                            Icon(
                                                Icons.Filled.DeleteOutline,
                                                contentDescription = "Delete log entry",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${item.source} • ${item.latencyMs} ms • ${formatActivityTime(item.timestamp)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    item.errorReason?.let { err ->
                                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(64.dp)) }
            }

            2 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    ResponsiveContentSlot {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onMarkNotificationsRead,
                                enabled = notifications.any { !it.isRead },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.DoneAll, null)
                                Text(" Mark Read")
                            }
                            OutlinedButton(
                                onClick = onClearNotifications,
                                enabled = notifications.isNotEmpty(),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.DeleteSweep, null)
                                Text(" Clear")
                            }
                        }
                    }
                }
                if (notifications.isEmpty()) {
                    item {
                        ResponsiveContentSlot {
                            EmptyStatePanel(
                                icon = Icons.Filled.Notifications,
                                title = "All Clear",
                                body = "Command errors, pairing alerts, and security updates appear here."
                            )
                        }
                    }
                } else {
                    items(notifications, key = { it.id }) { n ->
                        ResponsiveContentSlot {
                            LuxuryCard(highlightBorder = !n.isRead) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            GoldIconTile(
                                                icon = Icons.Filled.Notifications,
                                                size = 36.dp,
                                                iconSize = 18.dp,
                                                highlighted = !n.isRead
                                            )
                                            Text(n.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (!n.isRead) {
                                                AnimatedConnectionDot(isOnline = true, size = 8.dp)
                                            }
                                            StatusPillBadge(
                                                label = n.severity,
                                                tone = when (n.severity) {
                                                    "ERROR" -> StatusTone.ERROR
                                                    "WARNING" -> StatusTone.WARNING
                                                    else -> StatusTone.INFO
                                                }
                                            )
                                        }
                                    }
                                    Text(n.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(formatActivityTime(n.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(64.dp)) }
            }

            3 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (securityLogs.isEmpty()) {
                    item {
                        ResponsiveContentSlot {
                            EmptyStatePanel(
                                icon = Icons.Filled.Security,
                                title = "No Security Events",
                                body = "Permission checks, pairing approvals, denied commands, and session revocations are audited here."
                            )
                        }
                    }
                } else {
                    items(securityLogs.take(60), key = { it.id }) { log ->
                        ResponsiveContentSlot {
                            LuxuryCard {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(log.eventType, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                        StatusPillBadge(
                                            label = log.outcome,
                                            tone = if (log.outcome == "ALLOWED" || log.outcome == "OK") StatusTone.SUCCESS else StatusTone.WARNING,
                                            icon = if (log.outcome == "ALLOWED" || log.outcome == "OK") Icons.Filled.CheckCircle else Icons.Filled.Security
                                        )
                                    }
                                    Text(log.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        "${log.actor} • ${formatActivityTime(log.timestamp)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(64.dp)) }
            }

            4 -> Phase07DriverDiagnosticsTab(
                diagnostics = driverDiagnostics,
                protocolReports = protocolReports,
                manufacturerProfiles = manufacturerProfiles,
                onToggleDriverEnabled = onToggleDriverEnabled,
                onRefresh = onRefreshDriverDiagnostics,
                defaultSection = 1
            )
        }
    }

    if (showClearHistoryDialog) {
        Phase08ClearHistoryDialog(
            entryCount = history.size,
            onConfirmClear = {
                onClearCommandHistory()
                showClearHistoryDialog = false
            },
            onDismiss = { showClearHistoryDialog = false }
        )
    }

    selectedHistoryItem?.let { detail ->
        AlertDialog(
            onDismissRequest = { selectedHistoryItem = null },
            icon = { Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Command Details") },
            text = {
                Column(
                    modifier = Modifier.testTag("history_detail_dialog"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${detail.deviceName} → ${detail.action}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    CommandStatusPill(detail.status)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Device ID: ${detail.deviceId}", style = MaterialTheme.typography.bodySmall)
                    if (detail.parameter.isNotBlank()) {
                        Text("Parameter: ${detail.parameter}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Source: ${detail.source}", style = MaterialTheme.typography.bodySmall)
                    Text("Latency: ${detail.latencyMs} ms", style = MaterialTheme.typography.bodySmall)
                    Text("Recorded: ${formatActivityTime(detail.timestamp)}", style = MaterialTheme.typography.bodySmall)
                    detail.errorReason?.let { err ->
                        Text(
                            text = "Detail / Error: $err",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { selectedHistoryItem = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Close") }
            },
            dismissButton = {
                Button(
                    onClick = {
                        onDeleteHistoryEntry(detail.id)
                        selectedHistoryItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("history_detail_delete_button")
                ) { Text("Delete Entry") }
            }
        )
    }
}

private fun formatActivityTime(millis: Long): String = runCatching {
    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(millis))
}.getOrDefault("Recently")
