@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.home

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import com.rigatoni534.pastaplayer.ui.Look
import com.rigatoni534.pastaplayer.ui.pageBackdrop
import com.rigatoni534.pastaplayer.ui.rememberPageBackdrop
import com.rigatoni534.pastaplayer.ui.songBackdropLook
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.stats.listeningTime
import com.rigatoni534.pastaplayer.stats.rememberListeningSummary
import com.rigatoni534.pastaplayer.ui.glass.glassBackground
import com.rigatoni534.pastaplayer.integrations.CoolIntegrations
import com.rigatoni534.pastaplayer.integrations.PastaboardAllowCard
import com.rigatoni534.pastaplayer.integrations.PastaboardCard
import com.rigatoni534.pastaplayer.ui.songBackdrop
import com.rigatoni534.pastaplayer.ui.LocalTabsCovered
import com.rigatoni534.pastaplayer.ui.LocalSongBackdrop
import com.rigatoni534.pastaplayer.ui.LocalLiquidGlass
import com.rigatoni534.pastaplayer.ui.LocalGlassBase
import com.rigatoni534.pastaplayer.settings.springIn
import com.rigatoni534.pastaplayer.settings.rememberEntrance
import com.rigatoni534.pastaplayer.settings.SectionHeader
import com.rigatoni534.pastaplayer.settings.Entrance
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.annotation.DrawableRes
import com.rigatoni534.pastaplayer.music.LoadingMusic
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.rigatoni534.pastaplayer.music.Artist
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.SongRow
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.ui.shapeFor
import com.rigatoni534.pastaplayer.ui.smartTap
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import com.rigatoni534.pastaplayer.ui.pressSquish
import com.rigatoni534.pastaplayer.ui.pressedCorner
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.library.AlbumTile
import com.rigatoni534.pastaplayer.music.Album
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.MessageCard
import com.rigatoni534.pastaplayer.music.PermissionCard
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.sync.ElsewhereCards
import com.rigatoni534.pastaplayer.sync.Sync
import com.rigatoni534.pastaplayer.ui.TabPage
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.theme.accentCard
import com.rigatoni534.pastaplayer.ui.theme.onAccentCard
import java.util.Calendar

/** Home: shuffle everything, the newest albums, a few songs to play, your artists, and albums to rediscover. */
@Composable
fun HomeScreen(onOpenAlbum: (Album) -> Unit, onOpenArtist: (Artist) -> Unit = {}, onOpenStats: () -> Unit = {}, pastaboard: Boolean = false) {
    val library = rememberLibrary()
    // A handful of songs, picked again each time the library changes or the app restarts.
    val picks = remember(library) { (library as? LibraryState.Ready)?.songs?.shuffled()?.take(if (Device.isPc) 6 else 5).orEmpty() }
    val rediscover = remember(library) {
        val ready = library as? LibraryState.Ready
        if (ready == null || ready.albums.size <= 12) emptyList() else {
            val recent = ready.recentAlbums.take(12).mapTo(HashSet()) { it.id }
            ready.albums.filter { it.id !in recent }.shuffled().take(10)
        }
    }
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
            HomeList(library, picks, rediscover, entrance, onOpenAlbum, onOpenArtist, onOpenStats, pastaboard)
        }
    }
}

@Composable
private fun HomeList(
    library: LibraryState,
    picks: List<Song>,
    rediscover: List<Album>,
    entrance: Entrance,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onOpenStats: () -> Unit,
    pastaboard: Boolean,
) {
    // Better Together: Pastaboard is waiting for the user to allow PastaPlayer.
    val allow = CoolIntegrations.needsAllowing?.takeIf { pastaboard && !PastaboardCard.dismissed }
    val wide = LocalWide.current
    TabPage("PastaPlayer", greeting(), transparent = true) {
        if (allow != null) item(key = "pastaboard") { PastaboardAllowCard(allow, Modifier.animateItem().padding(bottom = 8.dp)) }
        if (Sync.running) item(key = "elsewhere") { ElsewhereCards(Modifier.padding(bottom = 8.dp)) }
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
                        if (Device.isPc) "Copy some music into your Music folder and it'll show up here, ready to play."
                        else "Copy some music onto your phone and it'll show up here, ready to play.",
                    )
                }
            } else {
                val shuffleAll = { PlayerController.play(library.songs, shuffled = true) }
                if (wide) item(key = "cards") {
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.weight(1f).springIn(entrance, 0)) { ShuffleAllCard(library.songs.size, Modifier.fillMaxHeight(), shuffleAll) }
                        Box(Modifier.weight(1f).springIn(entrance, 1)) { ListeningCard(Modifier.fillMaxHeight(), onOpenStats) }
                    }
                } else {
                    item { Box(Modifier.springIn(entrance, 0)) { ShuffleAllCard(library.songs.size, onClick = shuffleAll) } }
                    item(key = "listening") { Box(Modifier.springIn(entrance, 1).padding(top = 8.dp)) { ListeningCard(onClick = onOpenStats) } }
                }
                item { Box(Modifier.springIn(entrance, 1)) { Heading("Recently added") } }
                item { Box(Modifier.springIn(entrance, 2)) { AlbumRow(library.recentAlbums.take(12), onOpenAlbum) } }
                if (picks.size >= 3) {
                    item {
                        Box(Modifier.springIn(entrance, 3)) {
                            Heading("Quick picks", HeadingAction("Shuffle these", R.drawable.ms_shuffle) { PlayerController.play(picks, shuffled = true) })
                        }
                    }
                    if (wide) item(key = "picks") {
                        // Two lists side by side.
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            picks.indices.chunked((picks.size + 1) / 2).forEachIndexed { side, part ->
                                Column(Modifier.weight(1f)) {
                                    part.forEachIndexed { row, i ->
                                        Box(Modifier.springIn(entrance, 4 + row * 2 + side)) {
                                            SongRow(picks[i], onClick = { PlayerController.play(picks, i) }, index = row, count = part.size)
                                        }
                                    }
                                }
                            }
                        }
                    } else itemsIndexed(picks, key = { _, s -> "pick:${s.id}" }) { i, song ->
                        Box(Modifier.springIn(entrance, 4 + i)) {
                            SongRow(song, onClick = { PlayerController.play(picks, i) }, index = i, count = picks.size)
                        }
                    }
                }
                if (library.artists.size > 1) {
                    item { Box(Modifier.springIn(entrance, 9)) { Heading("Your artists") } }
                    item { Box(Modifier.springIn(entrance, 10)) { ArtistRow(library.artists, onOpenArtist) } }
                }
                if (rediscover.isNotEmpty()) {
                    item { Heading("Rediscover") }
                    item { AlbumRow(rediscover, onOpenAlbum) }
                }
            }
        }
    }
}

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}

