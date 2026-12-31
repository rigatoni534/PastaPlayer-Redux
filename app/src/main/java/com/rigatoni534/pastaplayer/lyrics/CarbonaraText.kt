package com.rigatoni534.pastaplayer.lyrics

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import androidx.compose.ui.graphics.lerp
import com.rigatoni534.pastaplayer.settings.LyricsWordStyle
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.rigatoni534.pastaplayer.Device
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val CanBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Where a word sits in the laid-out text, and which way it reads. */
private class WordBox(
    val word: WordTiming,
    val rect: Rect,
    val rtl: Boolean,
    /** Where its letters begin (and the last one ends), for a held word that can be taken apart: some scripts join up. */
    val letters: FloatArray?,
)

private fun boxes(l: TextLayoutResult, words: List<WordTiming>): List<WordBox> {
    val length = l.layoutInput.text.length
    return words.mapNotNull { w ->
        if (w.from >= length || w.to > length || w.to <= w.from) return@mapNotNull null
        val line = l.getLineForOffset(w.from)
        // Cut off by the most lines there's room for.
        if (line >= l.lineCount || w.from >= l.getLineEnd(line)) return@mapNotNull null
        val rtl = l.getBidiRunDirection(w.from) == ResolvedTextDirection.Rtl
        val a = l.getHorizontalPosition(w.from, true)
        val b = if (l.getLineForOffset(w.to) == line) l.getHorizontalPosition(w.to, true) else if (rtl) l.getLineLeft(line) else l.getLineRight(line)
        val text = l.layoutInput.text
        val apart = w.held && !rtl && l.getLineForOffset(w.to - 1) == line && (w.from until w.to).all { text[it].code < 0x250 }
        val letters = if (apart) FloatArray(w.to - w.from + 1) { i -> if (i == w.to - w.from) maxOf(a, b) else l.getHorizontalPosition(w.from + i, true) } else null
        WordBox(w, Rect(minOf(a, b), l.getLineTop(line), maxOf(a, b), l.getLineBottom(line)), rtl, letters)
    }
}

/** The light that follows the words, which moves on smoothly from one to the next. */
private class Aura {
    var x = Float.NaN
    var y = 0f
    var power = 0f
    private var last = 0L

    fun follow(toX: Float, toY: Float, toPower: Float) {
        val now = System.nanoTime()
        val dt = ((now - last) / 1e9f).coerceIn(0f, 0.1f)
        last = now
        if (x.isNaN()) {
            x = toX
            y = toY
        }
        val k = 1 - exp(-dt * 9f)
        x += (toX - x) * k
        y += (toY - y) * k
        // Quick to flare up, slow to die down, like light should.
        power += (toPower - power) * (1 - exp(-dt * (if (toPower > power) 22f else 6f)))
    }
}

/**
 * One line of Carbonara-Sync. As each word is sung it fills with light from its first letter to its
 * last, syllable by syllable, and springs up a touch; a held note swells letter by letter. With a
 * [glow] colour, the words light up in it: close and sharp around the letters, wide and soft around
 * the word being sung, and as an aura behind the line that moves with the singer, all as strong as
 * the singer is loud ([power], 0..1). [lit] (0..1) is how much the line is "the one being sung": at
 * 0 it's plain text.
 *
 * [textLayer] fades or blurs the words, but not the glow: a layer like that is only as big as the
 * line, and would cut the light off at its edges. For the same reason nothing around the line should
 * be such a layer. [padding] is room for the words to move in.
 */
