@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.library

import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.animation.core.animateFloatAsState
import com.rigatoni534.pastaplayer.ui.bouncy
import com.rigatoni534.pastaplayer.ui.squeezeShare
import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.coverSource
import com.rigatoni534.pastaplayer.ui.rememberCoverSource
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.layout.Block
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.layout.BlockSpec
import com.rigatoni534.pastaplayer.layout.EditLayoutButton
import com.rigatoni534.pastaplayer.layout.LayoutEditor
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.layout.ScreenLayout
import com.rigatoni534.pastaplayer.layout.layout
import com.rigatoni534.pastaplayer.layout.setLayout
import com.rigatoni534.pastaplayer.music.Album
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.Artist
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.ListRow
import com.rigatoni534.pastaplayer.music.LoadingMusic
import com.rigatoni534.pastaplayer.music.MessageCard
import com.rigatoni534.pastaplayer.music.PermissionCard
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.SongRow
import com.rigatoni534.pastaplayer.music.artistText
import com.rigatoni534.pastaplayer.music.key
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.music.rowPadding
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.playlists.FavoritesCard
import com.rigatoni534.pastaplayer.playlists.NewPlaylistButton
import com.rigatoni534.pastaplayer.playlists.PlaylistArt
import com.rigatoni534.pastaplayer.playlists.PlaylistPage
import com.rigatoni534.pastaplayer.playlists.Playlists
import com.rigatoni534.pastaplayer.playlists.favoritesRow
import com.rigatoni534.pastaplayer.playlists.playlistList
import com.rigatoni534.pastaplayer.settings.LibraryView
import com.rigatoni534.pastaplayer.ui.LocalBottomBarSpace
import com.rigatoni534.pastaplayer.ui.LocalPageSides
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.ui.PredictiveBackHost
import com.rigatoni534.pastaplayer.ui.SmartMotion
import com.rigatoni534.pastaplayer.ui.TabPage
import com.rigatoni534.pastaplayer.ui.expressiveItem
import com.rigatoni534.pastaplayer.ui.glass.Button
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glassPane
import com.rigatoni534.pastaplayer.ui.pressSquish
import com.rigatoni534.pastaplayer.ui.pressedCorner
import com.rigatoni534.pastaplayer.ui.rounded
import com.rigatoni534.pastaplayer.ui.screenSlide
import com.rigatoni534.pastaplayer.ui.shapeFor
import com.rigatoni534.pastaplayer.ui.smartTap
import kotlinx.coroutines.delay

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

/** Library: every song, album, artist, playlist and favorite, with search, and a page for each but songs. */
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
    // Ctrl+F from an album page goes back to the lists, where the search bar is.
    LaunchedEffect(LibrarySearch.asked) { if (LibrarySearch.asked != null) pageKey = "" }
    val back = pageOf(returnTo).takeIf { page is Page.OfAlbum } ?: Page.Lists
    val motion = MaterialTheme.motionScheme
    val level = LocalMotion.current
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
        flightKey = { it.key().ifEmpty { null } },
        transitionSpec = {
            val deeper = targetState != Page.Lists && (initialState == Page.Lists || targetState is Page.OfAlbum)
            screenSlide(deeper, motion, level)
        },
    ) { p ->
        val ready = library as? LibraryState.Ready
        val lists: @Composable () -> Unit = {
            LibraryLists(library, onAlbum = { open(Page.OfAlbum(it)) }, onArtist = { open(Page.OfArtist(it)) }, onPlaylist = { open(Page.OfPlaylist(it)) })
        }
        when (p) {
            Page.Lists -> lists()
            is Page.OfAlbum -> {
                val album = ready?.album(p.id)
                if (album == null) lists()
                else AlbumPage(
                    album, ready, onBack = { pageKey = back.key() }, onArtist = { open(Page.OfArtist(it)) },
                    onAlbum = { open(Page.OfAlbum(it.id)) },
                )
            }
            is Page.OfArtist -> {
                val artist = ready?.artist(p.name)
                if (artist == null) lists()
                else ArtistPage(artist, onBack = { pageKey = "" }, onAlbum = { open(Page.OfAlbum(it.id)) })
            }
            is Page.OfPlaylist -> {
                val playlist = if (p.id == Favorites.Id) Favorites.asPlaylist() else Playlists.get(p.id)
                if (ready == null || playlist == null) lists()
                else PlaylistPage(playlist, ready, onBack = { pageKey = "" })
            }
        }
    }
}

