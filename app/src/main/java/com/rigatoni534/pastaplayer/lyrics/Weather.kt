package com.rigatoni534.pastaplayer.lyrics

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.rigatoni534.pastaplayer.ui.finished
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What the scenery turns into when the words call for it: fire, rain, snow and the rest, or the
 * whole stage in a colour. Everything that's soft is painted once and then only moved about, and
 * everything's worked out from the time, so it costs little and looks the same every time.
 */
internal class Weather(private val width: Float, private val height: Float, private val screen: Density, tv: Boolean) {
    private val unit = min(width, height)
    private val far = sqrt(width * width + height * height)
    /** The TV gets fewer of everything. */
    private val some = if (tv) 0.45f else 1f
    private fun many(n: Int) = (n * some).toInt().coerceAtLeast(1)

    private val path = Path()

    /** A round soft light, and the colour it's drawn in. */
    private val dot: ImageBitmap by lazy {
        paint(128) { drawCircle(Brush.radialGradient(0f to Color.White, 0.3f to Color.White.copy(alpha = 0.55f), 0.65f to Color.White.copy(alpha = 0.14f), 1f to Color.Transparent, center = center, radius = 64f)) }
    }
    private val tints = HashMap<Color, ColorFilter>()

    private fun paint(size: Int, draw: DrawScope.() -> Unit): ImageBitmap = ImageBitmap(size, size).also {
        CanvasDrawScope().draw(screen, LayoutDirection.Ltr, Canvas(it), Size(size.toFloat(), size.toFloat()), draw)
    }.finished()

    /** A soft light [r] round at [x], [y], or stretched to [ry] tall. */
    private fun DrawScope.glow(x: Float, y: Float, r: Float, color: Color, alpha: Float, ry: Float = r) {
        if (alpha <= 0.004f) return
        drawImage(
            dot, dstOffset = IntOffset((x - r).toInt(), (y - ry).toInt()), dstSize = IntSize((r * 2).toInt().coerceAtLeast(1), (ry * 2).toInt().coerceAtLeast(1)),
            alpha = alpha.coerceAtMost(1f), colorFilter = tints.getOrPut(color) { ColorFilter.tint(color) }, filterQuality = FilterQuality.Low,
        )
    }

    private fun sky(vararg stops: Pair<Float, Color>) = Brush.verticalGradient(*stops, startY = 0f, endY = height)

    private val skies: Map<Means, Brush> = mapOf(
        Means.Fire to sky(0f to Color(0xFF0E0303), 0.55f to Color(0xFF2A0703), 1f to Color(0xFF8A2303)),
        Means.Rain to sky(0f to Color(0xFF101D2E), 0.6f to Color(0xFF0B1522), 1f to Color(0xFF122840)),
        Means.Snow to sky(0f to Color(0xFF0E1A33), 0.7f to Color(0xFF1F3254), 1f to Color(0xFF3A5478)),
        Means.Stars to sky(0f to Color(0xFF03040F), 0.6f to Color(0xFF0B0A2A), 1f to Color(0xFF1B1140)),
        Means.Sea to sky(0f to Color(0xFF04121F), 0.55f to Color(0xFF06324A), 1f to Color(0xFF04202F)),
        Means.Wind to sky(0f to Color(0xFF0C2528), 1f to Color(0xFF1B3D3A)),
        Means.Sun to sky(0f to Color(0xFF4A1204), 0.55f to Color(0xFF8F3306), 1f to Color(0xFFB45A08)),
        Means.Moon to sky(0f to Color(0xFF070B1C), 0.65f to Color(0xFF121B3A), 1f to Color(0xFF1C2A4D)),
        Means.Night to sky(0f to Color(0xFF02030B), 0.6f to Color(0xFF0C1030), 1f to Color(0xFF2B1D4F)),
        Means.Storm to sky(0f to Color(0xFF12131F), 0.5f to Color(0xFF191B2A), 1f to Color(0xFF07080E)),
        Means.Flowers to sky(0f to Color(0xFF1E0B22), 0.6f to Color(0xFF3A1236), 1f to Color(0xFF5A1D42)),
    )

