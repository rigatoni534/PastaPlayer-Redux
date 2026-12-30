@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.tv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.kyant.backdrop.Backdrop
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.sync.Peer
import com.rigatoni534.pastaplayer.sync.QueuedSong
import com.rigatoni534.pastaplayer.sync.RemoteSongs
import com.rigatoni534.pastaplayer.sync.Sync
import com.rigatoni534.pastaplayer.sync.ThereSong
import com.rigatoni534.pastaplayer.ui.frosted
import java.io.IOException

/** What's been fetched of a device's library. */
private sealed interface Shelf {
    data object Fetching : Shelf
    data class Wrong(val why: String) : Shelf
    class Full(val songs: List<ThereSong>) : Shelf {
        val albums = songs.groupBy { it.key.album to it.albumArtist }.values
            .map { s -> s.sortedBy { it.track } }.sortedBy { it.first().key.album.lowercase() }
        val byTitle = songs.sortedBy { it.key.title.lowercase() }
    }
}

/**
 * The music on your other devices: by album or by song, played here as it comes over from the
 * device it's on. [onPlayed] is for going to the player.
 */
@Composable
internal fun TvLibrary(peers: List<Peer>, shapes: Backdrop?, onPlayed: () -> Unit, onBack: () -> Unit) {
    Sync.Look()
    // Other TVs have no music of their own.
    val devices = peers.filter { it.kind != "tv" }
    var chosen by remember { mutableStateOf<String?>(null) }
    val peer = devices.firstOrNull { it.id == chosen }
        ?: devices.firstOrNull { Sync.around[it.id]?.here == true } ?: devices.firstOrNull()
    var albums by remember { mutableStateOf(true) }
    var album by remember(peer?.id) { mutableStateOf<List<ThereSong>?>(null) }
    var shelf by remember(peer?.id) { mutableStateOf<Shelf>(Shelf.Fetching) }
    var again by remember { mutableStateOf(0) }
    val here = peer != null && Sync.around[peer.id]?.here == true
    LaunchedEffect(peer?.id, here, again) {
        val from = peer ?: return@LaunchedEffect
        if (shelf is Shelf.Full) return@LaunchedEffect
        shelf = try {
            val songs = Sync.node.library(from)
            if (songs.isEmpty()) Shelf.Wrong("Nothing came over. Open PastaPlayer on ${from.name} and update it, then try again.")
            else Shelf.Full(songs)
        } catch (e: IOException) {
            Shelf.Wrong("${e.message}. Is PastaPlayer open on ${from.name}?")
        }
    }
    BackHandler { if (album != null) album = null else onBack() }

    fun play(songs: List<ThereSong>, at: Int, mixed: Boolean = false) {
        val from = peer ?: return
        // Enough for hours, without handing the player a whole library at once.
        val order = if (mixed) songs.shuffled() else songs
        val start = (at - 100).coerceAtLeast(0)
        val items = order.subList(start, minOf(order.size, start + 1_000)).mapNotNull { itemOf(from, it) }
        if (items.isEmpty()) return
        PlayerController.playItems(items, (at - start).coerceIn(items.indices), 0, Player.REPEAT_MODE_OFF, true)
        onPlayed()
    }

    val c = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp)
            .frosted(shapes, RoundedCornerShape(38.dp), c.surfaceContainer, plain = if (shapes != null) 0.92f else 1f).padding(20.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Library", Modifier.padding(start = 8.dp, end = 12.dp), style = MaterialTheme.typography.headlineMediumEmphasized, fontWeight = FontWeight.SemiBold)
            if (devices.size > 1) TvButton(R.drawable.ms_devices, peer?.name.orEmpty(), height = 36.dp) {
                chosen = devices[(devices.indexOfFirst { it.id == peer?.id } + 1) % devices.size].id
            }
            TvButton(if (albums) R.drawable.ms_music_note else R.drawable.ms_album, if (albums) "Songs" else "Albums", first = true, height = 36.dp) {
                albums = !albums
                album = null
            }
            (shelf as? Shelf.Full)?.let { full -> TvButton(R.drawable.ms_shuffle, "Shuffle", height = 36.dp) { play(album ?: full.songs, 0, mixed = true) } }
        }
        when (val s = shelf) {
            Shelf.Fetching -> Text(
                if (peer == null) "Pair a phone or a PC to see its music here." else "Fetching what's on ${peer.name}…",
                Modifier.padding(12.dp), style = MaterialTheme.typography.titleMedium, color = Soft,
            )
            is Shelf.Wrong -> Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.why, style = MaterialTheme.typography.titleMedium, color = Soft)
                TvButton(R.drawable.ms_sync, "Try again", height = 36.dp) {
                    shelf = Shelf.Fetching
                    again++
                }
            }
            is Shelf.Full -> {
                val open = album
                val grid = rememberLazyGridState()
                if (albums && open == null) LazyVerticalGrid(
                    GridCells.Adaptive(132.dp), Modifier.fillMaxSize().padding(top = 8.dp), grid,
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(s.albums, key = { it.first().id }) { songs ->
                        val first = songs.first()
                        Pick({ album = songs }, Modifier) {
                            Column(Modifier.padding(8.dp)) {
                                AlbumArt(remember(peer?.id, first.id) { peer?.let { itemOf(it, first) }?.mediaMetadata?.artworkUri }, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(18.dp), iconSize = 40.dp)
                                Text(first.key.album.ifBlank { "Unknown album" }, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(ArtistNames.display(first.albumArtist.ifBlank { first.key.artist }), style = MaterialTheme.typography.bodySmall, color = Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                } else {
                    val songs = if (albums) open!! else s.byTitle
                    // Into an opened album, onto its first song.
                    val top = remember(songs) { FocusRequester() }
                    if (albums) LaunchedEffect(songs) { runCatching { top.requestFocus() } }
                    LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp), contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        itemsIndexed(songs, key = { _, song -> song.id }) { i, song ->
                            Pick({ play(songs, i) }, if (i == 0) Modifier.focusRequester(top) else Modifier) {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                                    Text(song.key.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(ArtistNames.display(song.key.artist) + " · " + song.key.album, style = MaterialTheme.typography.bodySmall, color = Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun itemOf(peer: Peer, song: ThereSong): MediaItem? = RemoteSongs.item(peer, QueuedSong(song.key, song.id))

/** Something in the library the remote can be on. */
@Composable
internal fun Pick(onClick: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val grow by animateFloatAsState(if (focused) 1.03f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "pick")
    val fill by animateColorAsState(if (focused) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, label = "fill")
    val shape = RoundedCornerShape(24.dp)
    androidx.compose.foundation.layout.Box(
        modifier.scale(grow).background(fill, shape).picked(focused, shape).clip(shape).clickable(source, null, onClick = onClick),
    ) { content() }
}
