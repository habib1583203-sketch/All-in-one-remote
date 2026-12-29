package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.data.local.TrustedSessionEntity
import com.example.experience.SceneValidator
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.LuxuryGoldHeroCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    onDeleteAutomation: (String) -> Unit,
    sessions: List<TrustedSessionEntity> = emptyList()
) {
    var showBuilder by remember { mutableStateOf(false) }
    var editingAutomation by remember { mutableStateOf<AutomationEntity?>(null) }
    val activeCount = automations.count { it.isEnabled }
    val pausedCount = automations.count { !it.isEnabled }
    val lastRun = runs.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ResponsiveContentSlot {
                SectionHeader(
                    title = "Automation Center",
                    subtitle = "Trigger → Conditions → Actions → Results",
                    actionLabel = "New Rule",
                    onAction = { showBuilder = true }
                )

                // Automation status & activity summary strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("automation_summary_strip"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPillBadge(
                        label = "$activeCount Active",
                        tone = if (activeCount > 0) StatusTone.SUCCESS else StatusTone.WARNING,
                        icon = Icons.Filled.CheckCircle
                    )
                    StatusPillBadge(
                        label = "$pausedCount Paused",
                        tone = if (pausedCount > 0) StatusTone.WARNING else StatusTone.INFO,
                        icon = Icons.Filled.PauseCircle
                    )
                    StatusPillBadge(
                        label = "${runs.size} Recorded Run(s)",
                        tone = StatusTone.INFO,
                        icon = Icons.Filled.History
                    )
                    lastRun?.let { lr ->
                        StatusPillBadge(
                            label = "Latest: ${lr.status}",
                            tone = runTone(lr.status)
                        )
                    }
                }

                // Quick Scenes Preset Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val quickScenes = listOf(
                        Triple("Good Morning", Icons.Filled.WbSunny, automations.firstOrNull { it.name.contains("Morning", true) }),
                        Triple("Good Night", Icons.Filled.NightsStay, automations.firstOrNull { it.name.contains("Night", true) }),
                        Triple("Movie Time", Icons.Filled.Movie, automations.firstOrNull { it.name.contains("Movie", true) }),
                        Triple("Away Mode", Icons.Filled.Lock, automations.firstOrNull { it.name.contains("Away", true) })
                    )
                    quickScenes.forEach { (title, icon, matched) ->
                        Surface(
                            onClick = {
                                if (matched != null) onRunAutomation(matched) else showBuilder = true
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GoldIconTile(icon = icon, size = 34.dp, iconSize = 18.dp, highlighted = matched?.isEnabled == true)
                                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // Visual pipeline flow guide card
                LuxuryGoldHeroCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val steps = listOf("Trigger", "Conditions", "Actions", "Results")
                        steps.forEachIndexed { idx, step ->
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = step,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            if (idx < steps.lastIndex) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        items(automations, key = { it.id }) { auto ->
            val actionCount = auto.actionsSpec.split("|").count { it.isNotBlank() }
            ResponsiveContentSlot {
                LuxuryCard(highlightBorder = auto.isEnabled) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GoldIconTile(
                                    icon = when {
                                        auto.name.contains("Movie", true) -> Icons.Filled.Movie
                                        auto.name.contains("Night", true) -> Icons.Filled.NightsStay
                                        auto.name.contains("Morning", true) -> Icons.Filled.WbSunny
                                        auto.name.contains("Away", true) -> Icons.Filled.Lock
                                        else -> Icons.Filled.Bolt
                                    },
                                    highlighted = auto.isEnabled
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(auto.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(auto.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { editingAutomation = auto },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("edit_auto_${auto.id}")
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit ${auto.name}", tint = MaterialTheme.colorScheme.primary)
                                }
                                Switch(
                                    checked = auto.isEnabled,
                                    onCheckedChange = { onToggleAutomation(auto) },
                                    modifier = Modifier.testTag("toggle_auto_${auto.id}")
                                )
                            }
                        }

                        // Explicit status & execution metadata pills
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPillBadge(
                                label = if (auto.isEnabled) "Enabled" else "Paused",
                                tone = if (auto.isEnabled) StatusTone.SUCCESS else StatusTone.WARNING,
                                icon = if (auto.isEnabled) Icons.Filled.CheckCircle else Icons.Filled.PauseCircle
                            )
                            StatusPillBadge(
                                label = "${auto.executionMode.lowercase().replaceFirstChar { it.uppercase() }} • $actionCount action(s)",
                                tone = StatusTone.GOLD
                            )
                            auto.lastRunStatus?.let { st ->
                                StatusPillBadge(
                                    label = "Last Run: $st",
                                    tone = runTone(st)
                                )
                            } ?: StatusPillBadge(
                                label = "Not Run Yet",
                                tone = StatusTone.INFO
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Phase 08: Real pre-flight validation for device availability, pairing, and confirmation
                        val sceneValidation = remember(auto, devices, sessions) {
                            SceneValidator.validateScene(auto, devices, sessions)
                        }
                        Phase08SceneValidationStrip(validation = sceneValidation)

                        // Readable pipeline details
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Trigger: ${auto.triggerType} — ${auto.triggerDetail}", style = MaterialTheme.typography.bodySmall)
                            Text("Conditions: ${auto.conditionDetail}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            auto.lastRunAt?.let { ts ->
                                Text(
                                    "Last executed: ${formatAutomationTime(ts)} • Delay ${auto.delaySeconds}s",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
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
                    }
                }
            }
        }

        // Execution History
        item {
            ResponsiveContentSlot {
                SectionHeader(title = "Execution History", subtitle = "Failure-isolated per-device results (${runs.size})")
                if (runs.isEmpty()) {
                    LuxuryCard {
                        Text(
                            "No automation runs recorded yet. Tap Run Now on any preset scene above to verify per-device validation results.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }
        if (runs.isNotEmpty()) {
            items(runs.take(15), key = { it.id }) { run ->
                ResponsiveContentSlot {
                    LuxuryCard {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(run.automationName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Completed ${formatAutomationTime(run.finishedAt)} • ${(run.finishedAt - run.startedAt).coerceAtLeast(0L)}ms",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPillBadge(label = run.status, tone = runTone(run.status))
                            }
                            Text(run.resultsSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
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
        val selectedDevId = devices.firstOrNull()?.id.orEmpty()
        var actionText by remember { mutableStateOf("POWER:ON") }

        AlertDialog(
            onDismissRequest = { showBuilder = false },
            title = { Text("Visual Automation Builder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Scene / Rule Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("TRIGGER", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("TIME", "DEVICE_STATE", "MANUAL").forEach { t ->
                            FilterChip(
                                selected = triggerType == t,
                                onClick = { triggerType = t },
                                label = { Text(t.take(6)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    OutlinedTextField(value = triggerDetail, onValueChange = { triggerDetail = it }, label = { Text("Schedule / Condition Trigger") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Icon(Icons.Filled.ArrowDownward, null, modifier = Modifier.size(16.dp).align(Alignment.CenterHorizontally), tint = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(value = conditionDetail, onValueChange = { conditionDetail = it }, label = { Text("Conditions") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Icon(Icons.Filled.ArrowDownward, null, modifier = Modifier.size(16.dp).align(Alignment.CenterHorizontally), tint = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = mode == "SEQUENTIAL", onClick = { mode = "SEQUENTIAL" }, label = { Text("Sequential") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = mode == "PARALLEL", onClick = { mode = "PARALLEL" }, label = { Text("Parallel") }, modifier = Modifier.heightIn(min = 48.dp))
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

    editingAutomation?.let { target ->
        var editName by remember(target.id) { mutableStateOf(target.name) }
        var editTrigger by remember(target.id) { mutableStateOf(target.triggerDetail) }
        var editCondition by remember(target.id) { mutableStateOf(target.conditionDetail) }
        var editActions by remember(target.id) { mutableStateOf(target.actionsSpec) }
        AlertDialog(
            onDismissRequest = { editingAutomation = null },
            title = { Text("Edit Automation Rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("Rule Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editTrigger, onValueChange = { editTrigger = it }, label = { Text("Trigger") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editCondition, onValueChange = { editCondition = it }, label = { Text("Conditions") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editActions, onValueChange = { editActions = it }, label = { Text("Actions Spec") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveAutomation(
                            target.copy(
                                name = editName.trim().ifBlank { target.name },
                                triggerDetail = editTrigger.trim().ifBlank { target.triggerDetail },
                                conditionDetail = editCondition.trim().ifBlank { target.conditionDetail },
                                actionsSpec = editActions.trim().ifBlank { target.actionsSpec }
                            )
                        )
                        editingAutomation = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingAutomation = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        )
    }
}

private fun runTone(status: String): StatusTone = when (status) {
    "COMPLETED" -> StatusTone.SUCCESS
    "PARTIAL_FAILURE" -> StatusTone.WARNING
    else -> StatusTone.ERROR
}

private fun formatAutomationTime(millis: Long): String = runCatching {
    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(millis))
}.getOrDefault("Recently")
