package com.rigatoni534.pastaplayer.lyrics

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The cover, and how much it needs brightening to show up as letters on a dark stage. */
internal class Art(val image: ImageBitmap) {
    val lift: ColorFilter?

    init {
        val map = image.toPixelMap()
        var total = 0f
        for (y in 0 until 12) for (x in 0 until 12) {
            val c = map[(x * 2 + 1) * map.width / 24, (y * 2 + 1) * map.height / 24]
            total += 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
        }
        val light = total / 144
        lift = if (light >= 0.42f) null else {
            val up = (0.42f - light).coerceAtMost(0.34f)
            val s = 1f + up * 0.8f
            val o = up * 190f
            ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(s, 0f, 0f, 0f, o, 0f, s, 0f, 0f, o, 0f, 0f, s, 0f, o, 0f, 0f, 0f, 1f, 0f)))
        }
    }
}

/**
 * The song's name, filling the screen, with the cover itself showing through the letters. Each time
 * it comes back it's bigger, and the last time the letters open up into the whole cover, which then
 * settles back. With no cover, the letters hold moving colour instead.
 */
internal class NameShow(
    name: String, private val measurer: TextMeasurer, font: TextStyle, private val screen: Density,
    private val width: Float, private val height: Float, private val nth: Int, private val of: Int,
    /** When each sung word of it starts, counted from the first. */
    private val at: LongArray,
) {
    private class Word(val text: TextLayoutResult, val x: Float, val y: Float) {
        val w = text.size.width.toFloat()
        val h = text.size.height.toFloat()
    }

    private val last = nth == of - 1
    private val words: List<Word>
    /** How thick the letters are made, on top of their own weight: the thicker, the more of the cover shows. */
    private val fat: Float
    private val full = Rect(0f, 0f, width, height)
    private val layer = Paint()
    private val opened = Path()

    init {
        val style = font.copy(fontWeight = FontWeight.Black, letterSpacing = font.letterSpacing, lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified)
        fun measure(s: String, px: Float) = with(screen) { measurer.measure(s, style.copy(fontSize = px.toSp()), overflow = TextOverflow.Visible, softWrap = false, maxLines = 1, density = screen) }
        val parts = name.uppercase().split(' ').filter { it.isNotEmpty() }.ifEmpty { listOf(name) }
        val first = parts.map { measure(it, 100f) }
        // Bigger every time.
        val grown = if (of <= 1) 1f else 0.74f + 0.26f * nth / (of - 1f)
        val roomW = width * 0.93f * grown
        val roomH = height * 0.86f * grown
        val gaps = FloatArray(parts.size) { if (it < parts.lastIndex) 26f else 0f }
        val rows = poster(FloatArray(parts.size) { first[it].size.width.toFloat() }, gaps, first[0].size.height.toFloat(), roomW, roomH, height, 1f)
        words = rows.flatMap { r ->
            var x = (width - r.width) / 2
            (r.from..r.to).map { i ->
                val l = measure(parts[i], 100f * r.scale)
                val word = Word(l, x, (height - roomH) / 2 + r.y)
                x += (first[i].size.width + gaps[i]) * r.scale
                word
            }
        }
        fat = (words.minOfOrNull { it.h } ?: 100f) * 0.024f
    }

    /** How long after it started the last one's letters open up. */
    private val opensAt = (at.lastOrNull() ?: 0L) + 800L

    /**
     * The name, [age] ms after its first word was sung. [strength] takes it away again.
     */
    fun draw(scope: DrawScope, art: Art?, age: Long, strength: Float, ms: Long, accent: Color, second: Color, kick: Float) = with(scope) {
        if (strength <= 0.004f) return@with
        val t = ms / 1000f
        val here = Pose.ease((age + 260) / 260f) * strength
        // Everything else clears away.
        drawRect(Color(0xFF050506), alpha = here * 0.86f)
        // Only a cover has anything to open up into: without one the letters stay.
        val opening = if (last && art != null) ((age - opensAt) / 900f).coerceIn(0f, 1f) else 0f
        val open = Pose.ease(opening)
        val settle = Pose.ease((age - opensAt - 1_500) / 900f)
        // Behind it all, the same picture, far off.
        if (art != null) picture(art, fill(art, 1.12f + 0.06f * Pose.ease(age / 4000f)), 0.16f * here + 0.1f * open * strength)

        // A slow push in for as long as it's there, and a nudge from every beat.
        val push = 0.96f + 0.05f * Pose.ease(age / 2600f) + 0.018f * kick
        val shown = 1f - open
        withTransform({ scale(push, push, center) }) {
            // A shadow under the letters, so they lift off a dark picture too.
            words.forEachIndexed { i, w -> word(w, i, age) { scale, a ->
                translate(0f, fat * 1.6f) { drawText(w.text, Color.Black, alpha = 0.6f * a * here * shown, drawStyle = Stroke(fat * 3.4f, join = StrokeJoin.Round)) }
                // Waiting to be sung: the outline of what's coming.
                drawText(w.text, Color.White, alpha = 0.3f * (1f - a) * here * shown, drawStyle = Stroke(fat * 0.35f, join = StrokeJoin.Round))
                // A white rim, so every letter stands clear whatever's in the picture there.
                drawText(w.text, Color.White, alpha = 0.95f * a * here * shown, drawStyle = Stroke(fat * 2f, join = StrokeJoin.Round))
            } }
        }

        // The picture, only where the letters are. At the very end they give way to the window that opens out of them.
        // Faded as a whole, the picture along with the letters that hold it.
        layer.alpha = (here * shown).coerceIn(0f, 1f)
        drawIntoCanvas { it.saveLayer(full, layer) }
        withTransform({ scale(push, push, center) }) {
            words.forEachIndexed { i, w -> word(w, i, age) { _, a ->
                if (a > 0.01f) {
                    drawText(w.text, Color.White, alpha = a)
                    drawText(w.text, Color.White, alpha = a, drawStyle = Stroke(fat * (1f + 5f * open), join = StrokeJoin.Round))
                }
            } }
        }
        val drift = 1.04f + 0.1f * Pose.ease(age / 5000f) + 0.02f * kick
        if (art != null) {
            picture(art, fill(art, drift), 1f, BlendMode.SrcIn)
        } else {
            drawRect(
                Brush.linearGradient(listOf(accent, Color.White, second, accent), Offset(width * (0.5f + 0.7f * cos(t * 1.1f)), 0f), Offset(width * (0.5f - 0.7f * cos(t * 1.1f)), height)),
                blendMode = BlendMode.SrcIn,
            )
            for (i in 0 until 9) {
                val x = width * (chance(i * 3 + 1) + 0.12f * sin(t * (0.6f + chance(i * 3 + 2)) + i))
                val y = height * (chance(i * 3 + 3) + 0.16f * cos(t * 0.8f + i * 1.7f))
                drawCircle(if (i % 3 == 0) Color.White else if (i % 3 == 1) accent else second, height * (0.1f + 0.14f * chance(i + 40)), Offset(x, y), alpha = 0.6f, blendMode = BlendMode.SrcAtop)
            }
        }
        drawIntoCanvas { it.restore() }

        if (art != null && open > 0f) {
            val side = height * (0.9f - 0.24f * settle)
            val square = Rect(Offset((width - side) / 2, (height - side) / 2 - height * 0.02f * settle), Size(side, side))
            val half = side * open / 2
            val window = RoundRect(Rect(square.center, half), CornerRadius(half * (1f - 0.9f * open)))
            opened.reset()
            opened.addRoundRect(window)
            // It starts as the piece of the picture the letters had there, and draws back to all of it.
            clipPath(opened) { picture(art, between(fill(art, drift), cover(art, square), open), here) }
            // The cover's own edge, once it's whole.
            val corner = CornerRadius(side * 0.05f)
            drawRoundRect(Color.White, square.topLeft, square.size, corner, Stroke(height * 0.006f), alpha = 0.8f * Pose.ease((open - 0.8f) * 5f) * strength)
        }
        // A ring of light off each word as it lands.
        words.forEachIndexed { i, w ->
            val since = age - time(i)
            if (since in 0..600) {
                val k = since / 600f
                drawRoundRect(
                    Color.White, Offset(w.x - w.h * k * 0.5f, w.y - w.h * k * 0.35f), Size(w.w + w.h * k, w.h * (1f + 0.7f * k)), CornerRadius(w.h * 0.4f),
                    Stroke(fat * 1.5f * (1f - k)), alpha = 0.5f * (1f - k) * here * shown,
                )
            }
        }
    }

    /** When word [i] of the name lands: with the sung word, if there's one for each. */
    private fun time(i: Int): Long = when {
        at.size == words.size -> at[i]
        words.size > 1 && at.size > 1 -> at[i * (at.size - 1) / (words.size - 1)]
        else -> i * 90L
    }

    /** Draws [w] as it stands: dropping in from big when its time comes. [block] gets its scale and how much of it is there. */
    private inline fun DrawScope.word(w: Word, i: Int, age: Long, block: DrawScope.(Float, Float) -> Unit) {
        val since = (age - time(i)) / 1000f
        val on = since > 0f
        val over = if (on) exp(-9f * since) * cos(13f * since) else 0f
        val scale = if (on) 1f + 0.32f * over else 0.97f
        val a = if (on) Pose.ease(since * 14f) else 0f
        withTransform({
            translate(w.x, w.y)
            scale(scale, scale, Offset(w.w / 2, w.h / 2))
        }) { block(scale, a) }
    }

    /** Where the picture goes to cover the whole screen, [zoom] times over. */
    private fun fill(art: Art, zoom: Float): Rect = cover(art, full, zoom)

    /** Where the picture goes to cover [area], in its own shape: whatever sticks out is cut off. */
    private fun cover(art: Art, area: Rect, zoom: Float = 1f): Rect {
        val k = max(area.width / art.image.width, area.height / art.image.height) * zoom
        val w = art.image.width * k
        val h = art.image.height * k
        return Rect(area.center - Offset(w / 2, h / 2), Size(w, h))
    }

    private fun between(a: Rect, b: Rect, t: Float) = Rect(a.left + (b.left - a.left) * t, a.top + (b.top - a.top) * t, a.right + (b.right - a.right) * t, a.bottom + (b.bottom - a.bottom) * t)

    private fun DrawScope.picture(art: Art, to: Rect, alpha: Float, blend: BlendMode = BlendMode.SrcOver) {
        drawImage(
            art.image, dstOffset = IntOffset(to.left.toInt(), to.top.toInt()), dstSize = IntSize(to.width.toInt(), to.height.toInt()),
            alpha = alpha.coerceIn(0f, 1f), colorFilter = art.lift, blendMode = blend, filterQuality = FilterQuality.Low,
        )
    }
}
