@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.ui

import com.rigatoni534.pastaplayer.Device
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.setValue
import androidx.compose.foundation.basicMarquee
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.ContentTransform
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.toShape
import androidx.compose.material3.MaterialShapes
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/*
 * Small pieces that give the whole app Material 3 Expressive motion. Everything here springs on the
 * theme's MotionScheme, so Ultra and Ultra Max make it bouncier without any extra work.
 */

/** Squishes a little while pressed, then springs back. */
@Composable
fun Modifier.pressSquish(source: InteractionSource, pressedScale: Float = 0.96f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) pressedScale else 1f,
        MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "squish",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** A corner size that rounds further while pressed (the expressive "shape morph" on touch). */
@Composable
fun pressedCorner(source: InteractionSource, rest: Dp, pressed: Dp = rest * 1.6f): Dp {
    val down by source.collectIsPressedAsState()
    val corner by animateDpAsState(
        if (down) pressed else rest,
        MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "pressedCorner",
    )
    return corner
}

/** Content swapping in place (covers, icons): the new one pops in as the old one fades. */
fun expressiveSwap(motion: MotionScheme, from: Float = 0.8f, level: Float = 1f): ContentTransform =
    if (isCalm(level)) fadeIn(motion.defaultEffectsSpec()).togetherWith(fadeOut(motion.fastEffectsSpec()))
    else (scaleIn(motion.defaultSpatialSpec(), initialScale = from) + fadeIn(motion.defaultEffectsSpec()))
        .togetherWith(scaleOut(motion.fastSpatialSpec(), targetScale = from) + fadeOut(motion.fastEffectsSpec()))

/** A slow, endless turn in degrees while [spinning]; when paused it stops where it is. */
@Composable
fun rememberSpin(spinning: Boolean, periodMillis: Int = 16_000): FloatState {
    val angle = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(spinning) {
        var last = 0L
        if (spinning) keepMoving { t ->
            if (last != 0L) angle.floatValue = (angle.floatValue + (t - last) / 1e6f / periodMillis * 360f) % 360f
            last = t
        }
    }
    return angle
}

/** How long the squiggle takes to move along by one wave. */
private const val SquiggleMillis = 5_200f

/**
 * The seek bar from Material 3 Expressive: the played part is a squiggle that ripples along while
 * the song plays and flattens to a line when it's paused, with a tall rounded thumb. Drag or tap
 * anywhere on it to move; [onSeek] is called when you let go.
 */
