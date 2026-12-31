package com.rigatoni534.pastaplayer.lyrics

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * What single words do when they mean something: how they move, what's drawn around them, and what
 * they're painted with. Distances are in the word's own heights, so it looks the same at any size.
 */

/**
 * A word that [means] something, at [now]: sung from [start] to [end]. It's added on top of how the
 * line has it anyway. [room] is how much bigger than itself it can get without leaving the screen.
 */
internal fun Pose.act(means: Means, now: Long, start: Long, end: Long, lean: Float, kick: Float, room: Float) {
    val age = (now - start) / 1000f
    val on = age > 0f
    // Waiting to be sung, a word stays where it can be read. Only the small ones are small already.
    if (!on && means != Means.Quiet && means != Means.Small) return
    val a = max(age, 0f)
    // Settles to nothing a moment after it's sung.
    val fade = exp(-1.6f * max(0f, (now - end) / 1000f))
    val big = min(0.4f, room)
    // A word that moves is never faint while it does.
    fun bright() {
        if (on) {
            alpha = max(alpha, Pose.ease(a * 16f))
            soft = 0f
        }
    }
    when (means) {
        Means.Rise -> {
            val k = if (on) 1f - exp(-7f * a) * cos(7f * a) else 0f
            y += 0.75f * (1f - k) - 0.14f * Pose.ease(a / 1.2f) * fade
            tall *= 1f + 0.22f * exp(-6f * a) * if (on) 1f else 0f
        }
        Means.Fly -> {
            val t = min(1f, a / 1.3f)
            y -= 0.62f * sin(PI.toFloat() * t)
            x += 0.5f * sin(2 * PI.toFloat() * t)
            turn += -12f * sin(2 * PI.toFloat() * t) + 3f * sin(a * 14f) * sin(PI.toFloat() * t)
            bright()
        }
        Means.Fall -> {
            // Down from above, lands hard, and sags.
            val drop = min(1f, a / 0.28f)
            y += if (!on) -0.9f else -0.9f * (1f - drop * drop) + (if (a > 0.28f) -0.16f * abs(sin((a - 0.28f) * 11f)) * exp(-6f * (a - 0.28f)) else 0f)
            y += 0.14f * Pose.ease((a - 0.3f) / 0.9f)
            if (a > 0.28f) tall *= 1f - 0.26f * exp(-9f * (a - 0.28f))
            turn += lean * 7f * Pose.ease((a - 0.35f) / 0.8f)
            bright()
        }
        Means.Run -> {
            val k = if (on) 1f - exp(-6.5f * a) else 0f
            x += -2.6f * (1f - k)
            y += -0.09f * abs(sin(a * 17f)) * exp(-1.4f * a)
            turn += 7f * (1f - k) + if (on) 3f * sin(a * 17f) * exp(-1.6f * a) else 0f
            bright()
        }
        Means.Spin -> {
            val t = min(1f, a / 0.75f)
            turn += 360f * (1f - (1f - t) * (1f - t) * (1f - t))
            scale *= 1f + big * sin(PI.toFloat() * t)
            bright()
        }
        Means.Jump -> {
            val hop = abs(sin(a * PI.toFloat() / 0.42f)) * exp(-1.3f * a)
            y -= 0.62f * hop
            tall *= if (on) 1f + 0.16f * hop - 0.2f * (1f - hop) * exp(-2.5f * a) else 1f
            bright()
        }
        Means.Shake -> if (on) {
            x += sin(a * 71f) * 0.09f * fade
            y += sin(a * 53f + 1f) * 0.05f * fade
            turn += sin(a * 61f) * 5f * fade
            bright()
        }
        Means.Roll -> {
            val t = min(1f, a / 0.85f)
            val k = 1f - (1f - t) * (1f - t)
            x += -2.2f * (1f - k)
            turn += -360f * (1f - k)
            bright()
        }
        Means.Slide -> {
            val k = if (on) 1f - exp(-4.2f * a) else 0f
            x += 2.6f * (1f - k)
            turn += -9f * exp(-4.2f * a) * sin(min(1f, a * 1.6f) * PI.toFloat())
            bright()
        }
        Means.Swing -> if (on) {
            val swing = sin(a * 6.5f) * exp(-1.1f * a)
            turn += 17f * swing
            x += 0.28f * swing
        }
        Means.Float -> if (on) {
            val k = Pose.ease(a * 1.5f) * fade
            y += (-0.2f + 0.13f * sin(a * 2.6f)) * k
            x += 0.08f * sin(a * 1.7f) * k
            turn += 4f * sin(a * 2.1f) * k
        }
        Means.Heart -> {
            // Two thumps, like a heart, and the song's own beat on top.
            val beat = (a % 0.82f)
            val thump = exp(-16f * beat) + if (beat > 0.2f) 0.7f * exp(-16f * (beat - 0.2f)) else 0f
            if (on) scale *= 1f + min(big, 0.2f) * thump * fade + 0.1f * kick * fade
        }
        Means.Quiet -> {
            scale *= 0.58f
            y += 0.1f
            glow *= 0.15f
        }
        Means.Loud -> if (on) {
            val hit = exp(-3f * a)
            scale *= 1f + big * (0.55f + 0.45f * cos(a * 22f) * hit) * fade
            x += sin(a * 83f) * 0.07f * hit
            y += sin(a * 67f) * 0.06f * hit
            bright()
        }
        Means.Cold -> if (on) x += sin(a * 45f) * 0.018f * fade
        Means.Hot -> if (on) {
            y += sin(a * 7f) * 0.04f * fade
            tall *= 1f + 0.08f * sin(a * 9f) * fade
        }
        Means.Sleep -> {
            val k = Pose.ease(a / 1.4f)
            y += 0.18f * k
            turn += 6f * k
            scale *= 1f - 0.08f * k
        }
        Means.Stop -> if (on) {
            // Slams to a halt and doesn't move again.
            x = 0f
            y = 0f
            turn = 0f
            tall = 1f
            scale = 1f + 0.22f * exp(-18f * a)
            bright()
        }
        Means.Gone -> {
            val away = Pose.ease((now - end - 100) / 800f)
            x += 0.45f * away
            y -= 0.18f * away
            alpha *= 1f - 0.62f * away
        }
        Means.Big -> if (on) {
            scale *= 1f + min(0.55f, room) * (1f - exp(-8f * a) * cos(11f * a)) * fade
            bright()
        }
        Means.Small -> scale *= 1f - 0.45f * Pose.ease(a * 6f) * fade
        Means.Dance -> if (on) {
            y -= 0.2f * abs(sin(a * 8.5f)) * fade
            x += 0.14f * sin(a * 4.25f) * fade
            turn += 9f * sin(a * 8.5f) * fade
            bright()
        }
        else -> Unit
    }
}

