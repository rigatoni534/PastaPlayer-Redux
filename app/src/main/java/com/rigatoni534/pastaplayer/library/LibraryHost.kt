package com.rigatoni534.pastaplayer.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.rememberDeleteSong
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.RowPart
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.stats.ListeningStats

/**
 * What song rows and the music pages need to know, wherever they are: the settings (what a row shows,
 * what swiping does, how pages are laid out), how to change them, and the few things a row can't do alone.
 */
class LibraryHost(
    val settings: AppSettings = AppSettings(),
    val change: SettingsChange = {},
    /** How often each song was played (by [playKey]); only there when rows show it. */
    val plays: Map<String, Int> = emptyMap(),
    val delete: (Song) -> Unit = {},
)

val LocalLibrary = compositionLocalOf { LibraryHost() }

/** Play counts by [playKey], kept up to date; empty while they aren't [wanted]. */
@Composable
internal fun rememberPlays(wanted: Boolean): Map<String, Int> {
    val context = LocalContext.current
    val version = if (wanted) ListeningStats.version else 0
    val plays by produceState(emptyMap<String, Int>(), wanted, version) {
        if (!wanted) return@produceState
        value = runCatching {
            val out = HashMap<String, Int>()
            for (s in ListeningStats.mostPlayed(context, Int.MAX_VALUE)) out.merge(playKey(s.title, s.artist), s.plays) { a, b -> a + b }
            out as Map<String, Int>
        }.getOrDefault(value)
    }
    return plays
}

/** Puts the [LibraryHost] around the app's screens. */
@Composable
fun ProvideLibrary(settings: AppSettings, change: SettingsChange, content: @Composable () -> Unit) {
    val latest by rememberUpdatedState(change)
    val delete = rememberDeleteSong()
    val plays = rememberPlays(RowPart.Plays in settings.rowShows)
    val host = remember(settings, plays, delete) { LibraryHost(settings, { latest(it) }, plays, delete) }
    CompositionLocalProvider(LocalLibrary provides host, content = content)
}
