@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.player

import com.kyant.backdrop.Backdrop
import androidx.compose.ui.graphics.RectangleShape
import com.rigatoni534.pastaplayer.ui.rememberFrost
import com.rigatoni534.pastaplayer.ui.frosted
import com.rigatoni534.pastaplayer.ui.LocalFrost
import com.rigatoni534.pastaplayer.ui.FrostTint
import com.rigatoni534.pastaplayer.ui.Look
import com.rigatoni534.pastaplayer.ui.isSoft
import com.rigatoni534.pastaplayer.ui.pageBackdrop
import com.rigatoni534.pastaplayer.ui.pageFloorLook
import com.rigatoni534.pastaplayer.ui.rememberPageBackdrop
import com.rigatoni534.pastaplayer.VolumeBar
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Offset
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.music.FullCover
import com.kyant.backdrop.highlight.Highlight
import android.content.ContentUris
import android.provider.MediaStore
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.media3.common.MediaItem
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.playlists.FavoriteButton
import com.rigatoni534.pastaplayer.lyrics.CoverLyric
import com.rigatoni534.pastaplayer.lyrics.LyricsMode
import com.rigatoni534.pastaplayer.lyrics.LyricsPane
import com.rigatoni534.pastaplayer.lyrics.LyricsPrefs
import com.rigatoni534.pastaplayer.lyrics.LyricsStage
import com.rigatoni534.pastaplayer.lyrics.rememberLyrics
import com.rigatoni534.pastaplayer.sync.OutputChip
import com.rigatoni534.pastaplayer.sync.PlayOnSheet
import com.rigatoni534.pastaplayer.share.ShareSheet
import com.rigatoni534.pastaplayer.settings.CoverShape
import androidx.compose.foundation.shape.CircleShape
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.ShortNames
import com.rigatoni534.pastaplayer.music.formatDuration
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playback.Tempo
import com.rigatoni534.pastaplayer.ui.GlassLook
import com.rigatoni534.pastaplayer.ui.LocalLiquidGlass
import com.rigatoni534.pastaplayer.ui.MarqueeText
import com.rigatoni534.pastaplayer.ui.SlideSqueeze
import com.rigatoni534.pastaplayer.ui.WavySeekBar
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalIconButton
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glassOver
import com.rigatoni534.pastaplayer.ui.TitleBar
import com.rigatoni534.pastaplayer.ui.movesWindow
import com.rigatoni534.pastaplayer.ui.pageFloor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/** How the full player looks and moves, from settings. */
data class PlayerPrefs(
    val lyrics: LyricsPrefs = LyricsPrefs(),
    /** Snow on the player, or null for none. */
    val snow: PlayerSnowPrefs? = null,
    /** The squiggle keeps to the song's beat. */
    val beat: Boolean = false,
    val coverShape: CoverShape = CoverShape.Rounded,
    /** The seek bar squiggles. */
    val wavy: Boolean = true,
    val volume: Boolean = true,
)

/**
 * The full player: the mini player, grown up ([sheet] says how far). The cover, or the lyrics
 * running the whole height of the screen; a bar of glass over the top, and the controls on a pane of
 * glass over the bottom. Swipe the cover sideways to skip; drag down or swipe back to close.
 */
