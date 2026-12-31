@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.rigatoni534.pastaplayer.player

import com.rigatoni534.pastaplayer.ui.LyricsMotion
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalWindowInfo
import com.rigatoni534.pastaplayer.layout.Block
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.layout.layout as screenLayout
import com.rigatoni534.pastaplayer.lyrics.FindSyncedBlock
import com.rigatoni534.pastaplayer.lyrics.LineBlock
import com.rigatoni534.pastaplayer.lyrics.LyricsState
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.playlists.AddToPlaylist
import com.rigatoni534.pastaplayer.playlists.toggleFavorite
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.ButtonShape
import com.rigatoni534.pastaplayer.settings.GestureAction
import com.rigatoni534.pastaplayer.settings.PlayerButton
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.settings.equalizerPage
import com.rigatoni534.pastaplayer.settings.shows
import com.rigatoni534.pastaplayer.ui.bouncy
import com.rigatoni534.pastaplayer.ui.glass.ModalBottomSheet
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rounded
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
import com.rigatoni534.pastaplayer.lyrics.CoverLyric
import com.rigatoni534.pastaplayer.lyrics.LyricsMode
import com.rigatoni534.pastaplayer.lyrics.LyricsPane
import com.rigatoni534.pastaplayer.lyrics.LyricsPrefs
import com.rigatoni534.pastaplayer.lyrics.LyricsStage
import com.rigatoni534.pastaplayer.lyrics.rememberLyrics
import com.rigatoni534.pastaplayer.sync.PlayOnSheet
import com.rigatoni534.pastaplayer.share.ShareSheet
import com.rigatoni534.pastaplayer.settings.CoverShape
import androidx.compose.foundation.shape.CircleShape
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.ShortNames
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.ui.GlassLook
import com.rigatoni534.pastaplayer.ui.LocalLiquidGlass
import com.rigatoni534.pastaplayer.ui.SlideSqueeze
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
    /** The layouts, buttons and gestures picked. */
    val settings: AppSettings = AppSettings(),
    /** How to change them from the player's editor; without it there's no editing. */
    val change: SettingsChange? = null,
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
    SideEffect {
        PlayerLook.coverShape = prefs.coverShape
        PlayerLook.favorite = prefs.settings.shows(PlayerButton.Favorite)
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(sheet.open) { if (!sheet.open) editing = false }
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
                        if (sheet.shade.value < 1f) alpha = sheet.shade.value
                    }
                    .pageFloor()
                    // Nothing under the player should get its taps.
                    .pointerInput(Unit) { detectTapsAway() }
                    .draggable(
                        rememberDraggableState { sheet.drag(it, height.toFloat()) },
                        Orientation.Vertical,
                        onDragStopped = { sheet.drop(it, height.toFloat()) },
                    ),
            ) { if (!LyricsMode.covering) PlayerContent(item, sheet, onOpenAlbum, prefs, onLyricsFolder, onEdit = { editing = true }) }
            // Beside the player, not in it: dragging in the editor mustn't drag the player away.
            val change = prefs.change
            if (editing && change != null) PlayerEditor(LyricsMode.open, prefs.settings, change, onDone = { editing = false })
        }
    }
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectTapsAway() =
    awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { if (it.pressed != it.previousPressed) it.consume() } }

