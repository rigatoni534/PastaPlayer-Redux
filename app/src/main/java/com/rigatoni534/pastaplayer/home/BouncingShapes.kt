@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.home

import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.graphics.shapes.toPath
import com.rigatoni534.pastaplayer.ui.Look
import com.rigatoni534.pastaplayer.ui.Stamp
import com.rigatoni534.pastaplayer.ui.keepMoving
import com.rigatoni534.pastaplayer.ui.theme.LocalUltraExpressive
import com.rigatoni534.pastaplayer.ui.theme.LocalUltraMax
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** A one-shot directional shove for the drifting shapes (e.g. when switching tabs). */
object ShapesShove {
    var dx = 0f
    var dy = 0f
    var spin = 0f
    var seq by mutableIntStateOf(0)

    fun push(dx: Float, dy: Float, spin: Float = 0f) {
        this.dx = dx
        this.dy = dy
        this.spin = spin
        seq++
    }
}

/**
 * One floating shape. Positions and speeds are in pixels. It bumps into things with its real
 * outline: [profile] says how far the outline reaches from the center in each direction.
 */
private class Floater(
    val sizePx: Float,
    val shapeIndex: Int,
    val colorIndex: Int,
    /** The speed it likes to travel at: collisions speed it up or slow it down, then it eases back. */
    val cruise: Float,
    /** Small, quick ones zip around in front of the big slow ones. */
    val fast: Boolean,
    /** The pace this one likes to spin at (degrees a second, either way) in the Spin background. */
    val ownSpin: Float = 0f,
) {
    /** How much a full squash flattens it (the background's jellyness times [JellyAmount]). */
    var jellyAmt = JellyAmount
    var x = 0f
    var y = 0f
    var vx = 0f
    var vy = 0f
    var angle = 0f
    var spin = 0f
    /**
     * -1..1: how squished it is along [squashDir] right after a bump. It springs back like jelly,
     * overshooting into a stretch and wobbling a few times before it settles at 0.
     */
    var squash = 0f
    var squashVel = 0f
    /** The direction of the last bump (radians, screen coordinates). */
    var squashDir = 0f

    fun hit(dir: Float, amount: Float) {
        squashDir = dir
        squash = maxOf(squash, amount.coerceAtMost(1f))
        squashVel = 0f
    }
    val profile: FloatArray = Profiles[shapeIndex]
    /** Farthest the outline reaches, for quick "can't possibly touch" checks. */
    val radius = sizePx * profile.max()
    /** Heavier when it covers more area. */
    val mass = sizePx * sizePx * profile.sumOf { (it * it).toDouble() }.toFloat() / profile.size
    var stamp: Stamp? = null

    /**
     * How far the outline reaches from the center toward [dir] (radians, screen coordinates), as
     * drawn: turned by [angle] and stretched by [squash].
     */
    fun extent(dir: Float): Float {
        val local = dir - Math.toRadians(angle.toDouble()).toFloat()
        val t = (local / TwoPi * ProfileBins).let { it - kotlin.math.floor(it / ProfileBins) * ProfileBins }
        val i = t.toInt() % ProfileBins
        val frac = t - kotlin.math.floor(t)
        val r = profile[i] + (profile[(i + 1) % ProfileBins] - profile[i]) * frac
        // Squashed flatter along the bump, wider across it.
        val along = 1f - squash * jellyAmt
        val across = 1f + squash * jellyAmt
        val rel = dir - squashDir
        val c = cos(rel)
        val sn = sin(rel)
        return r * sizePx * kotlin.math.sqrt(along * along * c * c + across * across * sn * sn)
    }
}

private const val ProfileBins = 72
/** How much a full squash flattens a shape. */
private const val JellyAmount = 0.2f
/** The jelly spring: about two wobbles a second, fading over roughly one second. */
private const val JellyStiffness = 180f
private const val TwoPi = (2 * Math.PI).toFloat()

