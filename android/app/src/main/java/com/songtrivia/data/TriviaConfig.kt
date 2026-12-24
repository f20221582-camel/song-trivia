package com.songtrivia.data

import com.songtrivia.BuildConfig

/** Where the trivia server lives and the key it expects. Blank values mean lookups are off. */
class TriviaConfig(url: String, appKey: String) {
    val url: String = url.trim().removeSuffix("/")
    val appKey: String = appKey.trim()

    val isConfigured: Boolean get() = url.isNotEmpty() && appKey.isNotEmpty()

    companion object {
        /** Values baked in at build time from local.properties (trivia.url, trivia.appKey). */
        fun fromBuild(): TriviaConfig = TriviaConfig(BuildConfig.TRIVIA_URL, BuildConfig.TRIVIA_APP_KEY)
    }
}
