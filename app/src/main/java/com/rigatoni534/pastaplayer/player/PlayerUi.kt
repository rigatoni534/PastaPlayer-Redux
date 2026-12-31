@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.rigatoni534.pastaplayer.player

import com.rigatoni534.pastaplayer.ui.leans
import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.rounded
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.VolumeBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.PaddingValues
import android.net.Uri
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import com.rigatoni534.pastaplayer.ui.PlayingBars
import com.rigatoni534.pastaplayer.ui.expressiveItem
import com.rigatoni534.pastaplayer.ui.expressiveSwap
import com.rigatoni534.pastaplayer.ui.pressSquish
import com.rigatoni534.pastaplayer.ui.pressedCorner
import com.rigatoni534.pastaplayer.ui.rememberSpin
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import com.rigatoni534.pastaplayer.ui.SlideSqueeze
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.highlight.Highlight
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playlists.FavoriteButton
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalIconButton
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.ModalBottomSheet
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.glass.glassActive
import com.rigatoni534.pastaplayer.ui.frosted
import com.rigatoni534.pastaplayer.ui.glassOver
import com.rigatoni534.pastaplayer.ui.smartTap

internal val MediaItem.title: String get() = mediaMetadata.title?.toString() ?: "Untitled"
internal val MediaItem.artist: String get() = mediaMetadata.artist?.toString() ?: ""
internal val MediaItem.cover: Uri? get() = mediaMetadata.artworkUri

/** Album id of a queue item, for opening its album page. */
val MediaItem.albumId: Long?
    get() = mediaMetadata.extras?.getLong(PlayerController.AlbumIdKey, -1L)?.takeIf { it >= 0 }

/**
 * Swipe sideways to change song: left for the next one, right for the one before. The content
 * follows your finger and springs back.
 */
private fun Modifier.swipeToSkip(threshold: Dp): Modifier = this.then(
    Modifier.pointerInput(Unit) {
        val limit = threshold.toPx()
        var dx = 0f
        detectHorizontalDragGestures(
            onDragStart = { dx = 0f },
            onDragEnd = {
                when {
                    dx < -limit -> PlayerController.next()
                    dx > limit -> PlayerController.previous()
                }
            },
        ) { change, amount ->
            change.consume()
            dx += amount
        }
    },
)

/**
 * The bar over the tabs while something's on: cover, title, play/pause and next, with a thin
 * line for how far into the song it is. Tap or drag it up to open the player; swipe sideways to skip.
 * It tells [sheet] where it and its cover are, so the full player can grow out of it.
 * In glass mode it floats as a capsule of glass over [backdrop]; otherwise it may be frosted over [frost].
 */
@Composable
fun MiniPlayer(backdrop: Backdrop?, frost: Backdrop?, sheet: PlayerSheet, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val item = PlayerController.current ?: return
    val c = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    val shape = if (backdrop != null) CircleShape else rounded(pressedCorner(press, 20.dp, 32.dp))
    val haptics = rememberHaptics()
    val motion = MaterialTheme.motionScheme
    val spin = rememberSpin(PlayerController.isPlaying)
    sheet.miniSpin = { spin.value }
    sheet.miniRadius = with(LocalDensity.current) { (if (backdrop != null) 32.dp else 20.dp.rounded()).toPx() }
    val screen = LocalWindowInfo.current.containerSize.height.toFloat()
    val surface = if (backdrop != null) {
        Modifier.glassOver(backdrop, shape, c.surfaceContainer, tintAlpha = 0.5f, blur = 8.dp, refraction = 18.dp, highlight = Highlight(alpha = 0.3f), keepHighlight = true)
    } else {
        Modifier.frosted(frost, shape, c.surfaceContainerHigh)
    }
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = if (backdrop != null) 18.dp else 10.dp, vertical = 6.dp)
            .height(64.dp)
            .miniPart { sheet.mini = it }
            // The full player has taken over from here on.
            .graphicsLayer { alpha = 1f - sheet.stage(0f, 0.16f) }
            .draggable(
                rememberDraggableState { sheet.drag(it, screen) },
                Orientation.Vertical,
                onDragStopped = { sheet.drop(it, screen) },
            )
            .pressSquish(press, 0.97f)
            .then(surface)
            .clip(shape)
            .smartTap(c.secondaryContainer)
            .clickable(interactionSource = press, indication = LocalIndication.current, onClick = onOpen)
            .swipeToSkip(56.dp),
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The cover turns slowly in a cookie while the song plays, like a record.
            SlideSqueeze(item, { it.albumId ?: it.cover ?: it.mediaId }, PlayerController.direction, Modifier.size(46.dp).miniPart { sheet.miniCover = it }) {
                AlbumArt(
                    it.cover,
                    // It's on its way to the full player (or back) while that's open at all.
                    Modifier.size(46.dp).graphicsLayer {
                        rotationZ = spin.value
                        alpha = if (sheet.p > 0f) 0f else 1f
                    },
                    MaterialShapes.Cookie9Sided.toShape(),
                    iconSize = 20.dp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).miniPart { sheet.miniTitle = it }.clipToBounds()) {
                SlideSqueeze(item, { it.mediaId }, PlayerController.direction, contentAlignment = Alignment.CenterStart) {
                    Text(it.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (item.artist.isNotEmpty()) {
                    SlideSqueeze(item.artist, { it }, PlayerController.direction, contentAlignment = Alignment.CenterStart) {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            // Play/pause and next as a pair, with the same small gap between them with or without
            // glass (glass buttons have no touch padding around them, so they get a little more).
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (backdrop != null || glassActive()) 8.dp else 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (LocalWide.current) VolumeBar(Modifier.padding(end = 6.dp), small = true)
                if (PlayerLook.favorite) FavoriteButton(item, c.onSurfaceVariant, iconSize = 22.dp, width = 40.dp, height = 44.dp)
                FilledTonalIconButton(onClick = { haptics.tap(); PlayerController.toggle() }, modifier = Modifier.size(44.dp)) {
                    PlayPauseIcon(PlayerController.isPlaying, 24.dp)
                }
                IconButton(onClick = { haptics.tap(); PlayerController.next() }, modifier = Modifier.leans(1).size(44.dp)) {
                    Icon(painterResource(R.drawable.ms_skip_next_fill), contentDescription = "Next song")
                }
            }
        }
        MiniProgress(Modifier.align(Alignment.BottomCenter).padding(horizontal = if (backdrop != null) 28.dp else 16.dp))
    }
}

/** Kept apart so only this line redraws as the song plays. */
@Composable
private fun MiniProgress(modifier: Modifier) {
    val position by PlayerController.rememberPosition()
    val duration = PlayerController.duration
    val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Box(modifier.fillMaxWidth().height(2.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
    }
}

@Composable
internal fun PlayPauseIcon(playing: Boolean, size: Dp) {
    val motion = MaterialTheme.motionScheme
    val level = LocalMotion.current
    AnimatedContent(
        playing,
        transitionSpec = { expressiveSwap(motion, 0.5f, level) },
        label = "playPause",
    ) { on ->
        Icon(
            painterResource(if (on) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill),
            contentDescription = if (on) "Pause" else "Play",
            modifier = Modifier.size(size),
        )
    }
}

/** Up next: the whole queue in play order. Tap a song to jump to it, or take it out. */
@Composable
internal fun QueueSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) { QueueList(Modifier.navigationBarsPadding()) }
}

