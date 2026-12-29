package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Wifi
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.data.local.RoomEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.HardwareCapabilities
import com.example.remote.CommandMappings
import com.example.remote.RemoteArchetype
import com.example.ui.components.AnimatedConnectionDot
import com.example.ui.components.BundledAssetImage
import com.example.ui.components.CommandStatusPill
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.LuxuryGoldHeroCard
import com.example.ui.components.MetricPill
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.statusColors
import com.example.update.UpdateUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Screen 03 — Flagship Smart Home Dashboard.
 * Profile greeting header, Gold Hero Summary card, TV/AC/Fan/PC Quick Device cards,
 * Favorites carousel, Recently Used strip, Rooms Overview, Quick Automations, Ecosystem Hub & Activity.
 */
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
    aiUseOffline: Boolean = false,
    companionActive: Boolean = false,
    onSelectHome: (String) -> Unit,
    onOpenRemote: (DeviceEntity) -> Unit,
    onQuickPower: (DeviceEntity) -> Unit,
    onRunAutomation: (AutomationEntity) -> Unit,
    onNavigateDevices: () -> Unit,
    onNavigateAi: () -> Unit,
    onNavigateAutomation: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenUpdates: () -> Unit = {},
    onOpenEcosystemHub: () -> Unit = {},
    onOpenWifiScanner: () -> Unit = {},
    userName: String = "Control Owner",
    rooms: List<RoomEntity> = emptyList(),
    onOpenSettings: () -> Unit = {},
    onOpenRooms: () -> Unit = {}
) {
    val activeSessions = sessions.filter { it.isActive }
    val onlineCount = devices.count { it.isOnline }
    val pairedCount = devices.count { it.isPaired }
    val favorites = devices.filter { it.isFavorite }
    val unreadNotifs = notifications.count { !it.isRead }
    val sc = MaterialTheme.statusColors

    val aiCloudReady = settings.aiEnabled && !aiUseOffline && !settings.offlineMode && hardware.isOnline
    val aiStatusLabel = when {
        !settings.aiEnabled -> "AI: Off (Local Engine)"
        aiCloudReady -> "AI: Gemini Cloud Ready"
        else -> "AI: Local Offline Engine"
    }
    val aiStatusTone = when {
        !settings.aiEnabled -> StatusTone.WARNING
        aiCloudReady -> StatusTone.SUCCESS
        else -> StatusTone.INFO
    }

    val greetingText = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Good Morning"
            in 12..16 -> "Good Afternoon"
            in 17..21 -> "Good Evening"
            else -> "Smart Night Control"
        }
    }

    val tvQuick = remember(devices) { devices.firstOrNull { CommandMappings.classifyArchetype(it) == RemoteArchetype.TV } }
    val acQuick = remember(devices) { devices.firstOrNull { CommandMappings.classifyArchetype(it) == RemoteArchetype.AC } }
    val fanQuick = remember(devices) { devices.firstOrNull { CommandMappings.classifyArchetype(it) == RemoteArchetype.FAN } }
    val pcQuick = remember(devices) { devices.firstOrNull { CommandMappings.classifyArchetype(it) == RemoteArchetype.PC } }
    val recentlyUsed = remember(devices, history) {
        val ids = history.map { it.deviceId }.distinct()
        ids.mapNotNull { id -> devices.firstOrNull { it.id == id } }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("home_dashboard_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Luxury Greeting + Avatar + Quick Notification / Settings Header & Hero Banner
        item {
            ResponsiveContentSlot {
                LuxuryCard(highlightBorder = true) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            GoldIconTile(
                                icon = Icons.Filled.Person,
                                contentDescription = userName,
                                highlighted = true,
                                size = 44.dp
                            )
                            Column {
                                Text(
                                    text = greetingText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = userName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onOpenNotifications,
                                modifier = Modifier.testTag("home_notifications_button")
                            ) {
                                Box {
                                    Icon(
                                        Icons.Filled.Notifications,
                                        contentDescription = "Notifications",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (unreadNotifs > 0) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .align(Alignment.TopEnd)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("home_settings_button")
                            ) {
                                Icon(
                                    Icons.Filled.Settings,
                                    contentDescription = "Settings",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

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
                                        Color(0xEB080808),
                                        Color(0xA8080808),
                                        Color(0x2E080808)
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
                                color = Color(0xD91E1A0E),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, Color(0x66D9AD50))
                            ) {
                                Text(
                                    text = if (settings.offlineMode || !hardware.isOnline) "LOCAL OFFLINE MODE" else "ECOSYSTEM READY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFF5D98B),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            StatusPillBadge(
                                label = "$onlineCount/${devices.size} Online",
                                tone = if (onlineCount > 0) StatusTone.SUCCESS else StatusTone.WARNING
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFFFFF)
                            )
                            Text(
                                text = stringResource(R.string.hero_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFF5D98B)
                            )
                        }
                    }
                }

                // Multi-home selector chips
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

                // Live System & AI Availability Status Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPillBadge(
                        label = if (hardware.isOnline && !settings.offlineMode) "Network: Online" else "Network: Offline",
                        tone = if (hardware.isOnline && !settings.offlineMode) StatusTone.SUCCESS else StatusTone.WARNING,
                        icon = if (hardware.isOnline && !settings.offlineMode) Icons.Filled.Wifi else Icons.Filled.WifiOff
                    )
                    StatusPillBadge(
                        label = aiStatusLabel,
                        tone = aiStatusTone,
                        icon = Icons.Filled.AutoAwesome
                    )
                    StatusPillBadge(
                        label = if (companionActive) "Companion: Active" else "Companion: Standby",
                        tone = if (companionActive) StatusTone.SUCCESS else StatusTone.INFO,
                        icon = Icons.Filled.Link
                    )
                }

                // Gold Hero Metrics Summary Card
                LuxuryGoldHeroCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricPill("Devices", "$pairedCount/${devices.size} paired", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        MetricPill("Online", onlineCount.toString(), if (onlineCount > 0) sc.successFg else sc.warningFg, Modifier.weight(1f))
                        MetricPill("Sessions", activeSessions.size.toString(), sc.infoFg, Modifier.weight(1f))
                    }
                }

                // Quick Device Cards Row (TV, AC, Fan, PC)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Quick Device Control (TV • AC • Fan • PC)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickArchetypeCard(
                            title = "TV",
                            icon = Icons.Filled.Tv,
                            device = tvQuick,
                            onOpenRemote = onOpenRemote,
                            onQuickPower = onQuickPower,
                            onAddFallback = onNavigateDevices,
                            modifier = Modifier.weight(1f)
                        )
                        QuickArchetypeCard(
                            title = "AC",
                            icon = Icons.Filled.AcUnit,
                            device = acQuick,
                            onOpenRemote = onOpenRemote,
                            onQuickPower = onQuickPower,
                            onAddFallback = onNavigateDevices,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickArchetypeCard(
                            title = "Fan",
                            icon = Icons.Filled.Air,
                            device = fanQuick,
                            onOpenRemote = onOpenRemote,
                            onQuickPower = onQuickPower,
                            onAddFallback = onNavigateDevices,
                            modifier = Modifier.weight(1f)
                        )
                        QuickArchetypeCard(
                            title = "PC",
                            icon = Icons.Filled.Computer,
                            device = pcQuick,
                            onOpenRemote = onOpenRemote,
                            onQuickPower = onQuickPower,
                            onAddFallback = onNavigateDevices,
                            modifier = Modifier.weight(1f)
                        )
                    }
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
                                Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = sc.successFg)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Update v${updateState.release.versionName} verified & ready",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = sc.successFg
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
                                tint = sc.warningFg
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

                // Rooms Overview Card
                LuxuryCard(
                    onClick = onOpenRooms,
                    modifier = Modifier.testTag("home_rooms_overview_card")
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
                            GoldIconTile(icon = Icons.Filled.MeetingRoom, size = 40.dp, iconSize = 20.dp)
                            Column {
                                Text(stringResource(R.string.rooms_favorites_title), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${rooms.size} room(s) • ${favorites.size} favorite(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        StatusPillBadge(label = "Manage", tone = StatusTone.GOLD)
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
                            GoldIconTile(icon = Icons.Filled.Computer, size = 40.dp, iconSize = 20.dp)
                            Column {
                                Text(
                                    stringResource(R.string.ecosystem_hub),
                                    style = MaterialTheme.typography.titleSmall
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
                        Spacer(Modifier.width(8.dp))
                        StatusPillBadge(label = "Open", tone = StatusTone.GOLD)
                    }
                }

                OutlinedButton(
                    onClick = onOpenWifiScanner,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("home_wifi_scanner_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Wifi, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.wifi_scanner_title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Favorites & Quick Controls
        item {
            ResponsiveContentSlot {
                SectionHeader(
                    title = stringResource(R.string.favorites),
                    subtitle = "Verified capabilities only — unpaired devices require approval",
                    actionLabel = "All Devices",
                    onAction = onNavigateDevices
                )

                if (favorites.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.Filled.Devices,
                        title = "No Favorite Devices",
                        body = "Star any device in My Devices for quick one-tap access here.",
                        actionLabel = "Open Devices",
                        onAction = onNavigateDevices
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        favorites.forEach { device ->
                            val devSession = activeSessions.firstOrNull { it.deviceId == device.id }
                            LuxuryCard(
                                modifier = Modifier.width(260.dp),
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
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            GoldIconTile(
                                                icon = when {
                                                    device.protocol == "WINDOWS_RECEIVER" -> Icons.Filled.Computer
                                                    device.category == "SECURITY" -> Icons.Filled.Lock
                                                    device.category == "ENTERTAINMENT" -> Icons.Filled.Tv
                                                    else -> Icons.Filled.SettingsRemote
                                                },
                                                size = 38.dp,
                                                iconSize = 19.dp
                                            )
                                            AnimatedConnectionDot(isOnline = device.isOnline)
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
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        StatusPillBadge(
                                            label = if (device.isPaired) {
                                                val scopeCount = devSession?.scopesCsv?.split(",")?.count { it.isNotBlank() } ?: 0
                                                if (scopeCount > 0) "Paired ($scopeCount scopes)" else "Paired"
                                            } else {
                                                "Pair Required"
                                            },
                                            tone = if (device.isPaired) StatusTone.SUCCESS else StatusTone.WARNING,
                                            icon = if (device.isPaired) Icons.Filled.Link else Icons.Filled.LinkOff
                                        )
                                        CompatibilityBadge(device.compatStatus)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recently Used Devices Strip
        if (recentlyUsed.isNotEmpty()) {
            item {
                ResponsiveContentSlot {
                    SectionHeader(title = "Recently Used", subtitle = "Jump back into active remotes")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        recentlyUsed.take(5).forEach { recent ->
                            FilterChip(
                                selected = false,
                                onClick = { onOpenRemote(recent) },
                                leadingIcon = { AnimatedConnectionDot(isOnline = recent.isOnline) },
                                label = { Text(recent.name) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }
        }

        // Automation Overview
        item {
            ResponsiveContentSlot {
                SectionHeader(
                    title = stringResource(R.string.nav_automation),
                    subtitle = "${automations.count { it.isEnabled }} active • ${automations.count { !it.isEnabled }} paused",
                    actionLabel = "Builder",
                    onAction = onNavigateAutomation
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    automations.take(6).forEach { scene ->
                        val stepCount = scene.actionsSpec.split("|").count { it.isNotBlank() }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (scene.isEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .width(226.dp)
                                .clickable { onRunAutomation(scene) }
                                .testTag("home_scene_${scene.id}")
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPillBadge(
                                        label = if (scene.isEnabled) "Active" else "Paused",
                                        tone = if (scene.isEnabled) StatusTone.SUCCESS else StatusTone.WARNING,
                                        icon = if (scene.isEnabled) Icons.Filled.CheckCircle else Icons.Filled.PauseCircle
                                    )
                                    Icon(
                                        Icons.Filled.PlayArrow,
                                        contentDescription = "Run ${scene.name}",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(scene.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${scene.triggerDetail} • $stepCount step(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                scene.lastRunStatus?.let { last ->
                                    StatusPillBadge(
                                        label = "Last: $last",
                                        tone = when (last) {
                                            "COMPLETED" -> StatusTone.SUCCESS
                                            "PARTIAL_FAILURE" -> StatusTone.WARNING
                                            else -> StatusTone.ERROR
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Command Activity
        item {
            ResponsiveContentSlot {
                SectionHeader(
                    title = stringResource(R.string.recent_activity),
                    subtitle = "Verified lifecycle statuses (Submitted → Sent → Ack → Confirmed / Failed)"
                )
                if (history.isEmpty()) {
                    LuxuryCard {
                        Text(
                            text = "No commands sent yet. Open Remote or run a scene to see real execution statuses logged here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }
        if (history.isNotEmpty()) {
            items(history.take(6), key = { it.id }) { item ->
                ResponsiveContentSlot {
                    LuxuryCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("${item.deviceName} • ${item.action}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    item.errorReason ?: "${item.source} • ${item.latencyMs}ms • ${formatActivityTime(item.timestamp)}",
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
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun QuickArchetypeCard(
    title: String,
    icon: ImageVector,
    device: DeviceEntity?,
    onOpenRemote: (DeviceEntity) -> Unit,
    onQuickPower: (DeviceEntity) -> Unit,
    onAddFallback: () -> Unit,
    modifier: Modifier = Modifier
) {
    LuxuryCard(
        highlightBorder = device?.isOnline == true,
        onClick = { if (device != null) onOpenRemote(device) else onAddFallback() },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GoldIconTile(icon = icon, size = 38.dp, iconSize = 19.dp)
                if (device != null) {
                    IconButton(onClick = { onQuickPower(device) }) {
                        Icon(
                            imageVector = Icons.Filled.PowerSettingsNew,
                            contentDescription = "Quick power for ${device.name}",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    AnimatedConnectionDot(isOnline = false)
                }
            }
            Text(
                text = device?.name ?: "$title Control",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = device?.let { if (it.isOnline) "Online • Tap Remote" else it.connectionState } ?: "Tap to add $title",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatActivityTime(millis: Long): String = runCatching {
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(millis))
}.getOrDefault("")
