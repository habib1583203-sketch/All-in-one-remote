package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.screenshare.CompatibleReceiver
import com.example.screenshare.ConnectionQuality
import com.example.screenshare.EncodingState
import com.example.screenshare.ReceiverCompatibility
import com.example.screenshare.ReceiverPlatform
import com.example.screenshare.ReceiverPlaybackState
import com.example.screenshare.ScreenShareLifecycleState
import com.example.screenshare.ScreenShareRole
import com.example.screenshare.ScreenShareUiSnapshot
import com.example.ui.components.AnimatedConnectionDot
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.LuxuryGoldHeroCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.AllInOneMonoStyle

/**
 * Global slim persistent banner shown whenever Android MediaProjection capture is active.
 * Guarantees a visible indicator and always-accessible Stop Sharing button on every tab.
 */
@Composable
fun ActiveScreenShareBanner(
    state: ScreenShareUiSnapshot,
    onStopSharing: () -> Unit,
    onOpenDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("active_screen_share_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.CastConnected, contentDescription = null, modifier = Modifier.size(18.dp))
                Column {
                    Text(
                        text = stringResource(R.string.screen_share_active_indicator),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val target = state.activeSession?.receiverName ?: "Authorized receiver"
                    Text(
                        text = "$target • ${state.telemetry.quality.label} • ${state.activeProfile.resolutionLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = onOpenDetails,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("View") }
                Button(
                    onClick = onStopSharing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("global_stop_sharing_button")
                ) {
                    Icon(Icons.Filled.StopCircle, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.screen_share_stop))
                }
            }
        }
    }
}

/**
 * Phase 04 — Secure Screen Sharing & Companion Receivers Screen.
 * Preserves Graphite / Clean White / Champagne Gold styling and 4 primary tabs.
 */
