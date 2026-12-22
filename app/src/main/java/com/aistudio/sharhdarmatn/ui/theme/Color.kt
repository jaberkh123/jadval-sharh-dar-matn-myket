package com.aistudio.sharhdarmatn.ui.theme

import androidx.compose.ui.graphics.Color

// Sky-Pearl Light Palette (high contrast, crisp modern editorial game look)
val LightBackground = Color(0xFFEBF6FC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE2F1FA)
val LightPrimary = Color(0xFF0277BD)
val LightPrimaryDark = Color(0xFF01579B)
val LightPrimaryBright = Color(0xFF0EA5E9)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightSecondary = Color(0xFF0D9488)
val LightSecondaryDark = Color(0xFF0F766E)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightOnBackground = Color(0xFF0F2537)
val LightOnSurface = Color(0xFF0F2537)
val LightOutline = Color(0xFFC4DCEC)
val LightError = Color(0xFFDC2626)
val LightErrorContainer = Color(0xFFFEE2E2)
val LightBlock = Color(0xFF1E293B)

// Warm Accent Tokens (Coins, Success, Photo/Duel)
val CoinGold = Color(0xFFF59E0B)
val CoinGoldDark = Color(0xFFB45309)
val CoinBg = Color(0xFFFFF7E0)
val CoinBorder = Color(0xFFFCD34D)
val SuccessGreen = Color(0xFF10B981)
val SuccessGreenDark = Color(0xFF047857)
val SuccessBg = Color(0xFFECFDF5)
val WarmOrange = Color(0xFFF97316)
val WarmOrangeDark = Color(0xFFC2410C)
val RoyalIndigo = Color(0xFF4338CA)

// Custom Dark Palette based on ["#04151f","#183a37","#efd6ac","#c44900","#432534"]
val DarkBackground = Color(0xFF04151F)
val DarkSurface = Color(0xFF183A37)
val DarkPrimary = Color(0xFFC44900)
val DarkOnPrimary = Color(0xFFEFD6AC)
val DarkSecondary = Color(0xFF432534)
val DarkOnSecondary = Color(0xFFEFD6AC)
val DarkOnBackground = Color(0xFFEFD6AC)
val DarkOnSurface = Color(0xFFEFD6AC)

val DarkBlock = Color(0xFF04151F)
val CellDarkBg = Color(0xFF183A37)

// Crossword cell states (correct = blue, incorrect = red per HelpScreen)
val IncorrectLight = Color(0xFFFFE4E6)
val IncorrectDark = Color(0xFF432534)
val IncorrectTextLight = Color(0xFFDC2626)
val IncorrectTextDark = Color(0xFFFF7A45)

val CorrectLight = Color(0xFFD6F0FF)
val CorrectDark = Color(0xFF183A37)
val CorrectTextLight = Color(0xFF0369A1)
val CorrectTextDark = Color(0xFFEFD6AC)

val EmptyCellLight = Color.White
val EmptyCellDark = Color(0xFF183A37)

val SelectedLight = Color(0xFF93D5FD)
val SelectedDark = Color(0xFFC44900)
val HighlightedLight = Color(0xFFD8EEFF)
val HighlightedDark = Color(0xFF635A22)

// Per-GameMode color palettes
data class GameModeColors(
    val primary: Color,
    val primaryLight: Color,
    val primaryContainer: Color,
    val cardBg: Color,
    val headerBg: Color,
    val accentText: Color,
    val starTint: Color,
)

val EasyModeColors = GameModeColors(
    primary = Color(0xFF0277BD),
    primaryLight = Color(0xFFE0F2FE),
    primaryContainer = Color(0xFFBAE6FD),
    cardBg = Color(0xFFFFFFFF),
    headerBg = Color(0xFFE0F2FE),
    accentText = Color(0xFF0277BD),
    starTint = Color(0xFF0EA5E9),
)

val HardModeColors = GameModeColors(
    primary = Color(0xFFE65100),
    primaryLight = Color(0xFFFFF3E0),
    primaryContainer = Color(0xFFFFE0B2),
    cardBg = Color(0xFFFFFFFF),
    headerBg = Color(0xFFFFE0B2),
    accentText = Color(0xFFE65100),
    starTint = Color(0xFFFF9800),
)

val BigGridModeColors = GameModeColors(
    primary = Color(0xFF6A1B9A),
    primaryLight = Color(0xFFF3E5F5),
    primaryContainer = Color(0xFFE1BEE7),
    cardBg = Color(0xFFFFFFFF),
    headerBg = Color(0xFFE1BEE7),
    accentText = Color(0xFF6A1B9A),
    starTint = Color(0xFFAB47BC),
)
