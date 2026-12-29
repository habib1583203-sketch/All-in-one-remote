package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class AppThemeMode(val storageKey: String, val label: String) {
    DARK_GOLD("dark_gold", "Black & Gold"),
    LIGHT("light", "Clean White & Gold"),
    SYSTEM("system", "System");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: DARK_GOLD
    }
}

@Immutable
data class SemanticStatusColors(
    val successBg: Color,
    val successFg: Color,
    val warningBg: Color,
    val warningFg: Color,
    val errorBg: Color,
    val errorFg: Color,
    val infoBg: Color,
    val infoFg: Color
)

private val DarkSemanticStatusColors = SemanticStatusColors(
    successBg = StatusEmeraldDark,
    successFg = StatusEmerald,
    warningBg = StatusAmberDark,
    warningFg = StatusAmber,
    errorBg = StatusCrimsonDark,
    errorFg = StatusCrimson,
    infoBg = StatusSteelDark,
    infoFg = StatusSteel
)

private val LightSemanticStatusColors = SemanticStatusColors(
    successBg = StatusEmeraldLightBg,
    successFg = StatusEmeraldLightFg,
    warningBg = StatusAmberLightBg,
    warningFg = StatusAmberLightFg,
    errorBg = StatusCrimsonLightBg,
    errorFg = StatusCrimsonLightFg,
    infoBg = StatusSteelLightBg,
    infoFg = StatusSteelLightFg
)

val LocalStatusColors = staticCompositionLocalOf { DarkSemanticStatusColors }
val LocalIsDarkLuxuryTheme = staticCompositionLocalOf { true }

val MaterialTheme.statusColors: SemanticStatusColors
    @Composable
    @ReadOnlyComposable
    get() = LocalStatusColors.current

val MaterialTheme.isDarkLuxury: Boolean
    @Composable
    @ReadOnlyComposable
    get() = LocalIsDarkLuxuryTheme.current

private val BlackGoldDarkScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = SoftGoldInk,
    primaryContainer = DeepGoldContainer,
    onPrimaryContainer = OnDeepGold,
    secondary = BrightGold,
    onSecondary = SoftGoldInk,
    secondaryContainer = ObsidianHigh,
    onSecondaryContainer = IvoryOnDark,
    tertiary = StatusEmerald,
    onTertiary = SoftGoldInk,
    tertiaryContainer = StatusEmeraldDark,
    onTertiaryContainer = StatusEmerald,
    background = ObsidianBg,
    onBackground = IvoryOnDark,
    surface = ObsidianSurface,
    onSurface = IvoryOnDark,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = MutedOnDark,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianElevated,
    surfaceContainerHigh = ObsidianHigh,
    surfaceContainerHighest = ObsidianHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = StatusCrimson,
    onError = Color.White,
    errorContainer = StatusCrimsonDark,
    onErrorContainer = Color(0xFFFFB4AB)
)

private val CreamGoldLightScheme = lightColorScheme(
    primary = BurnishedGold,
    onPrimary = CharcoalOnCream,
    primaryContainer = LightGoldContainer,
    onPrimaryContainer = OnLightGoldContainer,
    secondary = AntiqueBronze,
    onSecondary = Color.White,
    secondaryContainer = CreamLow,
    onSecondaryContainer = CharcoalOnCream,
    tertiary = StatusEmeraldLightFg,
    onTertiary = Color.White,
    tertiaryContainer = StatusEmeraldLightBg,
    onTertiaryContainer = Color(0xFF06371E),
    background = CreamCanvasBg,
    onBackground = CharcoalOnCream,
    surface = CreamSurface,
    onSurface = CharcoalOnCream,
    surfaceVariant = CreamLow,
    onSurfaceVariant = MutedOnCream,
    surfaceContainerLowest = CreamCanvasBg,
    surfaceContainerLow = CreamLow,
    surfaceContainer = CreamSurface,
    surfaceContainerHigh = CreamLow,
    surfaceContainerHighest = CreamHigh,
    outline = CreamOutline,
    outlineVariant = CreamOutlineSubtle,
    error = StatusCrimsonLightFg,
    onError = Color.White,
    errorContainer = StatusCrimsonLightBg,
    onErrorContainer = Color(0xFF410002)
)

private val HighContrastDarkScheme = BlackGoldDarkScheme.copy(
    background = Color.Black,
    surface = Color(0xFF0D0D0D),
    surfaceContainer = Color(0xFF151515),
    surfaceContainerHigh = Color(0xFF1E1E1E),
    primary = Color(0xFFFFDC66),
    onPrimary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFFE0DAD0),
    outline = Color(0xFFF5D98B),
    outlineVariant = Color(0xFF8C7228)
)

private val HighContrastLightScheme = CreamGoldLightScheme.copy(
    background = Color.White,
    surface = Color.White,
    surfaceContainer = Color(0xFFFAF6EE),
    surfaceContainerLow = Color(0xFFF2EDE0),
    primary = Color(0xFF7D5A08),
    onPrimary = Color.White,
    onBackground = Color.Black,
    onSurface = Color.Black,
    onSurfaceVariant = Color(0xFF2B261E),
    outline = Color.Black,
    outlineVariant = Color(0xFF4E4332)
)

val AllInOneShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/**
 * Global dual-theme visual identity for ALL IN ONE REMOTE:
 * - Deep Black & Champagne Gold (`DARK_GOLD`)
 * - Clean White & Champagne Gold (`LIGHT`)
 * - System follow (`SYSTEM`)
 */
@Composable
fun AllInOneRemoteTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK_GOLD,
    highContrast: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.DARK_GOLD -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = when {
        useDark && highContrast -> HighContrastDarkScheme
        useDark -> BlackGoldDarkScheme
        !useDark && highContrast -> HighContrastLightScheme
        else -> CreamGoldLightScheme
    }
    val statusColors = if (useDark) DarkSemanticStatusColors else LightSemanticStatusColors

    CompositionLocalProvider(
        LocalStatusColors provides statusColors,
        LocalIsDarkLuxuryTheme provides useDark
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AllInOneTypography,
            shapes = AllInOneShapes,
            content = content
        )
    }
}
