package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Flagship Smart Home Identity: Deep Black + Champagne Gold (Dark Theme)
val ObsidianBg = Color(0xFF080808)          // Main background #080808
val ObsidianSurface = Color(0xFF111111)     // Secondary background #111111
val ObsidianElevated = Color(0xFF191919)    // Cards #191919
val ObsidianHigh = Color(0xFF222222)        // Elevated surfaces #222222
val ObsidianHighest = Color(0xFF2B2B2B)
val ObsidianOutline = Color(0xFF343028)
val ObsidianOutlineSubtle = Color(0xFF24221D)

val ChampagneGold = Color(0xFFD9AD50)       // Primary gold #D9AD50
val BrightGold = Color(0xFFF5D98B)          // Light gold #F5D98B
val DeepGoldContainer = Color(0xFF2B2210)
val OnDeepGold = Color(0xFFF5D98B)
val SoftGoldInk = Color(0xFF140F02)

val IvoryOnDark = Color(0xFFFFFFFF)         // Text primary #FFFFFF
val MutedOnDark = Color(0xFFA8A8A8)         // Text secondary #A8A8A8

// Clean White + Champagne Gold (Light Theme)
val CreamCanvasBg = Color(0xFFFFFFFF)       // Main background #FFFFFF
val CreamSurface = Color(0xFFFFFFFF)        // Cards #FFFFFF
val CreamLow = Color(0xFFF7F7F7)            // Secondary background #F7F7F7
val CreamElevated = Color(0xFFFFFFFF)       // Cards #FFFFFF
val CreamHigh = Color(0xFFF2EFE8)
val CreamHighest = Color(0xFFEAE4D7)
val CreamOutline = Color(0xFFD1C6AF)
val CreamOutlineSubtle = Color(0xFFE8E2D5)

val BurnishedGold = Color(0xFFC99A35)       // Light Primary gold #C99A35
val AntiqueBronze = Color(0xFF7D5D14)
val LightGoldContainer = Color(0xFFFBF2DB)
val OnLightGoldContainer = Color(0xFF2C1F02)
val CharcoalOnCream = Color(0xFF171717)     // Light Text primary #171717
val MutedOnCream = Color(0xFF777777)        // Light Text secondary #777777

// Semantic Status Colors (Dark Mode Pill Pairs & Raw Accents)
val StatusEmerald = Color(0xFF3EE08C)
val StatusEmeraldDark = Color(0xFF0E3220)
val StatusAmber = Color(0xFFF2B649)
val StatusAmberDark = Color(0xFF362608)
val StatusCrimson = Color(0xFFF46A6A)
val StatusCrimsonDark = Color(0xFF381215)
val StatusSteel = Color(0xFF7CB4F0)
val StatusSteelDark = Color(0xFF132539)

// Semantic Status Colors (Light Mode Pill Pairs)
val StatusEmeraldLightFg = Color(0xFF0C683B)
val StatusEmeraldLightBg = Color(0xFFDDF6E8)
val StatusAmberLightFg = Color(0xFF825000)
val StatusAmberLightBg = Color(0xFFFCEBC8)
val StatusCrimsonLightFg = Color(0xFFA61D22)
val StatusCrimsonLightBg = Color(0xFFFBE0E1)
val StatusSteelLightFg = Color(0xFF19538E)
val StatusSteelLightBg = Color(0xFFDFEEFC)

val LuxuryGoldLinearBrush = Brush.linearGradient(
    colors = listOf(ChampagneGold, BrightGold)
)

val LuxuryGoldSubtleTintDark = Brush.linearGradient(
    colors = listOf(Color(0xFF241D0F), Color(0xFF17140E), Color(0xFF191919))
)

val LuxuryGoldSubtleTintLight = Brush.linearGradient(
    colors = listOf(Color(0xFFFFF8E8), Color(0xFFFDFBF4), Color(0xFFFFFFFF))
)
