package com.rigatoni534.pastaplayer.ui

import com.rigatoni534.pastaplayer.Device
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// The moves every screen shares. All of them follow the Motion slider: all the way down, things
// only fade, and nothing travels or bounces. Each reads what it animates while drawing.

/** Whether the Motion slider is all the way down. */
fun isCalm(motion: Float): Boolean = motion < 0.05f

/** How much of a movement's distance to go: none when calm, all of it as designed and above. */
fun travelAt(motion: Float): Float = if (isCalm(motion)) 0f else motion.coerceAtMost(1f)

/** How long the [index]th thing on a page waits for those before it. It stops adding up after ten. */
fun staggerDelay(index: Int, motion: Float): Long = if (isCalm(motion)) 0L else index.coerceIn(0, 10) * 40L

/** The share of a row one of its buttons takes while [held] (-1 for none) is pressed or pointed at: it grows, and its neighbours give way. */
fun squeezeShare(index: Int, held: Int, motion: Float): Float = when {
    held < 0 -> 1f
    index == held -> 1f + 0.16f * travelAt(motion)
    else -> 1f - 0.08f * travelAt(motion)
}

/**
 * When a screen opened, so its rows can spring in one after another. Rows that scroll into view
 * later just appear, so scrolling back up doesn't replay the entrance.
 */
internal class Entrance(private val start: Long = SystemClock.uptimeMillis()) {
    val playing get() = SystemClock.uptimeMillis() - start < 900
    private var rows = 0

    /** The next place in line, for rows that aren't numbered. */
    fun take(): Int = rows++
}

@Composable
internal fun rememberEntrance(): Entrance {
    // When the screen was first opened: coming back to it later isn't opening it.
    val start = rememberSaveable { SystemClock.uptimeMillis() }
    return remember { Entrance(start) }
}

/** The entrance of the page a list is on, which its rows join (see [expressiveItem]). */
internal val LocalListEntrance = staticCompositionLocalOf<Entrance?> { null }

/** Slides and fades a row in, [index] steps after the screen opened (see [Entrance]). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Modifier.springIn(entrance: Entrance, index: Int): Modifier {
    val appear = remember { Animatable(if (entrance.playing) 0f else 1f) }
    val motion = LocalMotion.current
    val spatial = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    // A TV's cards are frosted: they only fade, or what shows through them would be sampled as they move.
    val rises = if (Device.isTv) 0f else travelAt(motion)
    LaunchedEffect(Unit) {
        if (appear.value < 1f) {
            delay(staggerDelay(index, motion))
            appear.animateTo(1f, if (isCalm(motion)) tween(160) else spatial)
        }
    }
    return graphicsLayer {
        val v = appear.value
        val far = 1f - rises * (1f - v)
        alpha = v.coerceIn(0f, 1f)
        translationY = (1f - far) * 28.dp.toPx()
        val sc = 0.95f + 0.05f * far
        scaleX = sc
        scaleY = sc
    }
}

/** Fades in and rises a little as it arrives, again whenever [key] changes. */
@Composable
fun Modifier.appears(key: Any? = Unit, rise: Dp = 16.dp): Modifier {
    val motion = LocalMotion.current
    val shown = remember(key) { Animatable(0f) }
    LaunchedEffect(shown) { shown.animateTo(1f, if (isCalm(motion)) tween(160) else springAt(motion, 0.8f, 380f)) }
    return graphicsLayer {
        val v = shown.value
        alpha = v.coerceIn(0f, 1f)
        translationY = (1f - v) * rise.toPx() * travelAt(motion)
    }
}

/** A quick dip and spring back when [key] changes (not when first shown). With [pops] off, the change goes by quietly. */
@Composable
fun Modifier.popWhen(key: Any?, pops: Boolean = true, from: Float = 0.6f): Modifier {
    val motion = LocalMotion.current
    val size = remember { Animatable(1f) }
    val was = remember { arrayOf(key) }
    LaunchedEffect(key) {
        val changed = was[0] != key
        was[0] = key
        if (changed && pops && !isCalm(motion)) {
            size.snapTo(1f - (1f - from) * travelAt(motion))
            size.animateTo(1f, springAt(motion, 0.4f, 500f))
        } else size.snapTo(1f)
    }
    return graphicsLayer {
        scaleX = size.value
        scaleY = size.value
    }
}

