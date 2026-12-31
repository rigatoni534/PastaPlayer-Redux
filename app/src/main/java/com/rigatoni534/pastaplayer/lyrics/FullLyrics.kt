@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.lyrics

import android.content.ContentUris
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.media3.common.MediaItem
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.player.artist
import com.rigatoni534.pastaplayer.player.cover
import com.rigatoni534.pastaplayer.player.title
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playback.Pulse
import com.rigatoni534.pastaplayer.playback.PulseMap
import com.rigatoni534.pastaplayer.player.PlayerBackground
import com.rigatoni534.pastaplayer.player.rememberStageScheme
import com.rigatoni534.pastaplayer.ui.LocalLiquidGlass
import com.rigatoni534.pastaplayer.ui.WavySeekBar
import com.rigatoni534.pastaplayer.ui.WholeScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The lyrics with the whole screen to themselves (the phone on its side, a PC's window filling its
 * screen), one line at a time, as big as it goes. How a line looks and moves comes from the song: how
 * loud it is there, how hard the beat hits, how fast it's sung and what it says ([feelOf]). A tap (or
 * the mouse) shows the controls for a moment; back leaves. On the TV, OK plays and pauses, and any
 * other button of the remote shows what's on.
 */
@Composable
fun FullLyrics(playerOpen: Boolean, prefs: LyricsPrefs, onLyricsFolder: (String) -> Unit) {
    val item = PlayerController.current
    // Nothing to come back to once the player's gone.
    LaunchedEffect(playerOpen, item == null) { if (!playerOpen || item == null) LyricsMode.full = false }
    AnimatedVisibility(
        LyricsMode.full && item != null,
        enter = fadeIn(tween(380)) + scaleIn(tween(520), initialScale = 1.08f),
        exit = fadeOut(tween(260)),
    ) {
        val there = transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible
        SideEffect { LyricsMode.covering = there }
        DisposableEffect(Unit) { onDispose { LyricsMode.covering = false } }
        var last by remember { mutableStateOf(item) }
        SideEffect { if (item != null) last = item }
        (item ?: last)?.let { FullScreen(it, prefs, onLyricsFolder) }
    }
}

@Composable
private fun FullScreen(item: MediaItem, prefs: LyricsPrefs, onLyricsFolder: (String) -> Unit) {
    WholeScreen()
    BackHandler { LyricsMode.full = false }
    val scheme = rememberStageScheme(item.cover)
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, motionScheme = MaterialTheme.motionScheme) {
        CompositionLocalProvider(LocalContentColor provides Color.White, LocalLiquidGlass provides null) {
            // The controls stay for a moment after the last touch, or for as long as nothing's playing.
            var touched by remember { mutableIntStateOf(1) }
            var controls by remember { mutableStateOf(true) }
            var words by remember { mutableStateOf(true) }
            val playing = PlayerController.isPlaying
            LaunchedEffect(touched, playing, words) {
                if (!controls || !playing || !words) return@LaunchedEffect
                delay(2_600)
                controls = false
            }
            val remote = remember { FocusRequester() }
            if (Device.isTv) LaunchedEffect(Unit) { runCatching { remote.requestFocus() } }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFF060607))
                    .then(
                        if (!Device.isTv) Modifier else Modifier.focusRequester(remote).onPreviewKeyEvent {
                            if (it.type == KeyEventType.KeyDown && it.key != Key.Back) {
                                controls = true
                                touched++
                            }
                            false
                        },
                    )
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                // A mouse that's moved, or a finger on the controls.
                                if (e.type == PointerEventType.Move && e.changes.none { it.pressed } || controls && e.type == PointerEventType.Press) {
                                    controls = true
                                    touched++
                                }
                            }
                        }
                    }
                    .clickable(remember { MutableInteractionSource() }, indication = null) { if (Device.isTv) PlayerController.toggle() else controls = !controls || !words },
            ) {
                PlayerBackground(item.cover, playing)
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.34f)))
                AnimatedContent(
                    item, contentKey = { it.mediaId },
                    transitionSpec = { fadeIn(tween(500, delayMillis = 120)).togetherWith(fadeOut(tween(260))) },
                    label = "fullLyrics",
                ) { FullSong(it, prefs, current = it.mediaId == item.mediaId, onLyricsFolder) { synced -> words = synced } }
                AnimatedVisibility(controls || !words, Modifier.fillMaxSize().focusProperties { canFocus = !Device.isTv }, enter = fadeIn(tween(180)), exit = fadeOut(tween(420))) { Controls(item) }
            }
        }
    }
}