@Composable
fun NowPlayingScreen(
    sheet: PlayerSheet,
    onOpenAlbum: (Long) -> Unit,
    coverColors: Boolean = true,
    prefs: PlayerPrefs = PlayerPrefs(),
    onLyricsFolder: (String) -> Unit = {},
) {
    val item = PlayerController.current
    // Close by itself if the queue is cleared.
    LaunchedEffect(item == null) { if (item == null) sheet.reset() }
    if (item == null || !sheet.showing) return
    PredictiveBackHandler(sheet.open) { events ->
        try {
            // The player already starts to turn back into the mini player under your finger.
            events.collect { sheet.progress.snapTo(1f - 0.22f * it.progress) }
            sheet.close()
        } catch (e: CancellationException) {
            sheet.open()
            throw e
        }
    }
    // When the whole app already follows the song's colours, the player just uses the theme.
    val scheme = rememberCoverScheme(if (coverColors) item.cover else null)
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, motionScheme = MaterialTheme.motionScheme) {
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
            var height by remember { mutableIntStateOf(1) }
            Box(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { height = it.height }
                    .onGloballyPositioned { sheet.root = it }
                    .graphicsLayer {
                        if (sheet.p < 1f) {
                            shape = sheet.shape
                            clip = true
                            alpha = sheet.stage(0f, 0.16f)
                        }
                    }
                    .pageFloor()
                    // Nothing under the player should get its taps.
                    .pointerInput(Unit) { detectTapsAway() }
                    .draggable(
                        rememberDraggableState { sheet.drag(it, height.toFloat()) },
                        Orientation.Vertical,
                        onDragStopped = { sheet.drop(it, height.toFloat()) },
                    ),
            ) { if (!LyricsMode.covering) PlayerContent(item, sheet, onOpenAlbum, prefs, onLyricsFolder) }
        }
    }
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectTapsAway() =
    awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { if (it.pressed != it.previousPressed) it.consume() } }

