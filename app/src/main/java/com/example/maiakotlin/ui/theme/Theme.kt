package com.example.maiakotlin.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ObsidianBg = Color(0xFF0E0D0B)
val PillSurface = Color(0xFF1F1B16)
val PillBorder = Color(0xFF2E2820)
val ActiveAmber = Color(0xFFE5B55C)
val ActiveAmberBg = Color(0xFF332917)
val TextPrimary = Color(0xFFF3EFEA)
val TextMuted = Color(0xFF9E968A)

private val MaiaDarkColorScheme = darkColorScheme(
    primary = ActiveAmber,
    onPrimary = Color(0xFF1B1406),
    primaryContainer = ActiveAmberBg,
    onPrimaryContainer = ActiveAmber,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianBg,
    onSurface = TextPrimary,
    surfaceVariant = PillSurface,
    onSurfaceVariant = TextMuted,
    outline = PillBorder,
    outlineVariant = Color(0xFF25201A)
)

@Composable
fun MaiaKotlinTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MaiaDarkColorScheme,
        typography = Typography(),
        content = content
    )
}
