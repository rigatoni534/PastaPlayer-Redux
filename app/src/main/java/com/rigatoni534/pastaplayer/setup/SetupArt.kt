@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.setup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.music.Album
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.MorphShape
import com.rigatoni534.pastaplayer.ui.keepMoving
import com.rigatoni534.pastaplayer.ui.rememberSpin
import com.rigatoni534.pastaplayer.ui.rounded
import com.rigatoni534.pastaplayer.ui.springAt
import com.rigatoni534.pastaplayer.ui.theme.flexFont
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The shape each step leaves behind. */
internal fun stepShape(step: SetupStep): RoundedPolygon = when (step) {
    SetupStep.Welcome -> MaterialShapes.Circle
    SetupStep.Restore -> MaterialShapes.Pentagon
    SetupStep.Music -> MaterialShapes.Cookie9Sided
    SetupStep.Look -> MaterialShapes.Flower
    SetupStep.Layout -> MaterialShapes.Cookie4Sided
    SetupStep.Lyrics -> MaterialShapes.Clover4Leaf
    SetupStep.Devices -> MaterialShapes.Sunny
    SetupStep.Done -> MaterialShapes.SoftBurst
}

@Composable
internal fun stepColor(step: SetupStep): Color = when (step.ordinal % 3) {
    0 -> MaterialTheme.colorScheme.primary
    1 -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.secondary
}

/**
 * How far along we are: a shape collected for every step. The one we're on blooms from a dot into
 * its shape; the ones to come wait as dots.
 */
@Composable
internal fun SetupProgress(steps: List<SetupStep>, at: SetupStep) {
    val here = steps.indexOf(at)
    val motion = MaterialTheme.motionScheme
    Row(
        Modifier.clearAndSetSemantics { contentDescription = "Step ${here + 1} of ${steps.size}: ${at.label}" },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        steps.forEachIndexed { i, step ->
            val morph = remember(step) { Morph(MaterialShapes.Circle, stepShape(step)) }
            val bloom by animateFloatAsState(if (i <= here) 1f else 0f, motion.slowSpatialSpec(), label = "bloom")
            val turn by animateFloatAsState(if (i <= here) 0f else -180f, motion.slowSpatialSpec(), label = "turn")
            val size by animateDpAsState(if (i == here) 30.dp else if (i < here) 16.dp else 8.dp, motion.defaultSpatialSpec(), label = "dot")
            val color = if (i <= here) stepColor(step) else MaterialTheme.colorScheme.outlineVariant
            Box(Modifier.size(size.coerceAtLeast(1.dp)).clip(MorphShape(morph, bloom, turn)).background(color))
        }
    }
}

/** Cuts of the font from narrow and light to wide and heavy, for letters that breathe. */
private val Cuts: List<FontFamily> by lazy {
    List(12) { k ->
        val f = k / 11f
        val weight = (380 + 520 * f).roundToInt()
        FontFamily(
            flexFont(
                FontWeight(weight), FontStyle.Normal,
                FontVariation.Settings(
                    FontVariation.weight(weight), FontVariation.width(78f + 46f * f),
                    FontVariation.Setting("opsz", 96f), FontVariation.Setting("ROND", 100f),
                ),
            ),
        )
    }
}

/**
 * The app's name, as big as it fits. The letters spring in one by one, then a wave of width and
 * weight runs through them; touch one and it hops.
 */
@Composable
internal fun BigName(modifier: Modifier = Modifier, largest: Dp = 150.dp) {
    val calm = LocalMotion.current == 0f
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(calm) {
        var first = 0L
        if (!calm) keepMoving { now ->
            if (first == 0L) first = now
            time = (now - first) / 1e9f
        }
    }
    BoxWithConstraints(
        modifier.clearAndSetSemantics {
            contentDescription = "PastaPlayer"
            heading()
        },
        contentAlignment = Alignment.Center,
    ) {
        val size = min(min(maxWidth / 4.3f, maxHeight / 2.45f), largest)
        // Art, not text to read: it goes by the room there is, not by the font size.
        val style = with(LocalDensity.current) { TextStyle(fontSize = size.toSp(), lineHeight = (size * 0.98f).toSp()) }
        // The lines come out taller than their letters: closer together they read as one name, and the "y" has room.
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(size * -0.2f)) {
            Word("Pasta", 0, style, MaterialTheme.colorScheme.onSurface, calm) { time }
            Word("Player", 5, style, MaterialTheme.colorScheme.primary, calm) { time }
        }
    }
}

