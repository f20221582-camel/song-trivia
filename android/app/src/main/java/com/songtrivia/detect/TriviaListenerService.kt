package com.songtrivia.detect

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import com.songtrivia.notify.TriviaNotifier

/**
 * Exists only so the user can grant "Notification access", which is what lets the app
 * see media sessions. It never reads other apps' notifications.
 */
class TriviaListenerService : NotificationListenerService() {
    private var watcher: MediaWatcher? = null

    override fun onListenerConnected() {
        val notifier = TriviaNotifier(this).also { it.ensureChannel() }
        watcher?.stop()
        val newWatcher = MediaWatcher(
            context = this,
            listenerComponent = ComponentName(this, TriviaListenerService::class.java),
            onTrackReady = { }, // Plan C Task 8 wires the lookup here.
            onPlaybackStopped = notifier::clear,
        )
        watcher = newWatcher
        // Only report "connected" if session access actually works.
        ListenerStatus.setConnected(newWatcher.start())
    }

    override fun onListenerDisconnected() {
        ListenerStatus.setConnected(false)
        watcher?.stop()
        watcher = null
    }

    override fun onDestroy() {
        onListenerDisconnected()
        super.onDestroy()
    }
}
