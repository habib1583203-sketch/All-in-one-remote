package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppSettings
import com.example.data.model.AppLanguage
import com.example.data.model.HardwareCapabilities
import com.example.ui.components.BundledAssetImage
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.LuxuryGoldHeroCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LuxuryGoldLinearBrush
import com.example.ui.theme.statusColors
import kotlinx.coroutines.launch

private data class OnboardingSlide(
    val badge: String,
    val title: String,
    val description: String,
    val icon: ImageVector
)

/**
 * Screen 02 — Flagship Welcome & Onboarding Screen.
 * Interactive 3-slide feature pager, Black+Gold / White+Gold selector, EN/UR/PS selector,
 * honest hardware verification, and Zero-Trust Pledge.
 */
@Composable
fun OnboardingScreen(
    settings: AppSettings,
    hardware: HardwareCapabilities,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit = {},
    onContinue: () -> Unit
) {
    val slides = remember {
        listOf(
            OnboardingSlide(
                badge = "UNIVERSAL HUB",
                title = "Control your devices.",
                description = "Command Smart TVs, ACs, Fans, Windows PCs, Android Companions, and Smart Home appliances from one fast interface.",
                icon = Icons.Filled.SettingsRemote
            ),
            OnboardingSlide(
                badge = "SMART HOME",
                title = "Connect your smart home.",
                description = "Discover authorized Wi-Fi, Bluetooth, BLE, and IR devices with honest hardware checks and encrypted 6-digit PIN pairing.",
                icon = Icons.Filled.VerifiedUser
            ),
            OnboardingSlide(
                badge = "ALL-IN-ONE AI",
                title = "Manage everything from one app.",
                description = "Speak or type in English, Urdu, Pashto, or Roman Urdu/Pashto with Gemini AI + offline control and two-step safety checks.",
                icon = Icons.Filled.AutoAwesome
            )
        )
    }
    val pagerState = rememberPagerState(pageCount = { slides.size })
    val scope = rememberCoroutineScope()
    var showLearnMore by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top Brand Pill Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GoldIconTile(
                            icon = Icons.Filled.SettingsRemote,
                            contentDescription = "All In One Remote",
                            highlighted = true
                        )
                        Column {
                            Text(
                                text = "ALL IN ONE REMOTE",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Flagship Ecosystem Control",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPillBadge(label = "v${hardware.sdkInt}", tone = StatusTone.GOLD)
                }

                // Hero Ecosystem Illustration with Scrim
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
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0x22080808),
                                        Color(0xCC080808)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Smart Home • PC • Screen Share",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFF5D98B)
                        )
                        Text(
                            text = "Welcome to Your Control Center",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 3-Slide Feature Walkthrough + Interactive Page Indicators
                LuxuryGoldHeroCard(modifier = Modifier.testTag("onboarding_pager_card")) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxWidth()
                    ) { page ->
                        val slide = slides[page]
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GoldIconTile(icon = slide.icon, highlighted = false, size = 40.dp, iconSize = 20.dp)
                                StatusPillBadge(label = slide.badge, tone = StatusTone.GOLD)
                            }
                            Text(
                                text = slide.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = slide.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(slides.size) { index ->
                                val active = pagerState.currentPage == index
                                val dotColor by animateColorAsState(
                                    targetValue = if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline,
                                    animationSpec = tween(220),
                                    label = "dot_color"
                                )
                                Surface(
                                    onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                                    shape = RoundedCornerShape(999.dp),
                                    color = dotColor,
                                    modifier = Modifier
                                        .height(10.dp)
                                        .width(if (active) 28.dp else 10.dp)
                                ) {}
                            }
                        }
                        TextButton(
                            onClick = {
                                val next = (pagerState.currentPage + 1) % slides.size
                                scope.launch { pagerState.animateScrollToPage(next) }
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(if (pagerState.currentPage < slides.lastIndex) "Next Tip" else "Review Again")
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                // Language Picker (supports RTL Urdu & Pashto immediately)
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Language, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Language / زبان / ژبه", style = MaterialTheme.typography.titleMedium)
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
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

                // Theme Palette Selector
                LuxuryCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.Palette, null, tint = MaterialTheme.colorScheme.primary)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Theme & Visual Identity", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Graphite • Clean White • Champagne Gold",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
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

                // Honest Hardware Capability Check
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

                // Primary Get Started + Secondary Learn More CTA Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showLearnMore = true },
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("onboarding_learn_more_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Learn More", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = onContinue,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("onboarding_continue_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Get Started", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showLearnMore) {
        AlertDialog(
            onDismissRequest = { showLearnMore = false },
            icon = { Icon(Icons.Filled.Shield, null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("How ALL IN ONE REMOTE Works") },
            text = {
                Text(
                    "• Local-First Control: Wi-Fi mDNS/SSDP, Bluetooth/BLE, and Consumer IR commands execute directly on your device.\n" +
                        "• Companion Ecosystem: Connect seamlessly with Windows PC Receiver, Android Companion, and Web Dashboard via PIN-verified sessions.\n" +
                        "• Optional Cloud & Gemini AI: Sign in optionally for Spark free-tier encrypted Firestore backup and App Check protected AI planning.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(onClick = { showLearnMore = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Got It")
                }
            }
        )
    }
}

@Composable
private fun HardwareRow(
    icon: ImageVector,
    label: String,
    available: Boolean,
    fallbackNote: String
) {
    val sc = MaterialTheme.statusColors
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
            tint = if (available) sc.successFg else sc.warningFg,
            modifier = Modifier.size(20.dp)
        )
    }
}