/** Words that leave a trail of themselves behind as they move. */
internal val Means.trails: Boolean get() = this == Means.Rise || this == Means.Fly || this == Means.Fall || this == Means.Run || this == Means.Roll || this == Means.Slide || this == Means.Spin

/** The colours a word that means something is painted with, top to bottom. Null leaves it as the line's words are. */
internal fun paints(means: Means): List<Color>? = when (means) {
    Means.Fire -> listOf(Color(0xFFFFF3B0), Color(0xFFFFA51F), Color(0xFFFF4A12))
    Means.Rain, Means.Sea -> listOf(Color(0xFFE6F6FF), Color(0xFF9AD4FF), Color(0xFF4FA8F5))
    Means.Snow, Means.Cold -> listOf(Color.White, Color(0xFFE3F4FF), Color(0xFFA9DBFF))
    Means.Stars, Means.Moon -> listOf(Color.White, Color(0xFFEDEBFF), Color(0xFFBDB6FF))
    Means.Night -> listOf(Color(0xFFE8E6FF), Color(0xFFB6B0FF), Color(0xFF8C84F0))
    Means.Sun -> listOf(Color(0xFFFFFCE0), Color(0xFFFFE066), Color(0xFFFFB21F))
    Means.Storm -> listOf(Color.White, Color(0xFFFFF6A8), Color(0xFFBFC4FF))
    Means.Flowers -> listOf(Color(0xFFFFEAF2), Color(0xFFFFA8C8), Color(0xFFFF6FA5))
    Means.Wind -> listOf(Color.White, Color(0xFFD5FFF0), Color(0xFF93E6C8))
    Means.Heart -> listOf(Color(0xFFFFC2D0), Color(0xFFFF5C82), Color(0xFFF0234E))
    Means.Hot -> listOf(Color(0xFFFFE0A0), Color(0xFFFF7A3C), Color(0xFFE8301C))
    Means.Gold -> listOf(Color(0xFFFFF7C8), Color(0xFFFFD452), Color(0xFFC8871A), Color(0xFFFFE28A))
    Means.Money -> listOf(Color(0xFFE4FFD8), Color(0xFF8DE879), Color(0xFF2FAE55))
    else -> null
}

