@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.extras

import com.rigatoni534.pastaplayer.ui.keepMoving
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.graphics.shapes.toPath
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Snowfall rate slider values from here up are a Superstorm. */
const val SuperstormFrom = 2.1f

/** Flakes multiplier for a rate slider value: a Superstorm is 8× a full Blizzard (2×). */
fun snowAmount(rate: Float): Float = if (rate >= SuperstormFrom) 16f else rate

/** Snowfall can be turned on from December 1 through February 1. */
fun snowSeason(d: LocalDate = LocalDate.now()): Boolean =
    d.monthValue == 12 || d.monthValue == 1 || (d.monthValue == 2 && d.dayOfMonth == 1)

/**
 * The snow: flakes that fall the way your phone is tilted, drift side to side, and pile up along
 * whichever edge is down. Tilt and the pile slides over; turn the phone over and it falls off;
 * shake it and the snow flies everywhere.
 */
private class Snow(private val dp: Float) {
    val n = 2500
    /** How many flakes are falling (the snowfall rate). */
    var active = 150
    /** Fall speed multiplier. */
    var speed = 1f
    /** Snow on the ground stays: tilting still slides it around, but nothing removes it. */
    var stick = false
    /** A saved pile (heights in dp), put back once we know the width. */
    var pendingRestore: FloatArray? = null
    val x = FloatArray(n)
    val y = FloatArray(n)
    val vx = FloatArray(n)
    val vy = FloatArray(n)
    val r = FloatArray(n) { (1.1f + Random.nextFloat() * Random.nextFloat() * 2.8f) * dp }
    private val phase = FloatArray(n) { Random.nextFloat() * 6.28f }
    private val sway = FloatArray(n) { 0.6f + Random.nextFloat() * 1.4f }
    /** Expressive bits: which shape each flake is, how it spins, its tint and its jelly wobble. */
    val shape = IntArray(n) { Random.nextInt(FlakeShapeCount) }
    val angle = FloatArray(n) { Random.nextFloat() * 360f }
    private val baseSpin = FloatArray(n) { (Random.nextFloat() - 0.5f) * 160f }
    private val spin = baseSpin.copyOf()
    val tint = FloatArray(n) { Random.nextFloat() * Random.nextFloat() }
    /** Squish: a spring per flake, kicked when it's shaken or bumps the pile. */
    val squish = FloatArray(n)
    private val squishV = FloatArray(n)
    /** The pile's surface wobbles like jelly: an offset per column, rippling to its neighbors. */
    var bump = FloatArray(0)
    private var bumpV = FloatArray(0)

    var w = 0f
    var h = 0f
    val colW = 6f * dp
    var pile = FloatArray(0)
    /** As high as the screen: snow builds up for as long as it falls. */
    private var maxPile = 46f * dp
    /** The deepest the pile may get, in dp; 0 for as high as the screen. */
    var deepest = 0f

    // ---- Snow that builds up anywhere (Keep it between visits) ----
    /** The ground is a grid of snow that can fill the whole screen and slides with gravity. */
    var gridMode = false
    val cell = 4f * dp
    var gw = 0
    var gh = 0
    var grid = ByteArray(0)
    private var movedAt = IntArray(0)
    private var tick = 0
    /** Changed since the last draw. */
    var gridDirty = true
    /** Nothing moved last time and gravity hasn't turned, so there's nothing to do. */
    private var settled = false
    private var lastDir = -1
    private var settleAcc = 0f
    private var depthBuf = IntArray(0)
    /** Scratch space for how deep each cell of snow is, reused between frames. */
    fun depthScratch(size: Int): IntArray {
        if (depthBuf.size != size) depthBuf = IntArray(size)
        return depthBuf
    }

    /** A saved grid, put back once we know the size. */
    var pendingGrid: String? = null
    /** Which way is down for the grid, one cell at a time. */
    var gdx = 0
    var gdy = 1

    /** Gravity on the screen, in g: +y is down the screen. */
    var gx = 0f
    var gy = 1f
    /** Set by a shake; used up on the next step. */
    var shake = 0f
    private var shedBudget = 0f