internal val Polygons = listOf(
    MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Sunny, MaterialShapes.SoftBurst,
    MaterialShapes.Flower, MaterialShapes.Cookie6Sided, MaterialShapes.Pentagon, MaterialShapes.Puffy,
    MaterialShapes.Cookie4Sided, MaterialShapes.Gem, MaterialShapes.Clover8Leaf, MaterialShapes.Burst,
)

/**
 * Each shape's outline as distance from its center (as a fraction of its size) in [ProfileBins]
 * directions, measured from the real path: a clover's leaves reach farther than the gaps between
 * them, a gem's points farther than its sides.
 */
private val Profiles: List<FloatArray> by lazy {
    Polygons.map { poly ->
        val path = poly.toPath()
        val measure = android.graphics.PathMeasure(path, true)
        val out = FloatArray(ProfileBins)
        val pos = FloatArray(2)
        do {
            val len = measure.length
            val steps = 720
            for (k in 0..steps) {
                measure.getPosTan(len * k / steps, pos, null)
                val dx = pos[0] - 0.5f
                val dy = pos[1] - 0.5f
                val a = kotlin.math.atan2(dy, dx).let { if (it < 0) it + TwoPi else it }
                val bin = ((a / TwoPi * ProfileBins).toInt()).coerceIn(0, ProfileBins - 1)
                out[bin] = maxOf(out[bin], hypot(dx, dy))
            }
        } while (measure.nextContour())
        // Fill any direction no sample landed in from its neighbours.
        for (b in 0 until ProfileBins) {
            if (out[b] == 0f) out[b] = maxOf(out[(b + ProfileBins - 1) % ProfileBins], out[(b + 1) % ProfileBins])
        }
        out
    }
}

/** The live settings the physics reads every step. */
private class World {
    var motion = ShapeMotion.Float
    var jelly = 1f
    var extra = 1f
    /** Multiplies time: Ultra Expressive and the speed setting. */
    var timeScale = 1f
    /** React: how worked up the shapes are from typing (decays). */
    var energy = 0f
}

/**
 * Material Expressive shapes drifting around, bouncing off the edges and off each other (they
 * squish like jelly and pick up spin when they bump). A few small ones zip around much faster.
 * This is Home's background (from Pastaboard, where it's also the keyboard's). Everything
 * speeds up with Ultra Expressive.
 */
