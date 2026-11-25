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

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = EmeraldSecondary,
    onSecondary = Color.White,
    secondaryContainer = SurfaceMuted,
    onSecondaryContainer = CharcoalText,
    tertiary = GoldAccent,
    onTertiary = Color(0xFF1F1600),
    tertiaryContainer = GoldContainer,
    onTertiaryContainer = OnGoldContainer,
    background = AlabasterBg,
    onBackground = CharcoalText,
    surface = SurfaceWhite,
    onSurface = CharcoalText,
    surfaceVariant = SurfaceMuted,
    onSurfaceVariant = MutedText,
    outline = OutlineSubtle,
    error = StatusCrimsonAlert,
    onError = Color.White,
    errorContainer = StatusCrimsonContainer,
    onErrorContainer = StatusCrimsonAlert
)

private val DarkColorScheme = darkColorScheme(
    primary = CrispMint,
    onPrimary = DarkOnEmerald,
    primaryContainer = Color(0xFF0D4536),
    onPrimaryContainer = CrispMintContainer,
    secondary = Color(0xFF34D399),
    onSecondary = DarkOnEmerald,
    secondaryContainer = ObsidianSurfaceElevated,
    onSecondaryContainer = Color(0xFFD5EBE4),
    tertiary = GoldAccent,
    onTertiary = Color(0xFF1E1600),
    tertiaryContainer = Color(0xFF3E3008),
    onTertiaryContainer = GoldContainer,
    background = ObsidianBg,
    onBackground = Color(0xFFEAF3F1),
    surface = ObsidianSurface,
    onSurface = Color(0xFFEAF3F1),
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = Color(0xFFA0B8B5),
    outline = ObsidianOutline,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF5A1616),
    onErrorContainer = Color(0xFFFEE2E2)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun SmartMobileFinanceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
