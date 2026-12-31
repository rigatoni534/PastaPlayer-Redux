package com.rigatoni534.pastaplayer.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.music.Album
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.Artist
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.ListRow
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.SongRow
import com.rigatoni534.pastaplayer.music.artistText
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playlists.Playlist
import com.rigatoni534.pastaplayer.ui.expressiveItem
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.shapeFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The whole library made ready to search. */
internal class SearchIndex(val songs: List<Searchable<Song>>, val albums: List<Searchable<Album>>, val artists: List<Searchable<Artist>>)

/** What a search found. [words] are what it was for. */
internal class Found(val words: List<String>, val songs: List<Song>, val albums: List<Album>, val artists: List<Artist>, val playlists: List<Playlist>) {
    val none: Boolean get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()
}

/** Searches away from the main thread, as the words change. Null until the first answer is in. */
@Composable
internal fun rememberFound(ready: LibraryState.Ready?, words: List<String>, playlists: List<Playlist>): Found? {
    val separators = ArtistNames.separators
    // Made once for the library, and only when there's something to look for.
    val wanted = words.isNotEmpty()
    val index by produceState<SearchIndex?>(null, ready, separators, wanted) {
        if (ready == null || !wanted) return@produceState
        value = withContext(Dispatchers.Default) {
            SearchIndex(
                ready.songs.map { searchable(it, it.title, it.artistText, it.album) },
                ready.albums.map { searchable(it, it.title, it.artistText) },
                ready.artists.map { searchable(it, it.name) },
            )
        }
    }
    val found by produceState<Found?>(null, index, words, playlists) {
        val at = index
        if (at == null || words.isEmpty()) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            Found(words, search(at.songs, words), search(at.albums, words), search(at.artists, words), search(playlists.map { searchable(it, it.name) }, words))
        }
    }
    return found
}

/** How many songs and artists show before asking for the rest. */
private const val SongsAtFirst = 6
private const val ArtistsAtFirst = 4

/** The results, grouped: songs, albums, artists, playlists. */
internal fun LazyListScope.results(
    found: Found,
    /** Which groups were asked to show everything. */
    open: Set<String>,
    onOpen: (String) -> Unit,
    padding: androidx.compose.ui.unit.Dp,
    /** Something was picked: the search was a good one. */
    used: () -> Unit,
    onAlbum: (Album) -> Unit,
    onArtist: (Artist) -> Unit,
    onPlaylist: (Playlist) -> Unit,
) {
    if (found.none) {
        item(key = "nothing") { EmptyNote("No matches", "Check the spelling, or try fewer letters.", modifier = expressiveItem()) }
        return
    }
    val songs = found.songs
    if (songs.isNotEmpty()) {
        val shown = if ("songs" in open) songs.size else minOf(songs.size, SongsAtFirst)
        item(key = "foundSongs") { Heading("Songs", expressiveItem()) }
        items(shown, key = { "found:${songs[it].id}" }) { i ->
            SongRow(
                songs[i],
                onClick = {
                    used()
                    PlayerController.play(songs, i)
                },
                modifier = expressiveItem(),
                index = i,
                count = shown,
            )
        }
        if (shown < songs.size) item(key = "moreSongs") { More("Show all ${songs.size} songs") { onOpen("songs") } }
    }
    if (found.albums.isNotEmpty()) {
        item(key = "foundAlbums") { Heading("Albums", expressiveItem()) }
        item(key = "foundAlbumRow") {
            LazyRow(expressiveItem().fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(found.albums, key = { it.id }) { album ->
                    AlbumTile(album, Modifier.width(148.dp)) {
                        used()
                        onAlbum(album)
                    }
                }
            }
        }
    }
    val artists = found.artists
    if (artists.isNotEmpty()) {
        val shown = if ("artists" in open) artists.size else minOf(artists.size, ArtistsAtFirst)
        item(key = "foundArtists") { Heading("Artists", expressiveItem()) }
        items(shown, key = { "foundArtist:${artists[it].name}" }) { i ->
            val artist = artists[i]
            ListRow(
                onClick = {
                    used()
                    onArtist(artist)
                },
                modifier = expressiveItem(),
                index = i,
                count = shown,
                padding = padding,
            ) {
                AlbumArt(artist.albums.firstOrNull()?.artUri, Modifier.size(48.dp), shapeFor(artist.name))
                Spacer(Modifier.width(14.dp))
                RowText(artist.name, countText(artist.songs.size, "song"), Modifier.weight(1f))
            }
        }
        if (shown < artists.size) item(key = "moreArtists") { More("Show all ${artists.size} artists") { onOpen("artists") } }
    }
    val playlists = found.playlists
    if (playlists.isNotEmpty()) {
        item(key = "foundPlaylists") { Heading("Playlists", expressiveItem()) }
        itemsIndexed(playlists, key = { _, p -> "foundPlaylist:${p.id}" }) { i, playlist ->
            ListRow(
                onClick = {
                    used()
                    onPlaylist(playlist)
                },
                modifier = expressiveItem(),
                index = i,
                count = playlists.size,
                padding = padding,
            ) {
                RowText(playlist.name, countText(playlist.songs.size, "song"), Modifier.weight(1f).height(48.dp))
            }
        }
    }
}

@Composable
internal fun RowText(title: String, detail: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.Center) {
        Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun More(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(text) }
}
