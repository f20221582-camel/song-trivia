package com.songtrivia.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.songtrivia.TriviaApp
import com.songtrivia.data.Fact
import com.songtrivia.data.SongMeta
import com.songtrivia.data.SongStore
import com.songtrivia.data.TriviaResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles the notification's "Another fact" button. Android may have killed the app since the card
 * was posted, so everything is rebuilt from Room and the intent, never from memory.
 */
class AnotherFactReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val songKey = intent.getStringExtra(EXTRA_SONG_KEY) ?: return
        val factIds = intent.getStringArrayListExtra(EXTRA_FACT_IDS) ?: return
        val index = intent.getIntExtra(EXTRA_INDEX, 0)
        val app = context.applicationContext as TriviaApp
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = app.graph.store
                val (song, facts) = nextCard(store, songKey, factIds, index) ?: return@launch
                val notifier = TriviaNotifier(app, app.graph.covers)
                notifier.showFact(songKey, song, facts.map(FactPicker::factId), facts, index)
                val shown = facts[Math.floorMod(index, facts.size)]
                store.markShown(FactPicker.factId(shown), System.currentTimeMillis())
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_SONG_KEY = "com.songtrivia.extra.SONG_KEY"
        const val EXTRA_FACT_IDS = "com.songtrivia.extra.FACT_IDS"
        const val EXTRA_INDEX = "com.songtrivia.extra.INDEX"
    }
}

/**
 * The song and its sourced facts in the order the card was cycling them ([factIds]), from the phone's store.
 * Ids the song no longer has are dropped. Null when the song isn't stored as ready or no ids are left.
 */
@Suppress("UNUSED_PARAMETER")
suspend fun nextCard(store: SongStore, songKey: String, factIds: List<String>, index: Int): Pair<SongMeta, List<Fact>>? {
    val ready = store.cached(songKey)?.result as? TriviaResult.Ready ?: return null
    val byId = ready.short.associateBy(FactPicker::factId)
    val facts = factIds.mapNotNull { byId[it] }
    return if (facts.isEmpty()) null else ready.song to facts
}
