package com.songtrivia

import android.app.Application
import android.content.Context
import com.songtrivia.data.SongStore
import com.songtrivia.data.db.TriviaDatabase

/** Builds each long-lived piece once. Hand-written on purpose: the app is small enough not to need a DI library. */
class AppGraph(context: Context) {
    val store: SongStore = SongStore(TriviaDatabase.open(context).dao())
}

class TriviaApp : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }
}