@Composable
fun WavySeekBar(
    fraction: Float,
    playing: Boolean,
    onDrag: (Float) -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    active: Color = MaterialTheme.colorScheme.primary,
    track: Color = MaterialTheme.colorScheme.secondaryContainer,
    /** The song's tempo, for the squiggle to move to; null for its own slow pace. */
    bpm: Float? = null,
    /** Off, it's a straight line. */
    wavy: Boolean = true,
) {
    val motion = MaterialTheme.motionScheme
    val amplitude by animateFloatAsState(if (playing && wavy) 1f else 0f, motion.slowSpatialSpec(), label = "waveHeight")
    // Counted up frame by frame, so a change of speed doesn't make it jump. On the beat, a crest or
    // a dip goes by on every beat (a whole wave is two of them).
    var phase by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val period by rememberUpdatedState(bpm?.let { 2 * 60_000f / it } ?: SquiggleMillis)
    val moving = playing && wavy || amplitude > 0.01f
    LaunchedEffect(moving) {
        var last = 0L
        if (moving) keepMoving { t ->
            // Every other frame is plenty for a TV.
            if (Device.isTv && t - last < 30_000_000) return@keepMoving
            if (last != 0L) phase = (phase + (t - last) / 1e6f / period) % 1f
            last = t
        }
    }
    val thumbWidth = remember { Animatable(4f) }
    val scope = rememberCoroutineScope()
    val drag by rememberUpdatedState(onDrag)
    val seek by rememberUpdatedState(onSeek)
    val latest by rememberUpdatedState(fraction)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                setProgress { v -> seek(v.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        scope.launch { thumbWidth.animateTo(2f, motion.fastSpatialSpec()) }
                        tryAwaitRelease()
                        scope.launch { thumbWidth.animateTo(4f, motion.fastSpatialSpec()) }
                    },
                    onTap = { seek((it.x / size.width).coerceIn(0f, 1f)) },
                )
            }
            .pointerInput(Unit) {
                var at = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        at = (it.x / size.width).coerceIn(0f, 1f)
                        drag(at)
                        scope.launch { thumbWidth.animateTo(2f, motion.fastSpatialSpec()) }
                    },
                    onDragEnd = {
                        seek(at)
                        scope.launch { thumbWidth.animateTo(4f, motion.fastSpatialSpec()) }
                    },
                    onDragCancel = {
                        drag(latest)
                        scope.launch { thumbWidth.animateTo(4f, motion.fastSpatialSpec()) }
                    },
                ) { change, dx ->
                    change.consume()
                    at = (at + dx / size.width).coerceIn(0f, 1f)
                    drag(at)
                }
            },
    ) {
        val stroke = 4.dp.toPx()
        val mid = size.height / 2
        val gap = 6.dp.toPx()
        val thumbW = thumbWidth.value.dp.toPx()
        val thumbH = 28.dp.toPx()
        val x = (fraction.coerceIn(0f, 1f) * size.width).coerceIn(thumbW / 2, size.width - thumbW / 2)
        val wave = 3.dp.toPx() * amplitude
        val length = 36.dp.toPx()

        // The rest of the song: a flat track, with a small dot at the end.
        val restStart = x + thumbW / 2 + gap
        if (restStart < size.width - stroke) {
            drawLine(track, Offset(restStart, mid), Offset(size.width - stroke / 2, mid), stroke, StrokeCap.Round)
        }
        drawCircle(active, stroke / 2, Offset(size.width - stroke / 2, mid))

        // The part already played: the squiggle.
        val playedEnd = x - thumbW / 2 - gap
        if (playedEnd > stroke / 2) {
            val path = Path()
            val step = 2.dp.toPx()
            var px = stroke / 2
            path.moveTo(px, mid + wave * sin(2 * PI * (px / length - phase)).toFloat())
            while (px < playedEnd) {
                px = minOf(px + step, playedEnd)
                // Settles to the line near the thumb so it meets it cleanly.
                val ease = ((playedEnd - px) / length).coerceIn(0f, 1f)
                path.lineTo(px, mid + wave * ease * sin(2 * PI * (px / length - phase)).toFloat())
            }
            drawPath(path, active, style = Stroke(stroke, cap = StrokeCap.Round))
        }

        // The thumb: a tall pill.
        drawRoundRect(
            active,
            topLeft = Offset(x - thumbW / 2, mid - thumbH / 2),
            size = Size(thumbW, thumbH),
            cornerRadius = CornerRadius(thumbW / 2, thumbW / 2),
        )
    }
}

/**
 * Moving between screens: they're side by side, so the old one slides off one way as the new one
 * slides in from the other. [forward] is to the right (the next tab, or deeper into something).
 */
fun screenSlide(forward: Boolean, motion: MotionScheme, level: Float = 1f): ContentTransform {
    if (isCalm(level)) return fadeIn(motion.defaultEffectsSpec()).togetherWith(fadeOut(motion.fastEffectsSpec()))
    val way = if (forward) 1 else -1
    val far = travelAt(level)
    return (slideInHorizontally(motion.defaultSpatialSpec()) { (it * far).toInt() * way } + fadeIn(motion.defaultEffectsSpec(), initialAlpha = 0.3f))
        .togetherWith(slideOutHorizontally(motion.defaultSpatialSpec()) { -(it * far).toInt() * way } + fadeOut(motion.defaultEffectsSpec()))
}

