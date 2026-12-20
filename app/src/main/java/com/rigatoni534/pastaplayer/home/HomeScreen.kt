@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.home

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
import androidx.compose.material3.LoadingIndicator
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
import com.rigatoni534.pastaplayer.ui.TabPage
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.theme.accentCard
import com.rigatoni534.pastaplayer.ui.theme.onAccentCard
import java.util.Calendar

/** Home: shuffle everything, the newest albums, a few songs to play, your artists, and albums to rediscover. */
@Composable
fun HomeScreen(onOpenAlbum: (Album) -> Unit, onOpenArtist: (Artist) -> Unit = {}) {
    val library = rememberLibrary()
    // A handful of songs, picked again each time the library changes or the app restarts.
    val picks = remember(library) { (library as? LibraryState.Ready)?.songs?.shuffled()?.take(5).orEmpty() }
    TabPage("PastaPlayer", greeting()) {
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
                        "Copy some music onto your phone and it'll show up here, ready to play.",
                    )
                }
            } else {
                item { ShuffleAllCard(library.songs.size) { PlayerController.play(library.songs, shuffled = true) } }
                item { Heading("Recently added") }
                item { AlbumRow(library.recentAlbums.take(12), onOpenAlbum) }
                if (picks.size >= 3) {
                    item { Heading("Quick picks", action = "Shuffle these" to { PlayerController.play(picks, shuffled = true) }) }
                    itemsIndexed(picks, key = { _, s -> "pick:${s.id}" }) { i, song ->
                        SongRow(song, onClick = { PlayerController.play(picks, i) }, index = i, count = picks.size)
                    }
                }
                if (library.artists.size > 1) {
                    item { Heading("Your artists") }
                    item { ArtistRow(library.artists, onOpenArtist) }
                }
                if (library.albums.size > 12) {
                    item { Heading("Rediscover") }
                    item {
                        // A different handful each time the library changes or the app restarts.
                        val picks = remember(library) {
                            val recent = library.recentAlbums.take(12).mapTo(HashSet()) { it.id }
                            library.albums.filter { it.id !in recent }.shuffled().take(10)
                        }
                        AlbumRow(picks, onOpenAlbum)
                    }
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

@Composable
private fun Heading(text: String, action: Pair<String, () -> Unit>? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, top = 24.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.titleLargeEmphasized, modifier = Modifier.weight(1f))
        if (action != null) {
            TextButton(onClick = action.second) { Text(action.first) }
        }
    }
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
        items(albums, key = { it.id }) { album -> AlbumTile(album, Modifier.width(156.dp)) { onOpen(album) } }
    }
}

/** A big accent card that shuffles the whole library. */
@Composable
private fun ShuffleAllCard(count: Int, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    // The shuffle cookie spins a little further each time you press the card.
    val turn by animateFloatAsState(if (pressed) 45f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "shuffleTurn")
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().pressSquish(press, 0.97f),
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
