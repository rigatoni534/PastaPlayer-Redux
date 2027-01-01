@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.tv

import androidx.compose.ui.graphics.graphicsLayer
import com.rigatoni534.pastaplayer.ui.appears
import com.rigatoni534.pastaplayer.ui.focusPop
import com.rigatoni534.pastaplayer.ui.grows
import com.rigatoni534.pastaplayer.ui.rounded
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.kyant.backdrop.Backdrop
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.music.SongFinder
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playback.ShuffleTaste
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.playlists.Playlists
import com.rigatoni534.pastaplayer.sync.Peer
import com.rigatoni534.pastaplayer.sync.RemoteSongs
import com.rigatoni534.pastaplayer.sync.SaveWish
import com.rigatoni534.pastaplayer.sync.SavedSong
import com.rigatoni534.pastaplayer.sync.Sync
import com.rigatoni534.pastaplayer.sync.ThereSong
import com.rigatoni534.pastaplayer.ui.frosted
import java.io.IOException

/** What's been fetched of a device's library. */
private sealed interface Shelf {
    data object Fetching : Shelf
    data class Wrong(val why: String) : Shelf
    class Full(val songs: List<ThereSong>) : Shelf
}

/** A song as the library shows it: what it is, and where it's from ("device/number"). */
private class Listed(val key: SongKey, val albumArtist: String, val track: Int, val from: String)

/** An album or a playlist: a handful of songs under one name. */
private class Shelved(val id: String, val title: String, val songs: List<Listed>)

private enum class Section(val title: String, @param:DrawableRes val icon: Int) {
    Albums("Albums", R.drawable.ms_album),
    Songs("Songs", R.drawable.ms_music_note),
    Playlists("Playlists", R.drawable.ms_queue_music),
    Favorites("Favorites", R.drawable.ms_favorite),
    Saved("Saved on this TV", R.drawable.ms_download),
}

private class Action(@param:DrawableRes val icon: Int, val label: String, val run: () -> Unit)

/** What holding OK brings up, and what the remote was on before. */
private class Held(val title: String, val actions: List<Action>, val from: FocusRequester)

private fun albumsOf(songs: List<Listed>): List<Shelved> = songs.groupBy { it.key.album to it.albumArtist }
    .map { (name, its) -> Shelved("album:${name.first}\n${name.second}", name.first.ifBlank { "Unknown album" }, its.sortedBy { it.track }) }
    .sortedBy { it.songs.first().key.album.lowercase() }

/**
 * The music on your other devices, and what's saved on this TV: by album, by song, by playlist or
 * the favorites. Holding OK on something offers to save it here. [onPlayed] is for going to the player.
 */
