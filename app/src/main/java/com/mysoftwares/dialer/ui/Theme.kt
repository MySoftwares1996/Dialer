package com.mysoftwares.dialer.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

private val Dark = darkColorScheme(
    primary = Color(0xFF5AC8FA),
    background = Color(0xFF14172F),
    surface = Color(0xFF14172F),
    surfaceVariant = Color(0xFF2A2F55),
    onSurface = Color.White,
    onBackground = Color.White,
    onSurfaceVariant = Color(0xFFB4B8D6),
)
private val Light = lightColorScheme(
    primary = Color(0xFF0A84C6),
    background = Color(0xFFF5F6FB),
    surface = Color(0xFFF5F6FB),
    surfaceVariant = Color(0xFFE3E6F4),
)

/** User's theme choice: 0 = follow system, 1 = dark, 2 = light. Loaded in DialerApp, observed by the UI. */
object ThemeState {
    var mode by mutableIntStateOf(0)
}

@Composable
fun DialerTheme(content: @Composable () -> Unit) {
    val dark = when (ThemeState.mode) {
        1 -> true
        2 -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
