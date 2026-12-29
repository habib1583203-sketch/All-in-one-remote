package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.remote.CommandMappings
import com.example.remote.SmartHomeSubtype
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone

/**
 * Dedicated Phase 03 TV Remote Control Surface (Smart TV, Android TV, Samsung, LG, TV Box).
 */
@Composable
fun TvRemotePanel(
    brandHint: String,
    actions: List<String>,
    enabled: Boolean,
    onFire: (String, String) -> Unit
) {
    LuxuryCard(modifier = Modifier.testTag("adaptive_panel_tv")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GoldIconTile(icon = Icons.Filled.Tv, contentDescription = "TV Remote")
                Column(Modifier.weight(1f)) {
                    Text("TV Remote", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        brandHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (listOf("UP", "DOWN", "LEFT", "RIGHT", "OK").all { it in actions }) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RemoteCircleKey(Icons.Filled.KeyboardArrowUp, "Up", enabled) { onFire("UP", "") }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RemoteCircleKey(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Left", enabled) { onFire("LEFT", "") }
                            Surface(
                                onClick = { onFire("OK", "") },
                                enabled = enabled,
                                modifier = Modifier
                                    .size(74.dp)
                                    .testTag("remote_ok_button"),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                border = BorderStroke(2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)),
                                shadowElevation = 4.dp
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        "OK",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                            RemoteCircleKey(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Right", enabled) { onFire("RIGHT", "") }
                        }
                        RemoteCircleKey(Icons.Filled.KeyboardArrowDown, "Down", enabled) { onFire("DOWN", "") }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    if ("BACK" in actions) {
                        IconButton(
                            onClick = { onFire("BACK", "") },
                            enabled = enabled,
                            modifier = Modifier.testTag("tv_back_button")
                        ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    }
                    if ("HOME" in actions) {
                        IconButton(
                            onClick = { onFire("HOME", "") },
                            enabled = enabled,
                            modifier = Modifier.testTag("tv_home_button")
                        ) { Icon(Icons.Filled.Home, "Home", tint = MaterialTheme.colorScheme.primary) }
                    }
                    if ("MENU" in actions) {
                        IconButton(
                            onClick = { onFire("MENU", "") },
                            enabled = enabled,
                            modifier = Modifier.testTag("tv_menu_button")
                        ) { Icon(Icons.Filled.Menu, "Menu") }
                    }
                    if ("PLAY_PAUSE" in actions) {
                        IconButton(
                            onClick = { onFire("PLAY_PAUSE", "") },
                            enabled = enabled,
                            modifier = Modifier.testTag("tv_play_pause_button")
                        ) { Icon(Icons.Filled.PlayArrow, "Play / Pause", tint = MaterialTheme.colorScheme.primary) }
                    }
                }
            }
        }
    }
}

/**
 * Dedicated Phase 03 Air Conditioner (AC) Remote Control Surface.
 */
@Composable
fun AcRemotePanel(
    actions: List<String>,
    enabled: Boolean,
    onFire: (String, String) -> Unit
) {
    var targetTempC by remember { mutableIntStateOf(CommandMappings.AC_DEFAULT_TEMP_C) }

    LuxuryCard(modifier = Modifier.testTag("adaptive_panel_ac")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GoldIconTile(icon = Icons.Filled.AcUnit, contentDescription = "AC Remote")
                Column(Modifier.weight(1f)) {
                    Text("AC Remote", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Verified IR profiles / documented climate APIs only",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if ("TEMP_UP" in actions || "TEMP_DOWN" in actions) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(
                        1.25.dp,
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                            )
                        )
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${targetTempC}°C",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if ("TEMP_DOWN" in actions) {
                                OutlinedButton(
                                    onClick = {
                                        targetTempC = CommandMappings.clampAcTemperature(targetTempC - 1)
                                        onFire("TEMP_DOWN", "${targetTempC}C")
                                    },
                                    enabled = enabled,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("ac_temp_down")
                                ) {
                                    Icon(Icons.Filled.Remove, null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Temp -")
                                }
                            }
                            if ("TEMP_UP" in actions) {
                                OutlinedButton(
                                    onClick = {
                                        targetTempC = CommandMappings.clampAcTemperature(targetTempC + 1)
                                        onFire("TEMP_UP", "${targetTempC}C")
                                    },
                                    enabled = enabled,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("ac_temp_up")
                                ) {
                                    Icon(Icons.Filled.Add, null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Temp +")
                                }
                            }
                        }
                    }
                }
            }

            val modes = listOf(
                "MODE_COOL" to "Cool",
                "MODE_HEAT" to "Heat",
                "MODE_AUTO" to "Auto",
                "MODE_DRY" to "Dry"
            ).filter { it.first in actions }
            if (modes.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    modes.forEach { (cmd, label) ->
                        FilterChip(
                            selected = false,
                            onClick = { onFire(cmd, label.uppercase()) },
                            enabled = enabled,
                            label = { Text(label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("ac_mode_${cmd.lowercase()}")
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if ("FAN_SPEED" in actions) {
                    OutlinedButton(
                        onClick = { onFire("FAN_SPEED", "CYCLE") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Fan", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                if ("SWING" in actions) {
                    OutlinedButton(
                        onClick = { onFire("SWING", "TOGGLE") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Swing", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                if ("TURBO" in actions) {
                    OutlinedButton(
                        onClick = { onFire("TURBO", "TOGGLE") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Turbo", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }

            if ("SLEEP" in actions || "TIMER" in actions) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if ("SLEEP" in actions) {
                        OutlinedButton(
                            onClick = { onFire("SLEEP", "TOGGLE") },
                            enabled = enabled,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ac_sleep_button")
                        ) {
                            Icon(Icons.Filled.Bedtime, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sleep")
                        }
                    }
                    if ("TIMER" in actions) {
                        OutlinedButton(
                            onClick = { onFire("TIMER", "CYCLE") },
                            enabled = enabled,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("ac_timer_button")
                        ) { Text("Timer") }
                    }
                }
            }
        }
    }
}

/**
 * Dedicated Phase 03 Fan Remote Control Surface with honest non-smart fan disclosure.
 */
@Composable
fun FanRemotePanel(
    actions: List<String>,
    enabled: Boolean,
    onFire: (String, String) -> Unit
) {
    LuxuryCard(modifier = Modifier.testTag("adaptive_panel_fan")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GoldIconTile(icon = Icons.Filled.Air, contentDescription = "Fan Remote")
                Column {
                    Text("Fan Remote", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Tactile speed & oscillation controls",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if ("FAN_SPEED" in actions) {
                Text("Speed Control", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("1" to "Low", "2" to "Med", "3" to "High").forEach { (level, label) ->
                        OutlinedButton(
                            onClick = { onFire("FAN_SPEED", level) },
                            enabled = enabled,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("fan_speed_$level")
                        ) { Text(label, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if ("SWING" in actions) {
                    OutlinedButton(
                        onClick = { onFire("SWING", "TOGGLE") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Oscillate", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                if ("TIMER" in actions) {
                    OutlinedButton(
                        onClick = { onFire("TIMER", "CYCLE") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Timer", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            if ("MODE_CYCLE" in actions || "LIGHT_TOGGLE" in actions) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if ("MODE_CYCLE" in actions) {
                        OutlinedButton(
                            onClick = { onFire("MODE_CYCLE", "CYCLE") },
                            enabled = enabled,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("fan_mode_button")
                        ) { Text("Mode") }
                    }
                    if ("LIGHT_TOGGLE" in actions) {
                        OutlinedButton(
                            onClick = { onFire("LIGHT_TOGGLE", "TOGGLE") },
                            enabled = enabled,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Light") }
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().testTag("fan_non_smart_notice")
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = "Compatibility note",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        CommandMappings.NON_SMART_FAN_WARNING,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Dedicated Phase 03 PC / Laptop Remote Control Surface (Windows Receiver).
 * Requires explicit pairing, authorization, and encrypted wss:// session.
 */
@Composable
fun PcRemotePanel(
    actions: List<String>,
    enabled: Boolean,
    isAuthorizedSession: Boolean,
    pcInputText: String,
    onInputChange: (String) -> Unit,
    onFire: (String, String) -> Unit
) {
    LuxuryCard(modifier = Modifier.testTag("adaptive_panel_pc")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    GoldIconTile(icon = Icons.Filled.TouchApp, contentDescription = "PC Receiver")
                    Column {
                        Text("PC / Windows Receiver", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            if (isAuthorizedSession) "Encrypted wss:// + HMAC-SHA256 active"
                            else "Requires pairing & authorization on Windows Receiver",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isAuthorizedSession) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPillBadge(
                    label = if (isAuthorizedSession) "Screen: Authorized" else "Screen: Locked",
                    tone = if (isAuthorizedSession) StatusTone.SUCCESS else StatusTone.WARNING,
                    modifier = Modifier.testTag("pc_screen_status_chip")
                )
            }

            if (listOf("PREV", "PLAY_PAUSE", "NEXT").any { it in actions }) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    if ("PREV" in actions) {
                        IconButton(onClick = { onFire("PREV", "") }, enabled = enabled) {
                            Icon(Icons.Filled.SkipPrevious, "Previous Track")
                        }
                    }
                    if ("PLAY_PAUSE" in actions) {
                        RemoteCircleKey(Icons.Filled.PlayArrow, "Play / Pause", enabled) {
                            onFire("PLAY_PAUSE", "")
                        }
                    }
                    if ("NEXT" in actions) {
                        IconButton(onClick = { onFire("NEXT", "") }, enabled = enabled) {
                            Icon(Icons.Filled.SkipNext, "Next Track")
                        }
                    }
                }
            }

            if ("MOUSE_PAD" in actions) {
                Surface(
                    onClick = { onFire("MOUSE_PAD", "TAP_CLICK") },
                    enabled = enabled,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(114.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Filled.TouchApp, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                            Text(
                                "Authorized Touchpad — Tap to click",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if ("KEYBOARD_TEXT" in actions) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = pcInputText,
                        onValueChange = onInputChange,
                        placeholder = { Text("Send authorized keyboard input") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (pcInputText.isNotBlank()) {
                                onFire("KEYBOARD_TEXT", pcInputText)
                                onInputChange("")
                            }
                        },
                        enabled = enabled,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Send") }
                }
            }

            if (listOf("SLIDE_PREV", "SLIDE_NEXT", "SLIDE_START", "SLIDE_END").any { it in actions }) {
                Text("Presentation Controls", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if ("SLIDE_START" in actions) {
                        OutlinedButton(
                            onClick = { onFire("SLIDE_START", "") },
                            enabled = enabled,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("pc_slide_start_button")
                        ) { Text("Start") }
                    }
                    if ("SLIDE_PREV" in actions) {
                        OutlinedButton(
                            onClick = { onFire("SLIDE_PREV", "") },
                            enabled = enabled,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Prev Slide") }
                    }
                    if ("SLIDE_NEXT" in actions) {
                        OutlinedButton(
                            onClick = { onFire("SLIDE_NEXT", "") },
                            enabled = enabled,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Next Slide") }
                    }
                    if ("SLIDE_END" in actions) {
                        OutlinedButton(
                            onClick = { onFire("SLIDE_END", "") },
                            enabled = enabled,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("pc_slide_end_button")
                        ) { Text("End") }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if ("FILE_SEND" in actions) {
                    OutlinedButton(
                        onClick = { onFire("FILE_SEND", "REQUEST_APPROVED_TRANSFER") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("pc_file_transfer_button")
                    ) {
                        Icon(Icons.Filled.UploadFile, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Send File", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if ("LOCK_PC" in actions) {
                    OutlinedButton(
                        onClick = { onFire("LOCK_PC", "") },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Lock, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Lock PC", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/**
 * Dedicated Phase 03 Smart Home Remote Control Surface (Bulbs, Plugs, Switches, Speakers, Sensors, IoT).
 * Renders strictly verified capabilities only.
 */
@Composable
fun SmartHomeRemotePanel(
    subtype: SmartHomeSubtype,
    actions: List<String>,
    enabled: Boolean,
    onFire: (String, String) -> Unit
) {
    val icon = when (subtype) {
        SmartHomeSubtype.BULB -> Icons.Filled.Lightbulb
        SmartHomeSubtype.SPEAKER -> Icons.Filled.Speaker
        SmartHomeSubtype.SENSOR -> Icons.Filled.Sensors
        SmartHomeSubtype.PLUG, SmartHomeSubtype.SWITCH -> Icons.Filled.ToggleOn
        SmartHomeSubtype.IOT -> Icons.Filled.PowerSettingsNew
    }
    val tag = when (subtype) {
        SmartHomeSubtype.BULB -> "adaptive_panel_light"
        SmartHomeSubtype.SPEAKER -> "adaptive_panel_speaker"
        else -> "adaptive_panel_smart_home"
    }

    LuxuryCard(modifier = Modifier.testTag(tag)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GoldIconTile(icon = icon, contentDescription = subtype.displayName)
                Column {
                    Text(subtype.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Showing verified capabilities only",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (subtype == SmartHomeSubtype.BULB) {
                if ("BRIGHTNESS_DOWN" in actions || "BRIGHTNESS_UP" in actions) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if ("BRIGHTNESS_DOWN" in actions) {
                            OutlinedButton(
                                onClick = { onFire("BRIGHTNESS_DOWN", "-10") },
                                enabled = enabled,
                                modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                            ) {
                                Icon(Icons.Filled.Remove, null)
                                Spacer(Modifier.width(4.dp))
                                Text("Dimmer")
                            }
                        }
                        if ("BRIGHTNESS_UP" in actions) {
                            OutlinedButton(
                                onClick = { onFire("BRIGHTNESS_UP", "+10") },
                                enabled = enabled,
                                modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                            ) {
                                Icon(Icons.Filled.Add, null)
                                Spacer(Modifier.width(4.dp))
                                Text("Brighter")
                            }
                        }
                    }
                }
                if ("COLOR_TEMP" in actions) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("WARM" to "Warm", "NEUTRAL" to "Neutral", "COOL" to "Cool").forEach { (param, label) ->
                            FilterChip(
                                selected = false,
                                onClick = { onFire("COLOR_TEMP", param) },
                                enabled = enabled,
                                label = { Text(label) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            if (subtype == SmartHomeSubtype.SPEAKER) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    if ("PREV" in actions) {
                        IconButton(onClick = { onFire("PREV", "") }, enabled = enabled) {
                            Icon(Icons.Filled.SkipPrevious, "Previous Track")
                        }
                    }
                    if ("PLAY_PAUSE" in actions) {
                        RemoteCircleKey(Icons.Filled.PlayArrow, "Play / Pause", enabled) {
                            onFire("PLAY_PAUSE", "")
                        }
                    }
                    if ("NEXT" in actions) {
                        IconButton(onClick = { onFire("NEXT", "") }, enabled = enabled) {
                            Icon(Icons.Filled.SkipNext, "Next Track")
                        }
                    }
                }
                if ("VOL_UP" in actions || "VOL_DOWN" in actions) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        if ("VOL_DOWN" in actions) {
                            IconButton(onClick = { onFire("VOL_DOWN", "") }, enabled = enabled) {
                                Icon(Icons.AutoMirrored.Filled.VolumeDown, "Volume Down")
                            }
                        }
                        if ("MUTE" in actions) {
                            IconButton(onClick = { onFire("MUTE", "") }, enabled = enabled) {
                                Icon(Icons.AutoMirrored.Filled.VolumeMute, "Mute")
                            }
                        }
                        if ("VOL_UP" in actions) {
                            IconButton(onClick = { onFire("VOL_UP", "") }, enabled = enabled) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, "Volume Up")
                            }
                        }
                    }
                }
            }

            if (subtype == SmartHomeSubtype.SENSOR || "STATUS_READ" in actions && actions.size == 1) {
                OutlinedButton(
                    onClick = { onFire("STATUS_READ", "") },
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Sensors, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Read Verified Status")
                }
            } else if (subtype == SmartHomeSubtype.PLUG || subtype == SmartHomeSubtype.SWITCH || subtype == SmartHomeSubtype.IOT) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if ("TIMER" in actions) {
                        OutlinedButton(
                            onClick = { onFire("TIMER", "CYCLE") },
                            enabled = enabled,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Timer") }
                    }
                    if ("STATUS_READ" in actions) {
                        OutlinedButton(
                            onClick = { onFire("STATUS_READ", "") },
                            enabled = enabled,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Read Status") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RemoteCircleKey(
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}
