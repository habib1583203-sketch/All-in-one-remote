package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PowerOff
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.companion.CompanionScope
import com.example.companion.CompanionSessionManager
import com.example.data.local.DeviceEntity
import com.example.data.local.TrustedSessionEntity
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.LuxuryCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.AllInOneMonoStyle
import com.example.ui.theme.statusColors
import com.example.ui.viewmodel.CompanionUiState

@Composable
fun EcosystemHubTab(
    devices: List<DeviceEntity>,
    sessions: List<TrustedSessionEntity> = emptyList(),
    companionState: CompanionUiState,
    savedWebDashboardUrl: String,
    pingStatus: String?,
    cloudEmail: String?,
    onOpenRemote: (DeviceEntity) -> Unit,
    onRequestPairing: (DeviceEntity) -> Unit,
    onRevokeSession: (TrustedSessionEntity) -> Unit = {},
    onScanWifi: () -> Unit,
    onRotateCompanionPin: () -> Unit,
    onToggleCompanionScope: (CompanionScope) -> Unit,
    onApproveCompanionSession: () -> Unit,
    onConnectCompanionWss: (String) -> Unit,
    onMediaProjectionGranted: () -> Unit,
    onMediaProjectionDenied: () -> Unit,
    onCompanionSafFilePicked: (String?) -> Unit,
    onStopCompanionSession: () -> Unit,
    onSaveWebUrl: (String) -> Unit,
    onTestEndpoint: (String, String) -> Unit,
    onNotifyUser: (String) -> Unit,
    onOpenScreenShare: () -> Unit = {}
) {
    val context = LocalContext.current
    val sc = MaterialTheme.statusColors
    val windowsDevices = devices.filter { it.protocol == "WINDOWS_RECEIVER" }
    val activeSessionsByDevice = sessions.filter { it.isActive }.groupBy { it.deviceId }
    var hostPortInput by remember { mutableStateOf("") }
    var webUrlInput by remember(savedWebDashboardUrl) { mutableStateOf(savedWebDashboardUrl) }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            onMediaProjectionGranted()
        } else {
            onMediaProjectionDenied()
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (mpm != null) {
            mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
        } else {
            onNotifyUser("MediaProjection service unavailable on this device.")
        }
    }

    val safFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        onCompanionSafFilePicked(uri?.lastPathSegment)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Quick entry to Phase 04 Screen Sharing & Companion Receivers
        item {
            ResponsiveContentSlot {
                LuxuryCard(highlightBorder = companionState.mediaProjectionActive) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.CastConnected, null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("Screen Sharing & Receivers", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Android MediaProjection • Windows WSS • Browser TLS status",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Button(
                            onClick = onOpenScreenShare,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("eco_open_screen_share")
                        ) { Text("Open") }
                    }
                }
            }
        }
        // 1. Windows PC Receiver Management
        item {
            ResponsiveContentSlot {
                LuxuryCard(highlightBorder = windowsDevices.any { it.isPaired }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                Icon(Icons.Filled.Computer, null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text("Windows PC Receiver (.NET 8)", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Runs natively on Windows 10/11 and pairs over TLS WebSocket + HMAC-SHA256.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        windowsDevices.forEach { pc ->
                            val pcSession = activeSessionsByDevice[pc.id]?.firstOrNull()
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(pc.name, style = MaterialTheme.typography.titleSmall)
                                        Text(pc.address, style = AllInOneMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    CompatibilityBadge(pc.compatStatus)
                                }
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StatusPillBadge(
                                        label = if (pc.isPaired) "Paired & Verified" else "Pairing Required",
                                        tone = if (pc.isPaired) StatusTone.SUCCESS else StatusTone.WARNING,
                                        icon = if (pc.isPaired) Icons.Filled.Link else Icons.Filled.LinkOff
                                    )
                                    if (pcSession != null) {
                                        StatusPillBadge(
                                            label = "Session Active (${pcSession.scopesCsv.split(",").count { it.isNotBlank() }} scopes)",
                                            tone = StatusTone.GOLD
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { onOpenRemote(pc) },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("eco_open_pc_remote")
                                    ) {
                                        Icon(Icons.Filled.SettingsRemote, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("PC Remote", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { onRequestPairing(pc) },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("eco_pair_pc")
                                    ) {
                                        Icon(Icons.Filled.Link, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (pc.isPaired) "Re-Pair" else "Pair PIN", maxLines = 1)
                                    }
                                }
                                if (pcSession != null) {
                                    OutlinedButton(
                                        onClick = { onRevokeSession(pcSession) },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Filled.PowerOff, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Disconnect PC Session")
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onScanWifi,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Radar, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Scan mDNS", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val target = windowsDevices.firstOrNull()?.address.orEmpty()
                                    onTestEndpoint(target, "Windows PC Receiver")
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("Ping PC Host", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // 2. Integrated Android Phone Companion Mode
        item {
            ResponsiveContentSlot {
                LuxuryCard(highlightBorder = companionState.hasActiveSession || companionState.mediaProjectionActive) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                Icon(
                                    Icons.Filled.PhoneAndroid,
                                    null,
                                    tint = if (companionState.mediaProjectionActive) sc.successFg else MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text("Android Phone Companion Mode", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Built directly into this app. Always requires per-session MediaProjection consent & visible foreground notification.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPillBadge(
                                label = if (companionState.hasActiveSession) "Session Approved" else "Awaiting Approval",
                                tone = if (companionState.hasActiveSession) StatusTone.SUCCESS else StatusTone.WARNING,
                                icon = if (companionState.hasActiveSession) Icons.Filled.Link else Icons.Filled.LinkOff
                            )
                            StatusPillBadge(
                                label = if (companionState.mediaProjectionActive) "Screen Share On" else "Screen Share Off",
                                tone = if (companionState.mediaProjectionActive) StatusTone.SUCCESS else StatusTone.INFO,
                                icon = Icons.Filled.CastConnected
                            )
                            StatusPillBadge(
                                label = "${companionState.selectedScopes.size} Scope(s)",
                                tone = StatusTone.GOLD
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Single-Use Pairing PIN", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    companionState.pairingPin,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = AllInOneMonoStyle.fontFamily),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                onClick = onRotateCompanionPin,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("eco_companion_rotate_pin")
                            ) { Text("Rotate PIN") }
                        }

                        Text("Approved Companion Scopes", style = MaterialTheme.typography.titleSmall)
                        CompanionScope.entries.forEach { scope ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = scope in companionState.selectedScopes,
                                    onCheckedChange = { onToggleCompanionScope(scope) }
                                )
                                Text(scope.label, style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        Button(
                            onClick = onApproveCompanionSession,
                            enabled = companionState.selectedScopes.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("eco_companion_approve")
                        ) { Text("Approve Local Companion Session (30m)") }

                        OutlinedTextField(
                            value = hostPortInput,
                            onValueChange = { hostPortInput = it },
                            label = { Text("Controller WSS host:port (e.g. 192.168.1.50:8443)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedButton(
                            onClick = { onConnectCompanionWss(hostPortInput) },
                            enabled = companionState.hasActiveSession && CompanionSessionManager.isValidHostPort(hostPortInput),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("eco_companion_connect_wss")
                        ) { Text("Connect WSS Session") }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val needsNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    if (needsNotif) {
                                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                                        if (mpm != null) {
                                            mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
                                        } else {
                                            onNotifyUser("MediaProjection service unavailable.")
                                        }
                                    }
                                },
                                enabled = companionState.hasActiveSession && CompanionScope.SCREEN_SHARE_CONSENT in companionState.selectedScopes,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("eco_companion_share_screen")
                            ) {
                                Icon(Icons.Filled.CastConnected, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share Screen", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { safFilePicker.launch(arrayOf("*/*")) },
                                enabled = companionState.hasActiveSession && CompanionScope.FILE_TRANSFER in companionState.selectedScopes,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("eco_companion_pick_file")
                            ) {
                                Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Pick File", maxLines = 1)
                            }
                        }

                        OutlinedButton(
                            onClick = onStopCompanionSession,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("eco_companion_stop")
                        ) {
                            Icon(Icons.Filled.PowerOff, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Disconnect & Stop Sharing")
                        }

                        Text(
                            "Status: ${companionState.statusMessage}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        companionState.selectedFileName?.let {
                            Text("Authorized SAF selection: $it", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // 3. Web Dashboard Access & Ecosystem Sync
        item {
            ResponsiveContentSlot {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Language, null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f)) {
                                Text("Web Dashboard Access", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Connect to your deployed TypeScript Web Dashboard (HTTPS) sharing protocol v1.0.0.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPillBadge(
                                label = if (webUrlInput.isNotBlank()) "URL Configured" else "URL Needed",
                                tone = if (webUrlInput.isNotBlank()) StatusTone.SUCCESS else StatusTone.WARNING,
                                icon = Icons.Filled.Language
                            )
                            StatusPillBadge(
                                label = if (cloudEmail != null) "Cloud Synced" else "Local Identity",
                                tone = if (cloudEmail != null) StatusTone.GOLD else StatusTone.INFO,
                                icon = Icons.Filled.CloudDone
                            )
                        }
                        Text(
                            text = if (cloudEmail != null) "Shared Google/Cloud identity active: $cloudEmail"
                            else "Cloud Sync signed out — Web Dashboard still accessible via its token login.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = webUrlInput,
                            onValueChange = { webUrlInput = it },
                            label = { Text("Web Dashboard HTTPS URL (e.g. https://192.168.1.50:8444)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("eco_web_url_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onSaveWebUrl(webUrlInput) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("Save URL") }
                            OutlinedButton(
                                onClick = { onTestEndpoint(webUrlInput, "Web Dashboard") },
                                enabled = webUrlInput.isNotBlank(),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text("Ping Host") }
                        }
                        Button(
                            onClick = {
                                val target = webUrlInput.trim()
                                runCatching {
                                    val parsed = Uri.parse(target)
                                    if (!"https".equals(parsed.scheme, ignoreCase = true) || parsed.host.isNullOrBlank()) {
                                        onNotifyUser("Enter a valid HTTPS Web Dashboard URL before opening.")
                                    } else {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, parsed).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }.onFailure {
                                    onNotifyUser("Could not open browser for Web Dashboard URL.")
                                }
                            },
                            enabled = webUrlInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("eco_open_web_dashboard")
                        ) {
                            Icon(Icons.Filled.OpenInBrowser, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Web Dashboard")
                        }
                        pingStatus?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}
