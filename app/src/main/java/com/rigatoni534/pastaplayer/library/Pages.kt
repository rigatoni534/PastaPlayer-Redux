@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.library

import com.rigatoni534.pastaplayer.ui.coverHeader
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.layout.Block
import com.rigatoni534.pastaplayer.layout.BlockChoice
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
import com.rigatoni534.pastaplayer.music.SongRow
import com.rigatoni534.pastaplayer.music.artistText
import com.rigatoni534.pastaplayer.music.formatDuration
import com.rigatoni534.pastaplayer.music.key
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.ui.TabPage
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalIconButton
import com.rigatoni534.pastaplayer.ui.glass.glassActive
import com.rigatoni534.pastaplayer.ui.glassPane
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rounded
import com.rigatoni534.pastaplayer.ui.shapeFor

/**
 * A page about one thing (an album, artist or playlist), built from blocks. The blocks before the first
 * of the [lists] are what the page is about: together on top, or down the left side of a wide window.
 * [head] draws a block that's one thing; [body] adds the items of one that's a list.
 */
@Composable
internal fun BlockPage(
    screen: ScreenId,
    specs: List<BlockSpec>,
    default: ScreenLayout,
    lists: Set<String>,
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    head: @Composable (Block) -> Unit,
    body: LazyListScope.(Block) -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    /** Off when there's nothing to be about (an empty playlist). */
    about: Boolean = true,
) {
    val host = LocalLibrary.current
    var editing by rememberSaveable { mutableStateOf(false) }
    val layout = host.settings.layout(screen, specs, default)
    val shown = layout.blocks.filter { it.on }
    val at = shown.indexOfFirst { it.kind in lists }.let { if (it < 0) shown.size else it }
    val top = if (about) shown.take(at) else emptyList()
    val rest = shown.drop(at)
    Box(Modifier.fillMaxSize()) {
        TabPage(
            title, subtitle,
            navigationIcon = { BackButton(onBack) },
            actions = {
                actions()
                EditLayoutButton({ editing = true })
            },
            listState = listState,
            about = if (top.isEmpty()) null else {
                {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .glassPane(rounded(32.dp))
                            .then(if (glassActive()) Modifier.padding(16.dp) else Modifier),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) { for (block in top) head(block) }
                }
            },
        ) {
            for (block in rest) {
                if (block.kind in lists) body(block)
                else item(key = "block:${block.kind}") { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { head(block) } }
            }
        }
        if (editing) LayoutEditor(
            layout, specs,
            onChange = { host.change.setLayout(screen, it) },
            onReset = { host.change.setLayout(screen, null) },
            onDone = { editing = false },
        )
    }
}

/** How wide a page's picture is, of the room there is. */
@Composable
internal fun artWidth(size: BlockSize, phone: Float = 0.72f): Float = when (size) {
    BlockSize.Small -> if (LocalWide.current) 0.6f else 0.45f
    BlockSize.Normal -> if (LocalWide.current) 1f else phone
    BlockSize.Large -> 1f
}

/** A page's own facts, a line each. */
@Composable
internal fun Details(lines: List<Pair<String, String>>) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((name, value) in lines) androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth()) {
            Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
    }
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

private val Where = BlockChoice("where", "Show", listOf("wide" to "On wide screens", "always" to "Always"), "wide")

private val AlbumSpecs = listOf(
    BlockSpec("header", "Cover", R.drawable.ms_album, sizes = BlockSize.entries),
    BlockSpec("artist", "Artist", R.drawable.ms_person),
    BlockSpec("buttons", "Play, Shuffle and favorite", R.drawable.ms_shuffle, sizes = BlockSize.entries),
    BlockSpec("details", "Details", R.drawable.ms_info),
    BlockSpec("songs", "Songs", R.drawable.ms_music_note, canHide = false),
    BlockSpec("more", "More albums", R.drawable.ms_library_music, choices = listOf(Where)),
)

private val AlbumDefault = ScreenLayout(
    listOf(Block("header"), Block("artist"), Block("buttons"), Block("details", on = false), Block("songs"), Block("more")),
)

