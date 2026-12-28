package com.nurababy.app.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

val NuraLightColorScheme = lightColorScheme(
    primary = Color(0xFF527D73),
    onPrimary = Color.White,
    secondary = Color(0xFFC17E63),
    background = Color(0xFFF7F8F5),
    surface = Color.White
)

/**
 * Night palette (development doc 4.3). A near-black background with light sage accents keeps
 * text and icons high contrast while avoiding a bright screen at night.
 */
val NuraDarkColorScheme = darkColorScheme(
    primary = Color(0xFF9DD0C2),
    onPrimary = Color(0xFF00382E),
    primaryContainer = Color(0xFF2F5D52),
    onPrimaryContainer = Color(0xFFB9EFE0),
    secondary = Color(0xFFE7B4A0),
    onSecondary = Color(0xFF44291F),
    secondaryContainer = Color(0xFF3A4A44),
    onSecondaryContainer = Color(0xFFCFE9DE),
    background = Color(0xFF101413),
    onBackground = Color(0xFFDFE4E1),
    surface = Color(0xFF171C1B),
    onSurface = Color(0xFFDFE4E1),
    surfaceVariant = Color(0xFF1F2624),
    onSurfaceVariant = Color(0xFFBEC9C5),
    surfaceContainerLowest = Color(0xFF0B0F0E),
    surfaceContainerLow = Color(0xFF141918),
    surfaceContainer = Color(0xFF1A201F),
    surfaceContainerHigh = Color(0xFF232928),
    surfaceContainerHighest = Color(0xFF2D3432),
    outline = Color(0xFF889390),
    outlineVariant = Color(0xFF3F4946),
    inverseSurface = Color(0xFFDFE4E1),
    inverseOnSurface = Color(0xFF2C3231),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)