/** The things drawn behind and around words. */
internal class Charms {
    private val heart = Path().apply {
        moveTo(0f, 0.42f)
        cubicTo(-0.25f, 0.24f, -0.55f, 0.02f, -0.5f, -0.22f)
        cubicTo(-0.45f, -0.48f, -0.1f, -0.5f, 0f, -0.22f)
        cubicTo(0.1f, -0.5f, 0.45f, -0.48f, 0.5f, -0.22f)
        cubicTo(0.55f, 0.02f, 0.25f, 0.24f, 0f, 0.42f)
        close()
    }
    private val glint = Path().apply {
        moveTo(0f, -1f)
        quadraticTo(0.09f, -0.09f, 1f, 0f)
        quadraticTo(0.09f, 0.09f, 0f, 1f)
        quadraticTo(-0.09f, 0.09f, -1f, 0f)
        quadraticTo(-0.09f, -0.09f, 0f, -1f)
        close()
    }

    /**
     * What goes with a word [w] by [h] big that [means] something, [age] seconds after it's sung,
     * [alpha] strong. It's drawn in the word's own space, behind it.
     */
    fun draw(scope: DrawScope, means: Means, w: Float, h: Float, age: Float, alpha: Float, kick: Float, seed: Int) = with(scope) {
        if (age < 0f || alpha <= 0.01f) return@with
        val mid = Offset(w / 2, h / 2)
        when (means) {
            Means.Heart -> {
                val beat = age % 0.82f
                val thump = exp(-14f * beat) + if (beat > 0.2f) 0.7f * exp(-14f * (beat - 0.2f)) else 0f
                val grown = 1f - exp(-7f * age) * cos(9f * age)
                val size = max(h * 1.55f, min(w * 1.05f, h * 2.6f)) * grown * (1f + 0.12f * thump + 0.08f * kick)
                withTransform({
                    translate(mid.x, mid.y)
                    scale(size, size, Offset.Zero)
                }) {
                    drawPath(heart, Color(0xFFE8234C), alpha = 0.55f * alpha)
                    // It beats outwards.
                    val on = beat / 0.82f
                    withTransform({ scale(1f + 0.5f * on, 1f + 0.5f * on, Offset.Zero) }) { drawPath(heart, Color(0xFFFF7A95), alpha = 0.7f * alpha * (1f - on), style = Stroke(0.02f)) }
                }
            }
            Means.Loud -> for (i in 0 until 3) {
                val on = (age * 1.7f - i * 0.22f)
                if (on !in 0f..1f) continue
                drawOval(Color.White, Offset(mid.x - w * (0.5f + on * 0.7f), mid.y - h * (0.5f + on * 1.1f)), Size(w * (1f + on * 1.4f), h * (1f + on * 2.2f)), alpha = 0.6f * alpha * (1f - on), style = Stroke(h * 0.06f * (1f - on)))
            }
            Means.Time -> {
                val r = h * 0.95f
                val here = Pose.ease(age * 4f) * alpha
                drawCircle(Color.White, r, mid, alpha = 0.34f * here, style = Stroke(h * 0.05f))
                for (i in 0 until 12) {
                    val t = i * PI.toFloat() / 6
                    val dir = Offset(cos(t), sin(t))
                    drawLine(Color.White, mid + dir * (r * 0.82f), mid + dir * (r * 0.93f), h * 0.035f, StrokeCap.Round, alpha = 0.4f * here)
                }
                // Time flies.
                val long = age * 8f - PI.toFloat() / 2
                val short = age * 1.1f - PI.toFloat() / 2
                drawLine(Color.White, mid, mid + Offset(cos(long), sin(long)) * (r * 0.78f), h * 0.04f, StrokeCap.Round, alpha = 0.5f * here)
                drawLine(Color.White, mid, mid + Offset(cos(short), sin(short)) * (r * 0.5f), h * 0.07f, StrokeCap.Round, alpha = 0.5f * here)
            }
            Means.Money -> for (i in 0 until 14) {
                val down = age * (0.9f + 0.7f * chance(seed + i * 3)) - chance(seed + i * 3 + 1) * 0.5f
                if (down !in 0f..1.6f) continue
                val x = w * chance(seed + i * 3 + 2) + (chance(i + 9) - 0.5f) * h
                val y = -h * 0.9f + down * h * 1.8f
                val r = h * 0.11f
                val face = 0.25f + 0.75f * abs(cos(age * 7f + i))
                drawOval(Color(0xFFFFD452), Offset(x - r * face, y - r), Size(r * 2 * face, r * 2), alpha = alpha * (1f - Pose.ease(down - 0.9f)))
                drawOval(Color(0xFF9C6B08), Offset(x - r * face, y - r), Size(r * 2 * face, r * 2), alpha = alpha * (1f - Pose.ease(down - 0.9f)), style = Stroke(h * 0.02f))
            }
            Means.Sleep -> for (i in 0 until 3) {
                val on = (age * 0.6f - i * 0.25f)
                if (on !in 0f..1f) continue
                val s = h * (0.1f + 0.16f * on)
                val x = w * 0.92f + h * on * 0.7f + sin(on * 7f) * h * 0.1f
                val y = h * 0.2f - h * on * 1.1f
                val a = alpha * sin(PI.toFloat() * on)
                drawLine(Color.White, Offset(x, y), Offset(x + s, y), s * 0.22f, StrokeCap.Round, alpha = a)
                drawLine(Color.White, Offset(x + s, y), Offset(x, y + s), s * 0.22f, StrokeCap.Round, alpha = a)
                drawLine(Color.White, Offset(x, y + s), Offset(x + s, y + s), s * 0.22f, StrokeCap.Round, alpha = a)
            }
            Means.Gold, Means.Cold, Means.Stars -> for (i in 0 until 9) {
                val on = (age * (0.8f + 0.5f * chance(seed + i)) + chance(seed + i * 7 + 1)) % 1f
                val round = (age * (0.8f + 0.5f * chance(seed + i)) + chance(seed + i * 7 + 1)).toInt()
                val x = w * (-0.04f + 1.08f * chance(seed + i * 11 + round * 5 + 2))
                val y = h * (-0.05f + 1.1f * chance(seed + i * 11 + round * 5 + 3))
                val s = h * 0.24f * sin(PI.toFloat() * on) * if (age < 2.6f) 1f else 0f
                if (s <= 0.5f) continue
                withTransform({
                    translate(x, y)
                    scale(s, s, Offset.Zero)
                }) { drawPath(glint, if (means == Means.Gold) Color(0xFFFFF0AE) else Color.White, alpha = alpha) }
            }
            Means.Run, Means.Slide -> {
                // Lines of speed where it came from.
                val gone = exp(-4.5f * age)
                val way = if (means == Means.Run) -1f else 1f
                for (i in 0 until 7) {
                    val y = h * (0.16f + 0.11f * i)
                    val from = if (way < 0) -h * (0.2f + chance(i + seed)) else w + h * (0.2f + chance(i + seed))
                    drawLine(Color.White, Offset(from, y), Offset(from + way * h * (1f + 2.4f * chance(i * 3 + seed)), y), h * 0.035f, StrokeCap.Round, alpha = alpha * gone * 0.85f)
                }
            }
            Means.Fall, Means.Jump -> {
                // Dust where it lands.
                val since = age - if (means == Means.Fall) 0.28f else 0.42f
                if (since !in 0f..0.6f) return@with
                for (i in 0 until 12) {
                    val way = (chance(seed + i) - 0.5f) * 2
                    val x = mid.x + way * (w * 0.55f + h * since * 1.4f)
                    val y = h * 0.92f - abs(way) * h * since * 0.4f * chance(seed + i + 30)
                    drawCircle(Color.White, h * (0.02f + 0.07f * chance(seed + i + 60)) * (1f - since), Offset(x, y), alpha = alpha * 0.7f * (1f - since / 0.6f))
                }
            }
            else -> Unit
        }
        Unit
    }