@Composable
private fun PlayerContent(item: MediaItem, sheet: PlayerSheet, onOpenAlbum: (Long) -> Unit, prefs: PlayerPrefs, onLyricsFolder: (String) -> Unit, onEdit: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val motion = MaterialTheme.motionScheme
    val playing = PlayerController.isPlaying
    var showQueue by remember { mutableStateOf(false) }
    var showTimer by remember { mutableStateOf(false) }
    var showOutput by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val settings = prefs.settings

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

    // The player and its lyrics screen are each built from their own blocks.
    val playerLayout = settings.screenLayout(ScreenId.NowPlaying, PlayerBlocks, DefaultPlayer)
    val lyricsLayout = settings.screenLayout(ScreenId.Lyrics, LyricsBlocks, DefaultLyricsScreen)
    val layout = if (lyricsOpen) lyricsLayout else playerLayout
    fun block(kind: String) = layout.blocks.firstOrNull { it.kind == kind }
    val coverBlock = playerLayout.blocks.first { it.kind == CoverKind }
    val smallBlock = lyricsLayout.blocks.first { it.kind == CoverKind }
    val lineBlock = playerLayout.blocks.first { it.kind == "lyric" }
    val titled = block("title")?.on == true
    val small = rowButtons(settings.playerButtons, modes = !titled).filter { it != PlayerButton.Equalizer || prefs.change != null }
    val inline = block("buttons")?.let { it.on && it.option(ButtonsPlace) == "times" } == true && block("seek")?.on == true
    val controlOrder = controlButtons(settings.playerButtons)
    val look = ButtonsLook(
        settings.playerButtonSize, settings.playerButtonShape,
        onTimer = { showTimer = true }, onOutput = { showOutput = true }, onShare = { showShare = true },
        onEqualizer = { showEqualizer = true }.takeIf { prefs.change != null },
    )
    val plainLyrics = (loader.state as? LyricsState.Found)?.lyrics?.synced == false
    /** Whether a block has anything to put in a pane. */
    fun inPane(b: Block): Boolean = when (b.kind) {
        "buttons" -> !inline && small.isNotEmpty()
        "lyric" -> b.option(LinePlace) == "below"
        "synced" -> plainLyrics && b.option(SyncedPlace) == "card"
        "volume" -> prefs.volume
        else -> true
    }
    /** Does what a gesture on the cover asks, and says which icon shows that it did. */
    fun perform(act: CoverAct): Int = when (act) {
        CoverAct.Next -> R.drawable.ms_skip_next_fill.also { PlayerController.next() }
        CoverAct.Previous -> R.drawable.ms_skip_previous_fill.also { PlayerController.previous() }
        CoverAct.PlayPause -> (if (PlayerController.isPlaying) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill).also { PlayerController.toggle() }
        CoverAct.Favorite -> if (toggleFavorite(context, item)) R.drawable.ms_favorite_fill else R.drawable.ms_favorite
        CoverAct.Lyrics -> R.drawable.ms_lyrics.also { LyricsMode.open = !LyricsMode.open }
        CoverAct.FullLyrics -> R.drawable.ms_fullscreen.also { LyricsMode.full = true }
        CoverAct.UpNext -> R.drawable.ms_queue_music.also { showQueue = true }
        CoverAct.AddToPlaylist -> R.drawable.ms_playlist_add.also { adding = true }
        CoverAct.SleepTimer -> R.drawable.ms_bedtime.also { showTimer = true }
        CoverAct.Share -> R.drawable.ms_share.also { showShare = true }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenW = constraints.maxWidth.toFloat()
        val screenH = constraints.maxHeight
        var barBottom by remember { mutableIntStateOf(0) }
        var cardTop by remember { mutableIntStateOf(0) }
        var cardHeight by remember { mutableIntStateOf(0) }
        var aboveBottom by remember { mutableIntStateOf(0) }
        // Where the panes are with the lyrics closed: the big cover's place mustn't move as they open.
        var restCard by remember(screenW, screenH) { mutableIntStateOf(0) }
        var restAbove by remember(screenW, screenH) { mutableIntStateOf(0) }
        // Side by side in a wide window: the cover on the left and the controls on the right. With the
        // lyrics open, the controls slide under the cover and the lyrics get the right half. A phone
        // on its side is too short to stack them, so it does the same.
        val wide = LocalWide.current
        val across = wide || maxWidth > maxHeight && maxHeight < 500.dp && maxWidth >= 560.dp
        val cardW = if (wide) minOf(maxWidth * 0.4f, 560.dp) else if (across) maxWidth * 0.52f else 560.dp
        val card = with(density) { cardW.toPx() }
        val side = with(density) { (if (across && !wide) 16.dp else 28.dp).toPx() }
        val air = with(density) { 20.dp.toPx() }
        val measured = if (across) barBottom > 0 && cardHeight > 0 else barBottom > 0 && cardTop > barBottom
        val gap = with(density) { (if (across && !wide) 20.dp else 36.dp).toPx() }

        // What goes above the cover and below it, and whether it all fits.
        val navigation = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
        fun blocksOf(all: List<Block>) = all.filter(::inPane)
        val (over, under) = panes(layout, merged = across).let { blocksOf(it.first) to blocksOf(it.second) }
        val scale = settings.playerButtonSize
        val paneWidth = (minOf(cardW, maxWidth - 28.dp) - 32.dp).value
        fun tall(b: Block): Part {
            val text = density.fontScale
            val height = when (b.kind) {
                "title" -> maxOf((if (b.size == BlockSize.Small) 44f else if (b.size == BlockSize.Large) 64f else 56f) * text, 48f * scale)
                "seek" -> 44f + if (inline && small.isNotEmpty()) 40f * maxOf(1f, scale) else 20f * text
                "buttons" -> 48f * scale
                "controls" -> (paneWidth * 0.235f).coerceIn(60f, 80f) * controlScale(b.size) * scale
                "volume", "upnext" -> 56f
                "lyric" -> 52f * text
                "output" -> 60f
                "details" -> 36f * text
                else -> 80f
            } + 8f
            return Part(b.kind, height, if (b.kind == "controls") minOf(height, 64f) else height)
        }
        val room = with(density) { (screenH - barBottom).toDp() }.value - navigation.value - 14f -
            (if (across) 24f else 136f) - 32f * ((if (over.isEmpty()) 0 else 1) + (if (under.isEmpty()) 0 else 1))
        val fit = fitBlocks((over + under).map(::tall), room)
        // Too tall even squeezed: one pane, which scrolls.
        val above = if (fit.scroll) emptyList() else over.filter { it.kind !in fit.dropped }
        val below = (if (fit.scroll) over + under else under).filter { it.kind !in fit.dropped }
        val playerHasTop = !across && blocksOf(panes(playerLayout).first).isNotEmpty()

        // The cover's two places on the player: big in the middle, or small above the lyrics.
        val restTop = if (!playerHasTop) barBottom else maxOf(barBottom, if (restAbove > 0) restAbove else aboveBottom)
        val restBottom = if (across) 0 else if (restCard > 0) restCard else cardTop
        val large = coverBlock.size == BlockSize.Large
        val coverScale = if (coverBlock.size == BlockSize.Small) 0.7f else 1f
        val big = remember(screenW, screenH, barBottom, restTop, restBottom, across, wide, coverScale, large) {
            if (across) {
                val s = (minOf(screenH - barBottom - 2 * side, screenW - card - gap - 2 * side, with(density) { 720.dp.toPx() }) * coverScale).coerceAtLeast(1f)
                val x = (screenW - s - gap - card) / 2
                val y = (barBottom + screenH - s) / 2
                return@remember Rect(x, y, x + s, y + s)
            }
            val edge = if (large) with(density) { 14.dp.toPx() } else side
            val breathe = if (large) with(density) { 8.dp.toPx() } else air
            val most = with(density) { (if (large) 560.dp else 440.dp).toPx() }
            val s = (minOf(screenW - 2 * edge, restBottom - restTop - 2 * breathe, most) * coverScale).coerceAtLeast(1f)
            val y = (restTop + restBottom - s) / 2
            Rect((screenW - s) / 2, y, (screenW + s) / 2, y + s)
        }
        val smallScale = if (smallBlock.size == BlockSize.Small) 0.7f else if (smallBlock.size == BlockSize.Large) 1.35f else 1f
        val smallDp = (maxWidth * 0.44f).coerceAtMost(200.dp) * smallScale
        val smallPx = with(density) { smallDp.toPx() }
        val smallPlace = smallBlock.option(CoverPlace)
        // With no room under the bar beside the lyrics, or none asked for, there's no small cover.
        val smallShown = smallBlock.on && (!across || screenH - barBottom - cardHeight - air * 3 >= with(density) { 80.dp.toPx() })
        // The cover and the controls next to the lyrics, one above the other.
        val beside = remember(screenW, screenH, barBottom, cardHeight, across, smallScale) {
            val room = screenH - barBottom - cardHeight - air * 3
            val s = (minOf(room, card) * minOf(smallScale, 1f)).coerceAtLeast(1f)
            val x = maxOf(side, (screenW * 0.44f - card) / 2)
            val y = barBottom + air + (room - s) / 2
            Rect(x + (card - s) / 2, y, x + (card + s) / 2, y + s)
        }
        val queueRoom = (big.height - cardHeight - air).toInt().takeIf { wide && it > with(density) { 180.dp.toPx() } } ?: 0
        fun cardPlace(): IntOffset {
            val t = turn.value
            // Level with the cover's top; what's next goes under them, down to its bottom.
            val from = Offset(big.right + gap, if (queueRoom > 0) big.top else (barBottom + screenH - cardHeight) / 2f)
            val to = Offset(beside.center.x - card / 2, if (smallShown) beside.bottom + air else (barBottom + screenH - cardHeight) / 2f)
            return IntOffset(lerp(from.x, to.x, t).toInt(), lerp(from.y, to.y, t).toInt())
        }
        // Paused, the big cover steps back and its corners round off; playing, it springs forward.
        val step = animateFloatAsState(if (playing) 1f else 0.86f, motion.slowSpatialSpec(), label = "coverScale")
        val round = animateDpAsState(if (playing) 36.dp else 60.dp, motion.slowSpatialSpec(), label = "coverCorner")

        // Where it is right now: between those two, and the mini player's cover while opening.
        fun coverRect(): Rect {
            val shrink = big.width * (1f - step.value) / 2
            val front = Rect(big.left + shrink, big.top + shrink, big.right - shrink, big.bottom - shrink)
            val top = stage.coverTop() ?: (-smallPx * 1.5f)
            val left = when (smallPlace) {
                "left" -> side
                "right" -> screenW - side - smallPx
                else -> (screenW - smallPx) / 2
            }
            val header = if (across) beside else Rect(left, top + air, left + smallPx, top + air + smallPx)
            val open = lerp(front, header, turn.value)
            val from = sheet.miniCover
            return if (sheet.p >= 1f || from.width <= 0f) open else lerp(from, open, sheet.p)
        }
        fun cornerPx(): Float {
            // With the lyrics open it's small, and a square's corners stay square.
            val front = when (prefs.coverShape) {
                CoverShape.Rounded -> with(density) { round.value.rounded().toPx() }
                CoverShape.Circle -> coverRect().width / 2
                CoverShape.Square -> with(density) { 6.dp.rounded().toPx() }
            }
            val header = when (prefs.coverShape) {
                CoverShape.Rounded -> with(density) { 22.dp.rounded().toPx() }
                CoverShape.Circle -> coverRect().width / 2
                CoverShape.Square -> front
            }
            val open = lerp(front, header, turn.value.coerceIn(0f, 1f))
            return lerp(sheet.miniCover.width / 2, open, sheet.p)
        }
        // Where the free room begins: under the bar, or under the blocks that sit above the cover.
        val freeTop = if (above.isEmpty()) barBottom else maxOf(barBottom, aboveBottom)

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
                swipe = settings.coverSwipe, doubleTap = settings.coverDoubleTap, hold = settings.coverHold, onAct = ::perform,
                modifier = Modifier.graphicsLayer {
                    val r = coverRect()
                    val k = r.width / big.width
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = k
                    scaleY = k
                    translationX = r.left - big.left
                    translationY = r.top - big.top
                    // Slips away under the bar at the top as the lyrics carry it up.
                    val inView = if (!smallShown) 0f else if (across) 1f else ((r.bottom - freeTop) / (smallPx * 0.7f)).coerceIn(0f, 1f)
                    alpha = if (!measured) 0f else lerp(1f, inView, (turn.value * sheet.p).coerceIn(0f, 1f))
                },
                spin = { (sheet.miniSpin() % 360f).let { if (it > 180f) it - 360f else it } * (1f - sheet.stage(0f, 0.75f)) },
                corner = { cornerPx() / (coverRect().width / big.width).coerceAtLeast(0.01f) },
            ) {
                if (prefs.lyrics.onCover && !lyricsOpen && lineBlock.on && lineBlock.option(LinePlace) == "cover") {
                    LyricsMotion {
                        CoverLyric(
                            loader, prefs.lyrics,
                            Modifier.fillMaxWidth().graphicsLayer { alpha = (sheet.stage(0.7f, 1f) * (1f - turn.value * 2)).coerceIn(0f, 1f) },
                        )
                    }
                }
            }
            if (snow != null) CoverDrift(snow, { if (measured) coverRect() else null }, ::cornerPx, { sheet.stage(0.8f, 1f) })
            val lyricsShowing by remember { androidx.compose.runtime.derivedStateOf { turn.value > 0.01f } }
            if ((lyricsOpen || lyricsShowing) && measured) {
                // Beside the cover there's room for the glow to fade out well clear of the words.
                stage.side = if (wide) 68.dp else 36.dp
                val synced = lyricsLayout.blocks.first { it.kind == "synced" }
                // Sung from across the room: there's space for bigger words next to the cover.
                CompositionLocalProvider(LocalDensity provides if (wide) Density(density.density, density.fontScale * 1.3f) else density) {
                    LyricsMotion {
                        LyricsPane(
                            loader, prefs.lyrics, stage,
                            // While the phone turns, the screen has its new size before anything has its new place.
                            top = with(density) { freeTop.coerceAtLeast(0).toDp() },
                            // On their own side there's no cover above the first line, but it starts further down.
                            cover = if (across) with(density) { (screenH * 0.22f).toDp() } else if (smallShown) smallDp + 36.dp else 24.dp,
                            bottom = if (across) 0.dp else with(density) { (screenH - cardTop).coerceAtLeast(0).toDp() },
                            behindControls = clearControls || across || frost != null,
                            modifier = Modifier.fillMaxSize().padding(
                                start = if (across) with(density) { (beside.center.x + card / 2).toDp() } else 0.dp,
                            ).graphicsLayer {
                                val t = turn.value.coerceIn(0f, 1f)
                                alpha = t * sheet.stage(0.35f, 0.9f)
                                translationY = (1f - t) * 90.dp.toPx()
                            },
                            onPickFolder = onLyricsFolder,
                            findSynced = synced.on && synced.option(SyncedPlace) == "lyrics",
                        )
                    }
                }
            }
        }

        // ---- The glass ----
        CompositionLocalProvider(LocalLiquidGlass provides if (glass != null) behind else null) {
            TopBar(
                item, frost, sheet, onOpenAlbum, onQueue = { showQueue = true }.takeIf { queueRoom == 0 || lyricsOpen },
                settings = settings, onEdit = onEdit.takeIf { prefs.change != null },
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
                            if (clearControls) Modifier.glassOver(behind, rounded(38.dp), c.surfaceContainer, tintAlpha = 0.42f, blur = 12.dp, refraction = 24.dp, sheen = true)
                            else Modifier.frosted(frost, rounded(38.dp), c.surfaceContainer, plain = solidity, grain = frosty != null),
                        )
                        .clip(rounded(38.dp)),
                ) { QueueList(Modifier.padding(top = 18.dp), small = true) }
            }
            @Composable
            fun Modifier.pane(): Modifier = graphicsLayer { alpha = sheet.stage(0.06f, 0.45f) }
                .then(
                    when {
                        clearControls -> Modifier.glassOver(
                            behind, rounded(38.dp), c.surfaceContainer, tintAlpha = 0.42f, blur = 12.dp, refraction = 24.dp, sheen = true,
                        )
                        else -> Modifier.frosted(frost, rounded(38.dp), c.surfaceContainer, plain = solidity, grain = frosty != null)
                    },
                )
                .clip(rounded(38.dp))
                .animateContentSize(motion.defaultSpatialSpec())
                .padding(horizontal = 16.dp, vertical = 16.dp)

            @Composable
            fun ModeButton(button: PlayerButton) {
                if (button == PlayerButton.Shuffle) ShuffleButton(scale = scale, shape = settings.playerButtonShape)
                else RepeatButton(scale = scale, shape = settings.playerButtonShape)
            }

            @Composable
            fun Content(b: Block) {
                when (b.kind) {
                    "seek" -> SeekBlock(item, prefs.beat, prefs.wavy, if (inline) small else emptyList(), look)
                    "buttons" -> ButtonsRow(small, item, look)
                    "controls" -> PlaybackControls(
                        order = controlOrder, scale = scale * controlScale(b.size), shape = settings.playerButtonShape,
                        compact = fit.compact || b.size == BlockSize.Small,
                    )
                    "volume" -> VolumeBar(Modifier.fillMaxWidth())
                    "lyric" -> LyricsMotion { LineBlock(loader, prefs.lyrics) }
                    "synced" -> LyricsMotion { FindSyncedBlock(loader) }
                    "upnext" -> UpNextBlock { showQueue = true }
                    "output" -> PlayingOnBlock { showOutput = true }
                    "details" -> DetailsBlock(item)
                }
            }

            @Composable
            fun Blocks(blocks: List<Block>) {
                var before: String? = null
                for (b in blocks) {
                    val space = when {
                        before == null -> 0.dp
                        b.kind == "controls" && before == "seek" -> 6.dp
                        b.kind == "volume" && before == "controls" -> 8.dp
                        else -> 10.dp
                    }
                    before = b.kind
                    key(b.kind) {
                        Spacer(Modifier.height(if (fit.compact) space / 2 else space))
                        if (b.kind == "title") Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            val (first, last) = modeSides(settings.playerButtons)
                            val align = b.option(TitleAlign)
                            // With only one of the two, the middle stays the middle.
                            if (first != null) ModeButton(first) else if (last != null && align == "center") Spacer(Modifier.width(48.dp * scale))
                            SongTitle(
                                item, align, if (fit.compact) BlockSize.Small else b.size,
                                Modifier.weight(1f).padding(horizontal = 10.dp).travelsFrom(sheet) { sheet.miniTitle },
                            )
                            if (last != null) ModeButton(last) else if (first != null && align == "center") Spacer(Modifier.width(48.dp * scale))
                        } else Column(Modifier.appearsWith(sheet, 0.3f, 0.85f, rise = 28f), horizontalAlignment = Alignment.CenterHorizontally) { Content(b) }
                    }
                }
            }

            // Blocks above the cover, in a pane of their own under the bar.
            if (above.isNotEmpty()) Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, barBottom) }
                    .padding(start = 14.dp, end = 14.dp, top = 8.dp)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .onGloballyPositioned {
                        aboveBottom = it.positionIn(sheet).bottom.toInt()
                        if (!LyricsMode.open) restAbove = aboveBottom
                    }
                    .pane(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { Blocks(above) }

            Column(
                (if (across) Modifier.align(Alignment.TopStart).offset { cardPlace() }.width(cardW).onSizeChanged { cardHeight = it.height }
                else Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth())
                    .then(
                        if (!fit.scroll) Modifier
                        else Modifier.heightIn(max = with(density) { (screenH - barBottom).toDp() } - (if (across) 16.dp else navigation + 22.dp)),
                    )
                    .onGloballyPositioned {
                        cardTop = it.positionIn(sheet).top.toInt()
                        if (!LyricsMode.open) restCard = cardTop
                    }
                    // With nothing in it, there's no glass either.
                    .then(if (below.isEmpty()) Modifier else Modifier.pane()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (below.isEmpty()) Spacer(Modifier.height(1.dp))
                else if (fit.scroll) {
                    // The play controls stay put; the rest scrolls over them.
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                        Blocks(below.filter { it.kind != "controls" })
                    }
                    Blocks(below.filter { it.kind == "controls" })
                } else Blocks(below)
            }
        }
    }
    if (showQueue) QueueSheet(onDismiss = { showQueue = false })
    if (showTimer) SleepTimerSheet(onDismiss = { showTimer = false })
    if (showOutput) PlayOnSheet(onDismiss = { showOutput = false })
    if (showShare) ShareSheet(item, loader, prefs.lyrics.glow, onDismiss = { showShare = false })
    val change = prefs.change
    if (showEqualizer && change != null) ModalBottomSheet(onDismissRequest = { showEqualizer = false }) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding()) { equalizerPage(settings, change, null) }
    }
    if (adding) {
        val song = (rememberLibrary() as? LibraryState.Ready)?.songs?.firstOrNull { it.id == item.mediaId.toLongOrNull() }
        if (song != null) AddToPlaylist(song, onDismiss = { adding = false })
    }
}

