package com.songtrivia.detect

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.util.Log
import com.songtrivia.TriviaApp
import com.songtrivia.notify.TriviaCoordinator
import com.songtrivia.notify.TriviaNotifier
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Exists only so the user can grant "Notification access", which is what lets the app
 * see media sessions. It never reads other apps' notifications.
 */
class TriviaListenerService : NotificationListenerService() {
    private var watcher: MediaWatcher? = null
    private var scope: CoroutineScope? = null
    private var notifier: TriviaNotifier? = null

    override fun onListenerConnected() {
        val graph = (application as TriviaApp).graph
        val notifier = TriviaNotifier(this, graph.covers).also { it.ensureChannel() }
        this.notifier = notifier
        watcher?.stop()
        scope?.cancel()
        // A failed lookup must never take the app down; log only the error's type (no URL, no key).
        val onError = CoroutineExceptionHandler { _, e -> Log.w(TAG, "trivia lookup failed: ${e.javaClass.simpleName}") }
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + onError)
        scope = newScope
        val coordinator = TriviaCoordinator(
            lookup = graph.repository::lookup,
            lastShown = graph.store::lastShown,
            markShown = { id -> graph.store.markShown(id, System.currentTimeMillis()) },
            card = notifier,
            isPaused = { graph.settings.paused.value },
            now = System::currentTimeMillis,
        )
        val newWatcher = MediaWatcher(
            context = this,
            listenerComponent = ComponentName(this, TriviaListenerService::class.java),
            onTrackReady = { track ->
                // Read the cover now, while the emitted track is the one playing, so it's saved under its own key.
                val art = ListenerStatus.art.value.takeIf { ListenerStatus.nowPlaying.value?.key == track.key }
                if (art != null) newScope.launch(Dispatchers.IO) { graph.artStore.save(track.key, art) }
                newScope.launch { coordinator.onTrackReady(track) }
            },
            onPlaybackStopped = coordinator::onPlaybackStopped,
        )
        watcher = newWatcher
        // Turning "Pause Song Trivia" on removes the card; turning it off looks up the song already playing.
        // drop(1) skips the value at connect time, so connecting never posts twice.
        newScope.launch {
            graph.settings.paused.drop(1).collect { paused ->
                if (paused) coordinator.onPlaybackStopped() else coordinator.onUnpaused(ListenerStatus.nowPlaying.value)
            }
        }
        // Only report "connected" if session access actually works.
        ListenerStatus.setConnected(newWatcher.start())
    }

    override fun onListenerDisconnected() {
        ListenerStatus.setConnected(false)
        // No detection means no way to know the song stopped, so don't leave a stale card up.
        notifier?.clear()
        notifier = null
        watcher?.stop()
        watcher = null
        scope?.cancel()
        scope = null
    }

    override fun onDestroy() {
        onListenerDisconnected()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "SongTrivia"
    }
}
