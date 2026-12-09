package com.solarclient.launcher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SolarDarkColorScheme = darkColorScheme(
    primary = SolarAmber,
    onPrimary = Color(0xFF1A1000),
    primaryContainer = Color(0xFF362100),
    onPrimaryContainer = SolarGold,
    secondary = SolarOrange,
    onSecondary = Color(0xFF1D0D00),
    secondaryContainer = Color(0xFF2B1A08),
    onSecondaryContainer = SolarGold,
    tertiary = SolarSuccess,
    background = SolarBlack,
    onBackground = SolarTextPrimary,
    surface = SolarSurface,
    onSurface = SolarTextPrimary,
    surfaceVariant = SolarSurfaceHigh,
    onSurfaceVariant = SolarTextSecondary,
    outline = SolarBorder,
    error = SolarDanger
)

@Composable
fun SolarClientTheme(
    amoledPitchBlack: Boolean = true,
    content: @Composable () -> Unit
) {
    val scheme = if (amoledPitchBlack) {
        SolarDarkColorScheme
    } else {
        SolarDarkColorScheme.copy(background = SolarSurfaceLow)
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = SolarTypography,
        content = content
    )
}
