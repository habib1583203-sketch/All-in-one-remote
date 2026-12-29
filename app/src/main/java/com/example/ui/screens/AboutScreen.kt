package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.contracts.PlatformArchitectureCatalog
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.LuxuryGoldHeroCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone

/**
 * Screen 16 — About Application screen featuring golden emblem, version info,
 * privacy/security disclosures, multilingual highlights, and platform architecture catalog.
 */
@Composable
fun AboutScreen(
    versionName: String,
    versionCode: Int,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("about_application_screen"),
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
                        GoldIconTile(
                            icon = Icons.Filled.SettingsRemote,
                            contentDescription = "ALL IN ONE REMOTE emblem",
                            size = 68.dp,
                            iconSize = 36.dp,
                            highlighted = true
                        )
                        Text(
                            text = "ALL IN ONE REMOTE",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Version $versionName (Build $versionCode)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPillBadge(label = "Black + Gold Luxury", tone = StatusTone.GOLD)
                            StatusPillBadge(label = "Zero-Trust Ready", tone = StatusTone.SUCCESS, icon = Icons.Filled.VerifiedUser)
                        }
                    }
                }
            }
        }

        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GoldIconTile(icon = Icons.Filled.Security)
                            Text("Developer, Privacy & Legal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "Package Identity: com.aistudio.allinoneremote.qrxkmz • Version $versionName (Build $versionCode)\n" +
                                "Repository: habib1583203-sketch/All-in-one-remote",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("Privacy Policy", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "Device credentials, pairing PIN challenges, and HMAC-SHA256 session keys remain strictly local on-device. Optional Google Sign-In & Firestore sync store only non-secret device profiles, rooms, groups, automations, and SHA-256 backup checksums.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text("Terms & Conditions", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "Use only with devices and local networks you own or are explicitly authorized to control. Gemini AI routes via Firebase AI Logic & App Check without embedded API keys. MediaProjection screen sharing requires explicit per-session user consent.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text("Open-Source Licenses", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "Built with Android Jetpack Compose, Material 3, Room, DataStore, Kotlin Coroutines/Flow, Credential Manager, Firebase Android SDK (Apache 2.0), and Coil / kotlinx.serialization (Apache 2.0).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GoldIconTile(icon = Icons.Filled.Language)
                            Text("Multilingual & Ecosystem Support", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "Full UI localization in English (LTR), اردو (RTL), and پښتو (RTL), plus conversational AI voice & text parsing for Roman Urdu and Roman Pashto. Connects seamlessly to Windows Receiver (.NET 8), Android Companion, and Web Dashboard.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                SectionHeader(
                    title = "Platform Architecture Modules",
                    subtitle = "${PlatformArchitectureCatalog.modules.size} integrated core modules"
                )
            }
        }

        items(PlatformArchitectureCatalog.modules, key = { it.number }) { mod ->
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GoldIconTile(icon = Icons.Filled.Info, size = 36.dp, iconSize = 18.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${mod.number}. ${mod.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(mod.phase01Status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.size(24.dp)) }
    }
}