/** What's in the Up next sheet, and next to things in a wide window ([small], with the current song kept in sight). */
@Composable
internal fun QueueList(modifier: Modifier = Modifier, small: Boolean = false) {
    val queue = PlayerController.queue
    val currentIndex = PlayerController.currentIndex
    val at = queue.indexOfFirst { it.index == currentIndex }.coerceAtLeast(0)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = at)
    if (small) LaunchedEffect(currentIndex, PlayerController.shuffle) { if (!list.isScrollInProgress) list.animateScrollToItem(at) }
    val start = if (small) 20.dp else 24.dp
    Column(modifier.fillMaxWidth()) {
        Text(
            "Up next",
            style = if (small) MaterialTheme.typography.titleLargeEmphasized else MaterialTheme.typography.headlineSmallEmphasized,
            modifier = Modifier.padding(start = start),
        )
        val left = (queue.size - at - 1).coerceAtLeast(0)
        Text(
            (if (left == 0) "This is the last song" else if (left == 1) "1 more song" else "$left more songs") +
                if (PlayerController.shuffle) " · shuffled" else "",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = start, bottom = 8.dp),
        )
        LazyColumn(state = list, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = if (small) 10.dp else 0.dp)) {
            itemsIndexed(queue, key = { _, it -> "${it.index}:${it.item.mediaId}" }) { i, entry ->
                val current = entry.index == currentIndex
                QueueRow(
                    entry.item,
                    current,
                    played = i < at,
                    onClick = { PlayerController.skipTo(entry.index) },
                    onRemove = { PlayerController.remove(entry.index) },
                    modifier = expressiveItem(),
                )
            }
        }
    }
}

/** Next to the pages in a wide window, while something's on: its cover, and what comes after it. */
@Composable
internal fun UpNextPanel(backdrop: Backdrop?, frost: Backdrop?, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val item = PlayerController.current ?: return
    val c = MaterialTheme.colorScheme
    val shape = rounded(28.dp)
    Column(
        modifier
            .then(
                if (backdrop != null) Modifier.glassOver(backdrop, shape, c.surfaceContainer, tintAlpha = 0.5f, blur = 8.dp, refraction = 18.dp, highlight = Highlight(alpha = 0.3f))
                else Modifier.frosted(frost, shape, c.surfaceContainer),
            )
            .clip(shape),
    ) {
        val press = remember { MutableInteractionSource() }
        SlideSqueeze(
            item, { it.albumId ?: it.cover ?: it.mediaId }, PlayerController.direction,
            Modifier
                .padding(12.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .pressSquish(press, 0.96f)
                .clip(rounded(20.dp))
                .clickable(interactionSource = press, indication = LocalIndication.current, onClick = onOpen),
        ) { AlbumArt(it.cover, Modifier.fillMaxSize(), rounded(20.dp), iconSize = 64.dp) }
        QueueList(Modifier.weight(1f), small = true)
    }
}

@Composable
private fun QueueRow(item: MediaItem, current: Boolean, played: Boolean, onClick: () -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        // Songs already played are faded back.
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp).graphicsLayer { alpha = if (played) 0.55f else 1f },
        shape = rounded(16.dp),
        color = if (current) c.secondaryContainer else Color.Transparent,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(item.cover, Modifier.size(44.dp), rounded(10.dp), iconSize = 20.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (current) FontWeight.SemiBold else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(item.artist, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (current) {
                PlayingBars(PlayerController.isPlaying, c.primary, Modifier.padding(14.dp).size(20.dp))
            } else {
                IconButton(onClick = onRemove) { Icon(painterResource(R.drawable.ms_close), "Remove from queue") }
            }
        }
    }
}
