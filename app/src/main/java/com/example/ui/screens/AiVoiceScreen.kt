package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ai.AiErrorCategory
import com.example.ai.PendingAiCommandConfirmation
import com.example.ai.VoiceUiState
import com.example.data.local.AppSettings
import com.example.data.local.AutomationEntity
import com.example.data.local.DeviceEntity
import com.example.data.model.ChatAttachment
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRole
import com.example.data.model.HardwareCapabilities
import com.example.data.model.PlannedCommand
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.LuxuryGoldHeroCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.statusColors
import com.example.ui.viewmodel.AiUiState

@Composable
fun AiVoiceScreen(
    settings: AppSettings,
    hardware: HardwareCapabilities,
    aiState: AiUiState,
    useOfflineMode: Boolean,
    voiceState: VoiceUiState,
    chatMessages: List<ChatMessage> = emptyList(),
    pendingAttachment: ChatAttachment? = null,
    isCompactOverlay: Boolean = false,
    onToggleOfflineMode: (Boolean) -> Unit,
    onSubmitPrompt: (String, Boolean) -> Unit,
    onFallbackOffline: (String) -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onExecutePlanned: (PlannedCommand) -> Unit,
    onAttachImageUri: (Uri) -> Unit = {},
    onClearAttachment: () -> Unit = {},
    onClearChat: () -> Unit = {},
    onSpeakText: (String) -> Unit = {},
    aiErrorCategory: AiErrorCategory? = null,
    clarificationCandidates: List<DeviceEntity> = emptyList(),
    pendingAiConfirmation: PendingAiCommandConfirmation? = null,
    automations: List<AutomationEntity> = emptyList(),
    activeRoutineProgress: String? = null,
    onSelectClarificationDevice: (String) -> Unit = {},
    onConfirmAiCommand: () -> Unit = {},
    onDismissAiCommand: () -> Unit = {},
    onRunDiagnostics: () -> Unit = {},
    onRunRoutine: (AutomationEntity) -> Unit = {},
    onToggleRoutine: (AutomationEntity) -> Unit = {},
    onCancelRoutine: () -> Unit = {},
    onVoicePermissionDenied: () -> Unit = {},
    onCancelAllVoice: () -> Unit = {},
    onExpand: (() -> Unit)? = null,
    onMinimize: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val sc = MaterialTheme.statusColors
    var prompt by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartVoice() else onVoicePermissionDenied()
    }

    // Zero-permission Android Photo Picker for Gemini multimodal image understanding
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAttachImageUri(uri)
    }

    LaunchedEffect(chatMessages.size, chatMessages.lastOrNull()?.text?.length) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.lastIndex)
        }
    }

    val quickPrompts = listOf(
        "Turn on TV",
        "Set AC temperature",
        "Find nearby devices",
        "Show connected devices",
        "Scan my Wi-Fi",
        "Troubleshoot connections",
        "Movie time",
        "TV band karo",
        "ٹی وی خاموش کرو",
        "غږ لوړ کړه"
    )

    val cloudSelectable = settings.aiEnabled && !settings.offlineMode && !useOfflineMode
    val geminiAvailable = settings.aiEnabled && !settings.offlineMode && hardware.isOnline
    val activeProviderLabel = when {
        !settings.aiEnabled -> "Gemini Disabled (Local Engine)"
        settings.offlineMode || useOfflineMode -> "Local Offline Engine"
        !hardware.isOnline -> "Offline Fallback (No Network)"
        else -> "Gemini Cloud AI (Firebase)"
    }
    val activeProviderTone = when {
        cloudSelectable && hardware.isOnline -> StatusTone.SUCCESS
        useOfflineMode || settings.offlineMode -> StatusTone.INFO
        else -> StatusTone.WARNING
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag(if (isCompactOverlay) "ai_chat_compact" else "ai_chat_fullscreen")
    ) {
        // Header Bar (compact controls when opened from floating "AI" button)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        GoldIconTile(
                            icon = if (useOfflineMode || !hardware.isOnline || !settings.aiEnabled) Icons.Filled.WifiOff else Icons.Filled.AutoAwesome,
                            contentDescription = "AI Assistant",
                            highlighted = cloudSelectable && hardware.isOnline
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "AI Assistant",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeProviderLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (chatMessages.isNotEmpty()) {
                            IconButton(
                                onClick = onClearChat,
                                modifier = Modifier.testTag("ai_clear_chat_button")
                            ) {
                                Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear conversation")
                            }
                        }
                        if (onExpand != null) {
                            IconButton(
                                onClick = onExpand,
                                modifier = Modifier.testTag("ai_expand_button")
                            ) {
                                Icon(Icons.Filled.OpenInFull, contentDescription = "Expand AI chat")
                            }
                        }
                        if (onMinimize != null) {
                            IconButton(
                                onClick = onMinimize,
                                modifier = Modifier.testTag("ai_minimize_button")
                            ) {
                                Icon(Icons.Filled.Minimize, contentDescription = "Minimize to AI button")
                            }
                        }
                        if (onClose != null) {
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.testTag("ai_close_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Close AI chat")
                            }
                        } else {
                            Switch(
                                checked = !useOfflineMode,
                                onCheckedChange = { onToggleOfflineMode(!it) },
                                modifier = Modifier.testTag("ai_mode_switch")
                            )
                        }
                    }
                }

                // Provider availability strip (full on AI tab, compact when empty inside overlay)
                if (!isCompactOverlay || chatMessages.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("ai_provider_status_strip"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPillBadge(
                            label = "Active: $activeProviderLabel",
                            tone = activeProviderTone,
                            icon = if (cloudSelectable && hardware.isOnline) Icons.Filled.CloudDone else Icons.Filled.Memory
                        )
                        StatusPillBadge(
                            label = when {
                                !settings.aiEnabled -> "Gemini: Disabled in Settings"
                                settings.offlineMode -> "Gemini: App Offline Mode"
                                hardware.isOnline -> "Gemini Cloud: Available"
                                else -> "Gemini Cloud: No Network"
                            },
                            tone = if (geminiAvailable) StatusTone.SUCCESS else StatusTone.WARNING,
                            icon = if (geminiAvailable) Icons.Filled.CheckCircle else Icons.Filled.CloudOff
                        )
                        StatusPillBadge(
                            label = "App Check: Enforced",
                            tone = StatusTone.GOLD,
                            icon = Icons.Filled.VerifiedUser
                        )
                        StatusPillBadge(
                            label = "Offline Engine: Ready",
                            tone = StatusTone.INFO,
                            icon = Icons.Filled.Memory
                        )
                        aiErrorCategory?.let { cat ->
                            StatusPillBadge(
                                label = cat.label,
                                tone = StatusTone.ERROR,
                                icon = Icons.Filled.CloudOff
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Conversation History Stream
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("ai_message_list"),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (chatMessages.isEmpty()) {
                item {
                    LuxuryGoldHeroCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GoldIconTile(icon = Icons.Filled.AutoAwesome, highlighted = true)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Conversational Universal Assistant",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "English • اردو • پښتو • Roman Urdu/Pashto",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Text(
                            "Ask anything in English, اردو, or پښتو, attach a photo to identify a device or error, scan your authorized Wi-Fi, or review safe remote command plans. Commands never run automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(chatMessages, key = { it.id }) { msg ->
                    ChatMessageBubble(
                        message = msg,
                        onExecutePlanned = onExecutePlanned,
                        onFallbackOffline = {
                            val lastUser = chatMessages.lastOrNull { it.role == ChatRole.USER }?.text
                            if (!lastUser.isNullOrBlank()) onFallbackOffline(lastUser)
                        },
                        onSpeak = { onSpeakText(msg.text) }
                    )
                }
            }

            if (clarificationCandidates.isNotEmpty()) {
                item {
                    AiClarificationCard(
                        candidates = clarificationCandidates,
                        onSelectDevice = onSelectClarificationDevice
                    )
                }
            }

            if (pendingAiConfirmation != null) {
                item {
                    AiConfirmationCard(
                        confirmation = pendingAiConfirmation,
                        onConfirm = onConfirmAiCommand,
                        onDismiss = onDismissAiCommand
                    )
                }
            }

            if (!isCompactOverlay) {
                item {
                    AiRoutinesAndDiagnosticsPanel(
                        automations = automations,
                        activeRoutineProgress = activeRoutineProgress,
                        onRunDiagnostics = onRunDiagnostics,
                        onRunRoutine = onRunRoutine,
                        onToggleRoutine = onToggleRoutine,
                        onCancelRoutine = onCancelRoutine
                    )
                }
            }

            // Active loading indicator if state is Loading and no streaming bubble exists yet
            if (aiState is AiUiState.Loading && chatMessages.none { it.isStreaming }) {
                item {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Thinking & checking real tools…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Voice status bar (Listening / Processing / Speaking / Error / Permission Denied)
        val showVoiceBar = voiceState.isListening ||
            voiceState.isProcessing ||
            voiceState.isSpeaking ||
            voiceState.partialText.isNotBlank() ||
            voiceState.errorMessage != null ||
            voiceState.ttsUnavailableReason != null
        AnimatedVisibility(visible = showVoiceBar) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_voice_status_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = when {
                                voiceState.isListening -> "Listening… (${voiceState.lastLanguageTag})"
                                voiceState.isProcessing -> "Processing speech…"
                                voiceState.isSpeaking -> "Speaking reply…"
                                voiceState.permissionDenied -> "Microphone Permission Needed"
                                else -> "Voice Notice"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                voiceState.isListening -> sc.successFg
                                voiceState.permissionDenied || voiceState.errorMessage != null -> MaterialTheme.colorScheme.error
                                else -> sc.warningFg
                            }
                        )
                        if (voiceState.partialText.isNotBlank()) {
                            Text(voiceState.partialText, style = MaterialTheme.typography.bodySmall)
                        }
                        voiceState.errorMessage?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        } ?: voiceState.ttsUnavailableReason?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(
                        onClick = {
                            onStopVoice()
                            onCancelAllVoice()
                        },
                        modifier = Modifier.testTag("ai_voice_cancel_button")
                    ) {
                        Icon(Icons.Filled.Close, "Cancel voice interaction")
                    }
                }
            }
        }

        // Quick Prompts Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickPrompts.forEach { q ->
                FilterChip(
                    selected = false,
                    onClick = {
                        prompt = ""
                        onSubmitPrompt(q, true)
                    },
                    label = { Text(q) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        // Pending Photo Attachment Chip
        AnimatedVisibility(visible = pendingAttachment != null) {
            pendingAttachment?.let { att ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Photo: ${att.displayName} (${att.widthPx}×${att.heightPx})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearAttachment) {
                            Icon(Icons.Filled.Close, "Remove attached photo")
                        }
                    }
                }
            }
        }

        // Composer Bar: Photo Picker + Input + Voice + Send
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.testTag("ai_attach_image_button")
                ) {
                    Icon(
                        Icons.Filled.AddPhotoAlternate,
                        contentDescription = "Attach photo for AI vision",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    placeholder = { Text("Ask anything or control…") },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_prompt_input")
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
                        .size(48.dp)
                        .testTag("ai_voice_button")
                ) {
                    Icon(
                        if (voiceState.isListening) Icons.Filled.Close else Icons.Filled.Mic,
                        contentDescription = if (voiceState.isListening) "Stop listening" else "Push to talk",
                        tint = if (voiceState.isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Surface(
                    onClick = {
                        val outgoing = prompt.trim()
                        if (outgoing.isNotEmpty() || pendingAttachment != null) {
                            onSubmitPrompt(outgoing.ifEmpty { "Analyze this attached image." }, true)
                            prompt = ""
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ai_send_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send message",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    onExecutePlanned: (PlannedCommand) -> Unit,
    onFallbackOffline: () -> Unit,
    onSpeak: () -> Unit
) {
    val sc = MaterialTheme.statusColors
    val isUser = message.role == ChatRole.USER

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            color = when {
                isUser -> MaterialTheme.colorScheme.primaryContainer
                message.isError -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceContainer
            },
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            border = when {
                isUser -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                !message.isError -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                else -> null
            },
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!isUser && !message.modelLabel.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPillBadge(label = message.modelLabel, tone = StatusTone.GOLD)
                        if (!message.isStreaming && !message.isError) {
                            IconButton(onClick = onSpeak) {
                                Icon(
                                    Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Speak reply",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                message.attachment?.let { att ->
                    Text(
                        text = "Image attached: ${att.displayName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = message.text.ifBlank { if (message.isStreaming) "…" else "" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                )
                message.troubleshootingTip?.let { tip ->
                    Text(
                        text = "Tip: $tip",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (message.isError) {
                    OutlinedButton(
                        onClick = onFallbackOffline,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.WifiOff, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run with Local Offline Engine")
                    }
                }
            }
        }

        // Real Tool Execution Result Cards
        message.toolResults.forEach { res ->
            LuxuryCard(modifier = Modifier.widthIn(max = 520.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusPillBadge(
                            label = res.toolName,
                            tone = if (res.succeeded) StatusTone.SUCCESS else StatusTone.WARNING
                        )
                        if (res.requiresUserConfirmation) {
                            StatusPillBadge(label = "Confirm Required", tone = StatusTone.ERROR, icon = Icons.Filled.Lock)
                        }
                    }
                    Text(res.summary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    res.details.take(6).forEach { d ->
                        Text("• $d", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Proposed Command Approval Cards (never auto-executed)
        message.proposedCommands.forEach { cmd ->
            LuxuryCard(highlightBorder = cmd.isSensitive, modifier = Modifier.widthIn(max = 520.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${cmd.targetDeviceName} → ${cmd.action}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            if (cmd.isSensitive) {
                                Icon(Icons.Filled.Lock, "Sensitive", tint = sc.warningFg, modifier = Modifier.size(14.dp))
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
