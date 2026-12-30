@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.lyrics

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.graphics.shapes.toPath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The scenery behind the full screen lyrics. All of it is a few flat shapes, so a TV can draw it
 * every frame: no blurring, and nothing made anew as it moves.
 */
internal class Backdrops(private val width: Float, private val height: Float) {
    private val unit = min(width, height)

    /** The app's own shapes, one unit across with their middles where they're put. */
    private val shapes: List<Path> by lazy {
        listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Flower, MaterialShapes.Sunny, MaterialShapes.Clover4Leaf, MaterialShapes.Pentagon, MaterialShapes.Cookie4Sided)
            .map { it.toPath().asComposePath() }
    }

    /** One beam, one unit long, pointing right. */
    private val beam = Path().apply {
        moveTo(0f, 0f)
        lineTo(1f, -0.11f)
        lineTo(1f, 0.11f)
        close()
    }

    /**
     * [scenery], [alpha] strong, in [tone]. [flown] is how far things have travelled (faster where the
     * song has more going on), [ms] the time in it, and [kick] the beat.
     */
    fun draw(scope: DrawScope, scenery: Scenery, alpha: Float, tone: Color, flown: Float, ms: Long, kick: Float, energy: Float) = with(scope) {
        if (alpha <= 0.01f) return@with
        when (scenery) {
            Scenery.Rays -> rays(alpha, tone, flown, kick, energy)
            Scenery.Rings -> rings(alpha, tone, flown, kick)
            Scenery.Shapes -> drifting(alpha, tone, flown, kick)
            Scenery.Bars -> bars(alpha, tone, flown, ms, kick, energy)
            Scenery.Bubbles -> bubbles(alpha, tone, flown, kick)
            Scenery.Warp -> warp(alpha, tone, flown, kick, energy)
        }
    }

    /** Beams turning slowly around the middle. */
    private fun DrawScope.rays(alpha: Float, tone: Color, flown: Float, kick: Float, energy: Float) {
        val long = sqrt(width * width + height * height) * 0.6f
        val color = tone.copy(alpha = alpha * (0.10f + 0.07f * energy + 0.14f * kick))
        for (i in 0 until 12) {
            withTransform({
                translate(width / 2, height / 2)
                rotate(i * 30f + flown * 7f, Offset.Zero)
                scale(long, long, Offset.Zero)
            }) { drawPath(beam, color) }
        }
    }

    /** Rings spreading out from the middle. */
    private fun DrawScope.rings(alpha: Float, tone: Color, flown: Float, kick: Float) {
        for (i in 0 until 5) {
            val out = (flown * 0.16f + i / 5f) % 1f
            val a = alpha * (1f - out) * Pose.ease(out * 6f) * (0.32f + 0.4f * kick)
            drawCircle(tone.copy(alpha = a.coerceIn(0f, 1f)), out * width * 0.62f * (1f + 0.03f * kick), Offset(width / 2, height / 2), style = Stroke(unit * (0.008f + 0.03f * (1f - out))))
        }
    }

    /** Big shapes turning as they drift across, swelling with the beat. */
    private fun DrawScope.drifting(alpha: Float, tone: Color, flown: Float, kick: Float) {
        for (i in 0 until 7) {
            val size = unit * (0.16f + 0.26f * chance(i * 13 + 1))
            val way = if (i % 2 == 0) 1f else -1f
            val across = width + size * 2
            val x = ((chance(i * 13 + 2) * across + flown * unit * 0.05f * way * (0.5f + chance(i * 13 + 3))) % across + across) % across - size
            // Down the sides more than the middle, where the words are.
            val y = height * ((i + 0.5f) / 7f) + sin(flown * 0.7f + i * 2.1f) * unit * 0.05f
            val grown = size * (1f + 0.16f * kick)
            withTransform({
                translate(x, y)
                rotate(flown * 24f * way + i * 40f, Offset.Zero)
                scale(grown, grown, Offset.Zero)
                translate(-0.5f, -0.5f)
            }) { drawPath(shapes[i % shapes.size], tone.copy(alpha = alpha * (0.14f + 0.12f * kick))) }
        }
    }

    /** An equalizer standing along the bottom and hanging from the top. */
    private fun DrawScope.bars(alpha: Float, tone: Color, flown: Float, ms: Long, kick: Float, energy: Float) {
        val n = 32
        val step = width / n
        val color = tone.copy(alpha = alpha * (0.26f + 0.2f * kick))
        for (i in 0 until n) {
            val wave = 0.5f + 0.5f * sin(ms / (110f + 90f * chance(i * 5 + 1)) + i * 0.8f + flown)
            val h = height * (0.025f + (0.05f + 0.2f * energy * energy + 0.1f * kick) * wave)
            val x = (i + 0.5f) * step
            drawLine(color, Offset(x, height), Offset(x, height - h), step * 0.5f, StrokeCap.Round)
            drawLine(color.copy(alpha = color.alpha * 0.5f), Offset(width - x, 0f), Offset(width - x, h * 0.55f), step * 0.5f, StrokeCap.Round)
        }
    }

    /** Soft round bubbles rising and wobbling. */
    private fun DrawScope.bubbles(alpha: Float, tone: Color, flown: Float, kick: Float) {
        for (i in 0 until 20) {
            val near = chance(i * 11 + 1)
            val r = unit * (0.015f + 0.07f * near * near) * (1f + 0.2f * kick)
            val up = (flown * 0.09f * (0.4f + near) + chance(i * 11 + 2)) % 1f
            val at = Offset(chance(i * 11 + 3) * width + sin(flown * 1.3f + i) * unit * 0.03f, height + r - up * (height + r * 2))
            drawCircle(tone.copy(alpha = alpha * 0.17f), r, at)
            drawCircle(tone.copy(alpha = alpha * (0.34f + 0.3f * kick)), r, at, style = Stroke(unit * 0.003f))
        }
    }

    /** Flying through stars: streaks rushing out of the middle. */
    private fun DrawScope.warp(alpha: Float, tone: Color, flown: Float, kick: Float, energy: Float) {
        val far = sqrt(width * width + height * height) / 2
        val middle = Offset(width / 2, height / 2)
        for (i in 0 until 48) {
            val turn = chance(i * 3 + 1) * 2 * PI.toFloat()
            val out = (flown * 0.22f * (0.5f + chance(i * 3 + 2)) + chance(i * 3 + 3)) % 1f
            val dir = Offset(cos(turn), sin(turn))
            val from = far * (0.18f + out * out * 0.9f)
            val long = far * out * (0.03f + 0.09f * energy + 0.09f * kick)
            val color = (if (i % 4 == 0) Color.White else tone).copy(alpha = alpha * Pose.ease(out * 4f) * (0.45f + 0.35f * kick))
            drawLine(color, middle + dir * from, middle + dir * (from + long), unit * (0.002f + 0.006f * out), StrokeCap.Round)
        }
    }

    /** A burst of confetti out of the middle, [age] ms after it went off. */
    fun burst(scope: DrawScope, age: Long, accent: Color, second: Color, seed: Int) = with(scope) {
        val t = age / 1000f
        if (t < 0f || t > 1.8f) return@with
        val out = (1f - exp(-3.2f * t))
        val fade = 1f - Pose.ease((t - 1f) / 0.8f)
        val piece = unit * 0.018f
        for (i in 0 until 60) {
            val turn = chance(seed * 101 + i * 7 + 1) * 2 * PI.toFloat()
            val speed = width * (0.14f + 0.4f * chance(seed * 101 + i * 7 + 2))
            val x = width / 2 + cos(turn) * speed * out
            val y = height / 2 + sin(turn) * speed * out * 0.7f + height * 0.22f * t * t
            val color = when (i % 3) { 0 -> accent; 1 -> second; else -> Color.White }.copy(alpha = 0.85f * fade)
            withTransform({
                translate(x, y)
                rotate(turn * 57f + t * 420f * (chance(i * 7 + 3) - 0.5f), Offset.Zero)
            }) {
                if (i % 4 == 0) drawCircle(color, piece * 0.45f, Offset.Zero)
                else drawRoundRect(color, Offset(-piece / 2, -piece / 4), Size(piece, piece / 2), CornerRadius(piece / 6))
            }
        }
    }

    /** One of the shapes, turning behind a word [w] by [h] big. */
    fun halo(scope: DrawScope, color: Color, alpha: Float, now: Long, w: Float, h: Float) = with(scope) {
        if (alpha <= 0.01f) return@with
        val size = h * 1.35f
        withTransform({
            translate(w / 2, h / 2)
            // As wide as the word, if that's wider than it is tall.
            scale((w / size).coerceIn(1f, 2.4f), 1f, Offset.Zero)
            rotate(now / 22f, Offset.Zero)
            scale(size, size, Offset.Zero)
            translate(-0.5f, -0.5f)
        }) { drawPath(shapes[0], color.copy(alpha = (alpha * 0.22f).coerceIn(0f, 1f))) }
    }
}
