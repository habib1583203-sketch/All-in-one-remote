package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.SmartButton
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.CustomRemoteLayoutEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.CommandExecutionResult
import com.example.data.model.CompatibilityStatus
import com.example.data.model.DeviceLiveStatus
import com.example.data.model.HardwareCapabilities
import com.example.data.model.WifiScanState
import com.example.engine.DeviceStatusResolver
import com.example.engine.UniversalConnectionEngine
import com.example.experience.DashboardSnapshot
import com.example.remote.ActiveRemoteSession
import com.example.remote.CommandMappings
import com.example.remote.IrHardwareStatus
import com.example.remote.IrProfileManager
import com.example.remote.ProtocolAdapterDescriptor
import com.example.remote.ProtocolAdapterRegistry
import com.example.remote.RemoteArchetype
import com.example.remote.SmartHomeSubtype
import com.example.ui.components.AnimatedConnectionDot
import com.example.ui.components.CommandStatusPill
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.LuxuryGoldHeroCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import java.text.DateFormat
import java.util.Date

@Composable
fun UniversalRemoteScreen(
    devices: List<DeviceEntity>,
    selectedDeviceId: String?,
    customLayouts: List<CustomRemoteLayoutEntity>,
    hardware: HardwareCapabilities,
    hapticsEnabled: Boolean,
    lastResult: CommandExecutionResult?,
    sessions: List<TrustedSessionEntity> = emptyList(),
    wifiScanState: WifiScanState = WifiScanState(),
    irStatus: IrHardwareStatus = IrProfileManager.inspect(hardware),
    protocolAdapters: List<ProtocolAdapterDescriptor> = ProtocolAdapterRegistry.inspectAll(hardware),
    activeRemoteSessions: Map<String, ActiveRemoteSession> = emptyMap(),
    onSelectDevice: (String) -> Unit,
    onSendCommand: (DeviceEntity, String, String) -> Unit,
    onSaveCustomLayout: (String, List<String>) -> Unit,
    onToggleFavorite: (DeviceEntity) -> Unit = {},
    onDisconnectDevice: (DeviceEntity) -> Unit = {},
    onDisconnectAll: () -> Unit = {},
    onOpenDevices: () -> Unit,
    onOpenWifiScanner: () -> Unit = onOpenDevices,
    dashboardSnapshot: DashboardSnapshot? = null,
    recentCommands: List<CommandHistoryEntity> = emptyList(),
    onOpenDrivers: () -> Unit = onOpenDevices,
    inFlightCommandKeys: Set<String> = emptySet(),
    isDiagnosingSelected: Boolean = false,
    onReconnectDevice: (DeviceEntity) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val connectionEngine = remember(hardware) { UniversalConnectionEngine(hardware) }
    val device = devices.firstOrNull { it.id == selectedDeviceId } ?: devices.firstOrNull()
    var showCustomLayoutEditor by remember { mutableStateOf(false) }
    var pcInputText by remember { mutableStateOf("") }

    fun fire(d: DeviceEntity, action: String, param: String = "") {
        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSendCommand(d, action, param)
    }

    if (device == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            ResponsiveContentSlot(maxWidthDp = 640) {
                EmptyStatePanel(
                    icon = Icons.Filled.SettingsRemote,
                    title = stringResource(R.string.remote_empty_title),
                    body = stringResource(R.string.remote_empty_body),
                    actionLabel = stringResource(R.string.remote_scan_discover),
                    onAction = onOpenWifiScanner
                )
            }
        }
        return
    }

    val supportedActions = remember(device, customLayouts) {
        val base = CommandMappings.verifiedCommandsFor(device)
        val custom = customLayouts.firstOrNull { it.deviceId == device.id }
            ?.buttonOrderCsv?.split(",")?.map { it.trim().uppercase() }?.filter { it in base }
        if (!custom.isNullOrEmpty()) custom else base
    }
    val archetype = remember(device) { CommandMappings.classifyArchetype(device) }
    val smartSubtype = remember(device, archetype) {
        if (archetype == RemoteArchetype.SMART_HOME) CommandMappings.smartHomeSubtype(device) else null
    }
    val primaryProtocol = remember(device) { ProtocolAdapterRegistry.resolvePrimaryProtocol(device) }
    val activeSession = sessions.firstOrNull { it.isActive && it.deviceId == device.id }
    val liveStatus = remember(device, hardware, activeSession) {
        DeviceStatusResolver.resolve(device, hardware, activeSession)
    }
    val provider = remember(device.protocol, connectionEngine) {
        connectionEngine.providerFor(device.protocol)
    }
    val isUnsupported = device.compatStatus == CompatibilityStatus.NOT_SUPPORTED.name
    val onlineWifiCount = remember(wifiScanState.devices) {
        wifiScanState.devices.count { it.status.name == "ONLINE" }
    }
    val readyAdapterCount = remember(protocolAdapters) {
        protocolAdapters.count { it.isAvailable }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("universal_remote_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Compact Header with Wi-Fi + Scan actions
        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.remote_engine_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val netSubtitle = when {
                            wifiScanState.network.isConnectedToWifi ->
                                "${wifiScanState.network.ssid ?: "Wi-Fi Active"} • $onlineWifiCount host(s) • $readyAdapterCount/${protocolAdapters.size} adapters ready"
                            hardware.hasWifi -> "Wi-Fi active • $readyAdapterCount/${protocolAdapters.size} adapters ready"
                            else -> "Offline local mode • $readyAdapterCount/${protocolAdapters.size} adapters ready"
                        }
                        Text(
                            text = netSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    Intent(Settings.Panel.ACTION_WIFI)
                                } else {
                                    Intent(Settings.ACTION_WIFI_SETTINGS)
                                }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { context.startActivity(intent) }
                            },
                            modifier = Modifier.testTag("remote_wifi_panel_button")
                        ) {
                            Icon(
                                if (hardware.hasWifi) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                                contentDescription = "Manage Wi-Fi network",
                                tint = if (hardware.hasWifi) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            onClick = onOpenWifiScanner,
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("remote_live_scan_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.Radar, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Scan",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }

        // Phase 08: Personalized Dashboard Summary & Quick Favorite/Recent Switcher
        if (dashboardSnapshot != null) {
            item {
                ResponsiveContentSlot(maxWidthDp = 760) {
                    Phase08DashboardSummaryCard(
                        snapshot = dashboardSnapshot,
                        onOpenDevices = onOpenDevices,
                        onOpenDrivers = onOpenDrivers
                    )
                }
            }
            val favorites = devices.filter { it.isFavorite }
            if (favorites.isNotEmpty() || dashboardSnapshot.recentlyUsedDevices.isNotEmpty()) {
                item {
                    ResponsiveContentSlot(maxWidthDp = 760) {
                        Phase08QuickRemotesStrip(
                            favorites = favorites,
                            recentDevices = dashboardSnapshot.recentlyUsedDevices,
                            selectedDeviceId = device.id,
                            onSelectDevice = onSelectDevice
                        )
                    }
                }
            }
        }

        if (recentCommands.isNotEmpty()) {
            item {
                ResponsiveContentSlot(maxWidthDp = 760) {
                    Phase08RecentCommandsRow(entries = recentCommands)
                }
            }
        }

        // 2. Categorized Horizontal Device Switcher (with favorites prioritized)
        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                val orderedDevices = remember(devices) {
                    devices.sortedByDescending { it.isFavorite }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("remote_device_switcher"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    orderedDevices.forEach { d ->
                        val type = CommandMappings.classifyArchetype(d)
                        val selected = d.id == device.id
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectDevice(d.id) },
                            leadingIcon = {
                                Icon(
                                    imageVector = iconForArchetype(type),
                                    contentDescription = type.displayName,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = if (d.isFavorite) "★ ${d.name}" else d.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("remote_chip_${d.id}")
                        )
                    }
                }
            }
        }

        // 3. Simultaneous Authorized Sessions Strip (shown only when active)
        if (activeRemoteSessions.isNotEmpty()) {
            item {
                ResponsiveContentSlot(maxWidthDp = 760) {
                    LuxuryCard(modifier = Modifier.testTag("remote_multi_session_strip")) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "${activeRemoteSessions.size} Active Authorized Session(s)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = activeRemoteSessions.values.joinToString(" • ") { it.deviceName },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = onDisconnectAll,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.disconnect_all))
                            }
                        }
                    }
                }
            }
        }

        // 4. Selected Device Status Card (honest labels, favorite, last connected, immediate disconnect)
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
                                GoldIconTile(
                                    icon = iconForArchetype(archetype),
                                    contentDescription = archetype.displayName,
                                    highlighted = liveStatus == DeviceLiveStatus.CONTROL_READY || liveStatus == DeviceLiveStatus.CONNECTED
                                )
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = device.name,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        AnimatedConnectionDot(
                                            isOnline = liveStatus == DeviceLiveStatus.CONTROL_READY || liveStatus == DeviceLiveStatus.CONNECTED
                                        )
                                    }
                                    Text(
                                        text = "${archetype.displayName} • ${primaryProtocol.displayName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onToggleFavorite(device) },
                                    modifier = Modifier.testTag("remote_favorite_button")
                                ) {
                                    Icon(
                                        if (device.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        contentDescription = if (device.isFavorite) "Remove favorite" else "Mark favorite",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { showCustomLayoutEditor = true },
                                    modifier = Modifier.testTag("remote_customize_button")
                                ) {
                                    Icon(Icons.Filled.DashboardCustomize, "Customize layout", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPillBadge(
                                label = liveStatus.label,
                                tone = toneForLiveStatus(liveStatus),
                                icon = iconForLiveStatus(liveStatus)
                            )
                            StatusPillBadge(
                                label = "${supportedActions.size} Verified Control(s)",
                                tone = StatusTone.INFO
                            )
                            StatusPillBadge(
                                label = primaryProtocol.displayName,
                                tone = StatusTone.GOLD,
                                modifier = Modifier.testTag("remote_protocol_badge")
                            )
                            if (device.isSensitive) {
                                StatusPillBadge(
                                    label = "2-Step Protected",
                                    tone = StatusTone.ERROR,
                                    icon = Icons.Filled.Lock
                                )
                            }
                        }

                        if (device.lastSeenAt > 0L) {
                            val formatted = remember(device.lastSeenAt) {
                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                    .format(Date(device.lastSeenAt))
                            }
                            Text(
                                text = "Last connected: $formatted",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val requirementText = provider.describeRequirement(device, hardware)
                        Text(
                            text = requirementText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if ((device.protocol == "INFRARED" && !irStatus.hasIrEmitter) || isUnsupported) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onReconnectDevice(device) },
                                enabled = !isDiagnosingSelected,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("remote_reconnect_device_button")
                            ) {
                                if (isDiagnosingSelected) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Testing…", maxLines = 1)
                                } else {
                                    Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Check / Reconnect", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (device.isPaired || activeSession != null) {
                                OutlinedButton(
                                    onClick = { onDisconnectDevice(device) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("remote_disconnect_device_button")
                                ) {
                                    Icon(Icons.Filled.LinkOff, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.remote_disconnect_device), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        if (inFlightCommandKeys.any { it.startsWith("${device.id}:") }) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("remote_command_progress")
                            )
                        }
                }
            }
        }

        // 5. Honest IR Blaster Status Banner (shown for IR devices or when IR emitter is missing)
        if (device.protocol == "INFRARED" || device.protocol == "EXTERNAL_IR") {
            item {
                ResponsiveContentSlot(maxWidthDp = 760) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (irStatus.hasIrEmitter) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (irStatus.hasIrEmitter) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("remote_ir_status_banner")
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = irStatus.statusLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = irStatus.guidance,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 6. Last Command Execution Feedback Banner
        if (lastResult != null) {
            item {
                ResponsiveContentSlot(maxWidthDp = 760) {
                    LuxuryCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("${lastResult.action} → ${lastResult.deviceName}", style = MaterialTheme.typography.titleSmall)
                                Text(lastResult.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.width(8.dp))
                            CommandStatusPill(lastResult.status.name)
                        }
                    }
                }
            }
        }

        // 7. Dedicated Archetype Control Surface (TV, AC, Fan, PC, Smart Home)
        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                AnimatedContent(
                    targetState = Triple(device.id, archetype, supportedActions),
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "adaptive_remote_panel"
                ) { (_, type, actions) ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if ("POWER" in actions || "INPUT" in actions) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if ("POWER" in actions) {
                                    val powerBusy = "${device.id}:POWER" in inFlightCommandKeys
                                    Button(
                                        onClick = { fire(device, "POWER", "TOGGLE") },
                                        enabled = !isUnsupported && !powerBusy,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 56.dp)
                                            .testTag("remote_power_button")
                                    ) {
                                        Icon(Icons.Filled.PowerSettingsNew, null)
                                        Spacer(Modifier.width(8.dp))
                                        Text(if (powerBusy) "Sending…" else "Power")
                                    }
                                }
                                if ("INPUT" in actions) {
                                    val inputBusy = "${device.id}:INPUT" in inFlightCommandKeys
                                    OutlinedButton(
                                        onClick = { fire(device, "INPUT") },
                                        enabled = !isUnsupported && !inputBusy,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 56.dp)
                                            .testTag("remote_input_button")
                                    ) {
                                        Text(if (inputBusy) "Sending…" else "Input / Source")
                                    }
                                }
                            }
                        }

                        when (type) {
                            RemoteArchetype.TV -> TvRemotePanel(
                                brandHint = CommandMappings.tvBrandHint(device),
                                actions = actions,
                                enabled = !isUnsupported,
                                onFire = { act, param -> fire(device, act, param) }
                            )
                            RemoteArchetype.AC -> AcRemotePanel(
                                actions = actions,
                                enabled = !isUnsupported,
                                onFire = { act, param -> fire(device, act, param) }
                            )
                            RemoteArchetype.FAN -> FanRemotePanel(
                                actions = actions,
                                enabled = !isUnsupported,
                                onFire = { act, param -> fire(device, act, param) }
                            )
                            RemoteArchetype.PC -> PcRemotePanel(
                                actions = actions,
                                enabled = !isUnsupported,
                                isAuthorizedSession = activeSession != null,
                                pcInputText = pcInputText,
                                onInputChange = { pcInputText = it },
                                onFire = { act, param -> fire(device, act, param) }
                            )
                            RemoteArchetype.SMART_HOME -> SmartHomeRemotePanel(
                                subtype = smartSubtype ?: SmartHomeSubtype.IOT,
                                actions = actions,
                                enabled = !isUnsupported,
                                onFire = { act, param -> fire(device, act, param) }
                            )
                            RemoteArchetype.UNKNOWN -> {
                                if (listOf("UP", "DOWN", "LEFT", "RIGHT", "OK").all { it in actions }) {
                                    TvRemotePanel(
                                        brandHint = "Verified Navigation Controls",
                                        actions = actions,
                                        enabled = !isUnsupported,
                                        onFire = { act, param -> fire(device, act, param) }
                                    )
                                }
                            }
                        }

                        // Volume & Channel Rockers (only when supported and not already inside Speaker panel)
                        if (smartSubtype != SmartHomeSubtype.SPEAKER && ("VOL_UP" in actions || "CH_UP" in actions)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if ("VOL_UP" in actions) {
                                    LuxuryCard(Modifier.weight(1f)) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text("VOLUME", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                                                IconButton(onClick = { fire(device, "VOL_DOWN") }, enabled = !isUnsupported) {
                                                    Icon(Icons.AutoMirrored.Filled.VolumeDown, "Volume Down")
                                                }
                                                if ("MUTE" in actions) {
                                                    IconButton(onClick = { fire(device, "MUTE") }, enabled = !isUnsupported) {
                                                        Icon(Icons.AutoMirrored.Filled.VolumeMute, "Mute")
                                                    }
                                                }
                                                IconButton(onClick = { fire(device, "VOL_UP") }, enabled = !isUnsupported) {
                                                    Icon(Icons.AutoMirrored.Filled.VolumeUp, "Volume Up")
                                                }
                                            }
                                        }
                                    }
                                }
                                if ("CH_UP" in actions) {
                                    LuxuryCard(Modifier.weight(1f)) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text("CHANNEL", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                                                IconButton(onClick = { fire(device, "CH_DOWN") }, enabled = !isUnsupported) {
                                                    Icon(Icons.Filled.Remove, "Channel Down")
                                                }
                                                IconButton(onClick = { fire(device, "CH_UP") }, enabled = !isUnsupported) {
                                                    Icon(Icons.Filled.Add, "Channel Up")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 8. Verified Capability Action Grid (zero fabricated controls)
        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.remote_all_verified_controls),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    supportedActions.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { action ->
                                val cmdBusy = "${device.id}:$action" in inFlightCommandKeys
                                OutlinedButton(
                                    onClick = { fire(device, action) },
                                    enabled = !isUnsupported && !cmdBusy,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("cmd_btn_$action")
                                ) {
                                    Text(
                                        text = CommandMappings.displayLabel(action),
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(76.dp)) }
    }

    if (showCustomLayoutEditor) {
        var orderInput by remember(device) { mutableStateOf(supportedActions.joinToString(", ")) }
        AlertDialog(
            onDismissRequest = { showCustomLayoutEditor = false },
            title = { Text("Custom Remote Layout") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Reorder only supported commands for ${device.name} (comma-separated):",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = orderInput,
                        onValueChange = { orderInput = it },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = orderInput.split(",").map { it.trim().uppercase() }.filter { it.isNotEmpty() }
                        onSaveCustomLayout(device.id, cleaned)
                        showCustomLayoutEditor = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Save Layout") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomLayoutEditor = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun iconForArchetype(type: RemoteArchetype): ImageVector = when (type) {
    RemoteArchetype.TV -> Icons.Filled.Tv
    RemoteArchetype.AC -> Icons.Filled.AcUnit
    RemoteArchetype.FAN -> Icons.Filled.Air
    RemoteArchetype.PC -> Icons.Filled.Computer
    RemoteArchetype.SMART_HOME -> Icons.Filled.SmartButton
    RemoteArchetype.UNKNOWN -> Icons.Filled.DevicesOther
}

private fun toneForLiveStatus(status: DeviceLiveStatus): StatusTone = when (status) {
    DeviceLiveStatus.CONTROL_READY, DeviceLiveStatus.CONNECTED -> StatusTone.SUCCESS
    DeviceLiveStatus.AVAILABLE, DeviceLiveStatus.COMPATIBLE -> StatusTone.GOLD
    DeviceLiveStatus.DISCOVERED -> StatusTone.INFO
    DeviceLiveStatus.PERMISSION_REQUIRED -> StatusTone.WARNING
    DeviceLiveStatus.OFFLINE -> StatusTone.ERROR
    DeviceLiveStatus.UNKNOWN -> StatusTone.INFO
}

private fun iconForLiveStatus(status: DeviceLiveStatus): ImageVector = when (status) {
    DeviceLiveStatus.CONTROL_READY, DeviceLiveStatus.CONNECTED -> Icons.Filled.CheckCircle
    DeviceLiveStatus.PERMISSION_REQUIRED -> Icons.Filled.WarningAmber
    DeviceLiveStatus.OFFLINE -> Icons.Filled.WifiOff
    else -> Icons.Filled.Wifi
}