    /** A shade over the middle, where the words are, so they stand clear of the brightest scenery. */
    private val shade = Brush.radialGradient(0f to Color.Black.copy(alpha = 0.42f), 0.6f to Color.Black.copy(alpha = 0.22f), 1f to Color.Transparent, center = Offset(width / 2, height / 2), radius = width * 0.52f)

    /**
     * [kind], [alpha] strong, at [ms] in the song, having started [age] ms ago. [kick] is the beat.
     * [seed] makes one time's lightning and stars differ from another's.
     */
    fun draw(scope: DrawScope, kind: Means, alpha: Float, ms: Long, age: Long, kick: Float, seed: Int) = with(scope) {
        if (alpha <= 0.01f) return@with
        val t = ms / 1000f
        val a = alpha.coerceAtMost(1f)
        skies[kind]?.let { drawRect(it, alpha = a) }
        when (kind) {
            Means.Fire -> fire(a, t, kick)
            Means.Rain -> rain(a, t)
            Means.Snow -> snow(a, t)
            Means.Stars -> stars(a, t, age, seed, 150)
            Means.Sea -> sea(a, t, kick)
            Means.Wind -> wind(a, t)
            Means.Sun -> sun(a, t, age, kick)
            Means.Moon -> moon(a, t, age, seed)
            Means.Night -> night(a, t, age, seed)
            Means.Storm -> storm(a, t, age, seed)
            Means.Flowers -> flowers(a, t, age, kick)
            else -> Unit
        }
        if (kind == Means.Fire || kind == Means.Sun || kind == Means.Snow) drawRect(shade, alpha = a * if (kind == Means.Snow) 0.55f else 1f)
    }

    /** A tongue of flame, one unit tall, its foot at the middle of the bottom. */
    private val tongue = Path().apply {
        moveTo(0f, -1f)
        cubicTo(0.06f, -0.72f, 0.34f, -0.55f, 0.36f, -0.28f)
        cubicTo(0.38f, -0.04f, 0.2f, 0.08f, 0f, 0.08f)
        cubicTo(-0.2f, 0.08f, -0.38f, -0.04f, -0.34f, -0.3f)
        cubicTo(-0.3f, -0.5f, -0.14f, -0.52f, -0.13f, -0.7f)
        cubicTo(-0.04f, -0.64f, 0.02f, -0.8f, 0f, -1f)
        close()
    }

    private val flames = arrayOf(Color(0xFFB3240A), Color(0xFFEE5A0B), Color(0xFFFFA51F), Color(0xFFFFE27A))

    private fun DrawScope.fire(a: Float, t: Float, kick: Float) {
        glow(width / 2, height * 1.02f, width * 0.62f, flames[1], a * (0.75f + 0.25f * kick), height * 0.6f)
        val n = many(18)
        // From the back, tall and deep red, to the front, small and nearly white.
        for (layer in 0..3) for (i in 0 until n) {
            val c = chance(i * 17 + layer * 211)
            val flick = sin(t * (5f + 4f * c) + i * 1.7f + layer) * 0.5f + sin(t * (9f + 3f * c) + i * 4.1f) * 0.5f
            // Taller at the sides than under the words.
            val x = (i + 0.5f + (c - 0.5f) * 0.9f) / n
            val side = 0.62f + 0.75f * (x * 2 - 1) * (x * 2 - 1)
            val tall = height * (0.34f - 0.065f * layer) * side * (0.75f + 0.5f * c) * (1f + 0.22f * flick + 0.18f * kick)
            val wide = width / n * (2.1f - 0.3f * layer) * (1f - 0.08f * flick)
            withTransform({
                translate(x * width + flick * unit * 0.012f, height + unit * 0.02f)
                rotate(flick * 7f, Offset.Zero)
                scale(wide / 0.72f, tall, Offset.Zero)
            }) { drawPath(tongue, flames[layer], alpha = a * (if (layer == 0) 0.75f else 0.85f)) }
        }
        // Embers on their way up.
        for (i in 0 until many(80)) {
            val c = chance(i * 13 + 5)
            val up = (t * (0.16f + 0.3f * c) + chance(i * 13 + 6)) % 1f
            val x = chance(i * 13 + 7) * width + sin(t * 1.6f + i) * unit * 0.05f * up
            val y = height * (1.02f - up * 1.05f)
            val r = unit * (0.004f + 0.012f * c) * (1f - up * 0.6f)
            glow(x, y, r * 3.2f, flames[if (i % 3 == 0) 3 else 2], a * (1f - up) * 0.95f)
        }
    }

