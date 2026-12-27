package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CustomRemoteLayoutEntity
import com.example.data.local.DeviceEntity
import com.example.data.model.CommandExecutionResult
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities
import com.example.ui.components.CommandStatusPill
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LuxuryCard

@Composable
fun UniversalRemoteScreen(
    devices: List<DeviceEntity>,
    selectedDeviceId: String?,
    customLayouts: List<CustomRemoteLayoutEntity>,
    hardware: HardwareCapabilities,
    hapticsEnabled: Boolean,
    lastResult: CommandExecutionResult?,
    onSelectDevice: (String) -> Unit,
    onSendCommand: (DeviceEntity, String, String) -> Unit,
    onSaveCustomLayout: (String, List<String>) -> Unit,
    onOpenDevices: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val device = devices.firstOrNull { it.id == selectedDeviceId } ?: devices.firstOrNull()
    var showCustomLayoutEditor by remember { mutableStateOf(false) }
    var pcInputText by remember { mutableStateOf("") }

    fun fire(d: DeviceEntity, action: String, param: String = "") {
        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSendCommand(d, action, param)
    }

    if (device == null) {
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            EmptyStatePanel(
                icon = Icons.Filled.SettingsRemote,
                title = "No Devices Added",
                body = "Add a device profile from My Devices or Catalog to launch its capability-aware remote.",
                actionLabel = "Browse Devices",
                onAction = onOpenDevices
            )
        }
        return
    }

    val supportedActions = remember(device, customLayouts) {
        val base = device.supportedCommandsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val custom = customLayouts.firstOrNull { it.deviceId == device.id }
            ?.buttonOrderCsv?.split(",")?.map { it.trim() }?.filter { it in base }
        if (!custom.isNullOrEmpty()) custom else base
    }
    val isUnsupported = device.compatStatus == CompatibilityStatus.NOT_SUPPORTED.name

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Horizontal device switcher
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                devices.forEach { d ->
                    FilterChip(
                        selected = d.id == device.id,
                        onClick = { onSelectDevice(d.id) },
                        label = { Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("remote_chip_${d.id}")
                    )
                }
            }
        }

        // Device Header & Honest Status
        item {
            LuxuryCard(highlightBorder = device.isPaired) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(device.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${device.brand} • ${device.protocol} • ${device.connectionState}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { showCustomLayoutEditor = true }) {
                            Icon(Icons.Filled.DashboardCustomize, "Customize layout", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CompatibilityBadge(device.compatStatus)
                        if (device.isSensitive) {
                            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(999.dp)) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(12.dp))
                                    Text("2-Step Protected", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                    if (device.protocol == "INFRARED" && !hardware.hasIrEmitter) {
                        Text(
                            "No built-in IR emitter detected on this device. Tapping controls will report an honest hardware error until connected to an external IR bridge.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (isUnsupported) {
                        Text(
                            "This profile is marked Not Supported without compatible bridge hardware. Controls are disabled honestly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Last command lifecycle feedback bar
        if (lastResult != null) {
            item {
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

        // Power / Primary Action Row
        if ("POWER" in supportedActions) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { fire(device, "POWER", "TOGGLE") },
                        enabled = !isUnsupported,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .testTag("remote_power_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Filled.PowerSettingsNew, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Power")
                    }
                    if ("INPUT" in supportedActions) {
                        OutlinedButton(
                            onClick = { fire(device, "INPUT") },
                            enabled = !isUnsupported,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                        ) {
                            Text("Input / Source")
                        }
                    }
                }
            }
        }

        // D-Pad cluster if device supports directional navigation
        if (listOf("UP", "DOWN", "LEFT", "RIGHT", "OK").all { it in supportedActions }) {
            item {
                LuxuryCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RemoteCircleKey(Icons.Filled.KeyboardArrowUp, "Up", !isUnsupported) { fire(device, "UP") }
                        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            RemoteCircleKey(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Left", !isUnsupported) { fire(device, "LEFT") }
                            Surface(
                                onClick = { fire(device, "OK") },
                                enabled = !isUnsupported,
                                modifier = Modifier
                                    .size(72.dp)
                                    .testTag("remote_ok_button"),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("OK", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            RemoteCircleKey(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Right", !isUnsupported) { fire(device, "RIGHT") }
                        }
                        RemoteCircleKey(Icons.Filled.KeyboardArrowDown, "Down", !isUnsupported) { fire(device, "DOWN") }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            if ("BACK" in supportedActions) {
                                IconButton(onClick = { fire(device, "BACK") }, enabled = !isUnsupported) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                                }
                            }
                            if ("HOME" in supportedActions) {
                                IconButton(onClick = { fire(device, "HOME") }, enabled = !isUnsupported) {
                                    Icon(Icons.Filled.Home, "Home")
                                }
                            }
                            if ("PLAY_PAUSE" in supportedActions) {
                                IconButton(onClick = { fire(device, "PLAY_PAUSE") }, enabled = !isUnsupported) {
                                    Icon(Icons.Filled.PlayArrow, "Play / Pause")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Volume / Channel rockers
        if ("VOL_UP" in supportedActions || "CH_UP" in supportedActions) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if ("VOL_UP" in supportedActions) {
                        LuxuryCard(Modifier.weight(1f)) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("VOLUME", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                                    IconButton(onClick = { fire(device, "VOL_DOWN") }, enabled = !isUnsupported) {
                                        Icon(Icons.AutoMirrored.Filled.VolumeDown, "Volume Down")
                                    }
                                    if ("MUTE" in supportedActions) {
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
                    if ("CH_UP" in supportedActions) {
                        LuxuryCard(Modifier.weight(1f)) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("CHANNEL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

        // Windows PC Touchpad & Keyboard section
        if ("MOUSE_PAD" in supportedActions || "KEYBOARD_TEXT" in supportedActions) {
            item {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.TouchApp, null, tint = MaterialTheme.colorScheme.primary)
                            Text("PC Touchpad & Presentation", style = MaterialTheme.typography.titleMedium)
                        }
                        Surface(
                            onClick = { fire(device, "MOUSE_PAD", "TAP_CLICK") },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    "Authorized Touchpad Surface — Tap to click",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedTextField(
                            value = pcInputText,
                            onValueChange = { pcInputText = it },
                            placeholder = { Text("Send authorized text input to PC") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    if (pcInputText.isNotBlank()) {
                                        fire(device, "KEYBOARD_TEXT", pcInputText)
                                        pcInputText = ""
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("Send Text") }
                            OutlinedButton(
                                onClick = { fire(device, "SLIDE_PREV") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("Prev") }
                            OutlinedButton(
                                onClick = { fire(device, "SLIDE_NEXT") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("Next") }
                        }
                    }
                }
            }
        }

        // Dynamic grid of all remaining supported commands (zero fake buttons)
        item {
            Text("Supported Capability Actions", style = MaterialTheme.typography.titleMedium)
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                supportedActions.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { action ->
                            OutlinedButton(
                                onClick = { fire(device, action) },
                                enabled = !isUnsupported,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("cmd_btn_$action")
                            ) {
                                Text(
                                    text = action.replace("_", " "),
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
        item { Spacer(Modifier.height(16.dp)) }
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
                TextButton(onClick = { showCustomLayoutEditor = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun RemoteCircleKey(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(54.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}
