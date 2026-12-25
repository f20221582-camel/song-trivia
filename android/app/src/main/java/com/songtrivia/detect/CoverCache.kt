package com.songtrivia.detect

/**
 * Remembers each session's cover between playback updates. Reading a player's metadata is a binder call
 * that returns a fresh bitmap every time; some players report playback every second, and a "new" cover
 * each time would make the app recolour its header just as often. Reload only when the metadata changed.
 */
class CoverCache<K, V : Any> {
    private val covers = mutableMapOf<K, V?>()

    fun get(key: K, refresh: Boolean, load: () -> V?): V? {
        if (refresh || key !in covers) covers[key] = load()
        return covers[key]
    }

    fun forget(key: K) { covers.remove(key) }

    fun clear() = covers.clear()
}
