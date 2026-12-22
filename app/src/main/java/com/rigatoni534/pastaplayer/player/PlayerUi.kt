@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.rigatoni534.pastaplayer.player

import com.rigatoni534.pastaplayer.ui.MarqueeText
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import com.rigatoni534.pastaplayer.ui.WavySeekBar
import com.rigatoni534.pastaplayer.ui.PlayingBars
import com.rigatoni534.pastaplayer.ui.expressiveItem
import com.rigatoni534.pastaplayer.ui.expressiveSwap
import com.rigatoni534.pastaplayer.ui.pressSquish
import com.rigatoni534.pastaplayer.ui.pressedCorner
import com.rigatoni534.pastaplayer.ui.rememberSpin
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.highlight.Highlight
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.lyrics.LyricsMode
import com.rigatoni534.pastaplayer.lyrics.LyricsPane
import com.rigatoni534.pastaplayer.lyrics.LyricsPrefs
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.formatDuration
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.ui.PredictiveBackPage
import com.rigatoni534.pastaplayer.ui.glass.FilledIconButton
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalIconButton
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.ModalBottomSheet
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.glass.glassActive
import com.rigatoni534.pastaplayer.ui.glassOver
import com.rigatoni534.pastaplayer.ui.glassPane
import com.rigatoni534.pastaplayer.ui.smartTap
import kotlinx.coroutines.launch
import kotlin.math.abs

private val MediaItem.title: String get() = mediaMetadata.title?.toString() ?: "Untitled"
private val MediaItem.artist: String get() = mediaMetadata.artist?.toString() ?: ""
private val MediaItem.cover: Uri? get() = mediaMetadata.artworkUri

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
 * line for how far into the song it is. Tap to open the player; swipe sideways to skip.
 * In glass mode it floats as a capsule of glass over [backdrop].
 */
@Composable
fun MiniPlayer(backdrop: Backdrop?, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val item = PlayerController.current ?: return
    val c = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    val shape = if (backdrop != null) CircleShape else RoundedCornerShape(pressedCorner(press, 20.dp, 32.dp))
    val motion = MaterialTheme.motionScheme
    val spin = rememberSpin(PlayerController.isPlaying)
    val surface = if (backdrop != null) {
        Modifier.glassOver(backdrop, shape, c.surfaceContainer, tintAlpha = 0.5f, blur = 8.dp, refraction = 18.dp, highlight = Highlight(alpha = 0.3f), keepHighlight = true)
    } else {
        Modifier.background(c.surfaceContainerHigh, shape)
    }
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = if (backdrop != null) 18.dp else 10.dp, vertical = 6.dp)
            .height(64.dp)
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
            AnimatedContent(item.cover, transitionSpec = { expressiveSwap(motion, 0.6f) }, label = "miniCover") { uri ->
                AlbumArt(
                    uri,
                    Modifier.size(46.dp).graphicsLayer { rotationZ = spin.value },
                    MaterialShapes.Cookie9Sided.toShape(),
                    iconSize = 20.dp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.artist.isNotEmpty()) {
                    Text(item.artist, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // Play/pause and next as a pair, with the same small gap between them with or without
            // glass (glass buttons have no touch padding around them, so they get a little more).
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (backdrop != null || glassActive()) 8.dp else 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(onClick = PlayerController::toggle, modifier = Modifier.size(44.dp)) {
                    PlayPauseIcon(PlayerController.isPlaying, 24.dp)
                }
                IconButton(onClick = PlayerController::next, modifier = Modifier.size(44.dp)) {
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
private fun PlayPauseIcon(playing: Boolean, size: Dp) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        playing,
        transitionSpec = { expressiveSwap(motion, 0.5f) },
        label = "playPause",
    ) { on ->
        Icon(
            painterResource(if (on) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill),
            contentDescription = if (on) "Pause" else "Play",
            modifier = Modifier.size(size),
        )
    }
}

/**
 * The full player: big cover, title, a seek bar and the controls, all coloured from the cover.
 * Swipe the cover sideways to skip; swipe back (or tap the arrow) to close.
 */
@Composable
fun NowPlayingScreen(
    onClose: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    coverColors: Boolean = true,
    lyrics: LyricsPrefs = LyricsPrefs(),
    onLyricsFolder: (String) -> Unit = {},
) {
    val item = PlayerController.current
    // Close by itself if the queue is cleared.
    LaunchedEffect(item == null) { if (item == null) onClose() }
    if (item == null) return
    // When the whole app already follows the song's colours, the player just uses the theme.
    val scheme = rememberCoverScheme(if (coverColors) item.cover else null)
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, motionScheme = MaterialTheme.motionScheme) {
        PredictiveBackPage(onBack = onClose) {
            CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
                NowPlayingContent(item, onClose, onOpenAlbum, lyrics, onLyricsFolder)
            }
        }
    }
}

