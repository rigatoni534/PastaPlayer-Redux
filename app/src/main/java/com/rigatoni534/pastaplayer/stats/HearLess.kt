package com.rigatoni534.pastaplayer.stats

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.playlists.FavoriteStore
import com.rigatoni534.pastaplayer.sync.Sync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What's been answered to suggestions: the songs to hear less, and the ones turned down. Each list is
 * kept and synced just like favorites (a [FavoriteStore] of its own), so taking one off travels too.
 */
class SuggestionStores(context: Context, prefix: String = "") {
    val less = FavoriteStore(context, "${prefix}rarer.db")
    val keptSkips = FavoriteStore(context, "${prefix}kept-skips.db")
    val notFavorites = FavoriteStore(context, "${prefix}not-favorites.db")

    /** By the name each is synced under. */
    val all get() = listOf("rarer" to less, "keptSkips" to keptSkips, "notFavorites" to notFavorites)
}

/** This device's copy of them, for the screens and for shuffle. */
object HearLess {
    /** The songs to hear less, the newest first. Compose state, like the two below. */
    var less by mutableStateOf<List<SongKey>>(emptyList())
        private set
    var keptSkips by mutableStateOf<List<SongKey>>(emptyList())
        private set
    var notFavorites by mutableStateOf<List<SongKey>>(emptyList())
        private set
    /** Until they've been read, nothing is suggested: it might have been turned down already. */
    var loaded by mutableStateOf(false)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val line = Dispatchers.IO.limitedParallelism(1)
    @Volatile private var stores: SuggestionStores? = null

    fun stores(context: Context): SuggestionStores = stores ?: synchronized(this) { stores ?: SuggestionStores(context.applicationContext).also { stores = it } }

    fun load(context: Context) = edit(context, tell = false) { }

    fun set(context: Context, song: SongKey, on: Boolean) = edit(context) { it.less.set(song, on) }

    /** "No thanks": never suggested this way again. */
    fun dismiss(context: Context, suggestion: Suggestion) = edit(context) {
        (if (suggestion.kind == SuggestionKind.HearLess) it.keptSkips else it.notFavorites).set(suggestion.song, true)
    }

    private fun edit(context: Context, tell: Boolean = true, how: (SuggestionStores) -> Unit) {
        val app = context.applicationContext
        scope.launch {
            val now = withContext(line) {
                val s = stores(app)
                how(s)
                s.all.map { (_, store) -> store.all().filter { it.on }.sortedByDescending { it.changed }.map { it.song } }
            }
            less = now[0]
            keptSkips = now[1]
            notFavorites = now[2]
            loaded = true
            if (tell) Sync.nudge()
        }
    }
}
