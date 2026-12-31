package com.rigatoni534.pastaplayer.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import com.rigatoni534.pastaplayer.ui.rounded
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The mini player and the full player are one thing in two sizes. [progress] says how far it is
 * from the one (0) to the other (1); everything on both is placed from it: the panel grows out of
 * the mini player's own shape, and its cover and title travel to their places on the full player.
 * Taps, drags and the back gesture all just move [progress].
 */
@Stable
class PlayerSheet internal constructor(open: Boolean, private val scope: CoroutineScope) {
    var open by mutableStateOf(open)
        private set
    val progress = Animatable(if (open) 1f else 0f)

    /** Any of the full player is showing. */
    val showing by derivedStateOf { this.open || progress.value > 0.001f }

    /** The full player covers everything, so nothing under it needs to move. */
    val covering by derivedStateOf { progress.value > 0.999f }

    internal var spec: AnimationSpec<Float> = spring(0.85f, 300f)

    // Where the mini player and what's on it are, relative to the app's window.
    internal var mini by mutableStateOf(Rect.Zero)
    internal var miniCover by mutableStateOf(Rect.Zero)
    internal var miniTitle by mutableStateOf(Rect.Zero)
    internal var miniRadius = 0f

    /** How far round the mini player's cover has turned, in degrees. */
    internal var miniSpin: () -> Float = { 0f }

    /** The full player's own coordinates, to place things in. */
    internal var root: LayoutCoordinates? = null

    /** 0..1, without a spring's overshoot. */
    val p: Float get() = progress.value.coerceIn(0f, 1f)

    /** How far through [from]..[to] of the way open it is, eased. */
    fun stage(from: Float, to: Float): Float {
        val x = ((p - from) / (to - from)).coerceIn(0f, 1f)
        return x * x * (3 - 2 * x)
    }

    fun settle(open: Boolean, velocity: Float = 0f) {
        this.open = open
        scope.launch { progress.animateTo(if (open) 1f else 0f, spec, velocity) }
    }

    fun open() = settle(true)
    fun close() = settle(false)

    /** Gone at once (the queue was cleared, so there's no mini player to go back to). */
    fun reset() {
        open = false
        scope.launch { progress.snapTo(0f) }
    }

    /** Dragged by [dy] pixels (up is negative) over a screen [height] tall. */
    fun drag(dy: Float, height: Float) {
        if (height <= 0f) return
        scope.launch { progress.snapTo((progress.value - dy / (height * 0.85f)).coerceIn(0f, 1f)) }
    }

    /** Let go of, moving at [velocity] pixels a second. */
    fun drop(velocity: Float, height: Float) {
        val v = -velocity / height.coerceAtLeast(1f)
        val to = when {
            v > 0.8f -> true
            v < -0.8f -> false
            else -> progress.value > if (open) 0.75f else 0.25f
        }
        settle(to, v)
    }

    /** The panel: from the mini player's shape to the whole screen. */
    internal val shape = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
            val t = p
            val from = mini.takeIf { it.width > 0f }
                ?: with(density) { Rect(18f * this.density, size.height - 160f * this.density, size.width - 18f * this.density, size.height - 96f * this.density) }
            val r = lerp(miniRadius, with(density) { 40.dp.rounded().toPx() }, stage(0f, 0.3f)) * (1f - stage(0.7f, 1f))
            return Outline.Rounded(RoundRect(lerp(from, Rect(0f, 0f, size.width, size.height), t), CornerRadius(r, r)))
        }
    }
}

internal fun lerp(a: Rect, b: Rect, t: Float) =
    Rect(lerp(a.left, b.left, t), lerp(a.top, b.top, t), lerp(a.right, b.right, t), lerp(a.bottom, b.bottom, t))

@Composable
fun rememberPlayerSheet(spec: AnimationSpec<Float>): PlayerSheet {
    val scope = rememberCoroutineScope()
    var saved by rememberSaveable { mutableStateOf(false) }
    val sheet = remember { PlayerSheet(saved, scope) }
    SideEffect {
        sheet.spec = spec
        saved = sheet.open
    }
    return sheet
}

/** Tells the sheet where a part of the mini player is. */
internal fun Modifier.miniPart(report: (Rect) -> Unit): Modifier = onGloballyPositioned { c ->
    if (!c.isAttached) return@onGloballyPositioned
    var root: LayoutCoordinates = c
    while (true) root = root.parentLayoutCoordinates ?: break
    report(root.localBoundingBoxOf(c, clipBounds = false))
}

/** Travels here from [from] (a part of the mini player) as the sheet opens, growing on the way. */
internal fun Modifier.travelsFrom(sheet: PlayerSheet, from: () -> Rect): Modifier {
    var rest = Rect.Zero
    return onPlaced { c -> sheet.root?.takeIf { it.isAttached }?.let { rest = it.localBoundingBoxOf(c, clipBounds = false) } }
        .graphicsLayer {
            val t = 1f - sheet.p
            val start = from()
            if (t <= 0f || start.height <= 0f || rest.height <= 0f) return@graphicsLayer
            translationX = (start.center.x - rest.center.x) * t
            translationY = (start.center.y - rest.center.y) * t
            val s = lerp(1f, (start.height / rest.height).coerceIn(0.3f, 1f), t)
            scaleX = s
            scaleY = s
        }
}

/** Fades in over part of the way open, rising the last bit into place. */
internal fun Modifier.appearsWith(sheet: PlayerSheet, from: Float, to: Float, rise: Float = 0f): Modifier = graphicsLayer {
    val f = sheet.stage(from, to)
    alpha = f
    translationY = (1f - f) * rise * density
}
