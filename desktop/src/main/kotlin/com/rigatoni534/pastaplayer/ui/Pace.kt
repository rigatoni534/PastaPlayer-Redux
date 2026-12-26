package com.rigatoni534.pastaplayer.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.awaitCancellation
import java.awt.EventQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.ceil
import kotlin.math.roundToInt

/*
 * How things that never stop moving are drawn. A window is drawn again as a whole for every little
 * change in it, so here they all move together, on one beat, and what takes work to draw is kept as
 * a picture.
 */

/**
 * Calls [onFrame] with the time in nanoseconds, over and over until it's cancelled, for things that
 * keep moving by themselves. [smooth] is for what people follow closely, like the words of a song.
 */
suspend fun keepMoving(smooth: Boolean = false, onFrame: (Long) -> Unit): Nothing = Beat.join(smooth, onFrame)

/** The beat everything moves on. It only runs while something wants it and the window can be seen. */
object Beat {
    /** Milliseconds from one to the next. (Not tens: Windows only keeps good time for the others.) */
    const val CALM = 33L
    const val SMOOTH = 16L

    private val lock = Object()
    private var calm = 0
    private var smooth = 0
    /** What moves. Only touched on the window's own thread. */
    private val moving = LinkedHashSet<(Long) -> Unit>()
    private val waiting = AtomicBoolean()

    /** Whether the window can be seen at all. */
    var seen = true
        set(value) = synchronized(lock) {
            field = value
            lock.notifyAll()
        }

    /** How long until the next beat, or null while nobody's waiting for one. */
    internal fun pause(): Long? = synchronized(lock) { if (!seen || calm + smooth == 0) null else if (smooth > 0) SMOOTH else CALM }

    suspend fun join(smooth: Boolean, onBeat: (Long) -> Unit): Nothing {
        // One of its own, in case the same one joins twice.
        val mine: (Long) -> Unit = { onBeat(it) }
        moving += mine
        count(smooth, 1)
        try {
            awaitCancellation()
        } finally {
            moving -= mine
            count(smooth, -1)
        }
    }

    /** Everything moves in one go, so the window is drawn once for all of it. A window that's too busy skips a beat. */
    private fun beat() {
        if (!waiting.compareAndSet(false, true)) return
        EventQueue.invokeLater {
            waiting.set(false)
            val now = System.nanoTime()
            moving.toList().forEach { it(now) }
        }
    }

    private fun count(smooth: Boolean, by: Int) = synchronized(lock) {
        if (smooth) this.smooth += by else calm += by
        lock.notifyAll()
    }

    init {
        thread(isDaemon = true, name = "pasta-beat") {
            var next = System.nanoTime()
            while (true) {
                val wait = pause()
                if (wait == null) {
                    synchronized(lock) { while (pause() == null) lock.wait() }
                    next = System.nanoTime()
                    continue
                }
                next += wait * 1_000_000
                val left = (next - System.nanoTime()) / 1_000_000
                // After a hiccup it carries on from now, instead of catching up.
                if (left > 0) Thread.sleep(left) else next = System.nanoTime().also { Thread.sleep(1) }
                beat()
            }
        }
    }
}

/** What [block] draws on [size], kept as a picture [scale] times as sharp. It's never drawn on again, so the graphics card can hold on to it. */
internal fun picture(density: Density, size: IntSize, scale: Float = 1f, block: DrawScope.() -> Unit): ImageBitmap =
    ImageBitmap((size.width * scale).roundToInt().coerceAtLeast(1), (size.height * scale).roundToInt().coerceAtLeast(1)).also {
        val canvas = Canvas(it)
        canvas.scale(it.width / size.width.toFloat(), it.height / size.height.toFloat())
        // One of its own when it's drawn from inside another's drawing.
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, canvas, Size(size.width.toFloat(), size.height.toFloat()), block)
        it.asSkiaBitmap().setImmutable()
    }

/** Says a picture is finished and won't be drawn on again, so the graphics card can hold on to it. */
fun ImageBitmap.finished(): ImageBitmap = apply { asSkiaBitmap().setImmutable() }

/** Something that takes work to draw, but rarely changes. */
class Still {
    private var key: Any? = null
    private var size = IntSize.Zero
    private var kept: ImageBitmap? = null

    /**
     * Draws [block]. It's kept as a picture until [key] or the size changes, [scale] times as sharp
     * as the screen (soft things don't need all of it).
     */
    fun draw(scope: DrawScope, key: Any?, scale: Float = 1f, block: DrawScope.() -> Unit) {
        val full = IntSize(ceil(scope.size.width).toInt(), ceil(scope.size.height).toInt())
        if (full.width <= 0 || full.height <= 0) return
        val image = kept?.takeIf { size == full && this.key == key } ?: run {
            picture(scope, full, scale, block).also {
                // Whoever's still drawing the last one has what they need of it.
                kept?.asSkiaBitmap()?.close()
                kept = it
                size = full
                this.key = key
            }
        }
        scope.drawImage(image, dstSize = full, filterQuality = if (scale == 1f) FilterQuality.None else FilterQuality.Low)
    }
}

/** [path], in a square of [size] pixels, for drawing in many places and colours. */
class Stamp(private val path: Path, private val size: Float) {
    private var image: ImageBitmap? = null

    /** Smooth when it's drawn smaller too, for the glass. */
    fun draw(scope: DrawScope, color: Color) {
        // A little room around it, so its edges stay smooth however it's turned.
        val made = image ?: ceil(size + 2 * ROOM).toInt().let { px ->
            picture(Density(1f), IntSize(px, px)) { translate(ROOM, ROOM) { drawPath(path, Color.White) } }
        }.also { image = it }
        with(scope) {
            translate(-ROOM, -ROOM) {
                drawImage(made, IntOffset.Zero, IntSize(made.width, made.height), colorFilter = ColorFilter.tint(color.copy(alpha = 1f)), alpha = color.alpha, filterQuality = FilterQuality.Medium)
            }
        }
    }

    private companion object {
        const val ROOM = 8f
    }
}
