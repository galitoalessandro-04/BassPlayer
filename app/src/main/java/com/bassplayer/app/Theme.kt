package com.bassplayer.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val BassColors = darkColorScheme(
    primary = Color(0xFF8B5CF6),
    onPrimary = Color.White,
    secondary = Color(0xFF22D3EE),
    onSecondary = Color(0xFF0E0B16),
    background = Color(0xFF0E0B16),
    onBackground = Color(0xFFEDE9F6),
    surface = Color(0xFF16121F),
    onSurface = Color(0xFFEDE9F6),
    surfaceVariant = Color(0xFF241D33),
    onSurfaceVariant = Color(0xFFB4ABC8),
    error = Color(0xFFFF6B6B)
)

@Composable
fun BassTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BassColors, content = content)
}
