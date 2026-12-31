@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.tv

import androidx.compose.ui.graphics.graphicsLayer
import com.rigatoni534.pastaplayer.ui.grows
import com.rigatoni534.pastaplayer.ui.appears
import com.rigatoni534.pastaplayer.ui.rounded
import android.net.Uri
import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.sync.Peer
import com.rigatoni534.pastaplayer.sync.Followed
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
    // Shuffled over there, it's another order.
    val shuffled = (PlayerController.elsewhere as? Followed)?.shuffle
    LaunchedEffect(there?.id, item.mediaId, shuffled) {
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
    val after = remember(there?.id, mine, current) { if (there == null) mine.drop(mine.indexOfFirst { it.index == current } + 1).take(Most) else emptyList() }
    val coming = remember(there?.id, theirs, after) {
        if (there == null) {
            after.map { entry ->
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
    // The one that's been picked up to be moved, by where it is in the list.
    var held by remember(there?.id, item.mediaId) { mutableIntStateOf(-1) }
    BackHandler(held >= 0) { held = -1 }

    val list = rememberLazyListState()

    /** The held song goes one [by] up or down: of the two that trade places, the later one is put first. */
    fun move(by: Int) {
        val to = held + by
        if (held !in coming.indices || to !in coming.indices) return
        val first = minOf(held, to)
        val second = maxOf(held, to)
        if (there == null) PlayerController.playBefore(after[second].index, after[first].index)
        else {
            Sync.control(there, "before:${second + 1}:${first + 1}")
            // Shown as moved now, rather than when the other device is next asked.
            theirs = theirs?.let { now ->
                now.copy(queue = now.queue.toMutableList().also { java.util.Collections.swap(it, now.at + 1 + first, now.at + 1 + second) })
            }
        }
        // The list stays where it is, rather than following the song that was first in it.
        list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        held = to
    }

    val c = MaterialTheme.colorScheme
    val card = rounded(32.dp)
    val tone = c.surfaceContainer
    val rows = remember { mutableMapOf<Int, FocusRequester>() }
    // A new song: back to the top of what's after it.
    LaunchedEffect(item.mediaId) { list.scrollToItem(0) }
    // The remote goes with the song that's being moved.
    LaunchedEffect(held) {
        if (held < 0) return@LaunchedEffect
        if (list.layoutInfo.visibleItemsInfo.none { it.index == held }) list.scrollToItem((held - 2).coerceAtLeast(0))
        withFrameNanos {}
        runCatching { rows[held]?.requestFocus() }
    }
    Column(
        modifier
            .appears(rise = 0.dp)
            .then(if (settings.tvFrost) Modifier.background(tone.copy(alpha = FrostTint), card).frostFinish(card) else Modifier.background(tone, card))
            .padding(start = 8.dp, end = 8.dp, top = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Up next", Modifier.weight(1f), style = MaterialTheme.typography.titleMediumEmphasized, color = c.primary, fontWeight = FontWeight.SemiBold)
            if (coming.size > 1) Text(if (held >= 0) "OK to drop" else "Hold OK to move", style = MaterialTheme.typography.labelSmall, color = Soft, maxLines = 1)
        }
        if (coming.isEmpty()) Text("Nothing after this one.", Modifier.padding(start = 10.dp, top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = Soft)
        else LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = 2.dp, bottom = 10.dp, start = 4.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // Known by what they are, so a row that's moved slides to its place.
            val seen = HashMap<String, Int>()
            val keys = coming.map { s -> "${s.title}\n${s.artist}".let { id -> "$id\n${seen.merge(id, 1) { a, b -> a + b }}" } }
            itemsIndexed(coming, key = { i, _ -> keys[i] }) { i, song ->
                QueueRow(
                    song, held == i, rows.getOrPut(i) { FocusRequester() }, Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                    onOk = { if (held >= 0) held = -1 else song.play() },
                    onHold = { if (coming.size > 1) held = i },
                    onMove = ::move,
                )
            }
        }
    }
}

/** One song that's coming. OK plays it; holding OK picks it up, and then up and down move it. */
@Composable
private fun QueueRow(song: Coming, held: Boolean, focus: FocusRequester, modifier: Modifier, onOk: () -> Unit, onHold: () -> Unit, onMove: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    // Whether OK went down on this row, and whether it's been down long enough to pick the song up.
    var down by remember { mutableStateOf(false) }
    var long by remember { mutableStateOf(false) }
    val grow by animateFloatAsState(if (held) 1.04f else if (focused) 1.02f else 1f, grows(), label = "row")
    val fill by animateColorAsState(if (held) c.primaryContainer else if (focused) c.secondaryContainer else Color.Transparent, label = "fill")
    val shape = rounded(12.dp)
    Row(
        modifier.fillMaxWidth().graphicsLayer { scaleX = grow; scaleY = grow }.focusRequester(focus)
            .onPreviewKeyEvent { e ->
                val pressed = e.type == KeyEventType.KeyDown
                when (e.key) {
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (pressed && e.nativeKeyEvent.repeatCount == 0) {
                            down = true
                            long = false
                        } else if (pressed && down && !long) {
                            long = true
                            if (!held) onHold()
                        } else if (!pressed) {
                            if (down && !long) onOk()
                            down = false
                        }
                        true
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
                        if (held && pressed) onMove(if (e.key == Key.DirectionUp) -1 else 1)
                        held
                    }
                    Key.DirectionLeft, Key.DirectionRight -> held
                    else -> false
                }
            }
            .background(fill, shape).picked(focused, shape).clip(shape).focusable(interactionSource = source)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TvCover(song.art, Modifier.size(36.dp), rounded(8.dp), 18.dp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, style = MaterialTheme.typography.bodySmall, color = Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (held) Text("▲▼", Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelSmall, color = c.onPrimaryContainer)
    }
}

private const val Most = 40
