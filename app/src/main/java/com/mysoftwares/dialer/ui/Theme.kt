package com.mysoftwares.dialer.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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

@Composable
fun DialerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
