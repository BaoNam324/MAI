package com.mai.agent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MaiDarkColorScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF06202E),
    secondary = Color(0xFF818CF8),
    onSecondary = Color(0xFF101336),
    background = Color(0xFF0B0D12),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF0B0D12),
    onSurface = Color(0xFFF1F5F9),
    surfaceContainerHigh = Color(0xFF151923),
    onSurfaceVariant = Color(0xFF94A3B8),
)

@Composable
fun MaiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MaiDarkColorScheme,
        content = content,
    )
}
