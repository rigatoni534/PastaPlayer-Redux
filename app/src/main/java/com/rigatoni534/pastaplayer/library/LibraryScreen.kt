@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.library

import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.ui.LocalPageSides
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.ui.screenSlide
import com.rigatoni534.pastaplayer.music.LoadingMusic
import androidx.compose.material3.toShape
import androidx.compose.material3.MaterialShapes
import androidx.compose.foundation.background
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.rigatoni534.pastaplayer.ui.pressSquish
import com.rigatoni534.pastaplayer.ui.expressiveItem
import com.rigatoni534.pastaplayer.ui.shapeFor
import com.rigatoni534.pastaplayer.ui.pressedCorner
import androidx.annotation.DrawableRes
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.style.TextAlign
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.music.artistText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.music.Album
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.Artist
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.ListRow
import com.rigatoni534.pastaplayer.music.MessageCard
import com.rigatoni534.pastaplayer.music.PermissionCard
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.SongRow
import com.rigatoni534.pastaplayer.music.formatDuration
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.playlists.PlaylistPage
import com.rigatoni534.pastaplayer.playlists.favoritesRow
import com.rigatoni534.pastaplayer.playlists.Playlists
import com.rigatoni534.pastaplayer.playlists.playlistList
import com.rigatoni534.pastaplayer.ui.PredictiveBackHost
import com.rigatoni534.pastaplayer.ui.SmartMotion
import com.rigatoni534.pastaplayer.ui.TabPage
import com.rigatoni534.pastaplayer.ui.glass.Button
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.OutlinedTextField
import com.rigatoni534.pastaplayer.ui.glass.ToggleButton
import com.rigatoni534.pastaplayer.ui.glass.glassActive
import com.rigatoni534.pastaplayer.ui.glassPane
import com.rigatoni534.pastaplayer.ui.smartTap

private enum class Section(val label: String, @param:DrawableRes val icon: Int) {
    Songs("Songs", R.drawable.ms_music_note),
    Albums("Albums", R.drawable.ms_album),
    Artists("Artists", R.drawable.ms_person),
    Playlists("Playlists", R.drawable.ms_queue_music),
}

/** Which page of the library is open: the lists, an album, an artist, or a playlist. */
private sealed interface Page {
    data object Lists : Page
    data class OfAlbum(val id: Long) : Page
    data class OfArtist(val name: String) : Page
    data class OfPlaylist(val id: String) : Page
}

/** Saved as text, so the open page survives rotation and the app being put away. */
private fun Page.key(): String = when (this) {
    Page.Lists -> ""
    is Page.OfAlbum -> "album:$id"
    is Page.OfArtist -> "artist:$name"
    is Page.OfPlaylist -> "playlist:$id"
}

private fun pageOf(key: String): Page = when {
    key.startsWith("album:") -> key.removePrefix("album:").toLongOrNull()?.let(Page::OfAlbum) ?: Page.Lists
    key.startsWith("artist:") -> Page.OfArtist(key.removePrefix("artist:"))
    key.startsWith("playlist:") -> Page.OfPlaylist(key.removePrefix("playlist:"))
    else -> Page.Lists
}

/** Lets another tab open an album or artist page in Library (Home's tiles use this). */
object LibraryRequests {
    /** A page to open, as a page key ("album:12", "artist:Name"). */
    var page by mutableStateOf<String?>(null)
        private set

    var album: Long?
        get() = page?.takeIf { it.startsWith("album:") }?.removePrefix("album:")?.toLongOrNull()
        set(value) { page = value?.let { "album:$it" } }

    fun artist(name: String) {
        page = "artist:$name"
    }

    fun take(): String? = page.also { page = null }
}