@Composable
private fun Word(word: String, from: Int, style: TextStyle, color: Color, calm: Boolean, time: () -> Float) {
    Row(verticalAlignment = Alignment.Bottom) {
        word.forEachIndexed { i, letter -> Letter(letter, from + i, style, color, calm, time) }
    }
}

@Composable
private fun Letter(letter: Char, index: Int, style: TextStyle, color: Color, calm: Boolean, time: () -> Float) {
    val motion = LocalMotion.current
    val enter = remember { Animatable(if (calm) 1f else 0f) }
    val hop = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        delay(120L + index * 70L)
        enter.animateTo(1f, springAt(motion, 0.45f, 260f))
    }
    // Reading the clock here redraws just this letter when its cut changes.
    val cut = if (calm) 8 else ((sin(time() * 1.9f - index * 0.55f) + 1f) / 2f * 11f).roundToInt()
    Text(
        letter.toString(),
        style = style.copy(fontFamily = Cuts[cut]),
        color = color,
        softWrap = false,
        modifier = Modifier
            .graphicsLayer {
                val p = enter.value
                alpha = (p * 2.5f).coerceIn(0f, 1f)
                translationY = (1f - p) * 140.dp.toPx() - hop.value * 36.dp.toPx()
                rotationZ = (1f - p) * (if (index % 2 == 0) -35f else 35f) + hop.value * (if (index % 2 == 0) 8f else -8f)
                scaleX = 0.4f + 0.6f * p
                scaleY = 0.4f + 0.6f * p
            }
            .pointerInput(Unit) {
                detectTapGestures {
                    scope.launch {
                        hop.animateTo(1f, springAt(motion, 0.7f, 900f))
                        hop.animateTo(0f, springAt(motion, 0.35f, 300f))
                    }
                }
            },
    )
}

/** A big Material shape, slowly turning, with an icon in the middle. */
@Composable
internal fun ShapeBadge(shape: RoundedPolygon, icon: Int, modifier: Modifier = Modifier, size: Dp = 200.dp) {
    val c = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val spin = rememberSpin(motion > 0f, periodMillis = 30_000)
    val pop = remember { Animatable(if (motion > 0f) 0.3f else 1f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, springAt(motion, 0.5f, 200f)) }
    Box(modifier.size(size).graphicsLayer { scaleX = pop.value; scaleY = pop.value }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).graphicsLayer { rotationZ = spin.value }.clip(shape.toShape()).background(c.primaryContainer))
        Icon(painterResource(icon), null, Modifier.size(size * 0.38f), tint = c.onPrimaryContainer)
    }
}

/** The covers of [albums] flying in from all round and settling into a wall. */
@Composable
internal fun CoverWall(albums: List<Album>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        val gap = 10.dp
        val target = if (maxWidth > 600.dp) 112.dp else 80.dp
        val columns = ((maxWidth + gap) / (target + gap)).toInt().coerceIn(1, 7)
        val tile = min((maxWidth - gap * (columns - 1)) / columns, target * 1.25f)
        val rows = ((maxHeight + gap) / (tile + gap)).toInt().coerceIn(1, 6)
        val shown = albums.take(columns * rows)
        if (shown.isEmpty()) return@BoxWithConstraints
        val across = minOf(columns, shown.size)
        val down = (shown.size + columns - 1) / columns
        Box(Modifier.size(tile * across + gap * (across - 1), tile * down + gap * (down - 1))) {
            shown.forEachIndexed { i, album ->
                FlyingCover(album, i, tile, Modifier.offset((tile + gap) * (i % columns), (tile + gap) * (i / columns)))
            }
        }
    }
}

