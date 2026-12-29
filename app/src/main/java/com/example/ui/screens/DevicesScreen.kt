package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GroupWork
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PowerOff
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.companion.CompanionScope
import com.example.data.local.DeviceEntity
import com.example.data.local.DeviceGroupEntity
import com.example.data.local.DeviceProfileEntity
import com.example.data.local.RoomEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.DiscoveredDevice
import com.example.data.model.PairingChallenge
import com.example.data.model.PermissionScope
import com.example.data.model.WifiDeviceType
import com.example.data.model.WifiLiveDevice
import com.example.data.model.WifiScanFilter
import com.example.data.model.WifiScanSort
import com.example.data.model.WifiScanState
import com.example.discovery.DiscoverySectionFilter
import com.example.discovery.DiscoverySnapshotState
import com.example.discovery.UnifiedDiscoveredDevice
import com.example.intelligence.DriverDiagnosticReport
import com.example.intelligence.ManufacturerProfile
import com.example.intelligence.ProtocolCapabilityReport
import com.example.ui.components.AnimatedConnectionDot
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.AllInOneMonoStyle
import com.example.ui.viewmodel.CompanionUiState

@Composable
fun DevicesScreen(
    devices: List<DeviceEntity>,
    rooms: List<RoomEntity>,
    profiles: List<DeviceProfileEntity>,
    groups: List<DeviceGroupEntity>,
    discovered: List<DiscoveredDevice>,
    discoveryStatus: String,
    isScanning: Boolean,
    activeChallenge: PairingChallenge?,
    initialTab: Int = 0,
    companionState: CompanionUiState = CompanionUiState(),
    savedWebDashboardUrl: String = "",
    ecosystemPingStatus: String? = null,
    cloudEmail: String? = null,
    sessions: List<TrustedSessionEntity> = emptyList(),
    onOpenRemote: (DeviceEntity) -> Unit,
    onToggleFavorite: (DeviceEntity) -> Unit,
    onDeleteDevice: (DeviceEntity) -> Unit,
    onAddFromProfile: (DeviceProfileEntity, String, String?, String) -> Unit,
    onCreateGroup: (String, String, List<String>) -> Unit,
    onDeleteGroup: (String) -> Unit,
    onScanWifi: () -> Unit,
    onScanSsdp: () -> Unit,
    onScanBluetooth: () -> Unit,
    onScanBle: () -> Unit,
    onAddDiscovered: (DiscoveredDevice) -> Unit,
    onRequestPairing: (DeviceEntity) -> Unit,
    onApprovePairing: (DeviceEntity, Set<PermissionScope>, Boolean, Long) -> Unit,
    onDismissPairing: () -> Unit,
    onRevokeSession: (TrustedSessionEntity) -> Unit = {},
    onRotateCompanionPin: () -> Unit = {},
    onToggleCompanionScope: (CompanionScope) -> Unit = {},
    onApproveCompanionSession: () -> Unit = {},
    onConnectCompanionWss: (String) -> Unit = {},
    onMediaProjectionGranted: () -> Unit = {},
    onMediaProjectionDenied: () -> Unit = {},
    onCompanionSafFilePicked: (String?) -> Unit = {},
    onStopCompanionSession: () -> Unit = {},
    onSaveWebUrl: (String) -> Unit = {},
    onTestEndpoint: (String, String) -> Unit = { _, _ -> },
    onNotifyUser: (String) -> Unit = {},
    wifiScanState: WifiScanState = WifiScanState(),
    onRefreshWifiInfo: () -> Unit = {},
    onScanWifiNetworkNow: () -> Unit = {},
    onStopScanWifiNow: () -> Unit = {},
    onSetWifiScannerLifecycleActive: (Boolean) -> Unit = {},
    onSetWifiAutoRefresh: (Int) -> Unit = {},
    onWifiSearchChange: (String) -> Unit = {},
    onWifiStatusFilterChange: (WifiScanFilter) -> Unit = {},
    onWifiTypeFilterChange: (WifiDeviceType?) -> Unit = {},
    onWifiSortChange: (WifiScanSort) -> Unit = {},
    onSelectWifiDetailDevice: (String?) -> Unit = {},
    onImportWifiDevice: (WifiLiveDevice) -> Unit = {},
    onImportAndPairWifiDevice: (WifiLiveDevice) -> Unit = {},
    onPrefillWebDashboardFromWifi: (WifiLiveDevice) -> Unit = {},
    discoveryState: DiscoverySnapshotState = DiscoverySnapshotState(),
    onRefreshUniversalDiscovery: () -> Unit = {},
    onStartUniversalDiscovery: () -> Unit = {},
    onStopUniversalDiscovery: () -> Unit = {},
    onSelectDiscoverySection: (DiscoverySectionFilter) -> Unit = {},
    onSelectDiscoveryDetailDevice: (String?) -> Unit = {},
    onForgetPairedDevice: (UnifiedDiscoveredDevice) -> Unit = {},
    onOpenScreenShare: () -> Unit = {},
    driverDiagnostics: List<DriverDiagnosticReport> = emptyList(),
    protocolReports: List<ProtocolCapabilityReport> = emptyList(),
    manufacturerProfiles: List<ManufacturerProfile> = emptyList(),
    onToggleDriverEnabled: (String, Boolean) -> Unit = { _, _ -> },
    onRefreshDriverDiagnostics: () -> Unit = {},
    onAddRoom: (String) -> Unit = {},
    onRenameRoom: (String, String) -> Unit = { _, _ -> },
    onDeleteEmptyRoom: (String) -> Unit = {},
    onRenameDevice: (String, String) -> Unit = { _, _ -> },
    onAssignDeviceRoom: (String, String?) -> Unit = { _, _ -> },
    diagnosingDeviceIds: Set<String> = emptySet(),
    deviceDiagnosticReports: Map<String, String> = emptyMap(),
    onDiagnoseReconnect: (DeviceEntity) -> Unit = {},
    onOpenDeviceDetails: ((DeviceEntity) -> Unit)? = null,
    onOpenPairingScreen: ((DeviceEntity) -> Unit)? = null
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var pairingTarget by remember { mutableStateOf<DeviceEntity?>(null) }
    var addProfileTarget by remember { mutableStateOf<DeviceProfileEntity?>(null) }
    var showCreateGroup by remember { mutableStateOf(false) }

    val detailHost = remember(wifiScanState.selectedDetailDeviceId, wifiScanState.devices) {
        wifiScanState.selectedDetailDeviceId?.let { targetId ->
            wifiScanState.devices.firstOrNull { it.id == targetId }
        }
    }

    val tabs = listOf(
        "My Devices",
        stringResource(R.string.discovery_tab_title),
        stringResource(R.string.wifi_scanner_title),
        "Discover & Pair",
        "Catalog",
        "Groups",
        stringResource(R.string.ecosystem_hub),
        "Drivers"
    )

    if (detailHost != null) {
        WifiDeviceDetailScreen(
            device = detailHost,
            networkSnapshot = wifiScanState.network,
            ecosystemPingStatus = ecosystemPingStatus,
            onBack = { onSelectWifiDetailDevice(null) },
            onPingHost = onTestEndpoint,
            onAddUnpairedDevice = onImportWifiDevice,
            onImportAndPair = { host ->
                pairingTarget = devices.firstOrNull { it.address.startsWith(host.ipAddress) }
                    ?: DeviceEntity(
                        id = "dev_${host.id.replace(Regex("[^a-zA-Z0-9_]"), "_").take(28)}",
                        homeId = "home_main",
                        roomId = null,
                        profileId = "discovered_wifi_mdns",
                        name = host.displayName,
                        brand = host.ecosystemRole?.label ?: host.deviceType.label,
                        model = host.manufacturer,
                        category = "OTHER",
                        protocol = host.ecosystemRole?.name ?: "WIFI_MDNS",
                        address = host.suggestedEndpoint,
                        compatStatus = "UNVERIFIED",
                        testingStatus = "PENDING_HARDWARE",
                        supportedCommandsCsv = "POWER,VOL_UP,VOL_DOWN,MUTE,PLAY_PAUSE,STATUS_READ,DISCONNECT",
                        isSensitive = true
                    )
                onImportAndPairWifiDevice(host)
            },
            onPrefillWebDashboard = onPrefillWebDashboardFromWifi,
            onOpenEcosystemHub = {
                onSelectWifiDetailDevice(null)
                selectedTab = 6
            }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTab.coerceIn(0, tabs.lastIndex),
                edgePadding = 12.dp,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("devices_tab_$idx")
                    )
                }
            }

            when (selectedTab) {
                0 -> MyDevicesTab(
                    devices = devices,
                    rooms = rooms,
                    sessions = sessions,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    onOpenRemote = onOpenRemote,
                    onToggleFavorite = onToggleFavorite,
                    onDelete = onDeleteDevice,
                    onRevokeSession = onRevokeSession,
                    onPairClick = {
                        if (onOpenPairingScreen != null) {
                            onOpenPairingScreen(it)
                        } else {
                            pairingTarget = it
                            onRequestPairing(it)
                        }
                    },
                    onAddRoom = onAddRoom,
                    onRenameRoom = onRenameRoom,
                    onDeleteEmptyRoom = onDeleteEmptyRoom,
                    onRenameDevice = onRenameDevice,
                    onAssignDeviceRoom = onAssignDeviceRoom,
                    diagnosingDeviceIds = diagnosingDeviceIds,
                    deviceDiagnosticReports = deviceDiagnosticReports,
                    onDiagnoseReconnect = onDiagnoseReconnect,
                    onOpenDetailsScreen = onOpenDeviceDetails,
                    onOpenAddCatalog = { selectedTab = 4 }
                )
                1 -> UniversalDiscoveryTabContent(
                    state = discoveryState,
                    onRefreshEnvironment = onRefreshUniversalDiscovery,
                    onStartDiscovery = onStartUniversalDiscovery,
                    onStopDiscovery = onStopUniversalDiscovery,
                    onSelectSection = onSelectDiscoverySection,
                    onOpenDetails = onSelectDiscoveryDetailDevice,
                    onForgetPaired = onForgetPairedDevice,
                    onNotifyUser = onNotifyUser,
                )
                2 -> WifiScannerTabContent(
                    scanState = wifiScanState,
                    onRefreshNetworkInfo = onRefreshWifiInfo,
                    onScanNow = onScanWifiNetworkNow,
                    onStopScan = onStopScanWifiNow,
                    onScannerLifecycleActive = onSetWifiScannerLifecycleActive,
                    onAutoRefreshChange = onSetWifiAutoRefresh,
                    onSearchChange = onWifiSearchChange,
                    onStatusFilterChange = onWifiStatusFilterChange,
                    onTypeFilterChange = onWifiTypeFilterChange,
                    onSortChange = onWifiSortChange,
                    onOpenDeviceDetail = { host -> onSelectWifiDetailDevice(host.id) }
                )
                3 -> DiscoveryTab(
                    discovered = discovered,
                    discoveryStatus = discoveryStatus,
                    isScanning = isScanning,
                    devices = devices,
                    onScanWifi = onScanWifi,
                    onScanSsdp = onScanSsdp,
                    onScanBluetooth = onScanBluetooth,
                    onScanBle = onScanBle,
                    onAddDiscovered = onAddDiscovered,
                    onStartPair = {
                        pairingTarget = it
                        onRequestPairing(it)
                    },
                    onNotifyUser = onNotifyUser
                )
                4 -> CatalogCompatibilityTab(
                    profiles = profiles,
                    searchQuery = searchQuery,
                    selectedCategory = selectedCategory,
                    onSearchChange = { searchQuery = it },
                    onCategoryChange = { selectedCategory = it },
                    onAddProfile = { addProfileTarget = it }
                )
                5 -> GroupsTab(
                    groups = groups,
                    devices = devices,
                    onCreateClick = { showCreateGroup = true },
                    onDeleteGroup = onDeleteGroup
                )
                6 -> EcosystemHubTab(
                    devices = devices,
                    sessions = sessions,
                    companionState = companionState,
                    savedWebDashboardUrl = savedWebDashboardUrl,
                    pingStatus = ecosystemPingStatus,
                    cloudEmail = cloudEmail,
                    onOpenRemote = onOpenRemote,
                    onRequestPairing = {
                        pairingTarget = it
                        onRequestPairing(it)
                    },
                    onRevokeSession = onRevokeSession,
                    onScanWifi = {
                        selectedTab = 2
                        onScanWifiNetworkNow()
                    },
                    onRotateCompanionPin = onRotateCompanionPin,
                    onToggleCompanionScope = onToggleCompanionScope,
                    onApproveCompanionSession = onApproveCompanionSession,
                    onConnectCompanionWss = onConnectCompanionWss,
                    onMediaProjectionGranted = onMediaProjectionGranted,
                    onMediaProjectionDenied = onMediaProjectionDenied,
                    onCompanionSafFilePicked = onCompanionSafFilePicked,
                    onStopCompanionSession = onStopCompanionSession,
                    onSaveWebUrl = onSaveWebUrl,
                    onTestEndpoint = onTestEndpoint,
                    onNotifyUser = onNotifyUser,
                    onOpenScreenShare = onOpenScreenShare
                )
                7 -> Phase07DriverDiagnosticsTab(
                    diagnostics = driverDiagnostics,
                    protocolReports = protocolReports,
                    manufacturerProfiles = manufacturerProfiles,
                    onToggleDriverEnabled = onToggleDriverEnabled,
                    onRefresh = onRefreshDriverDiagnostics,
                    defaultSection = 0
                )
            }
        }
    }

    // Add device from catalog dialog
    addProfileTarget?.let { profile ->
        var name by remember(profile) { mutableStateOf("${profile.brand} ${profile.model}") }
        var address by remember(profile) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addProfileTarget = null },
            title = { Text("Add ${profile.brand} Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CompatibilityBadge(profile.compatStatus)
                    Text(
                        "Required: ${profile.requiredHardware}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("LAN Host:Port (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddFromProfile(profile, name, rooms.firstOrNull()?.id, address)
                        addProfileTarget = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Add Device") }
            },
            dismissButton = {
                TextButton(onClick = { addProfileTarget = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        )
    }

    // Secure pairing PIN + Scope approval dialog
    if (activeChallenge != null && pairingTarget != null) {
        val selectedScopes = remember(activeChallenge) {
            mutableStateListOf<PermissionScope>().apply { addAll(activeChallenge.requestedScopes) }
        }
        var trustPermanently by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {
                pairingTarget = null
                onDismissPairing()
            },
            icon = { Icon(Icons.Filled.VerifiedUser, null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Pair ${activeChallenge.targetDeviceName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Match this rotating 6-digit PIN on the target screen:", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = activeChallenge.pinCode,
                        style = MaterialTheme.typography.displaySmall.copy(fontFamily = AllInOneMonoStyle.fontFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Cert SHA-256: ${activeChallenge.certFingerprint}",
                        style = AllInOneMonoStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("Approved Permission Scopes:", style = MaterialTheme.typography.titleSmall)
                    activeChallenge.requestedScopes.forEach { scope ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = scope in selectedScopes,
                                onCheckedChange = { checked ->
                                    if (checked) selectedScopes.add(scope) else selectedScopes.remove(scope)
                                }
                            )
                            Text(
                                text = scope.label + if (scope.isSensitive) " (Sensitive)" else "",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = trustPermanently, onCheckedChange = { trustPermanently = it })
                        Text("Trust device for 30 days (otherwise 1-hour temporary session)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onApprovePairing(
                            pairingTarget!!,
                            selectedScopes.toSet(),
                            trustPermanently,
                            if (trustPermanently) 720L else 1L
                        )
                        pairingTarget = null
                    },
                    enabled = selectedScopes.isNotEmpty(),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Approve Pairing") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pairingTarget = null
                        onDismissPairing()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Deny") }
            }
        )
    }

    // Create Device Group dialog
    if (showCreateGroup) {
        var groupName by remember { mutableStateOf("") }
        val picked = remember { mutableStateListOf<String>() }
        AlertDialog(
            onDismissRequest = { showCreateGroup = false },
            title = { Text("Create Device Group") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text("Group Name (e.g., Living Room Media)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    devices.forEach { d ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = d.id in picked,
                                onCheckedChange = { checked ->
                                    if (checked) picked.add(d.id) else picked.remove(d.id)
                                }
                            )
                            Text(d.name, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateGroup(groupName, "Custom multi-device group", picked.toList())
                        showCreateGroup = false
                    },
                    enabled = groupName.isNotBlank() && picked.isNotEmpty(),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroup = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MyDevicesTab(
    devices: List<DeviceEntity>,
    rooms: List<RoomEntity>,
    sessions: List<TrustedSessionEntity>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onOpenRemote: (DeviceEntity) -> Unit,
    onToggleFavorite: (DeviceEntity) -> Unit,
    onDelete: (DeviceEntity) -> Unit,
    onRevokeSession: (TrustedSessionEntity) -> Unit,
    onPairClick: (DeviceEntity) -> Unit,
    onAddRoom: (String) -> Unit = {},
    onRenameRoom: (String, String) -> Unit = { _, _ -> },
    onDeleteEmptyRoom: (String) -> Unit = {},
    onRenameDevice: (String, String) -> Unit = { _, _ -> },
    onAssignDeviceRoom: (String, String?) -> Unit = { _, _ -> },
    diagnosingDeviceIds: Set<String> = emptySet(),
    deviceDiagnosticReports: Map<String, String> = emptyMap(),
    onDiagnoseReconnect: (DeviceEntity) -> Unit = {},
    onOpenDetailsScreen: ((DeviceEntity) -> Unit)? = null,
    onOpenAddCatalog: () -> Unit = {}
) {
    var categoryFilter by remember { mutableStateOf("ALL") }
    var roomFilterId by remember { mutableStateOf<String?>(null) } // null = All Rooms, "__UNASSIGNED__" = Unassigned
    var favoritesOnly by remember { mutableStateOf(false) }
    var showManageRooms by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DeviceEntity?>(null) }
    var assignRoomTarget by remember { mutableStateOf<DeviceEntity?>(null) }
    var removeTarget by remember { mutableStateOf<DeviceEntity?>(null) }
    var detailTarget by remember { mutableStateOf<DeviceEntity?>(null) }

    val roomNames = remember(rooms) { rooms.associate { it.id to it.name } }
    val activeSessionsByDevice = remember(sessions) { sessions.filter { it.isActive }.groupBy { it.deviceId } }
    val onlineCount = devices.count { it.isOnline }
    val pairedCount = devices.count { it.isPaired }
    val categories = remember(devices) {
        listOf("ALL") + devices.map { it.category.uppercase() }.distinct().sorted()
    }
    val filtered = remember(devices, searchQuery, categoryFilter, roomFilterId, favoritesOnly) {
        devices.filter { dev ->
            val matchesQuery = searchQuery.isBlank() ||
                dev.name.contains(searchQuery, ignoreCase = true) ||
                dev.brand.contains(searchQuery, ignoreCase = true) ||
                dev.model.contains(searchQuery, ignoreCase = true)
            val matchesCategory = categoryFilter == "ALL" || dev.category.equals(categoryFilter, ignoreCase = true)
            val matchesRoom = when (roomFilterId) {
                null -> true
                "__UNASSIGNED__" -> dev.roomId.isNullOrBlank()
                else -> dev.roomId == roomFilterId
            }
            val matchesFav = !favoritesOnly || dev.isFavorite
            matchesQuery && matchesCategory && matchesRoom && matchesFav
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ResponsiveContentSlot {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPillBadge(
                            label = "$onlineCount/${devices.size} Online",
                            tone = if (onlineCount > 0) StatusTone.SUCCESS else StatusTone.WARNING,
                            icon = if (onlineCount > 0) Icons.Filled.Wifi else Icons.Filled.WifiOff
                        )
                        StatusPillBadge(
                            label = "$pairedCount/${devices.size} Paired",
                            tone = if (pairedCount > 0) StatusTone.GOLD else StatusTone.INFO,
                            icon = Icons.Filled.Link
                        )
                        StatusPillBadge(
                            label = "${activeSessionsByDevice.values.flatten().size} Active Session(s)",
                            tone = StatusTone.INFO,
                            icon = Icons.Filled.Shield
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            placeholder = { Text("Search devices by name, brand, or model") },
                            leadingIcon = { Icon(Icons.Filled.Search, null) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("devices_search_input"),
                            shape = RoundedCornerShape(14.dp)
                        )
                        OutlinedButton(
                            onClick = { showManageRooms = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("manage_rooms_button")
                        ) {
                            Icon(Icons.Filled.MeetingRoom, contentDescription = "Manage rooms", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Rooms", maxLines = 1)
                        }
                    }

                    Button(
                        onClick = onOpenAddCatalog,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("devices_add_device_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Device")
                    }

                    // Category & Favorites Filter Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("devices_category_filters"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = favoritesOnly,
                            onClick = { favoritesOnly = !favoritesOnly },
                            leadingIcon = { Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Favorites") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("devices_filter_favorites")
                        )
                        categories.forEach { cat ->
                            FilterChip(
                                selected = categoryFilter == cat,
                                onClick = { categoryFilter = cat },
                                label = { Text(if (cat == "ALL") "All Categories" else cat.lowercase().replaceFirstChar { it.uppercase() }) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("devices_filter_cat_$cat")
                            )
                        }
                    }

                    // Room Filter Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("devices_room_filters"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = roomFilterId == null,
                            onClick = { roomFilterId = null },
                            label = { Text("All Rooms") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        rooms.forEach { room ->
                            FilterChip(
                                selected = roomFilterId == room.id,
                                onClick = { roomFilterId = room.id },
                                label = { Text(room.name) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("devices_filter_room_${room.id}")
                            )
                        }
                        FilterChip(
                            selected = roomFilterId == "__UNASSIGNED__",
                            onClick = { roomFilterId = "__UNASSIGNED__" },
                            label = { Text("Unassigned") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }
        items(filtered, key = { it.id }) { device ->
            val devSession = activeSessionsByDevice[device.id]?.firstOrNull()
            val scopesList = devSession?.scopesCsv?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            ResponsiveContentSlot {
                LuxuryCard(highlightBorder = device.isPaired, onClick = { onOpenRemote(device) }) {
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
                                GoldIconTile(
                                    icon = when {
                                        device.category.contains("ENTERTAINMENT", true) || device.name.contains("TV", true) -> Icons.Filled.Tv
                                        device.category.contains("CLIMATE", true) || device.name.contains("AC", true) -> Icons.Filled.AcUnit
                                        device.name.contains("Fan", true) -> Icons.Filled.Air
                                        device.category.contains("LIGHT", true) -> Icons.Filled.Lightbulb
                                        device.protocol.contains("WINDOWS", true) -> Icons.Filled.Computer
                                        device.name.contains("Speaker", true) -> Icons.Filled.Speaker
                                        else -> Icons.Filled.DevicesOther
                                    },
                                    contentDescription = device.name,
                                    highlighted = device.isPaired && device.isOnline
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            device.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        AnimatedConnectionDot(isOnline = device.isOnline)
                                    }
                                    Text(
                                        "${device.brand} • ${roomNames[device.roomId] ?: "Unassigned"} • ${device.protocol}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        if (onOpenDetailsScreen != null) {
                                            onOpenDetailsScreen(device)
                                        } else {
                                            detailTarget = device
                                        }
                                    },
                                    modifier = Modifier.testTag("device_details_btn_${device.id}")
                                ) {
                                    Icon(Icons.Filled.Info, contentDescription = "Details & diagnostics for ${device.name}", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(
                                    onClick = { renameTarget = device },
                                    modifier = Modifier.testTag("rename_device_btn_${device.id}")
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Rename ${device.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(
                                    onClick = { assignRoomTarget = device },
                                    modifier = Modifier.testTag("assign_room_btn_${device.id}")
                                ) {
                                    Icon(Icons.Filled.MeetingRoom, contentDescription = "Assign room for ${device.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { onToggleFavorite(device) }) {
                                    Icon(
                                        if (device.isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                        contentDescription = "Toggle favorite",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { removeTarget = device },
                                    modifier = Modifier.testTag("remove_device_btn_${device.id}")
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove device", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        // Connection + Pairing + Compatibility status pills
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPillBadge(
                                label = if (device.isOnline) "Online • ${device.connectionState}" else "Offline • ${device.connectionState}",
                                tone = if (device.isOnline) StatusTone.SUCCESS else StatusTone.WARNING,
                                icon = if (device.isOnline) Icons.Filled.Wifi else Icons.Filled.WifiOff
                            )
                            StatusPillBadge(
                                label = if (device.isPaired) "Paired" else "Unpaired",
                                tone = if (device.isPaired) StatusTone.GOLD else StatusTone.INFO,
                                icon = if (device.isPaired) Icons.Filled.Link else Icons.Filled.LinkOff
                            )
                            CompatibilityBadge(device.compatStatus)
                        }

                        if (scopesList.isNotEmpty()) {
                            Text(
                                text = "Granted Scopes (${scopesList.size}): ${scopesList.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else if (!device.isPaired) {
                            Text(
                                text = "No active permission scopes. Pair PIN required before device control.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val isDiagnosing = device.id in diagnosingDeviceIds
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { onOpenRemote(device) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.SettingsRemote, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Remote", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onDiagnoseReconnect(device) },
                                enabled = !isDiagnosing,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("device_connect_btn_${device.id}")
                            ) {
                                if (isDiagnosing) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (device.isOnline) "Check" else "Connect", maxLines = 1)
                                }
                            }
                            OutlinedButton(
                                onClick = { onPairClick(device) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("pair_device_${device.id}")
                            ) {
                                Icon(Icons.Filled.Link, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (device.isPaired) "Re-Pair" else "Pair PIN", maxLines = 1)
                            }
                            if (devSession != null) {
                                OutlinedButton(
                                    onClick = { onRevokeSession(devSession) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.PowerOff, "Disconnect ${device.name}", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                ResponsiveContentSlot {
                    EmptyStatePanel(
                        icon = Icons.Filled.Search,
                        title = "No Matching Devices",
                        body = "Try clearing your search or category/room filters to view all saved devices."
                    )
                }
            }
        }
    }

    if (showManageRooms) {
        Phase08ManageRoomsDialog(
            rooms = rooms,
            devices = devices,
            onCreateRoom = onAddRoom,
            onRenameRoom = onRenameRoom,
            onDeleteEmptyRoom = onDeleteEmptyRoom,
            onDismiss = { showManageRooms = false }
        )
    }

    renameTarget?.let { target ->
        Phase08RenameDeviceDialog(
            device = target,
            onRename = { newName ->
                onRenameDevice(target.id, newName)
                renameTarget = null
            },
            onDismiss = { renameTarget = null }
        )
    }

    assignRoomTarget?.let { target ->
        Phase08AssignRoomDialog(
            device = target,
            rooms = rooms,
            onAssign = { roomId ->
                onAssignDeviceRoom(target.id, roomId)
                assignRoomTarget = null
            },
            onDismiss = { assignRoomTarget = null }
        )
    }

    removeTarget?.let { target ->
        Phase08RemoveDeviceDialog(
            device = target,
            onConfirmRemove = {
                onDelete(target)
                removeTarget = null
            },
            onDismiss = { removeTarget = null }
        )
    }

    detailTarget?.let { selected ->
        val latest = devices.firstOrNull { it.id == selected.id } ?: selected
        val activeSess = activeSessionsByDevice[latest.id]?.firstOrNull()
        val diagReport = deviceDiagnosticReports[latest.id]
        val isTesting = latest.id in diagnosingDeviceIds
        AlertDialog(
            onDismissRequest = { detailTarget = null },
            icon = { Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(latest.name) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                        .testTag("device_details_dialog"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${latest.brand} ${latest.model} • ${latest.category}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    CompatibilityBadge(latest.compatStatus)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Protocol: ${latest.protocol}", style = MaterialTheme.typography.bodySmall)
                    Text("Endpoint: ${latest.address}", style = AllInOneMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Room: ${roomNames[latest.roomId] ?: "Unassigned"}", style = MaterialTheme.typography.bodySmall)
                    Text("Connection: ${if (latest.isOnline) "Online" else "Offline"} (${latest.connectionState})", style = MaterialTheme.typography.bodySmall)
                    Text("Pairing: ${if (latest.isPaired) "Paired" else "Unpaired"} • Firmware ${latest.firmwareVersion}", style = MaterialTheme.typography.bodySmall)
                    Text("Verification: ${latest.testingStatus}", style = MaterialTheme.typography.bodySmall)
                    if (activeSess != null) {
                        Text("Active Session Scopes: ${activeSess.scopesCsv}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        text = "Supported Controls: ${latest.supportedCommandsCsv.ifBlank { "None" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!diagReport.isNullOrBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("Connection Diagnostics", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(diagReport, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onDiagnoseReconnect(latest) },
                    enabled = !isTesting,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dialog_test_connection_btn")
                ) {
                    Text(if (isTesting) "Testing…" else "Run Diagnostics")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            detailTarget = null
                            onPairClick(latest)
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Pair PIN") }
                    TextButton(
                        onClick = { detailTarget = null },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Close") }
                }
            }
        )
    }
}

@Composable
private fun DiscoveryTab(
    discovered: List<DiscoveredDevice>,
    discoveryStatus: String,
    isScanning: Boolean,
    devices: List<DeviceEntity>,
    onScanWifi: () -> Unit,
    onScanSsdp: () -> Unit,
    onScanBluetooth: () -> Unit,
    onScanBle: () -> Unit,
    onAddDiscovered: (DiscoveredDevice) -> Unit,
    onStartPair: (DeviceEntity) -> Unit,
    onNotifyUser: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingAction
        pendingAction = null
        if (results.values.all { it }) {
            action?.invoke()
        } else {
            onNotifyUser("Required discovery permission was denied. Grant permission in Android settings to scan.")
        }
    }

    fun runWithPermissions(perms: Array<String>, action: () -> Unit) {
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }.toTypedArray()
        if (missing.isEmpty()) {
            action()
        } else {
            pendingAction = action
            permLauncher.launch(missing)
        }
    }

    fun runWithWifiPerm(action: () -> Unit) {
        val required = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        runWithPermissions(required, action)
    }

    fun runWithBtPerm(action: () -> Unit) {
        val required = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        runWithPermissions(required, action)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ResponsiveContentSlot {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Authorized Local Discovery", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Devices on the same Wi-Fi network are never automatically trusted. All PC Receivers, Companions, and LAN targets require explicit PIN + scope approval.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { runWithWifiPerm(onScanWifi) },
                                enabled = !isScanning,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("scan_mdns_button")
                            ) {
                                Icon(Icons.Filled.Wifi, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("mDNS", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { runWithWifiPerm(onScanSsdp) },
                                enabled = !isScanning,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("scan_ssdp_button")
                            ) {
                                Icon(Icons.Filled.Radar, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("SSDP", maxLines = 1)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { runWithBtPerm(onScanBluetooth) },
                                enabled = !isScanning,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("scan_bt_button")
                            ) {
                                Icon(Icons.Filled.Bluetooth, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("BT Paired", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { runWithBtPerm(onScanBle) },
                                enabled = !isScanning,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("scan_ble_button")
                            ) {
                                Icon(Icons.Filled.Bluetooth, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("BLE Scan", maxLines = 1)
                            }
                        }
                        if (isScanning) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = discoveryStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
        if (discovered.isEmpty()) {
            item {
                ResponsiveContentSlot {
                    EmptyStatePanel(
                        icon = Icons.Filled.Radar,
                        title = "No Live Peers Discovered Yet",
                        body = "Run an mDNS, SSDP, Bluetooth, or BLE scan on a real network with compatible hardware, or generate a pairing PIN below for your Windows PC Receiver or Android Companion."
                    )
                }
            }
        } else {
            items(discovered, key = { it.id }) { peer ->
                ResponsiveContentSlot {
                    LuxuryCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(peer.name, style = MaterialTheme.typography.titleMedium)
                                Text("${peer.protocol.displayLabel} • ${peer.address}", style = AllInOneMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(peer.detail, style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = { onAddDiscovered(peer) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("add_discovered_${peer.id}")
                            ) {
                                Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                    }
                }
            }
        }
        item {
            ResponsiveContentSlot {
                Text("Direct Ecosystem Pairing", style = MaterialTheme.typography.titleMedium)
            }
        }
        items(devices.filter { it.protocol == "WINDOWS_RECEIVER" || it.protocol == "ANDROID_COMPANION" }, key = { "peer_${it.id}" }) { peer ->
            ResponsiveContentSlot {
                LuxuryCard(highlightBorder = peer.isPaired) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(peer.name, style = MaterialTheme.typography.titleMedium)
                            Text(peer.address, style = AllInOneMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(onClick = { onStartPair(peer) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Generate PIN")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogCompatibilityTab(
    profiles: List<DeviceProfileEntity>,
    searchQuery: String,
    selectedCategory: String,
    onSearchChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onAddProfile: (DeviceProfileEntity) -> Unit
) {
    val categories = listOf("ALL", "ENTERTAINMENT", "CLIMATE", "LIGHTING", "APPLIANCES", "SECURITY", "OTHER")
    val filtered = profiles.filter { p ->
        val catOk = selectedCategory == "ALL" || p.category == selectedCategory
        val qOk = searchQuery.isBlank() ||
            p.brand.contains(searchQuery, ignoreCase = true) ||
            p.model.contains(searchQuery, ignoreCase = true) ||
            p.protocol.contains(searchQuery, ignoreCase = true)
        catOk && qOk
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ResponsiveContentSlot {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Check compatibility by brand, model, or protocol") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { onCategoryChange(cat) },
                            label = { Text(cat.lowercase().replaceFirstChar { it.uppercase() }) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }
        items(filtered, key = { it.profileId }) { profile ->
            ResponsiveContentSlot {
                LuxuryCard {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("${profile.brand} — ${profile.model}", style = MaterialTheme.typography.titleMedium)
                                Text("${profile.category} • ${profile.protocol}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onAddProfile(profile) }) {
                                Icon(Icons.Filled.Add, contentDescription = "Add ${profile.model}", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        CompatibilityBadge(profile.compatStatus)
                        Text("Hardware: ${profile.requiredHardware}", style = MaterialTheme.typography.bodySmall)
                        Text("Evidence: ${profile.evidenceNote}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupsTab(
    groups: List<DeviceGroupEntity>,
    devices: List<DeviceEntity>,
    onCreateClick: () -> Unit,
    onDeleteGroup: (String) -> Unit
) {
    val devMap = devices.associateBy { it.id }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ResponsiveContentSlot {
                Button(
                    onClick = onCreateClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("create_group_button")
                ) {
                    Icon(Icons.Filled.GroupWork, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("New Device Group")
                }
            }
        }
        if (groups.isEmpty()) {
            item {
                ResponsiveContentSlot {
                    EmptyStatePanel(
                        icon = Icons.Filled.GroupWork,
                        title = "No Device Groups",
                        body = "Bundle multiple TVs, lights, or speakers into rooms or zones for coordinated multi-device commands."
                    )
                }
            }
        } else {
            items(groups, key = { it.groupId }) { grp ->
                val members = grp.memberDeviceIdsCsv.split(",").mapNotNull { devMap[it]?.name }
                ResponsiveContentSlot {
                    LuxuryCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(grp.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(members.joinToString(", ").ifBlank { "No members" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDeleteGroup(grp.groupId) }) {
                                Icon(Icons.Filled.DeleteOutline, "Delete group")
                            }
                        }
                    }
                }
            }
        }
    }
}
