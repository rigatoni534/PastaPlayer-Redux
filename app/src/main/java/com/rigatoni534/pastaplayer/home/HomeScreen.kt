@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.home

import com.rigatoni534.pastaplayer.ui.springIn
import com.rigatoni534.pastaplayer.ui.rememberEntrance
import com.rigatoni534.pastaplayer.ui.Entrance
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.integrations.CoolIntegrations
import com.rigatoni534.pastaplayer.integrations.PastaboardAllowCard
import com.rigatoni534.pastaplayer.integrations.PastaboardCard
import com.rigatoni534.pastaplayer.layout.Block
import com.rigatoni534.pastaplayer.layout.EditLayoutButton
import com.rigatoni534.pastaplayer.layout.HalfRow
import com.rigatoni534.pastaplayer.layout.ScreenEditor
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.layout.ScreenLayout
import com.rigatoni534.pastaplayer.layout.blocks
import com.rigatoni534.pastaplayer.layout.layout
import com.rigatoni534.pastaplayer.music.Album
import com.rigatoni534.pastaplayer.music.Artist
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.LoadingMusic
import com.rigatoni534.pastaplayer.music.MessageCard
import com.rigatoni534.pastaplayer.music.PermissionCard
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.playlists.Playlists
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.stats.HearLess
import com.rigatoni534.pastaplayer.stats.ListeningStats
import com.rigatoni534.pastaplayer.stats.SongStat
import com.rigatoni534.pastaplayer.sync.ElsewhereCards
import com.rigatoni534.pastaplayer.sync.Sync
import com.rigatoni534.pastaplayer.ui.LocalGlassBase
import com.rigatoni534.pastaplayer.ui.LocalLiquidGlass
import com.rigatoni534.pastaplayer.ui.LocalSongBackdrop
import com.rigatoni534.pastaplayer.ui.LocalTabsCovered
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.ui.Look
import com.rigatoni534.pastaplayer.ui.TabPage
import com.rigatoni534.pastaplayer.ui.pageBackdrop
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rememberPageBackdrop
import com.rigatoni534.pastaplayer.ui.songBackdrop
import com.rigatoni534.pastaplayer.ui.songBackdropLook
import java.util.Calendar