@Composable
fun ScreenShareScreen(
    snapshot: ScreenShareUiSnapshot,
    hasWifi: Boolean,
    onBack: () -> Unit,
    onRefreshReceivers: () -> Unit,
    onSelectRole: (ScreenShareRole) -> Unit,
    onSelectReceiver: (String) -> Unit,
    onRotatePin: () -> Unit,
    onAuthorizePairing: (String) -> Boolean,
    onPrepareConsent: () -> Boolean,
    onConsentGranted: (Int, android.content.Intent?) -> Unit,
    onConsentDenied: () -> Unit,
    onStopSharing: () -> Unit,
    onNotifyUser: (String) -> Unit,
    onRequestKeyFrame: () -> Unit = {},
    onStartReceiverListening: () -> Unit = {},
    onStopReceiverListening: () -> Unit = {},
    onAttachReceiverSurface: (Surface?) -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var pinInput by remember(snapshot.pairingPin) { mutableStateOf("") }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            onConsentGranted(result.resultCode, result.data)
        } else {
            onConsentDenied()
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (mpm != null) {
            mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
        } else {
            onNotifyUser("MediaProjection service is unavailable on this Android device.")
        }
    }

    fun launchSystemConsentDialog() {
        if (!onPrepareConsent()) return
        val needsNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsNotif) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            if (mpm != null) {
                mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
            } else {
                onNotifyUser("MediaProjection service is unavailable on this Android device.")
            }
        }
    }

    val selectedReceiver = snapshot.receivers.firstOrNull { it.id == snapshot.selectedReceiverId }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("screen_share_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Status & Connection Quality Card
        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryGoldHeroCard {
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
                                    icon = Icons.Filled.CastConnected,
                                    contentDescription = stringResource(R.string.screen_share_title),
                                    highlighted = snapshot.isSharingActive
                                )
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            stringResource(R.string.screen_share_title),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        AnimatedConnectionDot(isOnline = snapshot.isSharingActive || snapshot.receiverVideo.playbackState == ReceiverPlaybackState.PLAYING)
                                    }
                                    Text(
                                        snapshot.role.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onRefreshReceivers,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("screen_share_refresh_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Refresh receivers", modifier = Modifier.size(16.dp))
                            }
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPillBadge(
                                label = snapshot.state.label,
                                tone = toneForShareState(snapshot.state),
                                modifier = Modifier.testTag("screen_share_state_badge")
                            )
                            StatusPillBadge(
                                label = "Quality: ${snapshot.telemetry.quality.label}",
                                tone = toneForQuality(snapshot.telemetry.quality),
                                modifier = Modifier.testTag("screen_share_quality_badge")
                            )
                            StatusPillBadge(
                                label = if (hasWifi) "Wi-Fi / LAN Preferred" else "No Wi-Fi",
                                tone = if (hasWifi) StatusTone.GOLD else StatusTone.WARNING,
                                icon = if (hasWifi) Icons.Filled.Wifi else Icons.Filled.WifiOff
                            )
                        }

                        Text(
                            text = snapshot.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Adaptive streaming telemetry row
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TelemetryMetric("Profile", snapshot.activeProfile.resolutionLabel)
                                TelemetryMetric("Latency", if (snapshot.isSharingActive) "${snapshot.telemetry.latencyMs} ms" else "—")
                                TelemetryMetric("Dropped", if (snapshot.isSharingActive) "${snapshot.telemetry.droppedFrames}" else "—")
                            }
                        }

                        // Primary Start / Stop Controls
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (snapshot.isSharingActive) {
                                Button(
                                    onClick = onStopSharing,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 52.dp)
                                        .testTag("screen_share_stop_button")
                                ) {
                                    Icon(Icons.Filled.StopCircle, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.screen_share_stop))
                                }
                            } else {
                                Button(
                                    onClick = { launchSystemConsentDialog() },
                                    enabled = snapshot.isPairedAndAuthorized &&
                                        selectedReceiver != null &&
                                        (selectedReceiver.platform != ReceiverPlatform.BROWSER_DASHBOARD ||
                                            selectedReceiver.isEncryptedTransport),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 52.dp)
                                        .testTag("screen_share_start_button")
                                ) {
                                    Icon(Icons.Filled.CastConnected, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.screen_share_start))
                                }
                            }
                        }
                }
            }
        }

        // 1b. Live H.264 Sender Video Pipeline Card (honest real encoder/transport status)
        if (snapshot.role == ScreenShareRole.SENDER) {
            item {
                ResponsiveContentSlot(maxWidthDp = 760) {
                    val sv = snapshot.senderVideo
                    LuxuryCard(
                        highlightBorder = sv.isTransportConnected && sv.encodingState == EncodingState.ENCODING,
                        modifier = Modifier.testTag("sender_video_pipeline_card")
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("H.264 Video Pipeline", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                StatusPillBadge(
                                    label = sv.encodingState.label,
                                    tone = when (sv.encodingState) {
                                        EncodingState.ENCODING -> StatusTone.SUCCESS
                                        EncodingState.INITIALIZING -> StatusTone.WARNING
                                        EncodingState.ERROR -> StatusTone.ERROR
                                        else -> StatusTone.INFO
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatusPillBadge(
                                    label = if (sv.isTransportConnected) "Transport Authenticated" else "No Live Transport",
                                    tone = if (sv.isTransportConnected) StatusTone.SUCCESS else StatusTone.WARNING
                                )
                                StatusPillBadge(label = sv.codecName, tone = StatusTone.GOLD)
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    TelemetryMetric("Encoded", "${sv.encodedFrames}")
                                    TelemetryMetric("Sent", "${sv.sentFrames}")
                                    TelemetryMetric("Dropped", "${sv.droppedSendFrames}")
                                    TelemetryMetric("KB Sent", "${sv.bytesSent / 1024L}")
                                }
                            }
                            Text(
                                text = sv.lastTransportNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (sv.encodingState == EncodingState.ENCODING) {
                                OutlinedButton(
                                    onClick = onRequestKeyFrame,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("request_keyframe_button")
                                ) {
                                    Text("Send Keyframe (IDR)")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 1c. Live Android Receiver Video Viewer Card (real MediaCodec H.264 -> SurfaceView)
        if (snapshot.role == ScreenShareRole.RECEIVER) {
            item {
                ResponsiveContentSlot(maxWidthDp = 760) {
                    val rv = snapshot.receiverVideo
                    val isListeningOrPlaying = rv.playbackState == ReceiverPlaybackState.LISTENING ||
                        rv.playbackState == ReceiverPlaybackState.BUFFERING ||
                        rv.playbackState == ReceiverPlaybackState.PLAYING ||
                        rv.playbackState == ReceiverPlaybackState.HANDSHAKING
                    LuxuryCard(
                        highlightBorder = rv.playbackState == ReceiverPlaybackState.PLAYING,
                        modifier = Modifier.testTag("receiver_video_viewer_card")
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Android Video Receiver", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                StatusPillBadge(
                                    label = rv.playbackState.label,
                                    tone = when (rv.playbackState) {
                                        ReceiverPlaybackState.PLAYING -> StatusTone.SUCCESS
                                        ReceiverPlaybackState.LISTENING,
                                        ReceiverPlaybackState.BUFFERING,
                                        ReceiverPlaybackState.HANDSHAKING -> StatusTone.WARNING
                                        ReceiverPlaybackState.ERROR -> StatusTone.ERROR
                                        else -> StatusTone.INFO
                                    },
                                    modifier = Modifier.testTag("receiver_playback_badge")
                                )
                            }
                            if (rv.localEndpointHint.isNotBlank()) {
                                Text(
                                    text = "Listening Endpoint: ${rv.localEndpointHint}",
                                    style = AllInOneMonoStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (rv.compatibilityVerified) {
                                StatusPillBadge(
                                    label = "Compat Verified • Peer ${rv.peerAddress}",
                                    tone = StatusTone.SUCCESS
                                )
                            }
                            // Real hardware/software SurfaceView bound directly to H264VideoDecoder
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(
                                    1.25.dp,
                                    if (rv.playbackState == ReceiverPlaybackState.PLAYING) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                AndroidView(
                                    factory = { ctx ->
                                        SurfaceView(ctx).apply {
                                            holder.addCallback(object : SurfaceHolder.Callback {
                                                override fun surfaceCreated(holder: SurfaceHolder) {
                                                    onAttachReceiverSurface(holder.surface)
                                                }
                                                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                                                    onAttachReceiverSurface(holder.surface)
                                                }
                                                override fun surfaceDestroyed(holder: SurfaceHolder) {
                                                    onAttachReceiverSurface(null)
                                                }
                                            })
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize().testTag("receiver_surface_view")
                                )
                                if (rv.playbackState != ReceiverPlaybackState.PLAYING) {
                                    Text(
                                        text = when (rv.playbackState) {
                                            ReceiverPlaybackState.LISTENING -> "Waiting for authenticated H.264 sender..."
                                            ReceiverPlaybackState.BUFFERING -> "Authenticated — waiting for first keyframe..."
                                            ReceiverPlaybackState.ERROR -> rv.lastError ?: "Playback error."
                                            else -> "Start listening after authorizing PIN pairing to view live screen."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    TelemetryMetric("Rx", "${rv.receivedFrames}")
                                    TelemetryMetric("Decoded", "${rv.decodedFrames}")
                                    TelemetryMetric("Rendered", "${rv.renderedFrames}")
                                    TelemetryMetric("Rejected", "${rv.rejectedFrames}")
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (isListeningOrPlaying) {
                                    Button(
                                        onClick = onStopReceiverListening,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        ),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("receiver_stop_listening_button")
                                    ) { Text("Stop Receiver") }
                                } else {
                                    Button(
                                        onClick = onStartReceiverListening,
                                        enabled = snapshot.isPairedAndAuthorized,
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("receiver_start_listening_button")
                                    ) { Text("Start Receiver (Port ${rv.listeningPort})") }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Error / Recovery Banner
        snapshot.errorMessage?.let { err ->
            item {
                ResponsiveContentSlot(maxWidthDp = 760) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("screen_share_error_banner")
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Text(err, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            }
                            if (snapshot.canAttemptReconnect) {
                                Text(
                                    "Recovery: verify Wi-Fi/LAN connectivity, re-pair if needed, and approve a fresh OS consent dialog.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Role Selector (Sender / Receiver)
        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Session Role", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(ScreenShareRole.SENDER, ScreenShareRole.RECEIVER).forEach { role ->
                                FilterChip(
                                    selected = snapshot.role == role,
                                    enabled = !snapshot.isSharingActive,
                                    onClick = { onSelectRole(role) },
                                    label = { Text(if (role == ScreenShareRole.SENDER) "Sender" else "Receiver") },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("screen_share_role_${role.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Compatible Receivers List
        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryCard(modifier = Modifier.testTag("screen_share_receivers_card")) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Available Compatible Receivers", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (snapshot.receivers.isEmpty()) {
                            Text(
                                "No compatible receivers found yet. Add a Windows Receiver, discover an Android companion peer, or configure an HTTPS Web Dashboard URL inside Ecosystem Hub.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            snapshot.receivers.forEach { rx ->
                                ReceiverRow(
                                    receiver = rx,
                                    selected = rx.id == snapshot.selectedReceiverId,
                                    enabled = !snapshot.isSharingActive,
                                    onClick = { onSelectReceiver(rx.id) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Pairing & Authentication Card
        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryCard(highlightBorder = snapshot.isPairedAndAuthorized) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Link, null, tint = MaterialTheme.colorScheme.primary)
                                Text("Pairing & Authorization", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                            StatusPillBadge(
                                label = if (snapshot.isPairedAndAuthorized) "Authorized" else "Unpaired",
                                tone = if (snapshot.isPairedAndAuthorized) StatusTone.SUCCESS else StatusTone.WARNING
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Single-Use 6-Digit PIN", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    snapshot.pairingPin,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = AllInOneMonoStyle.fontFamily),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                onClick = onRotatePin,
                                enabled = !snapshot.isSharingActive,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("screen_share_rotate_pin_button")
                            ) { Text("Rotate PIN") }
                        }

                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { if (it.length <= 6) pinInput = it.filter(Char::isDigit) },
                            label = { Text("Enter receiver pairing PIN to authorize") },
                            singleLine = true,
                            enabled = !snapshot.isSharingActive,
                            modifier = Modifier.fillMaxWidth().testTag("screen_share_pin_input")
                        )

                        Button(
                            onClick = { onAuthorizePairing(pinInput) },
                            enabled = !snapshot.isSharingActive && selectedReceiver != null && pinInput.length == 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("screen_share_authorize_button")
                        ) {
                            Text("Authorize Receiver Session")
                        }
                    }
                }
            }
        }

        // 6. Honest Security, Privacy & Compatibility Disclosures
        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().testTag("screen_share_privacy_card")
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Security, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text("Security & Compatibility Notes", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            "• Android always shows the official screen-capture dialog; consent is required per session and never bypassed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "• Android-to-Android uses real H.264 MediaCodec encode/decode with AES-256-GCM authenticated AVSR v1 frames over Wi-Fi/LAN.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "• Windows Receiver includes /v1/video protocol & AES-GCM frame validation; native Media Foundation rendering requires a Windows .NET 8 build.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "• Browser Web Dashboard includes /v1/video WSS relay + WebCodecs H.264 viewer; HTTPS/TLS cert and WebCodecs browser support are required.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun ReceiverRow(
    receiver: CompatibleReceiver,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val icon: ImageVector = when (receiver.platform) {
        ReceiverPlatform.ANDROID_COMPANION -> Icons.Filled.PhoneAndroid
        ReceiverPlatform.WINDOWS_RECEIVER -> Icons.Filled.Computer
        ReceiverPlatform.BROWSER_DASHBOARD -> Icons.Filled.Language
    }
    val tone = when (receiver.compatibility) {
        ReceiverCompatibility.SUPPORTED_WITH_COMPANION -> StatusTone.SUCCESS
        ReceiverCompatibility.SESSION_CONTROL_ONLY -> StatusTone.GOLD
        ReceiverCompatibility.LIMITED_REQUIRES_TLS_ENDPOINT -> StatusTone.WARNING
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("receiver_item_${receiver.id}")
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = receiver.platform.displayName, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(receiver.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(receiver.endpoint, style = AllInOneMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPillBadge(label = if (receiver.isOnline) "Online" else "Offline", tone = if (receiver.isOnline) StatusTone.SUCCESS else StatusTone.INFO)
            }
            StatusPillBadge(label = receiver.compatibility.badgeLabel, tone = tone, icon = Icons.Filled.Info)
            Text(
                text = receiver.compatibilityNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TelemetryMetric(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

private fun toneForShareState(state: ScreenShareLifecycleState): StatusTone = when (state) {
    ScreenShareLifecycleState.ACTIVE -> StatusTone.SUCCESS
    ScreenShareLifecycleState.AWAITING_CONSENT,
    ScreenShareLifecycleState.PAIRING,
    ScreenShareLifecycleState.RECONNECTING,
    ScreenShareLifecycleState.STARTING -> StatusTone.WARNING
    ScreenShareLifecycleState.DENIED,
    ScreenShareLifecycleState.REVOKED,
    ScreenShareLifecycleState.ERROR -> StatusTone.ERROR
    ScreenShareLifecycleState.IDLE,
    ScreenShareLifecycleState.STOPPING,
    ScreenShareLifecycleState.DISCONNECTED -> StatusTone.INFO
}

private fun toneForQuality(quality: ConnectionQuality): StatusTone = when (quality) {
    ConnectionQuality.EXCELLENT, ConnectionQuality.GOOD -> StatusTone.SUCCESS
    ConnectionQuality.FAIR -> StatusTone.WARNING
    ConnectionQuality.POOR -> StatusTone.ERROR
    ConnectionQuality.OFFLINE -> StatusTone.INFO
}