    fun resize(width: Float, height: Float) {
        if (width == w && height == h) return
        val first = w == 0f
        w = width
        h = height
        maxPile = if (deepest > 0f) deepest * dp else max(46f * dp, h)
        if (gridMode) setUpGrid()
        val cols = ceil(w / colW).toInt() + 1
        if (pile.size != cols) {
            pile = FloatArray(cols)
            bump = FloatArray(cols)
            bumpV = FloatArray(cols)
        }
        pendingRestore?.let { saved ->
            if (saved.isNotEmpty()) for (c in 0 until cols) {
                pile[c] = min(maxPile, saved[(c.toLong() * saved.size / cols).toInt().coerceIn(0, saved.lastIndex)] * dp)
            }
            pendingRestore = null
        }
        if (first) for (i in 0 until n) {
            x[i] = Random.nextFloat() * w
            y[i] = Random.nextFloat() * h
        }
    }

    private fun respawn(i: Int, ex: Float, ey: Float) {
        val m = 8f * dp
        val ax = abs(ex)
        val ay = abs(ey)
        if (Random.nextFloat() * (ax + ay + 1e-3f) < ay) {
            x[i] = Random.nextFloat() * w
            y[i] = if (ey >= 0) -m else h + m
        } else {
            x[i] = if (ex >= 0) -m else w + m
            y[i] = Random.nextFloat() * h
        }
        vx[i] = ex * 30f * dp
        vy[i] = ey * 30f * dp
    }

    /** Throws a flake off the pile at column [c] (with a kick of [speed] against gravity). */
    private fun launch(c: Int, speed: Float) {
        val i = Random.nextInt(active)
        x[i] = (c + Random.nextFloat()) * colW
        y[i] = h - pile[c] - r[i]
        val a = (Random.nextFloat() - 0.5f) * 1.6f
        vx[i] = -gx * speed + a * speed * 0.6f
        vy[i] = -gy * speed - Random.nextFloat() * speed * 0.3f
    }