    private fun DrawScope.rain(a: Float, t: Float) {
        glow(width * 0.3f, -height * 0.05f, width * 0.45f, Color(0xFF5B7FA8), a * 0.35f, height * 0.4f)
        val slant = 0.16f
        for (layer in 0..2) {
            val n = many(if (layer == 2) 36 else 80)
            val long = height * (0.045f + 0.055f * layer)
            val thick = unit * (0.0015f + 0.0017f * layer)
            val color = Color(0xFFBBD8FF).copy(alpha = a * (0.22f + 0.2f * layer))
            for (i in 0 until n) {
                val c = chance(i * 7 + layer * 97)
                val down = (t * (1.1f + 0.55f * layer) * (0.85f + 0.3f * c) + chance(i * 7 + layer * 97 + 1)) % 1f
                val y = down * (height + long * 2) - long
                val x = chance(i * 7 + layer * 97 + 2) * width * 1.2f - down * height * slant
                drawLine(color, Offset(x, y), Offset(x - long * slant, y + long), thick, StrokeCap.Round)
            }
        }
        // Where drops land.
        for (i in 0 until many(26)) {
            val c = chance(i * 19 + 3)
            val on = (t * (1.3f + c) + c * 7f) % 1f
            val round = (t * (1.3f + c) + c * 7f).toInt()
            val x = chance(i * 19 + round * 41 + 1) * width
            val y = height * (0.86f + 0.13f * chance(i * 19 + round * 41 + 2))
            val r = unit * 0.05f * on * (0.5f + c)
            drawOval(Color(0xFFCFE4FF).copy(alpha = a * 0.55f * (1f - on)), Offset(x - r, y - r * 0.28f), Size(r * 2, r * 0.56f), style = Stroke(unit * 0.0025f))
        }
    }

    private fun DrawScope.flake(x: Float, y: Float, r: Float, turn: Float, color: Color) {
        for (k in 0 until 3) {
            val angle = turn + k * PI.toFloat() / 3
            val dx = cos(angle) * r
            val dy = sin(angle) * r
            drawLine(color, Offset(x - dx, y - dy), Offset(x + dx, y + dy), r * 0.14f, StrokeCap.Round)
            for (side in -1..1 step 2) {
                val bx = x + dx * 0.55f * side
                val by = y + dy * 0.55f * side
                for (way in -1..1 step 2) {
                    val b = angle + way * 0.8f + if (side < 0) PI.toFloat() else 0f
                    drawLine(color, Offset(bx, by), Offset(bx + cos(b) * r * 0.32f, by + sin(b) * r * 0.32f), r * 0.1f, StrokeCap.Round)
                }
            }
        }
    }

    private fun DrawScope.snow(a: Float, t: Float) {
        for (i in 0 until many(150)) {
            val near = chance(i * 5 + 1)
            val down = (t * (0.05f + 0.1f * near) + chance(i * 5 + 2)) % 1f
            val x = chance(i * 5 + 3) * width + sin(t * (0.6f + near) + i) * unit * 0.03f
            val r = unit * (0.004f + 0.012f * near * near)
            glow(x, down * height * 1.1f - height * 0.05f, r * 2.2f, Color.White, a * (0.5f + 0.45f * near))
        }
        for (i in 0 until many(12)) {
            val down = (t * (0.07f + 0.04f * chance(i * 9 + 1)) + chance(i * 9 + 2)) % 1f
            val x = ((i + chance(i * 9 + 3)) / many(12)) * width + sin(t * 0.7f + i * 2f) * unit * 0.05f
            flake(x, down * height * 1.2f - height * 0.1f, unit * (0.022f + 0.03f * chance(i * 9 + 4)), t * (if (i % 2 == 0) 0.5f else -0.4f) + i, Color.White.copy(alpha = a * 0.8f))
        }
        drift(height * 0.9f, height * 0.035f, 1.3f, 0f, Color(0xFF9DB6D8).copy(alpha = a * 0.75f))
        drift(height * 0.945f, height * 0.025f, 2.1f, 2.4f, Color(0xFFE8F0FB).copy(alpha = a))
    }