@Composable
fun BouncingShapes(
    modifier: Modifier = Modifier,
    /** Taps push the shapes away (and drags fling them), like poking a jar of jelly. */
    interactive: Boolean = false,
    /** Called when a tap lands on a shape (for a haptic tick). */
    onPoke: (() -> Unit)? = null,
    /**
     * Below this fraction of the height, shapes fade out as they drift down, so they stay behind
     * a title instead of crossing the text and cards underneath (1 = never fade).
     */
    fadeFrom: Float = 1f,
    motion: ShapeMotion = ShapeMotion.Float,
    config: ExpressiveConfig = ExpressiveConfig.Home,
    /** Scales every shape. */
    sizeScale: Float = 1f,
    /** False pauses the motion (when nobody can see it). */
    running: Boolean = true,
    /** Told how they look, for glass over them. */
    look: Look? = null,
) {
    val ultra = LocalUltraExpressive.current
    val max = LocalUltraMax.current
    val ultraSpeed = if (max) 3.5f else if (ultra) 1.8f else 1f
    val colors = MaterialTheme.colorScheme
    val palette = listOf(colors.primaryContainer, colors.tertiaryContainer, colors.secondaryContainer, colors.primary, colors.tertiary)
    val density = LocalDensity.current.density
    val world = remember { World() }
    // Read live by the physics, so sliders don't rebuild the shapes.
    world.motion = motion
    world.jelly = config.jelly
    world.extra = config.extra
    world.timeScale = ultraSpeed * config.speed
    val opacity = config.opacity

    val floaters = remember(density, sizeScale, config.count, config.size, config.shapes, motion) {
        val r = Random(7)
        val enabled = config.enabledShapes()
        val allShapes = enabled.size == Polygons.size
        val quickCount = (config.count * 4f / 11f).roundToInt().coerceIn(0, config.count - 1)
        val bigCount = config.count - quickCount
        val calm = kotlin.math.sqrt(sizeScale)
        val big = List(bigCount) { i ->
            Floater(
                sizePx = (90f + r.nextFloat() * 110f) * density * sizeScale * config.size,
                shapeIndex = if (allShapes) i % 8 else enabled[i % enabled.size],
                colorIndex = i % 3,
                cruise = (28f + r.nextFloat() * 26f) * density * calm,
                fast = false,
                ownSpin = (if (r.nextBoolean()) 1f else -1f) * (25f + r.nextFloat() * 65f),
            )
        }
        val quick = List(quickCount) { i ->
            Floater(
                sizePx = (34f + r.nextFloat() * 26f) * density * sizeScale * config.size,
                shapeIndex = if (allShapes) 8 + i % 4 else enabled[(bigCount + i) % enabled.size],
                colorIndex = 3 + i % 2,
                cruise = (150f + r.nextFloat() * 80f) * density * calm,
                fast = true,
                ownSpin = (if (r.nextBoolean()) 1f else -1f) * (90f + r.nextFloat() * 130f),
            )
        }
        (big + quick).onEach { f ->
            val dir = r.nextFloat() * 2f * Math.PI.toFloat()
            // Start at the pace the style settles into (Bounce falls from rest, so it just drifts sideways).
            val pace = when (motion) {
                ShapeMotion.Float -> 1f
                ShapeMotion.Bounce -> 0.6f
                ShapeMotion.Spin -> SpinDrift
                ShapeMotion.React -> ReactIdle
            }
            f.vx = cos(dir) * f.cruise * pace
            f.vy = if (motion == ShapeMotion.Bounce) 0f else sin(dir) * f.cruise * pace
            f.angle = r.nextFloat() * 360f
            f.spin = if (motion == ShapeMotion.Spin) f.ownSpin else (r.nextFloat() - 0.5f) * if (f.fast) 160f else 24f
            val m = Matrix().apply { setScale(f.sizePx, f.sizePx) }
            f.stamp = Stamp(Polygons[f.shapeIndex].toPath().apply { transform(m) }.asComposePath(), f.sizePx)
        }
    }
    val bounds = remember { IntArray(2) }
    /** Where this canvas is in the window, to turn key presses into shape coordinates. */
    val origin = remember { FloatArray(2) }
    var placed by remember { mutableLongStateOf(0L) }
    var frame by remember { mutableLongStateOf(0L) }

    LaunchedEffect(ShapesShove.seq, floaters) {
        val seq = ShapesShove.seq
        if (seq == 0) return@LaunchedEffect
        val r = Random(seq)
        for (f in floaters) {
            val weight = if (f.fast) 1.28f else 0.78f
            val spread = 0.75f + r.nextFloat() * 0.55f
            val drift = (r.nextFloat() - 0.5f) * 140f
            f.vx += (ShapesShove.dx + drift) * density * weight * spread
            f.vy += (ShapesShove.dy + drift) * density * weight * spread
            val turn = if (r.nextBoolean()) 1f else -1f
            f.spin += ShapesShove.spin * turn * weight * spread
        }
    }

    LaunchedEffect(floaters, placed, running) {
        if (!running) return@LaunchedEffect
        val w = bounds[0].toFloat()
        val h = bounds[1].toFloat()
        if (w <= 0f || h <= 0f) return@LaunchedEffect
        // Spread them out the first time (or after a resize), without starting on top of each other.
        if (floaters.all { it.x == 0f && it.y == 0f } || floaters.any { it.x > w + it.radius || it.y > h + it.radius }) {
            val r = Random(11)
            floaters.forEachIndexed { i, f ->
                var tries = 0
                do {
                    f.x = r.nextFloat() * w
                    f.y = r.nextFloat() * h
                    tries++
                } while (tries < 30 && floaters.take(i).any { o -> hypot(o.x - f.x, o.y - f.y) < o.radius + f.radius })
            }
        }
        var last = 0L
        var seenPresses = ShapeReact.count
        run {
            keepMoving { now ->
                val real = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                val presses = ShapeReact.count
                if (presses != seenPresses) {
                    seenPresses = presses
                    if (world.motion == ShapeMotion.React) {
                        react(floaters, Offset(ShapeReact.rootX - origin[0], ShapeReact.rootY - origin[1]), world, density, w, h)
                    }
                }
                floaters.forEach { it.jellyAmt = JellyAmount * world.jelly }
                // Fast settings take several small steps, so nothing flies through a wall or another shape.
                var left = real * world.timeScale
                while (left > 1e-4f) {
                    val dt = minOf(left, 1f / 60f)
                    step(floaters, w, h, dt, world)
                    left -= dt
                }
                frame = now
            }
        }
    }

    val draw: DrawScope.() -> Unit = draw@{
        // Reading the frame clock makes this redraw every frame; nothing to draw before the first one.
        if (frame == 0L) return@draw
        val fadeStart = size.height * fadeFrom
        val fadeLength = size.height * 0.3f
        floaters.forEach { f ->
            val stamp = f.stamp ?: return@forEach
            val half = f.sizePx / 2
            // Squish along the direction it was hit (flatter that way, wider across), then wobble back.
            val pivot = Offset(half, half)
            val hitDeg = Math.toDegrees(f.squashDir.toDouble()).toFloat()
            translate(f.x - half, f.y - half) {
                rotate(hitDeg, pivot = pivot) {
                    scale(1f - f.squash * f.jellyAmt, 1f + f.squash * f.jellyAmt, pivot = pivot) {
                        rotate(f.angle - hitDeg, pivot = pivot) {
                            val base = (if (f.fast) 0.5f else 0.55f) * opacity
                            // Fade by where it is: full above fadeFrom, a faint 15% once well below it.
                            val below = ((f.y - fadeStart) / fadeLength).coerceIn(0f, 1f)
                            val eased = below * below * (3 - 2 * below)
                            stamp.draw(this, palette[f.colorIndex].copy(alpha = (base * (1f - 0.85f * eased)).coerceIn(0f, 1f)))
                        }
                    }
                }
            }
        }
    }
    if (look != null) SideEffect { look.draw = draw }
    val poke by rememberUpdatedState(onPoke)
    Canvas(
        modifier
            .onSizeChanged { s: IntSize ->
                bounds[0] = s.width
                bounds[1] = s.height
                placed = System.nanoTime()
            }
            .onGloballyPositioned { c ->
                val p = c.positionInRoot()
                origin[0] = p.x
                origin[1] = p.y
            }
            .then(
                if (!interactive) Modifier
                else Modifier.pointerInput(floaters) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (push(floaters, down.position, 1f, density)) poke?.invoke()
                        var prev = down.position
                        while (true) {
                            val e = awaitPointerEvent()
                            val c = e.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            // Dragging through shapes shoves them along with the finger.
                            val d = c.position - prev
                            prev = c.position
                            fling(floaters, c.position, d, density)
                        }
                    }
                },
            ),
        onDraw = draw,
    )
}