/** List items that fade and spring into place when a list changes (switching sections, searching). */
@Composable
fun LazyItemScope.expressiveItem(): Modifier {
    val motion = MaterialTheme.motionScheme
    val calm = isCalm(LocalMotion.current)
    val entrance = LocalListEntrance.current
    val moves = Modifier.animateItem(
        fadeInSpec = motion.defaultEffectsSpec(),
        placementSpec = if (calm) null else motion.defaultSpatialSpec(),
        fadeOutSpec = motion.fastEffectsSpec(),
    )
    if (entrance == null) return moves
    return moves.springIn(entrance, remember(entrance) { entrance.take() })
}

/** A Material shape picked from [key], so each artist (say) always gets the same one. */
@Composable
fun shapeFor(key: String): Shape {
    val all = listOf(
        MaterialShapes.Cookie9Sided, MaterialShapes.Sunny, MaterialShapes.Clover4Leaf, MaterialShapes.Cookie6Sided,
        MaterialShapes.Pentagon, MaterialShapes.Gem, MaterialShapes.SoftBurst, MaterialShapes.Flower,
    )
    return all[(key.hashCode() and Int.MAX_VALUE) % all.size].toShape()
}

/**
 * Three little bars that bounce to the music while [playing] (and settle low when paused): marks
 * the song that's on in lists.
 */
@Composable
fun PlayingBars(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    // Each goes up and down at its own pace.
    val time = remember { mutableFloatStateOf(0f) }
    fun beat(period: Int): Float {
        val f = time.floatValue / period % 2f
        return 0.25f + 0.75f * androidx.compose.animation.core.FastOutSlowInEasing.transform(if (f > 1f) 2f - f else f)
    }
    LaunchedEffect(playing) {
        var last = 0L
        if (playing) keepMoving { t ->
            // Starts over long before it's too big to count in milliseconds. (A time they all meet.)
            if (last != 0L) time.floatValue = (time.floatValue + (t - last) / 1e6f) % (2f * 52 * 19 * 61 * 10)
            last = t
        }
    }
    val motion = MaterialTheme.motionScheme
    val live by animateFloatAsState(if (playing) 1f else 0f, motion.defaultSpatialSpec(), label = "barsLive")
    Canvas(modifier.semantics { contentDescription = if (playing) "Playing" else "Paused" }) {
        val w = size.width / 5
        intArrayOf(520, 380, 610).forEachIndexed { i, period ->
            val rest = 0.3f
            val h = size.height * (rest + (beat(period) - rest).coerceAtLeast(0f) * live).coerceIn(0.2f, 1f)
            drawRoundRect(
                color,
                topLeft = Offset(w * (i * 2), size.height - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2, w / 2),
            )
        }
    }
}

/** Fades the left and right edges of what's drawn, so scrolling text slides in and out softly. */
fun Modifier.fadeEdges(width: Dp = 20.dp): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val w = width.toPx().coerceAtMost(size.width / 2)
        drawRect(
            androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), endX = w),
            size = Size(w, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
        )
        drawRect(
            androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - w, endX = size.width),
            topLeft = Offset(size.width - w, 0f), size = Size(w, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
        )
    }

/** One centred line that scrolls (with soft edges) only when it's too long to fit. */
@Composable
fun MarqueeText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    fontWeight: androidx.compose.ui.text.font.FontWeight? = null,
    color: Color = Color.Unspecified,
    align: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Center,
) {
    var full by remember(text) { androidx.compose.runtime.mutableIntStateOf(0) }
    var box by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val long = box > 0 && full > box
    androidx.compose.material3.Text(
        text,
        style = style,
        fontWeight = fontWeight,
        color = color,
        maxLines = 1,
        textAlign = align,
        onTextLayout = { full = it.size.width },
        modifier = modifier
            .onSizeChanged { box = it.width }
            .then(if (long) Modifier.fadeEdges() else Modifier)
            .basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1600, repeatDelayMillis = 2400, velocity = 36.dp),
    )
}