    /** The pieces a word [w] by [h] big breaks into: each a slice of it, with a jagged edge either side. */
    class Shards(val pieces: List<Path>, val cracks: Path)

    fun shards(w: Float, h: Float, seed: Int): Shards {
        val n = (w / (h * 0.42f)).toInt().coerceIn(3, 9)
        // Each cut is a zigzag from over the word to under it.
        val cuts = (0..n).map { i ->
            FloatArray(5) { k ->
                if (i == 0) -h * 0.3f else if (i == n) w + h * 0.3f
                else w * i / n + (chance(seed + i * 31 + k) - 0.5f) * h * 0.42f
            }
        }
        fun y(k: Int) = h * (-0.15f + 1.3f * k / 4f)
        val pieces = (0 until n).map { i ->
            Path().apply {
                moveTo(cuts[i][0], y(0))
                for (k in 0..4) lineTo(cuts[i + 1][k], y(k))
                for (k in 4 downTo 0) lineTo(cuts[i][k], y(k))
                close()
            }
        }
        val cracks = Path().apply {
            for (i in 1 until n) {
                moveTo(cuts[i][0], y(0))
                for (k in 1..4) lineTo(cuts[i][k], y(k))
                val k = 1 + (seed + i and 1)
                moveTo(cuts[i][k], y(k))
                lineTo(cuts[i][k] + (chance(seed + i) - 0.5f) * h * 0.7f, y(k) + h * 0.16f)
            }
        }
        return Shards(pieces, cracks)
    }

