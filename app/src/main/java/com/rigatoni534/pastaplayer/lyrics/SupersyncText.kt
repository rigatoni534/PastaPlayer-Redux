package com.rigatoni534.pastaplayer.lyrics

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
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val CanBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Where a word sits in the laid-out text, and which way it reads. */
private class WordBox(val word: WordTiming, val rect: Rect, val rtl: Boolean)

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
        WordBox(w, Rect(minOf(a, b), l.getLineTop(line), maxOf(a, b), l.getLineBottom(line)), rtl)
    }
}

/**
 * One line of Supersynced Lyrics. As each word is sung it fills with light from its first letter to
 * its last, rises a touch and glows in the song's colour, all for as long as that word takes to
 * sing. [lit] (0..1) is how much the line is "the one being sung": at 0 it's plain text.
 */
@Composable
fun SupersyncLine(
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
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val placed = remember(layout, words) { layout?.let { boxes(it, words) }.orEmpty() }
    // The glow blurs copies of the words themselves, so it needs a layer of its own (Android 12+).
    // It isn't there at all for lines that aren't being sung.
    val glowing by remember { androidx.compose.runtime.derivedStateOf { lit() > 0.01f } }
    Box(modifier) {
        if (glow != null && CanBlur && glowing) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val r = 11.dp.toPx()
                        renderEffect = BlurEffect(r, r, TileMode.Decal)
                        alpha = lit().coerceIn(0f, 1f)
                    }
                    .drawBehind {
                        val l = layout ?: return@drawBehind
                        val t = now()
                        for (b in placed) {
                            val p = b.word.progress(t)
                            if (p <= 0f) continue
                            // Brightest while it's sung, then it dies down.
                            val after = ((t - b.word.endMs) / 1_100f).coerceIn(0f, 1f)
                            val strength = (0.9f - 0.6f * after) * (if (b.word.held) 1f else 0.8f)
                            sweep(l, b, p, glow.copy(alpha = strength), glow.copy(alpha = 0f), rise(b, p))
                        }
                    },
            )
        }
        Text(
            text,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
            onTextLayout = { layout = it },
            modifier = Modifier.drawWithContent {
                val on = lit().coerceIn(0f, 1f)
                val l = layout
                if (on <= 0.01f || l == null || placed.isEmpty()) {
                    drawContent()
                    return@drawWithContent
                }
                val t = now()
                val waiting = color.copy(alpha = color.alpha * (1f - 0.68f * on))
                for (b in placed) {
                    val p = b.word.progress(t)
                    sweep(l, b, p, color, waiting, rise(b, p) * on)
                }
            },
        )
    }
}

/** How far a word has risen: a little, or more for a held note. */
private fun DrawScope.rise(b: WordBox, p: Float): Float {
    val ease = p * p * (3 - 2 * p)
    return -(if (b.word.held) 3.dp else 1.6.dp).toPx() * ease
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