    /** A wavy bank along the bottom. */
    private fun DrawScope.drift(level: Float, swell: Float, waves: Float, shift: Float, color: Color) {
        path.reset()
        path.moveTo(0f, height)
        for (i in 0..48) {
            val x = width * i / 48f
            val at = i / 48f * 2 * PI.toFloat() * waves + shift
            path.lineTo(x, level + sin(at) * swell + sin(at * 2.3f + 1f) * swell * 0.4f)
        }
        path.lineTo(width, height)
        path.close()
        drawPath(path, color)
    }

    private fun DrawScope.sparkle(x: Float, y: Float, r: Float, color: Color) {
        drawLine(color, Offset(x - r, y), Offset(x + r, y), r * 0.11f, StrokeCap.Round)
        drawLine(color, Offset(x, y - r), Offset(x, y + r), r * 0.11f, StrokeCap.Round)
    }

    private fun DrawScope.stars(a: Float, t: Float, age: Long, seed: Int, count: Int) {
        if (count > 100) {
            glow(width * 0.22f, height * 0.3f, width * 0.3f, Color(0xFF5B2FA0), a * 0.45f, height * 0.35f)
            glow(width * 0.8f, height * 0.72f, width * 0.32f, Color(0xFF14508C), a * 0.45f, height * 0.35f)
        }
        // They come out over the first moment.
        for (i in 0 until many(count)) {
            val c = chance(i * 3 + seed)
            val here = Pose.ease((age - c * 350f) / 250f)
            val twinkle = 0.65f + 0.35f * sin(t * (2f + 5f * c) + i)
            val x = chance(i * 3 + 1 + seed) * width
            val y = chance(i * 3 + 2 + seed) * height
            val r = unit * (0.0016f + 0.0035f * c * c)
            drawCircle(Color.White.copy(alpha = a * here * twinkle * (0.5f + 0.5f * c)), r, Offset(x, y))
            if (i % 11 == 0) {
                glow(x, y, r * 7, Color(0xFFBFD0FF), a * here * twinkle * 0.6f)
                sparkle(x, y, r * 6f * twinkle * here, Color.White.copy(alpha = a * here * 0.8f))
            }
        }
        // One falls, now and then.
        val on = (age % 2_600) / 800f
        if (on < 1f) {
            val k = seed + (age / 2_600).toInt() * 77
            val from = Offset(width * (0.15f + 0.7f * chance(k + 1)), height * (0.04f + 0.2f * chance(k + 2)))
            val way = Offset(if (chance(k + 3) > 0.5f) 1f else -1f, 0.45f)
            val head = from + way * (width * 0.32f * on)
            for (s in 0 until 10) drawLine(Color.White.copy(alpha = a * (1f - on) * (1f - s / 10f)), head - way * (width * 0.012f * s), head - way * (width * 0.012f * (s + 1)), unit * 0.005f * (1f - s / 12f), StrokeCap.Round)
        }
    }

    private val seas = arrayOf(Color(0xFF0E6E8C), Color(0xFF0A5273), Color(0xFF073A58))

