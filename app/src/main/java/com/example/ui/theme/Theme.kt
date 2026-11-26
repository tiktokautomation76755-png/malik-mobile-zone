package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val LocalIsDarkTheme = staticCompositionLocalOf { true }
val LocalToggleTheme = staticCompositionLocalOf<() -> Unit> { {} }

val BrushedGoldGradient = Brush.horizontalGradient(
    colors = listOf(ChampagneGold, ChampagneGoldBright, ChampagneGold)
)

val DeepGoldGradient = Brush.horizontalGradient(
    colors = listOf(DeepMetallicGold, ChampagneGold)
)

val BlackTitaniumGradient = Brush.linearGradient(
    colors = listOf(BlackTitaniumStart, BlackTitaniumMid, BlackTitaniumEnd)
)

private val LightColorScheme = lightColorScheme(
    primary = DeepMetallicGold,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFAF1D6),
    onPrimaryContainer = Color(0xFF332400),
    secondary = LuxuryEmerald,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF032E20),
    tertiary = ChampagneGold,
    onTertiary = RoyalMidnightBlack,
    tertiaryContainer = GoldContainer,
    onTertiaryContainer = OnGoldContainer,
    background = IvoryPearlBg,
    onBackground = ObsidianInkText,
    surface = PureWhiteCard,
    onSurface = ObsidianInkText,
    surfaceVariant = PearlSurfaceVariant,
    onSurfaceVariant = WarmSlateText,
    outline = LightGoldBorder,
    error = StatusCrimsonAlert,
    onError = Color.White,
    errorContainer = StatusCrimsonContainer,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColorScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = RoyalMidnightBlack,
    primaryContainer = Color(0xFF2B230B),
    onPrimaryContainer = ChampagneGoldBright,
    secondary = LuxuryEmerald,
    onSecondary = Color(0xFF022C22),
    secondaryContainer = Color(0xFF0A2E23),
    onSecondaryContainer = CrispMintContainer,
    tertiary = ChampagneGoldBright,
    onTertiary = RoyalMidnightBlack,
    tertiaryContainer = Color(0xFF362B0E),
    onTertiaryContainer = ChampagneGoldBright,
    background = RoyalMidnightBlack,
    onBackground = CrispOffWhite,
    surface = CarbonGlassSurface,
    onSurface = CrispOffWhite,
    surfaceVariant = CarbonGlassElevated,
    onSurfaceVariant = SlateMutedText,
    outline = GoldHairlineBorder,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF3D1216),
    onErrorContainer = Color(0xFFFEE2E2)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun luxuryGoldBorderColor(isDark: Boolean = LocalIsDarkTheme.current): Color =
    if (isDark) GoldHairlineBorder else LightGoldBorder

@Composable
fun SmartMobileFinanceTheme(
    darkTheme: Boolean = true,
    onToggleTheme: () -> Unit = {},
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalToggleTheme provides onToggleTheme
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