/** React: a key was pressed at [at]. Everything wakes up a bit, and nearby shapes get shoved and squished. */
private fun react(floaters: List<Floater>, at: Offset, world: World, density: Float, w: Float, h: Float) {
    val strength = world.extra
    world.energy = (world.energy + 0.3f * strength).coerceAtMost(2.2f)
    push(floaters, at, 0.55f * strength, density)
    val far = hypot(w, h)
    for (f in floaters) {
        val d = hypot(f.x - at.x, f.y - at.y)
        // Everyone flinches toward the key, the closer ones more.
        f.hit(kotlin.math.atan2(at.y - f.y, at.x - f.x), 0.5f * strength / (1f + 3f * d / far))
    }
}

/** A poke at [at]: shapes nearby get pushed away. Returns true if it landed on one. */
private fun push(floaters: List<Floater>, at: Offset, strength: Float, density: Float): Boolean {
    var hit = false
    val reach = 220f * density
    for (f in floaters) {
        val dx = f.x - at.x
        val dy = f.y - at.y
        val d = hypot(dx, dy).coerceAtLeast(1f)
        if (d > reach) continue
        val inside = d < f.extent(kotlin.math.atan2(-dy, -dx))
        hit = hit || inside
        val force = strength * (1f - d / reach) * 900f * density * (if (f.fast) 1.4f else 1f)
        f.vx += dx / d * force
        f.vy += dy / d * force
        f.spin += (if (dx > 0) 1 else -1) * force * 0.15f / density
        if (inside) f.hit(kotlin.math.atan2(dy, dx), 1f)
    }
    return hit
}