    private fun DrawScope.sea(a: Float, t: Float, kick: Float) {
        glow(width * 0.78f, height * 0.2f, unit * 0.3f, Color(0xFFCFF4FF), a * 0.5f)
        drawCircle(Color(0xFFEAFBFF).copy(alpha = a * 0.9f), unit * 0.055f, Offset(width * 0.78f, height * 0.2f))
        for (layer in 0..2) {
            val level = height * (0.66f + 0.11f * layer)
            val swell = height * (0.028f + 0.012f * layer) * (1f + 0.35f * kick)
            val speed = (0.9f + 0.5f * layer) * if (layer == 1) -1f else 1f
            path.reset()
            path.moveTo(0f, height)
            for (i in 0..60) {
                val x = width * i / 60f
                val y = level + sin(i * 0.23f * (1f + 0.25f * layer) + t * speed + layer * 2f) * swell + sin(i * 0.57f - t * speed * 1.4f) * swell * 0.35f
                path.lineTo(x, y)
            }
            path.lineTo(width, height)
            path.close()
            drawPath(path, seas[layer], alpha = a * 0.92f)
            drawPath(path, Color(0xFF9BE4F2), alpha = a * 0.4f, style = Stroke(unit * 0.004f))
        }
        // The moon on the water.
        for (i in 0 until many(22)) {
            val down = i / many(22).toFloat()
            val y = height * (0.66f + 0.33f * down)
            val x = width * 0.78f + sin(t * 2.2f + i * 1.9f) * unit * 0.05f * (0.4f + down)
            val long = unit * (0.02f + 0.06f * down) * (0.6f + 0.4f * sin(t * 3f + i))
            drawLine(Color(0xFFD8F8FF).copy(alpha = a * 0.55f * (1f - down * 0.5f)), Offset(x - long, y), Offset(x + long, y), unit * 0.004f, StrokeCap.Round)
        }
        for (i in 0 until many(24)) {
            val up = (t * (0.08f + 0.08f * chance(i * 7 + 1)) + chance(i * 7 + 2)) % 1f
            drawCircle(Color(0xFFBDEFFF).copy(alpha = a * 0.35f * (1f - up)), unit * (0.004f + 0.01f * chance(i * 7 + 3)), Offset(chance(i * 7 + 4) * width, height * (1f - up * 0.6f)), style = Stroke(unit * 0.002f))
        }
    }

    private fun DrawScope.wind(a: Float, t: Float) {
        // Long curls of air, going past.
        for (i in 0 until many(16)) {
            val c = chance(i * 23 + 1)
            val on = (t * (0.45f + 0.5f * c) + chance(i * 23 + 2)) % 1f
            val y = height * ((i + chance(i * 23 + 3)) / many(16))
            val head = on * width * 1.6f - width * 0.2f
            val long = width * (0.14f + 0.16f * c)
            path.reset()
            for (s in 0..12) {
                val x = head - long * (1f - s / 12f)
                val yy = y + sin(x / width * 9f + i) * unit * 0.035f
                if (s == 0) path.moveTo(x, yy) else path.lineTo(x, yy)
            }
            // Some end in a curl.
            if (i % 3 == 0) {
                val yy = y + sin(head / width * 9f + i) * unit * 0.035f
                val r = unit * 0.035f
                path.quadraticTo(head + r * 1.6f, yy - r * 0.2f, head + r * 0.8f, yy - r)
                path.quadraticTo(head - r * 0.2f, yy - r * 1.4f, head + r * 0.1f, yy - r * 0.6f)
            }
            drawPath(path, Color(0xFFE4FFF8), alpha = a * (0.18f + 0.3f * c) * sin(on * PI.toFloat()), style = Stroke(unit * (0.004f + 0.006f * c), cap = StrokeCap.Round))
        }
        for (i in 0 until many(34)) {
            val c = chance(i * 31 + 1)
            val on = (t * (0.3f + 0.45f * c) + chance(i * 31 + 2)) % 1f
            val x = on * width * 1.2f - width * 0.1f
            val y = height * chance(i * 31 + 3) + sin(t * 3f * c + i) * unit * 0.1f
            val s = unit * (0.014f + 0.022f * c)
            withTransform({
                translate(x, y)
                rotate(t * 260f * (c - 0.3f) + i * 50f, Offset.Zero)
                scale(s, s * (0.35f + 0.65f * kotlin.math.abs(sin(t * 4f + i))), Offset.Zero)
            }) { drawPath(petal, leaves[i % 3], alpha = a * 0.9f) }
        }
    }

    private val leaves = arrayOf(Color(0xFF8FD694), Color(0xFFE9C46A), Color(0xFFCDE77F))

    /** A leaf, or a petal: two units long, pointed at both ends. */
    private val petal = Path().apply {
        moveTo(-1f, 0f)
        quadraticTo(0f, -0.85f, 1f, 0f)
        quadraticTo(0f, 0.85f, -1f, 0f)
        close()
    }