    fun step(dt: Float, piling: Boolean) {
        if (w == 0f) return
        if (gridMode) {
            setUpGrid()
            gravityCells()
        }
        // Lying flat, there's no "down" on the screen: let the snow drift down gently anyway.
        var ex = gx
        var ey = gy
        val mag = hypot(ex, ey)
        if (mag < 0.35f) ey += 0.35f - mag
        val len = max(hypot(ex, ey), 0.01f)
        val px = -ey / len
        val py = ex / len
        val drag = min(1f, dt * 2.5f)
        val cols = pile.size

        if (shake > 0f) {
            // Shaken: everything on the ground flies up, and the air gets stirred.
            if (!stick && gridMode) shakeGrid(shake)
            if (!stick && !gridMode) for (c in 0 until cols) {
                var k = (pile[c] / (2f * dp)).toInt().coerceAtMost(3)
                while (k-- > 0) launch(c, 420f * dp * shake)
                pile[c] *= 0.15f
            }
            for (i in 0 until active) {
                vx[i] += (Random.nextFloat() - 0.5f) * 500f * dp * shake
                vy[i] += (Random.nextFloat() - 0.5f) * 500f * dp * shake
                squishV[i] += (Random.nextFloat() - 0.3f) * 40f * shake
                spin[i] += (Random.nextFloat() - 0.5f) * 600f * shake
            }
            for (c in 0 until cols) bumpV[c] += (Random.nextFloat() - 0.5f) * 300f * dp * shake
            shake = 0f
        }

        for (i in 0 until active) {
            val fall = (26f + r[i] / dp * 13f) * dp * speed
            phase[i] += dt * sway[i] * (0.5f + speed * 0.5f)
            val s = sin(phase[i]) * 16f * dp
            val tx = ex * fall + px * s
            val ty = ey * fall + py * s
            vx[i] += (tx - vx[i]) * drag
            vy[i] += (ty - vy[i]) * drag
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
            // Spin at its own pace (settling back after a shake), and wobble back from any squish.
            spin[i] += (baseSpin[i] - spin[i]) * min(1f, dt * 0.8f)
            angle[i] = (angle[i] + spin[i] * dt) % 360f
            squishV[i] += (-170f * squish[i] - 7f * squishV[i]) * dt
            squish[i] += squishV[i] * dt

            val m = 10f * dp
            if (x[i] < -m) x[i] += w + 2 * m else if (x[i] > w + m) x[i] -= w + 2 * m

            if (piling && gridMode) {
                if (landOnGrid(x[i], y[i])) {
                    respawn(i, ex, ey)
                    continue
                }
            } else if (piling && gy > 0.25f && y[i] > 0f) {
                val c = (x[i] / colW).toInt().coerceIn(0, cols - 1)
                if (y[i] + r[i] >= h - pile[c] - bump[c]) {
                    // A flake's worth of snow, packed loosely; the surface jiggles where it lands.
                    pile[c] = min(maxPile, pile[c] + r[i] * r[i] * 1.1f / colW)
                    bumpV[c] -= vy[i] * 0.35f * (r[i] / (3f * dp))
                    respawn(i, ex, ey)
                    continue
                }
            }
            if (y[i] > h + m || y[i] < -m * 3) respawn(i, ex, ey)
        }

        if (gridMode) {
            if (!piling) {
                if (grid.any { it.toInt() != 0 }) clear()
                return
            }
            // The snow slides about 40 cells a second.
            settleAcc += dt
            while (settleAcc >= 1f / 40f) {
                settle()
                settleAcc -= 1f / 40f
            }
            return
        }
        if (!piling) {
            pile.fill(0f)
            return
        }
        // Jelly surface: each column springs back and tugs its neighbors, so bumps ripple outward.
        for (c in 0 until cols) {
            val left = if (c > 0) bump[c - 1] else bump[c]
            val right = if (c < cols - 1) bump[c + 1] else bump[c]
            val a = -90f * bump[c] + 900f * (left + right - 2 * bump[c]) / (cols.coerceAtLeast(1) / 40f + 1f) - 6f * bumpV[c]
            bumpV[c] += a * dt
        }
        val limit = 10f * dp
        for (c in 0 until cols) {
            bump[c] = (bump[c] + bumpV[c] * dt).coerceIn(-limit, limit)
            // No pile, nothing to wobble.
            if (pile[c] < 1f * dp) bump[c] *= pile[c] / (1f * dp)
        }
        // The pile settles: snow slides off steep bits, and toward whichever side is tilted down.
        val slope = 0.9f * colW
        val bias = gx * 1.4f * colW
        repeat(2) {
            for (c in 0 until cols - 1) {
                val d = pile[c] - pile[c + 1]
                val right = slope - bias
                val left = slope + bias
                // Only as much as there's room for, so sliding never loses snow.
                if (d > right) {
                    val move = minOf(pile[c], (d - right) * 0.25f, maxPile - pile[c + 1]).coerceAtLeast(0f)
                    pile[c] -= move
                    pile[c + 1] += move
                } else if (-d > left) {
                    val move = minOf(pile[c + 1], (-d - left) * 0.25f, maxPile - pile[c]).coerceAtLeast(0f)
                    pile[c + 1] -= move
                    pile[c] += move
                }
            }
        }
        // Upside down: it all falls off, a bit at a time.
        if (gy < -0.25f && !stick) {
            for (c in 0 until cols) {
                if (pile[c] <= 0f) continue
                val shed = min(pile[c], max(0.4f * dp, pile[c] * dt * 2f))
                pile[c] -= shed
                shedBudget += shed
                while (shedBudget > 1.5f * dp) {
                    launch(c, 40f * dp)
                    shedBudget -= 1.5f * dp
                }
            }
        }
    }

    private fun setUpGrid() {
        if (w == 0f) return
        val nw = ceil(w / cell).toInt().coerceAtLeast(1)
        val nh = ceil(h / cell).toInt().coerceAtLeast(1)
        if (nw == gw && nh == gh) return
        val old = grid
        val ow = gw
        val oh = gh
        gw = nw
        gh = nh
        grid = ByteArray(nw * nh)
        movedAt = IntArray(nw * nh)
        // Turned the phone: keep the snow, stretched to the new shape; gravity sorts out the rest.
        if (ow > 0 && oh > 0) for (y in 0 until gh) for (x in 0 until gw) {
            grid[x + y * gw] = old[(x * ow / gw) + (y * oh / gh) * ow]
        }
        pendingGrid?.let { restoreGrid(it) }
        pendingGrid = null
        settled = false
        gridDirty = true
    }

