package com.volya.vpn.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = VolyaPrimary,
    secondary = VolyaSecondary,
    background = VolyaBackground,
    surface = VolyaSurface,
    onBackground = VolyaOnSurface,
    onSurface = VolyaOnSurface,
    error = VolyaError,
    onPrimary = VolyaOnSurface,
    onSecondary = VolyaBackground,
    onError = VolyaOnSurface
)

@Composable
fun VolyaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = VolyaTypography,
        content = content
    )
}
