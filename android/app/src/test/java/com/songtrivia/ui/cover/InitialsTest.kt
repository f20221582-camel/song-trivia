package com.songtrivia.ui.cover

import org.junit.Assert.assertEquals
import org.junit.Test

class InitialsTest {
    @Test fun twoWords() = assertEquals("VJ", initials("Vaishnav Jan"))
    @Test fun oneWord() = assertEquals("K", initials("Kandisa"))
    @Test fun skipsWordsWithNoLetterOrDigit() = assertEquals("L9", initials("  (Live) 99 Luftballons"))
    @Test fun nothingUsableIsANote() = assertEquals("♪", initials("!!!"))
    @Test fun lowercaseIsUppercased() = assertEquals("BR", initials("bohemian rhapsody"))
}
