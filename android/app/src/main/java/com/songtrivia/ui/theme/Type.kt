package com.songtrivia.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.songtrivia.R

/** Figtree ships as one variable file per style; each weight sets the file's weight axis. */
@OptIn(ExperimentalTextApi::class)
private fun figtree(weight: FontWeight, style: FontStyle = FontStyle.Normal) = Font(
    resId = if (style == FontStyle.Italic) R.font.figtree_italic else R.font.figtree,
    weight = weight,
    style = style,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val FigtreeFamily = FontFamily(
    figtree(FontWeight.Normal),
    figtree(FontWeight.Medium),
    figtree(FontWeight.Bold),
    figtree(FontWeight.ExtraBold),
    figtree(FontWeight.Normal, FontStyle.Italic),
)

private fun style(size: Int, weight: FontWeight, line: Int? = null) = TextStyle(
    fontFamily = FigtreeFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = (line ?: (size + 6)).sp,
)

val Typography = Typography(
    displaySmall = style(34, FontWeight.ExtraBold, 40),
    headlineMedium = style(28, FontWeight.Bold, 34),
    titleLarge = style(20, FontWeight.Bold, 26),
    titleMedium = style(16, FontWeight.Bold, 22),
    bodyLarge = style(16, FontWeight.Normal, 24),
    bodyMedium = style(14, FontWeight.Normal, 20),
    labelLarge = style(14, FontWeight.Bold, 20),
    labelSmall = style(12, FontWeight.Medium, 16),
)
