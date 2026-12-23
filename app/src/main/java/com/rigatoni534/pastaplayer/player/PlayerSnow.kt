package com.rigatoni534.pastaplayer.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** How the snow falls on the player, from settings. */
data class PlayerSnowPrefs(val speed: Float = 1f, val amount: Float = 1f, val pile: Boolean = true)

/**
 * Snow for the full player: it falls behind the cover, the lyrics and the controls, and some of it
 * lands on top of the cover and builds up into a small drift, which slips off when the cover moves.
 */
@Stable
internal class PlayerSnow {
    private val most = 90
    private val x = FloatArray(most)
    private val y = FloatArray(most)
    private val r = FloatArray(most)
    private val sway = FloatArray(most)
    private val fall = FloatArray(most)
    /** Whether this flake will land on the cover, if it's over it. */
    private val lands = BooleanArray(most)
    private var count = 0
    private var ready = false
    private val random = Random(7)

    /** The drift's height in each column along the cover's top edge, in dp. */
    val drift = FloatArray(48)
    private var lastCover = Rect.Zero
    var frame by mutableLongStateOf(0L)
        private set
    private var time = 0f

    private fun reset(i: Int, w: Float, top: Float) {
        x[i] = random.nextFloat() * w * 1.1f - w * 0.05f
        y[i] = top
        r[i] = 1.3f + random.nextFloat() * random.nextFloat() * 3.2f
        sway[i] = random.nextFloat() * 6.28f
        // Bigger flakes are nearer, so they fall faster.
        fall[i] = 26f + r[i] * 13f + random.nextFloat() * 10f
        lands[i] = random.nextFloat() < 0.6f
    }

    /** Moves everything on by [dt] seconds. [cover] is where the cover is now, or null if it can't hold snow. */
    fun step(dt: Float, w: Float, h: Float, density: Float, prefs: PlayerSnowPrefs, cover: Rect?, corner: Float) {
        if (w <= 0f || h <= 0f) return
        count = (42 * prefs.amount).toInt().coerceIn(8, most)
        if (!ready) {
            for (i in 0 until most) reset(i, w, random.nextFloat() * h)
            ready = true
        }
        time += dt
        for (i in 0 until count) {
            val before = y[i]
            y[i] += fall[i] * prefs.speed * density * dt
            x[i] += sin(time * 0.8f + sway[i]) * 9f * density * dt
            if (prefs.pile && cover != null && lands[i] && x[i] > cover.left + corner * 0.35f && x[i] < cover.right - corner * 0.35f) {
                val c = (((x[i] - cover.left) / cover.width) * drift.size).toInt().coerceIn(0, drift.lastIndex)
                val top = cover.top + sink((c + 0.5f) / drift.size * cover.width, cover.width, corner) - drift[c] * density
                if (before <= top && y[i] >= top) {
                    land(c, r[i])
                    reset(i, w, -10f * density)
                }
            }
            if (y[i] > h + 10f * density) reset(i, w, -10f * density)
        }
        settle(dt, cover, density)
        frame++
    }

    /** How far below the cover's top edge its rounded corner is, [at] this far along. */
    fun sink(at: Float, width: Float, corner: Float): Float {
        val d = min(at, width - at)
        if (d >= corner) return 0f
        val k = corner - d
        return corner - sqrt((corner * corner - k * k).coerceAtLeast(0f))
    }

    private fun land(c: Int, size: Float) {
        // The higher it already is, the less each flake adds: it stays a dusting.
        val add = size * 0.42f * (1f - drift[c] / MostDp).coerceIn(0f, 1f)
        for (k in -2..2) if (c + k in drift.indices) drift[c + k] += add * (1f - kotlin.math.abs(k) * 0.3f)
    }

