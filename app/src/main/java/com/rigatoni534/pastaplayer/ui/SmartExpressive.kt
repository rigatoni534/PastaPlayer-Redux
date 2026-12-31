package com.rigatoni534.pastaplayer.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.material3.MotionScheme
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import kotlin.math.max

/**
 * Smart Expressive: animations follow what you tapped. Opening a page makes the thing you tapped
 * swell up past the edges of the screen and melt into the new page, which grows out of the same
 * spot; going back shrinks the page into where it came from.
 */
object SmartMotion {
    /** On when the setting is (set by the app theme). */
    var enabled = false

    private var tapped: Rect? = null
    private var tappedAt = 0L
    private var tappedColor = Color.Unspecified

    /** The window's size, for working out where things are relative to the screen. */
    var window = Size.Zero

    /** Where the page that's open came from (window coordinates), while Smart Expressive is on. */
    var from: Rect? = null
        private set
    private var openedAt = 0L

    class Burst(val rect: Rect, val color: Color, val id: Long)

    /** The swell drawn over everything for a moment when a page opens. */
    var burst by mutableStateOf<Burst?>(null)
        private set

    /** Something tappable was pressed (anything; only page changes use it). */
    fun pressed(rect: Rect, color: Color) {
        tapped = rect
        tappedAt = SystemClock.uptimeMillis()
        tappedColor = color
    }

    /** A tap is opening a new page: it grows out of what was just tapped. */
    fun open() {
        val r = tapped?.takeIf { enabled && SystemClock.uptimeMillis() - tappedAt < 1500 }
        tapped = null
        from = r
        openedAt = SystemClock.uptimeMillis()
        if (r != null) burst = Burst(r, tappedColor, SystemClock.uptimeMillis())
    }

    /**
     * The transition for a page change, or null to use the usual one. [forward] is true when
     * opening (growing out of what you tapped) and false when going back (shrinking into it).
     */
    fun <S> AnimatedContentTransitionScope<S>.smartTransform(forward: Boolean, motion: MotionScheme): ContentTransform? {
        val r = from ?: return null
        if (!enabled || window.width <= 0f) return null
        // Opening only right after a tap; going back shrinks into wherever the page came from.
        if (forward && SystemClock.uptimeMillis() - openedAt > 1000) return null
        val origin = TransformOrigin(
            (r.center.x / window.width).coerceIn(0f, 1f),
            (r.center.y / window.height).coerceIn(0f, 1f),
        )
        val small = (r.width / window.width).coerceIn(0.12f, 0.9f)
        return if (forward) {
            (scaleIn(motion.defaultSpatialSpec(), initialScale = small, transformOrigin = origin) +
                fadeIn(motion.defaultEffectsSpec()))
                .togetherWith(fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 1.08f))
        } else {
            (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 1.06f))
                .togetherWith(scaleOut(motion.fastSpatialSpec(), targetScale = small, transformOrigin = origin) + fadeOut(motion.fastEffectsSpec()))
        }
    }
}

/**
 * Marks something tappable that may open a page, so Smart Expressive knows where it is and what
 * color it is when it's pressed.
 */
fun Modifier.smartTap(color: Color = Color.Unspecified): Modifier = composed {
    val fallback = MaterialTheme.colorScheme.primaryContainer
    val holder = remember { arrayOf(Rect.Zero) }
    val c = if (color == Color.Unspecified) fallback else color
    this
        .onGloballyPositioned { holder[0] = it.boundsInWindow() }
        .pointerInput(c) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                SmartMotion.pressed(holder[0], c)
            }
        }
}

/** Remembers the window size. Put it on the app's root. */
fun Modifier.smartRoot(): Modifier = onGloballyPositioned {
    SmartMotion.window = Size(it.size.width.toFloat(), it.size.height.toFloat())
}

/** Draws the swell: what you tapped grows far past the screen's edges while it fades into the new page. */
@Composable
fun SmartBurstOverlay(modifier: Modifier = Modifier) {
    val burst = SmartMotion.burst ?: return
    val t = remember(burst.id) { Animatable(0f) }
    LaunchedEffect(burst.id) { t.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
    if (t.value >= 1f) return
    Canvas(modifier.fillMaxSize()) {
        val p = t.value
        val r = burst.rect
        // Big enough to cover the screen from wherever it started, and then some.
        val far = max(max(r.center.x, size.width - r.center.x), max(r.center.y, size.height - r.center.y))
        val grow = 1f + p * (2.4f * far / max(1f, minOf(r.width, r.height)))
        val w = r.width * (1f + (grow - 1f) * 0.55f)
        val h = r.height * grow
        val corner = 24.dp.rounded().toPx() * (1f + p * 6f)
        drawRoundRect(
            color = burst.color.copy(alpha = (burst.color.alpha * (1f - p)).coerceIn(0f, 1f) * 0.9f),
            topLeft = Offset(r.center.x - w / 2, r.center.y - h / 2),
            size = Size(w, h),
            cornerRadius = CornerRadius(corner, corner),
        )
    }
}