@Composable
private fun FullSong(item: MediaItem, prefs: LyricsPrefs, current: Boolean, onLyricsFolder: (String) -> Unit, onSynced: (Boolean) -> Unit) {
    val loader = rememberLyrics(item, prefs)
    val found = (loader.state as? LyricsState.Found)?.lyrics?.takeIf { it.synced }
    if (current) LaunchedEffect(found != null) { onSynced(found != null) }
    // The TV has nothing else to show here, so it goes back to the player.
    if (current && Device.isTv && found == null && loader.state !is LyricsState.Loading) LaunchedEffect(Unit) { LyricsMode.full = false }
    if (found == null || !prefs.effects) {
        // Still looking, nothing found, words without times, or the show's turned off: the usual lyrics, big.
        val density = LocalDensity.current
        // With a remote, it stays on the screen as a whole rather than going from line to line.
        Box(Modifier.fillMaxSize().then(if (Device.isTv) Modifier.focusProperties { onEnter = { cancelFocusChange() } }.focusGroup() else Modifier), contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * if (loader.state is LyricsState.Found) 1.3f else 1f)) {
                LyricsPane(
                    loader, prefs, remember { LyricsStage(side = if (Device.isTv || Device.isPc) 68.dp else 36.dp) }, top = 44.dp, cover = 0.dp, bottom = 64.dp, behindControls = true,
                    modifier = Modifier.widthIn(max = 860.dp).fillMaxSize(), onPickFolder = onLyricsFolder,
                )
            }
        }
        return
    }
    val playing = PlayerController.rememberFramePosition()
    // A song on its way out stays where it was, instead of following the next one.
    val position = remember(current) { if (current) playing else mutableLongStateOf(lastShown) }
    val synced = rememberCarbonara(loader, found, position)
    val context = LocalContext.current
    var pulse by remember { mutableStateOf(Pulse.known(item.mediaId)) }
    if (current) LaunchedEffect(Unit) {
        // Once the change of song has settled.
        if (pulse == null) delay(600)
        suspend fun feel(id: String) = id.toLongOrNull()?.let { Pulse.of(context, id, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it)) }
        pulse = pulse ?: feel(item.mediaId)
        val queue = PlayerController.queue
        queue.getOrNull(queue.indexOfFirst { it.index == PlayerController.currentIndex } + 1)?.item?.let { feel(it.mediaId) }
    }
    Words(item, synced, position, { pulse }, prefs, current)
}

/** Where the song was when it was last drawn, for one that's fading out. */
private var lastShown = 0L

@Composable
private fun Words(item: MediaItem, synced: CarbonaraLyrics, position: State<Long>, pulse: () -> PulseMap?, prefs: LyricsPrefs, current: Boolean) {
    val c = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val family = MaterialTheme.typography.displayLarge
    val note = painterResource(R.drawable.ms_music_note_fill)
    val density = LocalDensity.current
    // Clear of the camera, and the same on both sides, so the middle's the middle.
    val cut = WindowInsets.displayCutout.asPaddingValues()
    val way = LocalLayoutDirection.current
    val side = maxOf(cut.calculateStartPadding(way), cut.calculateEndPadding(way), 20.dp)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val stage = remember(synced, constraints, density, family, side, prefs) {
            Stage(
                synced, item.title, item.artist, measurer, family, density, note, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(),
                with(density) { side.toPx() }, prefs, script = signatureFont,
            )
        }
        // The cover, for the song's name to show it through. Read once, out of the way.
        val context = LocalContext.current
        val art by produceState<Art?>(null, item.mediaId, item.cover) {
            val size = if (Device.isTv) 1_024 else 1_440
            value = withContext(Dispatchers.Default) { stageCover(context, item.mediaId.toLongOrNull(), item.cover, size)?.let(::Art) }
        }
        SideEffect { stage.art = art }
        // The next line is made ready while this one's sung, so it's there when it's needed.
        val turn by remember(stage) { derivedStateOf { stage.turnAt(position.value) } }
        LaunchedEffect(stage, turn) {
            stage.prepare(turn)
            delay(60)
            stage.prepare(turn + 1)
        }
        val feltPulse = pulse()
        LaunchedEffect(stage, feltPulse) { stage.felt(feltPulse) }
        val shownLine by remember(stage) { derivedStateOf { stage.textAt(position.value) } }
        Canvas(Modifier.fillMaxSize().clearAndSetSemantics { contentDescription = shownLine }) {
            val t = position.value
            if (current) lastShown = t
            stage.draw(this, t, c.primary, c.tertiary)
        }
    }
}

/** Leaving, what's on, and playing it: over the edges of the screen, which darken for them. */
@Composable
private fun Controls(item: MediaItem) {
    val cut = WindowInsets.displayCutout.asPaddingValues()
    val way = LocalLayoutDirection.current
    // TVs may cut off the edges, and are worked with the remote, so there these only show how things are.
    val tv = Device.isTv
    val side = maxOf(cut.calculateStartPadding(way), cut.calculateEndPadding(way), if (tv) 36.dp else 12.dp)
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.62f), 0.3f to Color.Transparent, 0.68f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f)),
        ).padding(horizontal = side, vertical = if (tv) 27.dp else 8.dp),
    ) {
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.artist, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!tv) IconButton(onClick = { LyricsMode.full = false }) { Icon(painterResource(R.drawable.ms_fullscreen_exit), "Leave full screen") }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 900.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!tv) IconButton(onClick = { PlayerController.previous() }) { Icon(painterResource(R.drawable.ms_skip_previous_fill), "Previous") }
            val playing = PlayerController.isPlaying
            IconButton(onClick = { PlayerController.toggle() }, modifier = Modifier.size(56.dp)) {
                Icon(painterResource(if (playing) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill), if (playing) "Pause" else "Play", Modifier.size(38.dp))
            }
            if (!tv) IconButton(onClick = { PlayerController.next() }) { Icon(painterResource(R.drawable.ms_skip_next_fill), "Next") }
            val position by PlayerController.rememberPosition()
            val duration = PlayerController.duration.coerceAtLeast(1L)
            var dragging by remember { mutableStateOf<Float?>(null) }
            WavySeekBar(
                dragging ?: (position.toFloat() / duration).coerceIn(0f, 1f), playing && dragging == null,
                onDrag = { dragging = it },
                onSeek = {
                    PlayerController.seekTo((it * duration).toLong())
                    dragging = null
                },
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                track = Color.White.copy(alpha = 0.24f),
            )
        }
    }
}
