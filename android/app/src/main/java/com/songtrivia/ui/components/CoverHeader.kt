package com.songtrivia.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.songtrivia.ui.cover.coverColor
import com.songtrivia.ui.cover.fallbackColor
import com.songtrivia.ui.cover.swatchesOf
import com.songtrivia.ui.theme.Accent
import com.songtrivia.ui.theme.Background
import com.songtrivia.ui.theme.TextPrimary
import com.songtrivia.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A cover ready to draw, and the colour picked from it. Worked out off the main thread. */
data class CoverLook(val image: ImageBitmap?, val colour: Color)

/** Starts with the song's fixed tone, then switches to the cover's own colour once Palette has run. */
@Composable
fun rememberCoverLook(cover: Bitmap?, key: String): CoverLook {
    val look by produceState(CoverLook(null, Color(fallbackColor(key))), cover, key) {
        value = withContext(Dispatchers.Default) {
            CoverLook(
                image = cover?.let { runCatching { displayBitmap(it).asImageBitmap() }.getOrNull() },
                colour = Color(coverColor(cover?.let(::swatchesOf), key)),
            )
        }
    }
    return look
}

/**
 * The top of a song screen: a wash of the cover's colour behind the status bar, the cover, then the
 * title and artist. Back arrow and gear appear only when given.
 */
@Composable
fun CoverHeader(
    look: CoverLook,
    key: String,
    title: String,
    subtitle: String,
    playing: Boolean,
    onBack: (() -> Unit)?,
    onSettings: (() -> Unit)?,
) {
    val wash by animateColorAsState(look.colour, tween(600), label = "wash")
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(wash, wash.copy(alpha = 0.55f), Background)))
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
            }
            Spacer(Modifier.weight(1f))
            if (onSettings != null) {
                IconButton(onClick = onSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Setup", tint = TextPrimary)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        CoverImage(
            look.image, key, title,
            Modifier
                .align(Alignment.CenterHorizontally)
                .size(260.dp)
                .shadow(24.dp, RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.height(24.dp))
        if (playing) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayingBars(playing = true, modifier = Modifier.height(12.dp))
                Text("NOW PLAYING", style = MaterialTheme.typography.labelSmall, color = Accent)
            }
            Spacer(Modifier.height(6.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}