@Composable
private fun PlayerContent(item: MediaItem, sheet: PlayerSheet, onOpenAlbum: (Long) -> Unit, prefs: PlayerPrefs, onLyricsFolder: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val motion = MaterialTheme.motionScheme
    val playing = PlayerController.isPlaying
    var showQueue by remember { mutableStateOf(false) }
    var showTimer by remember { mutableStateOf(false) }
    var showOutput by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }

    // Everything the glass on top bends: the background, snow, cover and lyrics, recorded as one.
    val glass = LocalLiquidGlass.current
    val all = rememberLayerBackdrop()
    // In a wide window nothing's under the glass but the background, which some have a quicker glass for.
    val floor = pageFloorLook()
    val pools = remember { Look() }
    val plain = rememberPageBackdrop {
        floor()
        pools.draw(this)
    }
    val behind: com.kyant.backdrop.Backdrop = if (plain.isSoft && LocalWide.current) plain else all
    val clearControls = glass != null && !GlassLook.style.faithful
    // Without glass, the lyrics show through the bar and the controls, frosted. In a wide window nothing's
    // under those but the background, which is a blur already.
    val frosty = rememberFrost()
    val frost = frosty.takeIf { !LocalWide.current }
    val solidity = if (glass != null) 1f else if (frosty != null) FrostTint else 0.86f

    val loader = rememberLyrics(item, prefs.lyrics)
    // The next song's cover too, so it's sharp from the start.
    val context = LocalContext.current
    val next = PlayerController.queue.let { q -> q.getOrNull(q.indexOfFirst { it.index == PlayerController.currentIndex } + 1)?.item }
    LaunchedEffect(next?.mediaId) {
        // Not while this one's still arriving.
        delay(1_500)
        next?.fullCover?.let { it.load(context) }
        next?.cover?.let { prepareCoverColors(context, it) }
    }
    val stages = remember { StageHolder() }
    val stage = stages.of(item.mediaId)
    val lyricsOpen = LyricsMode.open
    // 0 with the cover on show, 1 with the lyrics.
    val turn = animateFloatAsState(if (lyricsOpen) 1f else 0f, spring(dampingRatio = 0.82f, stiffness = 190f), label = "coverToLyrics")

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenW = constraints.maxWidth.toFloat()
        val screenH = constraints.maxHeight
        var barBottom by remember { mutableIntStateOf(0) }
        var cardTop by remember { mutableIntStateOf(0) }
        var cardHeight by remember { mutableIntStateOf(0) }
        // Side by side in a wide window: the cover on the left and the controls on the right. With the
        // lyrics open, the controls slide under the cover and the lyrics get the right half.
        val wide = LocalWide.current
        val cardW = if (wide) minOf(maxWidth * 0.4f, 560.dp) else 560.dp
        val card = with(density) { cardW.toPx() }
        val side = with(density) { 28.dp.toPx() }
        val air = with(density) { 20.dp.toPx() }
        val measured = if (wide) barBottom > 0 && cardHeight > 0 else barBottom > 0 && cardTop > barBottom
        val gap = with(density) { 36.dp.toPx() }

        // The cover's two places on the player: big in the middle, or small above the lyrics.
        val big = remember(screenW, screenH, barBottom, if (wide) 0 else cardTop, wide) {
            if (wide) {
                val s = minOf(screenH - barBottom - 2 * side, screenW - card - gap - 2 * side, with(density) { 720.dp.toPx() }).coerceAtLeast(1f)
                val x = (screenW - s - gap - card) / 2
                val y = (barBottom + screenH - s) / 2
                return@remember Rect(x, y, x + s, y + s)
            }
            val s = minOf(screenW - 2 * side, cardTop - barBottom - 2 * air, with(density) { 440.dp.toPx() }).coerceAtLeast(1f)
            val y = (barBottom + cardTop - s) / 2
            Rect((screenW - s) / 2, y, (screenW + s) / 2, y + s)
        }
        val smallDp = (maxWidth * 0.44f).coerceAtMost(200.dp)
        val small = with(density) { smallDp.toPx() }
        // The cover and the controls next to the lyrics, one above the other.
        val beside = remember(screenW, screenH, barBottom, cardHeight, wide) {
            val room = screenH - barBottom - cardHeight - air * 3
            val s = minOf(room, card).coerceAtLeast(1f)
            val x = maxOf(side, (screenW * 0.44f - card) / 2)
            val y = barBottom + air + (room - s) / 2
            Rect(x + (card - s) / 2, y, x + (card + s) / 2, y + s)
        }
        val queueRoom = (big.height - cardHeight - air).toInt().takeIf { wide && it > with(density) { 180.dp.toPx() } } ?: 0
        fun cardPlace(): IntOffset {
            val t = turn.value
            // Level with the cover's top; what's next goes under them, down to its bottom.
            val from = Offset(big.right + gap, if (queueRoom > 0) big.top else (barBottom + screenH - cardHeight) / 2f)
            val to = Offset(beside.center.x - card / 2, beside.bottom + air)
            return IntOffset(lerp(from.x, to.x, t).toInt(), lerp(from.y, to.y, t).toInt())
        }
        // Paused, the big cover steps back and its corners round off; playing, it springs forward.
        val step = animateFloatAsState(if (playing) 1f else 0.86f, motion.slowSpatialSpec(), label = "coverScale")
        val round = animateDpAsState(if (playing) 36.dp else 60.dp, motion.slowSpatialSpec(), label = "coverCorner")

        // Where it is right now: between those two, and the mini player's cover while opening.
        fun coverRect(): Rect {
            val shrink = big.width * (1f - step.value) / 2
            val front = Rect(big.left + shrink, big.top + shrink, big.right - shrink, big.bottom - shrink)
            val top = stage.coverTop() ?: (-small * 1.5f)
            val header = if (wide) beside else Rect((screenW - small) / 2, top + air, (screenW + small) / 2, top + air + small)
            val open = lerp(front, header, turn.value)
            val from = sheet.miniCover
            return if (sheet.p >= 1f || from.width <= 0f) open else lerp(from, open, sheet.p)
        }
        fun cornerPx(): Float {
            // With the lyrics open it's small, and a square's corners stay square.
            val front = when (prefs.coverShape) {
                CoverShape.Rounded -> with(density) { round.value.toPx() }
                CoverShape.Circle -> coverRect().width / 2
                CoverShape.Square -> with(density) { 6.dp.toPx() }
            }
            val header = when (prefs.coverShape) {
                CoverShape.Rounded -> with(density) { 22.dp.toPx() }
                CoverShape.Circle -> coverRect().width / 2
                CoverShape.Square -> front
            }
            val open = lerp(front, header, turn.value.coerceIn(0f, 1f))
            return lerp(sheet.miniCover.width / 2, open, sheet.p)
        }

        val snow = prefs.snow?.let { remember { PlayerSnow() } }
        val drag = remember { Animatable(0f) }

        // ---- Behind the glass ----
        Box(Modifier.fillMaxSize().then(if (glass != null) (if (behind === all) Modifier.layerBackdrop(all) else Modifier.pageBackdrop(behind)).pageFloor() else if (frost != null) Modifier.layerBackdrop(frost).pageFloor() else Modifier)) {
            PlayerBackground(item.cover, playing && sheet.covering, look = pools)
            if (snow != null) {
                FallingSnow(
                    snow, prefs.snow, running = sheet.showing,
                    cover = { if (sheet.p >= 1f && measured && abs(drag.value) < 1f && turn.value < 0.02f) coverRect() else null },
                    corner = ::cornerPx, album = item.albumId ?: item.cover,
                )
            }
            CoverArt(
                item, big, drag, enabled = !lyricsOpen,
                modifier = Modifier.graphicsLayer {
                    val r = coverRect()
                    val k = r.width / big.width
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = k
                    scaleY = k
                    translationX = r.left - big.left
                    translationY = r.top - big.top
                    // Slips away under the bar at the top as the lyrics carry it up.
                    val inView = if (wide) 1f else ((r.bottom - barBottom) / (small * 0.7f)).coerceIn(0f, 1f)
                    alpha = if (!measured) 0f else lerp(1f, inView, (turn.value * sheet.p).coerceIn(0f, 1f))
                },
                spin = { (sheet.miniSpin() % 360f).let { if (it > 180f) it - 360f else it } * (1f - sheet.stage(0f, 0.75f)) },
                corner = { cornerPx() / (coverRect().width / big.width).coerceAtLeast(0.01f) },
            ) {
                if (prefs.lyrics.onCover && !lyricsOpen) {
                    CoverLyric(
                        loader, prefs.lyrics,
                        Modifier.fillMaxWidth().graphicsLayer { alpha = (sheet.stage(0.7f, 1f) * (1f - turn.value * 2)).coerceIn(0f, 1f) },
                    )
                }
            }
            if (snow != null) CoverDrift(snow, { if (measured) coverRect() else null }, ::cornerPx, { sheet.stage(0.8f, 1f) })
            val lyricsShowing by remember { androidx.compose.runtime.derivedStateOf { turn.value > 0.01f } }
            if ((lyricsOpen || lyricsShowing) && measured) {
                // Beside the cover there's room for the glow to fade out well clear of the words.
                stage.side = if (wide) 68.dp else 36.dp
                // Sung from across the room: there's space for bigger words next to the cover.
                CompositionLocalProvider(LocalDensity provides if (wide) Density(density.density, density.fontScale * 1.3f) else density) {
                    LyricsPane(
                        loader, prefs.lyrics, stage,
                        // While the phone turns, the screen has its new size before anything has its new place.
                        top = with(density) { barBottom.coerceAtLeast(0).toDp() },
                        // On their own side there's no cover above the first line, but it starts further down.
                        cover = if (wide) with(density) { (screenH * 0.22f).toDp() } else smallDp + 36.dp,
                        bottom = if (wide) 0.dp else with(density) { (screenH - cardTop).coerceAtLeast(0).toDp() },
                        behindControls = clearControls || wide || frost != null,
                        modifier = Modifier.fillMaxSize().padding(
                            start = if (wide) with(density) { (beside.center.x + card / 2).toDp() } else 0.dp,
                        ).graphicsLayer {
                            val t = turn.value.coerceIn(0f, 1f)
                            alpha = t * sheet.stage(0.35f, 0.9f)
                            translationY = (1f - t) * 90.dp.toPx()
                        },
                        onPickFolder = onLyricsFolder,
                    )
                }
            }
        }

        // ---- The glass ----
        CompositionLocalProvider(LocalLiquidGlass provides if (glass != null) behind else null) {
            TopBar(
                item, frost, sheet, onOpenAlbum, onQueue = { showQueue = true }.takeIf { queueRoom == 0 || lyricsOpen },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .onGloballyPositioned { barBottom = it.positionIn(sheet).bottom.toInt() }
                    .appearsWith(sheet, 0.4f, 0.9f, rise = -48f),
            )
            // Up next, under the controls, unless the lyrics are there.
            val queueShowing by remember { androidx.compose.runtime.derivedStateOf { turn.value < 0.5f } }
            if (queueRoom > 0 && queueShowing) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset((big.right + gap).toInt(), (big.top + cardHeight + air).toInt()) }
                        .width(cardW)
                        .height(with(density) { queueRoom.toDp() })
                        .graphicsLayer {
                            alpha = (1f - turn.value * 2).coerceIn(0f, 1f) * sheet.stage(0.4f, 0.9f)
                            translationY = (1f - sheet.stage(0.4f, 1f)) * 40.dp.toPx()
                        }
                        .then(
                            if (clearControls) Modifier.glassOver(behind, RoundedCornerShape(38.dp), c.surfaceContainer, tintAlpha = 0.42f, blur = 12.dp, refraction = 24.dp, sheen = true)
                            else Modifier.frosted(frost, RoundedCornerShape(38.dp), c.surfaceContainer, plain = solidity, grain = frosty != null),
                        )
                        .clip(RoundedCornerShape(38.dp)),
                ) { QueueList(Modifier.padding(top = 18.dp), small = true) }
            }
            Column(
                (if (wide) Modifier.align(Alignment.TopStart).offset { cardPlace() }.width(cardW).onSizeChanged { cardHeight = it.height }
                else Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth())
                    .onGloballyPositioned { cardTop = it.positionIn(sheet).top.toInt() }
                    .graphicsLayer { alpha = sheet.stage(0.06f, 0.45f) }
                    .then(
                        when {
                            clearControls -> Modifier.glassOver(
                                behind, RoundedCornerShape(38.dp), c.surfaceContainer, tintAlpha = 0.42f, blur = 12.dp, refraction = 24.dp, sheen = true,
                            )
                            else -> Modifier.frosted(frost, RoundedCornerShape(38.dp), c.surfaceContainer, plain = solidity, grain = frosty != null)
                        },
                    )
                    .clip(RoundedCornerShape(38.dp))
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    ShuffleButton()
                    SongDetails(item, Modifier.weight(1f).padding(horizontal = 10.dp).travelsFrom(sheet) { sheet.miniTitle })
                    RepeatButton()
                }
                Spacer(Modifier.height(10.dp))
                Column(Modifier.appearsWith(sheet, 0.3f, 0.85f, rise = 28f)) {
                    SeekBar(item, prefs.beat, prefs.wavy, onTimer = { showTimer = true }, onOutput = { showOutput = true }, onShare = { showShare = true })
                    Spacer(Modifier.height(6.dp))
                    PlaybackControls()
                    if (prefs.volume) VolumeBar(Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
        }
    }
    if (showQueue) QueueSheet(onDismiss = { showQueue = false })
    if (showTimer) SleepTimerSheet(onDismiss = { showTimer = false })
    if (showOutput) PlayOnSheet(onDismiss = { showOutput = false })
    if (showShare) ShareSheet(item, loader, prefs.lyrics.glow, onDismiss = { showShare = false })
}

