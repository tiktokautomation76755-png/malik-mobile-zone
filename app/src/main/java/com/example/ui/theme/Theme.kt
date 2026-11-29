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

val RoyalCobaltGradient = Brush.horizontalGradient(
    colors = listOf(RoyalCobaltBlue, CobaltBrightBlue)
)

val HeroPortfolioGradient = Brush.linearGradient(
    colors = listOf(RoyalIndigo, RoyalCobaltBlue, SkyCobalt)
)

val SlateCardGradient = Brush.linearGradient(
    colors = listOf(MidnightSlate, SlateElevated, Color(0xFF0B132B))
)

// Backwards-compatible gradient names mapped to Royal Cobalt & Midnight Slate
val BrushedGoldGradient = RoyalCobaltGradient
val DeepGoldGradient = Brush.horizontalGradient(
    colors = listOf(RoyalIndigo, RoyalCobaltBlue)
)
val BlackTitaniumGradient = SlateCardGradient

private val LightColorScheme = lightColorScheme(
    primary = RoyalCobaltBlue,
    onPrimary = Color.White,
    primaryContainer = CobaltContainerLight,
    onPrimaryContainer = OnCobaltContainerLight,
    secondary = LuxuryEmerald,
    onSecondary = Color.White,
    secondaryContainer = CrispMintContainer,
    onSecondaryContainer = Color(0xFF032E20),
    tertiary = ElectricCyan,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCFFAFE),
    onTertiaryContainer = Color(0xFF083344),
    background = PearlWhiteBg,
    onBackground = DeepNavyText,
    surface = PureWhiteCard,
    onSurface = DeepNavyText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = MutedSlateLight,
    outline = LightBorder,
    error = StatusCrimsonAlert,
    onError = Color.White,
    errorContainer = StatusCrimsonContainer,
    onErrorContainer = Color(0xFF881337)
)

private val DarkColorScheme = darkColorScheme(
    primary = CobaltBrightBlue,
    onPrimary = Color.White,
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = PlatinumBlueTint,
    secondary = LuxuryEmerald,
    onSecondary = Color(0xFF022C22),
    secondaryContainer = Color(0xFF0A2E23),
    onSecondaryContainer = CrispMintContainer,
    tertiary = ElectricCyan,
    onTertiary = DeepSpaceNavy,
    tertiaryContainer = Color(0xFF0B2F3D),
    onTertiaryContainer = Color(0xFFA5F3FC),
    background = DeepSpaceNavy,
    onBackground = PlatinumWhite,
    surface = MidnightSlate,
    onSurface = PlatinumWhite,
    surfaceVariant = SlateElevated,
    onSurfaceVariant = MutedSlateDark,
    outline = SlateBorderDark,
    error = StatusCrimsonAlert,
    onError = Color.White,
    errorContainer = Color(0xFF3F1221),
    onErrorContainer = Color(0xFFFFE4E6)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun neoBankBorderColor(isDark: Boolean = LocalIsDarkTheme.current): Color =
    if (isDark) SlateBorderDark else LightBorder

@Composable
fun luxuryGoldBorderColor(isDark: Boolean = LocalIsDarkTheme.current): Color =
    neoBankBorderColor(isDark)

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
