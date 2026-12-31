@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.lyrics

import com.rigatoni534.pastaplayer.ui.rounded
import android.content.ContentUris
import android.provider.MediaStore
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import android.os.Build
import androidx.compose.animation.AnimatedContent
import kotlin.math.sqrt
import kotlin.math.pow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.Stable
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.width
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.settings.LyricsAlign
import com.rigatoni534.pastaplayer.settings.LyricsWordStyle
import com.rigatoni534.pastaplayer.ui.HapticPrefs
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.theme.SystemFontFamily
import com.rigatoni534.pastaplayer.ui.theme.SystemFontName
import com.rigatoni534.pastaplayer.ui.theme.rememberGoogleFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** How lyrics look, from settings. */
data class LyricsPrefs(
    val online: Boolean = false,
    val blur: Boolean = true,
    val glow: Boolean = true,
    val size: Float = 1f,
    /** The lyrics folder the user picked (a document tree URI), if any. */
    val folder: String? = null,
    /** Show the line being sung over the cover while the lyrics are closed. */
    val onCover: Boolean = true,
    /** Listen to the song to find when its words are sung. */
    val listen: Boolean = true,
    /** The show in full screen: posters, scenery and sparks. */
    val effects: Boolean = true,
    /** Where lines sit; [LyricsAlign.Start] keeps a second singer's on the right. */
    val align: LyricsAlign = LyricsAlign.Start,
    /** Space between lines (multiplier). */
    val spacing: Float = 1f,
    /** A Google Fonts family or "System font"; null for the app's. */
    val font: String? = null,
    /** 100 to 900; null for bold. */
    val weight: Int? = null,
    val wordStyle: LyricsWordStyle = LyricsWordStyle.Fill,
    /** Colours (ARGB) of sung words, words to come and backing vocals; null for the usual. */
    val sungColor: Int? = null,
    val upcomingColor: Int? = null,
    val backingColor: Int? = null,
)

/** Whether the player shows lyrics instead of the cover. Kept while the player is closed. */
object LyricsMode {
    var open by mutableStateOf(false)

    /** Whether they have the whole screen. */
    var full by mutableStateOf(false)

    /** They cover everything, so the player underneath needn't be there. */
    var covering by mutableStateOf(false)
        internal set
}

/** Lines are shown this much early, so they're on screen as the singer starts them. */
internal const val LeadMs = 180L

/** The lyrics of the song that's on, as the player shows them (over the cover, or in full). */
@Stable
class LyricsLoader internal constructor(val item: MediaItem) {
    var state by mutableStateOf<LyricsState>(LyricsRepository.cached(item)?.let { LyricsState.Found(it) } ?: LyricsState.Loading)
        internal set
    var searching by mutableStateOf(false)
        internal set

    /** What Carbonara-Sync heard in the song, once it's listened. */
    var heard by mutableStateOf<Performance?>(null)
        internal set

    fun search() {
        searching = true
    }

    /** How looking for synced lyrics (when these aren't) is going. */
    enum class Hunt { Idle, Looking, None, Error }
    var hunt by mutableStateOf(Hunt.Idle)
        internal set

    fun findSynced() {
        hunt = Hunt.Looking
    }
}

/** Finds the lyrics for [item], and keeps up when better ones turn up. */
@Composable
fun rememberLyrics(item: MediaItem, prefs: LyricsPrefs): LyricsLoader {
    val context = LocalContext.current
    val key = item.mediaId
    val loader = remember(key) { LyricsLoader(item) }
    // The player read the song's tags too: if it found lyrics we didn't, show them.
    val arrivals = LyricsRepository.arrivals
    LaunchedEffect(key, arrivals) {
        val now = loader.state
        if (now !is LyricsState.Found || !now.lyrics.synced) {
            LyricsRepository.cached(item)?.let { if (it.synced || now !is LyricsState.Found) loader.state = LyricsState.Found(it) }
        }
    }
    LaunchedEffect(key, prefs.online, prefs.folder) {
        if (loader.state !is LyricsState.Found) loader.state = LyricsRepository.load(context, item, prefs.online, prefs.folder)
    }
    LaunchedEffect(loader, loader.searching) {
        if (loader.searching) {
            loader.state = LyricsRepository.search(context, item)
            loader.searching = false
        }
    }
    LaunchedEffect(loader, loader.hunt) {
        if (loader.hunt != LyricsLoader.Hunt.Looking) return@LaunchedEffect
        loader.hunt = when (LyricsRepository.findSynced(context, item)) {
            LyricsRepository.Sought.Found -> {
                LyricsRepository.cached(item)?.let { loader.state = LyricsState.Found(it) }
                LyricsLoader.Hunt.Idle
            }
            LyricsRepository.Sought.None -> LyricsLoader.Hunt.None
            LyricsRepository.Sought.Error -> LyricsLoader.Hunt.Error
        }
    }
    if (prefs.listen) {
        val found = (loader.state as? LyricsState.Found)?.lyrics
        val length = PlayerController.duration
        LaunchedEffect(loader, found, length > 0) {
            if (found == null || !found.synced || length <= 0) return@LaunchedEffect
            // Straight away if it's been heard before; otherwise once the song change has settled.
            val before = CarbonaraEar.recall(context, item.mediaId, found)
            if (before != null) loader.heard = before
            CarbonaraEar.remember(context)
            if (before == null || CarbonaraEar.outgrown(before)) {
                delay(1_200)
                loader.heard = listenTo(context, item, found, length)
            }
            // Then the next song, so it's ready when it comes.
            val queue = PlayerController.queue
            val next = queue.getOrNull(queue.indexOfFirst { it.index == PlayerController.currentIndex } + 1)?.item ?: return@LaunchedEffect
            val ahead = (LyricsRepository.load(context, next, online = false, prefs.folder) as? LyricsState.Found)?.lyrics
            val nextLength = next.mediaMetadata.durationMs ?: 0L
            if (ahead != null && nextLength > 0) listenTo(context, next, ahead, nextLength)
        }
    } else SideEffect { loader.heard = null }
    return loader
}