internal val LibrarySpecs = listOf(
    BlockSpec("search", "Search bar", R.drawable.ms_search, canHide = false),
    BlockSpec("sections", "Sections", R.drawable.ms_interests, canHide = false),
    BlockSpec("recent", "Recently added", R.drawable.ms_history, sizes = BlockSize.entries),
    BlockSpec("tools", "Sort and view", R.drawable.ms_tune),
    BlockSpec("play", "Play and Shuffle", R.drawable.ms_shuffle, sizes = BlockSize.entries),
    BlockSpec("songs", "Your music", R.drawable.ms_library_music, canHide = false),
)

internal val LibraryDefault = ScreenLayout(
    listOf(Block("search"), Block("sections"), Block("recent", on = false), Block("tools"), Block("play"), Block("songs")),
)

/** How each section was last sorted, and whether albums were made a list. */
private fun viewPrefs(context: Context) = context.getSharedPreferences("library", Context.MODE_PRIVATE)

/** One section's entries, sorted, with what the fast scroller says about each. */
private class Entries<T>(val items: List<T>, val label: (Int) -> String)

private fun <T> entries(items: List<T>, sort: Sort, keys: SortKeys<T>, title: (T) -> String): Entries<T> {
    val sorted = sortItems(items, sort, keys)
    return Entries(sorted) { i -> sorted.getOrNull(i)?.let { scrollLabel(it, sort, title, keys) }.orEmpty() }
}

internal fun songKeys(plays: Map<String, Int>) = SortKeys<Song>(
    artist = { it.artistText },
    added = { it.dateAdded },
    plays = { plays[playKey(it.title, it.artist)] ?: 0 },
    length = { it.durationMs },
)

