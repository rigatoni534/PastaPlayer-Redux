package com.rigatoni534.pastaplayer.ui

import com.rigatoni534.pastaplayer.Device
import androidx.compose.ui.graphics.CompositingStrategy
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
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
    LaunchedEffect(Unit) {
        if (appear.value < 1f) {
            delay(staggerDelay(index, motion))
            appear.animateTo(1f, if (isCalm(motion)) tween(160) else spatial)
        }
    }
    return graphicsLayer {
        val v = appear.value
        val far = 1f - travelAt(motion) * (1f - v)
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
        // A TV is too slow to draw a whole page aside just to fade it.
        if (Device.isTv) compositingStrategy = CompositingStrategy.ModulateAlpha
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

/** Carries the cover that was tapped over to the page it opens. */
object CoverFlight {
    private var key: Any? = null
    private var from = Rect.Zero
    private var at = 0L

    /** The cover of [key] is being left from [from], at [now]. */
    fun leave(key: Any, from: Rect, now: Long) {
        this.key = key
        this.from = from
        at = now
    }

    /** Where the cover of [key] was, if it has only just been left. It's handed out once. */
    fun take(key: Any, now: Long): Rect? {
        if (key != this.key || now - at > 600 || from.width <= 0f) return null
        this.key = null
        return from
    }
}

/** Where a tile's cover is, for [CoverFlight]. */
class CoverSource {
    internal var at: LayoutCoordinates? = null

    /** Call as the page for [key] is opened. */
    fun go(key: Any) {
        val here = at?.takeIf { it.isAttached } ?: return
        CoverFlight.leave(key, Rect(here.positionInRoot(), here.size.toSize()), SystemClock.uptimeMillis())
    }
}

@Composable
fun rememberCoverSource(): CoverSource = remember { CoverSource() }

/** Marks the cover a flight leaves from. */
fun Modifier.coverSource(source: CoverSource): Modifier = onGloballyPositioned { source.at = it }

/** A page's cover: it travels here from the tile that was tapped to open the page. */
@Composable
fun Modifier.coverFlies(key: Any): Modifier {
    val motion = LocalMotion.current
    val from = remember(key) { CoverFlight.take(key, SystemClock.uptimeMillis())?.takeUnless { isCalm(motion) } } ?: return this
    val flown = remember(key) { Animatable(0f) }
    var here by remember(key) { mutableStateOf(Rect.Zero) }
    LaunchedEffect(flown) { flown.animateTo(1f, springAt(motion, 0.82f, 320f)) }
    // Worked out from where it is now, so it lands right while the page is still sliding in.
    return onGloballyPositioned { if (flown.value < 1f) here = Rect(it.positionInRoot(), it.size.toSize()) }
        .graphicsLayer {
            val left = 1f - flown.value
            if (left == 0f || here.width <= 0f) return@graphicsLayer
            transformOrigin = TransformOrigin(0f, 0f)
            val scale = 1f + (from.width / here.width - 1f) * left
            scaleX = scale
            scaleY = scale
            translationX = (from.left - here.left) * left
            translationY = (from.top - here.top) * left
        }
}
