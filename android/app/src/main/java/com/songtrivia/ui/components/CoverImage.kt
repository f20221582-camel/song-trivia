package com.songtrivia.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.songtrivia.ui.cover.fallbackColor
import com.songtrivia.ui.cover.initials
import com.songtrivia.ui.theme.TextPrimary
import androidx.compose.ui.unit.dp

/** The album cover, or, when the player sent none, a coloured tile with the title's initials. */
@Composable
fun CoverImage(image: ImageBitmap?, key: String, title: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(8.dp)
    if (image != null) {
        Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier.clip(shape))
    } else {
        Box(modifier.clip(shape).background(Color(fallbackColor(key))), contentAlignment = Alignment.Center) {
            Text(initials(title), style = MaterialTheme.typography.displaySmall, color = TextPrimary)
        }
    }
}

/** Covers can arrive huge from the player; the screen never needs more than this. */
internal fun displayBitmap(cover: Bitmap): Bitmap {
    val (w, h) = com.songtrivia.ui.cover.scaledSize(cover.width, cover.height, max = 1024)
    return if (w == cover.width && h == cover.height) cover else Bitmap.createScaledBitmap(cover, w, h, true)
}
