package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.intelligence.DriverDiagnosticReport
import com.example.intelligence.DriverHealthStatus
import com.example.intelligence.IntegrationTier
import com.example.intelligence.ManufacturerProfile
import com.example.intelligence.ProtocolCapabilityReport
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LuxuryCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.statusColors
import java.text.DateFormat
import java.util.Date

/**
 * Phase 07 Driver Diagnostics, Protocol Audit & Global Manufacturer Profiles UI.
 * Integrated into existing Devices and Activity tabs without adding primary nav tabs.
 */
@Composable
fun Phase07DriverDiagnosticsTab(
    diagnostics: List<DriverDiagnosticReport>,
    protocolReports: List<ProtocolCapabilityReport>,
    manufacturerProfiles: List<ManufacturerProfile>,
    onToggleDriverEnabled: (String, Boolean) -> Unit,
    onRefresh: () -> Unit,
    defaultSection: Int = 0
) {
    var section by rememberSaveable(defaultSection) { mutableIntStateOf(defaultSection.coerceIn(0, 2)) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase07_driver_diagnostics_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ResponsiveContentSlot {
                SectionHeader(
                    title = "Device Intelligence & Drivers",
                    subtitle = "Honest verification status, capabilities, and protocol limits"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = section == 0,
                        onClick = { section = 0 },
                        label = { Text("Devices") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("driver_section_devices")
                    )
                    FilterChip(
                        selected = section == 1,
                        onClick = { section = 1 },
                        label = { Text("Protocols") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("driver_section_protocols")
                    )
                    FilterChip(
                        selected = section == 2,
                        onClick = { section = 2 },
                        label = { Text("Brands") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("driver_section_brands")
                    )
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onRefresh,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("driver_refresh_button")
                ) {
                    Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(16.dp))
                    Text("  Refresh Hardware & Driver Status")
                }
            }
        }

        when (section) {
            0 -> {
                if (diagnostics.isEmpty()) {
                    item {
                        ResponsiveContentSlot {
                            EmptyStatePanel(
                                icon = Icons.Filled.Build,
                                title = "No Devices Registered",
                                body = "Add or discover a device to inspect its manufacturer, driver health, capabilities, and verification status."
                            )
                        }
                    }
                } else {
                    items(diagnostics, key = { it.deviceId }) { report ->
                        ResponsiveContentSlot {
                            DriverDiagnosticCard(
                                report = report,
                                onToggleDriverEnabled = onToggleDriverEnabled
                            )
                        }
                    }
                }
            }

            1 -> {
                items(protocolReports, key = { it.protocolId }) { proto ->
                    ResponsiveContentSlot {
                        ProtocolAuditCard(proto)
                    }
                }
            }

            2 -> {
                item {
                    ResponsiveContentSlot {
                        LuxuryCard {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Filled.Public, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text(
                                    "A manufacturer appearing below does NOT mean every model is supported. Only documented public APIs and authorized pairing interfaces are used.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                items(manufacturerProfiles, key = { it.id }) { mfr ->
                    ResponsiveContentSlot {
                        ManufacturerProfileCard(mfr)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(64.dp)) }
    }
}

@Composable
private fun DriverDiagnosticCard(
    report: DriverDiagnosticReport,
    onToggleDriverEnabled: (String, Boolean) -> Unit
) {
    val sc = MaterialTheme.statusColors
    val tierTone = tierStatusTone(report.verificationStatus)
    val healthTone = healthStatusTone(report.driverHealth)

    LuxuryCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        report.deviceName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "${report.category.displayName} • ${report.connectionMethod}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPillBadge(label = report.driverHealth.displayLabel, tone = healthTone)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPillBadge(label = report.verificationStatus.displayLabel, tone = tierTone)
                StatusPillBadge(
                    label = report.compatibility.statusLabel,
                    tone = if (report.compatibility.isVerified) StatusTone.SUCCESS else StatusTone.WARNING
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            DiagRow("Manufacturer", report.detectedManufacturer)
            DiagRow("Model", report.verifiedModel)
            DiagRow("Driver", "${report.driverName} (v${report.driverVersion})")
            DiagRow("Lifecycle", report.lifecycleState.displayLabel)
            DiagRow("Hardware", report.requiredHardware)
            DiagRow("Permissions", report.permissionStatus)
            DiagRow("Pairing", report.pairingStatus)
            DiagRow(
                "Capabilities",
                if (report.supportedCapabilities.isEmpty()) "None verified"
                else report.supportedCapabilities.take(6).joinToString(", ") +
                    if (report.supportedCapabilities.size > 6) " (+${report.supportedCapabilities.size - 6})" else ""
            )
            DiagRow(
                "Last Command",
                report.lastSuccessfulCommand?.let { cmd ->
                    val ts = report.lastCommandTimestampMs?.takeIf { it > 0L }?.let {
                        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it))
                    }
                    if (ts != null) "$cmd ($ts)" else cmd
                } ?: "None confirmed"
            )

            Text(
                report.compatibility.summary,
                style = MaterialTheme.typography.bodySmall,
                color = if (report.compatibility.isVerified) sc.successFg else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Limitations: ${report.knownLimitations}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (report.driverId != "none") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (report.isDriverEnabled) "Driver Enabled" else "Driver Disabled",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Switch(
                        checked = report.isDriverEnabled,
                        onCheckedChange = { onToggleDriverEnabled(report.driverId, it) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("driver_toggle_${report.deviceId}")
                    )
                }
            }
        }
    }
}

@Composable
private fun ProtocolAuditCard(proto: ProtocolCapabilityReport) {
    LuxuryCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        imageVector = if (proto.hardwareAvailable) Icons.Filled.CheckCircle else Icons.Filled.Memory,
                        contentDescription = null,
                        tint = if (proto.hardwareAvailable) MaterialTheme.statusColors.successFg else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(proto.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                StatusPillBadge(label = proto.implementationStatus.displayLabel, tone = tierStatusTone(proto.implementationStatus))
            }
            DiagRow("Hardware", proto.hardwareRequirements)
            DiagRow("Available", if (proto.hardwareAvailable) "Detected" else "Unavailable / Missing")
            DiagRow("Permissions", proto.permissions.joinToString(", "))
            DiagRow("Pairing", proto.pairingRequirements)
            DiagRow("Operations", proto.supportedOperations.joinToString("; "))
            Text(
                "Limits: ${proto.knownLimitations}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ManufacturerProfileCard(mfr: ManufacturerProfile) {
    LuxuryCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(mfr.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                StatusPillBadge(label = mfr.integrationTier.displayLabel, tone = tierStatusTone(mfr.integrationTier))
            }
            DiagRow("Categories", mfr.categories.joinToString(", ") { it.displayName })
            DiagRow("Protocols", mfr.supportedProtocols.joinToString(", "))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Filled.Shield, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                Text(mfr.apiPolicyNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "Note: ${mfr.limitations}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.36f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.64f)
        )
    }
}

private fun tierStatusTone(tier: IntegrationTier): StatusTone = when (tier) {
    IntegrationTier.VERIFIED_WORKING -> StatusTone.SUCCESS
    IntegrationTier.IMPLEMENTED_UNVERIFIED -> StatusTone.INFO
    IntegrationTier.PROFILE_ONLY -> StatusTone.WARNING
    IntegrationTier.PLANNED -> StatusTone.WARNING
    IntegrationTier.UNSUPPORTED -> StatusTone.ERROR
}

private fun healthStatusTone(health: DriverHealthStatus): StatusTone = when (health) {
    DriverHealthStatus.HEALTHY -> StatusTone.SUCCESS
    DriverHealthStatus.DEGRADED -> StatusTone.WARNING
    DriverHealthStatus.UNAVAILABLE -> StatusTone.ERROR
    DriverHealthStatus.DISABLED -> StatusTone.WARNING
    DriverHealthStatus.MOCK_ONLY -> StatusTone.INFO
    DriverHealthStatus.ERROR -> StatusTone.ERROR
}
