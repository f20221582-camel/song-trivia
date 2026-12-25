package com.songtrivia.detect

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log

/**
 * Watches every active media session (any music app), picks the one that's playing,
 * calls [onTrackReady] once a track has played long enough, and [onPlaybackStopped] once nothing
 * has been playing for a moment (see [TrackDebouncer]).
 * Only works while [listenerComponent] has notification access.
 */
class MediaWatcher(
    context: Context,
    private val listenerComponent: ComponentName,
    private val onTrackReady: (TrackInfo) -> Unit,
    private val onPlaybackStopped: () -> Unit,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val sessionManager = context.getSystemService(MediaSessionManager::class.java)
    private val debouncer = TrackDebouncer(DEBOUNCE_MS, CLEAR_AFTER_MS)
    private val watched = mutableMapOf<MediaSession.Token, Pair<MediaController, MediaController.Callback>>()
    private val playingSince = mutableMapOf<MediaSession.Token, Long>()
    private val covers = CoverCache<MediaSession.Token, Bitmap>()
    private val coverChanged = mutableSetOf<MediaSession.Token>()

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        sync(controllers.orEmpty())
    }

    /** Starts watching. Returns false if the system refused access to media sessions. */
    fun start(): Boolean =
        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent, handler)
            sync(sessionManager.getActiveSessions(listenerComponent))
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "No notification access; can't watch media sessions", e)
            false
        }

    fun stop() {
        sessionManager.removeOnActiveSessionsChangedListener(sessionsListener)
        watched.values.forEach { (controller, callback) -> controller.unregisterCallback(callback) }
        watched.clear()
        playingSince.clear()
        covers.clear()
        coverChanged.clear()
        handler.removeCallbacksAndMessages(null)
    }

    private fun sync(controllers: List<MediaController>) {
        val tokens = controllers.map { it.sessionToken }.toSet()
        watched.keys.filter { it !in tokens }.forEach(::forget)
        controllers.filter { it.sessionToken !in watched }.forEach { controller ->
            val token = controller.sessionToken
            val callback = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    coverChanged += token
                    evaluate()
                }
                override fun onPlaybackStateChanged(state: PlaybackState?) = evaluate()
                override fun onSessionDestroyed() {
                    forget(token)
                    evaluate()
                }
            }
            controller.registerCallback(callback, handler)
            watched[token] = controller to callback
        }
        evaluate()
    }

    private fun forget(token: MediaSession.Token) {
        watched.remove(token)?.let { (controller, callback) -> controller.unregisterCallback(callback) }
        playingSince.remove(token)
        covers.forget(token)
        coverChanged.remove(token)
    }

    private fun evaluate() {
        val now = clock()
        val tokens = ArrayList<MediaSession.Token>(watched.size)
        val snapshots = watched.map { (token, pair) ->
            val controller = pair.first
            val playing = controller.playbackState?.state == PlaybackState.STATE_PLAYING
            if (playing) playingSince.getOrPut(token) { now } else playingSince.remove(token)
            tokens += token
            SessionSnapshot(
                track = controller.metadata?.let { m ->
                    TrackInfo.from(
                        title = m.getString(MediaMetadata.METADATA_KEY_TITLE),
                        artist = m.getString(MediaMetadata.METADATA_KEY_ARTIST),
                        album = m.getString(MediaMetadata.METADATA_KEY_ALBUM),
                        durationMs = m.getLong(MediaMetadata.METADATA_KEY_DURATION),
                        sourcePackage = controller.packageName,
                        albumArtist = m.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
                    )
                },
                isPlaying = playing,
                playingSinceMs = playingSince[token],
            )
        }
        val picked = SessionPicker.pick(snapshots)
        val pickedToken = snapshots.indexOfFirst { it === picked }.takeIf { it >= 0 }?.let { tokens[it] }
        // Same bitmap object until the player sends new metadata, so the UI doesn't recolour on every playback tick.
        val art = pickedToken?.let { token ->
            covers.get(token, refresh = coverChanged.remove(token)) { watched[token]?.first?.metadata?.let(::coverOf) }
        }
        ListenerStatus.setNowPlaying(picked?.track, art)
        debouncer.onState(picked?.track, picked != null, now)
        if (debouncer.trackChangedAway()) onPlaybackStopped()
        // A fresh check per change. Earlier checks are not cancelled: an app that sends
        // playback updates every second would otherwise push the check back forever.
        handler.postDelayed({ debouncer.due(clock())?.let(onTrackReady) }, DEBOUNCE_MS + 50)
        handler.postDelayed({ if (debouncer.clearDue(clock())) onPlaybackStopped() }, CLEAR_AFTER_MS + 50)
    }

    private companion object {
        const val TAG = "MediaWatcher"
        const val DEBOUNCE_MS = 5_000L
        const val CLEAR_AFTER_MS = 2_000L
    }
}