/** Each song's place in the lyrics; the cover drops in from above for the next song. */
private class StageHolder {
    private var key: String? = null
    private var stage = LyricsStage()

    fun of(id: String): LyricsStage {
        if (key != id) {
            stage = LyricsStage()
            if (key != null) stage.arrive()
            key = id
        }
        return stage
    }
}

private fun androidx.compose.ui.layout.LayoutCoordinates.positionIn(sheet: PlayerSheet): Rect =
    sheet.root?.takeIf { it.isAttached && isAttached }?.localBoundingBoxOf(this, clipBounds = false) ?: Rect.Zero

/**
 * A bar of glass right across the top, up behind the status bar: close, the album, lyrics and the
 * queue. Lyrics slide under it. No corners and no outline, just the glass's bent bottom edge.
 */
@Composable
private fun TopBar(item: MediaItem, frost: Backdrop?, sheet: PlayerSheet, onOpenAlbum: (Long) -> Unit, onQueue: (() -> Unit)?, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val glass = LocalLiquidGlass.current
    // On a PC it's the window's title bar too, with its buttons at the end.
    val windowed = TitleBar.height > 0.dp
    Box(modifier.fillMaxWidth().movesWindow(everywhere = true), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier
                .matchParentSize()
                // Wider and taller than the screen, so its other edges are out of sight.
                .layout { measurable, size ->
                    val over = 40.dp.roundToPx()
                    val p = measurable.measure(Constraints.fixed(size.maxWidth + over * 2, size.maxHeight + over))
                    layout(size.maxWidth, size.maxHeight) { p.place(-over, -over) }
                }
                .then(
                    if (glass != null) Modifier.glassOver(glass, RoundedCornerShape(0.dp), c.surfaceContainer, tintAlpha = 0.34f, blur = 10.dp, refraction = 24.dp, highlight = Highlight(alpha = 0f))
                    else Modifier.frosted(frost, RectangleShape, c.surfaceContainer, plain = if (LocalFrost.current) FrostTint else 0.86f),
                ),
        )
        Box(
            Modifier
                .statusBarsPadding()
                .widthIn(max = if (windowed) Dp.Infinity else if (LocalWide.current) 1480.dp else 560.dp)
                .fillMaxWidth()
                .height(if (windowed) 52.dp else 64.dp)
                .padding(start = if (windowed) 8.dp else 14.dp, end = if (windowed) TitleBar.buttons + 14.dp else 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(Modifier.align(Alignment.CenterStart), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                IconButton(onClick = { sheet.close() }) { Icon(painterResource(R.drawable.ms_keyboard_arrow_down), "Close player") }
            }
            val lyricsOn = LyricsMode.open
            // In the middle of the screen, with the same room on both sides: that of the buttons on the right. With
            // the lyrics open there's one more, and on a phone the title moves over for it.
            val roomy = LocalWide.current || windowed
            val move = MaterialTheme.motionScheme.defaultSpatialSpec<Dp>()
            val right by animateDpAsState(if (!lyricsOn) 112.dp else if (roomy) 174.dp else 166.dp, move, label = "titleRight")
            val left by animateDpAsState(if (!lyricsOn) 112.dp else if (roomy) 174.dp else 58.dp, move, label = "titleLeft")
            Column(Modifier.fillMaxWidth().padding(start = left.coerceAtLeast(0.dp) + TitleBar.buttons, end = right.coerceAtLeast(0.dp)), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Now playing", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 1)
                val album = item.mediaMetadata.albumTitle?.toString()
                if (album != null) {
                    SlideSqueeze(album, { it }, PlayerController.direction) { name ->
                        AlbumName(
                            name,
                            MaterialTheme.typography.titleSmall,
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = item.albumId != null) { item.albumId?.let(onOpenAlbum) }
                                .padding(horizontal = 6.dp),
                        )
                    }
                }
            }
            Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(if (lyricsOn && !roomy) 6.dp else 14.dp)) {
                AnimatedVisibility(lyricsOn, enter = fadeIn() + scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec()), exit = fadeOut() + scaleOut()) {
                    IconButton(onClick = { LyricsMode.full = true }) { Icon(painterResource(R.drawable.ms_fullscreen), "Full screen lyrics") }
                }
                if (lyricsOn) FilledTonalIconButton(onClick = { LyricsMode.open = false }) { Icon(painterResource(R.drawable.ms_lyrics), "Hide lyrics") }
                else IconButton(onClick = { LyricsMode.open = true }) { Icon(painterResource(R.drawable.ms_lyrics), "Show lyrics") }
                if (onQueue != null) IconButton(onClick = onQueue) { Icon(painterResource(R.drawable.ms_queue_music), "Up next") }
            }
        }
    }
}

