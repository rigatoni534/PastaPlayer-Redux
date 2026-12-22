@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.lyrics

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.floor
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
)

/** Whether the player shows lyrics instead of the cover. Kept while the player is closed. */
object LyricsMode {
    var open by mutableStateOf(false)
}

/** Lines are shown this much early, so they're on screen as the singer starts them. */
private const val LeadMs = 180L

/** The lyrics for [item]: loading, then the words (synced or not), or a note that there are none. */
@Composable
fun LyricsPane(item: MediaItem, prefs: LyricsPrefs, modifier: Modifier = Modifier, onPickFolder: (String) -> Unit = {}) {
    val context = LocalContext.current
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            LyricsFolder.keep(context, uri)
            onPickFolder(uri.toString())
        }
    }
    val key = item.mediaId
    var state by remember(key) { mutableStateOf(LyricsRepository.cached(item)?.let { LyricsState.Found(it) } ?: LyricsState.Loading) }
    var searching by remember(key) { mutableStateOf(false) }
    // The player read the song's tags too: if it found lyrics we didn't, show them.
    val arrivals = LyricsRepository.arrivals
    LaunchedEffect(key, arrivals) {
        val now = state
        if (now !is LyricsState.Found || !now.lyrics.synced) LyricsRepository.cached(item)?.let { if (it.synced || now !is LyricsState.Found) state = LyricsState.Found(it) }
    }
    LaunchedEffect(key, prefs.online, prefs.folder) {
        if (state !is LyricsState.Found) state = LyricsRepository.load(context, item, prefs.online, prefs.folder)
    }
    LaunchedEffect(key, searching) {
        if (searching) {
            state = LyricsRepository.search(context, item)
            searching = false
        }
    }
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = if (searching) LyricsState.Loading else state,
        contentKey = { it::class },
        transitionSpec = {
            (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.94f))
                .togetherWith(fadeOut(motion.fastEffectsSpec()))
        },
        modifier = modifier,
        label = "lyricsState",
    ) { s ->
        when (s) {
            LyricsState.Loading -> LyricsMessage(
                icon = null,
                title = if (searching) "Searching LRCLIB…" else "Looking for lyrics…",
                body = null,
            )
            is LyricsState.Missing -> LyricsMessage(
                icon = R.drawable.ms_lyrics,
                title = if (s.error) "Couldn't reach LRCLIB" else "No lyrics for this song",
                body = when {
                    s.error -> "Check your connection and try again."
                    prefs.folder == null ->
                        "Got .lrc files? Android doesn't let music apps see them on their own: choose the folder they're in " +
                            "(like Music) and PastaPlayer will find them. LRCLIB, a free lyrics library, might have them too."
                    s.searched -> "Nothing in the file or your lyrics folder, and LRCLIB doesn't have them either."
                    else -> "Nothing in the song file or your lyrics folder. LRCLIB, a free lyrics library, might have them."
                },
                action = if (!s.searched || s.error) ("Search online" to { searching = true }) else null,
                secondary = if (prefs.folder == null) ("Choose lyrics folder" to { pickFolder.launch(LyricsFolder.musicFolder) }) else null,
            )
            is LyricsState.Found ->
                if (s.lyrics.synced) SyncedLyrics(s.lyrics, prefs, PlayerController.rememberFramePosition(), Modifier.fillMaxSize())
                else PlainLyrics(s.lyrics, prefs, Modifier.fillMaxSize())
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
) {
    val c = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(24.dp),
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

/** Fades the top and bottom edges of whatever it's on to nothing. */
private fun Modifier.edgeFade(top: Float = 0.12f, bottom: Float = 0.82f) = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, top to Color.Black, bottom to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }

private fun lyricStyle(base: TextStyle, size: Float) = base.copy(
    fontSize = base.fontSize * size,
    lineHeight = base.lineHeight * size,
    fontWeight = FontWeight.Bold,
)

/**
 * Synced lyrics. The line being sung is big and bright, filled in left to right as it's sung, and
 * glows; the others shrink back, dim and blur the further away they are. When the next line comes
 * the list glides up in a wave, each line a beat after the one above. Instrumental gaps show three
 * music notes with a wave running through them. Scroll to look around (everything sharpens), tap a line to jump to it.
 */
@Composable
fun SyncedLyrics(lyrics: Lyrics, prefs: LyricsPrefs, position: State<Long>, modifier: Modifier = Modifier) {
    val lines = lyrics.lines
    val active by remember(lyrics) { derivedStateOf { lyrics.indexAt(position.value + LeadMs) } }
    val list = rememberLazyListState()
    val dragged by list.interactionSource.collectIsDraggedAsState()
    // Browsing: the person is scrolling, or did a moment ago. Auto-scroll waits for them.
    var lastTouch by remember { mutableLongStateOf(0L) }
    var browsing by remember { mutableStateOf(false) }
    LaunchedEffect(dragged) {
        if (dragged) browsing = true
        else if (browsing) {
            lastTouch = System.currentTimeMillis()
            delay(2_500)
            browsing = false
        }
    }
    // The wave: each time the list jumps to the next line, lines start where they were and catch up.
    val wave = remember { mutableIntStateOf(0) }
    val waveShift = remember { mutableStateOf(0f) }
    val waveFrom = remember { mutableIntStateOf(0) }

    BoxWithConstraints(modifier) {
        val anchor = 0.3f
        val topPad = maxHeight * anchor
        LaunchedEffect(lyrics) {
            // Start on the current line.
            list.scrollToItem(active.coerceAtLeast(0))
            snapshotFlow { active to browsing }.collect { (index, isBrowsing) ->
                if (index < 0 || isBrowsing) return@collect
                // With the top padding, an item at offset 0 sits right on the anchor line.
                val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                if (item == null) {
                    list.scrollToItem(index)
                    return@collect
                }
                val move = item.offset.toFloat()
                if (abs(move) < 1f) return@collect
                list.scrollBy(move)
                waveFrom.intValue = index
                waveShift.value = move
                wave.intValue++
            }
        }
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(top = topPad, bottom = maxHeight * (1f - anchor)),
            modifier = Modifier.fillMaxSize().edgeFade(),
        ) {
            itemsIndexed(lines, key = { i, _ -> i }) { i, line ->
                WaveItem(i, wave, waveShift, waveFrom) {
                    if (line.isBreak) {
                        BreakNotes(
                            visible = i == active,
                            start = line.startMs,
                            end = lyrics.endOf(i, PlayerController.duration),
                            position = position,
                        )
                    } else {
                        LyricLineText(
                            line = line,
                            distance = i - active,
                            end = lyrics.endOf(i, PlayerController.duration),
                            position = position,
                            prefs = prefs,
                            sharp = browsing,
                            onClick = {
                                PlayerController.seekTo(line.startMs)
                                browsing = false
                            },
                        )
                    }
                }
            }
            item {
                Text(
                    lyrics.source.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = LocalContentColor.current.copy(alpha = 0.5f),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 24.dp),
                )
            }
        }
    }
}