/** Home: built from blocks the user can move, resize and turn off (see [HomeLayout]). */
@Composable
fun HomeScreen(
    settings: AppSettings,
    onChange: SettingsChange,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (Artist) -> Unit = {},
    onOpenStats: () -> Unit = {},
    pastaboard: Boolean = false,
) {
    val data = rememberHomeData(settings)
    val actions = remember(onOpenAlbum, onOpenArtist, onOpenStats) { HomeActions(onOpenAlbum, onOpenArtist, onOpenStats) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val layout = settings.layout(ScreenId.Home, HomeLayout.specs, HomeLayout.default)
    val entrance = rememberEntrance()
    // Like Pastaboard: Expressive shapes drift behind Home. In glass mode they get their own layer,
    // so the cards on top bend and blur them.
    val outerGlass = LocalLiquidGlass.current
    val sharedLiveBg = com.rigatoni534.pastaplayer.ui.LocalLiveBackground.current
    val shapes = remember { Look() }
    val base = LocalGlassBase.current
    val songLook = songBackdropLook()
    val homeLayer = if (sharedLiveBg) null else outerGlass?.let {
        rememberPageBackdrop {
            drawRect(base)
            songLook?.invoke(this)
            shapes.draw(this)
        }
    }
    val song = LocalSongBackdrop.current?.showing == true
    val running = !LocalTabsCovered.current
    Box(Modifier.fillMaxSize()) {
        if (sharedLiveBg) {
            // The app-wide live background is already drifting behind every page.
        } else if (homeLayer != null) {
            Box(Modifier.fillMaxSize().pageBackdrop(homeLayer).background(base).songBackdrop()) {
                // Under glass the shapes are the point: full colour, all the way down the page
                // (quieter over a song's cover, so it still shows).
                BouncingShapes(Modifier.fillMaxSize(), config = ExpressiveConfig.Home.copy(opacity = if (song) 0.7f else 1.6f), running = running, look = shapes)
            }
        } else {
            BouncingShapes(Modifier.fillMaxSize(), fadeFrom = 0.18f, config = ExpressiveConfig.Home.copy(opacity = if (song) 0.6f else 1f), running = running)
        }
        CompositionLocalProvider(LocalLiquidGlass provides (homeLayer ?: outerGlass)) {
            HomeList(data, actions, settings, layout, entrance, pastaboard, onEdit = { editing = true })
        }
        if (editing) ScreenEditor(ScreenId.Home, layout, HomeLayout.specs, onChange, { editing = false }, "Your Home", HomeLayout::sketch)
    }
}

internal class HomeActions(val openAlbum: (Album) -> Unit, val openArtist: (Artist) -> Unit, val openStats: () -> Unit)

/** What the blocks show, found once for all of them. */
internal class HomeData(
    val library: LibraryState,
    val recent: List<Song>,
    val most: List<Pair<SongStat, Song>>,
    val favorites: List<Song>,
    val picks: List<Song>,
    val rediscover: List<Album>,
    val playlists: List<Pair<String, List<Song>>>,
)

@Composable
private fun rememberHomeData(settings: AppSettings): HomeData {
    val context = LocalContext.current
    val library = rememberLibrary()
    val ready = library as? LibraryState.Ready
    LaunchedEffect(Unit) { HearLess.load(context) }
    val version = ListeningStats.version
    val recent by produceState(emptyList<Song>(), ready, version) {
        value = if (ready == null) emptyList() else runCatching { ListeningStats.recentlyPlayed(context).mapNotNull { ready.song(it.songKey) } }.getOrDefault(emptyList())
    }
    val most by produceState(emptyList<Pair<SongStat, Song>>(), ready, version) {
        value = if (ready == null) emptyList() else runCatching {
            ListeningStats.mostPlayed(context).mapNotNull { stat -> ready.song(stat.songKey)?.let { stat to it } }
        }.getOrDefault(emptyList())
    }
    // A handful of songs, picked again each time the library changes or the app restarts.
    val picks = remember(ready) { ready?.songs.orEmpty().shuffled().take(8) }
    val rediscover = remember(ready) {
        if (ready == null || ready.albums.size <= 12) emptyList() else {
            val newest = ready.recentAlbums.take(12).mapTo(HashSet()) { it.id }
            ready.albums.filter { it.id !in newest }.shuffled().take(10)
        }
    }
    val favorites = remember(ready, Favorites.songs) { if (ready == null) emptyList() else Favorites.songs.mapNotNull { ready.song(it) }.distinct() }
    val playlists = remember(ready, Playlists.all) {
        if (ready == null) emptyList()
        else Playlists.all.orEmpty().map { p -> p.name to p.songs.mapNotNull { ready.song(it) } }.filter { it.second.isNotEmpty() }
    }
    return HomeData(library, recent, most, favorites, picks, rediscover, playlists)
}

private val SongStat.songKey get() = SongKey(title, artist, "", 0)

@Composable
private fun HomeList(
    data: HomeData,
    actions: HomeActions,
    settings: AppSettings,
    layout: ScreenLayout,
    entrance: Entrance,
    pastaboard: Boolean,
    onEdit: () -> Unit,
) {
    // Better Together: Pastaboard is waiting for the user to allow PastaPlayer.
    val allow = CoolIntegrations.needsAllowing?.takeIf { pastaboard && !PastaboardCard.dismissed }
    val wide = LocalWide.current
    val haptics = rememberHaptics()
    val library = data.library
    val suggestions = rememberSuggestions(settings, library)
    // The song just set to be heard less, while that can still be taken back.
    var lessened by remember { mutableStateOf<Song?>(null) }
    val content: @Composable (Block, Modifier) -> Unit = { block, modifier ->
        if (block.kind == "suggestions") SuggestionsBlock(settings, suggestions, lessened, { lessened = it }, modifier)
        else HomeBlock(block, data, actions, modifier)
    }
    TabPage(
        stagger = false,
        "PastaPlayer", greeting(), transparent = true,
        actions = { if (!Device.isTv) EditLayoutButton({ haptics.tap(); onEdit() }) },
    ) {
        // These stay on top, however Home is set out.
        if (allow != null) item(key = "pastaboard") { PastaboardAllowCard(allow, Modifier.animateItem().padding(bottom = 8.dp)) }
        if (library !is LibraryState.Ready || library.songs.isEmpty()) {
            if (Sync.running) item(key = "elsewhere") { ElsewhereCards(Modifier.padding(bottom = 8.dp)) }
            item(key = "message") {
                when (library) {
                    LibraryState.NeedsPermission -> PermissionCard()
                    LibraryState.Loading -> LoadingMusic()
                    is LibraryState.Ready -> MessageCard(
                        icon = R.drawable.ms_music_note,
                        shape = MaterialShapes.Flower,
                        title = "No music yet",
                        body =
                        if (Device.isPc) "Copy some music into your Music folder and it'll show up here, ready to play."
                        else "Copy some music onto your phone and it'll show up here, ready to play.",
                    )
                }
            }
        } else if (wide) {
            item(key = "wide") { WideBlocks(layout, entrance, content) }
        } else {
            blocks(layout, half = { content(it, Modifier.padding(bottom = 12.dp)) }) { block ->
                item(key = block.kind) { content(block, Modifier.padding(bottom = 12.dp).springIn(entrance, layout.blocks.indexOf(block))) }
            }
        }
    }
}

/** The same blocks in two columns: whatever leads the page across both, then each next one in the shorter column. */
@Composable
private fun WideBlocks(layout: ScreenLayout, entrance: Entrance, content: @Composable (Block, Modifier) -> Unit) {
    val rows = layout.rows()
    val lead = rows.takeWhile { it.size == 1 && it[0].kind in listOf("devices", "greeting", "hero") }
    val left = ArrayList<List<Block>>()
    val right = ArrayList<List<Block>>()
    var leftHeight = 0
    var rightHeight = 0
    for (row in rows.drop(lead.size)) {
        val height = row.maxOf(HomeLayout::height)
        if (leftHeight <= rightHeight) {
            left += row
            leftHeight += height
        } else {
            right += row
            rightHeight += height
        }
    }
    @Composable
    fun Rows(part: List<List<Block>>) {
        for (row in part) androidx.compose.runtime.key(row[0].kind) {
            val index = layout.blocks.indexOf(row[0])
            if (row.size == 1) content(row[0], Modifier.padding(bottom = 16.dp).springIn(entrance, index))
            else HalfRow(row, Modifier.springIn(entrance, index), gap = 16.dp) { content(it, Modifier.padding(bottom = 16.dp)) }
        }
    }
    Column {
        Rows(lead)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f)) { Rows(left) }
            Column(Modifier.weight(1f)) { Rows(right) }
        }
    }
}

internal fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}
