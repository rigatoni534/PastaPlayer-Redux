@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.home

import android.content.Context
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.layout.BlockHeading
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.key
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.stats.HearLess
import com.rigatoni534.pastaplayer.stats.ListeningStats
import com.rigatoni534.pastaplayer.stats.Suggestion
import com.rigatoni534.pastaplayer.stats.SuggestionKind
import com.rigatoni534.pastaplayer.stats.SuggestionRules
import com.rigatoni534.pastaplayer.stats.canDeleteSongs
import com.rigatoni534.pastaplayer.stats.rememberDeleteSong
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rounded

/** What there is to suggest right now, with each song as this library has it. */
@Composable
internal fun rememberSuggestions(settings: AppSettings, library: LibraryState): List<Pair<Suggestion, Song>> {
    val context = LocalContext.current
    val ready = library as? LibraryState.Ready
    val found by produceState(
        emptyList<Pair<Suggestion, Song>>(),
        ready, settings.suggestions, ListeningStats.version, Favorites.songs, HearLess.loaded, HearLess.less, HearLess.keptSkips, HearLess.notFavorites,
    ) {
        value = if (ready == null || !settings.suggestions || !HearLess.loaded) emptyList() else runCatching { suggestions(context, ready) }.getOrDefault(emptyList())
    }
    return found
}

private suspend fun suggestions(context: Context, ready: LibraryState.Ready): List<Pair<Suggestion, Song>> {
    val now = System.currentTimeMillis()
    val history = ListeningStats.heard(context, now - SuggestionRules.WindowMs)
    return SuggestionRules.suggest(history, now, Favorites.songs, HearLess.less, HearLess.keptSkips, HearLess.notFavorites, here = { ready.song(it) != null })
        .mapNotNull { s -> ready.song(s.song)?.let { s to it } }
}

/**
 * A card for each suggestion: what was noticed, and what to do about it. After "Hear it less" the
 * card stays a moment as [undo], in case that was a slip.
 */
@Composable
internal fun SuggestionsBlock(settings: AppSettings, found: List<Pair<Suggestion, Song>>, undo: Song?, onUndo: (Song?) -> Unit, modifier: Modifier = Modifier) {
    if (found.isEmpty() && undo == null) return
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val delete = rememberDeleteSong()
    val c = MaterialTheme.colorScheme
    Column(modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
        BlockHeading("Suggestions")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (undo != null) Surface(shape = rounded(28.dp), color = c.surfaceContainerHigh) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("You'll hear \"${undo.title}\" less", style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        haptics.tap()
                        HearLess.set(context, undo.key, false)
                        onUndo(null)
                    }) { Text("Undo") }
                }
            }
            for ((suggestion, song) in found) Surface(shape = rounded(28.dp), color = c.secondaryContainer, contentColor = c.onSecondaryContainer) {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AlbumArt(song.artUri, Modifier.size(56.dp), rounded(16.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(song.title, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (suggestion.kind == SuggestionKind.HearLess) "Skipped ${suggestion.count} of the last ${suggestion.of} times"
                                else "You've picked it ${suggestion.count} times lately",
                                style = MaterialTheme.typography.bodyMedium, maxLines = 2,
                            )
                        }
                        IconButton(onClick = { haptics.tap(); HearLess.dismiss(context, suggestion.copy(song = song.key)) }) {
                            Icon(painterResource(R.drawable.ms_close), "No thanks")
                        }
                    }
                    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (suggestion.kind == SuggestionKind.Favorite) FilledTonalButton(onClick = { haptics.tap(); Favorites.set(context, song.key, true) }) {
                            Icon(painterResource(R.drawable.ms_favorite), null, Modifier.padding(end = 8.dp).size(18.dp))
                            Text("Add to favorites")
                        } else {
                            if (settings.rarer) FilledTonalButton(onClick = {
                                haptics.tap()
                                HearLess.set(context, song.key, true)
                                onUndo(song)
                            }) { Text("Hear it less") }
                            if (canDeleteSongs) TextButton(onClick = { haptics.tap(); delete(song) }) {
                                Icon(painterResource(R.drawable.ms_delete), null, Modifier.padding(end = 8.dp).size(18.dp))
                                Text("Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}