internal suspend fun listenTo(context: android.content.Context, item: MediaItem, lyrics: Lyrics, durationMs: Long): Performance? {
    val id = item.mediaId.toLongOrNull() ?: return null
    return CarbonaraEar.listen(context, item.mediaId, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id), lyrics, durationMs)
}

/** Synced lyrics ready to show: notes filling the end, when every word is sung, and who sings what. */
@Stable
class CarbonaraLyrics(val lyrics: Lyrics, durationMs: Long, val heard: Performance? = null) {
    val timing: CarbonaraSync
    val full: Lyrics

    init {
        val whole = lyrics.withOutro(durationMs)
        timing = CarbonaraSync(whole.lines, heard) { whole.endOf(it, durationMs) }
        full = if (heard == null) whole else whole.copy(lines = whole.lines.mapIndexed { i, l -> l.copy(startMs = timing.startOf(i)) })
    }

    val chorus: BooleanArray = chorus(full.lines)

    /** Two singers: the second one's lines go on the right. */
    val duet: Boolean = full.lines.any { it.second } && full.lines.any { !it.second && !it.isBreak }

    /** Words light up this much early: hardly, when their times are real, or some more to be safe when they're worked out. */
    val wordLead: Long = if (heard != null || full.lines.any { it.words.isNotEmpty() }) 50L else LeadMs

    /** How strong the singer is at [ms]. Without having listened, always middling. */
    fun power(ms: Long): Float = heard?.loudness(ms) ?: 0.6f
}

@Composable
fun rememberCarbonara(loader: LyricsLoader, lyrics: Lyrics, position: State<Long>): CarbonaraLyrics {
    val duration = PlayerController.duration
    val heard = loader.heard
    var shown by remember(lyrics, duration) {
        mutableStateOf(CarbonaraLyrics(lyrics, duration, CarbonaraEar.cached(loader.item.mediaId, lyrics).takeIf { heard != null }))
    }
    LaunchedEffect(shown.lyrics, duration, heard) {
        if (shown.heard === heard) return@LaunchedEffect
        val better = withContext(Dispatchers.Default) { CarbonaraLyrics(lyrics, duration, heard) }
        // Not in the middle of a line: that would make its words jump. With the next one.
        val now = shown.full
        if (PlayerController.isPlaying) withTimeoutOrNull(10_000) {
            val line = now.indexAt(position.value + LeadMs)
            snapshotFlow { now.indexAt(position.value + LeadMs) }.first { it != line }
        }
        shown = better
    }
    return shown
}

/**
 * How the lyrics move. When the next line comes the whole list jumps to its new place at once, and
 * every line is put back where it was and springs over from there: lines further down on softer
 * springs, so the list flows up like cloth instead of moving as a block. Lines keep their speed when
 * the next move comes early, so fast songs stay smooth.
 */
@Stable
internal class LyricMotion {
    private var pos = FloatArray(64)
    private var vel = FloatArray(64)
    private var from = 0
    private var tick by mutableLongStateOf(0L)
    var moving by mutableStateOf(false)
        private set

    fun offset(index: Int): Float {
        if (tick < 0) return 0f // read, so whoever draws with this follows along
        return pos.getOrElse(index) { 0f }
    }

    /** The list has just moved up by [shift] pixels, for item [to]. */
    fun shift(shift: Float, to: Int, count: Int) {
        if (count > pos.size) {
            pos = pos.copyOf(count + 16)
            vel = vel.copyOf(count + 16)
        }
        from = to
        for (i in 0 until minOf(count, pos.size)) pos[i] += shift
        tick++
        moving = true
    }

    /** Everything where it belongs, at once: for when nothing should move. */
    fun still() {
        if (!moving) return
        pos.fill(0f)
        vel.fill(0f)
        tick++
        moving = false
    }

    fun nudge(index: Int, by: Float) {
        pos[index] = by
        vel[index] = 0f
        tick++
        moving = true
    }

