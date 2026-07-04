package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = SleekLavenderAccent,
    onPrimary = SleekPurpleAccent,
    secondary = SleekLavenderLight,
    onSecondary = SleekMidnight,
    tertiary = SleekActiveGreen,
    background = SleekMidnight,
    onBackground = SleekTextLight,
    surface = SleekDeepSlate,
    onSurface = SleekTextLight,
    surfaceVariant = SleekSurface,
    onSurfaceVariant = SleekTextMuted
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true, // Force Dark Mode by default
    content: @Composable () -> Unit
) {
    val colorScheme = DarkColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
