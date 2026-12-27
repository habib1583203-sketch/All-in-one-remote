package com.example.ui.screens

import android.Manifest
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GroupWork
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DeviceEntity
import com.example.data.local.DeviceGroupEntity
import com.example.data.local.DeviceProfileEntity
import com.example.data.local.RoomEntity
import com.example.data.model.DiscoveredDevice
import com.example.data.model.PairingChallenge
import com.example.data.model.PermissionScope
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LuxuryCard

import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.companion.CompanionScope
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
    onNotifyUser: (String) -> Unit = {}
) {
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var pairingTarget by remember { mutableStateOf<DeviceEntity?>(null) }
    var addProfileTarget by remember { mutableStateOf<DeviceProfileEntity?>(null) }
    var showCreateGroup by remember { mutableStateOf(false) }

    val tabs = listOf(
        "My Devices",
        "Discover & Pair",
        "Catalog & Checker",
        "Groups",
        stringResource(R.string.ecosystem_hub)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label) },
                    modifier = Modifier.testTag("devices_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> MyDevicesTab(
                devices = devices,
                rooms = rooms,
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                onOpenRemote = onOpenRemote,
                onToggleFavorite = onToggleFavorite,
                onDelete = onDeleteDevice,
                onPairClick = {
                    pairingTarget = it
                    onRequestPairing(it)
                }
            )
            1 -> DiscoveryTab(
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
                }
            )
            2 -> CatalogCompatibilityTab(
                profiles = profiles,
                searchQuery = searchQuery,
                selectedCategory = selectedCategory,
                onSearchChange = { searchQuery = it },
                onCategoryChange = { selectedCategory = it },
                onAddProfile = { addProfileTarget = it }
            )
            3 -> GroupsTab(
                groups = groups,
                devices = devices,
                onCreateClick = { showCreateGroup = true },
                onDeleteGroup = onDeleteGroup
            )
            4 -> EcosystemHubTab(
                devices = devices,
                companionState = companionState,
                savedWebDashboardUrl = savedWebDashboardUrl,
                pingStatus = ecosystemPingStatus,
                cloudEmail = cloudEmail,
                onOpenRemote = onOpenRemote,
                onRequestPairing = {
                    pairingTarget = it
                    onRequestPairing(it)
                },
                onScanWifi = {
                    selectedTab = 1
                    onScanWifi()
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
                onNotifyUser = onNotifyUser
            )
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
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Cert SHA-256: ${activeChallenge.certFingerprint}",
                        style = MaterialTheme.typography.labelSmall,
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
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onOpenRemote: (DeviceEntity) -> Unit,
    onToggleFavorite: (DeviceEntity) -> Unit,
    onDelete: (DeviceEntity) -> Unit,
    onPairClick: (DeviceEntity) -> Unit
) {
    val roomNames = rooms.associate { it.id to it.name }
    val filtered = devices.filter {
        searchQuery.isBlank() ||
            it.name.contains(searchQuery, ignoreCase = true) ||
            it.brand.contains(searchQuery, ignoreCase = true) ||
            it.model.contains(searchQuery, ignoreCase = true)
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search devices by name, brand, or model") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("devices_search_input"),
                shape = RoundedCornerShape(14.dp)
            )
        }
        items(filtered, key = { it.id }) { device ->
            LuxuryCard(highlightBorder = device.isPaired, onClick = { onOpenRemote(device) }) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(device.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${device.brand} • ${roomNames[device.roomId] ?: "Unassigned"} • ${device.protocol}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onToggleFavorite(device) }) {
                            Icon(
                                if (device.isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = "Toggle favorite",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { onDelete(device) }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove device", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompatibilityBadge(device.compatStatus)
                        OutlinedButton(
                            onClick = { onPairClick(device) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("pair_device_${device.id}")
                        ) {
                            Icon(Icons.Filled.Link, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (device.isPaired) "Re-Pair" else "Pair PIN")
                        }
                    }
                }
            }
        }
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
    onStartPair: (DeviceEntity) -> Unit
) {
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        pendingAction?.invoke()
        pendingAction = null
    }

    fun runWithWifiPerm(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pendingAction = action
            permLauncher.launch(arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES))
        } else {
            action()
        }
    }

    fun runWithBtPerm(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            pendingAction = action
            permLauncher.launch(
                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            )
        } else {
            action()
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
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
        if (discovered.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.Radar,
                    title = "No Live Peers Discovered Yet",
                    body = "Run an mDNS, SSDP, Bluetooth, or BLE scan on a real network with compatible hardware, or generate a pairing PIN below for your Windows PC Receiver or Android Companion."
                )
            }
        } else {
            items(discovered, key = { it.id }) { peer ->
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
                            Text("${peer.protocol.displayLabel} • ${peer.address}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        item {
            Text("Direct Ecosystem Pairing", style = MaterialTheme.typography.titleMedium)
        }
        items(devices.filter { it.protocol == "WINDOWS_RECEIVER" || it.protocol == "ANDROID_COMPANION" }, key = { "peer_${it.id}" }) { peer ->
            LuxuryCard(highlightBorder = peer.isPaired) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(peer.name, style = MaterialTheme.typography.titleMedium)
                        Text(peer.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(onClick = { onStartPair(peer) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Generate PIN")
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
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Check compatibility by brand, model, or protocol") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
        }
        item {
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
        items(filtered, key = { it.profileId }) { profile ->
            LuxuryCard {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${profile.brand} — ${profile.model}", style = MaterialTheme.typography.titleMedium)
                            Text("${profile.category} • ${profile.protocol}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        if (groups.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Filled.GroupWork,
                    title = "No Device Groups",
                    body = "Bundle multiple TVs, lights, or speakers into rooms or zones for coordinated multi-device commands."
                )
            }
        } else {
            items(groups, key = { it.groupId }) { grp ->
                val members = grp.memberDeviceIdsCsv.split(",").mapNotNull { devMap[it]?.name }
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
