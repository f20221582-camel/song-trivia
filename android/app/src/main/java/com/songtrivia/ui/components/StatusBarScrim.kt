package com.songtrivia.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.songtrivia.ui.theme.Background

/** How solid the strip behind the status bar is: clear at the top, solid once scrolled [fadePx] down. */
fun scrimAlpha(scrollPx: Int, fadePx: Float): Float = (scrollPx / fadePx).coerceIn(0f, 1f)

/**
 * A dark strip behind the status bar that fades in as the screen scrolls, so text never runs under the
 * clock. Clear at the top, where the cover's colour should show through. Place it over the scrolling content.
 */
@Composable
fun StatusBarScrim(scroll: ScrollState) {
    val fadePx = with(LocalDensity.current) { 120.dp.toPx() }
    Box(
        Modifier
            .fillMaxWidth()
            .windowInsetsTopHeight(WindowInsets.statusBars)
            // Read the scroll position while drawing, so scrolling only redraws this strip.
            .drawBehind { drawRect(Background.copy(alpha = scrimAlpha(scroll.value, fadePx))) },
    )
}
