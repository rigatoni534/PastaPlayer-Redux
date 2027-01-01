@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.home

import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.layout.Block
import com.rigatoni534.pastaplayer.layout.BlockHeading
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.Artist
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.SongRow
import com.rigatoni534.pastaplayer.music.artistText
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playback.SleepTimer
import com.rigatoni534.pastaplayer.stats.BarChart
import com.rigatoni534.pastaplayer.stats.ListeningStats
import com.rigatoni534.pastaplayer.stats.RankRow
import com.rigatoni534.pastaplayer.stats.StatsRange
import com.rigatoni534.pastaplayer.stats.firstDay
import com.rigatoni534.pastaplayer.stats.listeningTime
import com.rigatoni534.pastaplayer.stats.rememberListeningSummary
import com.rigatoni534.pastaplayer.sync.ElsewhereCards
import com.rigatoni534.pastaplayer.sync.Sync
import com.rigatoni534.pastaplayer.ui.glass.FilterChip
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.glass.glassBackground
import com.rigatoni534.pastaplayer.ui.glassPane
import com.rigatoni534.pastaplayer.ui.pressSquish
import com.rigatoni534.pastaplayer.ui.pressedCorner
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rounded
import com.rigatoni534.pastaplayer.ui.shapeFor
import com.rigatoni534.pastaplayer.ui.smartTap
import com.rigatoni534.pastaplayer.ui.theme.accentCard
import com.rigatoni534.pastaplayer.ui.theme.onAccentCard
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** How tall cards that can sit side by side are, so a pair lines up. */
private val Block.cardHeight: Dp get() = if (size == BlockSize.Large) 212.dp else 168.dp

/** How many to show at each size. */
private fun Block.count(small: Int, normal: Int, large: Int) = when (size) {
    BlockSize.Small -> small
    BlockSize.Normal -> normal
    BlockSize.Large -> large
}

/** One of Home's blocks (the suggestions have a file of their own). */
@Composable
internal fun HomeBlock(block: Block, data: HomeData, actions: HomeActions, modifier: Modifier) {
    val library = data.library as? LibraryState.Ready ?: return
    val context = LocalContext.current
    val shuffleAll = { PlayerController.play(library.songs, shuffled = true) }
    val c = MaterialTheme.colorScheme
    when (block.kind) {
        "devices" -> if (Sync.running) ElsewhereCards(modifier)
        "greeting" -> Today(block, modifier)
        "hero" -> HeroBlock(block, data.recent, shuffleAll, modifier)
        "shuffle" -> ShuffleCard(
            block, "Shuffle all", "${library.songs.size} songs", R.drawable.ms_shuffle, MaterialShapes.Cookie9Sided.toShape(),
            c.accentCard, c.onAccentCard, modifier, shuffleAll,
        )
        "favShuffle" -> ShuffleCard(
            block, "Shuffle favorites",
            when (data.favorites.size) { 0 -> "Heart a song first"; 1 -> "1 song"; else -> "${data.favorites.size} songs" },
            R.drawable.ms_favorite_fill, MaterialShapes.Heart.toShape(), c.primaryContainer, c.onPrimaryContainer, modifier,
        ) {
            if (data.favorites.isEmpty()) Toast.makeText(context, "Favorite some songs and they shuffle from here", Toast.LENGTH_SHORT).show()
            else PlayerController.play(data.favorites, shuffled = true)
        }
        "stats" -> Listening(block, modifier, actions.openStats)
        "mostPlayed" -> MostPlayed(block, data, modifier)
        "recentPlayed" -> if (data.recent.isNotEmpty()) RecentlyPlayed(block, data.recent, modifier)
        "recentAdded" -> RecentlyAdded(block, library, actions, modifier)
        "picks" -> if (data.picks.size >= 3) Column(modifier) {
            val picks = data.picks.take(block.count(3, 5, 8))
            BlockHeading("Quick picks", "Shuffle these", R.drawable.ms_shuffle) { PlayerController.play(picks, shuffled = true) }
            Songs(picks)
        }
        "favorites" -> Column(modifier) {
            BlockHeading("Favorites")
            val songs = data.favorites
            when {
                songs.isEmpty() -> Text("Heart a song and it shows up here.", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp))
                block.option(HomeLayout.FavoritesLook) == "list" -> Songs(songs.take(block.count(3, 5, 8)))
                else -> SongCovers(songs.take(block.count(8, 12, 20)), block)
            }
        }
        "playlists" -> if (data.playlists.isNotEmpty()) PlaylistsBlock(block, data.playlists, modifier)
        "artists" -> if (library.artists.size > 1) Column(modifier) {
            BlockHeading("Your artists")
            ArtistRow(library.artists, block.count(64, 84, 116).dp, actions.openArtist)
        }
        "rediscover" -> if (data.rediscover.isNotEmpty()) Column(modifier) {
            BlockHeading("Rediscover")
            val width = block.count(116, 148, 208).dp
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(data.rediscover, key = { it.id }) { album -> Tile(album.artUri, album.title, album.artistText, Modifier.width(width)) { actions.openAlbum(album) } }
            }
        }
        "sleep" -> Sleep(block, modifier)
    }
}

