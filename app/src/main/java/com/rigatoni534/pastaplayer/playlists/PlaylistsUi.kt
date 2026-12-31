@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.rigatoni534.pastaplayer.playlists

import com.rigatoni534.pastaplayer.ui.coverHeader
import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.coverSource
import com.rigatoni534.pastaplayer.ui.rememberCoverSource
import com.rigatoni534.pastaplayer.ui.rounded
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import androidx.compose.runtime.saveable.rememberSaveable
import com.rigatoni534.pastaplayer.ui.screenSlide
import com.rigatoni534.pastaplayer.ui.SmartMotion
import com.rigatoni534.pastaplayer.ui.PredictiveBackHost
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.music.PermissionCard
import com.rigatoni534.pastaplayer.music.LoadingMusic
import com.rigatoni534.pastaplayer.library.buttonHeight
import com.rigatoni534.pastaplayer.library.artWidth
import com.rigatoni534.pastaplayer.library.Details
import com.rigatoni534.pastaplayer.library.BlockPage
import com.rigatoni534.pastaplayer.layout.ScreenLayout
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.layout.BlockSpec
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.layout.Block
import com.rigatoni534.pastaplayer.library.PlayButtons
import com.rigatoni534.pastaplayer.library.countText
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.ListRow
import com.rigatoni534.pastaplayer.music.MessageCard
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.music.SongRow
import com.rigatoni534.pastaplayer.music.formatDuration
import com.rigatoni534.pastaplayer.music.key
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.ui.Reorder
import com.rigatoni534.pastaplayer.ui.TabPage
import com.rigatoni534.pastaplayer.ui.expressiveItem
import com.rigatoni534.pastaplayer.ui.glass.AlertDialog
import com.rigatoni534.pastaplayer.ui.glass.Button
import com.rigatoni534.pastaplayer.ui.glass.DropdownMenu
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.ModalBottomSheet
import com.rigatoni534.pastaplayer.ui.glass.OutlinedTextField
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.rememberReorder
import com.rigatoni534.pastaplayer.ui.reorderHandle
import com.rigatoni534.pastaplayer.ui.reordered

/** A song's key in a list: text, so the list can remember its place. */
internal val SongKey.id get() = "song:$title\n$artist\n$album\n$durationMs"

/** A playlist's cover: its first four albums, or just the first when there aren't that many. */
@Composable
internal fun PlaylistArt(songs: List<Song>, modifier: Modifier, shape: Shape, iconSize: Dp = 24.dp) {
    val covers = remember(songs) { songs.asSequence().distinctBy { it.albumId }.take(4).map { it.artUri }.toList() }
    if (covers.size < 4) AlbumArt(covers.firstOrNull(), modifier, shape, iconSize)
    else Column(modifier.clip(shape)) {
        covers.chunked(2).forEach { row ->
            Row(Modifier.weight(1f)) { row.forEach { AlbumArt(it, Modifier.weight(1f).fillMaxSize(), RectangleShape, iconSize / 2) } }
        }
    }
}