@Composable
private fun FlyingCover(album: Album, index: Int, size: Dp, modifier: Modifier) {
    val motion = LocalMotion.current
    val fly = remember(album.id) { Animatable(if (motion > 0f) 0f else 1f) }
    LaunchedEffect(album.id) {
        delay(index * 55L)
        fly.animateTo(1f, springAt(motion, 0.68f, 90f))
    }
    AlbumArt(
        album.artUri,
        modifier.size(size).graphicsLayer {
            val p = fly.value
            // Each from its own side, spread round by the golden angle.
            val from = index * 2.39996f
            translationX = cos(from) * (1f - p) * 520.dp.toPx()
            translationY = sin(from) * (1f - p) * 520.dp.toPx()
            rotationZ = (1f - p) * (if (index % 2 == 0) 140f else -140f)
            scaleX = 1.7f - 0.7f * p
            scaleY = 1.7f - 0.7f * p
            alpha = (p * 2f).coerceIn(0f, 1f)
        },
        rounded(18.dp),
    )
}

/** A little picture of a screen in a starting style. */
@Composable
internal fun SketchPicture(sketch: List<Sketch>, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val strong = c.primary
    val soft = c.primaryContainer
    val other = c.tertiaryContainer
    val line = c.onSurfaceVariant.copy(alpha = 0.45f)
    val round = com.rigatoni534.pastaplayer.ui.Corners.round
    Canvas(modifier.clearAndSetSemantics { }) {
        val pad = size.width * 0.09f
        val w = size.width - pad * 2
        val u = w / 10f
        var y = pad
        // The cover leaves room for what goes under it.
        val side = minOf(w, size.height * 0.42f)
        val inset = (w - side) / 2
        fun box(x: Float, top: Float, width: Float, height: Float, color: Color, radius: Float = u * 0.8f) =
            drawRoundRect(color, Offset(pad + x, top), androidx.compose.ui.geometry.Size(width, height), androidx.compose.ui.geometry.CornerRadius(radius * round))
        fun dot(x: Float, cy: Float, radius: Float, color: Color) = drawCircle(color, radius, Offset(pad + x, cy))
        for (part in sketch) {
            when (part) {
                Sketch.Title -> { box(0f, y, u * 5, u * 0.9f, line); y += u * 1.9f }
                Sketch.Halves -> { box(0f, y, u * 4.75f, u * 2.6f, soft); box(u * 5.25f, y, u * 4.75f, u * 2.6f, other); y += u * 3.2f }
                Sketch.Card -> { box(0f, y, w, u * 2.8f, soft, u * 1.3f); y += u * 3.4f }
                Sketch.Covers -> { repeat(3) { box(u * 3.5f * it, y, u * 3, u * 3, if (it == 1) other else soft) }; y += u * 3.6f }
                Sketch.BigCovers -> { box(0f, y, u * 6.4f, u * 6.4f, soft, u * 1.4f); box(u * 7, y, u * 3, u * 6.4f, other, u * 1.4f); y += u * 7f }
                Sketch.Songs -> repeat(3) {
                    box(0f, y, u * 1.5f, u * 1.5f, soft, u * 0.4f)
                    box(u * 2.1f, y + u * 0.45f, u * 6, u * 0.6f, line)
                    y += u * 1.9f
                }
                Sketch.Circles -> { repeat(3) { dot(u * 1.5f + u * 3.5f * it, y + u * 1.5f, u * 1.5f, if (it == 1) soft else other) }; y += u * 3.6f }
                Sketch.Cover -> { box(inset, y, side, side, soft, u * 1.8f); y += side + u }
                Sketch.Disc -> { dot(w / 2, y + side / 2, side / 2, soft); dot(w / 2, y + side / 2, u * 1.2f, other); y += side + u }
                Sketch.SquareCover -> { box(inset, y, side, side, soft, 0f); y += side + u }
                Sketch.Name -> { box(0f, y, u * 6, u * 0.8f, line); box(0f, y + u * 1.3f, u * 4, u * 0.6f, line); y += u * 2.8f }
                Sketch.Seek -> { box(0f, y, w, u * 0.4f, line); box(0f, y, u * 4, u * 0.4f, strong); dot(u * 4, y + u * 0.2f, u * 0.5f, strong); y += u * 2f }
                Sketch.Buttons -> {
                    listOf(0.8f, 2.6f, 7.4f, 9.2f).forEach { dot(u * it, y + u * 1.4f, u * 0.6f, line) }
                    dot(u * 5, y + u * 1.4f, u * 1.4f, strong)
                    y += u * 3f
                }
                Sketch.FewButtons -> {
                    dot(u * 2, y + u * 1.6f, u, line)
                    dot(u * 8, y + u * 1.6f, u, line)
                    dot(u * 5, y + u * 1.6f, u * 1.7f, strong)
                    y += u * 3.4f
                }
            }
        }
    }
}