@Composable
private fun LibraryLists(library: LibraryState, onAlbum: (Long) -> Unit, onArtist: (String) -> Unit, onPlaylist: (String) -> Unit) {
    val context = LocalContext.current
    val host = LocalLibrary.current
    val settings = host.settings
    // The library opens on the section it was left on.
    val prefs = remember { viewPrefs(context) }
    var section by rememberSaveable { mutableStateOf(Section.entries.firstOrNull { it.name == prefs.getString("section", null) } ?: Section.Songs) }
    LaunchedEffect(section) { prefs.edit().putString("section", section.name).apply() }
    var query by rememberSaveable { mutableStateOf("") }
    // The search bar has been gone into: recent searches show until something's typed.
    var searching by rememberSaveable { mutableStateOf(false) }
    var openGroups by remember { mutableStateOf(emptySet<String>()) }
    var options by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val list = rememberLazyListState()
    val recent = rememberRecents()
    val ready = library as? LibraryState.Ready
    val words = remember(query) { searchWords(query) }
    val separators = ArtistNames.separators

    val asked = LibrarySearch.asked
    LaunchedEffect(asked) {
        if (asked == null) return@LaunchedEffect
        if (asked.isNotEmpty()) query = asked
        searching = true
        editing = false
        list.scrollToItem(0)
        // A moment for the bar to be there.
        delay(60)
        runCatching { focus.requestFocus() }
        LibrarySearch.taken()
    }
    BackHandler(enabled = !editing && (searching || query.isNotEmpty())) {
        query = ""
        searching = false
        focusManager.clearFocus()
    }

    // ---- What's shown, sorted ----

    var sortText by remember(section) { mutableStateOf(prefs.getString("sort_${section.name}", null)) }
    val sort = Sort.read(sortText, section.defaultSort)
    fun setSort(new: Sort) {
        sortText = new.write()
        prefs.edit().putString("sort_${section.name}", new.write()).apply()
    }
    // Albums are a grid unless made a list; the others follow the setting.
    var albumList by remember { mutableStateOf(prefs.getBoolean("albumList", false)) }
    val grid = if (section == Section.Albums) !albumList else settings.libraryView == LibraryView.Grid
    fun setGrid(on: Boolean) {
        if (section == Section.Albums) {
            albumList = !on
            prefs.edit().putBoolean("albumList", !on).apply()
        } else host.change { it.copy(libraryView = if (on) LibraryView.Grid else LibraryView.List) }
    }
    val needPlays = sort.by == SortBy.Plays
    val counted = rememberPlays(needPlays)
    val plays = if (needPlays) counted else emptyMap()
    val allPlaylists = Playlists.all.orEmpty()
    val favorites = Favorites.songs

    val songs: Entries<Song>? = if (section != Section.Songs && section != Section.Favorites) null else remember(ready, section, sort, plays, separators, if (section == Section.Favorites) favorites else null) {
        if (section == Section.Songs) entries(ready?.songs.orEmpty(), sort, songKeys(plays)) { it.title }
        else {
            // In title order, as the others are; "when added" means to the favorites.
            val since = favorites.withIndex().mapNotNull { (i, key) -> ready?.song(key)?.let { it.id to -i.toLong() } }.toMap()
            val mine = ready?.songs.orEmpty().filter { it.id in since }
            val keys = songKeys(plays)
            entries(mine, sort, SortKeys(keys.artist, { since[it.id] ?: 0L }, keys.plays, keys.length)) { it.title }
        }
    }
    val albums: Entries<Album>? = if (section != Section.Albums) null else remember(ready, sort, plays, separators) {
        val keys = SortKeys<Album>(
            artist = { it.artistText },
            added = { a -> a.songs.maxOfOrNull { it.dateAdded } ?: 0L },
            plays = { a -> a.songs.sumOf { plays[playKey(it.title, it.artist)] ?: 0 } },
            length = { it.durationMs },
        )
        entries(ready?.albums.orEmpty(), sort, keys) { it.title }
    }
    val artists: Entries<Artist>? = if (section != Section.Artists) null else remember(ready, sort, plays, separators) {
        val keys = SortKeys<Artist>(
            added = { a -> a.songs.maxOfOrNull { it.dateAdded } ?: 0L },
            plays = { a -> a.songs.sumOf { plays[playKey(it.title, it.artist)] ?: 0 } },
            length = { a -> a.songs.sumOf { it.durationMs } },
        )
        entries(ready?.artists.orEmpty(), sort, keys) { it.name }
    }
    val playlists = remember(allPlaylists, sort) {
        if (section != Section.Playlists) allPlaylists
        else sortItems(allPlaylists, sort, SortKeys(added = { it.changed }, length = { it.songs.size.toLong() }))
    }
    val found = rememberFound(ready, words, allPlaylists)

    // ---- How it's laid out ----

    val sides = LocalPageSides.current
    val wide = LocalWide.current
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } - sides.start - sides.end
    val columns = if (grid) gridColumns(settings.libraryColumns, width.value, wide) else if (section == Section.Artists && wide && width > 700.dp) 2 else 1
    val gap = tileGap(settings.libraryDensity)
    val padding = rowPadding(settings.libraryDensity)
    val songRows = remember(songs, columns, grid) { if (grid) songs?.items?.chunked(columns).orEmpty() else emptyList() }
    val albumRows = remember(albums, columns, grid) { if (grid) albums?.items?.chunked(columns).orEmpty() else emptyList() }
    val artistRows = remember(artists, columns) { artists?.items?.chunked(columns).orEmpty() }
    val playlistRows = remember(playlists, columns, grid) { if (grid) playlists.chunked(columns) else emptyList() }

    val layout = settings.layout(ScreenId.Library, LibrarySpecs, LibraryDefault)
    val newest = ready?.recentAlbums?.take(16).orEmpty()
    val canPlay = !songs?.items.isNullOrEmpty()
    // Whether a block puts an item in the list: the fast scroller has to know how many are above the music.
    fun emits(block: Block): Boolean = block.on && when (block.kind) {
        "recent" -> newest.isNotEmpty()
        "play" -> canPlay
        "songs" -> false
        else -> true
    }
    val above = layout.blocks.takeWhile { it.kind != "songs" }.count(::emits)

    val subtitle = ready?.takeIf { it.songs.isNotEmpty() }?.let { countText(it.songs.size, "song") + " · " + countText(it.albums.size, "album") }
    fun used() = Recents.add(context, query)

    Box(Modifier.fillMaxSize()) {
        TabPage("Library", subtitle, actions = { EditLayoutButton({ editing = true }) }, listState = list) {
            when (library) {
                LibraryState.NeedsPermission -> item { PermissionCard() }
                LibraryState.Loading -> item { LoadingMusic() }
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
                    for (block in layout.blocks) {
                        if (!block.on) continue
                        // While searching there's only the bar and what it found.
                        if (words.isNotEmpty() && block.kind != "search") continue
                        when (block.kind) {
                            "search" -> item(key = "search") {
                                Column(expressiveItem().padding(top = 4.dp)) {
                                    SearchBar(
                                        query,
                                        onQuery = {
                                            query = it
                                            openGroups = emptySet()
                                        },
                                        onFocus = { searching = true },
                                        onSearch = ::used,
                                        focus = focus,
                                    )
                                    // Opening the search unfolds what was searched for lately, and closing folds it away.
                                    val unfold = MaterialTheme.motionScheme
                                    androidx.compose.animation.AnimatedVisibility(
                                        searching && query.isBlank() && recent.isNotEmpty(),
                                        enter = expandVertically(unfold.defaultSpatialSpec()) + fadeIn(unfold.defaultEffectsSpec()),
                                        exit = shrinkVertically(unfold.fastSpatialSpec()) + fadeOut(unfold.fastEffectsSpec()),
                                    ) {
                                        RecentChips(
                                            recent,
                                            onPick = {
                                                query = it
                                                focusManager.clearFocus()
                                            },
                                            onClear = { Recents.clear(context) },
                                        )
                                    }
                                }
                            }
                            "sections" -> item(key = "sections") {
                                Box(expressiveItem()) {
                                    SectionPills(section) {
                                        section = it
                                        searching = false
                                        focusManager.clearFocus()
                                    }
                                }
                            }
                            "recent" -> if (newest.isNotEmpty()) item(key = "recent") {
                                val tile = when (block.size) {
                                    BlockSize.Small -> 112.dp
                                    BlockSize.Normal -> 148.dp
                                    BlockSize.Large -> 196.dp
                                }
                                Column(expressiveItem()) {
                                    Heading("Recently added")
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        items(newest, key = { it.id }) { a -> AlbumTile(a, Modifier.width(tile)) { onAlbum(a.id) } }
                                    }
                                }
                            }
                            "tools" -> item(key = "tools") {
                                val count = when (section) {
                                    Section.Songs, Section.Favorites -> countText(songs?.items?.size ?: 0, "song")
                                    Section.Albums -> countText(albums?.items?.size ?: 0, "album")
                                    Section.Artists -> countText(artists?.items?.size ?: 0, "artist")
                                    Section.Playlists -> countText(playlists.size, "playlist")
                                }
                                Box(expressiveItem()) { SortBar(count, section, sort, ::setSort, grid, ::setGrid) { options = true } }
                            }
                            "play" -> if (canPlay) item(key = "play") {
                                val all = songs?.items.orEmpty()
                                PlayButtons(
                                    onPlay = { PlayerController.play(all) },
                                    onShuffle = { PlayerController.play(all, shuffled = true) },
                                    modifier = expressiveItem().padding(vertical = 8.dp),
                                    height = buttonHeight(block.size),
                                )
                            }
                            "songs" -> when (section) {
                                Section.Songs, Section.Favorites -> {
                                    val all = songs?.items.orEmpty()
                                    if (all.isEmpty()) item(key = "noSongs") {
                                        EmptyNote("No favorites yet", "Tap a heart, or pick \"Add to favorites\" in a song's menu.", R.drawable.ms_favorite, expressiveItem())
                                    } else if (grid) tileRows(songRows, columns, gap, "songs", { it.id }) { song, m ->
                                        SongTile(song, m) { PlayerController.play(all, all.indexOf(song)) }
                                    } else items(all.size, key = { "song:${all[it].id}" }, contentType = { "song" }) { i ->
                                        SongRow(all[i], onClick = { PlayerController.play(all, i) }, modifier = expressiveItem(), index = i, count = all.size)
                                    }
                                }
                                Section.Albums -> {
                                    val all = albums?.items.orEmpty()
                                    if (grid) tileRows(albumRows, columns, gap, "albums", { it.id }) { album, m -> AlbumTile(album, m) { onAlbum(album.id) } }
                                    else items(all.size, key = { "album:${all[it].id}" }, contentType = { "album" }) { i ->
                                        val album = all[i]
                                        val cover = rememberCoverSource("album:${album.id}")
                                        ListRow(onClick = { cover.go(); onAlbum(album.id) }, modifier = expressiveItem(), index = i, count = all.size, padding = padding) {
                                            AlbumArt(album.artUri, Modifier.size(54.dp).coverSource(cover), rounded(14.dp))
                                            Spacer(Modifier.width(14.dp))
                                            RowText(album.title, album.artistText + " · " + countText(album.songs.size, "song"), Modifier.weight(1f))
                                        }
                                    }
                                }
                                Section.Artists -> if (grid) tileRows(artistRows, columns, gap, "artists", { it.name }) { artist, m ->
                                    val cover = rememberCoverSource("artist:${artist.name}")
                                    Tile(artist.name, countText(artist.songs.size, "song"), m, { cover.go(); onArtist(artist.name) }) { art, _ ->
                                        AlbumArt(artist.albums.firstOrNull()?.artUri, art.coverSource(cover), shapeFor(artist.name), iconSize = 40.dp)
                                    }
                                } else artistList(artistRows, columns, padding) { onArtist(it.name) }
                                Section.Playlists -> if (grid) {
                                    item(key = "newPlaylist") { NewPlaylistButton() }
                                    if (favorites.isNotEmpty()) item(key = "favorites") { FavoritesCard { section = Section.Favorites } }
                                    tileRows(playlistRows, columns, gap, "playlists", { it.id }) { playlist, m ->
                                        val cover = rememberCoverSource("playlist:${playlist.id}")
                                        Tile(playlist.name, countText(playlist.songs.size, "song"), m, { cover.go(); onPlaylist(playlist.id) }) { art, corner ->
                                            val mine = remember(playlist, library) { playlist.songs.mapNotNull(library::song) }
                                            PlaylistArt(mine, art.coverSource(cover), rounded(corner.coerceAtLeast(0.dp)), iconSize = 40.dp)
                                        }
                                    }
                                } else {
                                    if (favorites.isNotEmpty()) favoritesRow { section = Section.Favorites }
                                    playlistList(playlists, library) { onPlaylist(it.id) }
                                }
                            }
                        }
                    }
                    if (words.isNotEmpty() && found != null) results(
                        found,
                        open = openGroups,
                        onOpen = { openGroups = openGroups + it },
                        padding = padding,
                        used = ::used,
                        onAlbum = { onAlbum(it.id) },
                        onArtist = { onArtist(it.name) },
                        onPlaylist = { onPlaylist(it.id) },
                    )
                }
            }
        }
        // A long list gets a handle to fly through it with. (Not playlists: they're never that many.)
        if (words.isEmpty() && ready != null && section != Section.Playlists) {
            val count = songs?.items?.size ?: albums?.items?.size ?: artists?.items?.size ?: 0
            val label = songs?.label ?: albums?.label ?: artists?.label
            if (label != null) FastScroller(
                list, above, count, columns, label,
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 160.dp, bottom = LocalBottomBarSpace.current + 24.dp, end = (sides.end - 14.dp).coerceAtLeast(0.dp)),
            )
        }
        if (editing) LayoutEditor(
            layout, LibrarySpecs,
            onChange = { host.change.setLayout(ScreenId.Library, it) },
            onReset = { host.change.setLayout(ScreenId.Library, null) },
            onDone = { editing = false },
        )
    }
    if (options) ViewOptions(
        grid, ::setGrid,
        onEditLayout = {
            options = false
            editing = true
        },
        onDismiss = { options = false },
    )
}

