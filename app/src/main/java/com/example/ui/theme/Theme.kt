package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class AppThemeMode(val storageKey: String, val label: String) {
    DARK_GOLD("dark_gold", "Black & Gold"),
    LIGHT("light", "Light"),
    SYSTEM("system", "System");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: DARK_GOLD
    }
}

private val BlackGoldDarkScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = SoftGoldInk,
    primaryContainer = DeepGoldContainer,
    onPrimaryContainer = OnDeepGold,
    secondary = BrightGold,
    onSecondary = SoftGoldInk,
    secondaryContainer = ObsidianHighest,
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
    surfaceContainerHigh = ObsidianHighest,
    surfaceContainerHighest = Color(0xFF2B303B),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = StatusCrimson,
    onError = Color.White,
    errorContainer = StatusCrimsonDark,
    onErrorContainer = Color(0xFFFFB4AB)
)

private val ProfessionalLightScheme = lightColorScheme(
    primary = AntiqueGold,
    onPrimary = Color.White,
    primaryContainer = LightGoldContainer,
    onPrimaryContainer = OnLightGoldContainer,
    secondary = Color(0xFF5D4B1B),
    onSecondary = Color.White,
    secondaryContainer = SoftSandElevated,
    onSecondaryContainer = CharcoalOnLight,
    tertiary = Color(0xFF157A4B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1F2DF),
    onTertiaryContainer = Color(0xFF0A3923),
    background = WarmIvoryBg,
    onBackground = CharcoalOnLight,
    surface = PureWhiteSurface,
    onSurface = CharcoalOnLight,
    surfaceVariant = SoftSandElevated,
    onSurfaceVariant = MutedOnLight,
    surfaceContainerLowest = PureWhiteSurface,
    surfaceContainerLow = Color(0xFFFCFBF8),
    surfaceContainer = SoftSandElevated,
    surfaceContainerHigh = SoftSandHighest,
    surfaceContainerHighest = Color(0xFFDDD7CB),
    outline = SandOutline,
    outlineVariant = Color(0xFFE7E2D8),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val HighContrastDarkScheme = BlackGoldDarkScheme.copy(
    background = Color.Black,
    surface = Color(0xFF0A0A0C),
    primary = Color(0xFFFFD95A),
    onPrimary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White,
    outline = Color(0xFFD4AF37)
)

private val HighContrastLightScheme = ProfessionalLightScheme.copy(
    background = Color.White,
    surface = Color.White,
    primary = Color(0xFF5F4500),
    onBackground = Color.Black,
    onSurface = Color.Black,
    outline = Color.Black
)

val AllInOneShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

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
        highContrast -> HighContrastLightScheme
        else -> ProfessionalLightScheme
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AllInOneTypography,
        shapes = AllInOneShapes,
        content = content
    )
}
