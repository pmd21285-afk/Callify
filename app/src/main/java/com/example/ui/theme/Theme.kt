package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private fun darkSchemeFor(appTheme: String) = when (appTheme) {
    "crimson" -> darkColorScheme(
        primary = CallifyRedBright,
        onPrimary = Color.White,
        primaryContainer = CallifyRedDarkContainer,
        onPrimaryContainer = CallifyRedLightContainer,
        secondary = CallifyEmerald,
        onSecondary = CallifyOnEmerald,
        secondaryContainer = DarkSurfaceVariant,
        onSecondaryContainer = DarkOnSurface,
        tertiary = CallifyYellowBright,
        onTertiary = Color(0xFF1F1600),
        background = DarkBackground,
        onBackground = DarkOnSurface,
        surface = DarkSurface,
        onSurface = DarkOnSurface,
        surfaceVariant = DarkSurfaceVariant,
        onSurfaceVariant = DarkOnSurfaceMuted,
        outline = DarkOutline,
        error = CallRed,
        onError = Color.White
    )
    "gold" -> darkColorScheme(
        primary = CallifyYellow,
        onPrimary = Color(0xFF1A1200),
        primaryContainer = CallifyYellowDarkContainer,
        onPrimaryContainer = CallifyYellowLightContainer,
        secondary = CallifyRed,
        onSecondary = Color.White,
        secondaryContainer = CallifyRedDarkContainer,
        onSecondaryContainer = CallifyRedLightContainer,
        tertiary = CallifyYellowBright,
        onTertiary = Color(0xFF1A1200),
        background = Color(0xFF0D0D0D),
        onBackground = Color(0xFFF5F3EE),
        surface = Color(0xFF151515),
        onSurface = Color(0xFFF5F3EE),
        surfaceVariant = Color(0xFF222222),
        onSurfaceVariant = Color(0xFFA09A8E),
        outline = Color(0xFF333333),
        error = CallRed,
        onError = Color.White
    )
    else -> darkColorScheme(
        primary = CallifyEmerald,
        onPrimary = CallifyOnEmerald,
        primaryContainer = CallifyEmeraldDarkContainer,
        onPrimaryContainer = CallifyEmeraldLightContainer,
        secondary = CallifyEmeraldDeep,
        onSecondary = CallifyOnEmerald,
        secondaryContainer = DarkSurfaceVariant,
        onSecondaryContainer = DarkOnSurface,
        tertiary = AdminGold,
        onTertiary = Color(0xFF241B00),
        background = DarkBackground,
        onBackground = DarkOnSurface,
        surface = DarkSurface,
        onSurface = DarkOnSurface,
        surfaceVariant = DarkSurfaceVariant,
        onSurfaceVariant = DarkOnSurfaceMuted,
        outline = DarkOutline,
        error = CallRed,
        onError = Color.White
    )
}

private fun lightSchemeFor(appTheme: String) = when (appTheme) {
    "crimson" -> lightColorScheme(
        primary = CallifyRed,
        onPrimary = Color.White,
        primaryContainer = CallifyRedLightContainer,
        onPrimaryContainer = Color(0xFF410002),
        secondary = CallifyEmeraldDeep,
        onSecondary = Color.White,
        secondaryContainer = CallifyEmeraldLightContainer,
        onSecondaryContainer = Color(0xFF003819),
        tertiary = CallifyYellow,
        onTertiary = Color(0xFF1A1200),
        background = LightBackground,
        onBackground = LightOnSurface,
        surface = LightSurface,
        onSurface = LightOnSurface,
        surfaceVariant = LightSurfaceVariant,
        onSurfaceVariant = LightOnSurfaceMuted,
        outline = LightOutline,
        error = CallRed,
        onError = Color.White
    )
    "gold" -> lightColorScheme(
        primary = CallifyYellowDeep,
        onPrimary = Color(0xFF1A1200),
        primaryContainer = CallifyYellowLightContainer,
        onPrimaryContainer = Color(0xFF2B1D00),
        secondary = CallifyRed,
        onSecondary = Color.White,
        secondaryContainer = CallifyRedLightContainer,
        onSecondaryContainer = Color(0xFF410002),
        tertiary = CallifyYellow,
        onTertiary = Color(0xFF1A1200),
        background = Color(0xFFFAF9F5),
        onBackground = Color(0xFF1A1814),
        surface = LightSurface,
        onSurface = Color(0xFF1A1814),
        surfaceVariant = Color(0xFFF2EFE6),
        onSurfaceVariant = Color(0xFF666052),
        outline = Color(0xFFDFD9C8),
        error = CallRed,
        onError = Color.White
    )
    else -> lightColorScheme(
        primary = CallifyEmeraldDeep,
        onPrimary = Color.White,
        primaryContainer = CallifyEmeraldLightContainer,
        onPrimaryContainer = Color(0xFF00381A),
        secondary = CallifyEmerald,
        onSecondary = CallifyOnEmerald,
        secondaryContainer = LightSurfaceVariant,
        onSecondaryContainer = LightOnSurface,
        tertiary = AdminGold,
        onTertiary = Color(0xFF241B00),
        background = LightBackground,
        onBackground = LightOnSurface,
        surface = LightSurface,
        onSurface = LightOnSurface,
        surfaceVariant = LightSurfaceVariant,
        onSurfaceVariant = LightOnSurfaceMuted,
        outline = LightOutline,
        error = CallRed,
        onError = Color.White
    )
}

private fun Typography.scaled(factor: Float): Typography = copy(
    displayLarge = displayLarge.copy(fontSize = displayLarge.fontSize * factor),
    displayMedium = displayMedium.copy(fontSize = displayMedium.fontSize * factor),
    displaySmall = displaySmall.copy(fontSize = displaySmall.fontSize * factor),
    headlineLarge = headlineLarge.copy(fontSize = headlineLarge.fontSize * factor),
    headlineMedium = headlineMedium.copy(fontSize = headlineMedium.fontSize * factor),
    headlineSmall = headlineSmall.copy(fontSize = headlineSmall.fontSize * factor),
    titleLarge = titleLarge.copy(fontSize = titleLarge.fontSize * factor),
    titleMedium = titleMedium.copy(fontSize = titleMedium.fontSize * factor),
    titleSmall = titleSmall.copy(fontSize = titleSmall.fontSize * factor),
    bodyLarge = bodyLarge.copy(fontSize = bodyLarge.fontSize * factor),
    bodyMedium = bodyMedium.copy(fontSize = bodyMedium.fontSize * factor),
    bodySmall = bodySmall.copy(fontSize = bodySmall.fontSize * factor),
    labelLarge = labelLarge.copy(fontSize = labelLarge.fontSize * factor),
    labelMedium = labelMedium.copy(fontSize = labelMedium.fontSize * factor),
    labelSmall = labelSmall.copy(fontSize = labelSmall.fontSize * factor)
)

val CallifyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CallifyTheme(
    themeMode: String = "dark",
    appTheme: String = "emerald",
    fontSize: String = "normal",
    language: String = "en",
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) darkSchemeFor(appTheme) else lightSchemeFor(appTheme)
    val scaleFactor = when (fontSize) {
        "small" -> 0.90f
        "large" -> 1.12f
        else -> 1.0f
    }
    val typography = remember(language, scaleFactor) {
        callifyTypography(useBengali = language == "bn").scaled(scaleFactor)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = CallifyShapes,
        content = content
    )
}
