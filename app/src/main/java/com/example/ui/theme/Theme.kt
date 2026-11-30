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

val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalToggleTheme = staticCompositionLocalOf<() -> Unit> { {} }

val RoyalCobaltGradient = Brush.horizontalGradient(
    colors = listOf(TealEmerald, Color(0xFF0F766E))
)

val HeroPortfolioGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF111827), Color(0xFF1F2937))
)

val SlateCardGradient = Brush.linearGradient(
    colors = listOf(MidnightSlate, SlateElevated, Color(0xFF111827))
)

// Backwards-compatible gradient names
val BrushedGoldGradient = RoyalCobaltGradient
val DeepGoldGradient = RoyalCobaltGradient
val BlackTitaniumGradient = SlateCardGradient

private val LightColorScheme = lightColorScheme(
    primary = DeepNavyText,
    onPrimary = Color.White,
    primaryContainer = LightSurfaceVariant,
    onPrimaryContainer = DeepNavyText,
    secondary = TealEmerald,
    onSecondary = Color.White,
    secondaryContainer = TealContainerLight,
    onSecondaryContainer = OnTealContainerLight,
    tertiary = SkyCobalt,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE0F2FE),
    onTertiaryContainer = Color(0xFF0C4A6E),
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
    onErrorContainer = Color(0xFF991B1B)
)

private val DarkColorScheme = darkColorScheme(
    primary = TealEmeraldDark,
    onPrimary = Color(0xFF042F2E),
    primaryContainer = TealContainerDark,
    onPrimaryContainer = PlatinumBlueTint,
    secondary = TealEmeraldDark,
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF0F2E2B),
    onSecondaryContainer = CrispMintContainer,
    tertiary = SkyCobalt,
    onTertiary = DeepSpaceNavy,
    tertiaryContainer = Color(0xFF0F2B3D),
    onTertiaryContainer = Color(0xFFBAE6FD),
    background = DeepSpaceNavy,
    onBackground = PlatinumWhite,
    surface = MidnightSlate,
    onSurface = PlatinumWhite,
    surfaceVariant = SlateElevated,
    onSurfaceVariant = MutedSlateDark,
    outline = SlateBorderDark,
    error = Color(0xFFEF4444),
    onError = Color.White,
    errorContainer = Color(0xFF3F1518),
    onErrorContainer = Color(0xFFFEE2E2)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun neoBankBorderColor(isDark: Boolean = LocalIsDarkTheme.current): Color =
    if (isDark) SlateBorderDark.copy(alpha = 0.65f) else Color.Transparent

@Composable
fun luxuryGoldBorderColor(isDark: Boolean = LocalIsDarkTheme.current): Color =
    neoBankBorderColor(isDark)

@Composable
fun SmartMobileFinanceTheme(
    darkTheme: Boolean = false,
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
