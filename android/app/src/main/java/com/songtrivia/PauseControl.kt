package com.songtrivia

import com.songtrivia.notify.Card

/**
 * The "Pause Song Trivia" switch. Pausing removes the card here, directly, so it goes even when detection
 * is disconnected. Unpausing is picked up by the listener service, which looks up the song already playing.
 */
class PauseControl(private val settings: AppSettings, private val card: Card) {
    fun setPaused(value: Boolean) {
        settings.setPaused(value)
        if (value) card.clear()
    }
}
