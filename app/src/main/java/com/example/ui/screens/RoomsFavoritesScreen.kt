package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.SingleBed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Weekend
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DeviceEntity
import com.example.data.local.RoomEntity
import com.example.ui.components.AnimatedConnectionDot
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

/**
 * Screen 09 — Dedicated Rooms & Favorites Screen.
 * Organizes devices across Living Room, Bedroom, Kitchen, Office / Workstation, and custom rooms,
 * plus dedicated Starred Favorites access with quick remote launch & unfavorite toggle.
 */
@Composable
fun RoomsFavoritesScreen(
    rooms: List<RoomEntity>,
    devices: List<DeviceEntity>,
    onBack: () -> Unit,
    onCreateRoom: (String) -> Unit,
    onRenameRoom: (String, String) -> Unit,
    onDeleteEmptyRoom: (String) -> Unit,
    onOpenRemote: (DeviceEntity) -> Unit,
    onQuickPower: (DeviceEntity) -> Unit,
    onToggleFavorite: (DeviceEntity) -> Unit,
    onOpenDeviceDetails: (DeviceEntity) -> Unit
) {
    BackHandler(onBack = onBack)

    var newRoomName by remember { mutableStateOf("") }
    var expandedRoomId by remember { mutableStateOf<String?>(rooms.firstOrNull()?.id) }
    var renameTarget by remember { mutableStateOf<RoomEntity?>(null) }
    val sc = MaterialTheme.statusColors

    val favorites = remember(devices) { devices.filter { it.isFavorite } }
    val devicesByRoom = remember(devices) { devices.groupBy { it.roomId } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("rooms_favorites_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Rooms Summary Hero & Create Room Bar
        item {
            ResponsiveContentSlot {
                LuxuryGoldHeroCard {
                    Text(
                        text = "Spaces & Pinned Favorites",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricPill("Rooms", "${rooms.size}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        MetricPill("Favorites", "${favorites.size}", sc.successFg, Modifier.weight(1f))
                        MetricPill("Devices", "${devices.size}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newRoomName,
                            onValueChange = { newRoomName = it.take(50) },
                            placeholder = { Text("New room (e.g., Office)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("rooms_screen_new_input")
                        )
                        Button(
                            onClick = {
                                val trimmed = newRoomName.trim()
                                if (trimmed.isNotEmpty()) {
                                    onCreateRoom(trimmed)
                                    newRoomName = ""
                                }
                            },
                            enabled = newRoomName.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("rooms_screen_add_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add room")
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                }
            }
        }

        // 2. Rooms Section
        item {
            ResponsiveContentSlot {
                SectionHeader(
                    title = "Rooms",
                    subtitle = "Tap any room to inspect assigned devices"
                )
            }
        }

        if (rooms.isEmpty()) {
            item {
                ResponsiveContentSlot {
                    EmptyStatePanel(
                        icon = Icons.Filled.MeetingRoom,
                        title = "No Rooms Created Yet",
                        body = "Create Living Room, Bedroom, Kitchen, or Office above to organize your smart devices."
                    )
                }
            }
        } else {
            items(rooms, key = { it.id }) { room ->
                val assigned = devicesByRoom[room.id].orEmpty()
                val onlineInRoom = assigned.count { it.isOnline }
                val isExpanded = expandedRoomId == room.id
                ResponsiveContentSlot {
                    LuxuryCard(
                        highlightBorder = isExpanded,
                        onClick = { expandedRoomId = if (isExpanded) null else room.id },
                        modifier = Modifier.testTag("room_card_${room.id}")
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                    GoldIconTile(icon = iconForRoom(room.name), highlighted = onlineInRoom > 0)
                                    Column {
                                        Text(room.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "${assigned.size} device(s) • $onlineInRoom online",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { renameTarget = room },
                                        modifier = Modifier.testTag("rooms_rename_${room.id}")
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Rename ${room.name}")
                                    }
                                    IconButton(
                                        onClick = { onDeleteEmptyRoom(room.id) },
                                        enabled = assigned.isEmpty(),
                                        modifier = Modifier.testTag("rooms_delete_${room.id}")
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete empty room ${room.name}")
                                    }
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isExpanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    if (assigned.isEmpty()) {
                                        Text(
                                            "No devices assigned to ${room.name} yet. Assign devices from Device Details or My Devices.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        assigned.forEach { dev ->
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
                                                    AnimatedConnectionDot(isOnline = dev.isOnline)
                                                    Column {
                                                        Text(dev.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                                        Text(
                                                            "${dev.brand} • ${dev.connectionState}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                Row {
                                                    IconButton(onClick = { onOpenDeviceDetails(dev) }) {
                                                        Icon(Icons.Filled.Devices, contentDescription = "Details for ${dev.name}")
                                                    }
                                                    IconButton(onClick = { onOpenRemote(dev) }) {
                                                        Icon(Icons.Filled.SettingsRemote, contentDescription = "Open remote for ${dev.name}", tint = MaterialTheme.colorScheme.primary)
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
        }

        // 3. Favorites Section
        item {
            ResponsiveContentSlot {
                SectionHeader(
                    title = "Favorite Devices",
                    subtitle = "${favorites.size} starred control(s)"
                )
            }
        }

        if (favorites.isEmpty()) {
            item {
                ResponsiveContentSlot {
                    EmptyStatePanel(
                        icon = Icons.Filled.Star,
                        title = "No Favorites Pinned",
                        body = "Star any device in Devices or Device Details to access it here in one tap."
                    )
                }
            }
        } else {
            items(favorites, key = { "fav_${it.id}" }) { fav ->
                ResponsiveContentSlot {
                    LuxuryCard(highlightBorder = fav.isPaired, onClick = { onOpenRemote(fav) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                GoldIconTile(icon = Icons.Filled.Star, highlighted = true, size = 40.dp)
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = fav.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        AnimatedConnectionDot(isOnline = fav.isOnline)
                                    }
                                    Text(
                                        text = "${fav.brand} • ${fav.protocol}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onQuickPower(fav) }) {
                                    Icon(Icons.Filled.PowerSettingsNew, contentDescription = "Power ${fav.name}", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { onToggleFavorite(fav) }) {
                                    Icon(Icons.Filled.Star, contentDescription = "Unfavorite ${fav.name}", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    renameTarget?.let { target ->
        var draft by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Room") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(50) },
                    label = { Text("Room name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameRoom(target.id, draft.trim())
                        renameTarget = null
                    },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        )
    }
}

private fun iconForRoom(roomName: String): ImageVector {
    val lower = roomName.lowercase()
    return when {
        "living" in lower || "lounge" in lower -> Icons.Filled.Weekend
        "bed" in lower || "sleep" in lower -> Icons.Filled.SingleBed
        "kitchen" in lower || "dining" in lower -> Icons.Filled.Kitchen
        "office" in lower || "studio" in lower || "work" in lower -> Icons.Filled.Computer
        else -> Icons.Filled.MeetingRoom
    }
}
