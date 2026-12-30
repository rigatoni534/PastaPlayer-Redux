@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.tv

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.sync.Peer
import com.rigatoni534.pastaplayer.sync.Playing
import com.rigatoni534.pastaplayer.sync.QueuedSong
import com.rigatoni534.pastaplayer.sync.Sync
import com.rigatoni534.pastaplayer.ui.FrostTint
import com.rigatoni534.pastaplayer.ui.frostFinish
import java.io.IOException
import kotlinx.coroutines.delay

/** A song that's coming, and putting it on now. */
private class Coming(val title: String, val artist: String, val art: Uri?, val play: () -> Unit)

/** What's next, in the order it'll play: here, or on the device that's being shown. Press one to jump to it. */
@Composable
internal fun UpNext(item: MediaItem, there: Peer?, itemOf: (Peer, QueuedSong) -> MediaItem?, settings: AppSettings, modifier: Modifier) {
    // Another device's queue has to be asked for: when the song changes, and now and then for what's been added.
    var theirs by remember(there?.id) { mutableStateOf<Playing?>(null) }
    LaunchedEffect(there?.id, item.mediaId) {
        val peer = there ?: return@LaunchedEffect
        while (true) {
            try {
                Sync.node.playing(peer, queue = true)?.let { theirs = it }
            } catch (_: IOException) {
                // It's asked again in a moment.
            }
            delay(15_000)
        }
    }
    val mine = PlayerController.queue
    val current = PlayerController.currentIndex
    val coming = remember(there?.id, theirs, mine, current) {
        if (there == null) {
            mine.drop(mine.indexOfFirst { it.index == current } + 1).take(Most).map { entry ->
                val m = entry.item.mediaMetadata
                Coming(m.title?.toString().orEmpty(), m.artist?.toString().orEmpty(), m.artworkUri) { PlayerController.skipTo(entry.index) }
            }
        } else {
            val now = theirs
            now?.queue?.drop(now.at + 1)?.take(Most)?.mapIndexed { i, song ->
                Coming(song.key.title, ArtistNames.display(song.key.artist), itemOf(there, song)?.mediaMetadata?.artworkUri) { Sync.control(there, "jump:${i + 1}") }
            }.orEmpty()
        }
    }
    val c = MaterialTheme.colorScheme
    val card = RoundedCornerShape(32.dp)
    val tone = c.surfaceContainer
    val list = rememberLazyListState()
    // A new song: back to the top of what's after it.
    LaunchedEffect(item.mediaId) { list.scrollToItem(0) }
    Column(
        modifier
            .then(if (settings.tvFrost) Modifier.background(tone.copy(alpha = FrostTint), card).frostFinish(card) else Modifier.background(tone, card))
            .padding(start = 10.dp, end = 10.dp, top = 12.dp),
    ) {
        Text("Up next", Modifier.padding(start = 10.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMediumEmphasized, color = c.primary, fontWeight = FontWeight.SemiBold)
        if (coming.isEmpty()) Text("Nothing after this one.", Modifier.padding(start = 10.dp, top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = Soft)
        else LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = 2.dp, bottom = 10.dp, start = 4.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(coming) { _, song ->
                Pick(song.play, Modifier) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        AlbumArt(song.art, Modifier.size(38.dp), RoundedCornerShape(12.dp), iconSize = 18.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(song.artist, style = MaterialTheme.typography.bodySmall, color = Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

private const val Most = 40