    private val ray = Path().apply {
        moveTo(0f, 0f)
        lineTo(1f, -0.085f)
        lineTo(1f, 0.085f)
        close()
    }

    private fun DrawScope.sun(a: Float, t: Float, age: Long, kick: Float) {
        // It comes up.
        val up = 1f - exp(-age / 420f)
        val at = Offset(width * 0.5f, height * (1.3f - 0.42f * up))
        for (i in 0 until 18) {
            withTransform({
                translate(at.x, at.y)
                rotate(i * 20f + t * 6f, Offset.Zero)
                scale(far, far, Offset.Zero)
            }) { drawPath(ray, Color(0xFFFFD25A), alpha = a * (0.15f + 0.12f * kick)) }
        }
        val r = unit * 0.34f * (1f + 0.04f * kick)
        glow(at.x, at.y, r * 2.6f, Color(0xFFFFB62E), a * 0.85f)
        drawCircle(Color(0xFFFFC53A).copy(alpha = a), r, at)
        drawCircle(Color(0xFFFFE9A0).copy(alpha = a), r * 0.72f, at)
    }

    private fun DrawScope.moon(a: Float, t: Float, age: Long, seed: Int) {
        stars(a * 0.8f, t, age, seed, 70)
        val up = 1f - exp(-age / 500f)
        val at = Offset(width * 0.81f, height * (0.36f - 0.12f * up))
        val r = unit * 0.16f
        glow(at.x, at.y, r * 3.4f, Color(0xFFBFD2FF), a * 0.6f)
        drawCircle(Color(0xFFF1F3FF).copy(alpha = a), r, at)
        val crater = Color(0xFFC9D0EA).copy(alpha = a * 0.8f)
        drawCircle(crater, r * 0.2f, at + Offset(-r * 0.35f, -r * 0.2f))
        drawCircle(crater, r * 0.13f, at + Offset(r * 0.3f, r * 0.32f))
        drawCircle(crater, r * 0.09f, at + Offset(r * 0.42f, -r * 0.34f))
        drawCircle(crater, r * 0.07f, at + Offset(-r * 0.12f, r * 0.55f))
        // Thin cloud going over.
        for (i in 0 until 7) {
            val x = ((chance(i * 3 + 1) + t * (0.018f + 0.012f * chance(i * 3 + 2))) % 1f) * width * 1.6f - width * 0.3f
            glow(x, height * (0.12f + 0.62f * chance(i * 3 + 3)), width * 0.24f, Color(0xFF6E86C4), a * 0.28f, height * 0.055f)
        }
    }

    private fun DrawScope.night(a: Float, t: Float, age: Long, seed: Int) {
        stars(a, t, age, seed, 80)
        // A town along the bottom, its windows lit.
        var x = 0f
        var i = 0
        val up = 1f - exp(-age / 300f)
        while (x < width) {
            val w = width * (0.045f + 0.05f * chance(i * 7 + 1))
            val tall = height * (0.1f + 0.2f * chance(i * 7 + 2)) * (0.6f + 0.4f * up)
            val top = height - tall
            drawRect(Color(0xFF05060E).copy(alpha = a), Offset(x, top), Size(w + 1f, tall))
            val cell = unit * 0.028f
            var wy = top + cell * 0.7f
            var row = 0
            while (wy < height - cell) {
                var wx = x + cell * 0.6f
                var col = 0
                while (wx < x + w - cell) {
                    if (chance(i * 131 + row * 17 + col + seed) > 0.62f) drawRect(Color(0xFFFFD27A).copy(alpha = a * 0.85f), Offset(wx, wy), Size(cell * 0.42f, cell * 0.55f))
                    wx += cell
                    col++
                }
                wy += cell * 1.15f
                row++
            }
            x += w
            i++
        }
    }