    /**
     * A word coming apart, [age] seconds after it's sung: a flash of cracks, then the pieces jolt
     * apart and hang there, near enough to still read.
     */
    fun shatter(scope: DrawScope, text: TextLayoutResult, shards: Shards, age: Float, color: Color, seed: Int, draw: () -> Unit) = with(scope) {
        val w = text.size.width.toFloat()
        val h = text.size.height.toFloat()
        val apart = 1f - exp(-14f * age) * cos(9f * age)
        val sag = Pose.ease((age - 0.5f) / 1.6f)
        val n = shards.pieces.size
        shards.pieces.forEachIndexed { i, piece ->
            val side = i - (n - 1) / 2f
            val c = chance(seed + i * 13)
            withTransform({
                translate(side * h * 0.055f * apart, ((c - 0.5f) * 0.3f + (chance(seed + i * 17) - 0.3f) * 0.2f * sag) * h * apart)
                rotate((chance(seed + i * 19) - 0.5f) * 17f * apart * (1f + 0.5f * sag), Offset(w * (i + 0.5f) / n, h / 2))
            }) { clipPath(piece) { draw() } }
        }
        val flash = exp(-7f * age)
        drawPath(shards.cracks, Color.White, alpha = flash, style = Stroke(h * 0.022f))
        // Splinters.
        for (i in 0 until 26) {
            if (age > 0.9f) break
            val turn = chance(seed + i * 3) * 2 * PI.toFloat()
            val far = h * (0.4f + 1.4f * chance(seed + i * 3 + 1)) * (1f - exp(-5f * age))
            val at = Offset(w * chance(seed + i * 3 + 2) + cos(turn) * far, h / 2 + sin(turn) * far + h * 1.2f * age * age)
            drawLine(color, at, at + Offset(cos(turn + age * 9f), sin(turn + age * 9f)) * (h * 0.09f), h * 0.03f, StrokeCap.Round, alpha = 1f - age / 0.9f)
        }
    }

    fun paint(means: Means, h: Float): Brush? = paints(means)?.let { Brush.verticalGradient(it, startY = h * 0.18f, endY = h * 0.86f) }
}