/** Starts [shift] pixels lower whenever the wave moves, then springs into place a beat after the line above. */
@Composable
private fun WaveItem(index: Int, wave: State<Int>, shift: State<Float>, from: State<Int>, content: @Composable () -> Unit) {
    val offset = remember { Animatable(0f) }
    // Lines that only just scrolled into view don't replay a wave that already happened.
    val seen = remember { mutableIntStateOf(wave.value) }
    val w = wave.value
    LaunchedEffect(w) {
        if (w == seen.intValue) return@LaunchedEffect
        seen.intValue = w
        val step = (index - from.value + 1).coerceIn(0, 8)
        offset.snapTo(offset.value + shift.value)
        delay(step * 45L)
        offset.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 170f))
    }
    Box(Modifier.graphicsLayer { translationY = offset.value }) { content() }
}

@Composable
private fun LyricLineText(
    line: LyricLine,
    distance: Int,
    end: Long,
    position: State<Long>,
    prefs: LyricsPrefs,
    sharp: Boolean,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val content = LocalContentColor.current
    val isActive = distance == 0
    val far = abs(distance)
    // A little overshoot as a line comes in: it pops forward.
    val scale by animateFloatAsState(
        if (isActive) 1f else 0.9f,
        if (isActive) spring(dampingRatio = 0.5f, stiffness = 320f) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "lineScale",
    )
    val alpha by animateFloatAsState(
        when {
            isActive -> 1f
            sharp -> 0.6f
            distance < 0 -> 0.32f
            far == 1 -> 0.5f
            else -> max(0.18f, 0.5f - far * 0.08f)
        },
        tween(350),
        label = "lineAlpha",
    )
    val blurOn = prefs.blur && !sharp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blur by animateDpAsState(if (blurOn && !isActive) (min(far, 5) * 1.1f).dp else 0.dp, tween(400), label = "lineBlur")
    val glow by animateFloatAsState(if (isActive && prefs.glow) 1f else 0f, tween(500), label = "lineGlow")
    val style = lyricStyle(MaterialTheme.typography.headlineSmall, prefs.size * 1.08f)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val pad = 12.dp
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .then(if (blur > 0.dp) Modifier.blur(blur, BlurredEdgeTreatment.Unbounded) else Modifier),
    ) {
        // Underneath: the whole line, faint while it's being sung, plain otherwise.
        Text(
            line.text,
            style = style,
            color = if (isActive) content.copy(alpha = 0.32f) else content,
            onTextLayout = { layout = it },
            modifier = Modifier.padding(horizontal = pad, vertical = 10.dp),
        )
        if (isActive) {
            val padPx = with(LocalDensity.current) { pad.toPx() }
            val padY = with(LocalDensity.current) { 10.dp.toPx() }
            val feather = with(LocalDensity.current) { 36.dp.toPx() }
            // On top: the bright line, shown only as far as it's been sung, with a soft edge.
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val l = layout ?: return@drawWithContent
                        val chars = sungChars(line, end, position.value + LeadMs)
                        sweepMask(l, chars, Offset(padPx, padY), feather)
                    },
            ) {
                Text(
                    line.text,
                    style = style.copy(
                        shadow = if (glow > 0f) Shadow(c.primary.copy(alpha = 0.75f * glow), Offset.Zero, 28f) else null,
                    ),
                    color = content,
                    modifier = Modifier.padding(horizontal = pad, vertical = 10.dp),
                )
            }
        }
    }
}

