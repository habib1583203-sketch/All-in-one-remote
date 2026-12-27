package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AutomationEntity
import com.example.data.local.AutomationRunEntity
import com.example.data.local.DeviceEntity
import com.example.ui.components.LuxuryCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import java.util.UUID

@Composable
fun AutomationScreen(
    homeId: String,
    devices: List<DeviceEntity>,
    automations: List<AutomationEntity>,
    runs: List<AutomationRunEntity>,
    onRunAutomation: (AutomationEntity) -> Unit,
    onToggleAutomation: (AutomationEntity) -> Unit,
    onSaveAutomation: (AutomationEntity) -> Unit,
    onDeleteAutomation: (String) -> Unit
) {
    var showBuilder by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Automation Center",
                subtitle = "TRIGGER → CONDITIONS → ACTIONS → RESULTS",
                actionLabel = "New Rule",
                onAction = { showBuilder = true }
            )
        }

        // Visual flow guide card
        item {
            LuxuryCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("TRIGGER", "CONDITIONS", "ACTIONS", "RESULTS").forEach { step ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = step,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        items(automations, key = { it.id }) { auto ->
            LuxuryCard(highlightBorder = auto.isEnabled) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Bolt, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text(auto.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Text(auto.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = auto.isEnabled,
                            onCheckedChange = { onToggleAutomation(auto) },
                            modifier = Modifier.testTag("toggle_auto_${auto.id}")
                        )
                    }

                    // Pipeline visualization
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Trigger: ${auto.triggerType} — ${auto.triggerDetail}", style = MaterialTheme.typography.labelSmall)
                        Text("Conditions: ${auto.conditionDetail}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "Execution: ${auto.executionMode} • Delay ${auto.delaySeconds}s • ${auto.actionsSpec.split("|").size} action(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onRunAutomation(auto) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("run_auto_${auto.id}")
                        ) {
                            Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Run Now")
                        }
                        if (!auto.isPreset) {
                            IconButton(onClick = { onDeleteAutomation(auto.id) }) {
                                Icon(Icons.Filled.DeleteOutline, "Delete automation")
                            }
                        }
                    }
                    auto.lastRunStatus?.let { st ->
                        Text(
                            "Last Run: $st",
                            style = MaterialTheme.typography.labelSmall,
                            color = when (st) {
                                "COMPLETED" -> StatusEmerald
                                "PARTIAL_FAILURE" -> StatusAmber
                                else -> StatusCrimson
                            }
                        )
                    }
                }
            }
        }

        // Execution History
        item {
            SectionHeader(title = "Execution History", subtitle = "Failure-isolated per-device results")
        }
        if (runs.isEmpty()) {
            item {
                LuxuryCard {
                    Text(
                        "No automation runs recorded yet. Tap Run Now on any preset scene above to verify per-device validation results.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(runs.take(15), key = { it.id }) { run ->
                LuxuryCard {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(run.automationName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                run.status,
                                style = MaterialTheme.typography.labelSmall,
                                color = when (run.status) {
                                    "COMPLETED" -> StatusEmerald
                                    "PARTIAL_FAILURE" -> StatusAmber
                                    else -> StatusCrimson
                                }
                            )
                        }
                        Text(run.resultsSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showBuilder) {
        var name by remember { mutableStateOf("") }
        var triggerType by remember { mutableStateOf("TIME") }
        var triggerDetail by remember { mutableStateOf("Daily at 20:00") }
        var conditionDetail by remember { mutableStateOf("Device paired & authorized") }
        var mode by remember { mutableStateOf("SEQUENTIAL") }
        var selectedDevId by remember { mutableStateOf(devices.firstOrNull()?.id.orEmpty()) }
        var actionText by remember { mutableStateOf("POWER:ON") }

        AlertDialog(
            onDismissRequest = { showBuilder = false },
            title = { Text("Visual Automation Builder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Scene / Rule Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("TRIGGER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("TIME", "DEVICE_STATE", "MANUAL").forEach { t ->
                            FilterChip(selected = triggerType == t, onClick = { triggerType = t }, label = { Text(t.take(6)) })
                        }
                    }
                    OutlinedTextField(value = triggerDetail, onValueChange = { triggerDetail = it }, label = { Text("Schedule / Condition Trigger") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Icon(Icons.Filled.ArrowDownward, null, modifier = Modifier.size(16.dp).align(Alignment.CenterHorizontally), tint = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(value = conditionDetail, onValueChange = { conditionDetail = it }, label = { Text("Conditions") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Icon(Icons.Filled.ArrowDownward, null, modifier = Modifier.size(16.dp).align(Alignment.CenterHorizontally), tint = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = mode == "SEQUENTIAL", onClick = { mode = "SEQUENTIAL" }, label = { Text("Sequential") })
                        FilterChip(selected = mode == "PARALLEL", onClick = { mode = "PARALLEL" }, label = { Text("Parallel") })
                    }
                    OutlinedTextField(value = actionText, onValueChange = { actionText = it }, label = { Text("Action:PARAM (e.g., POWER:ON)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank() && selectedDevId.isNotBlank()) {
                            onSaveAutomation(
                                AutomationEntity(
                                    id = "auto_${UUID.randomUUID().toString().take(8)}",
                                    homeId = homeId,
                                    name = name.trim(),
                                    description = "Custom visual automation rule",
                                    triggerType = triggerType,
                                    triggerDetail = triggerDetail,
                                    conditionDetail = conditionDetail,
                                    actionsSpec = "$selectedDevId:${actionText.trim().uppercase()}",
                                    executionMode = mode,
                                    delaySeconds = if (mode == "SEQUENTIAL") 1 else 0,
                                    isEnabled = true,
                                    isPreset = false
                                )
                            )
                            showBuilder = false
                        }
                    },
                    enabled = name.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save Rule")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBuilder = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        )
    }
}
