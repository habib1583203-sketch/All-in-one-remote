package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.PeerRole
import com.example.data.model.WifiDeviceStatus
import com.example.data.model.WifiLiveDevice
import com.example.data.model.WifiNetworkSnapshot
import com.example.ui.components.LuxuryCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.AllInOneMonoStyle
import com.example.ui.theme.statusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WifiDeviceDetailScreen(
    device: WifiLiveDevice,
    networkSnapshot: WifiNetworkSnapshot,
    ecosystemPingStatus: String? = null,
    onBack: () -> Unit,
    onPingHost: (String, String) -> Unit,
    onAddUnpairedDevice: (WifiLiveDevice) -> Unit,
    onImportAndPair: (WifiLiveDevice) -> Unit,
    onPrefillWebDashboard: (WifiLiveDevice) -> Unit,
    onOpenEcosystemHub: () -> Unit
) {
    BackHandler(onBack = onBack)

    val sc = MaterialTheme.statusColors
    val (statusTone, iconTint, iconBg) = when (device.status) {
        WifiDeviceStatus.ONLINE -> Triple(StatusTone.SUCCESS, sc.successFg, sc.successBg)
        WifiDeviceStatus.OFFLINE -> Triple(StatusTone.ERROR, sc.errorFg, sc.errorBg)
        WifiDeviceStatus.UNKNOWN -> Triple(StatusTone.WARNING, sc.warningFg, sc.warningBg)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("wifi_device_detail_screen")
    ) {
        // Dedicated Detail Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("wifi_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Wi-Fi scanner"
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.wifi_device_details),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = networkSnapshot.ssid ?: (networkSnapshot.subnetCidr ?: "Authorized Wi-Fi LAN"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    StatusPillBadge(label = device.status.label, tone = statusTone)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("wifi_detail_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Identity & Telemetry Card
            item {
                ResponsiveContentSlot {
                    LuxuryCard(highlightBorder = device.status == WifiDeviceStatus.ONLINE) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(iconBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = iconForDeviceType(device.deviceType),
                                        contentDescription = device.deviceType.label,
                                        tint = iconTint,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = device.displayName,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = device.deviceType.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            DetailFieldRow("Local IP", device.ipAddress)
                            DetailFieldRow("Hostname", device.hostName ?: "Not broadcast via mDNS/DNS")
                            DetailFieldRow("MAC Address", device.macAddress ?: device.macStatusNote)
                            DetailFieldRow("Manufacturer", device.manufacturer)
                            DetailFieldRow("Latency", device.latencyMs?.let { "${it} ms" } ?: "Not responding")
                            DetailFieldRow("First Seen", formatDetailDateTime(device.firstSeenMs))
                            DetailFieldRow("Last Seen", formatDetailDateTime(device.lastSeenMs))
                            DetailFieldRow(
                                "Discovery Sources",
                                device.discoverySources.joinToString(", ").ifBlank { "LAN Scan" }
                            )
                        }
                    }
                }
            }

            // 2. Open Ports & Detected Services
            item {
                ResponsiveContentSlot {
                    LuxuryCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Detected Services & Ports", style = MaterialTheme.typography.titleMedium)
                            if (device.detectedServices.isEmpty() && device.openPorts.isEmpty()) {
                                Text(
                                    text = "No open control or discovery ports responded during the lightweight local scan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                if (device.openPorts.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        device.openPorts.forEach { port ->
                                            StatusPillBadge(label = "Port $port", tone = StatusTone.INFO)
                                        }
                                    }
                                }
                                device.detectedServices.forEach { svc ->
                                    Text(
                                        text = "• ${com.example.engine.SafeEndpointInspector.sanitizeText(svc)}",
                                        style = AllInOneMonoStyle,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                val apiEndpoints = remember(device.ipAddress, device.openPorts) {
                                    com.example.engine.SafeEndpointInspector.endpointsFor(device)
                                }
                                if (apiEndpoints.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Text(
                                        text = "Discovered Endpoints (Credentials Never Shown)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    apiEndpoints.forEach { ep ->
                                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text(
                                                text = "${ep.scheme}${ep.endpoint}",
                                                style = AllInOneMonoStyle,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${ep.authMethod} • ${ep.notes}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Ecosystem Integration & Security Gate Actions
            item {
                ResponsiveContentSlot {
                    LuxuryCard(highlightBorder = device.ecosystemRole != null) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Shield, null, tint = MaterialTheme.colorScheme.primary)
                                Text("Ecosystem Integration & Authorization", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "Scanning does not grant control access. Adding this device creates an unpaired entry; rotating PIN verification and explicit scope consent are mandatory before remote control.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Button(
                                onClick = { onImportAndPair(device) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("wifi_detail_pair_button")
                            ) {
                                Icon(Icons.Filled.Link, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add & Pair with Rotating PIN")
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onAddUnpairedDevice(device) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("wifi_detail_add_unpaired_button")
                                ) {
                                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Save Unpaired", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = { onPingHost(device.suggestedEndpoint, device.displayName) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("wifi_detail_ping_button")
                                ) {
                                    Icon(Icons.Filled.NetworkCheck, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ping Endpoint", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            if (device.ecosystemRole == PeerRole.WEB_DASHBOARD) {
                                OutlinedButton(
                                    onClick = { onPrefillWebDashboard(device) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("wifi_detail_prefill_web_button")
                                ) {
                                    Icon(Icons.Filled.Language, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Set Web Dashboard URL (${device.suggestedEndpoint})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            if (device.ecosystemRole != null && device.ecosystemRole != PeerRole.APPLIANCE) {
                                OutlinedButton(
                                    onClick = onOpenEcosystemHub,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("wifi_detail_open_ecosystem_button")
                                ) {
                                    Icon(Icons.Filled.Hub, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open ${device.ecosystemRole.label} in Ecosystem Hub")
                                }
                            }

                            ecosystemPingStatus?.let { pingNote ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = pingNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Honest Limitations
            if (device.detectionLimitations.isNotEmpty()) {
                item {
                    ResponsiveContentSlot {
                        LuxuryCard {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Honest Detection Notes", style = MaterialTheme.typography.titleSmall)
                                device.detectionLimitations.forEach { note ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            Icons.Filled.WarningAmber,
                                            null,
                                            tint = sc.warningFg,
                                            modifier = Modifier.size(15.dp).padding(top = 2.dp)
                                        )
                                        Text(
                                            text = note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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

@Composable
private fun DetailFieldRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = AllInOneMonoStyle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

private fun formatDetailDateTime(timestampMs: Long): String =
    SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date(timestampMs))