/** How many characters of [line] have been sung by [now], with a fraction for the one under way. */
private fun sungChars(line: LyricLine, end: Long, now: Long): Float {
    val text = line.text
    if (now <= line.startMs) return 0f
    if (line.words.isNotEmpty()) {
        val joined = line.words.joinToString("") { it.text }
        val lead = joined.length - joined.trimStart().length
        var before = 0
        for ((i, w) in line.words.withIndex()) {
            val next = line.words.getOrNull(i + 1)?.startMs ?: end
            if (now < next) {
                // Each word fills over at most a second, so long held notes don't drag the sweep.
                val span = (next - w.startMs).coerceIn(1, 1_000)
                val f = ((now - w.startMs).toFloat() / span).coerceIn(0f, 1f)
                return (before + f * w.text.length - lead).coerceIn(0f, text.length.toFloat())
            }
            before += w.text.length
        }
        return text.length.toFloat()
    }
    // No word timings: sweep evenly, finishing a little before the next line.
    val span = ((end - line.startMs) * 0.85f).coerceIn(600f, 12_000f)
    return ((now - line.startMs) / span).coerceIn(0f, 1f) * text.length
}

/** Keeps the bright text only where it's been sung: whole lines above, part of the current one. */
private fun DrawScope.sweepMask(l: TextLayoutResult, chars: Float, origin: Offset, feather: Float) {
    val count = l.lineCount
    for (i in 0 until count) {
        val top = if (i == 0) 0f else origin.y + l.getLineTop(i)
        val bottom = if (i == count - 1) size.height else origin.y + l.getLineBottom(i)
        val rectTop = Offset(0f, top)
        val rectSize = Size(size.width, bottom - top)
        val start = l.getLineStart(i)
        val endChar = l.getLineEnd(i, visibleEnd = true)
        when {
            chars >= endChar -> Unit // fully sung: keep it all
            chars <= start -> drawRect(Color.Black, rectTop, rectSize, blendMode = BlendMode.Clear)
            else -> {
                val k = floor(chars).toInt().coerceIn(start, endChar - 1)
                val x0 = l.getHorizontalPosition(k, true)
                val x1 = l.getHorizontalPosition((k + 1).coerceAtMost(endChar), true)
                val x = origin.x + x0 + (x1 - x0) * (chars - k)
                val rtl = l.getParagraphDirection(start) == ResolvedTextDirection.Rtl
                val brush = Brush.horizontalGradient(
                    colors = if (rtl) listOf(Color.Transparent, Color.Black) else listOf(Color.Black, Color.Transparent),
                    startX = x - feather / 2,
                    endX = x + feather / 2,
                )
                drawRect(brush, rectTop, rectSize, blendMode = BlendMode.DstIn)
            }
        }
    }
}

/**
 * Three music notes for an instrumental gap. A wave sweeps back and forth across them: the note it
 * reaches grows, sharpens and glows in the song's colour, while the other two stay smaller and
 * blurred. Just before the singing starts again, they all shrink away.
 */
@Composable
private fun BreakNotes(visible: Boolean, start: Long, end: Long, position: State<Long>) {
    val content = LocalContentColor.current
    val accent = MaterialTheme.colorScheme.primary
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible && end - start >= 2_000,
        enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(),
        exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(),
    ) {
        // 0 → 2 → 0: where the wave's crest is, easing as it turns at each end.
        val crest = rememberInfiniteTransition(label = "noteWave").animateFloat(
            0f, 2f, infiniteRepeatable(tween(1_100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "crest",
        )
        val density = LocalDensity.current
        val maxBlur = with(density) { 3.dp.toPx() }
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(3) { n ->
                // How close the crest is to this note: 1 right on it, 0 a note or more away.
                fun near() = (1f - abs(crest.value - n)).coerceIn(0f, 1f)
                fun leaving(): Float {
                    val now = position.value + LeadMs
                    return ((end - now) / 500f).coerceIn(0f, 1f)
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
                                    alpha = k * k * strength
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
                                alpha = 0.45f + 0.55f * k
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

/** Lyrics without timings: just the words, to scroll through. */
@Composable
fun PlainLyrics(lyrics: Lyrics, prefs: LyricsPrefs, modifier: Modifier = Modifier) {
    val style = lyricStyle(MaterialTheme.typography.titleLarge, prefs.size)
    val muted = LocalContentColor.current.copy(alpha = 0.6f)
    LazyColumn(
        modifier = modifier.edgeFade(top = 0.06f, bottom = 0.88f),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 32.dp),
    ) {
        item {
            Text(
                "Not synced · ${lyrics.source.label}",
                style = MaterialTheme.typography.labelMedium,
                color = muted,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
        itemsIndexed(lyrics.lines) { _, line ->
            if (line.isBreak) Spacer(Modifier.height(20.dp))
            else Text(line.text, style = style, modifier = Modifier.padding(vertical = 3.dp))
        }
    }
}