    private fun inside(x: Int, y: Int) = x >= 0 && y >= 0 && x < gw && y < gh

    private fun freeAt(x: Int, y: Int): Int = if (!inside(x, y)) -1 else (x + y * gw).let { if (grid[it].toInt() == 0) it else -1 }

    /** Snow at a spot on the screen? */
    fun covered(px: Float, py: Float): Boolean {
        if (gridMode) {
            val x = (px / cell).toInt()
            val y = (py / cell).toInt()
            return inside(x, y) && grid[x + y * gw].toInt() != 0
        }
        if (pile.isEmpty()) return false
        val c = (px / colW).toInt().coerceIn(0, pile.lastIndex)
        return pile[c] > h - py
    }

    private fun gravityCells() {
        val mag = hypot(gx, gy)
        if (mag < 0.3f) {
            gdx = 0
            gdy = 0
            return
        }
        gdx = if (abs(gx) > 0.38f * mag) (if (gx > 0) 1 else -1) else 0
        gdy = if (abs(gy) > 0.38f * mag) (if (gy > 0) 1 else -1) else 0
    }

    /** Lets the snow slide one cell toward "down" (or down a slope beside it). */
    private fun settle() {
        if (gdx == 0 && gdy == 0) return
        val dirKey = (gdx + 1) * 3 + (gdy + 1)
        if (settled && dirKey == lastDir) return
        lastDir = dirKey
        tick++
        val dx = gdx
        val dy = gdy
        // The two diagonals either side of down.
        val ax = Integer.signum(dx - dy)
        val ay = Integer.signum(dy + dx)
        val bx = Integer.signum(dx + dy)
        val by = Integer.signum(dy - dx)
        var any = false
        val ys: IntProgression = if (dy > 0) (gh - 1 downTo 0) else (0 until gh)
        val xs: IntProgression = if (dx > 0) (gw - 1 downTo 0) else (0 until gw)
        for (y in ys) for (x in xs) {
            val i = x + y * gw
            if (grid[i].toInt() == 0 || movedAt[i] == tick) continue
            var t = freeAt(x + dx, y + dy)
            if (t < 0) {
                val first = Random.nextBoolean()
                t = if (first) freeAt(x + ax, y + ay) else freeAt(x + bx, y + by)
                if (t < 0) t = if (first) freeAt(x + bx, y + by) else freeAt(x + ax, y + ay)
            }
            if (t >= 0) {
                grid[i] = 0
                grid[t] = 1
                movedAt[t] = tick
                any = true
            }
        }
        settled = !any
        if (any) gridDirty = true
    }

    /** A flake landing at ([px], [py]) on the grid. True if it became snow on the ground. */
    private fun landOnGrid(px: Float, py: Float): Boolean {
        val cx = kotlin.math.floor(px / cell).toInt()
        val cy = kotlin.math.floor(py / cell).toInt()
        if (!inside(cx, cy)) return false
        val fx = if (gdx == 0 && gdy == 0) 0 else gdx
        val fy = if (gdx == 0 && gdy == 0) 1 else gdy
        val i = cx + cy * gw
        if (grid[i].toInt() != 0) {
            // Fell into snow: it lands on top instead.
            var bx = cx
            var by = cy
            repeat(16) {
                bx -= fx
                by -= fy
                if (!inside(bx, by)) return true
                val j = bx + by * gw
                if (grid[j].toInt() == 0) {
                    grid[j] = 1
                    settled = false
                    gridDirty = true
                    return true
                }
            }
            return true
        }
        if (freeAt(cx + fx, cy + fy) < 0) {
            grid[i] = 1
            settled = false
            gridDirty = true
            return true
        }
        return false
    }

    /** Shaken: some of the snow on the grid flies back up. */
    private fun shakeGrid(power: Float) {
        if (grid.isEmpty()) return
        var budget = (60 * power).toInt()
        var tries = 0
        while (budget > 0 && tries++ < 4000) {
            val i = Random.nextInt(grid.size)
            if (grid[i].toInt() == 0) continue
            grid[i] = 0
            val f = Random.nextInt(active)
            x[f] = (i % gw + 0.5f) * cell
            y[f] = (i / gw + 0.5f) * cell
            vx[f] = (Random.nextFloat() - 0.5f) * 700f * dp * power - gx * 300f * dp * power
            vy[f] = (Random.nextFloat() - 0.5f) * 700f * dp * power - gy * 300f * dp * power
            budget--
        }
        settled = false
        gridDirty = true
    }

