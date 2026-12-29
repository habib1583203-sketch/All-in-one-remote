package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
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
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.RoomEntity
import com.example.experience.DashboardSnapshot
import com.example.experience.SceneValidationResult
import com.example.ui.components.CommandStatusPill
import com.example.ui.components.LuxuryCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone

/**
 * Phase 08 — Personalized Dashboard summary embedded cleanly inside the Remote tab
 * (strictly preserving the 4-tab primary navigation). Displays real device, pairing,
 * remote, discovery, driver health, and offline states only.
 */
@Composable
fun Phase08DashboardSummaryCard(
    snapshot: DashboardSnapshot,
    onOpenDevices: () -> Unit,
    onOpenDrivers: () -> Unit,
    modifier: Modifier = Modifier
) {
    LuxuryCard(modifier = modifier.testTag("phase08_dashboard_card")) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Control Overview",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                StatusPillBadge(
                    label = if (snapshot.isOffline) "Offline Mode" else "Live Local",
                    tone = if (snapshot.isOffline) StatusTone.WARNING else StatusTone.SUCCESS,
                    icon = if (snapshot.isOffline) Icons.Filled.CloudOff else Icons.Filled.Wifi
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DashboardMetricChip(
                    label = "Connected",
                    value = "${snapshot.connectedDevices}/${snapshot.totalDevices}",
                    icon = Icons.Filled.Devices
                )
                DashboardMetricChip(
                    label = "Paired",
                    value = "${snapshot.pairedDevices}",
                    icon = Icons.Filled.Link
                )
                DashboardMetricChip(
                    label = "Favorites",
                    value = "${snapshot.favoriteDevices}",
                    icon = Icons.Filled.Favorite
                )
                DashboardMetricChip(
                    label = "Remotes",
                    value = "${snapshot.availableRemotes}",
                    icon = Icons.Filled.SettingsRemote
                )
                DashboardMetricChip(
                    label = "Drivers OK",
                    value = "${snapshot.healthyDriversCount}/${snapshot.healthyDriversCount + snapshot.degradedOrUnavailableDriversCount}",
                    icon = Icons.Filled.Memory
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Radar,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Discovery: ${snapshot.discoveryStatusLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = snapshot.lastActivityLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenDevices,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("dashboard_open_devices")
                ) {
                    Text("Manage Devices", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onOpenDrivers,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("dashboard_open_drivers")
                ) {
                    Text("Driver Health", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun DashboardMetricChip(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Horizontal quick-switch strip highlighting Favorite and Recently Used remotes.
 */
@Composable
fun Phase08QuickRemotesStrip(
    favorites: List<DeviceEntity>,
    recentDevices: List<DeviceEntity>,
    selectedDeviceId: String?,
    onSelectDevice: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (favorites.isEmpty() && recentDevices.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Quick Switch",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("phase08_quick_remotes_strip"),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            favorites.forEach { dev ->
                FilterChip(
                    selected = dev.id == selectedDeviceId,
                    onClick = { onSelectDevice(dev.id) },
                    leadingIcon = { Icon(Icons.Filled.Favorite, contentDescription = "Favorite", modifier = Modifier.size(16.dp)) },
                    label = { Text(dev.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("quick_fav_${dev.id}")
                )
            }
            val favIds = favorites.map { it.id }.toSet()
            recentDevices.filterNot { it.id in favIds }.take(4).forEach { dev ->
                FilterChip(
                    selected = dev.id == selectedDeviceId,
                    onClick = { onSelectDevice(dev.id) },
                    leadingIcon = { Icon(Icons.Filled.History, contentDescription = "Recent", modifier = Modifier.size(16.dp)) },
                    label = { Text(dev.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("quick_recent_${dev.id}")
                )
            }
        }
    }
}

/**
 * Compact strip displaying the most recent real command executions (honest outcomes only).
 */
@Composable
fun Phase08RecentCommandsRow(
    entries: List<CommandHistoryEntity>,
    modifier: Modifier = Modifier
) {
    if (entries.isEmpty()) return
    LuxuryCard(modifier = modifier.testTag("phase08_recent_commands")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Recent Commands",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            entries.take(3).forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${item.deviceName} • ${item.action}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    CommandStatusPill(item.status)
                }
            }
        }
    }
}

/**
 * Inline validation badge strip for Smart Scenes / Routines showing exact step readiness,
 * pairing/capability blockers, and sensitive confirmation requirements.
 */
@Composable
fun Phase08SceneValidationStrip(
    validation: SceneValidationResult,
    modifier: Modifier = Modifier
) {
    val tone = when {
        validation.canRunAll && !validation.requiresConfirmation -> StatusTone.SUCCESS
        validation.hasPartialIssues || validation.requiresConfirmation -> StatusTone.WARNING
        else -> StatusTone.ERROR
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StatusPillBadge(
            label = validation.summary,
            tone = tone,
            icon = when (tone) {
                StatusTone.SUCCESS -> Icons.Filled.CheckCircle
                StatusTone.WARNING -> Icons.Filled.WarningAmber
                else -> Icons.Filled.ErrorOutline
            }
        )
        validation.steps.filter { !it.isValid }.take(2).forEach { step ->
            Text(
                text = "• ${step.issueReason ?: "Step blocked"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (validation.requiresConfirmation) {
            Text(
                text = "• Includes sensitive command(s): explicit confirmation required before execution.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Custom Rooms Manager dialog — create, rename, and safely remove empty rooms (offline-capable).
 */
@Composable
fun Phase08ManageRoomsDialog(
    rooms: List<RoomEntity>,
    devices: List<DeviceEntity>,
    onCreateRoom: (String) -> Unit,
    onRenameRoom: (String, String) -> Unit,
    onDeleteEmptyRoom: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = AlertDialogDefaults.TonalElevation,
            modifier = Modifier.fillMaxWidth()
        ) {
            Phase08ManageRoomsContent(
                rooms = rooms,
                devices = devices,
                onCreateRoom = onCreateRoom,
                onRenameRoom = onRenameRoom,
                onDeleteEmptyRoom = onDeleteEmptyRoom,
                onDismiss = onDismiss
            )
        }
    }
}

@Composable
internal fun Phase08ManageRoomsContent(
    rooms: List<RoomEntity>,
    devices: List<DeviceEntity>,
    onCreateRoom: (String) -> Unit,
    onRenameRoom: (String, String) -> Unit,
    onDeleteEmptyRoom: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newRoomName by remember { mutableStateOf("") }
    var editingRoom by remember { mutableStateOf<RoomEntity?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    val countsByRoom = remember(devices) { devices.groupingBy { it.roomId }.eachCount() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
                Text(
                    text = "Manage Rooms",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = newRoomName,
                    onValueChange = { newRoomName = it.take(60) },
                    label = { Text("New room name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manage_rooms_new_input")
                )
                Button(
                    onClick = {
                        onCreateRoom(newRoomName.trim())
                        newRoomName = ""
                    },
                    enabled = newRoomName.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("manage_rooms_add_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Add Room")
                }

                HorizontalDivider()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (rooms.isEmpty()) {
                        Text(
                            text = "No rooms yet. Create a room to organize your devices.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        rooms.forEach { room ->
                            val count = countsByRoom[room.id] ?: 0
                            val isEditing = editingRoom?.id == room.id
                            if (isEditing) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = renameDraft,
                                        onValueChange = { renameDraft = it.take(60) },
                                        label = { Text("Rename room") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(
                                            onClick = { editingRoom = null },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) { Text("Cancel") }
                                        Button(
                                            onClick = {
                                                onRenameRoom(room.id, renameDraft.trim())
                                                editingRoom = null
                                            },
                                            enabled = renameDraft.isNotBlank(),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) { Text("Save") }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.MeetingRoom,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column {
                                            Text(room.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                            Text(
                                                text = if (count == 0) "Empty (can remove)" else "$count assigned device(s)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Row {
                                        IconButton(
                                            onClick = {
                                                editingRoom = room
                                                renameDraft = room.name
                                            },
                                            modifier = Modifier.testTag("rename_room_${room.id}")
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Rename ${room.name}")
                                        }
                                        IconButton(
                                            onClick = { onDeleteEmptyRoom(room.id) },
                                            enabled = count == 0,
                                            modifier = Modifier.testTag("delete_room_${room.id}")
                                        ) {
                                            Icon(
                                                Icons.Filled.DeleteOutline,
                                                contentDescription = if (count == 0) "Remove empty room ${room.name}" else "Cannot remove non-empty room"
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Done")
                    }
                }
            }
}

@Composable
fun Phase08RenameDeviceDialog(
    device: DeviceEntity,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(device.id) { mutableStateOf(device.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Device") },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(64) },
                label = { Text("Display name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_device_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onRename(draft.trim()) },
                enabled = draft.isNotBlank(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("rename_device_confirm")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
        }
    )
}

@Composable
fun Phase08AssignRoomDialog(
    device: DeviceEntity,
    rooms: List<RoomEntity>,
    onAssign: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var pickedRoomId by remember(device.id) { mutableStateOf(device.roomId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assign Room") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Move \"${device.name}\" to a room:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = pickedRoomId == null, onClick = { pickedRoomId = null })
                    Text("Unassigned", modifier = Modifier.padding(start = 8.dp))
                }
                rooms.forEach { room ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = pickedRoomId == room.id, onClick = { pickedRoomId = room.id })
                        Text(room.name, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAssign(pickedRoomId) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("assign_room_confirm")
            ) { Text("Assign") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
        }
    )
}

@Composable
fun Phase08RemoveDeviceDialog(
    device: DeviceEntity,
    onConfirmRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Remove \"${device.name}\"?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "This removes the device from ALL IN ONE REMOTE only.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "• It does NOT unpair this device from Android Bluetooth settings or the manufacturer's app/account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "• Existing cloud backups are NOT automatically erased.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmRemove,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_remove_device_btn")
            ) { Text("Remove from App") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Cancel") }
        }
    )
}

@Composable
fun Phase08ClearHistoryDialog(
    entryCount: Int,
    onConfirmClear: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Clear Command History?") },
        text = {
            Text(
                text = "This will permanently remove $entryCount local command log record(s) from this device. Security audit logs and cloud backups are unaffected.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmClear,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_clear_history_btn")
            ) { Text("Clear All") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
        }
    )
}