/** The album's name; if it doesn't fit, the longest shorter form of it that does (see [ShortNames]). */
@Composable
private fun AlbumName(name: String, style: TextStyle, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
        val room = constraints.maxWidth
        val shown = remember(name, room, style) {
            val forms = ShortNames.forAlbum(name)
            // Nothing fits: the shortest one, unless it's no shorter than cutting off the name itself.
            forms.firstOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width <= room } ?: forms.last()
        }
        Text(shown, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SongDetails(item: MediaItem, modifier: Modifier) {
    val way = PlayerController.direction
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // The same song starting over (Loop 1) is the same item, so its title stays put.
        SlideSqueeze(item, { it.mediaId }, way, Modifier.fillMaxWidth()) {
            MarqueeText(it.title, style = MaterialTheme.typography.titleLargeEmphasized, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth())
        }
        SlideSqueeze(item.artist, { it }, way, Modifier.fillMaxWidth()) {
            MarqueeText(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** The one cover, wherever it is. Swipe to skip (while it's the big one). */
@Composable
private fun CoverArt(
    item: MediaItem,
    big: Rect,
    drag: Animatable<Float, *>,
    enabled: Boolean,
    modifier: Modifier,
    spin: () -> Float,
    corner: () -> Float,
    over: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val motion = MaterialTheme.motionScheme
    val scope = rememberCoroutineScope()
    val limit = with(density) { 90.dp.toPx() }
    val size: Dp = with(density) { big.width.toDp() }
    val canDrag by rememberUpdatedState(enabled)
    @Suppress("UNCHECKED_CAST") val slide = drag as Animatable<Float, androidx.compose.animation.core.AnimationVector1D>
    Box(
        Modifier
            .graphicsLayer {
                translationX = big.left
                translationY = big.top
            }
            .then(modifier)
            .size(size)
            .graphicsLayer {
                translationX = slide.value
                rotationZ = slide.value / 60f + spin()
                alpha = 1f - (abs(slide.value) / (limit * 4)).coerceAtMost(0.4f)
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val dx = slide.value
                        if (dx < -limit) PlayerController.next() else if (dx > limit) PlayerController.previous()
                        scope.launch { slide.animateTo(0f, motion.defaultSpatialSpec()) }
                    },
                    onDragCancel = { scope.launch { slide.animateTo(0f, motion.defaultSpatialSpec()) } },
                ) { change, amount ->
                    if (!canDrag) return@detectHorizontalDragGestures
                    change.consume()
                    scope.launch { slide.snapTo(slide.value + amount * 0.8f) }
                }
            },
    ) {
        // Songs from the same album share a cover, so it only changes with the album.
        SlideSqueeze(item, { it.albumId ?: it.cover ?: it.mediaId }, PlayerController.direction, Modifier.fillMaxSize(), travel = 1.15f) {
            AlbumArt(
                it.cover,
                Modifier.fillMaxSize().graphicsLayer {
                    shape = RoundedCornerShape(corner())
                    clip = true
                },
                androidx.compose.ui.graphics.RectangleShape,
                iconSize = 96.dp,
                full = remember(it.mediaId) { it.fullCover },
            )
        }
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                shape = RoundedCornerShape(corner())
                clip = true
            },
            contentAlignment = Alignment.BottomCenter,
        ) { over() }
    }
}

@Composable
private fun SeekBar(item: MediaItem, beat: Boolean, wavy: Boolean, onTimer: () -> Unit, onOutput: () -> Unit, onShare: () -> Unit) {
    val position by PlayerController.rememberPosition()
    val duration = PlayerController.duration.coerceAtLeast(1L)
    // While dragging, the bar follows the finger; the song only jumps when you let go.
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = dragging ?: (position.toFloat() / duration).coerceIn(0f, 1f)
    val context = LocalContext.current
    if (beat) LaunchedEffect(item.mediaId) {
        item.mediaId.toLongOrNull()?.let { Tempo.find(context, item.mediaId, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it)) }
    }
    Column(Modifier.fillMaxWidth()) {
        WavySeekBar(
            fraction = fraction,
            playing = PlayerController.isPlaying && dragging == null,
            onDrag = { dragging = it },
            onSeek = {
                PlayerController.seekTo((it * duration).toLong())
                dragging = null
            },
            bpm = if (beat) Tempo.of(item.mediaId) else null,
            wavy = wavy,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val style = MaterialTheme.typography.labelMedium
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Text(formatDuration((fraction * duration).toLong()), style = style, color = muted, modifier = Modifier.weight(1f))
            SleepTimerChip(onTimer)
            OutputChip(onOutput)
            FavoriteButton(item, muted)
            Box(Modifier.clip(CircleShape).clickable(onClickLabel = "Share", onClick = onShare).size(48.dp, 40.dp), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ms_share), "Share", Modifier.size(18.dp), tint = muted)
            }
            Text(formatDuration(PlayerController.duration), style = style, color = muted, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
        }
    }
}

private val MediaItem.fullCover: FullCover? get() = mediaId.toLongOrNull()?.let { FullCover(it, cover) }