/** The Playlists section of the library: a button for a new one, then all of them. */
internal fun LazyListScope.playlistList(playlists: List<Playlist>, library: LibraryState.Ready, open: (Playlist) -> Unit) {
    if (playlists.isEmpty()) {
        if (Playlists.all != null) item(key = "noPlaylists") {
            MessageCard(
                icon = R.drawable.ms_queue_music,
                shape = MaterialShapes.Clover4Leaf,
                title = "No playlists yet",
                body = "Make one here, or from any song's menu with Add to playlist.",
            ) { NewPlaylist { ask -> Button(onClick = ask, modifier = Modifier.height(52.dp)) { NewLabel() } } }
        }
        return
    }
    item(key = "newPlaylist") {
        NewPlaylist { ask -> FilledTonalButton(onClick = ask, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).height(52.dp)) { NewLabel() } }
    }
    itemsIndexed(playlists, key = { _, p -> "playlist:${p.id}" }) { i, playlist ->
        val cover = rememberCoverSource("playlist:${playlist.id}")
        ListRow(onClick = { cover.go(); open(playlist) }, modifier = expressiveItem(), index = i, count = playlists.size) {
            val songs = remember(playlist, library) { playlist.songs.mapNotNull(library::song) }
            PlaylistArt(songs, Modifier.size(54.dp).coverSource(cover), rounded(14.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(playlist.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(countText(playlist.songs.size, "song"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun NewLabel() {
    Icon(painterResource(R.drawable.ms_add), null)
    Spacer(Modifier.width(8.dp))
    Text("New playlist")
}

/** The wide "New playlist" button over a grid of them. */
@Composable
internal fun NewPlaylistButton() {
    NewPlaylist { ask -> FilledTonalButton(onClick = ask, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).height(52.dp)) { NewLabel() } }
}

/** A button of any kind that asks for a name and makes a playlist. */
@Composable
private fun NewPlaylist(button: @Composable (ask: () -> Unit) -> Unit) {
    val context = LocalContext.current
    var asking by remember { mutableStateOf(false) }
    button { asking = true }
    if (asking) NameDialog("New playlist", "", "Create", onDismiss = { asking = false }) { Playlists.create(context, it) }
}

@Composable
internal fun NameDialog(title: String, name: String, confirm: String, onDismiss: () -> Unit, onName: (String) -> Unit) {
    var text by remember { mutableStateOf(name) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun done() {
        val new = text.trim()
        if (new.isEmpty()) return
        onDismiss()
        if (new != name) onName(new)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(100) },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                label = { Text("Name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { done() }),
            )
        },
        confirmButton = { TextButton(onClick = ::done, enabled = text.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** From a song's menu: tap a playlist to put the song in it, or take it out again. */
@Composable
fun AddToPlaylist(song: Song, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val key = song.key
    var naming by remember { mutableStateOf(false) }
    if (naming) {
        NameDialog("New playlist", "", "Create", onDismiss) { Playlists.create(context, it, listOf(key)) }
        return
    }
    val playlists = Playlists.all.orEmpty()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).navigationBarsPadding()) {
            Text("Add to playlist", style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(song.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            FilledTonalButton(onClick = { naming = true }, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp).height(52.dp)) { NewLabel() }
            LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                itemsIndexed(playlists, key = { _, p -> p.id }) { i, playlist ->
                    val here = remember(playlist, key) { key in playlist }
                    ListRow(
                        onClick = { if (here) Playlists.remove(context, playlist.id, key) else Playlists.add(context, playlist.id, key) },
                        index = i,
                        count = playlists.size,
                    ) {
                        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                            Text(playlist.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(countText(playlist.songs.size, "song"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (here) Icon(painterResource(R.drawable.ms_check), "In this playlist", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

private val PlaylistSpecs = listOf(
    BlockSpec("header", "Cover", R.drawable.ms_album, sizes = BlockSize.entries),
    BlockSpec("buttons", "Play and Shuffle", R.drawable.ms_shuffle, sizes = BlockSize.entries),
    BlockSpec("details", "Details", R.drawable.ms_info),
    BlockSpec("songs", "Songs", R.drawable.ms_music_note, canHide = false),
)

private val PlaylistDefault = ScreenLayout(listOf(Block("header"), Block("buttons"), Block("details", on = false), Block("songs")))

@Composable
internal fun PlaylistPage(playlist: Playlist, library: LibraryState.Ready, onBack: () -> Unit) {
    val context = LocalContext.current
    val list = rememberLazyListState()
    // Favorites are a list like any other, but in the order they were picked, and not for renaming or deleting.
    val favorites = playlist.id == Favorites.Id
    // As it's being dragged around; the playlist itself changes when the song's let go.
    val order = remember(playlist.id, playlist.songs) { playlist.songs.toMutableStateList() }
    val found = remember(playlist.songs, library) { playlist.songs.associateWith(library::song) }
    val songs = remember(playlist.songs, library) { playlist.songs.mapNotNull { found[it] } }
    val reorder = rememberReorder(
        list, order = { order.map { it.id } }, onMove = { from, to -> order.add(to, order.removeAt(from)) },
        onDrop = { Playlists.reorder(context, playlist.id, order.toList()) },
    )
    BlockPage(
        ScreenId.Playlist, PlaylistSpecs, PlaylistDefault, setOf("songs"),
        playlist.name,
        countText(playlist.songs.size, "song") + if (songs.isEmpty()) "" else " · " + formatDuration(playlist.songs.sumOf { it.durationMs }),
        onBack,
        actions = { if (!favorites) PlaylistMenu(playlist, onDeleted = onBack) },
        listState = list,
        about = playlist.songs.isNotEmpty(),
        head = { block ->
            when (block.kind) {
                "header" -> if (playlist.songs.isNotEmpty()) {
                    val cover: @Composable (Modifier) -> Unit = {
                        if (favorites) FavoritesArt(it, rounded(28.dp), iconSize = 96.dp)
                        else PlaylistArt(songs, it, rounded(28.dp), iconSize = 64.dp)
                    }
                    cover(Modifier.fillMaxWidth(artWidth(block.size, phone = 0.6f)).aspectRatio(1f).coverHeader("playlist:${playlist.id}", cover))
                }
                "buttons" -> if (songs.isNotEmpty()) PlayButtons(
                    onPlay = { PlayerController.play(songs) },
                    onShuffle = { PlayerController.play(songs, shuffled = true) },
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                    height = buttonHeight(block.size),
                )
                "details" -> if (playlist.songs.isNotEmpty()) Details(
                    listOfNotNull(
                        "Songs" to "${playlist.songs.size}",
                        "Albums" to "${songs.distinctBy { it.albumId }.size}",
                        "Length" to formatDuration(playlist.songs.sumOf { it.durationMs }),
                        (playlist.songs.size - songs.size).takeIf { it > 0 }?.let { "Not on this ${Device.name}" to "$it" },
                    ),
                )
            }
        },
        body = {
            if (playlist.songs.isEmpty()) item(key = "emptyPlaylist") {
                MessageCard(
                    icon = R.drawable.ms_playlist_add,
                    shape = MaterialShapes.Cookie6Sided,
                    title = "Nothing in it yet",
                    body = "Find a song in your library, open its menu and pick ${if (favorites) "Add to favorites" else "Add to playlist"}.",
                )
            }
            itemsIndexed(order, key = { _, k -> k.id }) { i, key ->
                val modifier = if (reorder.holds(key.id)) Modifier.reordered(reorder) else expressiveItem()
                val remove: () -> Unit = { if (favorites) Favorites.set(context, key, false) else Playlists.remove(context, playlist.id, key) }
                val song = found[key]
                if (song == null) MissingSong(key, remove, i, order.size, modifier) { Handle(reorder, key) }
                else SongRow(
                    song,
                    onClick = {
                        val here = order.mapNotNull { found[it] }
                        PlayerController.play(here, order.take(i).count { found[it] != null })
                    },
                    modifier = modifier,
                    index = i,
                    count = order.size,
                    // (A favorite's menu takes it off already.)
                    onRemove = remove.takeUnless { favorites },
                ) { if (!favorites) Handle(reorder, key) }
            }
        },
    )
}

/** The Playlists tab: Favorites and every playlist, each opening its page. */
@Composable
fun PlaylistsScreen() {
    val library = rememberLibrary()
    var open by rememberSaveable { mutableStateOf("") }
    val motion = MaterialTheme.motionScheme
    val level = LocalMotion.current
    PredictiveBackHost(
        current = open,
        backTarget = "",
        enabled = open != "",
        onBack = { open = "" },
        modifier = Modifier.fillMaxSize(),
        label = "playlistPage",
        flightKey = { if (it == "") null else "playlist:$it" },
        transitionSpec = { screenSlide(targetState != "", motion, level) },
    ) { id ->
        val ready = library as? LibraryState.Ready
        val playlist = if (id == "") null else if (id == Favorites.Id) Favorites.asPlaylist() else Playlists.get(id)
        if (ready != null && playlist != null) PlaylistPage(playlist, ready, onBack = { open = "" })
        else {
            val all = Playlists.all.orEmpty()
            fun show(what: String) {
                SmartMotion.open()
                open = what
            }
            TabPage("Playlists", if (all.isEmpty()) null else countText(all.size, "playlist")) {
                when (library) {
                    LibraryState.NeedsPermission -> item { PermissionCard() }
                    LibraryState.Loading -> item { LoadingMusic() }
                    is LibraryState.Ready -> {
                        if (Favorites.songs.isNotEmpty()) favoritesRow { show(Favorites.Id) }
                        playlistList(all, library) { show(it.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Handle(reorder: Reorder, key: SongKey) {
    Box(Modifier.size(width = 36.dp, height = 48.dp).reorderHandle(reorder, key.id), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ms_drag_handle), "Drag to move ${key.title}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A song that's in the playlist, but not on this device: it keeps its place for the devices that have it. */
@Composable
internal fun MissingSong(key: SongKey, onRemove: () -> Unit, index: Int, count: Int, modifier: Modifier, end: @Composable () -> Unit = {}) {
    ListRow(onClick = {}, modifier = modifier, index = index, count = count) {
        AlbumArt(null, Modifier.size(48.dp).alpha(0.5f))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).alpha(0.6f)) {
            Text(key.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                ArtistNames.display(key.artist) + " · not on this ${Device.name}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onRemove) { Icon(painterResource(R.drawable.ms_close), "Remove ${key.title} from the list") }
        end()
    }
}

/** Rename and Delete, at the top of a playlist's page. */
@Composable
private fun PlaylistMenu(playlist: Playlist, onDeleted: () -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(painterResource(R.drawable.ms_more_vert), "More for ${playlist.name}") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Rename") },
                leadingIcon = { Icon(painterResource(R.drawable.ms_edit), null) },
                onClick = {
                    open = false
                    renaming = true
                },
            )
            DropdownMenuItem(
                text = { Text("Delete") },
                leadingIcon = { Icon(painterResource(R.drawable.ms_delete), null) },
                onClick = {
                    open = false
                    deleting = true
                },
            )
        }
    }
    if (renaming) NameDialog("Rename playlist", playlist.name, "Rename", onDismiss = { renaming = false }) { Playlists.rename(context, playlist.id, it) }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete ${playlist.name}?") },
        text = { Text("The songs stay in your library. This can't be undone.") },
        confirmButton = {
            TextButton(onClick = {
                deleting = false
                onDeleted()
                Playlists.delete(context, playlist.id)
            }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Keep it") } },
    )
}