/** A drag passing through shapes carries them along. */
private fun fling(floaters: List<Floater>, at: Offset, delta: Offset, density: Float) {
    for (f in floaters) {
        val d = hypot(f.x - at.x, f.y - at.y)
        if (d > f.radius * 1.1f || d > f.extent(kotlin.math.atan2(at.y - f.y, at.x - f.x)) * 1.1f) continue
        f.vx += delta.x * 40f
        f.vy += delta.y * 40f
        f.hit(kotlin.math.atan2(delta.y, delta.x), 0.7f)
        f.spin += delta.x * 4f / density
    }
}

/** How slowly Spin's shapes drift, as a share of their usual pace. */
private const val SpinDrift = 0.35f
/** How slowly React's shapes drift when you aren't typing. */
private const val ReactIdle = 0.45f

/** Moves everything forward by [dt] seconds: gravity, walls, bumps, spin, jelly, and easing back to cruising speed. */
private fun step(floaters: List<Floater>, w: Float, h: Float, dt: Float, world: World) {
    if (dt <= 0f) return
    val bounce = world.motion == ShapeMotion.Bounce
    // Bounce: the screen's height in about a second of falling; a hop reaches a share of that.
    val gravity = h * 2.2f
    val restitution = (0.55f + 0.25f * world.extra).coerceIn(0.4f, 0.99f)
    val cruiseScale = when (world.motion) {
        ShapeMotion.Float -> 1f
        ShapeMotion.Bounce -> 0f
        ShapeMotion.Spin -> SpinDrift
        ShapeMotion.React -> ReactIdle + world.energy
    }
    world.energy *= Math.exp(-1.1 * dt).toFloat()
    // Jelly: a lightly damped spring, so a squish overshoots into a stretch and wobbles out. More
    // jellyness = looser damping = more wobbles.
    val damping = (9f - 3f * world.jelly).coerceIn(2.5f, 9f)
    for (f in floaters) {
        if (bounce) f.vy += gravity * dt
        f.x += f.vx * dt
        f.y += f.vy * dt
        // Measured with the outline facing each wall. Small ones bounce as their outline touches
        // the edge; big ones may hang off a little first (Bounce always stops at the edge).
        fun edge(ext: Float) = if (f.fast || bounce) ext else -ext * 0.4f
        val left = edge(f.extent(Math.PI.toFloat()))
        val right = edge(f.extent(0f))
        val top = edge(f.extent(-Math.PI.toFloat() / 2))
        val bottom = edge(f.extent(Math.PI.toFloat() / 2))
        if (f.x < left && f.vx < 0f || f.x > w - right && f.vx > 0f) { f.vx = -f.vx; f.hit(0f, 0.6f) }
        if (bounce) {
            if (f.y > h - bottom && f.vy > 0f) {
                // The floor: bounce back up (a bit slower), and flatten against it.
                val fall = f.vy
                f.y = h - bottom
                val maxSpeed = kotlin.math.sqrt(2f * gravity * h)
                var up = fall * restitution
                // Too weak a hop? Pop up again to a random height, so they never settle.
                val minUp = maxSpeed * 0.45f
                if (up < minUp) up = minUp + Random.nextFloat() * (maxSpeed * 0.9f - minUp)
                f.vy = -up
                f.spin += (Random.nextFloat() - 0.5f) * 60f
                f.hit(Math.PI.toFloat() / 2, 0.25f + 0.75f * (fall / maxSpeed).coerceIn(0f, 1f))
            }
            if (f.y < top && f.vy < 0f) { f.vy = -f.vy; f.hit(Math.PI.toFloat() / 2, 0.4f) }
        } else {
            if (f.y < top && f.vy < 0f || f.y > h - bottom && f.vy > 0f) { f.vy = -f.vy; f.hit(Math.PI.toFloat() / 2, 0.6f) }
        }
        f.angle += f.spin * dt
        if (world.motion == ShapeMotion.Spin) {
            // Each shape settles into its own pace (bumps still knock it around for a moment).
            f.spin += (f.ownSpin * world.extra - f.spin) * (1f - Math.exp(-1.5 * dt).toFloat())
        } else {
            // Spin settles down over time.
            val restSpin = if (f.fast) 90f else 10f
            if (abs(f.spin) > restSpin) f.spin -= (f.spin - restSpin * kotlin.math.sign(f.spin)) * (1f - Math.exp(-0.8 * dt).toFloat())
        }
        var left2 = dt
        while (left2 > 0f) {
            val h2 = minOf(left2, 1f / 120f)
            f.squashVel += (-JellyStiffness * f.squash - damping * f.squashVel) * h2
            f.squash = (f.squash + f.squashVel * h2).coerceIn(-1f, 1f)
            left2 -= h2
        }
        // Ease back toward cruising speed, so bumps don't slowly drain (or pile up) energy. (Bounce
        // has gravity doing that instead.)
        val v = hypot(f.vx, f.vy)
        if (cruiseScale > 0f && v > 1e-3f) {
            val target = v + (f.cruise * cruiseScale - v) * (1f - Math.exp(-0.7 * dt).toFloat())
            f.vx *= target / v
            f.vy *= target / v
        }
    }
    // Bumps: elastic collisions between circles, heavier shapes push lighter ones around.
    for (i in floaters.indices) for (j in i + 1 until floaters.size) {
        val a = floaters[i]
        val b = floaters[j]
        val dx = b.x - a.x
        val dy = b.y - a.y
        val dist = hypot(dx, dy)
        // Too far apart for even their longest points to meet.
        if (dist >= a.radius + b.radius || dist < 1e-3f) continue
        // Where the outlines face each other along the line between them.
        val dir = kotlin.math.atan2(dy, dx)
        val minDist = a.extent(dir) + b.extent(dir + Math.PI.toFloat())
        if (dist >= minDist) continue
        val nx = dx / dist
        val ny = dy / dist
        // Push them apart so they don't stick together.
        val overlap = minDist - dist
        val total = a.mass + b.mass
        a.x -= nx * overlap * (b.mass / total)
        a.y -= ny * overlap * (b.mass / total)
        b.x += nx * overlap * (a.mass / total)
        b.y += ny * overlap * (a.mass / total)
        // Only bounce if they're moving toward each other.
        val rel = (a.vx - b.vx) * nx + (a.vy - b.vy) * ny
        if (rel <= 0f) continue
        val restitution = 0.95f
        val impulse = (1 + restitution) * rel / total
        a.vx -= impulse * b.mass * nx
        a.vy -= impulse * b.mass * ny
        b.vx += impulse * a.mass * nx
        b.vy += impulse * a.mass * ny
        // A glancing hit sets them spinning.
        val tangent = (a.vx - b.vx) * -ny + (a.vy - b.vy) * nx
        a.spin += tangent * 0.08f * (b.mass / total)
        b.spin -= tangent * 0.08f * (a.mass / total)
        a.hit(dir, a.squash.coerceAtLeast(0f) + 0.5f * b.mass / total + 0.2f)
        b.hit(dir, b.squash.coerceAtLeast(0f) + 0.5f * a.mass / total + 0.2f)
    }
}