@Composable
private fun NowPlayingContent(item: MediaItem, onClose: () -> Unit, onOpenAlbum: (Long) -> Unit, lyricsPrefs: LyricsPrefs, onLyricsFolder: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    var showQueue by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxSize()
            // A wash of the cover's colour from the top.
            .background(Brush.verticalGradient(0f to c.primaryContainer.copy(alpha = 0.55f), 0.65f to Color.Transparent)),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ms_keyboard_arrow_down), "Close player") }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Now playing", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                    val album = item.mediaMetadata.albumTitle?.toString()
                    if (album != null) {
                        Text(
                            album,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = item.albumId != null) { item.albumId?.let(onOpenAlbum) }
                                .padding(horizontal = 6.dp),
                        )
                    }
                }
                val lyricsOn = LyricsMode.open
                if (lyricsOn) {
                    FilledTonalIconButton(onClick = { LyricsMode.open = false }) { Icon(painterResource(R.drawable.ms_lyrics), "Hide lyrics") }
                } else {
                    IconButton(onClick = { LyricsMode.open = true }) { Icon(painterResource(R.drawable.ms_lyrics), "Show lyrics") }
                }
                IconButton(onClick = { showQueue = true }) { Icon(painterResource(R.drawable.ms_queue_music), "Up next") }
            }
            // The cover, or the lyrics in its place.
            val motion = MaterialTheme.motionScheme
            AnimatedContent(
                LyricsMode.open,
                transitionSpec = { expressiveSwap(motion, 0.88f) },
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp),
                label = "coverOrLyrics",
            ) { showLyrics ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (showLyrics) LyricsPane(item, lyricsPrefs, Modifier.fillMaxSize(), onLyricsFolder)
                    else Cover(item)
                }
            }
            // In glass mode the song's details and the controls sit on one pane of glass.
            Column(
                Modifier
                    .fillMaxWidth()
                    .glassPane(RoundedCornerShape(36.dp))
                    .then(if (glassActive()) Modifier.padding(horizontal = 16.dp, vertical = 18.dp) else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                MarqueeText(
                    item.title,
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    item.artist,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.height(20.dp))
                SeekBar()
                Spacer(Modifier.height(12.dp))
                Controls()
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (showQueue) QueueSheet(onDismiss = { showQueue = false })
}

/** The cover: full size while playing, a little smaller when paused. Swipe to skip. */
@Composable
private fun Cover(item: MediaItem) {
    val playing = PlayerController.isPlaying
    val motion = MaterialTheme.motionScheme
    // Paused, the cover steps back and its corners round off; playing, it springs forward.
    val scale by animateFloatAsState(if (playing) 1f else 0.86f, motion.slowSpatialSpec(), label = "coverScale")
    val corner by animateDpAsState(if (playing) 36.dp else 72.dp, motion.slowSpatialSpec(), label = "coverCorner")
    // Follows the finger while you swipe, then springs back.
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val limit = with(LocalDensity.current) { 90.dp.toPx() }
    Box(
        Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = drag.value
                rotationZ = drag.value / 60f
                alpha = 1f - (abs(drag.value) / (limit * 4)).coerceAtMost(0.4f)
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val dx = drag.value
                        if (dx < -limit) PlayerController.next() else if (dx > limit) PlayerController.previous()
                        scope.launch { drag.animateTo(0f, motion.defaultSpatialSpec()) }
                    },
                    onDragCancel = { scope.launch { drag.animateTo(0f, motion.defaultSpatialSpec()) } },
                ) { change, amount ->
                    change.consume()
                    scope.launch { drag.snapTo(drag.value + amount * 0.8f) }
                }
            },
    ) {
        AnimatedContent(
            item.cover,
            transitionSpec = { expressiveSwap(motion, 0.85f) },
            label = "cover",
        ) { uri ->
            AlbumArt(uri, Modifier.fillMaxSize(), RoundedCornerShape(corner), iconSize = 96.dp)
        }
    }
}

@Composable
private fun SeekBar() {
    val position by PlayerController.rememberPosition()
    val duration = PlayerController.duration.coerceAtLeast(1L)
    // While dragging, the bar follows the finger; the song only jumps when you let go.
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = dragging ?: (position.toFloat() / duration).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth()) {
        WavySeekBar(
            fraction = fraction,
            playing = PlayerController.isPlaying && dragging == null,
            onDrag = { dragging = it },
            onSeek = {
                PlayerController.seekTo((it * duration).toLong())
                dragging = null
            },
        )
        Row(Modifier.fillMaxWidth()) {
            val style = MaterialTheme.typography.labelMedium
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Text(formatDuration((fraction * duration).toLong()), style = style, color = muted)
            Spacer(Modifier.weight(1f))
            Text(formatDuration(PlayerController.duration), style = style, color = muted)
        }
    }
}

