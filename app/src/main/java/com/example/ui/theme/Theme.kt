package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val CosmicDarkColorScheme =
  darkColorScheme(
    primary = ElectricMint,
    onPrimary = DeepEmeraldInk,
    secondary = WarmAmber,
    onSecondary = DeepAmberInk,
    background = CosmicBackground,
    onBackground = LavenderWhite,
    surface = CosmicSurface,
    onSurface = LavenderWhite,
    surfaceVariant = CosmicSurfaceElevated,
    onSurfaceVariant = MutedIndigo,
    outline = CosmicBorder,
    error = CoralError,
    onError = CosmicBackground,
  )

@Composable
fun PingYabTheme(content: @Composable () -> Unit) {
  MaterialTheme(colorScheme = CosmicDarkColorScheme, typography = Typography, content = content)
}