private class HeadingAction(val label: String, @param:DrawableRes val icon: Int, val onClick: () -> Unit)

/** A section's name (as in Settings and More), with an optional button on the right, like Pastaboard's. */
@Composable
private fun Heading(text: String, action: HeadingAction? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SectionHeader(text) }
        if (action != null) {
            TextButton(onClick = action.onClick, modifier = Modifier.smartTap()) {
                Icon(painterResource(action.icon), null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(action.label)
            }
        }
    }
}


/** How long you've listened: all of it big, today and this week next to it, and your top song. Opens the statistics. */
@Composable
private fun ListeningCard(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val stats = rememberListeningSummary()
    val press = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(pressedCorner(press, 28.dp, 40.dp))
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().pressSquish(press, 0.97f),
        shape = shape,
        interactionSource = press,
        color = c.surfaceContainer,
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("You've listened for", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
                    Text(stats?.allMs?.takeIf { it > 0 }?.let(::listeningTime) ?: "0 min", style = MaterialTheme.typography.headlineMediumEmphasized)
                }
                Box(Modifier.size(48.dp).clip(MaterialShapes.Cookie12Sided.toShape()).glassBackground(c.primaryContainer, MaterialShapes.Cookie12Sided.toShape()), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ms_bar_chart), "Statistics", tint = c.onPrimaryContainer)
                }
            }
            if (stats == null || stats.allMs == 0L) {
                Text("Play something and it starts counting.", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            } else {
                Spacer(Modifier.size(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Small("Today", listeningTime(stats.todayMs))
                    Small("This week", listeningTime(stats.weekMs))
                    Small("Plays", "${stats.plays}")
                }
                stats.top?.let {
                    Spacer(Modifier.size(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AlbumArt(it.art(rememberLibrary()), Modifier.size(36.dp), MaterialShapes.Cookie9Sided.toShape(), iconSize = 16.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Top song: ${it.title}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun Small(label: String, value: String) = Column {
    Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Artists in their own shapes, side by side. */
@Composable
private fun ArtistRow(artists: List<Artist>, onOpen: (Artist) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items(artists, key = { it.name }) { artist ->
            val press = remember { MutableInteractionSource() }
            Column(
                Modifier
                    .width(104.dp)
                    .pressSquish(press, 0.92f)
                    .clip(RoundedCornerShape(20.dp))
                    .smartTap(MaterialTheme.colorScheme.secondaryContainer)
                    .clickable(interactionSource = press, indication = LocalIndication.current) { onOpen(artist) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AlbumArt(artist.albums.firstOrNull()?.artUri, Modifier.size(84.dp), shapeFor(artist.name), iconSize = 32.dp)
                Spacer(Modifier.size(8.dp))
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

@Composable
private fun AlbumRow(albums: List<Album>, onOpen: (Album) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items(albums, key = { it.id }) { album -> AlbumTile(album, Modifier.width(if (LocalWide.current) 184.dp else 156.dp)) { onOpen(album) } }
    }
}

/** A big accent card that shuffles the whole library. */
@Composable
private fun ShuffleAllCard(count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    // The shuffle cookie spins a little further each time you press the card.
    val turn by animateFloatAsState(if (pressed) 45f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "shuffleTurn")
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().pressSquish(press, 0.97f),
        shape = RoundedCornerShape(pressedCorner(press, 32.dp, 48.dp)),
        interactionSource = press,
        color = c.accentCard,
        contentColor = c.onAccentCard,
    ) {
        Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Shuffle all", style = MaterialTheme.typography.headlineSmallEmphasized)
                Spacer(Modifier.size(4.dp))
                Text("$count songs, in a random order", style = MaterialTheme.typography.bodyMedium)
            }
            Surface(Modifier.size(64.dp).graphicsLayer { rotationZ = turn }, shape = MaterialShapes.Cookie9Sided.toShape(), color = c.primary, contentColor = c.onPrimary) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ms_shuffle), contentDescription = null, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}
