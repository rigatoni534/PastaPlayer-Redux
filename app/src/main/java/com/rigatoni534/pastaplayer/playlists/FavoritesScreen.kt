@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.playlists

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.library.Heading
import com.rigatoni534.pastaplayer.library.LocalLibrary
import com.rigatoni534.pastaplayer.library.PlayButtons
import com.rigatoni534.pastaplayer.library.Section
import com.rigatoni534.pastaplayer.library.SongTile
import com.rigatoni534.pastaplayer.library.Sort
import com.rigatoni534.pastaplayer.library.SortBar
import com.rigatoni534.pastaplayer.library.SortBy
import com.rigatoni534.pastaplayer.library.SortKeys
import com.rigatoni534.pastaplayer.library.ViewOptions
import com.rigatoni534.pastaplayer.library.countText
import com.rigatoni534.pastaplayer.library.gridColumns
import com.rigatoni534.pastaplayer.library.rememberPlays
import com.rigatoni534.pastaplayer.library.songKeys
import com.rigatoni534.pastaplayer.library.sortItems
import com.rigatoni534.pastaplayer.library.tileGap
import com.rigatoni534.pastaplayer.library.tileRows
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.LoadingMusic
import com.rigatoni534.pastaplayer.music.MessageCard
import com.rigatoni534.pastaplayer.music.PermissionCard
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.SongRow
import com.rigatoni534.pastaplayer.music.formatDuration
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.settings.LibraryView
import com.rigatoni534.pastaplayer.ui.LocalPageSides
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.ui.TabPage
import com.rigatoni534.pastaplayer.ui.expressiveItem
import com.rigatoni534.pastaplayer.ui.rounded

/** The Favorites tab: a big header of the favorites' own covers, then the songs, sorted as picked. */
@Composable
fun FavoritesScreen() {
    val context = LocalContext.current
    val host = LocalLibrary.current
    val library = rememberLibrary()
    val ready = library as? LibraryState.Ready
    val favorites = Favorites.songs
    var options by remember { mutableStateOf(false) }

    // Sorted the same way here and in the Library's Favorites section.
    val prefs = remember { context.getSharedPreferences("library", Context.MODE_PRIVATE) }
    var sortText by remember { mutableStateOf(prefs.getString("sort_${Section.Favorites.name}", null)) }
    val sort = Sort.read(sortText, Section.Favorites.defaultSort)
    fun setSort(new: Sort) {
        sortText = new.write()
        prefs.edit().putString("sort_${Section.Favorites.name}", new.write()).apply()
    }
    val grid = host.settings.libraryView == LibraryView.Grid
    fun setGrid(on: Boolean) = host.change { it.copy(libraryView = if (on) LibraryView.Grid else LibraryView.List) }

    val needPlays = sort.by == SortBy.Plays
    val counted = rememberPlays(needPlays)
    val plays = if (needPlays) counted else emptyMap()
    val songs = remember(ready, favorites, sort, plays) {
        val since = favorites.withIndex().mapNotNull { (i, key) -> ready?.song(key)?.let { it.id to -i.toLong() } }.toMap()
        val mine = ready?.songs.orEmpty().filter { it.id in since }
        val keys = songKeys(plays)
        sortItems(mine, sort, SortKeys(keys.artist, { since[it.id] ?: 0L }, keys.plays, keys.length))
    }
    val missing = remember(ready, favorites) { if (ready == null) emptyList() else favorites.filter { ready.song(it) == null } }

    val sides = LocalPageSides.current
    val wide = LocalWide.current
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } - sides.start - sides.end
    val columns = if (grid) gridColumns(host.settings.libraryColumns, width.value, wide) else 1
    val gap = tileGap(host.settings.libraryDensity)
    val rows = remember(songs, columns) { songs.chunked(columns) }
    val length = remember(songs) { formatDuration(songs.sumOf { it.durationMs }) }

    TabPage("Favorites", if (songs.isEmpty()) null else countText(songs.size, "song") + " · " + length) {
        when (library) {
            LibraryState.NeedsPermission -> item { PermissionCard() }
            LibraryState.Loading -> item { LoadingMusic() }
            is LibraryState.Ready -> {
                if (songs.isEmpty() && missing.isEmpty()) item(key = "noFavorites") {
                    MessageCard(
                        icon = R.drawable.ms_favorite_fill,
                        shape = MaterialShapes.Heart,
                        title = "No favorites yet",
                        body = "Tap the heart on the player, or pick \"Add to favorites\" in a song's menu. They all end up here.",
                    )
                }
                if (songs.isNotEmpty()) {
                    item(key = "header") {
                        Column(expressiveItem()) {
                            CoverWall(songs, wide)
                            PlayButtons(
                                onPlay = { PlayerController.play(songs) },
                                onShuffle = { PlayerController.play(songs, shuffled = true) },
                                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                                height = 56.dp,
                            )
                        }
                    }
                    item(key = "tools") {
                        Box(expressiveItem()) { SortBar(countText(songs.size, "song"), Section.Favorites, sort, ::setSort, grid, ::setGrid) { options = true } }
                    }
                    if (grid) tileRows(rows, columns, gap, "songs", { it.id }) { song, m -> SongTile(song, m) { PlayerController.play(songs, songs.indexOf(song)) } }
                    else items(songs.size, key = { "song:${songs[it].id}" }) { i ->
                        SongRow(songs[i], onClick = { PlayerController.play(songs, i) }, modifier = expressiveItem(), index = i, count = songs.size)
                    }
                }
                if (missing.isNotEmpty()) {
                    item(key = "missingTitle") { Heading("Not on this ${Device.name}", expressiveItem()) }
                    items(missing.size, key = { missing[it].id }) { i ->
                        MissingSong(missing[i], { Favorites.set(context, missing[i], false) }, i, missing.size, expressiveItem())
                    }
                }
            }
        }
    }
    if (options) ViewOptions(grid, ::setGrid, onEditLayout = null, onDismiss = { options = false })
}

/** Up to eight of the favorites' covers as one big picture, with a heart on it. */
@Composable
private fun CoverWall(songs: List<Song>, wide: Boolean) {
    val covers = remember(songs) { songs.asSequence().distinctBy { it.albumId }.take(8).map { it.artUri }.toList() }
    val c = MaterialTheme.colorScheme
    // One row for a few, two for many; a wide window fits them all side by side.
    val rows = when {
        wide || covers.size < 4 -> listOf(covers)
        else -> covers.take(covers.size / 2 * 2).chunked(covers.size / 2)
    }
    Box(Modifier.fillMaxWidth().height(if (wide) 220.dp else 208.dp).clip(rounded(32.dp)).background(c.primaryContainer)) {
        Column(Modifier.fillMaxSize()) {
            for (row in rows) Row(Modifier.weight(1f).fillMaxWidth()) {
                for (cover in row) AlbumArt(cover, Modifier.weight(1f).fillMaxSize(), RectangleShape, iconSize = 40.dp)
            }
        }
        Box(
            Modifier.align(Alignment.BottomStart).padding(16.dp).size(72.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(c.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ms_favorite_fill), null, Modifier.size(34.dp), tint = c.onPrimary)
        }
        Row(
            Modifier.align(Alignment.BottomEnd).padding(16.dp).clip(rounded(20.dp)).background(c.primaryContainer).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(countText(songs.size, "song"), style = MaterialTheme.typography.titleMediumEmphasized, color = c.onPrimaryContainer)
        }
    }
}
