package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppNotificationEntity
import com.example.data.local.AppSettings
import com.example.data.local.AutomationEntity
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.HomeEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.HardwareCapabilities
import com.example.ui.components.BundledAssetImage
import com.example.ui.components.CommandStatusPill
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LuxuryCard
import com.example.ui.components.MetricPill
import com.example.ui.components.SectionHeader
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusSteel
import com.example.update.UpdateUiState

@Composable
fun HomeDashboardScreen(
    settings: AppSettings,
    hardware: HardwareCapabilities,
    homes: List<HomeEntity>,
    devices: List<DeviceEntity>,
    sessions: List<TrustedSessionEntity>,
    automations: List<AutomationEntity>,
    history: List<CommandHistoryEntity>,
    notifications: List<AppNotificationEntity>,
    updateState: UpdateUiState = UpdateUiState.Idle,
    installedVersion: String = "1.0",
    onSelectHome: (String) -> Unit,
    onOpenRemote: (DeviceEntity) -> Unit,
    onQuickPower: (DeviceEntity) -> Unit,
    onRunAutomation: (AutomationEntity) -> Unit,
    onNavigateDevices: () -> Unit,
    onNavigateAi: () -> Unit,
    onNavigateAutomation: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenUpdates: () -> Unit = {},
    onOpenEcosystemHub: () -> Unit = {}
) {
    val activeSessions = sessions.count { it.isActive }
    val onlineCount = devices.count { it.isOnline }
    val favorites = devices.filter { it.isFavorite }
    val unreadNotifs = notifications.count { !it.isRead }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(modifier = Modifier.widthIn(max = 900.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Hero Banner with bundled generated art
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .clip(RoundedCornerShape(22.dp))
                    ) {
                        BundledAssetImage(
                            drawableRes = R.drawable.img_hero_banner_1798333210274,
                            contentDescription = "All In One Remote banner",
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color(0xE80A0B0D),
                                            Color(0x990A0B0D),
                                            Color(0x220A0B0D)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = Color(0xCC1E1A0E),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = if (settings.offlineMode || !hardware.isOnline) "LOCAL OFFLINE MODE" else "ECOSYSTEM READY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onOpenNotifications,
                                    modifier = Modifier.testTag("home_notifications_button")
                                ) {
                                    Box {
                                        Icon(
                                            Icons.Filled.Notifications,
                                            contentDescription = "Notifications",
                                            tint = Color(0xFFF3EFE6),
                                            modifier = Modifier.size(22.dp)
                                        )
                                        if (unreadNotifs > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .align(Alignment.TopEnd)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                    }
                                }
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color(0xFFF3EFE6)
                                )
                                Text(
                                    text = stringResource(R.string.hero_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFD4AF37)
                                )
                            }
                        }
                    }

                    // Multi-home filter chips
                    if (homes.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            homes.forEach { home ->
                                FilterChip(
                                    selected = home.id == settings.activeHomeId,
                                    onClick = { onSelectHome(home.id) },
                                    label = { Text(home.name) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    // KPI strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricPill("Devices", devices.size.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        MetricPill("Online", onlineCount.toString(), if (onlineCount > 0) StatusEmerald else StatusAmber, Modifier.weight(1f))
                        MetricPill("Sessions", activeSessions.toString(), StatusSteel, Modifier.weight(1f))
                    }

                    // Non-intrusive update banner when a newer verified version is available
                    when (updateState) {
                        is UpdateUiState.UpdateAvailable -> {
                            LuxuryCard(
                                highlightBorder = true,
                                onClick = onOpenUpdates,
                                modifier = Modifier.testTag("home_update_banner")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Update available: v${updateState.release.versionName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            "Installed v$installedVersion • Tap to review release notes",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        is UpdateUiState.VerifiedReadyToInstall -> {
                            LuxuryCard(
                                highlightBorder = true,
                                onClick = onOpenUpdates,
                                modifier = Modifier.testTag("home_update_ready_banner")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = StatusEmerald)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Update v${updateState.release.versionName} verified & ready",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = StatusEmerald
                                        )
                                        Text(
                                            "Tap to open Update Center and approve install",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }

                    // Offline / IR Honest Notice
                    if (settings.offlineMode || !hardware.isOnline || !hardware.hasIrEmitter) {
                        LuxuryCard {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    if (!hardware.isOnline || settings.offlineMode) Icons.Filled.WifiOff else Icons.Filled.SettingsRemote,
                                    contentDescription = null,
                                    tint = StatusAmber
                                )
                                Text(
                                    text = buildString {
                                        if (settings.offlineMode || !hardware.isOnline) {
                                            append("Offline Engine active for local commands. ")
                                        }
                                        if (!hardware.hasIrEmitter) {
                                            append("No built-in IR blaster detected on this device; external bridge required for IR.")
                                        }
                                    }.trim(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Shortcut Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onNavigateDevices,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("home_discover_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Filled.Radar, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.discover_devices), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onNavigateAi,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("home_ai_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.ai_assistant), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    // Unified Ecosystem Quick Entry (PC Receiver + Companion Mode + Web Dashboard)
                    LuxuryCard(
                        onClick = onOpenEcosystemHub,
                        modifier = Modifier.testTag("home_ecosystem_hub_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Computer, null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text(
                                        stringResource(R.string.ecosystem_hub),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "PC Receiver • Phone Companion Mode • Web Dashboard",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                "Open",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Favorites & Quick Controls
        item {
            SectionHeader(
                title = stringResource(R.string.favorites),
                subtitle = "Verified capabilities only — unpaired devices require approval",
                actionLabel = "All Devices",
                onAction = onNavigateDevices
            )
        }

        if (favorites.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.Devices,
                    title = "No Favorite Devices",
                    body = "Star any device in My Devices for quick one-tap access here.",
                    actionLabel = "Open Devices",
                    onAction = onNavigateDevices
                )
            }
        } else {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    favorites.forEach { device ->
                        LuxuryCard(
                            modifier = Modifier.width(236.dp),
                            highlightBorder = device.isPaired,
                            onClick = { onOpenRemote(device) }
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            when {
                                                device.protocol == "WINDOWS_RECEIVER" -> Icons.Filled.Computer
                                                device.category == "SECURITY" -> Icons.Filled.Lock
                                                device.category == "ENTERTAINMENT" -> Icons.Filled.Tv
                                                else -> Icons.Filled.SettingsRemote
                                            },
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onQuickPower(device) },
                                        modifier = Modifier.testTag("quick_power_${device.id}")
                                    ) {
                                        Icon(
                                            Icons.Filled.PowerSettingsNew,
                                            contentDescription = "Send power command to ${device.name}",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Text(
                                    text = device.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${device.brand} • ${device.connectionState}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                CompatibilityBadge(device.compatStatus)
                            }
                        }
                    }
                }
            }
        }

        // Automation Overview
        item {
            SectionHeader(
                title = stringResource(R.string.nav_automation),
                subtitle = "${automations.count { it.isEnabled }} enabled scene(s)",
                actionLabel = "Builder",
                onAction = onNavigateAutomation
            )
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                automations.take(5).forEach { scene ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (scene.isEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .width(196.dp)
                            .clickable { onRunAutomation(scene) }
                            .testTag("home_scene_${scene.id}")
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Bolt, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Icon(Icons.Filled.PlayArrow, "Run ${scene.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                            Text(scene.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                scene.triggerDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Recent Command Activity
        item {
            SectionHeader(
                title = stringResource(R.string.recent_activity),
                subtitle = "Verified lifecycle statuses (Submitted → Sent → Ack → Confirmed / Failed)"
            )
        }
        if (history.isEmpty()) {
            item {
                LuxuryCard {
                    Text(
                        text = "No commands sent yet. Open Remote or run a scene to see real execution statuses logged here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(history.take(5), key = { it.id }) { item ->
                LuxuryCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${item.deviceName} • ${item.action}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                item.errorReason ?: "Source: ${item.source} • ${item.latencyMs}ms",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        CommandStatusPill(item.status)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