/** Library: every song, album, artist and playlist on the phone, with search, and a page for each but songs. */
@Composable
fun LibraryScreen() {
    val library = rememberLibrary()
    var pageKey by rememberSaveable { mutableStateOf(LibraryRequests.take() ?: "") }
    // Album pages opened from an artist go back to that artist.
    var returnTo by rememberSaveable { mutableStateOf("") }
    val page = pageOf(pageKey)
    fun open(p: Page) {
        SmartMotion.open()
        returnTo = if (p is Page.OfAlbum && page is Page.OfArtist) pageKey else ""
        pageKey = p.key()
    }
    LaunchedEffect(LibraryRequests.page) {
        LibraryRequests.take()?.let {
            returnTo = ""
            pageKey = it
        }
    }
    val back = pageOf(returnTo).takeIf { page is Page.OfAlbum } ?: Page.Lists
    val motion = MaterialTheme.motionScheme
    PredictiveBackHost(
        current = page,
        backTarget = back,
        enabled = page != Page.Lists,
        onBack = {
            pageKey = back.key()
            returnTo = ""
        },
        modifier = Modifier.fillMaxSize(),
        label = "libraryPage",
        transitionSpec = {
            val deeper = targetState != Page.Lists && (initialState == Page.Lists || targetState is Page.OfAlbum)
            screenSlide(deeper, motion)
        },
    ) { p ->
        val ready = library as? LibraryState.Ready
        when (p) {
            Page.Lists -> LibraryLists(library, ::open)
            is Page.OfAlbum -> ready?.album(p.id)?.let { AlbumPage(
                it, onBack = { pageKey = back.key() }, onArtist = { name -> open(Page.OfArtist(name)) },
                others = if (LocalWide.current) remember(ready, it) { ready.others(it) } else emptyList(),
                onAlbum = { a -> open(Page.OfAlbum(a.id)) },
            ) }
                ?: LibraryLists(library, ::open)
            is Page.OfArtist -> ready?.artist(p.name)?.let { ArtistPage(it, onBack = { pageKey = "" }, onAlbum = { a -> open(Page.OfAlbum(a.id)) }) }
                ?: LibraryLists(library, ::open)
            is Page.OfPlaylist -> {
                val playlist = if (p.id == Favorites.Id) Favorites.asPlaylist() else Playlists.get(p.id)
                if (ready == null || playlist == null) LibraryLists(library, ::open)
                else PlaylistPage(playlist, ready, onBack = { pageKey = "" })
            }
        }
    }
}

@Composable
private fun LibraryLists(library: LibraryState, open: (Page) -> Unit) {
    var section by rememberSaveable { mutableStateOf(Section.Songs) }
    var query by rememberSaveable { mutableStateOf("") }
    val ready = library as? LibraryState.Ready
    val subtitle = ready?.takeIf { it.songs.isNotEmpty() }?.let { countText(it.songs.size, "song") + " · " + countText(it.albums.size, "album") }
    // As many albums to a row as fit.
    val columns = albumColumns()
    // Found once for what's typed, not again each time something else on the page changes.
    val q = query.trim()
    val separators = ArtistNames.separators
    val songs = remember(ready, q, separators) { ready?.songs.orEmpty().filter { it.matches(q) } }
    val albums = remember(ready, q, separators) { ready?.albums.orEmpty().filter { it.matches(q) } }
    val artists = remember(ready, q) { ready?.artists.orEmpty().filter { it.name.contains(q, ignoreCase = true) } }
    TabPage("Library", subtitle) {
        when (library) {
            LibraryState.NeedsPermission -> item { PermissionCard() }
            LibraryState.Loading -> item { Loading() }
            is LibraryState.Ready -> if (library.songs.isEmpty()) {
                item {
                    MessageCard(
                        icon = R.drawable.ms_music_note,
                        shape = MaterialShapes.Flower,
                        title = "No music yet",
                        body =
                        if (Device.isPc) "Songs in your Music folder show up here. Copy some there (or add another folder in Settings → Player) and they'll appear by themselves."
                        else "Songs saved on your phone show up here. Copy some music onto it (a Music folder works) and they'll appear by themselves.",
                    )
                }
            } else {
                item { SectionButtons(section) { section = it } }
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
                        placeholder = { Text("Search ${section.label.lowercase()}") },
                        leadingIcon = { Icon(painterResource(R.drawable.ms_search), null) },
                        trailingIcon = if (query.isNotEmpty()) {
                            { IconButton(onClick = { query = "" }) { Icon(painterResource(R.drawable.ms_close), "Clear search") } }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                    )
                }
                when (section) {
                    Section.Songs -> songList(songs, q)
                    Section.Albums -> albumGrid(albums, q, columns, open)
                    Section.Artists -> artistList(artists, q, if (columns > 2) 2 else 1, open)
                    Section.Playlists -> {
                        val all = Playlists.all.orEmpty()
                        val found = all.filter { it.name.contains(q, ignoreCase = true) }
                        val favorites = Favorites.songs.isNotEmpty() && "Favorites".contains(q, ignoreCase = true)
                        if (favorites) favoritesRow { open(Page.OfPlaylist(Favorites.Id)) }
                        if (found.isEmpty() && all.isNotEmpty()) { if (!favorites) nothingFound(q) }
                        else playlistList(found, library) { open(Page.OfPlaylist(it.id)) }
                    }
                }
            }
        }
    }
}

private fun Song.matches(q: String) =
    q.isEmpty() || title.contains(q, true) || artist.contains(q, true) || artistText.contains(q, true) || album.contains(q, true)

private fun Album.matches(q: String) = q.isEmpty() || title.contains(q, true) || artist.contains(q, true) || artistText.contains(q, true)

@Composable
private fun Loading() {
    LoadingMusic()
}