/** Kicks the way it goes each time it's touched or clicked: [direction] 1 is to the right, -1 to the left. */
@Composable
fun Modifier.leans(direction: Int): Modifier {
    val motion = LocalMotion.current
    val kicks = remember { mutableIntStateOf(0) }
    val lean = remember { Animatable(0f) }
    LaunchedEffect(kicks.intValue) {
        if (kicks.intValue == 0 || isCalm(motion)) return@LaunchedEffect
        lean.animateTo(1f, spring(stiffness = 1500f))
        lean.animateTo(0f, springAt(motion, 0.45f, 500f))
    }
    // It only watches: the press is still the button's.
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            kicks.intValue++
        }
    }.graphicsLayer { translationX = lean.value * direction * 5.dp.toPx() * travelAt(motion) }
}

/** Joins the stagger of the page or sheet it's on, [index] places down (see [Entrance]). */
@Composable
fun Modifier.arrives(index: Int): Modifier {
    val entrance = LocalListEntrance.current ?: return this
    return springIn(entrance, index)
}

/** A small dip and spring back as the remote lands on it. Nothing about it changes at rest. */
@Composable
fun Modifier.focusPop(focused: Boolean, from: Float = 0.94f): Modifier = popWhen(focused, pops = focused, from = from)

/** The spring of the player's buttons, for whatever grows under the remote or the mouse. At 0 it's there at once. */
@Composable
fun <T> grows(): FiniteAnimationSpec<T> = bouncy(0.58f, 480f)

/** Slides over to its new place when it's moved (rows that trade places, outside a lazy list). */
@Composable
fun Modifier.slidesToPlace(): Modifier {
    val motion = LocalMotion.current
    val scope = rememberCoroutineScope()
    val off = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val last = remember { arrayOf<Offset?>(null) }
    return onPlaced {
        val now = it.positionInParent()
        val was = last[0]
        last[0] = now
        if (was != null && was != now && !isCalm(motion)) scope.launch {
            off.snapTo(off.value + was - now)
            off.animateTo(Offset.Zero, springAt(motion, 0.75f, 450f))
        }
    }.graphicsLayer {
        translationX = off.value.x
        translationY = off.value.y
    }
}

/** Draws itself in from the left when [key] changes (a chip's tick), not when first shown. */
@Composable
fun Modifier.drawsIn(key: Any?): Modifier {
    val motion = LocalMotion.current
    val drawn = remember { Animatable(1f) }
    val was = remember { arrayOf(key) }
    LaunchedEffect(key) {
        val changed = was[0] != key
        was[0] = key
        if (changed && !isCalm(motion)) {
            drawn.snapTo(0f)
            drawn.animateTo(1f, tween(220))
        } else drawn.snapTo(1f)
    }
    return drawWithContent { clipRect(right = size.width * drawn.value) { this@drawWithContent.drawContent() } }
}

/** Stands a little taller while it's held (a slider, under the finger). */
@Composable
fun Modifier.standsTall(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val dragged by source.collectIsDraggedAsState()
    val tall = animateFloatAsState(if (pressed || dragged) 1f else 0f, grows(), label = "held")
    val motion = LocalMotion.current
    return graphicsLayer { scaleY = 1f + 0.12f * tall.value * travelAt(motion) }
}

/** Where the last press was, as a share of the window: dialogs spring from there. */
object TouchOrigin {
    var at = TransformOrigin.Center
}

/** Notes where presses land, without taking them. Put it on the app's root. */
fun Modifier.notesTouches(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (size.width > 0 && size.height > 0) TouchOrigin.at = TransformOrigin(down.position.x / size.width, down.position.y / size.height)
    }
}

/** Springs up toward the place that was pressed to bring it. */
@Composable
fun Modifier.springsFromTouch(): Modifier {
    val motion = LocalMotion.current
    val from = remember { TouchOrigin.at }
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, if (isCalm(motion)) tween(120) else springAt(motion, 0.72f, 500f)) }
    return graphicsLayer {
        val v = shown.value
        val small = 1f - 0.14f * (1f - v) * travelAt(motion)
        transformOrigin = from
        scaleX = small
        scaleY = small
        alpha = v.coerceIn(0f, 1f)
    }
}

/** What's on a sheet rises into place as it comes up, and its rows follow one another. */
@Composable
fun SheetArrival(content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalListEntrance provides rememberEntrance()) {
        Column(Modifier.appears(rise = 28.dp), content = content)
    }
}

/** What's in a menu slides down from the button as the menu grows from it. */
@Composable
fun MenuArrival(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.appears(rise = (-10).dp), content = content)
}