private fun LazyListScope.artistList(rows: List<List<Artist>>, columns: Int, padding: Dp, open: (Artist) -> Unit) {
    items(rows.size, key = { "artists:$columns:${rows[it].first().name}" }, contentType = { "artist" }) { i ->
        // Side by side, each column a group of its own.
        Row(expressiveItem(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(columns) { col ->
                val artist = rows[i].getOrNull(col)
                val cover = rememberCoverSource("artist:${artist?.name}")
                if (artist == null) Spacer(Modifier.weight(1f))
                else ListRow(onClick = { cover.go(); open(artist) }, modifier = Modifier.weight(1f), index = i, count = if (rows.last().size > col) rows.size else rows.size - 1, padding = padding) {
                    // The artist's newest cover, in a shape of its own.
                    AlbumArt(artist.albums.firstOrNull()?.artUri, Modifier.size(54.dp).coverSource(cover), shapeFor(artist.name))
                    Spacer(Modifier.width(14.dp))
                    RowText(artist.name, countText(artist.albums.size, "album") + " · " + countText(artist.songs.size, "song"), Modifier.weight(1f))
                }
            }
        }
    }
}

internal fun countText(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"

/** An album cover with its title and artist underneath (on a pane of glass in glass mode). */
@Composable
fun AlbumTile(album: Album, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val corner = pressedCorner(press, 20.dp, 32.dp)
    val cover = rememberCoverSource("album:${album.id}")
    Column(
        modifier
            .pressSquish(press, 0.95f)
            .glassPane(rounded(corner))
            .clip(rounded(corner))
            .smartTap(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(interactionSource = press, indication = LocalIndication.current) {
                cover.go()
                onClick()
            }
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
    ) {
        AlbumArt(album.artUri, Modifier.fillMaxWidth().aspectRatio(1f).coverSource(cover), rounded(corner - 4.dp), iconSize = 40.dp)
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

internal fun buttonHeight(size: BlockSize): Dp = when (size) {
    BlockSize.Small -> 40.dp
    BlockSize.Normal -> 52.dp
    BlockSize.Large -> 64.dp
}

/** Play and Shuffle, side by side. */
@Composable
fun PlayButtons(
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
    end: @Composable RowScope.() -> Unit = {},
) {
    // Under a mouse, one grows and the other gives way, like the player's buttons.
    val play = remember { MutableInteractionSource() }
    val shuffle = remember { MutableInteractionSource() }
    val overPlay by play.collectIsHoveredAsState()
    val overShuffle by shuffle.collectIsHoveredAsState()
    val held = if (overPlay) 0 else if (overShuffle) 1 else -1
    val motion = LocalMotion.current
    val playShare by animateFloatAsState(squeezeShare(0, held, motion), bouncy(0.58f, 480f), label = "playShare")
    val shuffleShare by animateFloatAsState(squeezeShare(1, held, motion), bouncy(0.58f, 480f), label = "shuffleShare")
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = onPlay, modifier = Modifier.weight(playShare.coerceAtLeast(0.1f)).hoverable(play).height(height)) {
            Icon(painterResource(R.drawable.ms_play_arrow_fill), null)
            Spacer(Modifier.width(8.dp))
            Text("Play")
        }
        FilledTonalButton(onClick = onShuffle, modifier = Modifier.weight(shuffleShare.coerceAtLeast(0.1f)).hoverable(shuffle).height(height)) {
            Icon(painterResource(R.drawable.ms_shuffle), null)
            Spacer(Modifier.width(8.dp))
            Text("Shuffle")
        }
        end()
    }
}

@Composable
internal fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ms_arrow_back), "Back") }
}