    /** Runs the springs for as long as anything's moving. */
    suspend fun run() {
        var last = 0L
        while (moving) {
            withFrameNanos { t ->
                val dt = if (last == 0L) 1f / 120f else ((t - last) / 1e9f).coerceAtMost(0.05f)
                last = t
                var any = false
                val steps = kotlin.math.ceil(dt / 0.006f).toInt().coerceAtLeast(1)
                val h = dt / steps
                for (i in pos.indices) {
                    if (pos[i] == 0f && vel[i] == 0f) continue
                    val lane = (i - from).coerceIn(-1, 9)
                    val k = 190f * 0.86f.pow(lane)
                    val c = 2f * 0.88f * sqrt(k)
                    repeat(steps) {
                        vel[i] += (-k * pos[i] - c * vel[i]) * h
                        pos[i] += vel[i] * h
                    }
                    if (abs(pos[i]) < 0.3f && abs(vel[i]) < 4f) {
                        pos[i] = 0f
                        vel[i] = 0f
                    } else any = true
                }
                tick++
                moving = any
            }
        }
    }
}

/** Where the lyrics sit on the player: the room for the cover above them, and how far that's scrolled. */
@Stable
class LyricsStage(side: Dp = 36.dp) {
    /**
     * The room at each side of the words, over which their glow fades away. A glow that reaches the edge
     * of the list is cut off there in a straight line, so give it more where there's more to give.
     */
    var side by mutableStateOf(side)
    internal val list = LazyListState()
    internal val motion = LyricMotion()
    internal var topPx = 0f

    /** Whether the first item (the cover's place) is a list item, or it just stays at the top. */
    internal var scrolls by mutableStateOf(false)

    /** The song has just come on: the cover's place drops in from above. */
    fun arrive() = motion.nudge(0, -900f)

    /** How far down the cover's place is, or null when it has scrolled away. */
    fun coverTop(): Float? {
        if (!scrolls) return topPx + motion.offset(0)
        val first = list.layoutInfo.visibleItemsInfo.firstOrNull() ?: return topPx
        return if (first.index == 0) topPx + first.offset + motion.offset(0) else null
    }
}

/**
 * The lyrics, filling the whole player: under the bar at the top, and on behind the controls. The
 * list starts [top] down, with [cover] of room for the album's cover before the first line; [bottom]
 * is how much of the screen the controls cover.
 */