/** Today's greeting in big type, with the date. */
@Composable
private fun Today(block: Block, modifier: Modifier) {
    val date = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d")) }
    val c = MaterialTheme.colorScheme
    if (block.isHalf) Surface(modifier = modifier.fillMaxWidth().height(block.cardHeight), shape = rounded(32.dp), color = c.tertiaryContainer, contentColor = c.onTertiaryContainer) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.Bottom) {
            Text(greeting(), style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 3)
            Text(date, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
        }
    } else Column(modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
        Text(greeting(), style = MaterialTheme.typography.displaySmallEmphasized)
        Text(date, style = MaterialTheme.typography.titleMedium, color = c.primary)
    }
}

/** A big card that shuffles something: its icon in a shape that turns as you press. Tall when it has half a row. */
@Composable
private fun ShuffleCard(
    block: Block,
    title: String,
    subtitle: String,
    @DrawableRes icon: Int,
    shape: Shape,
    color: Color,
    content: Color,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val turn by animateFloatAsState(if (pressed) 40f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "shuffleTurn")
    val large = block.size == BlockSize.Large

    @Composable
    fun Badge() = Box(
        Modifier.size(if (large) 72.dp else 56.dp).graphicsLayer { rotationZ = turn }.clip(shape).glassBackground(c.primary, shape),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), null, Modifier.size(if (large) 34.dp else 26.dp), tint = c.onPrimary) }

    Surface(
        onClick = { haptics.tap(); onClick() },
        modifier = modifier.fillMaxWidth().pressSquish(press, 0.97f),
        shape = rounded(pressedCorner(press, 32.dp, 48.dp)),
        interactionSource = press,
        color = color,
        contentColor = content,
    ) {
        if (block.isHalf) Column(Modifier.height(block.cardHeight).padding(18.dp)) {
            Badge()
            Spacer(Modifier.weight(1f))
            Text(title, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else Row(Modifier.padding(if (large) 32.dp else 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = if (large) MaterialTheme.typography.headlineMediumEmphasized else MaterialTheme.typography.headlineSmallEmphasized)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium)
            }
            Badge()
        }
    }
}

