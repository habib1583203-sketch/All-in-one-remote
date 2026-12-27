package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppSettings
import com.example.data.model.AppLanguage
import com.example.data.model.HardwareCapabilities
import com.example.ui.components.BundledAssetImage
import com.example.ui.components.LuxuryCard
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald

@Composable
fun OnboardingScreen(
    settings: AppSettings,
    hardware: HardwareCapabilities,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onContinue: () -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(22.dp))
                ) {
                    BundledAssetImage(
                        drawableRes = R.drawable.img_ecosystem_hub_1798333210988,
                        contentDescription = "All In One Remote ecosystem hub",
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Text(
                    text = "ALL IN ONE REMOTE",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "One secure, global ecosystem for your Android hub, Windows PC Receiver, Android Companion, and Web Dashboard — local-first, honest compatibility, and optional AI.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Language picker (supports RTL Urdu & Pashto immediately)
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Language, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Language / زبان / ژبه", style = MaterialTheme.typography.titleMedium)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = settings.language == lang,
                                    onClick = { onSelectLanguage(lang) },
                                    label = { Text(lang.nativeLabel) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("onboard_lang_${lang.code}")
                                )
                            }
                        }
                    }
                }

                // Theme picker
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Appearance", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onSelectTheme(mode) },
                                    label = { Text(mode.label) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("onboard_theme_${mode.storageKey}")
                                )
                            }
                        }
                    }
                }

                // Honest hardware capability check
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Device Hardware Check", style = MaterialTheme.typography.titleMedium)
                        HardwareRow(Icons.Filled.SettingsRemote, "Infrared Blaster", hardware.hasIrEmitter, "External bridge needed if absent")
                        HardwareRow(Icons.Filled.Wifi, "Wi-Fi / LAN", hardware.hasWifi, "Required for local discovery")
                        HardwareRow(Icons.Filled.Bluetooth, "Bluetooth / BLE", hardware.hasBluetooth, "OS pairing required")
                        HardwareRow(Icons.Filled.Mic, "Voice Input", hardware.hasSpeechRecognizer, "Push-to-talk consent only")
                    }
                }

                LuxuryCard(highlightBorder = true) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Filled.Shield, null, tint = MaterialTheme.colorScheme.primary)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Zero-Trust Privacy Pledge", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "All data stays locally in Room SQLite. No hidden remote access, no continuous listening, no embedded API keys, and sensitive devices require explicit 2-step confirmation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Button(
                    onClick = onContinue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("onboarding_continue_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Enter Control Hub", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun HardwareRow(
    icon: ImageVector,
    label: String,
    available: Boolean,
    fallbackNote: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Column {
                Text(label, style = MaterialTheme.typography.bodyMedium)
                if (!available) {
                    Text(fallbackNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Icon(
            imageVector = if (available) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
            contentDescription = if (available) "Available" else "Unavailable",
            tint = if (available) StatusEmerald else StatusAmber,
            modifier = Modifier.size(18.dp)
        )
    }
}