@Composable
fun LyricsPane(
    loader: LyricsLoader,
    prefs: LyricsPrefs,
    stage: LyricsStage,
    top: Dp,
    cover: Dp,
    bottom: Dp,
    behindControls: Boolean,
    modifier: Modifier = Modifier,
    onPickFolder: (String) -> Unit = {},
    /** Offer to find synced lyrics, above words that aren't. */
    findSynced: Boolean = true,
) {
    val context = LocalContext.current
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            LyricsFolder.keep(context, uri)
            onPickFolder(uri.toString())
        }
    }
    val density = LocalDensity.current
    stage.topPx = with(density) { top.toPx() }
    LaunchedEffect(stage, stage.motion.moving) { stage.motion.run() }
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = loader to (if (loader.searching) LyricsState.Loading else loader.state),
        contentKey = { it.first.item.mediaId to it.second::class },
        transitionSpec = {
            (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.94f))
                .togetherWith(fadeOut(motion.fastEffectsSpec()))
        },
        modifier = modifier,
        label = "lyricsState",
    ) { (from, s) ->
        // A song on its way out keeps a list of its own, so it doesn't fight over the new one's.
        val here = if (from === loader) stage else remember { LyricsStage(stage.side) }
        val listed = s is LyricsState.Found
        if (from === loader) SideEffect { stage.scrolls = listed }
        val message = Modifier.padding(top = top + cover, bottom = bottom)
        when (s) {
            LyricsState.Loading -> LyricsMessage(
                icon = null,
                title = if (loader.searching) "Searching LRCLIB…" else "Looking for lyrics…",
                body = null,
                modifier = message,
            )
            is LyricsState.Missing -> LyricsMessage(
                icon = R.drawable.ms_lyrics,
                title = if (s.error) "Couldn't reach LRCLIB" else "No lyrics for this song",
                body = when {
                    s.error -> "Check your connection and try again."
                    prefs.folder == null && Device.isPc ->
                        "There's nothing in the song file or next to it. Choose a folder if your .lrc files are somewhere else. LRCLIB, a free lyrics library, might have them too."
                    prefs.folder == null ->
                        "Got .lrc files? Android doesn't let music apps see them on their own: choose the folder they're in " +
                            "(like Music) and PastaPlayer will find them. LRCLIB, a free lyrics library, might have them too."
                    s.searched -> "Nothing in the file or your lyrics folder, and LRCLIB doesn't have them either."
                    else -> "Nothing in the song file or your lyrics folder. LRCLIB, a free lyrics library, might have them."
                },
                action = if (!s.searched || s.error) ("Search online" to { loader.search() }) else null,
                secondary = if (prefs.folder == null) ("Choose lyrics folder" to { pickFolder.launch(LyricsFolder.musicFolder) }) else null,
                modifier = message,
            )
            is LyricsState.Found ->
                if (s.lyrics.synced) {
                    val position = PlayerController.rememberFramePosition()
                    SyncedLyrics(rememberCarbonara(from, s.lyrics, position), prefs, position, here, top, cover, bottom, behindControls, Modifier.fillMaxSize())
                } else PlainLyrics(from, s.lyrics, prefs, here, top, cover, bottom, behindControls, findSynced, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun LyricsMessage(
    icon: Int?,
    title: String,
    body: String?,
    action: Pair<String, () -> Unit>? = null,
    secondary: Pair<String, () -> Unit>? = null,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (icon == null) LoadingIndicator(Modifier.size(56.dp))
        else Box(
            Modifier.size(72.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(c.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(icon), null, Modifier.size(32.dp), tint = c.onSecondaryContainer) }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (body != null) {
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (action != null || secondary != null) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (secondary != null) FilledTonalButton(onClick = secondary.second) { Text(secondary.first) }
                if (action != null) {
                    if (secondary == null) FilledTonalButton(onClick = action.second) { Text(action.first) }
                    else TextButton(onClick = action.second) { Text(action.first) }
                }
            }
        }
    }
}

/**
 * Fades the lyrics out at the top, and at the bottom: right at the screen's edge when they carry on
 * behind glass controls, or just above the controls when those are solid.
 */
private fun Modifier.edgeFade(top: Dp, bottom: Dp, behindControls: Boolean, side: Dp) = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val h = size.height.coerceAtLeast(1f)
        val t = (top.toPx() / h).coerceIn(0f, 0.4f)
        val end = if (behindControls) 1f else (1f - bottom.toPx() / h).coerceIn(0.5f, 1f)
        val soft = 56.dp.toPx() / h
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent, t * 0.45f to Color.Transparent, t to Color.Black,
                (end - soft).coerceAtLeast(t) to Color.Black, end to Color.Transparent, 1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
        // Away to nothing at the sides too, easing in and out so there's no line where the fade starts or ends.
        val s = (side.toPx() / size.width.coerceAtLeast(1f)).coerceIn(0f, 0.5f)
        val rise = listOf(0f to 0f, 0.25f to 0.16f, 0.5f to 0.5f, 0.75f to 0.84f, 1f to 1f)
        val stops = rise.map { (at, a) -> at * s to Color.Black.copy(alpha = a) } + rise.asReversed().map { (at, a) -> 1f - at * s to Color.Black.copy(alpha = a) }
        drawRect(Brush.horizontalGradient(*stops.toTypedArray()), blendMode = BlendMode.DstIn)
    }

private fun lyricStyle(base: TextStyle, size: Float, prefs: LyricsPrefs, family: FontFamily?) = base.copy(
    fontSize = base.fontSize * size,
    // Lines that wrap open up a little with the space between lines.
    lineHeight = base.lineHeight * (size * (1f + (prefs.spacing - 1f) * 0.2f)),
    fontWeight = FontWeight(prefs.weight?.coerceIn(100, 900) ?: 700),
    fontFamily = family ?: base.fontFamily,
)

/** The lyrics' own font, or null for the app's. */
@Composable
private fun lyricsFamily(prefs: LyricsPrefs): FontFamily? = when (val name = prefs.font) {
    null -> null
    SystemFontName -> SystemFontFamily ?: FontFamily.Default
    else -> rememberGoogleFont(name)
}

/**
 * Carbonara-Sync. The line being sung is big and bright and fills in word by word, each for as
 * long as it takes to sing; the others shrink back, dim and blur the further away they are. The
 * album's cover sits above the first line and leaves the screen over the first few lines. Scroll to
 * look around (everything sharpens), tap a line to jump to it.
 */
@Composable
fun SyncedLyrics(
    synced: CarbonaraLyrics,
    prefs: LyricsPrefs,
    position: State<Long>,
    stage: LyricsStage,
    top: Dp,
    cover: Dp,
    bottom: Dp,
    behindControls: Boolean,
    modifier: Modifier = Modifier,
    /** Say where the lyrics are from, after the last of them. */
    sourced: Boolean = true,
    /** A line was tapped: by default the song jumps to it. */
    onLine: (Long) -> Unit = { PlayerController.seekTo(it) },
) {
    val lyrics = synced.full
    val lines = lyrics.lines
    val active by remember(lyrics) { derivedStateOf { lyrics.indexAt(position.value + LeadMs) } }
    val list = stage.list
    // A little buzz on every word, if that's been asked for.
    if (sourced && HapticPrefs.lyrics && PlayerController.isPlaying) {
        val haptics = rememberHaptics()
        val word by remember(synced) {
            derivedStateOf {
                val i = active
                i to (if (i < 0 || lines[i].isBreak) 0 else synced.timing.words(i).count { it.startMs <= position.value + synced.wordLead })
            }
        }
        LaunchedEffect(word) { if (word.second > 0) haptics.beat() }
    }
    val dragged by list.interactionSource.collectIsDraggedAsState()
    // Browsing: the person is scrolling, or did a moment ago. Auto-scroll waits for them.
    var browsing by remember { mutableStateOf(false) }
    LaunchedEffect(dragged) {
        if (dragged) browsing = true
        else if (browsing) {
            delay(2_500)
            browsing = false
        }
    }
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val topPx = with(density) { top.toPx() }
        val coverPx = with(density) { cover.toPx() }
        // Where the line being sung settles: near the top of the space above the controls.
        val rest = topPx + (constraints.maxHeight - topPx - with(density) { bottom.toPx() }).coerceAtLeast(0f) * 0.24f
        // The first lines start under the cover, then each sits a bit higher, taking the cover along.
        fun anchor(index: Int): Float {
            val f = (index / 4f).coerceIn(0f, 1f)
            return (topPx + coverPx) + (rest - topPx - coverPx) * f * f * (3 - 2 * f)
        }
        LaunchedEffect(lyrics, topPx, coverPx, rest) {
            // Start on the current line.
            if (active > 0) {
                list.scrollToItem(active + 1)
                list.scrollBy(topPx - anchor(active))
            }
            snapshotFlow { active to browsing }.collect { (index, isBrowsing) ->
                if (index < 0 || isBrowsing) return@collect
                val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index + 1 }
                if (item == null) {
                    // Far away (after a jump in the song): go there, and glide in the last bit.
                    val down = index + 1 > list.firstVisibleItemIndex
                    list.scrollToItem(index + 1)
                    list.scrollBy(topPx - anchor(index))
                    stage.motion.shift((if (down) 0.4f else -0.4f) * constraints.maxHeight, index + 1, lines.size + 2)
                    return@collect
                }
                val moved = list.scrollBy(topPx + item.offset - anchor(index))
                if (abs(moved) >= 1f) stage.motion.shift(moved, index + 1, lines.size + 2)
            }
        }
        LazyColumn(
            state = list,
            // The words have 12 dp of their own inside the line, for the rest of the way.
            contentPadding = PaddingValues(start = stage.side - 12.dp, end = stage.side - 12.dp, top = top, bottom = maxHeight * 0.75f),
            modifier = Modifier.fillMaxSize().edgeFade(top, bottom, behindControls, stage.side),
        ) {
            item(key = "cover") { Spacer(Modifier.height(cover)) }
            itemsIndexed(lines, key = { i, _ -> i }) { i, line ->
                Box(Modifier.graphicsLayer { translationY = stage.motion.offset(i + 1) }) {
                    if (line.isBreak) {
                        BreakNotes(
                            active = i == active,
                            end = lyrics.endOf(i, PlayerController.duration),
                            position = position,
                        )
                    } else {
                        LyricLineText(
                            line = line,
                            index = i,
                            synced = synced,
                            chorus = synced.chorus[i],
                            second = synced.duet && line.second,
                            distance = i - active,
                            position = position,
                            prefs = prefs,
                            sharp = browsing,
                            onClick = {
                                onLine(line.startMs)
                                browsing = false
                            },
                        )
                    }
                }
            }
            if (sourced) item {
                Text(
                    lyrics.source.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = LocalContentColor.current.copy(alpha = 0.5f),
                    modifier = Modifier
                        .graphicsLayer { translationY = stage.motion.offset(lines.size + 1) }
                        .padding(horizontal = 12.dp, vertical = 24.dp),
                )
            }
        }
    }
}

