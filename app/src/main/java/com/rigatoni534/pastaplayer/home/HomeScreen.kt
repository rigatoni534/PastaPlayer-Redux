@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.home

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

/** Home: shuffle everything, the newest albums, and a few to rediscover. */
@Composable
fun HomeScreen(onOpenAlbum: (Album) -> Unit) {
    val library = rememberLibrary()
    TabPage("PastaPlayer", greeting()) {
        when (library) {
            LibraryState.NeedsPermission -> item { PermissionCard() }
            LibraryState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
            }
            is LibraryState.Ready -> if (library.songs.isEmpty()) {
                item {
                    MessageCard(
                        "No music yet",
                        "Copy some music onto your phone and it'll show up here, ready to play.",
                    )
                }
            } else {
                item { ShuffleAllCard(library.songs.size) { PlayerController.play(library.songs, shuffled = true) } }
                item { Heading("Recently added") }
                item { AlbumRow(library.recentAlbums.take(12), onOpenAlbum) }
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
private fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(start = 8.dp, top = 24.dp, bottom = 8.dp),
    )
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
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = c.accentCard,
        contentColor = c.onAccentCard,
    ) {
        Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Shuffle all", style = MaterialTheme.typography.headlineSmallEmphasized)
                Spacer(Modifier.size(4.dp))
                Text("$count songs, in a random order", style = MaterialTheme.typography.bodyMedium)
            }
            Surface(Modifier.size(64.dp), shape = MaterialShapes.Cookie9Sided.toShape(), color = c.primary, contentColor = c.onPrimary) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ms_shuffle), contentDescription = null, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}
