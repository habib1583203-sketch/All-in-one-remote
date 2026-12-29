package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AppSettings
import com.example.data.model.AppLanguage
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.LuxuryGoldHeroCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CreamCanvasBg
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianElevated

/**
 * Screen 15 — Language & Theme personalization screen showcasing live Dark/Light/System
 * Champagne Gold preview cards, high-contrast toggle, and English / Urdu (RTL) / Pashto (RTL).
 */
@Composable
fun LanguageThemeScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleHighContrast: (Boolean) -> Unit
) {
    BackHandler(onBack = onBack)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("language_theme_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryGoldHeroCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        GoldIconTile(icon = Icons.Filled.Palette, highlighted = true)
                        Column {
                            Text("Appearance & Multilingual Control", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "Theme: ${settings.themeMode.label} • Language: ${settings.language.nativeLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                SectionHeader(
                    title = "Luxury Theme Selector",
                    subtitle = "Switch instantly between Black + Gold Dark and White + Gold Light"
                )
            }
        }

        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ThemePreviewCard(
                        title = "Black + Champagne Gold (Dark)",
                        subtitle = "Deep #080808 obsidian backdrop with #D9AD50 champagne gold highlights",
                        bgColor = ObsidianBg,
                        cardColor = ObsidianElevated,
                        goldColor = ChampagneGold,
                        inkColor = Color.White,
                        isSelected = settings.themeMode == AppThemeMode.DARK_GOLD,
                        icon = Icons.Filled.DarkMode,
                        onClick = { onSelectTheme(AppThemeMode.DARK_GOLD) },
                        modifier = Modifier.testTag("personalize_theme_dark")
                    )
                    ThemePreviewCard(
                        title = "White + Champagne Gold (Light)",
                        subtitle = "Clean #FFFFFF surface with warm #C99A35 champagne gold accents",
                        bgColor = CreamCanvasBg,
                        cardColor = Color(0xFFF7F7F7),
                        goldColor = BurnishedGold,
                        inkColor = Color(0xFF171717),
                        isSelected = settings.themeMode == AppThemeMode.LIGHT,
                        icon = Icons.Filled.LightMode,
                        onClick = { onSelectTheme(AppThemeMode.LIGHT) },
                        modifier = Modifier.testTag("personalize_theme_light")
                    )
                    ThemePreviewCard(
                        title = "Follow System Theme",
                        subtitle = "Automatically adapts to Android system dark/light preference",
                        bgColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        cardColor = MaterialTheme.colorScheme.surfaceContainer,
                        goldColor = MaterialTheme.colorScheme.primary,
                        inkColor = MaterialTheme.colorScheme.onSurface,
                        isSelected = settings.themeMode == AppThemeMode.SYSTEM,
                        icon = Icons.Filled.Palette,
                        onClick = { onSelectTheme(AppThemeMode.SYSTEM) },
                        modifier = Modifier.testTag("personalize_theme_system")
                    )
                    LuxuryCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("High-Contrast Accessibility", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("Sharper borders and stronger text contrast", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = settings.highContrast, onCheckedChange = onToggleHighContrast)
                        }
                    }
                }
            }
        }

        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                SectionHeader(
                    title = "Language & RTL Layout",
                    subtitle = "Full native localization with live RTL mirroring"
                )
            }
        }

        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        val selected = settings.language == lang
                        LuxuryCard(
                            highlightBorder = selected,
                            onClick = { onSelectLanguage(lang) },
                            modifier = Modifier.testTag("personalize_lang_${lang.code}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    GoldIconTile(icon = Icons.Filled.Language, highlighted = selected)
                                    Column {
                                        Text(lang.nativeLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = if (lang.isRtl) "Right-to-Left (RTL) layout active" else "Left-to-Right (LTR) layout",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (selected) {
                                    StatusPillBadge(label = "Active", tone = StatusTone.SUCCESS, icon = Icons.Filled.CheckCircle)
                                } else if (lang.isRtl) {
                                    StatusPillBadge(label = "RTL", tone = StatusTone.GOLD)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            ResponsiveContentSlot(maxWidthDp = 760) {
                LuxuryCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GoldIconTile(icon = Icons.Filled.Translate)
                            Column {
                                Text("Roman Urdu & Roman Pashto AI Support", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Always enabled in AI Assistant", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Text(
                            "Speak or type commands naturally in Roman Urdu (\"TV band karo\", \"AC 24 par rakho\") or Roman Pashto (\"TV chalu ka\") regardless of UI language.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.size(24.dp)) }
    }
}

@Composable
private fun ThemePreviewCard(
    title: String,
    subtitle: String,
    bgColor: Color,
    cardColor: Color,
    goldColor: Color,
    inkColor: Color,
    isSelected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LuxuryCard(
        highlightBorder = isSelected,
        onClick = onClick,
        modifier = modifier.heightIn(min = 72.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = bgColor,
                border = BorderStroke(1.25.dp, goldColor),
                modifier = Modifier.size(width = 58.dp, height = 48.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                    Surface(
                        color = cardColor,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(Modifier.size(8.dp).background(goldColor, RoundedCornerShape(4.dp)))
                            Icon(icon, null, tint = inkColor, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (isSelected) {
                Icon(Icons.Filled.CheckCircle, "Selected", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
