package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SignalWifi4Bar
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.model.PeerRole
import com.example.data.model.WifiDeviceStatus
import com.example.data.model.WifiDeviceType
import com.example.data.model.WifiLiveDevice
import com.example.data.model.WifiNetworkSnapshot
import com.example.data.model.WifiScanFilter
import com.example.data.model.WifiScanSort
import com.example.data.model.WifiScanState
import com.example.engine.WifiScannerLogic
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
fun WifiScannerTabContent(
    scanState: WifiScanState,
    onRefreshNetworkInfo: () -> Unit,
    onScanNow: () -> Unit,
    onStopScan: () -> Unit = {},
    onScannerLifecycleActive: (Boolean) -> Unit = {},
    onAutoRefreshChange: (Int) -> Unit,
    onSearchChange: (String) -> Unit,
    onStatusFilterChange: (WifiScanFilter) -> Unit,
    onTypeFilterChange: (WifiDeviceType?) -> Unit,
    onSortChange: (WifiScanSort) -> Unit,
    onOpenDeviceDetail: (WifiLiveDevice) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        onScannerLifecycleActive(true)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> onScannerLifecycleActive(true)
                Lifecycle.Event.ON_STOP -> onScannerLifecycleActive(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onScannerLifecycleActive(false)
        }
    }

    val nearbyWifiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshNetworkInfo()
        onScanNow()
    }
    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshNetworkInfo()
    }

    val filteredDevices = remember(
        scanState.devices,
        scanState.searchQuery,
        scanState.statusFilter,
        scanState.typeFilter,
        scanState.sortBy
    ) {
        WifiScannerLogic.filterAndSortDevices(
            devices = scanState.devices,
            query = scanState.searchQuery,
            statusFilter = scanState.statusFilter,
            typeFilter = scanState.typeFilter,
            sortBy = scanState.sortBy
        )
    }

    val onlineCount = remember(scanState.devices) { scanState.devices.count { it.status == WifiDeviceStatus.ONLINE } }
    val offlineCount = remember(scanState.devices) { scanState.devices.count { it.status == WifiDeviceStatus.OFFLINE } }
    val unknownCount = remember(scanState.devices) { scanState.devices.count { it.status == WifiDeviceStatus.UNKNOWN } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("wifi_scanner_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Connected Wi-Fi Environment Header
        item(key = "wifi_network_summary") {
            ResponsiveContentSlot {
                WifiNetworkHeaderCard(
                    snapshot = scanState.network,
                    onRefreshInfo = onRefreshNetworkInfo,
                    onRequestLocationForSsid = {
                        locationLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.ACCESS_FINE_LOCATION
                            )
                        )
                    },
                    onOpenLocationSettings = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }
        }

        // 2. Scan Controls, Progress Bar & Auto-Refresh
        item(key = "wifi_scan_controls") {
            ResponsiveContentSlot {
                WifiScanControlsCard(
                    scanState = scanState,
                    onlineCount = onlineCount,
                    offlineCount = offlineCount,
                    unknownCount = unknownCount,
                    onScanNowClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !scanState.network.hasNearbyWifiPermission
                        ) {
                            nearbyWifiLauncher.launch(arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES))
                        } else {
                            onScanNow()
                        }
                    },
                    onStopScanClick = onStopScan,
                    onAutoRefreshChange = onAutoRefreshChange
                )
            }
        }

        // 3. Search, Status Filter, Type Filter & Sorting
        item(key = "wifi_search_filter_sort") {
            ResponsiveContentSlot {
                WifiFilterSortPanel(
                    scanState = scanState,
                    totalCount = scanState.devices.size,
                    onlineCount = onlineCount,
                    offlineCount = offlineCount,
                    unknownCount = unknownCount,
                    onSearchChange = onSearchChange,
                    onStatusFilterChange = onStatusFilterChange,
                    onTypeFilterChange = onTypeFilterChange,
                    onSortChange = onSortChange
                )
            }
        }

        // 4. Discovered Device Cards or Honest Empty State
        if (filteredDevices.isEmpty()) {
            item(key = "wifi_empty_state") {
                ResponsiveContentSlot {
                    if (!scanState.network.isConnectedToWifi) {
                        EmptyStatePanel(
                            icon = Icons.Filled.WifiOff,
                            title = "Wi-Fi Disconnected",
                            body = "Connect to an authorized Wi-Fi network to view gateway metadata, signal strength, and active LAN hosts. External cellular networks are never scanned.",
                            actionLabel = "Recheck Wi-Fi",
                            onAction = onRefreshNetworkInfo
                        )
                    } else if (scanState.devices.isEmpty()) {
                        EmptyStatePanel(
                            icon = Icons.Filled.Radar,
                            title = "No Live Hosts Scanned Yet",
                            body = "Tap Scan Now to probe your connected Wi-Fi subnet (${scanState.network.subnetCidr ?: "LAN"}) using mDNS, UPnP SSDP, and safe local reachability checks.",
                            actionLabel = stringResource(R.string.wifi_scan_now),
                            onAction = onScanNow
                        )
                    } else {
                        EmptyStatePanel(
                            icon = Icons.Filled.Search,
                            title = "No Matching Devices",
                            body = "No detected devices match your current search or filter criteria.",
                            actionLabel = "Clear Filters",
                            onAction = {
                                onSearchChange("")
                                onStatusFilterChange(WifiScanFilter.ALL)
                                onTypeFilterChange(null)
                            }
                        )
                    }
                }
            }
        } else {
            items(filteredDevices, key = { it.id }) { host ->
                ResponsiveContentSlot {
                    WifiLiveDeviceCard(
                        device = host,
                        onClick = { onOpenDeviceDetail(host) }
                    )
                }
            }
        }

        // 5. Honest Permission & OS Detection Limitations Panel
        item(key = "wifi_limitations_footer") {
            ResponsiveContentSlot {
                WifiLimitationsCard(snapshot = scanState.network)
            }
        }
    }
}

