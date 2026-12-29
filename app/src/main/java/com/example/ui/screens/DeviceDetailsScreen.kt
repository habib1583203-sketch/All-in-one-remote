package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PowerOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.local.RoomEntity
import com.example.data.local.TrustedSessionEntity
import com.example.remote.CommandMappings
import com.example.remote.RemoteArchetype
import com.example.ui.components.AnimatedConnectionDot
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.LuxuryGoldHeroCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.AllInOneMonoStyle

/**
 * Screen 06 — Full Dedicated Device Details Screen.
 * Complete hardware metadata, real Test Connection diagnostics, Rename, Assign Room,
 * Pairing management, granted scopes, and Remove confirmation.
 */
@Composable
fun DeviceDetailsScreen(
    device: DeviceEntity,
    rooms: List<RoomEntity>,
    activeSession: TrustedSessionEntity?,
    diagnosticReport: String?,
    isDiagnosing: Boolean,
    onBack: () -> Unit,
    onOpenRemote: (DeviceEntity) -> Unit,
    onTestConnection: (DeviceEntity) -> Unit,
    onToggleFavorite: (DeviceEntity) -> Unit,
    onRenameDevice: (String, String) -> Unit,
    onAssignRoom: (String, String?) -> Unit,
    onPairDevice: (DeviceEntity) -> Unit,
    onRevokeSession: (TrustedSessionEntity) -> Unit,
    onDeleteDevice: (DeviceEntity) -> Unit
) {
    BackHandler(onBack = onBack)

    var showRenameDialog by remember { mutableStateOf(false) }
    var showAssignRoomDialog by remember { mutableStateOf(false) }
    var showRemoveDialog by remember { mutableStateOf(false) }

    val archetype = remember(device) { CommandMappings.classifyArchetype(device) }
    val roomName = remember(device.roomId, rooms) {
        rooms.firstOrNull { it.id == device.roomId }?.name ?: "Unassigned"
    }
    val scopesList = remember(activeSession) {
        activeSession?.scopesCsv?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
    }
    val supportedControls = remember(device) { CommandMappings.verifiedCommandsFor(device) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("device_details_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Luxury Hero Summary Card
        item {
            ResponsiveContentSlot {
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
                                icon = when (archetype) {
                                    RemoteArchetype.TV -> Icons.Filled.Tv
                                    RemoteArchetype.AC -> Icons.Filled.AcUnit
                                    RemoteArchetype.FAN -> Icons.Filled.Air
                                    RemoteArchetype.PC -> Icons.Filled.Computer
                                    RemoteArchetype.SMART_HOME -> Icons.Filled.SettingsRemote
                                    RemoteArchetype.UNKNOWN -> Icons.Filled.DevicesOther
                                },
                                highlighted = device.isPaired,
                                size = 54.dp,
                                iconSize = 26.dp
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = device.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    AnimatedConnectionDot(isOnline = device.isOnline)
                                }
                                Text(
                                    text = "${device.brand} ${device.model}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row {
                            IconButton(
                                onClick = { showRenameDialog = true },
                                modifier = Modifier.testTag("detail_rename_button")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "Rename device", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(
                                onClick = { onToggleFavorite(device) },
                                modifier = Modifier.testTag("detail_favorite_button")
                            ) {
                                Icon(
                                    if (device.isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                    contentDescription = "Toggle favorite",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                }
            }
        }

        // 2. Primary Action Strip
        item {
            ResponsiveContentSlot {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onOpenRemote(device) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("detail_open_remote_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.SettingsRemote, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Remote", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onTestConnection(device) },
                        enabled = !isDiagnosing,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("detail_test_connection_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isDiagnosing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Testing…", maxLines = 1)
                        } else {
                            Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Test Connection", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // 3. Hardware & Technical Specification Card
        item {
            ResponsiveContentSlot {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Technical Profile & Endpoint", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        DetailMetaRow("Category", "${device.category} (${archetype.displayName})")
                        DetailMetaRow("Protocol", device.protocol)
                        DetailMetaRow("Endpoint", device.address.ifBlank { "Local / Pending Discovery" }, mono = true)
                        DetailMetaRow("Room", roomName)
                        DetailMetaRow("Firmware", device.firmwareVersion)
                        DetailMetaRow("Verification", device.testingStatus)
                        if (device.isSensitive) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                Text(
                                    "Sensitive security-class device: explicit 2-step confirmation enforced.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Pairing, Permissions & Room Assignment Card
        item {
            ResponsiveContentSlot {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Security, Pairing & Location", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (scopesList.isNotEmpty()) {
                            Text(
                                "Granted Scopes (${scopesList.size}): ${scopesList.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Text(
                                "No active session scopes. Pair PIN required before device control.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showAssignRoomDialog = true },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("detail_assign_room_btn")
                            ) {
                                Icon(Icons.Filled.MeetingRoom, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Assign Room", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = { onPairDevice(device) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("detail_pair_btn")
                            ) {
                                Icon(Icons.Filled.VerifiedUser, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (device.isPaired) "Re-Pair" else "Pair PIN", maxLines = 1)
                            }
                        }
                        if (activeSession != null) {
                            OutlinedButton(
                                onClick = { onRevokeSession(activeSession) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.PowerOff, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Disconnect Active Session")
                            }
                        }
                    }
                }
            }
        }

        // 5. Verified Capabilities Chips
        item {
            ResponsiveContentSlot {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Verified Supported Controls (${supportedControls.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (supportedControls.isEmpty()) {
                            Text(
                                "No verified commands available for this profile.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                supportedControls.forEach { cmd ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Text(
                                            text = CommandMappings.displayLabel(cmd),
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Diagnostics Report Panel
        if (!diagnosticReport.isNullOrBlank()) {
            item {
                ResponsiveContentSlot {
                    LuxuryCard(highlightBorder = true, modifier = Modifier.testTag("detail_diagnostics_report_card")) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Latest Connection Diagnostics", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            Text(diagnosticReport, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // 7. Destructive Removal Option
        item {
            ResponsiveContentSlot {
                OutlinedButton(
                    onClick = { showRemoveDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("detail_remove_device_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.DeleteOutline, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Remove Device from App")
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showRenameDialog) {
        Phase08RenameDeviceDialog(
            device = device,
            onRename = { newName ->
                onRenameDevice(device.id, newName)
                showRenameDialog = false
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (showAssignRoomDialog) {
        Phase08AssignRoomDialog(
            device = device,
            rooms = rooms,
            onAssign = { roomId ->
                onAssignRoom(device.id, roomId)
                showAssignRoomDialog = false
            },
            onDismiss = { showAssignRoomDialog = false }
        )
    }

    if (showRemoveDialog) {
        Phase08RemoveDeviceDialog(
            device = device,
            onConfirmRemove = {
                showRemoveDialog = false
                onDeleteDevice(device)
                onBack()
            },
            onDismiss = { showRemoveDialog = false }
        )
    }
}

@Composable
private fun DetailMetaRow(label: String, value: String, mono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.36f)
        )
        Text(
            text = value,
            style = if (mono) AllInOneMonoStyle else MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.64f)
        )
    }
}
