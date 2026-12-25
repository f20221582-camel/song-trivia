package com.songtrivia.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ColorScheme = darkColorScheme(
    primary = Accent,
    onPrimary = OnAccent,
    background = Background,
    surface = Background,
    surfaceVariant = Card,
    surfaceContainer = Card,
    surfaceContainerHigh = Raised,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    outline = TextHint,
)

/** The app's one look: dark, whatever the phone's theme or wallpaper. */
@Composable
fun SongTriviaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ColorScheme, typography = Typography, content = content)
}