    private fun DrawScope.storm(a: Float, t: Float, age: Long, seed: Int) {
        for (i in 0 until many(16)) {
            val x = ((chance(i * 3 + 1) + t * 0.025f * (1f + chance(i * 3 + 2))) % 1f) * width * 1.3f - width * 0.15f
            glow(x, height * 0.1f * chance(i * 3 + 3), width * 0.2f, Color(0xFF4A4E6C), a * 0.85f, height * 0.22f)
        }
        // Two strikes: one with the word, one after it. No more than that, so it never strobes.
        for (strike in 0..1) {
            val since = age - if (strike == 0) 0 else 620
            if (since < 0 || since > 520) continue
            val fade = exp(-since / 150f)
            val k = seed * 31 + strike * 977
            var x = width * if ((seed + strike) % 2 == 0) 0.1f + 0.2f * chance(k) else 0.7f + 0.2f * chance(k)
            var y = 0f
            path.reset()
            path.moveTo(x, y)
            var step = 0
            while (y < height * 0.86f) {
                x += (chance(k + step * 5 + 1) - 0.5f) * unit * 0.16f
                y += height * (0.05f + 0.07f * chance(k + step * 5 + 2))
                path.lineTo(x, y)
                if (step % 3 == 1) {
                    path.lineTo(x + (chance(k + step) - 0.5f) * unit * 0.3f, y + height * 0.08f)
                    path.moveTo(x, y)
                }
                step++
            }
            drawRect(Color(0xFFBFC8FF), alpha = a * 0.3f * fade)
            glow(x, height * 0.4f, width * 0.22f, Color(0xFF8E9BFF), a * 0.7f * fade, height * 0.6f)
            drawPath(path, Color(0xFF8E9BFF), alpha = a * 0.45f * fade, style = Stroke(unit * 0.03f, cap = StrokeCap.Round))
            drawPath(path, Color.White, alpha = a * min(1f, fade * 1.6f), style = Stroke(unit * 0.008f, cap = StrokeCap.Round))
        }
        val rainColor = Color(0xFFAAB4D8).copy(alpha = a * 0.3f)
        for (i in 0 until many(90)) {
            val down = (t * (1.6f + chance(i * 7 + 1)) + chance(i * 7 + 2)) % 1f
            val x = chance(i * 7 + 3) * width * 1.3f - down * height * 0.3f
            val y = down * height * 1.1f - height * 0.05f
            drawLine(rainColor, Offset(x, y), Offset(x - height * 0.022f, y + height * 0.075f), unit * 0.002f)
        }
    }

    private val blooms = arrayOf(Color(0xFFFF7BAC), Color(0xFFFFB3C9), Color(0xFFB98CFF), Color(0xFFFF9D6B), Color(0xFFFFE08A))

    private fun DrawScope.flowers(a: Float, t: Float, age: Long, kick: Float) {
        // Blooming round the edges, clear of the middle.
        val n = 16
        for (i in 0 until n) {
            val c = chance(i * 41 + 1)
            val open = Pose.ease((age - i * 45f) / 520f)
            if (open <= 0f) continue
            val bottom = i % 3 != 0
            val x = width * ((i + 0.5f) / n)
            val y = if (bottom) height * (0.97f - 0.11f * chance(i * 41 + 2)) else height * (0.03f + 0.09f * chance(i * 41 + 2))
            val r = unit * (0.055f + 0.07f * c) * (open + 0.25f * sin(open * PI.toFloat())) * (1f + 0.07f * kick)
            val color = blooms[i % blooms.size]
            for (p in 0 until 6) {
                withTransform({
                    translate(x, y)
                    rotate(p * 60f + t * 14f * (if (i % 2 == 0) 1f else -1f) + (1f - open) * 90f, Offset.Zero)
                    translate(r * 0.55f, 0f)
                    scale(r * 0.55f, r * 0.55f, Offset.Zero)
                }) { drawPath(petal, color, alpha = a * 0.92f) }
            }
            drawCircle(Color(0xFFFFE9A6).copy(alpha = a), r * 0.24f, Offset(x, y))
        }
        for (i in 0 until many(45)) {
            val c = chance(i * 29 + 1)
            val down = (t * (0.09f + 0.11f * c) + chance(i * 29 + 2)) % 1f
            val x = chance(i * 29 + 3) * width + sin(t * 1.4f + i) * unit * 0.06f
            val s = unit * (0.011f + 0.016f * c)
            withTransform({
                translate(x, down * height * 1.1f - height * 0.05f)
                rotate(t * 90f * (c - 0.5f) + i * 37f, Offset.Zero)
                scale(s, s, Offset.Zero)
            }) { drawPath(petal, blooms[i % blooms.size], alpha = a * 0.85f) }
        }
    }