private fun controlScale(size: BlockSize): Float = when (size) {
    BlockSize.Small -> 0.8f
    BlockSize.Normal -> 1f
    BlockSize.Large -> 1.25f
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
private fun TopBar(
    item: MediaItem,
    frost: Backdrop?,
    sheet: PlayerSheet,
    onOpenAlbum: (Long) -> Unit,
    onQueue: (() -> Unit)?,
    settings: AppSettings,
    onEdit: (() -> Unit)?,
    modifier: Modifier,
) {
    val haptics = rememberHaptics()
    val scale = settings.playerButtonSize
    val shape = settings.playerButtonShape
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
                    if (glass != null) Modifier.glassOver(glass, rounded(0.dp), c.surfaceContainer, tintAlpha = 0.34f, blur = 10.dp, refraction = 24.dp, highlight = Highlight(alpha = 0f))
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
            val lyricsOn = LyricsMode.open
            // As designed, each button its own way; otherwise all in the shape and size picked.
            val plain = shape == ButtonShape.Standard && scale == 1f

            @Composable
            fun Bar(icon: Int, label: String, filled: Boolean = false, onClick: () -> Unit) {
                val click = {
                    haptics.tap()
                    onClick()
                }
                val content = @Composable { Icon(painterResource(icon), label, Modifier.size(24.dp * scale)) }
                if (!plain) ShapedButton(
                    shape, 40.dp * scale, click,
                    fill = if (filled) c.secondaryContainer else c.surfaceContainerHighest.copy(alpha = 0.7f), icon = content,
                )
                else if (filled) FilledTonalIconButton(onClick = click, content = content)
                else IconButton(onClick = click, content = content)
            }

            Row(Modifier.align(Alignment.CenterStart), horizontalArrangement = Arrangement.spacedBy(if (lyricsOn) 6.dp else 14.dp)) {
                Bar(R.drawable.ms_keyboard_arrow_down, "Close player") { sheet.close() }
                if (onEdit != null) Bar(R.drawable.ms_edit, "Edit layout", onClick = onEdit)
            }
            // In the middle of the screen, with the same room on both sides: that of the buttons on the right. With
            // the lyrics open there's one more, and on a phone the title moves over for it.
            val roomy = LocalWide.current || windowed
            val move = MaterialTheme.motionScheme.defaultSpatialSpec<Dp>()
            // Bigger buttons take more of it.
            val grown = 40.dp * (scale - 1f).coerceAtLeast(0f) * (if (lyricsOn) 3 else 2)
            val atRight = (if (!lyricsOn) 112.dp else if (roomy) 174.dp else 166.dp) + grown
            val atLeft = (if (!lyricsOn) 112.dp else if (roomy) 174.dp else if (onEdit != null) 112.dp else 58.dp) + grown
            val right by animateDpAsState(atRight, move, label = "titleRight")
            val left by animateDpAsState(atLeft, move, label = "titleLeft")
            val across = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
            // On a small phone with the lyrics open there may be no room for it at all.
            if (windowed || minOf(across, 560.dp) - atLeft - atRight - 28.dp >= 64.dp) {
                Column(Modifier.fillMaxWidth().padding(start = left.coerceAtLeast(0.dp) + TitleBar.buttons, end = right.coerceAtLeast(0.dp)), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Now playing", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 1)
                    val album = item.mediaMetadata.albumTitle?.toString()
                    if (album != null) {
                        SlideSqueeze(album, { it }, PlayerController.direction) { name ->
                            AlbumName(
                                name,
                                MaterialTheme.typography.titleSmall,
                                Modifier
                                    .clip(rounded(8.dp))
                                    .clickable(enabled = item.albumId != null) { item.albumId?.let(onOpenAlbum) }
                                    .padding(horizontal = 6.dp),
                            )
                        }
                    }
                }
            }
            Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(if (lyricsOn && !roomy) 6.dp else 14.dp)) {
                AnimatedVisibility(lyricsOn, enter = fadeIn() + scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec()), exit = fadeOut() + scaleOut()) {
                    Bar(R.drawable.ms_fullscreen, "Full screen lyrics") { LyricsMode.full = true }
                }
                // Lyrics and Up next, in the order picked.
                for (choice in settings.playerButtons) when (choice.button) {
                    // Whatever's picked, there's a way back from the lyrics.
                    PlayerButton.Lyrics -> {
                        if (lyricsOn) Bar(R.drawable.ms_lyrics, "Hide lyrics", filled = true) { LyricsMode.open = false }
                        else if (choice.on) Bar(R.drawable.ms_lyrics, "Show lyrics") { LyricsMode.open = true }
                    }
                    PlayerButton.Queue -> {
                        if (choice.on && onQueue != null) Bar(R.drawable.ms_queue_music, "Up next", onClick = onQueue)
                    }
                    else -> Unit
                }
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

/** The one cover, wherever it is. While it's the big one, it can be swiped, double tapped and held (see [GestureAction]). */
@Composable
private fun CoverArt(
    item: MediaItem,
    big: Rect,
    drag: Animatable<Float, *>,
    enabled: Boolean,
    swipe: GestureAction,
    doubleTap: GestureAction,
    hold: GestureAction,
    /** Does it, and says which icon shows that it did. */
    onAct: (CoverAct) -> Int,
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
    val act by rememberUpdatedState(onAct)
    val swipes by rememberUpdatedState(swipe)
    val haptics = rememberHaptics()
    // What the last gesture did, popping up over the cover; counted, so doing it again pops again.
    var pop by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    fun did(what: CoverAct) {
        pop = act(what) to (pop?.second ?: 0) + 1
    }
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
            // Only listening for what's set, so a tap is never held up waiting for a second one.
            .then(
                if (doubleTap == GestureAction.None && hold == GestureAction.None) Modifier else Modifier.pointerInput(doubleTap, hold) {
                    detectTapGestures(
                        onDoubleTap = tapped(doubleTap)?.let { what ->
                            { _: Offset ->
                                if (canDrag) {
                                    haptics.tap()
                                    did(what)
                                }
                            }
                        },
                        onLongPress = tapped(hold)?.let { what ->
                            { _: Offset ->
                                if (canDrag) {
                                    haptics.hold()
                                    did(what)
                                }
                            }
                        },
                    )
                },
            )
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        swiped(swipes, slide.value, limit)?.let {
                            haptics.tap()
                            did(it)
                        }
                        scope.launch { slide.animateTo(0f, motion.defaultSpatialSpec()) }
                    },
                    onDragCancel = { scope.launch { slide.animateTo(0f, motion.defaultSpatialSpec()) } },
                ) { change, amount ->
                    if (!canDrag || swipes == GestureAction.None) return@detectHorizontalDragGestures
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
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(corner())
                    clip = true
                },
                androidx.compose.ui.graphics.RectangleShape,
                iconSize = 96.dp,
                full = remember(it.mediaId) { it.fullCover },
            )
        }
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                shape = androidx.compose.foundation.shape.RoundedCornerShape(corner())
                clip = true
            },
            contentAlignment = Alignment.BottomCenter,
        ) { over() }
        pop?.let { (icon, count) -> key(count) { CoverPop(icon, Modifier.align(Alignment.Center)) } }
    }
}

/** An icon that springs up over the cover and fades, to say a gesture was understood. */
@Composable
private fun CoverPop(icon: Int, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val grow = remember { Animatable(0.4f) }
    val seen = remember { Animatable(0f) }
    val spring = bouncy<Float>(0.5f, 420f)
    LaunchedEffect(Unit) {
        launch { grow.animateTo(1f, spring) }
        seen.animateTo(1f, tween(90))
        delay(420)
        seen.animateTo(0f, tween(220))
    }
    Box(
        modifier
            .graphicsLayer {
                scaleX = grow.value
                scaleY = grow.value
                alpha = seen.value
            }
            .size(96.dp)
            .background(c.primaryContainer.copy(alpha = 0.92f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), null, Modifier.size(48.dp), tint = c.onPrimaryContainer) }
}

private val MediaItem.fullCover: FullCover? get() = mediaId.toLongOrNull()?.let { FullCover(it, cover) }