@Composable
internal fun AlbumPage(album: Album, ready: LibraryState.Ready, onBack: () -> Unit, onArtist: (String) -> Unit, onAlbum: (Album) -> Unit) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val wide = LocalWide.current
    val others = remember(ready, album) { ready.others(album) }
    val favorite = remember(album, Favorites.songs) { album.songs.all { it.key in Favorites } }
    val line = listOfNotNull(
        album.year.takeIf { it > 0 }?.toString(),
        countText(album.songs.size, "song"),
        formatDuration(album.durationMs),
    ).joinToString(" · ")
    BlockPage(
        ScreenId.Album, AlbumSpecs, AlbumDefault, setOf("songs", "more"), album.title, line, onBack,
        head = { block ->
            when (block.kind) {
                "header" -> {
                    val cover: @Composable (Modifier) -> Unit = { AlbumArt(album.artUri, it, rounded(28.dp), iconSize = 64.dp) }
                    cover(Modifier.fillMaxWidth(artWidth(block.size)).aspectRatio(1f).coverHeader("album:${album.id}", cover))
                }
                // The artists, each a link to their page.
                "artist" -> Text(
                    artistLinks(ArtistNames.parse(album.artist), onArtist),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 16.dp, bottom = 4.dp),
                )
                "buttons" -> PlayButtons(
                    onPlay = { PlayerController.play(album.songs) },
                    onShuffle = { PlayerController.play(album.songs, shuffled = true) },
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                    height = buttonHeight(block.size),
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            haptics.tap()
                            Favorites.setAll(context, album.songs.map { it.key }, !favorite)
                        },
                        modifier = Modifier.size(buttonHeight(block.size)),
                    ) {
                        Icon(
                            painterResource(if (favorite) R.drawable.ms_favorite_fill else R.drawable.ms_favorite),
                            if (favorite) "Remove the album from favorites" else "Add the whole album to favorites",
                            Modifier.size(24.dp),
                        )
                    }
                }
                "details" -> Details(
                    listOfNotNull(
                        album.year.takeIf { it > 0 }?.let { "Year" to "$it" },
                        "Songs" to "${album.songs.size}",
                        "Length" to formatDuration(album.durationMs),
                        "Favorites" to "${album.songs.count { it.key in Favorites }}",
                    ),
                )
            }
        },
        body = { block ->
            when (block.kind) {
                "songs" -> itemsIndexed(album.songs, key = { _, s -> s.id }) { i, song ->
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
                "more" -> if (wide || block.option(Where) == "always") items(others, key = { it.first }) { (name, albums) ->
                    Column {
                        Text(name, style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(albums, key = { it.id }) { a -> AlbumTile(a, Modifier.width(156.dp)) { onAlbum(a) } }
                        }
                    }
                }
            }
        },
    )
}

private val ArtistSpecs = listOf(
    BlockSpec("header", "Picture", R.drawable.ms_person, sizes = BlockSize.entries),
    BlockSpec("buttons", "Play and Shuffle", R.drawable.ms_shuffle, sizes = BlockSize.entries),
    BlockSpec("details", "Details", R.drawable.ms_info),
    BlockSpec("albums", "Albums", R.drawable.ms_album),
    BlockSpec("songs", "Songs", R.drawable.ms_music_note, canHide = false),
)

private val ArtistDefault = ScreenLayout(
    listOf(Block("header"), Block("buttons"), Block("details", on = false), Block("albums"), Block("songs")),
)

@Composable
internal fun ArtistPage(artist: Artist, onBack: () -> Unit, onAlbum: (Album) -> Unit) {
    val wide = LocalWide.current
    BlockPage(
        ScreenId.Artist, ArtistSpecs, ArtistDefault, setOf("albums", "songs"), artist.name,
        countText(artist.albums.size, "album") + " · " + countText(artist.songs.size, "song"), onBack,
        head = { block ->
            when (block.kind) {
                // The artist in the same shape they have in the list, nice and big.
                "header" -> {
                    val size = when (block.size) {
                        BlockSize.Small -> if (wide) 200.dp else 112.dp
                        BlockSize.Normal -> if (wide) 300.dp else 176.dp
                        BlockSize.Large -> if (wide) 340.dp else 280.dp
                    }
                    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        val shape = shapeFor(artist.name)
                        val cover: @Composable (Modifier) -> Unit = { AlbumArt(artist.albums.firstOrNull()?.artUri, it, shape, iconSize = 64.dp) }
                        cover(Modifier.size(size).coverHeader("artist:${artist.name}", cover))
                    }
                }
                "buttons" -> PlayButtons(
                    onPlay = { PlayerController.play(artist.songs) },
                    onShuffle = { PlayerController.play(artist.songs, shuffled = true) },
                    modifier = Modifier.padding(vertical = 8.dp),
                    height = buttonHeight(block.size),
                )
                "details" -> Details(
                    listOf(
                        "Albums" to "${artist.albums.size}",
                        "Songs" to "${artist.songs.size}",
                        "Length" to formatDuration(artist.songs.sumOf { it.durationMs }),
                    ),
                )
            }
        },
        body = { block ->
            when (block.kind) {
                "albums" -> {
                    item(key = "albumsTitle") { Heading("Albums") }
                    item(key = "albums") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(artist.albums, key = { it.id }) { album -> AlbumTile(album, Modifier.width(156.dp)) { onAlbum(album) } }
                        }
                    }
                }
                "songs" -> {
                    item(key = "songsTitle") { Heading("Songs") }
                    itemsIndexed(artist.songs, key = { _, s -> s.id }) { i, song ->
                        SongRow(song, onClick = { PlayerController.play(artist.songs, i) }, subtitle = song.album, index = i, count = artist.songs.size)
                    }
                }
            }
        },
    )
}
