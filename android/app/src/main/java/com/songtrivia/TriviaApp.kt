package com.songtrivia

import android.app.Application
import android.content.Context
import com.songtrivia.data.HttpTriviaApi
import com.songtrivia.data.SongStore
import com.songtrivia.data.TriviaConfig
import com.songtrivia.data.TriviaRepository
import com.songtrivia.data.db.TriviaDatabase
import com.songtrivia.detect.ListenerStatus
import com.songtrivia.ui.cover.ArtStore
import com.songtrivia.ui.cover.CoverSource
import java.io.File

/** Builds each long-lived piece once. Hand-written on purpose: the app is small enough not to need a DI library. */
class AppGraph(context: Context) {
    val config: TriviaConfig = TriviaConfig.fromBuild()
    val store: SongStore = SongStore(TriviaDatabase.open(context).dao())
    val settings: AppSettings = AppSettings(context)
    val artStore: ArtStore = ArtStore(File(context.filesDir, "art"))

    /** The live cover while its song plays, else the saved copy. */
    val covers: CoverSource = CoverSource(
        live = { ListenerStatus.nowPlaying.value?.key to ListenerStatus.art.value },
        saved = artStore::load,
    )

    /** With no server configured (e.g. a fresh clone), lookups only use what the phone already has. */
    val repository: TriviaRepository = TriviaRepository(
        store = store,
        api = if (config.isConfigured) HttpTriviaApi(config) else null,
        now = System::currentTimeMillis,
    )
}

class TriviaApp : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }
}
