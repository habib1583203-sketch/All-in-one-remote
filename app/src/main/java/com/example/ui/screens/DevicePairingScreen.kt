package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.DeviceEntity
import com.example.data.model.DiscoveredDevice
import com.example.data.model.PairingChallenge
import com.example.data.model.PermissionScope
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.LuxuryGoldHeroCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.AllInOneMonoStyle

/**
 * Screen 17 — Dedicated Device Pairing screen with animated radar/QR emblem,
 * permission-safe mDNS/BT discovery, rotating 6-digit PIN + SHA-256 verification,
 * explicit scope checkboxes, and 30-day vs 1-hour session approval.
 */
@Composable
fun DevicePairingScreen(
    devices: List<DeviceEntity>,
    discovered: List<DiscoveredDevice>,
    isScanning: Boolean,
    discoveryStatus: String,
    activeChallenge: PairingChallenge?,
    initialTargetDevice: DeviceEntity? = null,
    onBack: () -> Unit,
    onScanWifi: () -> Unit,
    onScanBluetooth: () -> Unit,
    onAddDiscovered: (DiscoveredDevice) -> Unit,
    onRequestPairing: (DeviceEntity) -> Unit,
    onApprovePairing: (DeviceEntity, Set<PermissionScope>, Boolean, Long) -> Unit,
    onDismissChallenge: () -> Unit,
    onNotifyUser: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var pendingTarget by remember(initialTargetDevice) { mutableStateOf(initialTargetDevice) }
    var pendingPermAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val action = pendingPermAction
        pendingPermAction = null
        if (results.values.all { it }) action?.invoke()
        else onNotifyUser("Discovery permission denied. Enable Wi-Fi/Bluetooth permission in Android settings.")
    }

    fun launchWithPerms(perms: Array<String>, block: () -> Unit) {
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }.toTypedArray()
        if (missing.isEmpty()) block() else {
            pendingPermAction = block
            permLauncher.launch(missing)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "pair_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pair_scale"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("device_pairing_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryGoldHeroCard {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .scale(if (isScanning || activeChallenge != null) pulseScale else 1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (activeChallenge != null) Icons.Filled.QrCode2 else Icons.Filled.Radar,
                                        contentDescription = "Pairing Emblem",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (activeChallenge != null) "Verify & Authorize ${activeChallenge.targetDeviceName}" else "Device Pairing Center",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = discoveryStatus.ifBlank { "Zero-trust PIN + SHA-256 verification required before remote control." },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
                                    } else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                                    launchWithPerms(perms, onScanWifi)
                                },
                                enabled = !isScanning,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Wifi, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Scan Wi-Fi")
                            }
                            OutlinedButton(
                                onClick = {
                                    val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
                                    } else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                                    launchWithPerms(perms, onScanBluetooth)
                                },
                                enabled = !isScanning,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Bluetooth, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Scan BT")
                            }
                        }
                        if (isScanning) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }

        if (activeChallenge != null && pendingTarget != null) {
            item {
                val targetDevice = pendingTarget!!
                val selectedScopes = remember(activeChallenge) {
                    mutableStateListOf<PermissionScope>().apply { addAll(activeChallenge.requestedScopes) }
                }
                var trustPermanently by remember { mutableStateOf(false) }

                ResponsiveContentSlot(maxWidthDp = 760) {
                    LuxuryCard(highlightBorder = true) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GoldIconTile(icon = Icons.Filled.VerifiedUser, highlighted = true)
                                Column {
                                    Text("Pair ${activeChallenge.targetDeviceName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("Match this 6-digit rotating PIN on the receiver", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = activeChallenge.pinCode,
                                        style = MaterialTheme.typography.displaySmall.copy(fontFamily = AllInOneMonoStyle.fontFamily),
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "SHA-256: ${activeChallenge.certFingerprint}",
                                        style = AllInOneMonoStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text("Requested Scopes", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            activeChallenge.requestedScopes.forEach { scope ->
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Checkbox(
                                        checked = scope in selectedScopes,
                                        onCheckedChange = { checked ->
                                            if (checked) selectedScopes.add(scope) else selectedScopes.remove(scope)
                                        }
                                    )
                                    Text(
                                        text = scope.label + if (scope.isSensitive) " (Sensitive)" else "",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                                Checkbox(checked = trustPermanently, onCheckedChange = { trustPermanently = it })
                                Text("Trust device for 30 days (otherwise 1-hour session)", style = MaterialTheme.typography.bodySmall)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = {
                                        pendingTarget = null
                                        onDismissChallenge()
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("pairing_screen_cancel_btn")
                                ) { Text("Cancel") }
                                Button(
                                    onClick = {
                                        onApprovePairing(
                                            targetDevice,
                                            selectedScopes.toSet(),
                                            trustPermanently,
                                            if (trustPermanently) 720L else 1L
                                        )
                                        pendingTarget = null
                                    },
                                    enabled = selectedScopes.isNotEmpty(),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("pairing_screen_approve_btn")
                                ) { Text("Approve & Pair") }
                            }
                        }
                    }
                }
            }
        }

        if (discovered.isNotEmpty()) {
            item {
                ResponsiveContentSlot(maxWidthDp = 760) {
                    SectionHeader(title = "Discovered Network & BT Peers", subtitle = "${discovered.size} detected")
                }
            }
            items(discovered, key = { it.id }) { peer ->
                ResponsiveContentSlot(maxWidthDp = 760) {
                    LuxuryCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(peer.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("${peer.protocol.displayLabel} • ${peer.address}", style = AllInOneMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            OutlinedButton(onClick = { onAddDiscovered(peer) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                    }
                }
            }
        }

        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                SectionHeader(title = "Saved Devices Ready to Pair", subtitle = "${devices.size} total device(s)")
            }
        }
        items(devices, key = { it.id }) { dev ->
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryCard(highlightBorder = dev.isPaired) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                            GoldIconTile(icon = Icons.Filled.Link, highlighted = dev.isPaired)
                            Column(Modifier.weight(1f)) {
                                Text(dev.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${dev.protocol} • ${dev.address}", style = AllInOneMonoStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                StatusPillBadge(
                                    label = if (dev.isPaired) "Paired" else "Needs PIN",
                                    tone = if (dev.isPaired) StatusTone.SUCCESS else StatusTone.WARNING
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                pendingTarget = dev
                                onRequestPairing(dev)
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (dev.isPaired) "Re-Pair" else "Pair PIN")
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.size(24.dp)) }
    }
}