    private fun settle(dt: Float, cover: Rect?, density: Float) {
        // Moving the cover (skipping, opening the lyrics) shakes the snow off.
        val moved = cover == null || kotlin.math.abs(cover.top - lastCover.top) + kotlin.math.abs(cover.left - lastCover.left) > 1.5f * density
        lastCover = cover ?: Rect.Zero
        for (c in drift.indices) {
            val l = drift[maxOf(c - 1, 0)]
            val n = drift[minOf(c + 1, drift.lastIndex)]
            drift[c] += ((l + n) / 2 - drift[c]) * (dt * 0.25f).coerceAtMost(0.5f)
            // It rests less well toward the round corners.
            val edge = min(c, drift.lastIndex - c) / 6f
            val most = MostDp * edge.coerceIn(0f, 1f)
            if (drift[c] > most) drift[c] += (most - drift[c]) * (dt * 2f).coerceAtMost(1f)
            if (moved) drift[c] *= (1f - dt * 5f).coerceIn(0f, 1f)
        }
    }

    fun shed() {
        for (c in drift.indices) drift[c] *= 0.25f
    }

    fun flakes(draw: (x: Float, y: Float, r: Float) -> Unit) {
        for (i in 0 until count) draw(x[i], y[i], r[i])
    }

    companion object {
        const val MostDp = 11f
    }
}

/** Runs [snow] while [running], and draws what's falling. Goes behind the cover and the lyrics. */
@Composable
internal fun FallingSnow(snow: PlayerSnow, prefs: PlayerSnowPrefs, running: Boolean, cover: () -> Rect?, corner: () -> Float, album: Any?, modifier: Modifier = Modifier) {
    val area = remember { floatArrayOf(0f, 0f, 1f) }
    // The loop below outlives changes of size, so it always asks for the newest cover.
    val coverNow by rememberUpdatedState(cover)
    val cornerNow by rememberUpdatedState(corner)
    LaunchedEffect(running, prefs) {
        var last = 0L
        while (running) withFrameNanos { t ->
            val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(0.05f)
            last = t
            snow.step(dt, area[0], area[1], area[2], prefs, coverNow(), cornerNow())
        }
    }
    LaunchedEffect(album) { snow.shed() }
    Canvas(modifier.fillMaxSize()) {
        area[0] = size.width
        area[1] = size.height
        area[2] = density
        if (snow.frame < 0) return@Canvas // read, so it redraws every step
        snow.flakes { x, y, r ->
            val px = r * density
            drawCircle(Color(0xFF6E7F96), px + 0.6f * density, Offset(x, y), alpha = 0.18f)
            drawCircle(Color.White, px, Offset(x, y), alpha = 0.85f)
        }
    }
}

/** The drift on top of the cover. Goes over the cover. */
@Composable
internal fun CoverDrift(snow: PlayerSnow, cover: () -> Rect?, corner: () -> Float, alpha: () -> Float, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        if (snow.frame < 0) return@Canvas
        val c = cover() ?: return@Canvas
        val a = alpha()
        val h = snow.drift
        if (a <= 0.01f || h.none { it > 0.4f }) return@Canvas
        val round = corner()
        val inset = round * 0.3f
        val n = h.size
        fun px(i: Int) = c.left + inset + (c.width - inset * 2) * i / (n - 1)
        fun ground(i: Int) = c.top + snow.sink(px(i) - c.left, c.width, round) + 2.5f * density * min(1f, h[i] / 2f)
        fun top(i: Int) = c.top + snow.sink(px(i) - c.left, c.width, round) - h[i] * density
        val path = Path()
        path.moveTo(px(0), ground(0))
        for (i in 0 until n - 1) path.quadraticTo(px(i), top(i), (px(i) + px(i + 1)) / 2, (top(i) + top(i + 1)) / 2)
        path.lineTo(px(n - 1), ground(n - 1))
        for (i in n - 1 downTo 0) path.lineTo(px(i), ground(i))
        path.close()
        drawPath(path, Color(0xFF6E7F96), alpha = 0.3f * a, style = Stroke(1.2f * density))
        drawPath(
            path,
            Brush.verticalGradient(listOf(Color.White, Color(0xFFD9E4F1)), startY = c.top - PlayerSnow.MostDp * density, endY = c.top + 6f * density),
            alpha = a,
        )
    }
}
