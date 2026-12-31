package com.rigatoni534.pastaplayer.lyrics

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.rigatoni534.pastaplayer.ui.theme.FlexTypography
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pictures of the full screen lyrics' stage at moments of an invented song, in build/stage, to look
 * at. It also times the drawing. It only makes them when asked: -Dstage=true or STAGE=1.
 */
class StagePicturesTest {
    private val title = "Paper Lanterns"
    private val artist = "Mira Vale"

    /** One line each: what it shows, and the words. A new one every [LineMs]. */
    private val song = listOf(
        "plain" to "we were waiting by the station door",
        "name" to "hang your paper lanterns",
        "artist" to "signed with love by Mira Vale",
        "fire" to "set the whole field on fire",
        "rain" to "standing in the rain for you",
        "snow" to "footprints in the snow again",
        "stars" to "counting every one of the stars",
        "sea" to "carry me across the ocean",
        "wind" to "my letters scattered on the wind",
        "sun" to "until we find the morning sun",
        "moon" to "a silver moon above the hill",
        "night" to "the city humming through the night",
        "storm" to "and then the thunder came",
        "flowers" to "there were flowers in your hair",
        "light" to "open the door and let the light in",
        "dark" to "we were talking in the dark",
        "colour" to "paint the whole town yellow",
        "blue" to "my heavy blue guitar",
        "move1" to "jump and spin with me",
        "move2" to "watch it fall then fly",
        "move3" to "run and slide away",
        "break" to "you never meant to break it",
        "heart" to "but you have got my heart",
        "quiet" to "so whisper it to me",
        "loud" to "or scream it loud",
        "count" to "three two one",
        "number" to "a hundred reasons why",
        "time" to "give me a little time",
        "gold" to "pockets full of gold and money",
        "sleep" to "go to sleep and dream",
        "name2" to "paper lanterns in a row",
        "outro" to "drifting over the harbor",
        "name3" to "Paper Lanterns",
    )

    private fun at(i: Int) = 6_000L + i * LineMs

    private fun lrc(): String = buildString {
        fun time(ms: Long) = "%02d:%02d.%02d".format(ms / 60_000, ms / 1000 % 60, ms % 1000 / 10)
        song.forEachIndexed { i, (_, text) ->
            var t = at(i)
            append("[").append(time(t)).append("]")
            val words = text.split(' ')
            val each = (LineMs - 1_600) / words.size.coerceAtLeast(5)
            for (w in words) {
                append("<").append(time(t)).append(">").append(w).append(' ')
                t += each
            }
            append("<").append(time(t)).append(">\n")
        }
    }

    private fun draw(w: Int, h: Int, density: Density, block: DrawScope.() -> Unit, into: ImageBitmap = ImageBitmap(w, h)): ImageBitmap = into.also {
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(it), Size(w.toFloat(), h.toFloat()), block)
    }

    /** A measurer is only to be had from inside a composition. */
    private fun measurer(density: Density): TextMeasurer {
        var found: TextMeasurer? = null
        val scene = ImageComposeScene(10, 10, density) { found = rememberTextMeasurer(cacheSize = 0) }
        scene.render()
        scene.close()
        return found!!
    }

    /** A cover drawn in code: a dusk sky, a sun, hills and lanterns. */
    private fun cover(density: Density): ImageBitmap = draw(1000, 1000, density, {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF1B1F5E), Color(0xFF8B3A8F), Color(0xFFFF7A59), Color(0xFFFFC66E))))
        drawCircle(Color(0xFFFFE9B0), 150f, Offset(500f, 640f))
        for (i in 0..2) drawOval(Color(0xFF241B45).copy(alpha = 0.55f + 0.2f * i), Offset(-300f + i * 260f, 700f + i * 70f), Size(1100f, 500f))
        for (i in 0 until 16) {
            val x = 60f + chance(i * 3 + 1) * 880f
            val y = 60f + chance(i * 3 + 2) * 560f
            val r = 22f + 46f * chance(i * 3 + 3)
            drawCircle(Color(0xFFFFB347).copy(alpha = 0.35f), r * 1.8f, Offset(x, y))
            drawOval(if (i % 3 == 0) Color(0xFFFF4D5E) else if (i % 3 == 1) Color(0xFFFFD24A) else Color(0xFF4FE0C8), Offset(x - r * 0.8f, y - r), Size(r * 1.6f, r * 2f))
        }
    })

    @Test
    fun pictures() {
        if (System.getProperty("stage") == null && System.getenv("STAGE") == null) return
        val out = File("build/stage").apply { mkdirs() }
        val only = (System.getenv("STAGE_ONLY") ?: "").split(',').filter { it.isNotBlank() }
        val lyrics = LrcParser.parse(lrc(), LyricsSource.Sidecar)!!
        val synced = CarbonaraLyrics(lyrics, at(song.size) + 6_000)
        val indexOf = { key: String -> synced.full.lines.indexOfFirst { it.text == song.first { s -> s.first == key }.second } }
        val accent = Color(0xFFFFB68A)
        val second = Color(0xFF9CC8FF)
        for ((device, w, h, scale) in listOf(Screen("phone", 2400, 1080, 2.75f), Screen("tv", 1920, 1080, 2f))) {
            if (System.getenv("STAGE_SCREEN")?.let { it != device } == true) continue
            val density = Density(scale)
            val measurer = measurer(density)
            val stage = Stage(
                synced, title, artist, measurer, FlexTypography.displayLarge, density, ColorPainter(Color.White), w.toFloat(), h.toFloat(), 24 * scale,
                LyricsPrefs(), tv = device == "tv", script = signatureFont,
            )
            stage.art = Art(cover(density))
            val canvas = ImageBitmap(w, h)
            fun frame(ms: Long) = draw(w, h, density, {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF151022), Color(0xFF0A0A10))))
                stage.draw(this, ms, accent, second)
            }, canvas)
            val times = StringBuilder()
            for ((key, _) in song) {
                if (only.isNotEmpty() && key !in only) continue
                val i = indexOf(key)
                if (i < 0) continue
                stage.prepare(i)
                val start = synced.timing.startOf(i)
                val moments = if (key == "name3") listOf(250L, 1_000L, 1_900L, 2_500L, 3_800L) else listOf(150L, 450L, 900L, 1_600L, 2_600L)
                var total = 0L
                var drawn = 0
                for (m in moments) {
                    // Run up to it, so whatever adds up over time has.
                    var t = start + m - 200
                    while (t < start + m) {
                        frame(t)
                        t += 33
                    }
                    frame(start + m)
                    val began = System.nanoTime()
                    frame(start + m)
                    // Skia draws at once onto a bitmap, so this is the drawing itself, on the processor.
                    total += System.nanoTime() - began
                    drawn++
                    File(out, "$device-$key-$m.png").writeBytes(Image.makeFromBitmap(canvas.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes)
                }
                times.append("%s %s: %.1f ms\n".format(device, key, total / 1e6 / drawn))
            }
            print(times)
            File(out, "times-$device.txt").writeText(times.toString())
        }
    }

    private data class Screen(val name: String, val w: Int, val h: Int, val scale: Float)

    private companion object {
        const val LineMs = 3_600L
    }
}