/** How long you've listened. Large adds the week as bars and the top song. Opens the statistics. */
@Composable
private fun Listening(block: Block, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val stats = rememberListeningSummary()
    val total = stats?.allMs?.takeIf { it > 0 }?.let(::listeningTime) ?: "0 min"
    val press = remember { MutableInteractionSource() }
    Surface(
        onClick = { haptics.tap(); onClick() },
        modifier = modifier.fillMaxWidth().pressSquish(press, 0.97f),
        shape = rounded(pressedCorner(press, 32.dp, 48.dp)),
        interactionSource = press,
        color = c.surfaceContainerHigh,
    ) {
        if (block.isHalf) Column(Modifier.height(block.cardHeight).padding(18.dp)) {
            Icon(painterResource(R.drawable.ms_bar_chart), "Statistics", Modifier.size(28.dp), tint = c.primary)
            Spacer(Modifier.weight(1f))
            Text(total, style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 2)
            Text(
                if (block.size == BlockSize.Small || stats == null) "listened" else "${if (stats.weekMs < 1_000) "0 min" else listeningTime(stats.weekMs)} this week",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2,
            )
        } else Column(Modifier.padding(22.dp)) {
            Text("You've listened for", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
            Text(total, style = MaterialTheme.typography.displaySmallEmphasized)
            if (block.size != BlockSize.Small && stats != null && stats.allMs > 0) {
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Figure("Today", listeningTime(stats.todayMs))
                    Figure("This week", listeningTime(stats.weekMs))
                    Figure("Plays", "${stats.plays}")
                }
            }
            if (block.size == BlockSize.Large) {
                val version = ListeningStats.version
                val week by produceState<List<Long>?>(null, version) { value = runCatching { ListeningStats.range(context, StatsRange.Week, firstDay()).bars }.getOrNull() }
                Spacer(Modifier.height(16.dp))
                BarChart(StatsRange.Week, week ?: List(7) { 0L }, null, height = 96.dp) { onClick() }
                stats?.top?.let {
                    Text("Top song: ${it.title}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
                }
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: String) = Column {
    Text(value, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The song played most: as its cover when there's little room, else the top few in order. */
@Composable
private fun MostPlayed(block: Block, data: HomeData, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val first = data.most.firstOrNull()
    val small = block.isHalf || block.size == BlockSize.Small
    if (first == null) Surface(modifier = modifier.fillMaxWidth().then(if (block.isHalf) Modifier.height(block.cardHeight) else Modifier), shape = rounded(32.dp), color = c.surfaceContainer) {
        Column(Modifier.padding(18.dp)) {
            Icon(painterResource(R.drawable.ms_new_releases), null, Modifier.size(28.dp), tint = c.primary)
            Spacer(if (block.isHalf) Modifier.weight(1f) else Modifier.height(12.dp))
            Text("Most played", style = MaterialTheme.typography.titleMediumEmphasized)
            Text("Play something and it shows up here.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
    } else if (small) {
        val (stat, song) = first
        Surface(
            onClick = { haptics.tap(); PlayerController.play(data.most.map { it.second }, 0) },
            modifier = modifier.fillMaxWidth().height(block.cardHeight),
            shape = rounded(32.dp),
            color = c.surfaceContainer,
        ) {
            Box {
                AlbumArt(song.artUri, Modifier.fillMaxSize(), rounded(32.dp), iconSize = 48.dp)
                Box(Modifier.fillMaxSize().clip(rounded(32.dp)).background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
                Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                    Text("Most played", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                    Text(song.title, style = MaterialTheme.typography.titleMediumEmphasized, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (stat.plays == 1) "1 play" else "${stat.plays} plays", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                }
            }
        }
    } else Column(modifier) {
        BlockHeading("Most played")
        Surface(shape = rounded(28.dp), color = c.surfaceContainer) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                data.most.take(if (block.size == BlockSize.Large) 10 else 5).forEachIndexed { i, (stat, song) ->
                    RankRow(i, stat, if (stat.plays == 1) "1 play" else "${stat.plays} plays", song)
                }
            }
        }
    }
}

@Composable
private fun Songs(songs: List<Song>) = Column {
    songs.forEachIndexed { i, song -> SongRow(song, onClick = { PlayerController.play(songs, i) }, index = i, count = songs.size) }
}

@Composable
private fun SongCovers(songs: List<Song>, block: Block) {
    val width = block.count(104, 136, 188).dp
    LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(songs, key = { _, s -> s.id }) { i, song -> Tile(song.artUri, song.title, song.artistText, Modifier.width(width)) { PlayerController.play(songs, i) } }
    }
}

/** What was on last: little tiles two by two to jump back in, or a list, or covers. */
@Composable
private fun RecentlyPlayed(block: Block, recent: List<Song>, modifier: Modifier) = Column(modifier) {
    BlockHeading("Jump back in")
    when (block.option(HomeLayout.PlayedLook)) {
        "list" -> Songs(recent.take(block.count(3, 5, 8)))
        "row" -> SongCovers(recent.take(block.count(8, 12, 20)), block)
        else -> {
            val songs = recent.take(block.count(4, 6, 8))
            Pairs(songs.size) { i, cell ->
                val song = songs[i]
                SmallTile(song.artUri, song.title, null, cell) { PlayerController.play(songs, i) }
            }
        }
    }
}

/** [count] things, two to a row. */
@Composable
private fun Pairs(count: Int, cell: @Composable (Int, Modifier) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (row in (0 until count).chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (i in row) cell(i, Modifier.weight(1f))
        if (row.size == 1) Spacer(Modifier.weight(1f))
    }
}

/** A cover on the left of a short card. */
@Composable
private fun SmallTile(art: Uri?, title: String, subtitle: String?, modifier: Modifier, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    val press = remember { MutableInteractionSource() }
    Surface(
        onClick = { haptics.tap(); onClick() },
        modifier = modifier.pressSquish(press, 0.95f),
        shape = rounded(pressedCorner(press, 16.dp, 28.dp)),
        interactionSource = press,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(Modifier.height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(art, Modifier.size(64.dp), rounded(16.dp))
            Column(Modifier.padding(horizontal = 10.dp)) {
                Text(title, style = MaterialTheme.typography.labelLarge, maxLines = if (subtitle == null) 2 else 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** A cover with two lines under it (on a pane of glass in glass mode). */
@Composable
private fun Tile(art: Uri?, title: String, subtitle: String, modifier: Modifier, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    val press = remember { MutableInteractionSource() }
    val corner = pressedCorner(press, 24.dp, 36.dp)
    Column(
        modifier
            .pressSquish(press, 0.95f)
            .glassPane(rounded(corner))
            .clip(rounded(corner))
            .smartTap(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(interactionSource = press, indication = LocalIndication.current) { haptics.tap(); onClick() }
            .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 10.dp),
    ) {
        AlbumArt(art, Modifier.fillMaxWidth().aspectRatio(1f), rounded(corner - 4.dp), iconSize = 36.dp)
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun RecentlyAdded(block: Block, library: LibraryState.Ready, actions: HomeActions, modifier: Modifier) = Column(modifier) {
    BlockHeading("Recently added")
    if (block.option(HomeLayout.AddedLook) == "grid") {
        val columns = block.count(3, 2, 2)
        val albums = library.recentAlbums.take(block.count(6, 4, 6))
        for (row in albums.chunked(columns)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (album in row) Tile(album.artUri, album.title, album.artistText, Modifier.weight(1f)) { actions.openAlbum(album) }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    } else {
        val width = block.count(116, 152, 220).dp
        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(library.recentAlbums.take(12), key = { it.id }) { album -> Tile(album.artUri, album.title, album.artistText, Modifier.width(width)) { actions.openAlbum(album) } }
        }
    }
}

/** The playlists with something to play here; tapping one puts it on. */
@Composable
private fun PlaylistsBlock(block: Block, playlists: List<Pair<String, List<Song>>>, modifier: Modifier) = Column(modifier) {
    BlockHeading("Playlists")
    fun count(songs: List<Song>) = if (songs.size == 1) "1 song" else "${songs.size} songs"
    if (block.option(HomeLayout.PlaylistLook) == "row") LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items(playlists) { (name, songs) -> Tile(songs.first().artUri, name, count(songs), Modifier.width(136.dp)) { PlayerController.play(songs) } }
    } else {
        val shown = playlists.take(6)
        Pairs(shown.size) { i, cell ->
            val (name, songs) = shown[i]
            SmallTile(songs.first().artUri, name, count(songs), cell) { PlayerController.play(songs) }
        }
    }
}

/** Artists in their own shapes, side by side. */
@Composable
private fun ArtistRow(artists: List<Artist>, size: Dp, onOpen: (Artist) -> Unit) {
    val haptics = rememberHaptics()
    LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items(artists, key = { it.name }) { artist ->
            val press = remember { MutableInteractionSource() }
            Column(
                Modifier
                    .width(size + 20.dp)
                    .pressSquish(press, 0.92f)
                    .clip(rounded(20.dp))
                    .smartTap(MaterialTheme.colorScheme.secondaryContainer)
                    .clickable(interactionSource = press, indication = LocalIndication.current) { haptics.tap(); onOpen(artist) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AlbumArt(artist.albums.firstOrNull()?.artUri, Modifier.size(size), shapeFor(artist.name), iconSize = size * 0.4f)
                Spacer(Modifier.height(8.dp))
                Text(
                    artist.name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
        }
    }
}

/** The sleep timer, a tap away. */
@Composable
private fun Sleep(block: Block, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val end = SleepTimer.endsAt
    val left by produceState(0L, end) {
        while (end != null) {
            value = ((end - android.os.SystemClock.elapsedRealtime() + 59_999) / 60_000).coerceAtLeast(0)
            kotlinx.coroutines.delay(5_000)
        }
    }
    Surface(modifier = modifier.fillMaxWidth().then(if (block.isHalf) Modifier.heightIn(min = block.cardHeight) else Modifier), shape = rounded(32.dp), color = c.surfaceContainer) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ms_bedtime), null, Modifier.size(22.dp), tint = c.primary)
                Text("Sleep timer", style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.padding(start = 10.dp))
            }
            when {
                !SleepTimer.available -> Text("Play something first.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                end != null || SleepTimer.endOfSong -> {
                    Text(if (end != null) "Pausing in $left min" else "Pausing after this song", style = MaterialTheme.typography.bodyMedium)
                    FilterChip(selected = true, onClick = { haptics.tap(); SleepTimer.cancel() }, label = { Text("Cancel") })
                }
                else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (minutes in listOf(15, 30, 60)) FilterChip(selected = false, onClick = { haptics.tap(); SleepTimer.start(minutes) }, label = { Text("$minutes min") })
                    FilterChip(selected = false, onClick = { haptics.tap(); SleepTimer.atEndOfSong() }, label = { Text("End of song") })
                }
            }
        }
    }
}