    fun savedGrid(): String {
        val bits = ByteArray((grid.size + 7) / 8)
        for (i in grid.indices) if (grid[i].toInt() != 0) bits[i shr 3] = (bits[i shr 3].toInt() or (1 shl (i and 7))).toByte()
        return "$gw,$gh," + android.util.Base64.encodeToString(bits, android.util.Base64.NO_WRAP)
    }

    private fun restoreGrid(saved: String) {
        runCatching {
            val parts = saved.split(',', limit = 3)
            val ow = parts[0].toInt()
            val oh = parts[1].toInt()
            val bits = android.util.Base64.decode(parts[2], android.util.Base64.NO_WRAP)
            for (y in 0 until gh) for (x in 0 until gw) {
                val j = (x * ow / gw) + (y * oh / gh) * ow
                if ((bits.getOrNull(j shr 3)?.toInt() ?: 0) and (1 shl (j and 7)) != 0) grid[x + y * gw] = 1
            }
        }
    }

    fun clear() {
        grid.fill(0)
        gridDirty = true
        settled = false
        pile.fill(0f)
        bump.fill(0f)
        bumpV.fill(0f)
    }

    /** The pile's heights in dp, for saving. */
    fun saved(): String = pile.joinToString(",") { "%.1f".format(java.util.Locale.ROOT, it / dp) }
}

/** Clear snow buttons bump this; every snowfall sweeps its pile away. */
object SnowBus {
    var clears by mutableIntStateOf(0)

    fun clearAll(context: android.content.Context) {
        context.getSharedPreferences("snowfall", android.content.Context.MODE_PRIVATE).edit().clear().apply()
        clears++
    }
}

/**
 * Icons that show through the snow as if someone drew them in it with a finger: the bottom bar's
 * icons, once the snow is deep enough to cover them.
 */
object SnowCarve {
    class Mark(var rect: androidx.compose.ui.geometry.Rect, var painter: androidx.compose.ui.graphics.painter.Painter, val seed: Int)
    val marks = java.util.concurrent.ConcurrentHashMap<Any, Mark>()
}

/** Draws this icon into the snow when the snow covers it. */
@Composable
fun Modifier.snowCarve(painter: androidx.compose.ui.graphics.painter.Painter): Modifier {
    val key = remember { Any() }
    androidx.compose.runtime.SideEffect { SnowCarve.marks[key]?.painter = painter }
    DisposableEffect(key) { onDispose { SnowCarve.marks.remove(key) } }
    return onGloballyPositioned { c ->
        val r = c.boundsInRoot()
        val m = SnowCarve.marks[key]
        if (m == null) SnowCarve.marks[key] = SnowCarve.Mark(r, painter, key.hashCode()) else m.rect = r
    }
}

/** Expressive flakes: soft Material shapes instead of dots. */
private val FlakeShapes = listOf(
    MaterialShapes.Flower, MaterialShapes.Sunny, MaterialShapes.Cookie12Sided, MaterialShapes.SoftBurst,
    MaterialShapes.Cookie6Sided, MaterialShapes.Puffy, MaterialShapes.Clover4Leaf,
)
private val FlakeShapeCount = FlakeShapes.size

/** Snow over the whole app. Doesn't catch touches; pauses when the app isn't on screen. */
/**
 * Cuts the smoothly scaled-up snow field at half strength, so the drift gets a crisp, round,
 * anti-aliased edge. The shadow version keeps only a faint dark copy for light backgrounds.
 */
private fun snowThreshold(shadow: Boolean): androidx.compose.ui.graphics.ColorFilter {
    val k = 14f
    val off = -0.47f * k * 255f
    val m = if (shadow) floatArrayOf(
        0f, 0f, 0f, 0f, 30f,
        0f, 0f, 0f, 0f, 40f,
        0f, 0f, 0f, 0f, 60f,
        0f, 0f, 0f, 0.6f, -0.6f * 0.25f * 255f,
    ) else floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, k, off,
    )
    return androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(m))
}