@Composable
private fun Controls() = BoxWithConstraints(Modifier.fillMaxWidth()) {
    // Everything shrinks a little on narrow phones (and inside the glass pane) so the row fits.
    val k = (maxWidth / 340.dp).coerceIn(0.72f, 1f)
    val playing = PlayerController.isPlaying
    // Expressive play button: a circle while paused that squares off while playing.
    val corner by animateDpAsState(if (playing) 28.dp * k else 48.dp * k, MaterialTheme.motionScheme.fastSpatialSpec(), label = "playCorner")
    val width by animateDpAsState(if (playing) 112.dp * k else 96.dp * k, MaterialTheme.motionScheme.fastSpatialSpec(), label = "playWidth")
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ModeButton(R.drawable.ms_shuffle, "Shuffle", PlayerController.shuffle, PlayerController::toggleShuffle)
        FilledTonalIconButton(onClick = PlayerController::previous, modifier = Modifier.size(60.dp * k)) {
            Icon(painterResource(R.drawable.ms_skip_previous_fill), "Previous song", Modifier.size(30.dp * k))
        }
        val press = remember { MutableInteractionSource() }
        FilledIconButton(
            onClick = PlayerController::toggle,
            modifier = Modifier.width(width).height(96.dp * k).pressSquish(press, 0.92f),
            shape = RoundedCornerShape(corner),
            interactionSource = press,
        ) {
            PlayPauseIcon(playing, 44.dp * k)
        }
        FilledTonalIconButton(onClick = PlayerController::next, modifier = Modifier.size(60.dp * k)) {
            Icon(painterResource(R.drawable.ms_skip_next_fill), "Next song", Modifier.size(30.dp * k))
        }
        val repeat = PlayerController.repeat
        ModeButton(
            if (repeat == Player.REPEAT_MODE_ONE) R.drawable.ms_repeat_one else R.drawable.ms_repeat,
            when (repeat) {
                Player.REPEAT_MODE_ONE -> "Repeating this song"
                Player.REPEAT_MODE_ALL -> "Repeating all"
                else -> "Repeat off"
            },
            repeat != Player.REPEAT_MODE_OFF,
            PlayerController::cycleRepeat,
        )
    }
}

/** Shuffle or repeat: accent coloured with a dot under it when on. */
@Composable
private fun ModeButton(@DrawableRes icon: Int, label: String, on: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val dot by animateFloatAsState(if (on) 1f else 0f, motion.fastSpatialSpec(), label = "modeDot")
    val tint by animateColorAsState(if (on) c.primary else c.onSurfaceVariant, motion.defaultEffectsSpec(), label = "modeTint")
    IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
        // The icon sits dead centre; the "on" dot hangs just below it without pushing it up.
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), label, tint = tint)
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
                    .size(4.dp)
                    .graphicsLayer {
                        scaleX = dot
                        scaleY = dot
                    }
                    .clip(CircleShape)
                    .background(c.primary),
            )
        }
    }
}

/** Up next: the whole queue in play order. Tap a song to jump to it, or take it out. */
@Composable
private fun QueueSheet(onDismiss: () -> Unit) {
    val queue = PlayerController.queue
    val currentIndex = PlayerController.currentIndex
    val at = queue.indexOfFirst { it.index == currentIndex }.coerceAtLeast(0)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = at)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            "Up next",
            style = MaterialTheme.typography.headlineSmallEmphasized,
            modifier = Modifier.padding(start = 24.dp),
        )
        val left = (queue.size - at - 1).coerceAtLeast(0)
        Text(
            (if (left == 0) "This is the last song" else if (left == 1) "1 more song" else "$left more songs") +
                if (PlayerController.shuffle) " · shuffled" else "",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
        )
        LazyColumn(state = list, modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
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

@Composable
private fun QueueRow(item: MediaItem, current: Boolean, played: Boolean, onClick: () -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        // Songs already played are faded back.
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp).graphicsLayer { alpha = if (played) 0.55f else 1f },
        shape = RoundedCornerShape(16.dp),
        color = if (current) c.secondaryContainer else Color.Transparent,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            AlbumArt(item.cover, Modifier.size(44.dp), RoundedCornerShape(10.dp), iconSize = 20.dp)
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