@Composable
fun CarbonaraLine(
    text: String,
    words: List<WordTiming>,
    now: () -> Long,
    lit: () -> Float,
    style: TextStyle,
    color: Color,
    glow: Color?,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign? = null,
    power: () -> Float = { 0.6f },
    textLayer: (GraphicsLayerScope.() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(),
    wordStyle: LyricsWordStyle = LyricsWordStyle.Fill,
    /** Sung words, when they're not [color] (which is what the line is before it's lit). */
    sung: Color = color,
    /** Words still to come; null for [color], fainter. */
    upcoming: Color? = null,
    /** As wide as there is, for [textAlign] to have something to align in. */
    fill: Boolean = textAlign == TextAlign.End,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val placed = remember(layout, words) { layout?.let { boxes(it, words) }.orEmpty() }
    // The glow blurs copies of the words themselves, so it needs layers of its own (Android 12+).
    // They aren't there at all for lines that aren't being sung.
    val glowing by remember { derivedStateOf { lit() > 0.01f } }
    Box(modifier) {
        if (glow != null && glowing) {
            val aura = remember { Aura() }
            Box(
                Modifier.matchParentSize().padding(padding).drawBehind {
                    val t = now()
                    val b = placed.lastOrNull { it.word.startMs <= t } ?: placed.firstOrNull() ?: return@drawBehind
                    val p = b.word.progress(t)
                    val singing = t < b.word.endMs + 120
                    aura.follow(
                        b.rect.left + b.rect.width * (if (b.rtl) 1f - p else p), b.rect.center.y,
                        // Dark until its first word is about to be sung.
                        if (t < placed.first().word.startMs - 150) 0f else if (singing) 0.35f + 0.65f * power() else 0.12f,
                    )
                    val s = aura.power * lit().coerceIn(0f, 1f)
                    val r = (120 + 50 * aura.power).dp.toPx()
                    val at = Offset(aura.x, aura.y)
                    // Wide and low, along the line, and fading like light does: no edge to see.
                    withTransform({ scale(1.5f, 0.52f, at) }) {
                        drawCircle(
                            Brush.radialGradient(*Array(9) { i -> (i / 8f).let { f -> f to glow.copy(alpha = 0.36f * s * exp(-4.5f * f * f) * (1 - f)) } }, center = at, radius = r),
                            r, at,
                        )
                    }
                },
            )
            if (CanBlur) {
                Glow(24.dp, padding, { lit() }) {
                    val l = layout ?: return@Glow
                    val t = now()
                    val loud = power()
                    for (b in placed) {
                        val p = wordStyle.shown(b.word.progress(t))
                        // Only around the word being sung, and for a moment after.
                        val after = ((t - b.word.endMs) / 700f).coerceIn(0f, 1f)
                        val s = (0.45f + 0.55f * loud) * (1f - after) * (if (b.word.held) 1f else 0.75f)
                        if (p > 0f && s > 0.01f) glowWord(wordStyle, l, b, p, t, glow, s)
                    }
                }
                Glow(8.dp, padding, { lit() }) {
                    val l = layout ?: return@Glow
                    val t = now()
                    val loud = power()
                    for (b in placed) {
                        val p = wordStyle.shown(b.word.progress(t))
                        if (p <= 0f) continue
                        // Brightest while it's sung, then it dies down.
                        val after = ((t - b.word.endMs) / 1_100f).coerceIn(0f, 1f)
                        val s = (0.6f + 0.4f * loud) * (1f - 0.68f * after)
                        glowWord(wordStyle, l, b, p, t, glow, s)
                    }
                }
            }
        }
        Text(
            text,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
            onTextLayout = { layout = it },
            modifier = (if (fill) Modifier.fillMaxWidth() else Modifier)
                .then(if (textLayer != null) Modifier.graphicsLayer(textLayer) else Modifier)
                .padding(padding)
                .drawWithContent {
                val on = lit().coerceIn(0f, 1f)
                val l = layout
                if (on <= 0.01f || l == null || placed.isEmpty()) {
                    drawContent()
                    return@drawWithContent
                }
                val t = now()
                val waiting = if (upcoming == null) color.copy(alpha = color.alpha * (1f - 0.68f * on)) else lerp(color, upcoming, on)
                val done = if (sung == color) color else lerp(color, sung, on)
                for (b in placed) {
                    val p = b.word.progress(t)
                    when (wordStyle) {
                        LyricsWordStyle.Fill ->
                            if (b.letters != null && p > 0f && t < b.word.endMs + Settle) swell(l, b, p, t, done, waiting, on)
                            else sweep(l, b, p, done, waiting, rise(b, p, t) * on)
                        LyricsWordStyle.Bounce -> bounce(b, p, t, on) { sweep(l, b, if (p > 0f) 1f else 0f, done, waiting, 0f) }
                        LyricsWordStyle.Fade -> lerp(waiting, done, p).let { sweep(l, b, 1f, it, it, 0f) }
                        LyricsWordStyle.Plain -> sweep(l, b, 1f, done, done, 0f)
                    }
                }
            },
        )
    }
}

/** A layer of light: whatever's drawn in it, blurred by [radius]. On a TV it's made a quarter of the size: that soft, it looks the same. */
@Composable
private fun BoxScope.Glow(radius: Dp, padding: PaddingValues, strength: () -> Float, draw: DrawScope.() -> Unit) = if (Device.isTv) Box(
    Modifier
        .matchParentSize()
        .layout { m, c ->
            val p = m.measure(Constraints.fixed(c.maxWidth / 4, c.maxHeight / 4))
            layout(c.maxWidth, c.maxHeight) { p.place(0, 0) }
        }
        .graphicsLayer {
            scaleX = 4f
            scaleY = 4f
            transformOrigin = TransformOrigin(0f, 0f)
            val r = radius.toPx() / 4
            renderEffect = BlurEffect(r, r, TileMode.Decal)
            alpha = strength().coerceIn(0f, 1f)
        }
        .drawBehind {
            val x = padding.calculateLeftPadding(layoutDirection).toPx()
            val y = padding.calculateTopPadding().toPx()
            withTransform({
                scale(0.25f, 0.25f, Offset.Zero)
                translate(x, y)
            }) { draw() }
        },
) else Box(
    Modifier
        .matchParentSize()
        .graphicsLayer {
            val r = radius.toPx()
            renderEffect = BlurEffect(r, r, TileMode.Decal)
            alpha = strength().coerceIn(0f, 1f)
        }
        .padding(padding)
        .drawBehind(draw),
)

/** How much of a word is lit: only filling goes letter by letter. */
private fun LyricsWordStyle.shown(p: Float): Float = when (this) {
    LyricsWordStyle.Fill -> p
    LyricsWordStyle.Bounce, LyricsWordStyle.Fade -> if (p > 0f) 1f else 0f
    LyricsWordStyle.Plain -> 1f
}

/** A word's light, moving as the word does. [p] is from [shown]. */
private fun DrawScope.glowWord(style: LyricsWordStyle, l: TextLayoutResult, b: WordBox, p: Float, t: Long, glow: Color, strength: Float) {
    val off = glow.copy(alpha = 0f)
    when (style) {
        LyricsWordStyle.Fill -> sweep(l, b, p, glow.copy(alpha = strength), off, rise(b, p, t))
        LyricsWordStyle.Bounce -> bounce(b, b.word.progress(t), t, 1f) { sweep(l, b, p, glow.copy(alpha = strength), off, 0f) }
        LyricsWordStyle.Fade -> sweep(l, b, p, glow.copy(alpha = strength * b.word.progress(t)), off, 0f)
        LyricsWordStyle.Plain -> sweep(l, b, p, glow.copy(alpha = strength), off, 0f)
    }
}

/** The word hops and swells as it starts, and lands a touch above the others. */
private inline fun DrawScope.bounce(b: WordBox, p: Float, t: Long, on: Float, crossinline draw: DrawScope.() -> Unit) {
    if (p <= 0f) return draw()
    val s = ((t - b.word.startMs) / 1000f).coerceAtLeast(0f)
    val hop = exp(-7f * s) * sin(14f * s)
    val up = -(2.dp.toPx() * (1f - exp(-9f * s)) + 8.dp.toPx() * hop) * on
    val grow = 1f + 0.14f * hop * on
    withTransform({
        translate(top = up)
        scale(grow, grow, Offset(b.rect.center.x, b.rect.bottom))
    }) { draw() }
}

/** How long a held word takes to settle after it's sung. */
private const val Settle = 420L

/** How far a word has risen: it springs up a little past its place as it starts, further for a held note. */
private fun DrawScope.rise(b: WordBox, p: Float, t: Long): Float {
    if (p <= 0f) return 0f
    val s = ((t - b.word.startMs) / 1000f).coerceAtLeast(0f)
    val up = 1f - exp(-9f * s) * cos(11f * s)
    return -(if (b.word.held) 2.4.dp else 1.8.dp).toPx() * up
}

/** Draws a held word letter by letter: each one grows as the voice passes through it, and settles again. */
private fun DrawScope.swell(l: TextLayoutResult, b: WordBox, p: Float, t: Long, sung: Color, waiting: Color, on: Float) {
    val xs = b.letters ?: return
    val n = xs.size - 1
    // The longer it's held, the more it swells.
    val much = ((b.word.endMs - b.word.startMs - 500) / 1_500f).coerceIn(0.25f, 1f) * on
    val out = 1f - ((t - b.word.endMs).toFloat() / Settle).coerceIn(0f, 1f)
    val at = p * (n + 1f) - 0.5f
    val y = rise(b, p, t) * on
    val soft = minOf(26.dp.toPx(), b.rect.width).coerceAtLeast(1f)
    val x = b.rect.left - soft / 2 + (b.rect.width + soft) * p
    val fill = Brush.horizontalGradient(listOf(sung, waiting), startX = x - soft / 2, endX = x + soft / 2)
    val lift = 3.dp.toPx()
    for (i in 0 until n) {
        val d = (i - at) / 1.7f
        val k = exp(-d * d) * much * out
        val slack = if (i == 0 || i == n - 1) 3.dp.toPx() else 0f
        withTransform({
            translate(top = y - lift * k)
            scale(1f + 0.13f * k, 1f + 0.13f * k, Offset((xs[i] + xs[i + 1]) / 2, b.rect.bottom - b.rect.height * 0.25f))
            clipRect(xs[i] - (if (i == 0) slack else 0f), b.rect.top, xs[i + 1] + (if (i == n - 1) slack else 0f), b.rect.bottom)
        }) { drawText(l, fill) }
    }
}

/** Draws one word: [sung] as far as [p] of the way through it, [waiting] after that, with a soft edge. */
private fun DrawScope.sweep(l: TextLayoutResult, b: WordBox, p: Float, sung: Color, waiting: Color, dy: Float) {
    val r = b.rect
    val side = 3.dp.toPx()
    translate(top = dy) {
        clipRect(r.left - side, r.top, r.right + side, r.bottom) {
            when {
                p <= 0f -> drawText(l, waiting)
                p >= 1f -> drawText(l, sung)
                else -> {
                    val soft = minOf(26.dp.toPx(), r.width).coerceAtLeast(1f)
                    // The soft edge starts just before the word and ends just after it.
                    val f = if (b.rtl) 1f - p else p
                    val x = r.left - soft / 2 + (r.width + soft) * f
                    drawText(
                        l,
                        Brush.horizontalGradient(if (b.rtl) listOf(waiting, sung) else listOf(sung, waiting), startX = x - soft / 2, endX = x + soft / 2),
                    )
                }
            }
        }
    }
}
