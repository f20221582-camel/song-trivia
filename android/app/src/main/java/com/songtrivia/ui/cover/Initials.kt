package com.songtrivia.ui.cover

/** Letters for a cover tile when the player sends no picture: "Vaishnav Jan" → "VJ"; nothing usable → "♪". */
fun initials(title: String): String {
    val letters = title.split(Regex("\\s+"))
        .mapNotNull { word -> word.firstOrNull(Char::isLetterOrDigit) }
        .take(2)
        .joinToString("")
        .uppercase()
    return letters.ifEmpty { "♪" }
}
