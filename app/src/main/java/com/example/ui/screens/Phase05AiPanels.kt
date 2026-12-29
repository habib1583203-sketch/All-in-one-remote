package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.PendingAiCommandConfirmation
import com.example.data.local.AutomationEntity
import com.example.data.local.DeviceEntity
import com.example.ui.components.LuxuryCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone

/** Device disambiguation card shown when an AI command matches multiple devices. */
@Composable
fun AiClarificationCard(
    candidates: List<DeviceEntity>,
    onSelectDevice: (String) -> Unit
) {
    LuxuryCard(
        highlightBorder = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_clarification_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = "Which device did you mean?",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = "Multiple devices matched your request. Nothing runs until you choose one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                candidates.forEach { d ->
                    FilterChip(
                        selected = false,
                        onClick = { onSelectDevice(d.id) },
                        label = { Text("${d.name} (${d.brand})") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ai_clarify_${d.id}")
                    )
                }
            }
        }
    }
}

/** Explicit user confirmation card enforced before AI sends any device command. */
@Composable
fun AiConfirmationCard(
    confirmation: PendingAiCommandConfirmation,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    LuxuryCard(
        highlightBorder = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_confirmation_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPillBadge(
                    label = if (confirmation.isSensitive) "Sensitive Action" else "Confirm Command",
                    tone = if (confirmation.isSensitive) StatusTone.ERROR else StatusTone.GOLD,
                    icon = Icons.Filled.Lock
                )
                StatusPillBadge(
                    label = confirmation.detectedLanguage.displayLabel,
                    tone = StatusTone.INFO
                )
            }
            Text(
                text = "${confirmation.deviceName} → ${confirmation.commandKey} ${confirmation.parameter}".trim(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = confirmation.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("ai_confirm_cancel_button")
                ) {
                    Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Cancel")
                }
                Button(
                    onClick = onConfirm,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("ai_confirm_execute_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Confirm")
                }
            }
        }
    }
}

/** Compact smart-automation & diagnostics strip embedded inside the existing AI tab. */
@Composable
fun AiRoutinesAndDiagnosticsPanel(
    automations: List<AutomationEntity>,
    activeRoutineProgress: String?,
    onRunDiagnostics: () -> Unit,
    onRunRoutine: (AutomationEntity) -> Unit,
    onToggleRoutine: (AutomationEntity) -> Unit,
    onCancelRoutine: () -> Unit
) {
    LuxuryCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_routines_panel")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Routines & Diagnostics",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                OutlinedButton(
                    onClick = onRunDiagnostics,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ai_diagnose_button")
                ) {
                    Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Diagnose")
                }
            }

            if (!activeRoutineProgress.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = activeRoutineProgress,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedButton(
                        onClick = onCancelRoutine,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ai_cancel_routine_button")
                    ) {
                        Text("Stop")
                    }
                }
            }

            if (automations.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    automations.take(4).forEach { auto ->
                        LuxuryCard(
                            modifier = Modifier.width(210.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = auto.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = auto.isEnabled,
                                        onCheckedChange = { onToggleRoutine(auto) }
                                    )
                                }
                                Text(
                                    text = if (auto.triggerType.equals("SCHEDULE", ignoreCase = true)) {
                                        "Schedule: ${auto.triggerDetail}"
                                    } else {
                                        "Manual • ${auto.lastRunStatus ?: "Ready"}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                OutlinedButton(
                                    onClick = { onRunRoutine(auto) },
                                    enabled = auto.isEnabled,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("ai_run_routine_${auto.id}")
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Review & Run")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