@Composable
private fun LyricLineText(
    line: LyricLine,
    index: Int,
    synced: CarbonaraLyrics,
    chorus: Boolean,
    /** The second of two singers. */
    second: Boolean,
    distance: Int,
    position: State<Long>,
    prefs: LyricsPrefs,
    sharp: Boolean,
    onClick: () -> Unit,
) {
    val content = LocalContentColor.current
    val isActive = distance == 0
    val far = abs(distance)
    // Everything about a line eases from one state to the next on springs that carry over, so a line
    // coming in, being sung and going out is one movement.
    val soft = spring<Float>(dampingRatio = 1f, stiffness = 110f)
    val lit = animateFloatAsState(if (isActive) 1f else 0f, soft, label = "lineLit")
    val scale = animateFloatAsState(
        // The chorus comes a little bigger.
        if (isActive) (if (chorus) 1.03f else 1f) else 0.9f,
        if (isActive) spring(dampingRatio = 0.68f, stiffness = 170f) else soft,
        label = "lineScale",
    )
    val alpha = animateFloatAsState(
        when {
            isActive -> 1f
            sharp -> 0.6f
            distance < 0 -> 0.32f
            far == 1 -> 0.5f
            else -> max(0.18f, 0.5f - far * 0.08f)
        },
        soft,
        label = "lineAlpha",
    )
    val blurOn = prefs.blur && !sharp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    // Blurring a line again for every frame of the way is a lot for a TV; once does, while it fades.
    val blur = animateFloatAsState(if (blurOn && !isActive) min(far, 5) * 1.1f else 0f, if (Device.isTv) snap() else soft, label = "lineBlur")
    val family = lyricsFamily(prefs)
    val style = lyricStyle(MaterialTheme.typography.headlineSmall, prefs.size * 1.08f, prefs, family)
    val backStyle = lyricStyle(MaterialTheme.typography.titleMedium, prefs.size * 1.08f, prefs, family)
    // As designed, the second singer is across from the first.
    val align = when (prefs.align) {
        LyricsAlign.Start -> if (second) TextAlign.End else null
        LyricsAlign.Center -> TextAlign.Center
        LyricsAlign.End -> if (second) null else TextAlign.End
    }
    val sung = prefs.sungColor?.let { Color(it) }
    val upcoming = prefs.upcomingColor?.let { Color(it) }
    val backing = prefs.backingColor?.let { Color(it) }
    val press = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp * prefs.spacing)
            .clickable(press, indication = null, onClick = onClick)
            // Only a change of size: anything more would cut the glow off at the line's edges.
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                transformOrigin = TransformOrigin(if (align == TextAlign.End) 1f else if (align == TextAlign.Center) 0.5f else 0f, 0.5f)
            },
    ) {
        // The ripple keeps to the line; the glow doesn't.
        Box(Modifier.matchParentSize().clip(rounded(20.dp)).indication(press, LocalIndication.current))
        val vocals = synced.timing.vocals[index]
        val behind = synced.timing.backing(index)
        // Backing vocals often carry on after the next line has started: they stay lit until they're done.
        val still by remember(synced, index) {
            derivedStateOf { behind.isNotEmpty() && position.value in behind.first().startMs - 100..behind.last().endMs + 150 }
        }
        val backLit = animateFloatAsState(if (isActive || (still && distance in -2..0)) 1f else 0f, soft, label = "backingLit")
        val glow = if (prefs.glow) MaterialTheme.colorScheme.primary else null

        @Composable
        fun Part(back: Boolean) {
            val on = if (back) backLit else lit
            val done = (if (back) backing ?: sung else sung) ?: content
            CarbonaraLine(
                if (back) vocals.backing else vocals.lead,
                if (back) behind else synced.timing.words(index),
                now = { position.value + synced.wordLead },
                lit = { on.value },
                style = if (back) backStyle else style,
                // Lines still to come can have a colour of their own.
                color = if (distance > 0 && !back && upcoming != null) upcoming else done,
                sung = done,
                upcoming = upcoming,
                wordStyle = prefs.wordStyle,
                glow = glow,
                textAlign = align,
                fill = align != null,
                // Everyone knows the chorus.
                power = {
                    val p = (synced.power(position.value) * (if (chorus) 1.25f else 1f) + (if (chorus) 0.12f else 0f)).coerceAtMost(1.15f)
                    if (back) p * 0.5f else p
                },
                textLayer = {
                    // Always a layer of its own: turning into one as the line starts to blur leaves it out for a frame.
                    compositingStrategy = CompositingStrategy.Offscreen
                    val up = if (back) (on.value - lit.value).coerceIn(0f, 1f) else 0f
                    this.alpha = (alpha.value + (1f - alpha.value) * up).coerceIn(0f, 1f) * (if (back) 0.85f else 1f)
                    val r = blur.value.dp.toPx() * (1f - up)
                    renderEffect = if (r > 0.5f) BlurEffect(r, r, TileMode.Decal) else null
                },
                padding = PaddingValues(horizontal = 12.dp, vertical = (if (back) 4.dp else 10.dp) * prefs.spacing),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Column {
            // Where they're written: before the singer's words, or under them.
            val first = vocals.after.firstOrNull() == 0
            if (behind.isNotEmpty() && first) Part(back = true)
            if (vocals.lead.isNotEmpty()) Part(back = false)
            if (behind.isNotEmpty() && !first) Part(back = true)
        }
    }
}

/**
 * The line being sung, over the bottom of the album's cover (while the lyrics themselves are
 * closed). One line rises out as the next rises in. Nothing shows between lines, or for songs
 * without synced lyrics.
 */
@Composable
fun CoverLyric(loader: LyricsLoader, prefs: LyricsPrefs, modifier: Modifier = Modifier) {
    val found = (loader.state as? LyricsState.Found)?.lyrics?.takeIf { it.synced } ?: return
    val position = PlayerController.rememberFramePosition()
    val synced = rememberCarbonara(loader, found, position)
    val active by remember(synced) { derivedStateOf { synced.full.indexAt(position.value + LeadMs) } }
    val shown = active.takeIf { it >= 0 && !synced.full.lines[it].isBreak }
    val scrim by animateFloatAsState(if (shown != null) 1f else 0f, spring(stiffness = 90f), label = "coverScrim")
    Box(
        modifier.drawBehind {
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f * scrim.coerceIn(0f, 1f)))))
        },
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedContent(
            shown?.let { synced to it },
            contentKey = { it?.second },
            transitionSpec = {
                (slideInVertically(spring(0.8f, 200f)) { it / 2 } + fadeIn(tween(260)))
                    .togetherWith(slideOutVertically(spring(1f, 200f)) { -it / 2 } + fadeOut(tween(200)))
                    .using(SizeTransform(clip = false))
            },
            contentAlignment = Alignment.BottomCenter,
            label = "coverLyric",
        ) { at ->
            if (at == null) Spacer(Modifier.fillMaxWidth())
            else {
                val (from, i) = at
                val v = from.timing.vocals[i]
                Column(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val family = lyricsFamily(prefs)
                    for (back in if (v.after.firstOrNull() == 0) listOf(true, false) else listOf(false, true)) {
                        val text = if (back) v.backing else v.lead
                        if (text.isNotEmpty()) CarbonaraLine(
                            text, if (back) from.timing.backing(i) else from.timing.words(i),
                            now = { position.value + from.wordLead },
                            lit = { 1f },
                            style = lyricStyle(if (back) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge, prefs.size.coerceAtMost(1.2f), prefs, family),
                            wordStyle = prefs.wordStyle,
                            color = if (back) Color.White.copy(alpha = 0.85f) else Color.White,
                            glow = null, // Glow is only for the lyrics view itself.
                            maxLines = if (back) 1 else 3,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** The line being sung, on its own: for a player that shows it away from the cover. Empty between lines. */
@Composable
internal fun LineBlock(loader: LyricsLoader, prefs: LyricsPrefs, modifier: Modifier = Modifier) {
    val found = (loader.state as? LyricsState.Found)?.lyrics?.takeIf { it.synced }
    val family = lyricsFamily(prefs)
    val style = lyricStyle(MaterialTheme.typography.titleMedium, 1f, prefs, family)
    var text = ""
    if (found != null) {
        val position = PlayerController.rememberPosition()
        val active by remember(found) { derivedStateOf { found.indexAt(position.value + LeadMs) } }
        text = found.lines.getOrNull(active)?.text.orEmpty()
    }
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        text,
        transitionSpec = {
            (slideInVertically(motion.defaultSpatialSpec()) { it / 2 } + fadeIn(motion.defaultEffectsSpec()))
                .togetherWith(slideOutVertically(motion.defaultSpatialSpec()) { -it / 2 } + fadeOut(motion.fastEffectsSpec()))
        },
        modifier = modifier.fillMaxWidth(),
        label = "lineBlock",
    ) { line ->
        // Always as tall as two lines, so the controls don't move with the words.
        Text(line, style = style, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
    }
}

/** The "Find synced lyrics" button, for a player that shows it with its controls. Nothing when the lyrics need none. */
@Composable
internal fun FindSyncedBlock(loader: LyricsLoader, modifier: Modifier = Modifier) {
    val found = (loader.state as? LyricsState.Found)?.lyrics ?: return
    if (!found.synced) FindSynced(loader, MaterialTheme.colorScheme.onSurfaceVariant, modifier)
}

/**
 * Three music notes for an instrumental gap. A wave sweeps across them, round and round: the note it
 * reaches grows, sharpens and glows in the song's colour, while the other two stay smaller and
 * blurred. Just before the singing starts again, they all shrink back.
 */
@Composable
private fun BreakNotes(active: Boolean, end: Long, position: State<Long>) {
    val content = LocalContentColor.current
    val accent = MaterialTheme.colorScheme.primary
    // The notes always take up the same room, so nothing jumps as they come and go: they wait small
    // and faint, and grow when the singing stops.
    val live = animateFloatAsState(if (active) 1f else 0f, spring(dampingRatio = 0.85f, stiffness = 90f), label = "notesLive")
    Box {
        // 0 → 2 → 0: where the wave's crest is, at an even pace so that every note lasts the same (see noteNear). Slow and calm.
        val crest = if (active) rememberInfiniteTransition(label = "noteWave").animateFloat(
            0f, 2f, infiniteRepeatable(tween(NoteWaveMs, easing = LinearEasing), RepeatMode.Reverse), label = "crest",
        ) else remember { mutableFloatStateOf(0f) }
        val density = LocalDensity.current
        val maxBlur = with(density) { 3.dp.toPx() }
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(3) { n ->
                // How close the crest is to this note: 1 right on it, 0 a note or more away.
                fun near() = noteNear(crest.value, n)
                fun leaving(): Float {
                    val now = position.value + LeadMs
                    val away = if (active) ((end - now) / 700f).coerceIn(0f, 1f) else 0f
                    return 0.55f + 0.45f * minOf(away, live.value.coerceIn(0f, 1f))
                }
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    // The glow: the note itself again in the song's colour, blurred, behind the note on the crest.
                    // (Before Android 12 there's no blur, so a couple of bigger faint copies stand in for it.)
                    val halos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listOf(1.12f to 1f) else listOf(1.2f to 0.35f, 1.4f to 0.18f)
                    for ((grow, strength) in halos) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .graphicsLayer {
                                    val k = near()
                                    val s = (0.62f + 0.48f * k) * leaving() * grow
                                    scaleX = s
                                    scaleY = s
                                    alpha = k * k * strength * live.value.coerceIn(0f, 1f)
                                    translationY = -k * 3.dp.toPx()
                                    val r = 7.dp.toPx()
                                    renderEffect = BlurEffect(r, r, TileMode.Decal)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(painterResource(R.drawable.ms_music_note_fill), null, Modifier.size(26.dp), tint = accent)
                        }
                    }
                    Icon(
                        painterResource(R.drawable.ms_music_note_fill),
                        contentDescription = if (n == 0) "Instrumental" else null,
                        tint = androidx.compose.ui.graphics.lerp(content, accent, 0.25f),
                        modifier = Modifier
                            .size(26.dp)
                            .graphicsLayer {
                                val k = near()
                                val s = (0.62f + 0.48f * k) * leaving()
                                scaleX = s
                                scaleY = s
                                alpha = (0.45f + 0.55f * k) * (0.4f + 0.6f * live.value.coerceIn(0f, 1f))
                                // A little hop on the crest.
                                translationY = -k * 3.dp.toPx()
                                val r = (1f - k) * maxBlur
                                renderEffect = if (r > 0.3f) BlurEffect(r, r, TileMode.Decal) else null
                            },
                    )
                }
            }
        }
    }
}

/** Offers to look for a synced version of lyrics that aren't, and says how that went. */
@Composable
private fun FindSynced(loader: LyricsLoader, muted: Color, modifier: Modifier = Modifier) {
    // Already asked for this song (maybe by itself, if that's on): then there's nothing to offer.
    val hunt = if (loader.hunt == LyricsLoader.Hunt.Idle && LyricsRepository.knownUnsynced(loader.item)) LyricsLoader.Hunt.None else loader.hunt
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        hunt,
        transitionSpec = { fadeIn(motion.defaultEffectsSpec()).togetherWith(fadeOut(motion.fastEffectsSpec())) },
        modifier = modifier,
        label = "findSynced",
    ) { h ->
        when (h) {
            LyricsLoader.Hunt.Idle, LyricsLoader.Hunt.Error -> Column {
                Text(
                    if (h == LyricsLoader.Hunt.Error) "Couldn't reach LRCLIB. Check your connection."
                    else "LRCLIB, a free lyrics library, might have these synced to the song.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = muted,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                FilledTonalButton(onClick = { loader.findSynced() }) {
                    Icon(painterResource(R.drawable.ms_search), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (h == LyricsLoader.Hunt.Error) "Try again" else "Find synced lyrics")
                }
            }
            LyricsLoader.Hunt.Looking -> Row(verticalAlignment = Alignment.CenterVertically) {
                LoadingIndicator(Modifier.size(36.dp))
                Spacer(Modifier.width(8.dp))
                Text("Searching LRCLIB…", style = MaterialTheme.typography.bodyMedium, color = muted)
            }
            LyricsLoader.Hunt.None -> Text(
                "LRCLIB doesn't have these synced yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
            )
        }
    }
}

/** Lyrics without timings: just the words, to scroll through. */
@Composable
private fun PlainLyrics(loader: LyricsLoader, lyrics: Lyrics, prefs: LyricsPrefs, stage: LyricsStage, top: Dp, cover: Dp, bottom: Dp, behindControls: Boolean, findSynced: Boolean, modifier: Modifier = Modifier) {
    val style = lyricStyle(MaterialTheme.typography.titleLarge, prefs.size, prefs, lyricsFamily(prefs))
    val align = when (prefs.align) {
        LyricsAlign.Start -> TextAlign.Start
        LyricsAlign.Center -> TextAlign.Center
        LyricsAlign.End -> TextAlign.End
    }
    val muted = LocalContentColor.current.copy(alpha = 0.6f)
    LazyColumn(
        state = stage.list,
        modifier = modifier.edgeFade(top, bottom, behindControls, stage.side),
        contentPadding = PaddingValues(start = stage.side, end = stage.side, top = top, bottom = bottom + 32.dp),
    ) {
        item(key = "cover") { Spacer(Modifier.height(cover)) }
        item {
            Text(
                "Not synced · ${lyrics.source.label}",
                style = MaterialTheme.typography.labelMedium,
                color = muted,
            )
            if (findSynced) FindSynced(loader, muted, Modifier.padding(top = 8.dp, bottom = 20.dp))
            else Spacer(Modifier.height(20.dp))
        }
        itemsIndexed(lyrics.lines) { _, line ->
            if (line.isBreak) Spacer(Modifier.height(20.dp))
            else Text(line.text, style = style, textAlign = align, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp * prefs.spacing))
        }
    }
}