@Composable
private fun WifiNetworkHeaderCard(
    snapshot: WifiNetworkSnapshot,
    onRefreshInfo: () -> Unit,
    onRequestLocationForSsid: () -> Unit,
    onOpenLocationSettings: () -> Unit
) {
    val sc = MaterialTheme.statusColors
    LuxuryCard(
        highlightBorder = snapshot.isConnectedToWifi,
        modifier = Modifier.testTag("wifi_network_card")
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (snapshot.isConnectedToWifi) sc.successBg else sc.warningBg
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (snapshot.isConnectedToWifi) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                            contentDescription = null,
                            tint = if (snapshot.isConnectedToWifi) sc.successFg else sc.warningFg
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.wifi_scanner_title),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (snapshot.isConnectedToWifi) {
                                snapshot.ssid ?: "SSID Hidden (Permission / Location Required)"
                            } else {
                                "Wi-Fi Disconnected"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (snapshot.ssid != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onRefreshInfo,
                    modifier = Modifier.testTag("wifi_refresh_info_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh Wi-Fi network info")
                }
            }

            if (snapshot.isConnectedToWifi) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPillBadge(
                        label = "Wi-Fi Active",
                        tone = StatusTone.SUCCESS,
                        icon = Icons.Filled.CheckCircle
                    )
                    StatusPillBadge(
                        label = "Signal: ${snapshot.signalLabel}",
                        tone = if ((snapshot.signalBars ?: 0) >= 2) StatusTone.GOLD else StatusTone.WARNING,
                        icon = Icons.Filled.SignalWifi4Bar
                    )
                    snapshot.frequencyMhz?.let { freq ->
                        val band = if (freq >= 5000) "5 GHz" else "2.4 GHz"
                        StatusPillBadge(label = "$band (${freq} MHz)", tone = StatusTone.INFO)
                    }
                }

                // Signal bars + Gateway / IP / Subnet grid
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        WifiMetadataRow("Gateway IP", snapshot.gatewayIp ?: "Unavailable")
                        WifiMetadataRow("Local IP / CIDR", snapshot.subnetCidr ?: snapshot.localIp ?: "Unavailable")
                        WifiMetadataRow(
                            "Signal Strength",
                            snapshot.signalBars?.let { bars ->
                                "${snapshot.signalLabel} ($bars/4 bars)"
                            } ?: "Unavailable"
                        )
                        snapshot.linkSpeedMbps?.let { spd ->
                            WifiMetadataRow("Link Speed", "$spd Mbps")
                        }
                        WifiMetadataRow("Security", snapshot.securityTypeLabel)
                    }
                }

                val panelContext = LocalContext.current
                OutlinedButton(
                    onClick = {
                        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            Intent(Settings.Panel.ACTION_WIFI)
                        } else {
                            Intent(Settings.ACTION_WIFI_SETTINGS)
                        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { panelContext.startActivity(intent) }
                            .onFailure {
                                runCatching {
                                    panelContext.startActivity(
                                        Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("wifi_open_system_panel_button")
                ) {
                    Icon(Icons.Filled.Wifi, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Manage / Switch Wi-Fi Network", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                if (snapshot.ssid == null && !snapshot.hasLocationPermission) {
                    OutlinedButton(
                        onClick = onRequestLocationForSsid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("wifi_grant_ssid_location_button")
                    ) {
                        Icon(Icons.Filled.LocationOn, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Allow Location Permission to Reveal SSID", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else if (snapshot.ssid == null && !snapshot.isLocationEnabled) {
                    OutlinedButton(
                        onClick = onOpenLocationSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("wifi_enable_location_settings_button")
                    ) {
                        Icon(Icons.Filled.LocationOn, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Enable Device Location to Reveal SSID", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else if (snapshot.ssid == null) {
                    Text(
                        text = snapshot.ssidStatusNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = snapshot.ssidStatusNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WifiMetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = AllInOneMonoStyle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WifiScanControlsCard(
    scanState: WifiScanState,
    onlineCount: Int,
    offlineCount: Int,
    unknownCount: Int,
    onScanNowClick: () -> Unit,
    onStopScanClick: () -> Unit,
    onAutoRefreshChange: (Int) -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = scanState.scanProgress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "wifiScanProgress"
    )
    val intervals = listOf(0 to "Off", 30 to "30s", 60 to "60s")

    LuxuryCard(modifier = Modifier.testTag("wifi_controls_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onScanNowClick,
                    enabled = !scanState.isScanning,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("wifi_scan_now_button")
                ) {
                    Icon(Icons.Filled.Radar, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (scanState.isScanning) "Scanning…" else stringResource(R.string.wifi_scan_now),
                        maxLines = 1
                    )
                }
                if (scanState.isScanning) {
                    OutlinedButton(
                        onClick = onStopScanClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("wifi_stop_scan_button")
                    ) {
                        Icon(Icons.Filled.StopCircle, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop", maxLines = 1)
                    }
                } else {
                    StatusPillBadge(
                        label = "$onlineCount On • $offlineCount Off" + if (unknownCount > 0) " • $unknownCount ?" else "",
                        tone = if (onlineCount > 0) StatusTone.SUCCESS else StatusTone.INFO
                    )
                }
            }

            // Auto-Refresh selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Filled.Autorenew,
                    contentDescription = null,
                    tint = if (scanState.autoRefreshIntervalSeconds > 0) {
                        MaterialTheme.colorScheme.primary
                    } else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.wifi_auto_refresh) + ":",
                    style = MaterialTheme.typography.labelLarge
                )
                intervals.forEach { (sec, label) ->
                    FilterChip(
                        selected = scanState.autoRefreshIntervalSeconds == sec,
                        onClick = { onAutoRefreshChange(sec) },
                        label = { Text(label, maxLines = 1) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("wifi_autorefresh_$sec")
                    )
                }
            }

            // Progress & Last Scan Timestamp
            AnimatedVisibility(
                visible = scanState.isScanning,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .testTag("wifi_scan_progress_bar")
                    )
                    Text(
                        text = "${(animatedProgress * 100).toInt()}% • ${scanState.scanStageMessage}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (!scanState.isScanning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = scanState.scanStageMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = scanState.lastScanCompletedMs?.let {
                            "Last: ${formatScanTime(it)}"
                        } ?: "Never scanned",
                        style = AllInOneMonoStyle,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("wifi_last_scan_time")
                    )
                }
            }
        }
    }
}

@Composable
private fun WifiFilterSortPanel(
    scanState: WifiScanState,
    totalCount: Int,
    onlineCount: Int,
    offlineCount: Int,
    unknownCount: Int,
    onSearchChange: (String) -> Unit,
    onStatusFilterChange: (WifiScanFilter) -> Unit,
    onTypeFilterChange: (WifiDeviceType?) -> Unit,
    onSortChange: (WifiScanSort) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = scanState.searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search name, IP, MAC, manufacturer, service") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (scanState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("wifi_search_input")
        )

        // Status filter row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WifiScanFilter.entries.forEach { filter ->
                val count = when (filter) {
                    WifiScanFilter.ALL -> totalCount
                    WifiScanFilter.ONLINE -> onlineCount
                    WifiScanFilter.OFFLINE -> offlineCount
                    WifiScanFilter.UNKNOWN -> unknownCount
                }
                FilterChip(
                    selected = scanState.statusFilter == filter,
                    onClick = { onStatusFilterChange(filter) },
                    label = { Text("${filter.label} ($count)", maxLines = 1) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("wifi_filter_${filter.name.lowercase()}")
                )
            }
        }

        // Device Type filter row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = scanState.typeFilter == null,
                onClick = { onTypeFilterChange(null) },
                label = { Text("All Types", maxLines = 1) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("wifi_type_all")
            )
            WifiDeviceType.entries.forEach { type ->
                FilterChip(
                    selected = scanState.typeFilter == type,
                    onClick = {
                        onTypeFilterChange(if (scanState.typeFilter == type) null else type)
                    },
                    label = { Text(type.label, maxLines = 1) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("wifi_type_${type.name.lowercase()}")
                )
            }
        }

        // Sort row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Sort:",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            WifiScanSort.entries.forEach { sort ->
                FilterChip(
                    selected = scanState.sortBy == sort,
                    onClick = { onSortChange(sort) },
                    label = { Text(sort.label, maxLines = 1) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("wifi_sort_${sort.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
private fun WifiLiveDeviceCard(
    device: WifiLiveDevice,
    onClick: () -> Unit
) {
    val sc = MaterialTheme.statusColors
    val (statusTone, iconTint, iconBg) = when (device.status) {
        WifiDeviceStatus.ONLINE -> Triple(StatusTone.SUCCESS, sc.successFg, sc.successBg)
        WifiDeviceStatus.OFFLINE -> Triple(StatusTone.ERROR, sc.errorFg, sc.errorBg)
        WifiDeviceStatus.UNKNOWN -> Triple(StatusTone.WARNING, sc.warningFg, sc.warningBg)
    }

    LuxuryCard(
        highlightBorder = device.ecosystemRole != null && device.status == WifiDeviceStatus.ONLINE,
        onClick = onClick,
        modifier = Modifier.testTag("wifi_device_card_${device.id}")
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconForDeviceType(device.deviceType),
                        contentDescription = device.deviceType.label,
                        tint = iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = device.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${device.deviceType.label} • ${device.manufacturer}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open device details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPillBadge(
                    label = device.status.label,
                    tone = statusTone
                )
                device.ecosystemRole?.takeIf { it != PeerRole.APPLIANCE }?.let { role ->
                    StatusPillBadge(
                        label = role.label,
                        tone = StatusTone.GOLD,
                        icon = Icons.Filled.Shield
                    )
                }
                device.latencyMs?.let { ms ->
                    StatusPillBadge(label = "${ms}ms", tone = StatusTone.INFO)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                WifiMetadataRow("Local IP", device.ipAddress)
                WifiMetadataRow("MAC Address", device.macAddress ?: device.macStatusNote)
                WifiMetadataRow("Last Seen", formatScanTime(device.lastSeenMs))
            }
        }
    }
}

@Composable
private fun WifiLimitationsCard(snapshot: WifiNetworkSnapshot) {
    var expanded by remember { mutableStateOf(false) }
    val sc = MaterialTheme.statusColors
    LuxuryCard(modifier = Modifier.testTag("wifi_limitations_card")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    Icon(Icons.Filled.Info, contentDescription = null, tint = sc.infoFg, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Android Permission & Detection Scope",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("wifi_limitations_toggle")
                ) {
                    Icon(
                        if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse details" else "Expand details"
                    )
                }
            }
            Text(
                text = "Only active hosts on your connected authorized Wi-Fi subnet are probed. Restricted OS fields (such as peer MACs on Android 11+ or hidden SSIDs) are reported honestly.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    snapshot.limitations.forEach { limit ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Filled.WarningAmber, null, tint = sc.warningFg, modifier = Modifier.size(14.dp).padding(top = 2.dp))
                            Text(limit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

internal fun iconForDeviceType(type: WifiDeviceType): ImageVector = when (type) {
    WifiDeviceType.ROUTER_GATEWAY -> Icons.Filled.Router
    WifiDeviceType.WINDOWS_RECEIVER -> Icons.Filled.Computer
    WifiDeviceType.WEB_DASHBOARD -> Icons.Filled.Language
    WifiDeviceType.ANDROID_COMPANION -> Icons.Filled.PhoneAndroid
    WifiDeviceType.SMART_TV_MEDIA -> Icons.Filled.Tv
    WifiDeviceType.PRINTER -> Icons.Filled.Print
    WifiDeviceType.SMART_APPLIANCE -> Icons.Filled.DevicesOther
    WifiDeviceType.NETWORK_HOST -> Icons.Filled.Dns
}

internal fun formatScanTime(timestampMs: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestampMs))