/** A phone, a computer and a TV, with songs passing between them while [on]. */
@Composable
internal fun DevicesPicture(on: Boolean, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val calm = LocalMotion.current == 0f
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(calm) {
        var first = 0L
        if (!calm) keepMoving { now ->
            if (first == 0L) first = now
            time = (now - first) / 1e9f
        }
    }
    val alive by animateFloatAsState(if (on) 1f else 0.35f, label = "alive")
    BoxWithConstraints(modifier.clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        val w = min(maxWidth, 440.dp)
        val h = min(maxHeight, w * 0.72f)
        val badge = min(w * 0.27f, h * 0.38f)
        Box(Modifier.size(w, h)) {
            // Where each one's middle is, as a share of the picture.
            val phone = Offset(0.17f, 0.72f)
            val pc = Offset(0.5f, 0.22f)
            val tv = Offset(0.83f, 0.72f)
            val dots = listOf(c.primary, c.tertiary, c.secondary)
            val track = c.outlineVariant
            Canvas(Modifier.size(w, h)) {
                listOf(phone to pc, pc to tv, tv to phone).forEachIndexed { i, (a, b) ->
                    val from = Offset(a.x * size.width, a.y * size.height)
                    val to = Offset(b.x * size.width, b.y * size.height)
                    val mid = (from + to) / 2f
                    val bend = mid + (mid - Offset(size.width / 2, size.height / 2)) * 0.55f
                    drawPath(Path().apply { moveTo(from.x, from.y); quadraticTo(bend.x, bend.y, to.x, to.y) }, track, style = Stroke(3.dp.toPx()))
                    val t = if (on) (time * 0.45f + i / 3f) % 1f else 0.5f
                    val at = from * ((1 - t) * (1 - t)) + bend * (2 * (1 - t) * t) + to * (t * t)
                    drawCircle(dots[i].copy(alpha = alive), 9.dp.toPx(), at)
                }
            }
            listOf(Triple(phone, R.drawable.ms_smartphone, MaterialShapes.Cookie9Sided), Triple(pc, R.drawable.ms_computer, MaterialShapes.Cookie4Sided), Triple(tv, R.drawable.ms_tv, MaterialShapes.Flower))
                .forEachIndexed { i, (at, icon, shape) ->
                    val bob = if (calm || !on) 0f else sin(time * 2f + i * 2f) * 5f
                    Box(
                        Modifier.offset(w * at.x - badge / 2, h * at.y - badge / 2 + bob.dp).size(badge).clip(shape.toShape())
                            .background(if (on) c.primaryContainer else c.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) { Icon(painterResource(icon), null, Modifier.size(badge * 0.42f), tint = if (on) c.onPrimaryContainer else c.onSurfaceVariant) }
                }
        }
    }
}
