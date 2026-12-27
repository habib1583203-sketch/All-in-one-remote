package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ai.VoiceUiState
import com.example.data.local.AppSettings
import com.example.data.model.HardwareCapabilities
import com.example.data.model.PlannedCommand
import com.example.ui.components.LuxuryCard
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.viewmodel.AiUiState

@Composable
fun AiVoiceScreen(
    settings: AppSettings,
    hardware: HardwareCapabilities,
    aiState: AiUiState,
    useOfflineMode: Boolean,
    voiceState: VoiceUiState,
    onToggleOfflineMode: (Boolean) -> Unit,
    onSubmitPrompt: (String, Boolean) -> Unit,
    onFallbackOffline: (String) -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onExecutePlanned: (PlannedCommand) -> Unit
) {
    val context = LocalContext.current
    var prompt by remember { mutableStateOf("") }
    var requestPlanMode by remember { mutableStateOf(true) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartVoice()
    }

    val quickPrompts = listOf(
        "Movie time",
        "Sleep mode",
        "Turn off living room light",
        "Lock PC",
        "Check TV IR troubleshooting",
        "ٹی وی خاموش کرو"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            LuxuryCard(highlightBorder = !useOfflineMode && hardware.isOnline) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                if (useOfflineMode || !hardware.isOnline) Icons.Filled.WifiOff else Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text("AI & Offline Intelligence", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (useOfflineMode || !hardware.isOnline || settings.offlineMode)
                                        "Local Offline Engine (zero quota required)"
                                    else "Gemini via Firebase AI Logic (no API key in APK)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = !useOfflineMode,
                            onCheckedChange = { onToggleOfflineMode(!it) },
                            modifier = Modifier.testTag("ai_mode_switch")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = requestPlanMode,
                            onClick = { requestPlanMode = true },
                            label = { Text("Command Plan (JSON)") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = !requestPlanMode,
                            onClick = { requestPlanMode = false },
                            label = { Text("Setup / Troubleshoot") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    Text(
                        "Safety rule: AI can only propose commands. Permissions, compatibility checks, and 2-step sensitive confirmations are enforced by the Central Remote Engine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Push-to-talk consent-gated Voice Card
        item {
            AnimatedVisibility(visible = voiceState.isListening || voiceState.partialText.isNotBlank() || voiceState.errorMessage != null) {
                LuxuryCard(highlightBorder = voiceState.isListening) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (voiceState.isListening) "Listening (push-to-talk active)…" else "Voice Status",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (voiceState.isListening) StatusEmerald else StatusAmber
                            )
                            IconButton(onClick = onStopVoice) {
                                Icon(Icons.Filled.Close, "Cancel voice listening")
                            }
                        }
                        if (voiceState.partialText.isNotBlank()) {
                            Text(voiceState.partialText, style = MaterialTheme.typography.bodyMedium)
                        }
                        voiceState.errorMessage?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // Prompt Input + Voice Push-to-Talk
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    placeholder = { Text("Ask in English, اردو, or پښتو…") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_prompt_input"),
                    shape = RoundedCornerShape(14.dp)
                )
                Surface(
                    onClick = {
                        if (voiceState.isListening) {
                            onStopVoice()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) onStartVoice() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = if (voiceState.isListening) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("ai_voice_button")
                ) {
                    Icon(
                        if (voiceState.isListening) Icons.Filled.Close else Icons.Filled.Mic,
                        contentDescription = if (voiceState.isListening) "Stop listening" else "Push to talk",
                        tint = if (voiceState.isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                Surface(
                    onClick = {
                        if (prompt.isNotBlank()) onSubmitPrompt(prompt, requestPlanMode)
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("ai_send_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send prompt",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // Quick prompts
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickPrompts.forEach { q ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            prompt = q
                            onSubmitPrompt(q, requestPlanMode)
                        },
                        label = { Text(q) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        // AI Result Area
        when (aiState) {
            is AiUiState.Idle -> item {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Ready for Commands & Troubleshooting", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Try \"Movie time\" or \"Lock PC\" to preview validated command plans, or toggle Troubleshooting to ask Gemini about IR bridges, mDNS, or Windows Receiver setup.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            is AiUiState.Loading -> item {
                LuxuryCard {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        Text("Analyzing devices & permissions…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            is AiUiState.Streaming -> item {
                LuxuryCard(highlightBorder = true) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(aiState.model, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(aiState.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            is AiUiState.Error -> item {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("AI Unavailable", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                        Text(aiState.message, style = MaterialTheme.typography.bodySmall)
                        if (aiState.canFallbackOffline && prompt.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onFallbackOffline(prompt) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.WifiOff, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Run with Local Offline Engine")
                            }
                        }
                    }
                }
            }
            is AiUiState.Success -> {
                item {
                    LuxuryCard(highlightBorder = true) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(999.dp)) {
                                Text(
                                    text = "Model: ${aiState.model}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Text(aiState.text, style = MaterialTheme.typography.bodyMedium)
                            aiState.plan?.troubleshootingTip?.let {
                                Text("Tip: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                val planned = aiState.plan?.commands.orEmpty()
                if (planned.isNotEmpty()) {
                    item {
                        Text("Proposed Commands (Review Before Running)", style = MaterialTheme.typography.titleMedium)
                    }
                    items(planned) { cmd ->
                        LuxuryCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("${cmd.targetDeviceName} → ${cmd.action}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        if (cmd.isSensitive) {
                                            Icon(Icons.Filled.Lock, "Sensitive", tint = StatusAmber, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                    if (cmd.parameter.isNotBlank()) {
                                        Text("Param: ${cmd.parameter}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    if (cmd.rationale.isNotBlank()) {
                                        Text(cmd.rationale, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = { onExecutePlanned(cmd) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Run")
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