@Composable
fun SnowfallOverlay(
    pileUp: Boolean,
    modifier: Modifier = Modifier,
    /** Fall speed multiplier. */
    speed: Float = 1f,
    /** How much snow falls (1 = normal). */
    rate: Float = 1f,
    /** Keep the pile between app opens. */
    keep: Boolean = false,
    /** Nothing removes the pile (shaking, turning over); it still slides when you tilt. */
    stick: Boolean = false,
    /** Which pile this is, for saving. */
    saveKey: String = "app",
    /** Fewer flakes than [rate] says (for small areas). */
    scale: Float = 1f,
    /** Something covers all of it, so it can hold still. */
    covered: Boolean = false,
    /** The deepest the pile may get, in dp: for a screen that can't be tilted or shaken clear. 0 for no limit. */
    deepest: Float = 0f,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val dp = LocalDensity.current.density
    val prefs = remember { context.getSharedPreferences("snowfall", android.content.Context.MODE_PRIVATE) }
    val snow = remember {
        Snow(dp).apply {
            gridMode = keep && pileUp
            if (keep) {
                pendingRestore = prefs.getString("pile_$saveKey", null)
                    ?.split(',')?.mapNotNull { it.toFloatOrNull() }?.toFloatArray()
                pendingGrid = prefs.getString("grid_$saveKey", null)
            }
        }
    }
    snow.gridMode = keep && pileUp
    snow.speed = speed
    snow.active = (150 * snowAmount(rate) * scale).toInt().coerceIn(10, snow.n)
    snow.stick = stick
    snow.deepest = deepest
    val keepNow by rememberUpdatedState(keep)
    // Clear snow from Extras sweeps this pile away too.
    val clearsAtStart = remember { SnowBus.clears }
    LaunchedEffect(SnowBus.clears) { if (SnowBus.clears != clearsAtStart) snow.clear() }
    var frame by remember { mutableLongStateOf(0L) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateFlow.collectAsState()
    val running = state.isAtLeast(Lifecycle.State.RESUMED) && !covered
    val piling by rememberUpdatedState(pileUp)

    DisposableEffect(running) {
        val sm = context.getSystemService(SensorManager::class.java)
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val smooth = floatArrayOf(0f, 9.81f, 0f)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val v = e.values
                // Low-pass for gravity; what's left over is the shaking.
                for (k in 0..2) smooth[k] += (v[k] - smooth[k]) * 0.15f
                val jx = v[0] - smooth[0]
                val jy = v[1] - smooth[1]
                val jz = v[2] - smooth[2]
                val jolt = sqrt(jx * jx + jy * jy + jz * jz)
                if (jolt > 14f) snow.shake = min(1.6f, jolt / 18f)
                // The sensor reads "up"; snow falls the other way. Turn it to the screen's axes.
                val mx = smooth[0] / 9.81f
                val my = smooth[1] / 9.81f
                @Suppress("DEPRECATION")
                when (view.display?.rotation ?: Surface.ROTATION_0) {
                    Surface.ROTATION_90 -> { snow.gx = -my; snow.gy = -mx }
                    Surface.ROTATION_180 -> { snow.gx = mx; snow.gy = -my }
                    Surface.ROTATION_270 -> { snow.gx = my; snow.gy = mx }
                    else -> { snow.gx = -mx; snow.gy = my }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (running && accel != null) sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME)
        onDispose {
            sm?.unregisterListener(listener)
            // Leaving: save the pile for next time (or forget it).
            if (running) {
                val e = prefs.edit()
                if (keepNow && snow.gridMode && snow.grid.isNotEmpty()) e.putString("grid_$saveKey", snow.savedGrid()).remove("pile_$saveKey")
                else if (keepNow && snow.pile.isNotEmpty()) e.putString("pile_$saveKey", snow.saved())
                else e.remove("pile_$saveKey").remove("grid_$saveKey")
                e.apply()
            }
        }
    }

    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = 0L
        run {
            keepMoving { t ->
                val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(0.05f)
                last = t
                // Small steps keep fast tilts from tunnelling flakes through the pile.
                var left = dt
                while (left > 0f) {
                    val h = min(left, 1f / 60f)
                    snow.step(h, piling)
                    left -= h
                }
                frame = t
            }
        }
    }

    val colors = MaterialTheme.colorScheme
    val edge = Color(0xFF6E7F96).copy(alpha = 0.32f)
    val accent = colors.primaryContainer
    val accent2 = colors.tertiaryContainer
    val pileTop = Color.White
    val pileBottom = Color(0xFFC4D2E4)
    val shapes = remember { FlakeShapes.map { it.toPath().asComposePath() } }
    val fills = remember(accent, accent2) {
        // White snow, a few flakes with the faintest cool blue.
        Array(snow.n) { i -> lerp(Color.White, Color(0xFFD6E4F5), snow.tint[i] * 0.6f) }
    }
    // The grid of snow on the ground, as a tiny picture scaled up smooth (soft, rounded edges).
    val gridPicture = remember { arrayOfNulls<android.graphics.Bitmap>(1) }
    val gridPixels = remember { arrayOf(IntArray(0)) }
    // Real snow colours, not the theme's: white on top, cool blue-grey in the depths.
    val snowDeepR = 0xC4
    val snowDeepG = 0xD2
    val snowDeepB = 0xE4
    val carveColor = Color(0xFF93A6BF)
    val snowCut = remember { snowThreshold(shadow = false) }
    val snowShadowCut = remember { snowThreshold(shadow = true) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val carving = saveKey == "app"
    Canvas(
        modifier.fillMaxSize()
            .onSizeChanged { snow.resize(it.width.toFloat(), it.height.toFloat()) }
            .onGloballyPositioned { origin = it.positionInRoot() },
    ) {
        if (frame < 0L) return@Canvas // reading it redraws every frame
        for (i in 0 until snow.active) {
            val r = snow.r[i]
            val vx = snow.vx[i]
            val vy = snow.vy[i]
            // Stretch along the way it's moving (more when fast), squish when kicked, then the spin.
            val speed = hypot(vx, vy)
            val stretch = 1f + min(speed / (420f * dp), 0.45f) + snow.squish[i] * 0.06f
            val dir = Math.toDegrees(kotlin.math.atan2(vy, vx).toDouble()).toFloat()
            val size = r * 2.6f
            withTransform({
                translate(snow.x[i], snow.y[i])
                rotate(dir, Offset.Zero)
                scale(stretch, 1f / stretch, Offset.Zero)
                rotate(snow.angle[i] - dir, Offset.Zero)
                scale(size, size, Offset.Zero)
                translate(-0.5f, -0.5f)
            }) {
                val path = shapes[snow.shape[i]]
                // A faint outline so the snow shows on light backgrounds too.
                if (i < 300) drawPath(path, edge, style = Stroke(1.4f / size))
                drawPath(path, fills[i])
            }
        }
        if (snow.gridMode && snow.gw > 0) {
            val gw = snow.gw
            val gh = snow.gh
            var bmp = gridPicture[0]
            if (bmp == null || bmp.width != gw || bmp.height != gh) {
                bmp = android.graphics.Bitmap.createBitmap(gw, gh, android.graphics.Bitmap.Config.ARGB_8888)
                gridPicture[0] = bmp
                gridPixels[0] = IntArray(gw * gh)
                snow.gridDirty = true
            }
            if (snow.gridDirty) {
                // Each cell's snow amount, softened with its neighbours, so the edge drawn where it
                // crosses half comes out round instead of in steps. Colour shades from bright white on
                // top to a cool blue-grey deeper in, like a real drift.
                val px = gridPixels[0]
                val g = snow.grid
                val ux = -snow.gdx
                val uy = if (snow.gdx == 0 && snow.gdy == 0) -1 else -snow.gdy
                fun at(x: Int, y: Int): Int = if (x < 0 || y < 0 || x >= gw || y >= gh) 0 else g[x + y * gw].toInt()
                val depth = snow.depthScratch(gw * gh)
                // How deep each cell is: snow cells counted back toward "up", capped.
                val ys: IntProgression = if (uy > 0) (gh - 1 downTo 0) else (0 until gh)
                val xs: IntProgression = if (ux > 0) (gw - 1 downTo 0) else (0 until gw)
                for (y in ys) for (x in xs) {
                    val i = x + y * gw
                    depth[i] = if (g[i].toInt() == 0) 0 else {
                        val ax = x + ux
                        val ay = y + uy
                        val above = if (ax < 0 || ay < 0 || ax >= gw || ay >= gh) 0 else depth[ax + ay * gw]
                        minOf(above + 1, 14)
                    }
                }
                for (y in 0 until gh) for (x in 0 until gw) {
                    val i = x + y * gw
                    val own = g[i].toInt()
                    val sum = 4 * own +
                        2 * (at(x - 1, y) + at(x + 1, y) + at(x, y - 1) + at(x, y + 1)) +
                        at(x - 1, y - 1) + at(x + 1, y - 1) + at(x - 1, y + 1) + at(x + 1, y + 1)
                    val field = maxOf(sum / 16f, own * 0.62f)
                    if (field <= 0f) {
                        px[i] = 0
                        continue
                    }
                    val d = ((maxOf(depth[i], 1) - 1) / 13f).coerceIn(0f, 1f)
                    val t = d * d * (3 - 2 * d)
                    val r = (255 + (snowDeepR - 255) * t).toInt()
                    val gr = (255 + (snowDeepG - 255) * t).toInt()
                    val bl = (255 + (snowDeepB - 255) * t).toInt()
                    px[i] = android.graphics.Color.argb((field * 255).toInt().coerceIn(0, 255), r, gr, bl)
                }
                bmp.setPixels(px, 0, gw, 0, 0, gw, gh)
                snow.gridDirty = false
            }
            val img = bmp.asImageBitmap()
            val dst = androidx.compose.ui.unit.IntSize((gw * snow.cell).toInt(), (gh * snow.cell).toInt())
            // Scaled up smooth, then cut at half: soft round drifts with a crisp edge.
            val ux = -snow.gdx.toFloat()
            val uy = if (snow.gdx == 0 && snow.gdy == 0) -1f else -snow.gdy.toFloat()
            val shadow = 1.6f * dp
            drawImage(
                img, dstOffset = androidx.compose.ui.unit.IntOffset((-ux * shadow).toInt(), (-uy * shadow).toInt()), dstSize = dst,
                colorFilter = snowShadowCut, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
            )
            drawImage(img, dstSize = dst, colorFilter = snowCut, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)
        }
        if (carving) for (m in SnowCarve.marks.values) {
            val r = m.rect.translate(-origin)
            if (!snow.covered(r.center.x, r.center.y)) continue
            // Pressed into the snow: the icon in a darker snow colour, thickened all round so its
            // lines come out fat and rounded, like it was drawn with a finger.
            val painter = m.painter
            val c = androidx.compose.ui.geometry.Offset(r.width / 2, r.height / 2)
            val thick = 1.5f * dp
            val tint = androidx.compose.ui.graphics.ColorFilter.tint(carveColor)
            for (k in 0 until 13) {
                val a = k * (2 * Math.PI / 12).toFloat()
                val ox = if (k == 12) 0f else kotlin.math.cos(a) * thick
                val oy = if (k == 12) 0f else kotlin.math.sin(a) * thick
                withTransform({
                    translate(r.left + ox, r.top + oy)
                    scale(1.04f, 1.04f, c)
                }) {
                    with(painter) { draw(r.size, colorFilter = tint) }
                }
            }
        }
                val p = snow.pile
        if (!snow.gridMode && p.isNotEmpty() && p.any { it > 0.5f }) {
            val path = Path()
            val h = size.height
            path.moveTo(0f, h)
            val b = snow.bump
            fun top(c: Int) = (p[c] + b[c]).coerceAtLeast(0f)
            path.lineTo(0f, h - top(0))
            for (c in 1 until p.size) {
                val x0 = (c - 1) * snow.colW + snow.colW / 2
                val x1 = c * snow.colW + snow.colW / 2
                path.quadraticTo(x0, h - top(c - 1), (x0 + x1) / 2, h - (top(c - 1) + top(c)) / 2)
            }
            path.lineTo(size.width, h - top(p.lastIndex))
            path.lineTo(size.width, h)
            path.close()
            val top = h - (p.maxOrNull() ?: 0f)
            drawPath(path, Brush.verticalGradient(listOf(pileTop, pileBottom), startY = top, endY = h))
            drawPath(path, edge, style = Stroke(1.5f * dp))
        }
    }
}