@Composable
internal fun TvLibrary(peers: List<Peer>, shapes: Backdrop?, onPlayed: () -> Unit, onBack: () -> Unit) {
    Sync.Look()
    // Other TVs have no music of their own.
    val devices = peers.filter { it.kind != "tv" }
    var chosen by remember { mutableStateOf<String?>(null) }
    val peer = devices.firstOrNull { it.id == chosen }
        ?: devices.firstOrNull { Sync.around[it.id]?.here == true } ?: devices.firstOrNull()
    val kept = TvSaving.songs
    var section by remember {
        val nobody = devices.none { Sync.around[it.id]?.here == true }
        mutableStateOf(if (nobody && TvSaving.songs.any { it.done }) Section.Saved else Section.Albums)
    }
    var open by remember(peer?.id) { mutableStateOf<String?>(null) }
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

    val theirs = remember(shelf, peer?.id) {
        val full = shelf as? Shelf.Full
        if (full == null || peer == null) emptyList() else full.songs.map { Listed(it.key, it.albumArtist, it.track, "${peer.id}/${it.id}") }
    }
    val byTitle = remember(theirs) { theirs.sortedBy { it.key.title.lowercase() } }
    val albums = remember(theirs) { albumsOf(theirs) }
    val mine = remember(kept) { kept.map { Listed(it.key, it.albumArtist, it.track, it.from.first()) } }
    val saved = remember(kept) { SongFinder(kept) { it.key } }
    // Playlists and favorites are this TV's own copy: they're found among what's there and what's saved.
    val pool = remember(theirs, kept) {
        SongFinder(theirs + kept.filter { it.done }.map { Listed(it.key, it.albumArtist, it.track, it.from.first()) }) { it.key }
    }
    fun found(keys: List<SongKey>) = keys.mapNotNull(pool::find).distinctBy { it.from }
    val playlists = Playlists.all.orEmpty()
    val favoriteKeys = Favorites.songs
    val favorites = remember(favoriteKeys, pool) { found(favoriteKeys) }
    val lists = remember(playlists, pool) { playlists.map { Shelved("playlist:${it.id}", it.name, found(it.songs)) } }

    val opened = when (section) {
        Section.Albums -> albums.firstOrNull { it.id == open }
        Section.Playlists -> lists.firstOrNull { it.id == open }
        else -> null
    }

    // ---- The remote ----

    // Where the pages were scrolled to, for coming back.
    val grid = rememberLazyGridState()
    val listed = rememberLazyListState()
    val chips = remember { Section.entries.associateWith { FocusRequester() } }
    LaunchedEffect(Unit) { runCatching { chips.getValue(section).requestFocus() } }
    var held by remember { mutableStateOf<Held?>(null) }
    var returnTo by remember { mutableStateOf<FocusRequester?>(null) }
    LaunchedEffect(returnTo) {
        val to = returnTo ?: return@LaunchedEffect
        // Once what's changed has been laid out.
        withFrameNanos {}
        withFrameNanos {}
        runCatching { to.requestFocus() }.onFailure { runCatching { chips.getValue(section).requestFocus() } }
        returnTo = null
    }
    // The album or playlist just come out of, to go back onto.
    var cameFrom by remember { mutableStateOf<String?>(null) }
    // The last of what was saved has gone: so has its page.
    LaunchedEffect(kept.isEmpty()) {
        if (kept.isEmpty() && section == Section.Saved) {
            section = Section.Albums
            returnTo = chips.getValue(Section.Albums)
        }
    }
    BackHandler {
        val menu = held
        if (menu != null) {
            held = null
            returnTo = menu.from
        } else if (open != null) {
            cameFrom = open
            open = null
        } else onBack()
    }

    // ---- What can be done ----

    fun entry(song: Listed): SavedSong? = saved.find(song.key)

    fun play(songs: List<Listed>, at: Int, mixed: Boolean = false) {
        val picked = songs.getOrNull(at)
        fun playable(s: Listed) = entry(s)?.done == true || Sync.around[s.from.substringBefore('/')]?.here == true
        // With devices off, only what can be heard, unless that leaves out the very one asked for.
        val all = if (!mixed && picked != null && !playable(picked)) songs else songs.filter(::playable).ifEmpty { songs }
        val order = if (mixed) ShuffleTaste.mix(all) { it.key } else all
        val index = if (mixed) 0 else order.indexOf(picked).coerceAtLeast(0)
        // Enough for hours, without handing the player a whole library at once.
        val start = (index - 100).coerceAtLeast(0)
        val items = order.subList(start, minOf(order.size, start + 1_000)).mapNotNull { RemoteSongs.itemAt(it.from, it.key) }
        if (items.isEmpty()) return
        PlayerController.playItems(items, (index - start).coerceIn(items.indices), 0, Player.REPEAT_MODE_OFF, true)
        onPlayed()
    }

    fun save(songs: List<Listed>) = TvSaving.save(songs.map { SaveWish(it.key, it.albumArtist, it.track, it.from) })
    fun removal(songs: List<Listed>) = songs.mapNotNullTo(HashSet()) { entry(it)?.n }

    val context = LocalContext.current
    fun songMenu(songs: List<Listed>, at: Int, focus: FocusRequester) {
        val song = songs[at]
        val there = entry(song)
        val favorite = song.key in Favorites
        held = Held(
            song.key.title,
            listOf(
                Action(R.drawable.ms_play_arrow_fill, "Play") { play(songs, at) },
                if (there == null) Action(R.drawable.ms_download, "Save to TV") { save(listOf(song)) }
                else Action(R.drawable.ms_delete, if (there.done) "Remove from TV" else "Don't save it") {
                    TvSaving.remove(setOf(there.n))
                    // Its row goes with it there.
                    if (section == Section.Saved) returnTo = chips.getValue(Section.Saved)
                },
                Action(if (favorite) R.drawable.ms_favorite_fill else R.drawable.ms_favorite, if (favorite) "Remove from favorites" else "Add to favorites") {
                    Favorites.set(context, song.key, !favorite)
                    if (section == Section.Favorites && favorite) returnTo = chips.getValue(Section.Favorites)
                },
            ),
            focus,
        )
    }
    fun listMenu(list: Shelved, focus: FocusRequester) {
        if (list.songs.isEmpty()) return
        val there = removal(list.songs)
        held = Held(
            list.title,
            listOfNotNull(
                Action(R.drawable.ms_play_arrow_fill, "Play") { play(list.songs, 0) },
                Action(R.drawable.ms_shuffle, "Shuffle") { play(list.songs, 0, mixed = true) },
                if (list.songs.any { entry(it) == null }) Action(R.drawable.ms_download, "Save to TV") { save(list.songs) } else null,
                if (there.isNotEmpty()) Action(R.drawable.ms_delete, "Remove from TV") { TvSaving.remove(there) } else null,
            ),
            focus,
        )
    }

    val inOrder = remember(mine) { mine.sortedWith(compareBy({ it.key.album.lowercase() }, { it.track }, { it.key.title.lowercase() })) }
    // What the buttons at the top work on.
    val shown: List<Listed> = opened?.songs ?: when (section) {
        Section.Albums, Section.Songs -> byTitle
        Section.Favorites -> favorites
        Section.Saved -> inOrder
        Section.Playlists -> emptyList()
    }

    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp)
                .frosted(shapes, rounded(38.dp), c.surfaceContainer, plain = if (shapes != null) 0.92f else 1f).padding(20.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Library", Modifier.padding(start = 8.dp, end = 12.dp), style = MaterialTheme.typography.headlineMediumEmphasized, fontWeight = FontWeight.SemiBold)
                if (devices.size > 1) TvButton(R.drawable.ms_devices, peer?.name.orEmpty(), height = 36.dp) {
                    chosen = devices[(devices.indexOfFirst { it.id == peer?.id } + 1) % devices.size].id
                }
                Spacer(Modifier.weight(1f))
                if (shown.isNotEmpty()) {
                    TvButton(R.drawable.ms_shuffle, "Shuffle", height = 36.dp) { play(shown, 0, mixed = true) }
                    if (opened != null || section == Section.Favorites) {
                        // One button, saving or taking away: the remote stays on it.
                        val all = shown.all { entry(it) != null }
                        TvButton(if (all) R.drawable.ms_delete else R.drawable.ms_download, if (all) "Remove from TV" else "Save to TV", height = 36.dp) {
                            if (all) TvSaving.remove(removal(shown)) else save(shown)
                        }
                    }
                }
                if (section == Section.Saved && kept.isNotEmpty()) {
                    var sure by remember { mutableStateOf(false) }
                    TvButton(R.drawable.ms_delete, if (sure) "Press again to remove all" else "Remove all", height = 36.dp) {
                        if (sure) TvSaving.removeAll() else sure = true
                    }
                }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (s in Section.entries) {
                    if (s == Section.Saved && kept.isEmpty()) continue
                    Chip(s, s == section, chips.getValue(s)) {
                        section = s
                        open = null
                    }
                }
            }
            if (opened != null) Text(
                "${opened.title} · ${songs(opened.songs.size)}",
                Modifier.padding(start = 12.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium, color = c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            else if (section == Section.Saved) {
                val done = kept.count { it.done }
                val waiting = kept.size - done
                Text(
                    songs(done) + (if (waiting > 0) " · $waiting to go" else "") + " · ${Formatter.formatShortFileSize(context, TvSaving.used)} used · " +
                        "room for ${Formatter.formatShortFileSize(context, TvSaving.left)} more",
                    Modifier.padding(start = 12.dp, top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = Soft, maxLines = 1,
                )
            }
            // Said wherever you are: something asked for isn't coming.
            val note = TvSaving.note
            if (note != null && kept.any { !it.done }) Text(note, Modifier.padding(start = 12.dp, top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = c.tertiary)

            val fromThere = section == Section.Albums || section == Section.Songs
            val s = shelf
            when {
                fromThere && peer == null -> Note("Pair a phone or a PC to see its music here.")
                fromThere && s is Shelf.Fetching -> Note("Fetching what's on ${peer?.name}…")
                fromThere && s is Shelf.Wrong -> Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(s.why, style = MaterialTheme.typography.titleMedium, color = Soft)
                    TvButton(R.drawable.ms_sync, "Try again", height = 36.dp) {
                        shelf = Shelf.Fetching
                        again++
                    }
                }
                section == Section.Albums && opened == null -> {
                    LazyVerticalGrid(
                        GridCells.Adaptive(132.dp), Modifier.fillMaxSize().padding(top = 8.dp), grid,
                        contentPadding = PaddingValues(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(albums, key = { it.id }) { album ->
                            val first = album.songs.first()
                            val focus = remember { FocusRequester() }
                            if (cameFrom == album.id) LaunchedEffect(Unit) {
                                runCatching { focus.requestFocus() }
                                cameFrom = null
                            }
                            Pick({ open = album.id }, Modifier.focusRequester(focus), onHold = { listMenu(album, focus) }) {
                                Column(Modifier.padding(8.dp)) {
                                    Box {
                                        TvCover(remember(first.from) { RemoteSongs.coverAt(first.from, first.key) }, Modifier.fillMaxWidth().aspectRatio(1f), rounded(18.dp), 40.dp)
                                        if (album.songs.all { entry(it)?.done == true }) Box(
                                            Modifier.align(Alignment.BottomEnd).padding(6.dp).size(24.dp).background(c.primary, CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) { Icon(painterResource(R.drawable.ms_check), "Saved on this TV", Modifier.size(16.dp), tint = c.onPrimary) }
                                    }
                                    Text(album.title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(ArtistNames.display(first.albumArtist.ifBlank { first.key.artist }), style = MaterialTheme.typography.bodySmall, color = Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                section == Section.Playlists && opened == null -> {
                    if (lists.isEmpty()) Note("Playlists you make on your phone or PC show up here.")
                    else LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp), listed, contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        items(lists, key = { it.id }) { list ->
                            val focus = remember { FocusRequester() }
                            if (cameFrom == list.id) LaunchedEffect(Unit) {
                                runCatching { focus.requestFocus() }
                                cameFrom = null
                            }
                            Pick({ open = list.id }, Modifier.focusRequester(focus), onHold = { listMenu(list, focus) }) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    val first = list.songs.firstOrNull()
                                    TvCover(remember(first?.from) { first?.let { RemoteSongs.coverAt(it.from, it.key) } }, Modifier.size(44.dp), rounded(12.dp), 20.dp)
                                    Column(Modifier.padding(start = 14.dp)) {
                                        Text(list.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(songs(list.songs.size), style = MaterialTheme.typography.bodySmall, color = Soft)
                                    }
                                }
                            }
                        }
                    }
                }
                shown.isEmpty() -> Note(
                    when {
                        opened != null -> "None of its songs can be found. Turn on the device they're on."
                        section == Section.Favorites && favoriteKeys.isEmpty() -> "Songs you favorite show up here."
                        section == Section.Favorites -> "Turn on the device your favorites are on to see them."
                        else -> "Nothing here yet."
                    },
                )
                else -> key(section, open) {
                    // Into an opened album or playlist, onto its first song.
                    val top = remember { FocusRequester() }
                    if (opened != null) LaunchedEffect(Unit) { runCatching { top.requestFocus() } }
                    LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp), contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        itemsIndexed(shown, key = { _, song -> song.from + song.key }) { i, song ->
                            val own = remember { FocusRequester() }
                            val focus = if (i == 0) top else own
                            Pick({ play(shown, i) }, Modifier.focusRequester(focus), onHold = { songMenu(shown, i, focus) }) {
                                SongLine(song, entry(song))
                            }
                        }
                    }
                }
            }
        }
        held?.let { menu ->
            HoldMenu(menu) {
                held = null
                returnTo = menu.from
            }
        }
    }
}

private fun songs(count: Int) = if (count == 1) "1 song" else "$count songs"

@Composable
private fun Note(text: String) = Text(text, Modifier.padding(12.dp), style = MaterialTheme.typography.titleMedium, color = Soft)

/** A song in a list: its cover, what it is, and whether it's saved here. */
@Composable
private fun SongLine(song: Listed, saved: SavedSong?) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        TvCover(remember(song.from) { RemoteSongs.coverAt(song.from, song.key) }, Modifier.size(40.dp), rounded(10.dp), 18.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(song.key.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(ArtistNames.display(song.key.artist) + " · " + song.key.album, style = MaterialTheme.typography.bodySmall, color = Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        when {
            saved == null -> {}
            saved.done -> Icon(painterResource(R.drawable.ms_check), "Saved on this TV", Modifier.padding(start = 12.dp).size(20.dp), tint = c.primary)
            saved.n == TvSaving.fetching -> Text("${(TvSaving.share * 100).toInt()}%", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.labelLarge, color = c.primary)
            else -> Icon(painterResource(R.drawable.ms_download), "Waiting to be saved", Modifier.padding(start = 12.dp).size(20.dp), tint = Soft)
        }
    }
}

/** One of the library's pages, filled when it's the one that's open. */
@Composable
private fun Chip(section: Section, selected: Boolean, focus: FocusRequester, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val fill by animateColorAsState(if (selected) c.primary else c.secondaryContainer, label = "fill")
    val ink by animateColorAsState(if (selected) c.onPrimary else c.onSecondaryContainer, label = "ink")
    val shape = if (selected) rounded(12.dp) else CircleShape
    Row(
        Modifier.focusRequester(focus).focusPop(focused).height(32.dp).background(fill, shape).picked(focused, shape).clip(shape)
            .clickable(source, null, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(section.icon), null, Modifier.size(16.dp), tint = ink)
        Text(section.title, Modifier.padding(start = 6.dp), color = ink, style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1)
    }
}

/** What holding OK on something offers, over everything. Back closes it. */
@Composable
private fun HoldMenu(menu: Held, onDismiss: () -> Unit) {
    // Whether OK has gone down in here: the one still held from opening it mustn't press anything.
    var armed by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f))
            .focusProperties { onExit = { cancelFocusChange() } }.focusGroup()
            .onPreviewKeyEvent { e ->
                if (e.key != Key.DirectionCenter && e.key != Key.Enter && e.key != Key.NumPadEnter) false
                else if (e.type == KeyEventType.KeyDown) {
                    if (e.nativeKeyEvent.repeatCount == 0) armed = true
                    !armed
                } else !armed
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.appears().width(360.dp).background(c.surfaceContainerHigh, rounded(32.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(menu.title, Modifier.padding(start = 6.dp, bottom = 4.dp), style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
            menu.actions.forEachIndexed { i, action ->
                TvButton(action.icon, action.label, Modifier.fillMaxWidth(), first = i == 0, height = 44.dp) {
                    onDismiss()
                    action.run()
                }
            }
        }
    }
}

/** Something in the library the remote can be on. With [onHold], holding OK does that. */
@Composable
internal fun Pick(onClick: () -> Unit, modifier: Modifier, onHold: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val grow by animateFloatAsState(if (focused) 1.03f else 1f, grows(), label = "pick")
    val fill by animateColorAsState(if (focused) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, label = "fill")
    val shape = rounded(24.dp)
    // Whether OK went down on this, and whether it's been down long enough to count as held.
    var down by remember { mutableStateOf(false) }
    var long by remember { mutableStateOf(false) }
    val press = if (onHold == null) Modifier.clickable(source, null, onClick = onClick) else Modifier
        .onPreviewKeyEvent { e ->
            val pressed = e.type == KeyEventType.KeyDown
            when (e.key) {
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                    if (pressed && e.nativeKeyEvent.repeatCount == 0) {
                        down = true
                        long = false
                    } else if (pressed && down && !long) {
                        long = true
                        onHold()
                    } else if (!pressed) {
                        if (down && !long) onClick()
                        down = false
                    }
                    true
                }
                Key.Menu -> {
                    if (pressed) onHold()
                    true
                }
                else -> false
            }
        }
        .focusable(interactionSource = source)
    Box(modifier.graphicsLayer { scaleX = grow; scaleY = grow }.background(fill, shape).picked(focused, shape).clip(shape).then(press)) { content() }
}
