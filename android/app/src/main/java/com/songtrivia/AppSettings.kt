package com.songtrivia

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The app's own switches. One instance lives in [AppGraph], shared by the screen and the listener service. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _paused = MutableStateFlow(prefs.getBoolean(KEY_PAUSED, false))

    /** "Pause Song Trivia": no lookups and no cards while on. */
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    fun setPaused(value: Boolean) {
        prefs.edit { putBoolean(KEY_PAUSED, value) }
        _paused.value = value
    }

    private companion object {
        const val KEY_PAUSED = "paused"
    }
}