    // ---- The stage in a colour ----

    private val vignette = Brush.radialGradient(0f to Color.White.copy(alpha = 0.16f), 0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.34f), center = Offset(width / 2, height / 2), radius = far * 0.55f)
    private val spot = Brush.radialGradient(0f to Color.White.copy(alpha = 0.17f), 0.45f to Color.White.copy(alpha = 0.06f), 1f to Color.Transparent, center = Offset(width / 2, height / 2), radius = width * 0.42f)

    /**
     * The whole stage in [color]: it floods out from where the word is, [age] ms after it's sung, and
     * [alpha] takes it away again. [dark] leaves only a spot of light on the words.
     */
    fun flood(scope: DrawScope, color: Color, dark: Boolean, alpha: Float, age: Long, from: Offset, kick: Float) = with(scope) {
        if (alpha <= 0.01f) return@with
        val open = Pose.ease(age / 380f)
        val r = far * open
        if (open < 1f) {
            drawCircle(color, r, from, alpha = alpha)
            drawCircle(Color.White, r, from, alpha = alpha * 0.5f * (1f - open), style = Stroke(unit * 0.02f))
        } else drawRect(color, alpha = alpha)
        val k = alpha * open
        if (dark) {
            drawRect(spot, alpha = k * (1f + 0.3f * kick))
            // Dust in the light.
            for (i in 0 until many(30)) {
                val up = (age * 0.00006f * (1f + chance(i * 3 + 1)) + chance(i * 3 + 2)) % 1f
                drawCircle(Color.White.copy(alpha = k * 0.3f * sin(up * PI.toFloat())), unit * 0.0025f, Offset(width * (0.25f + 0.5f * chance(i * 3 + 3)), height * (0.85f - up * 0.7f)))
            }
        } else {
            drawRect(vignette, alpha = k)
            // Rings going out on the beat, so a flat colour isn't flat.
            for (i in 0 until 4) {
                val on = (age / 1_900f + i / 4f) % 1f
                drawCircle(Color.White.copy(alpha = k * 0.13f * (1f - on) * (1f + kick)), far * 0.6f * on, Offset(width / 2, height / 2), style = Stroke(unit * 0.02f * (1f + kick)))
            }
        }
        Unit
    }

    /** A burst of light and streaks where a drop hits, [age] ms after. */
    fun boom(scope: DrawScope, color: Color, age: Long) = with(scope) {
        if (age !in 0..900) return@with
        val t = age / 900f
        val out = 1f - (1f - t) * (1f - t) * (1f - t)
        if (age < 260) drawRect(Color.White, alpha = 0.34f * (1f - age / 260f))
        val middle = Offset(width / 2, height / 2)
        for (i in 0 until 2) drawCircle(color, far * 0.55f * (out - i * 0.12f).coerceAtLeast(0f), middle, alpha = 0.7f * (1f - t), style = Stroke(unit * 0.05f * (1f - t)))
        for (i in 0 until many(56)) {
            val turn = chance(i * 3 + 1) * 2 * PI.toFloat()
            val dir = Offset(cos(turn), sin(turn))
            val from = far * (0.08f + out * (0.3f + 0.3f * chance(i * 3 + 2)))
            drawLine(if (i % 3 == 0) Color.White else color, middle + dir * from, middle + dir * (from + far * 0.09f * (1f - t)), unit * 0.008f * (1f - t), StrokeCap.Round, alpha = 0.9f * (1f - t))
        }
    }

    /** The edges darkening, for when things go quiet. */
    fun hush(scope: DrawScope, alpha: Float) = with(scope) {
        if (alpha > 0.01f) drawRect(dim, alpha = alpha)
    }

    private val dim = Brush.radialGradient(0f to Color.Black.copy(alpha = 0.25f), 0.35f to Color.Black.copy(alpha = 0.5f), 1f to Color.Black.copy(alpha = 0.92f), center = Offset(width / 2, height / 2), radius = width * 0.6f)
}
