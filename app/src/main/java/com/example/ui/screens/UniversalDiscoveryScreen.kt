package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeviceUnknown
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.discovery.BluetoothDiscoveryManager
import com.example.discovery.DiscoveryConnectionState
import com.example.discovery.DiscoveryLifecycleState
import com.example.discovery.DiscoveryPairingState
import com.example.discovery.DiscoverySectionFilter
import com.example.discovery.DiscoverySnapshotState
import com.example.discovery.UnifiedDiscoveredDevice
import com.example.discovery.UniversalDeviceCategory
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LuxuryCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.AllInOneMonoStyle
import com.example.ui.theme.statusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun UniversalDiscoveryTabContent(
    state: DiscoverySnapshotState,
    onRefreshEnvironment: () -> Unit,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onSelectSection: (DiscoverySectionFilter) -> Unit,
    onOpenDetails: (String?) -> Unit,
    onForgetPaired: (UnifiedDiscoveredDevice) -> Unit,
    onNotifyUser: (String) -> Unit,
) {
    // Stop active discovery cleanly when leaving the screen
    DisposableEffect(Unit) {
        onDispose {
            if (state.isDiscovering) onStopDiscovery()
        }
    }

    val detailDevice = remember(state.selectedDetailDeviceId, state.devices) {
        state.selectedDetailDeviceId?.let { id -> state.devices.firstOrNull { it.id == id } }
    }

    if (detailDevice != null) {
        UniversalDeviceDetailScreen(
            device = detailDevice,
            onBack = { onOpenDetails(null) },
            onForgetPaired = onForgetPaired,
        )
        return
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val denied = results.values.count { !it }
        onRefreshEnvironment()
        if (denied == 0) {
            onNotifyUser("Discovery permissions granted. Tap Start Discovery to scan.")
        } else {
            onNotifyUser("Some permissions were denied. Limited discovery remains available without bypassing OS rules.")
        }
    }

    val visibleDevices = remember(state.devices, state.selectedSection) {
        state.filteredDevices()
    }

    val needsBtOrWifiPerms = !state.permissions.hasBluetoothScanPermission ||
        !state.permissions.hasBluetoothConnectPermission ||
        !state.permissions.hasNearbyWifiPermission ||
        state.permissions.needsLegacyLocationForBtScan

    val sc = MaterialTheme.statusColors

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("universal_discovery_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Adapter & Network Status + Controls
        item {
            ResponsiveContentSlot {
                LuxuryCard(highlightBorder = state.isDiscovering) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Universal Device Discovery",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = state.statusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("discovery_status_message")
                                )
                            }
                            StatusPillBadge(
                                label = state.lifecycle.displayName,
                                tone = when (state.lifecycle) {
                                    DiscoveryLifecycleState.DISCOVERING -> StatusTone.GOLD
                                    DiscoveryLifecycleState.COMPLETED -> StatusTone.SUCCESS
                                    DiscoveryLifecycleState.ERROR -> StatusTone.ERROR
                                    else -> StatusTone.INFO
                                }
                            )
                        }

                        // Compact Wi-Fi & Bluetooth status pills
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPillBadge(
                                label = if (state.wifiAvailable) {
                                    "Wi-Fi: ${state.wifiSsid ?: state.wifiSubnetCidr ?: "Connected"}"
                                } else {
                                    "Wi-Fi: Offline"
                                },
                                tone = if (state.wifiAvailable) StatusTone.SUCCESS else StatusTone.WARNING,
                                icon = if (state.wifiAvailable) Icons.Filled.Wifi else Icons.Filled.WifiOff
                            )
                            StatusPillBadge(
                                label = when {
                                    !state.bluetoothHardwarePresent -> "Bluetooth: Unavailable"
                                    !state.bluetoothEnabled -> "Bluetooth: Off"
                                    else -> "Bluetooth: Ready"
                                },
                                tone = when {
                                    !state.bluetoothHardwarePresent -> StatusTone.ERROR
                                    !state.bluetoothEnabled -> StatusTone.WARNING
                                    else -> StatusTone.SUCCESS
                                },
                                icon = if (state.bluetoothEnabled) Icons.Filled.Bluetooth else Icons.Filled.BluetoothDisabled
                            )
                            if (state.lastScanCompletedMs != null) {
                                StatusPillBadge(
                                    label = "Last: ${formatDiscoveryTime(state.lastScanCompletedMs)}",
                                    tone = StatusTone.INFO
                                )
                            }
                        }

                        if (!state.wifiGatewayIp.isNullOrBlank() || state.wifiSignalLabel != "Not available") {
                            Text(
                                text = "Gateway: ${state.wifiGatewayIp ?: "Not available"} • Signal: ${state.wifiSignalLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(visible = state.isDiscovering) {
                            LinearProgressIndicator(
                                progress = { state.progress.coerceIn(0.05f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(999.dp))
                                    .testTag("discovery_progress_bar"),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        }

                        // Action Controls: Start / Stop / Refresh
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (state.isDiscovering) {
                                Button(
                                    onClick = onStopDiscovery,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = sc.errorBg,
                                        contentColor = sc.errorFg
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("discovery_stop_button")
                                ) {
                                    Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Stop Discovery", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                Button(
                                    onClick = onStartDiscovery,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("discovery_start_button")
                                ) {
                                    Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Start Discovery", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            OutlinedButton(
                                onClick = onRefreshEnvironment,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("discovery_refresh_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Refresh Discovery", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Refresh")
                            }
                        }
                    }
                }
            }
        }

        // 2. Permission Rationale Card (only shown when OS permissions are missing)
        if (needsBtOrWifiPerms) {
            item {
                ResponsiveContentSlot {
                    LuxuryCard {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Permissions Required for Full Discovery", style = MaterialTheme.typography.titleSmall)
                            }
                            Text(
                                text = "Nearby Wi-Fi and Bluetooth permissions let the app detect devices on your local network and list paired Bluetooth accessories. Discovery stays strictly on this device and is never used for tracking or uploaded to Firebase.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = {
                                    val perms = BluetoothDiscoveryManager.requiredRuntimePermissionsForDiscovery()
                                    permissionLauncher.launch(perms.toTypedArray())
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("discovery_request_permissions_button")
                            ) {
                                Text("Grant Discovery Permissions")
                            }
                        }
                    }
                }
            }
        }

        // 3. Error Banner (honest, never hidden)
        if (!state.errorMessage.isNullOrBlank()) {
            item {
                ResponsiveContentSlot {
                    Surface(
                        color = sc.errorBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("discovery_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = sc.errorFg)
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = sc.errorFg
                            )
                        }
                    }
                }
            }
        }

        // 4. Required 6 Section Filter Chips
        item {
            ResponsiveContentSlot {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DiscoverySectionFilter.entries.forEach { section ->
                        FilterChip(
                            selected = state.selectedSection == section,
                            onClick = { onSelectSection(section) },
                            label = { Text(section.label, maxLines = 1) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("discovery_section_${section.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // 5. Device List / Empty State
        if (visibleDevices.isEmpty()) {
            item {
                ResponsiveContentSlot {
                    EmptyStatePanel(
                        icon = Icons.Filled.DevicesOther,
                        title = if (state.isDiscovering) "Scanning local network…" else "No devices in ${state.selectedSection.label}",
                        body = if (state.isDiscovering) {
                            "Searching authorized Wi-Fi, mDNS, SSDP, private LAN, and Bluetooth devices."
                        } else {
                            "Only real discovered or OS-paired devices appear here. No fake devices are generated. Tap Start Discovery or choose another section."
                        },
                        actionLabel = if (!state.isDiscovering) "Start Discovery" else null,
                        onAction = if (!state.isDiscovering) onStartDiscovery else null,
                        modifier = Modifier.testTag("discovery_empty_state")
                    )
                }
            }
        } else {
            items(visibleDevices, key = { it.id }) { device ->
                ResponsiveContentSlot {
                    DiscoveryDeviceCard(
                        device = device,
                        onClick = { onOpenDetails(device.id) }
                    )
                }
            }
        }

        // 6. Privacy & Limitations Footer
        if (state.limitations.isNotEmpty()) {
            item {
                ResponsiveContentSlot {
                    LuxuryCard {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Privacy & OS Limitations",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            state.limitations.take(5).forEach { line ->
                                Text(
                                    text = "• $line",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveryDeviceCard(
    device: UnifiedDiscoveredDevice,
    onClick: () -> Unit,
) {
    val sc = MaterialTheme.statusColors
    val connTone = when (device.connectionState) {
        DiscoveryConnectionState.CONNECTED -> StatusTone.SUCCESS
        DiscoveryConnectionState.AVAILABLE -> StatusTone.GOLD
        DiscoveryConnectionState.OFFLINE, DiscoveryConnectionState.UNAVAILABLE -> StatusTone.ERROR
        DiscoveryConnectionState.DISCONNECTED, DiscoveryConnectionState.UNKNOWN -> StatusTone.WARNING
    }

    LuxuryCard(
        highlightBorder = device.isPaired || device.connectionState == DiscoveryConnectionState.CONNECTED,
        onClick = onClick,
        modifier = Modifier.testTag("discovered_card_${device.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconForCategory(device.category),
                    contentDescription = device.category.displayName,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = device.displayNameOrUnknown,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${device.category.displayName} • ${device.manufacturerDisplay}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${device.ipAddress ?: device.bluetoothAddress ?: "Address not available"} • ${device.discoverySourceDisplay}",
                    style = AllInOneMonoStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPillBadge(label = device.connectionState.displayName, tone = connTone)
                    StatusPillBadge(
                        label = device.pairingState.displayName,
                        tone = if (device.isPaired) StatusTone.SUCCESS else StatusTone.INFO
                    )
                    if (device.lastSeenMs > 0L) {
                        Text(
                            text = formatDiscoveryTime(device.lastSeenMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = sc.infoFg,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UniversalDeviceDetailScreen(
    device: UnifiedDiscoveredDevice,
    onBack: () -> Unit,
    onForgetPaired: (UnifiedDiscoveredDevice) -> Unit,
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("universal_device_detail_screen")
    ) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("universal_detail_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Discovery")
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = device.displayNameOrUnknown,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = device.category.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    StatusPillBadge(
                        label = device.connectionState.displayName,
                        tone = if (device.connectionState == DiscoveryConnectionState.CONNECTED) StatusTone.SUCCESS else StatusTone.GOLD
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("universal_detail_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ResponsiveContentSlot {
                    LuxuryCard(highlightBorder = true) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DetailRow("Device Name", device.displayNameOrUnknown)
                            DetailRow("Manufacturer", device.manufacturerDisplay)
                            DetailRow("Model", device.modelDisplay)
                            DetailRow("IP Address", device.ipDisplay, mono = true)
                            DetailRow("MAC / BT Address", device.macDisplay, mono = true)
                            DetailRow("Connection Type", device.connectionType.displayName)
                            DetailRow("Discovery Source", device.discoverySourceDisplay)
                            DetailRow("Pairing State", device.pairingState.displayName)
                            DetailRow("Connection State", device.connectionState.displayName)
                            DetailRow("Last Seen", if (device.lastSeenMs > 0L) formatDiscoveryDateTime(device.lastSeenMs) else "Not available")
                            DetailRow("Available Protocols", device.protocolsDisplay)
                            DetailRow("Verified Capabilities", device.capabilitiesDisplay)
                            if (device.signalDbm != null) {
                                DetailRow("Signal Strength", "${device.signalDbm} dBm")
                            }
                        }
                    }
                }
            }

            if (device.notes.isNotEmpty()) {
                item {
                    ResponsiveContentSlot {
                        LuxuryCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("Honest Detection Notes", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                device.notes.forEach { note ->
                                    Text("• $note", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            if (device.canForgetPaired || device.pairingState == DiscoveryPairingState.PAIRED) {
                item {
                    ResponsiveContentSlot {
                        OutlinedButton(
                            onClick = { onForgetPaired(device) },
                            enabled = device.canForgetPaired,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("forget_paired_device_button")
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (device.canForgetPaired) "Forget Paired Device"
                                else "Unpair in System Settings"
                            )
                        }
                        if (!device.canForgetPaired) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Android permits unpairing this connection type only from system settings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, mono: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (mono) AllInOneMonoStyle else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }
}

private fun iconForCategory(category: UniversalDeviceCategory): ImageVector = when (category) {
    UniversalDeviceCategory.SMART_TV -> Icons.Filled.Tv
    UniversalDeviceCategory.COMPUTER -> Icons.Filled.Computer
    UniversalDeviceCategory.MOBILE -> Icons.Filled.Smartphone
    UniversalDeviceCategory.SMART_SPEAKER -> Icons.Filled.Speaker
    UniversalDeviceCategory.PRINTER -> Icons.Filled.Print
    UniversalDeviceCategory.ROUTER -> Icons.Filled.Router
    UniversalDeviceCategory.IOT -> Icons.Filled.DevicesOther
    UniversalDeviceCategory.UNKNOWN -> Icons.Filled.DeviceUnknown
}

private fun formatDiscoveryTime(epochMs: Long): String {
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMs))
}

private fun formatDiscoveryDateTime(epochMs: Long): String {
    return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(epochMs))
}