/** Songs / Albums / Artists / Playlists as one connected button group. */
@Composable
private fun SectionButtons(selected: Section, onSelect: (Section) -> Unit) {
    // Four with icons don't fit across a phone: there, just the words, each with room for its own length.
    val wide = LocalWide.current
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        Section.entries.forEachIndexed { i, s ->
            ToggleButton(
                checked = s == selected,
                onCheckedChange = { onSelect(s) },
                modifier = Modifier.weight(if (wide) 1f else s.label.length + 4f),
                contentPadding = PaddingValues(horizontal = if (wide) 16.dp else 4.dp),
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    Section.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                if (wide) {
                    Icon(painterResource(s.icon), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(s.label, maxLines = 1)
            }
        }
    }
}

/** In place of the list when a search finds nothing. */
private fun LazyListScope.nothingFound(q: String) = item(key = "nothing") {
    val c = MaterialTheme.colorScheme
    Column(
        expressiveItem().fillMaxWidth().padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(72.dp).clip(MaterialShapes.Ghostish.toShape()).background(c.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ms_search), null, tint = c.onSecondaryContainer, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text("Nothing matches \"$q\"", style = MaterialTheme.typography.titleMediumEmphasized, textAlign = TextAlign.Center)
        Text(
            "Try fewer letters, or another tab",
            style = MaterialTheme.typography.bodyMedium,
            color = c.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private fun LazyListScope.songList(songs: List<Song>, q: String) {
    if (songs.isEmpty()) return nothingFound(q)
    item(key = "songButtons") {
        PlayButtons(
            onPlay = { PlayerController.play(songs) },
            onShuffle = { PlayerController.play(songs, shuffled = true) },
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
    itemsIndexed(songs, key = { _, s -> "song:${s.id}" }) { i, song ->
        SongRow(song, onClick = { PlayerController.play(songs, i) }, modifier = expressiveItem(), index = i, count = songs.size)
    }
}

/** Two on a phone; more in a wide window. */
@Composable
private fun albumColumns(): Int {
    if (!LocalWide.current) return 2
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val sides = LocalPageSides.current
    return ((width - sides.start - sides.end) / 196.dp).roundToInt().coerceAtLeast(2)
}

private fun LazyListScope.albumGrid(albums: List<Album>, q: String, columns: Int, open: (Page) -> Unit) {
    if (albums.isEmpty()) return nothingFound(q)
    items(albums.chunked(columns), key = { row -> "albums:${row.first().id}" }) { row ->
        Row(expressiveItem().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { album -> AlbumTile(album, Modifier.weight(1f)) { open(Page.OfAlbum(album.id)) } }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private fun LazyListScope.artistList(artists: List<Artist>, q: String, columns: Int, open: (Page) -> Unit) {
    if (artists.isEmpty()) return nothingFound(q)
    if (columns == 1) itemsIndexed(artists, key = { _, a -> "artist:${a.name}" }) { i, artist ->
        ArtistRow(artist, i, artists.size, expressiveItem(), open)
    } else {
        // Side by side, each column a group of its own.
        val rows = artists.chunked(columns)
        itemsIndexed(rows, key = { _, r -> "artists:${r.first().name}" }) { i, row ->
            Row(expressiveItem(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(columns) { col ->
                    val artist = row.getOrNull(col)
                    if (artist == null) Spacer(Modifier.weight(1f)) else ArtistRow(artist, i, rows.count { it.size > col }, Modifier.weight(1f), open)
                }
            }
        }
    }
}

@Composable
private fun ArtistRow(artist: Artist, index: Int, count: Int, modifier: Modifier, open: (Page) -> Unit) {
    ListRow(onClick = { open(Page.OfArtist(artist.name)) }, modifier = modifier, index = index, count = count) {
        // The artist's newest cover, in a shape of its own.
        AlbumArt(artist.albums.firstOrNull()?.artUri, Modifier.size(54.dp), shapeFor(artist.name))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(artist.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                countText(artist.albums.size, "album") + " · " + countText(artist.songs.size, "song"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal fun countText(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"

/** An album cover with its title and artist underneath (on a pane of glass in glass mode). */
@Composable
fun AlbumTile(album: Album, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val corner = pressedCorner(press, 20.dp, 32.dp)
    Column(
        modifier
            .pressSquish(press, 0.95f)
            .glassPane(RoundedCornerShape(corner))
            .clip(RoundedCornerShape(corner))
            .smartTap(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(interactionSource = press, indication = LocalIndication.current, onClick = onClick)
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
    ) {
        AlbumArt(album.artUri, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(corner - 4.dp), iconSize = 40.dp)
        Spacer(Modifier.height(8.dp))
        Text(
            album.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            album.artistText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

/** Play and Shuffle, side by side. */
@Composable
fun PlayButtons(onPlay: () -> Unit, onShuffle: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onPlay, modifier = Modifier.weight(1f).height(52.dp)) {
            Icon(painterResource(R.drawable.ms_play_arrow_fill), null)
            Spacer(Modifier.width(8.dp))
            Text("Play")
        }
        FilledTonalButton(onClick = onShuffle, modifier = Modifier.weight(1f).height(52.dp)) {
            Icon(painterResource(R.drawable.ms_shuffle), null)
            Spacer(Modifier.width(8.dp))
            Text("Shuffle")
        }
    }
}

@Composable
internal fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ms_arrow_back), "Back") }
}

/** "A, B, and C" with each name opening its artist's page. */
private fun artistLinks(names: List<String>, onArtist: (String) -> Unit): AnnotatedString = buildAnnotatedString {
    names.forEachIndexed { i, name ->
        if (i > 0) append(if (names.size == 2) " and " else if (i == names.lastIndex) ", and " else ", ")
        withLink(LinkAnnotation.Clickable(name) { onArtist(name) }) { append(name) }
    }
}

/** The artist's other albums, then the newest of everyone else's. */
private fun LibraryState.Ready.others(album: Album): List<Pair<String, List<Album>>> {
    val name = ArtistNames.parse(album.artist).firstOrNull()
    val same = name?.let(::artist)?.albums.orEmpty().filter { it.id != album.id }
    val rest = recentAlbums.filter { a -> a.id != album.id && same.none { it.id == a.id } }.take(10)
    return listOf("More from $name" to same, "More albums" to rest).filter { it.second.isNotEmpty() }
}

@Composable
private fun AlbumPage(
    album: Album,
    onBack: () -> Unit,
    onArtist: (String) -> Unit,
    /** More albums to go to, by what to call them: in a wide window, under the songs. */
    others: List<Pair<String, List<Album>>> = emptyList(),
    onAlbum: (Album) -> Unit = {},
) {
    val details = listOfNotNull(
        album.year.takeIf { it > 0 }?.toString(),
        countText(album.songs.size, "song"),
        formatDuration(album.durationMs),
    ).joinToString(" · ")
    TabPage(
        album.title, details, navigationIcon = { BackButton(onBack) },
        about = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .glassPane(RoundedCornerShape(32.dp))
                    .then(if (glassActive()) Modifier.padding(16.dp) else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AlbumArt(album.artUri, Modifier.fillMaxWidth(if (LocalWide.current) 1f else 0.72f).aspectRatio(1f), RoundedCornerShape(28.dp), iconSize = 64.dp)
                Spacer(Modifier.height(16.dp))
                // The artists, each a link to their page.
                Text(
                    artistLinks(ArtistNames.parse(album.artist), onArtist),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
                PlayButtons(
                    onPlay = { PlayerController.play(album.songs) },
                    onShuffle = { PlayerController.play(album.songs, shuffled = true) },
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                )
            }
        },
    ) {
        itemsIndexed(album.songs, key = { _, s -> s.id }) { i, song ->
            SongRow(
                song,
                onClick = { PlayerController.play(album.songs, i) },
                showArt = false,
                // The album's artist is already at the top; only mention guests.
                subtitle = song.artistText.takeIf { song.artist != album.artist },
                index = i,
                count = album.songs.size,
            )
        }
        items(others, key = { it.first }) { (name, albums) ->
            Column {
                Text(name, style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(albums, key = { it.id }) { a -> AlbumTile(a, Modifier.width(156.dp)) { onAlbum(a) } }
                }
            }
        }
    }
}

@Composable
private fun ArtistPage(artist: Artist, onBack: () -> Unit, onAlbum: (Album) -> Unit) {
    TabPage(
        artist.name,
        countText(artist.albums.size, "album") + " · " + countText(artist.songs.size, "song"),
        navigationIcon = { BackButton(onBack) },
        about = {
            Column {
                // The artist in the same shape they have in the list, nice and big.
                Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    AlbumArt(artist.albums.firstOrNull()?.artUri, Modifier.size(if (LocalWide.current) 300.dp else 176.dp), shapeFor(artist.name), iconSize = 64.dp)
                }
                PlayButtons(
                    onPlay = { PlayerController.play(artist.songs) },
                    onShuffle = { PlayerController.play(artist.songs, shuffled = true) },
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        },
    ) {
        item {
            Text(
                "Albums",
                style = MaterialTheme.typography.titleMediumEmphasized,
                modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 4.dp),
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(horizontal = 0.dp)) {
                items(artist.albums, key = { it.id }) { album ->
                    AlbumTile(album, Modifier.width(156.dp)) { onAlbum(album) }
                }
            }
        }
        item {
            Text(
                "Songs",
                style = MaterialTheme.typography.titleMediumEmphasized,
                modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 4.dp),
            )
        }
        itemsIndexed(artist.songs, key = { _, s -> s.id }) { i, song ->
            SongRow(song, onClick = { PlayerController.play(artist.songs, i) }, subtitle = song.album, index = i, count = artist.songs.size)
        }
    }
}
