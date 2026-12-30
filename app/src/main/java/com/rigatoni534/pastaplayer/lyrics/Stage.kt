package com.rigatoni534.pastaplayer.lyrics

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.playback.PulseMap
import com.rigatoni534.pastaplayer.ui.finished
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The full screen lyrics' stage: sets each line up like a poster when its turn comes near, and draws
 * whatever's on at any moment of the song: the words, their light, scenery that changes with each part
 * of the song, sparks that the beat pushes around, and notes while nobody sings.
 *
 * It's one drawing with no blurring in it: what's out of focus or glows is a small soft picture made
 * once for each word, so it costs next to nothing to move.
 */
internal class Stage(
    private val synced: CarbonaraLyrics,
    title: String,
    artist: String,
    private val measurer: TextMeasurer,
    private val font: TextStyle,
    private val screen: Density,
    private val note: Painter,
    private val width: Float,
    private val height: Float,
    side: Float,
    private val prefs: LyricsPrefs,
) {
    private val lines = synced.full.lines
    private val turns = Turns(synced)
    /** Every song gets an order of styles and scenery of its own. */
    private val seed = title.hashCode()
    private val chorus = BooleanArray(lines.size) { synced.chorus[it] }
    private val sections = sectionsOf(BooleanArray(lines.size) { lines[it].isBreak }, chorus)
    private val scenery = sceneryOf(sections, chorus, seed)
    /** The first line of each section. */
    private val opens = IntArray(scenery.size).also { for (i in lines.indices.reversed()) it[sections[i]] = i }
    private val backdrop = Backdrops(width, height)
    private val scenes = HashMap<Int, Scene>()
    private var pulse: PulseMap? = null

    // The words' room: a bit less at the top and bottom, where they'd feel cramped.
    private val left = max(side, width * 0.055f)
    private val roomW = width - left * 2
    private val top = height * 0.11f
    private val roomH = height - top * 2

    /** Before the first line, if the song takes its time: what it's called and who it's by. */
    private val card: Scene? = synced.timing.lines.firstOrNull()?.takeIf { it.isBreak && lines.size > 1 }?.let {
        val until = synced.timing.startOf(1) - 1_300
        if (until < 3_200) null
        else {
            fun words(text: String, from: Long) = CarbonaraSync.words(text).mapIndexed { i, w -> WordTiming(w.from, w.to, from + i * 130L, from + 200 + i * 130L) }
            Scene(Feel(Move.Flow, 0.3f, echo = false), Style.Poster, 0.5f, 0f, false, title, words(title, 500), artist, words(artist, 1_100), artistFirst = false, until = min(until, 9_000))
        }
    }

    fun turnAt(ms: Long): Int = turns.at(ms + synced.wordLead)

    /** What's on, in words, for a screen reader. */
    fun textAt(ms: Long): String = lines.getOrNull(turnAt(ms))?.let { if (it.isBreak) "Instrumental" else it.text }.orEmpty()

    /** The song's pulse has been worked out: lines that aren't on yet take it into account. */
    fun felt(p: PulseMap?) {
        if (p === pulse) return
        pulse = p
        scenes.keys.removeAll { it > shown }
    }

    private var shown = -1

    fun prepare(index: Int) {
        val l = lines.getOrNull(index) ?: return
        if (!l.isBreak) scene(index).warm()
    }

    private fun scene(i: Int): Scene = scenes.getOrPut(i) {
        // They take up some memory, and only a line or two is ever on.
        if (scenes.size > 8) scenes.keys.removeAll { it < i - 3 || it > i + 3 }
        val line = lines[i]
        val v = synced.timing.vocals[i]
        val alone = v.lead.isEmpty()
        val text = if (alone) v.backing else v.lead
        val words = if (alone) synced.timing.backing(i) else synced.timing.words(i)
        val from = words.firstOrNull()?.startMs ?: line.startMs
        val to = max(words.lastOrNull()?.endMs ?: from, from + 1)
        val repeats = i > 0 && plain(lines[i - 1].text).let { it.isNotEmpty() && it == plain(line.text) }
        val feel = feelOf(
            text, words.size, (to - from) / 1000f, pulse?.energy(from, to) ?: 0.5f, pulse?.drive(from - 1_500, to + 500) ?: 0.5f, synced.chorus[i], repeats,
        )
        // Two singers have a side each. Otherwise loud lines lean one way and then the other.
        val align = when {
            synced.duet -> if (line.second) 1f else 0f
            feel.move == Move.Slam && words.size > 3 -> if (i % 2 == 0) 0f else 1f
            else -> 0.5f
        }
        Scene(
            feel, styleOf(feel.move, i, words.size, (to - from) / 1000f, seed), align, if (i % 2 == 0) 1f else -1f, line.second && synced.duet, text, words,
            if (alone) "" else v.backing, if (alone) emptyList() else synced.timing.backing(i), artistFirst = v.after.firstOrNull() == 0,
        )
    }

    private fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    // ---- What's drawn ----

    private val pose = Pose()
    private val line = Pose()
    private val letter = Pose()

    /** How far the sparks have flown: faster when there's more going on, so it's added up as the song goes. */
    private var flown = 0f
    private var lastMs = -1L

    fun draw(scope: DrawScope, ms: Long, accent: Color, second: Color) = with(scope) {
        val now = ms + synced.wordLead
        val kick = pulse?.kick(ms) ?: 0f
        val energy = pulse?.energy(ms) ?: 0.45f
        val step = (ms - lastMs).takeIf { lastMs >= 0 && it in 0..200 } ?: 0L
        lastMs = ms
        flown += step / 1000f * (0.35f + 1.1f * energy + 2.4f * kick * energy)
        val i = turns.at(now)
        shown = i
        val on = lines.getOrNull(i)
        val section = if (i >= 0) sections[i] else 0
        // Each part of the song leans on the other of the two colours.
        val tone = if (section % 2 == 0) accent else second
        light(tone, section, kick, energy)
        val scene = if (on != null && !on.isBreak) scene(i) else null
        val from = if (i >= 0) turns.from(i) else 0L
        if (scenery.isNotEmpty()) {
            // The last part's scenery fades as this one's comes up.
            val since = if (i >= 0) now - turns.from(opens[section]) else Long.MAX_VALUE
            val here = Pose.ease(since / 800f)
            val strong = if (i >= 0 && chorus[i]) 1f else 0.7f
            if (section > 0 && here < 1f) backdrop.draw(this, scenery[section - 1], (1f - here) * strong, if (section % 2 == 0) second else accent, flown, ms, kick, energy)
            backdrop.draw(this, scenery[section], here * strong, tone, flown, ms, kick, energy)
        }
        if (scene != null && scene.feel.echo) scene.echo(this, now, from, accent, kick)
        sparks(accent, second, kick, energy)
        // A chorus starts with a bang.
        if (i >= 0 && chorus[i] && (i == 0 || !chorus[i - 1])) backdrop.burst(this, now - turns.from(i), accent, second, i)
        // The one before, on its way out.
        if (i > 0) lines[i - 1].let { if (!it.isBreak) scene(i - 1).draw(this, now, turns.from(i - 1), from, accent, second, kick) }
        when {
            scene != null -> scene.draw(this, now, from, null, accent, second, kick)
            on == null -> Unit
            i == 0 && card != null && now < card.until + 700 -> card.draw(this, now, 0L, card.until.takeIf { now >= it }, accent, second, kick)
            else -> notes(ms, if (i == 0 && card != null) card.until + 500 else from, synced.full.endOf(i, Long.MAX_VALUE / 2).let { e -> lines.getOrNull(i + 1)?.let { turns.from(i + 1) } ?: e }, accent, kick)
        }
    }

    /** A light in the song's colour, that the beat turns up: from below, a side or above, as the song goes on. */
    private fun DrawScope.light(accent: Color, section: Int, kick: Float, energy: Float) {
        val a = 0.10f + 0.16f * energy + 0.30f * kick * (0.35f + 0.65f * energy)
        val at = when (Math.floorMod(section + seed, 4)) {
            0 -> Offset(width / 2, height * 1.08f)
            1 -> Offset(width * 0.08f, height * 1.02f)
            2 -> Offset(width / 2, -height * 0.08f)
            else -> Offset(width * 0.92f, height * 1.02f)
        }
        val r = width * (0.56f + 0.05f * kick)
        scale(1f, 0.85f, at) {
            drawCircle(Brush.radialGradient(0f to accent.copy(alpha = a), 0.5f to accent.copy(alpha = a * 0.32f), 1f to accent.copy(alpha = 0f), center = at, radius = r), r, at)
        }
    }

    /** Sparks drifting up. The beat pushes them, and hard ones stretch as they go. */
    private fun DrawScope.sparks(accent: Color, second: Color, kick: Float, energy: Float) {
        val n = 22 + (30 * energy).toInt()
        val u = min(width, height)
        for (i in 0 until n) {
            val near = 0.35f + 0.65f * chance(i * 7 + 1)
            val rise = flown * 0.055f * near + chance(i * 7 + 2)
            val y = 1.05f - (rise % 1f) * 1.1f
            val x = chance(i * 7 + 3 + rise.toInt() * 131) + sin(flown * 0.4f * near + i) * 0.012f
            // In at the bottom, out at the top.
            val a = Pose.ease((1.05f - y) * 5f) * Pose.ease(y * 4f) * (0.16f + 0.34f * near) * (0.55f + 0.45f * energy + 0.5f * kick)
            val r = u * (0.0016f + 0.0042f * near)
            val at = Offset(x * width, y * height)
            val long = r * 14f * kick * energy
            drawLine((if (i % 3 == 0) second else accent).copy(alpha = a.coerceIn(0f, 1f)), at, at + Offset(0f, long + 0.01f), r * 2, StrokeCap.Round)
        }
    }

    private var noteLight: Soft? = null

    /** Three notes while nobody's singing: a wave goes along them, they jump to the beat, and they bow out as the words come back. */
    private fun DrawScope.notes(ms: Long, from: Long, until: Long, accent: Color, kick: Float) {
        val s = height * 0.2f
        val here = Pose.ease((ms - from) / 600f) * Pose.ease((until - ms) / 500f)
        if (here <= 0f) return
        val glow = noteLight ?: soften(Size(s, s), s * 0.12f) { with(note) { draw(Size(s, s), colorFilter = ColorFilter.tint(Color.White)) } }.also { noteLight = it }
        val crest = 1f - kotlin.math.cos(flown * 0.9f)
        for (n in 0..2) {
            val near = exp(-(crest - n) * (crest - n) * 1.4f)
            val k = (0.6f + 0.3f * near + 0.16f * kick * (0.4f + near)) * (0.7f + 0.3f * here)
            val x = width / 2 + (n - 1) * s * 1.25f
            val y = height / 2 - s * (0.10f * near + 0.16f * kick * near)
            withTransform({
                translate(x - s / 2, y - s / 2)
                scale(k, k, Offset(s / 2, s / 2))
            }) {
                if (prefs.glow) glow.draw(this, accent, here * near * (0.45f + 0.5f * kick))
                with(note) { draw(Size(s, s), alpha = here * (0.35f + 0.65f * near), colorFilter = ColorFilter.tint(lerp(Color.White, accent, 0.3f))) }
            }
        }
    }

    // ---- One line ----

    /** A word, set in its place. */
    private inner class Sign(val time: WordTiming, val text: TextLayoutResult, val x: Float, val y: Float, val lean: Float, val rtl: Boolean, val key: Boolean) {
        val w = text.size.width.toFloat()
        val h = text.size.height.toFloat()

        /** Out of focus, and its glow. */
        val blurred: Soft by lazy { soften(Size(w, h), h * 0.055f) { drawText(text, Color.White) } }
        val glow: Soft by lazy { soften(Size(w, h), h * 0.17f) { drawText(text, Color.White) } }

        /** Its letters, for a word that's held, if they can be taken apart (some scripts join up). */
        val letters: List<Pair<TextLayoutResult, Float>>? by lazy {
            val s = text.layoutInput.text.text
            if (!time.held || rtl || s.length < 2 || s.any { it.code >= 0x250 }) null
            else s.indices.map { measurer.measure(s[it].toString(), text.layoutInput.style, overflow = TextOverflow.Visible, softWrap = false, maxLines = 1, density = screen) to text.getHorizontalPosition(it, true) }
        }

        fun warm() {
            if (prefs.blur) blurred
            if (prefs.glow) glow
            letters
        }
    }

    private inner class Scene(
        val feel: Feel, private val dress: Style, private val align: Float, private val side: Float, private val other: Boolean,
        private val text: String, words: List<WordTiming>, backText: String, back: List<WordTiming>, artistFirst: Boolean, val until: Long = 0,
    ) {
        private val style = font.copy(
            // Heavier the harder it hits.
            fontWeight = when (feel.move) { Move.Drift -> FontWeight.SemiBold; Move.Flow -> FontWeight.Bold; Move.Slam -> FontWeight.Black },
            fontSynthesis = FontSynthesis.None, letterSpacing = TextUnit.Unspecified, lineHeight = TextUnit.Unspecified,
        )
        private val signs: List<Sign>
        private val behind: List<Sign>
        /** Some loud lines sit at a slant. */
        private val slant = if (feel.move != Move.Drift && dress == Style.Poster && chance(text.hashCode()) > 0.4f) side * 4.5f else 0f

        init {
            // The backing vocals get a strip of their own, under the words (or over them, if that's how they're written).
            val strip = if (back.isEmpty()) 0f else roomH * 0.2f
            val room = roomH - strip * 1.15f
            signs = set(text, words, left, top + if (artistFirst) strip * 1.15f else 0f, room, 1f, dress)
            behind = if (back.isEmpty()) emptyList() else {
                // Close to the words, wherever those ended up.
                val y = if (artistFirst) (signs.minOfOrNull { it.y } ?: top) - strip * 1.05f else (signs.maxOfOrNull { it.y + it.h } ?: top) + strip * 0.05f
                set(backText, back, left, y.coerceIn(top * 0.5f, top + roomH - strip * 0.9f), strip, 0.5f, Style.Poster)
            }
        }

        private fun set(text: String, words: List<WordTiming>, x: Float, y: Float, room: Float, big: Float, dress: Style): List<Sign> {
            val ok = words.filter { it.from < it.to && it.to <= text.length }
            if (ok.isEmpty()) return emptyList()
            val base = 100f
            fun measure(w: WordTiming, px: Float) = with(screen) { measurer.measure(text.substring(w.from, w.to), style.copy(fontSize = px.toSp()), overflow = TextOverflow.Visible, softWrap = false, maxLines = 1, density = screen) }
            val first = ok.map { measure(it, base) }
            val space = base * 0.25f
            val gaps = FloatArray(ok.size) { i -> if (i < ok.lastIndex && ok[i + 1].from > ok[i].to) space else 0f }
            val size = prefs.size.coerceIn(0.7f, 1.5f)
            // Quiet lines keep to one size; loud ones get rows of all sizes.
            val variety = when (feel.move) { Move.Drift -> 0.12f; Move.Flow -> 0.5f; Move.Slam -> 1f } * big
            val largest = height * (if (feel.move == Move.Drift) 0.27f else 0.27f + 0.25f * feel.heat) * big * size / base
            val rows = poster(FloatArray(ok.size) { first[it].size.width.toFloat() }, gaps, first[0].size.height.toFloat(), roomW, room, largest, variety, align)
            val rtl = text.firstOrNull { it.isLetter() }?.let { Character.getDirectionality(it) in Character.DIRECTIONALITY_RIGHT_TO_LEFT..Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC } == true
            // The word that's held the longest stands out in the song's colour.
            val key = ok.maxByOrNull { it.endMs - it.startMs }?.takeIf { it.held && ok.size > 1 }
            // One at a time: each in the middle, as big as fits.
            if (dress == Style.Punch) return ok.indices.map { i ->
                val fit = minOf(roomW * 0.86f / first[i].size.width.coerceAtLeast(1), room * 0.8f / first[i].size.height, largest * 2.2f)
                val l = measure(ok[i], base * fit)
                Sign(ok[i], l, x + (roomW - l.size.width) / 2, y + (room - l.size.height) / 2, chance(ok[i].startMs.toInt() + i) * 2 - 1, rtl, ok[i] === key)
            }
            val stairs = dress == Style.Stairs
            return rows.flatMapIndexed { row, r ->
                // Stepping across the screen, a row at a time.
                val step = if (stairs && rows.size > 1) (roomW - r.width) * (if (side > 0) row else rows.lastIndex - row) / rows.lastIndex else r.x
                var at = step
                (r.from..r.to).map { i ->
                    val l = measure(ok[i], base * r.scale)
                    val w = first[i].size.width * r.scale
                    val px = if (rtl) step + r.width - (at - step) - w else at
                    at += w + gaps[i] * r.scale
                    // With one row, the words step down instead.
                    val down = if (stairs && rows.size == 1) (i - (ok.size - 1) / 2f) * l.size.height * 0.24f * side else 0f
                    Sign(ok[i], l, x + px, y + r.y + down, chance(ok[i].startMs.toInt() + i) * 2 - 1, rtl, ok[i] === key)
                }
            }
        }

        fun warm() {
            (signs + behind).forEach { it.warm() }
            if (feel.echo) outline
        }

        fun draw(scope: DrawScope, now: Long, from: Long, left: Long?, accent: Color, second: Color, kick: Float) = with(scope) {
            val gone = if (left == null) 0L else now - left
            if (gone >= Pose.leaveMs(feel.move)) return@with
            if (left == null) line.arrive(feel.move, now - from, side) else line.leave(feel.move, gone, side)
            // A slow push in for as long as it's on, and a nudge from every beat.
            val long = (now - from).coerceAtLeast(0) / 1000f
            val push = 0.045f * (1f - exp(-long / 5f))
            val nudge = kick * (0.006f + 0.022f * feel.heat)
            val sway = if (feel.move == Move.Drift) sin(long * 0.7f) * 0.006f else 0f
            val shake = if (feel.move == Move.Slam) sin(now * 0.09f) * kick * feel.heat * 0.0035f else 0f
            withTransform({
                translate((line.x + shake) * width, (line.y + sway) * height)
                rotate(line.turn + slant, center)
                // Smaller when it's slanted, to stay on the screen.
                val s = line.scale * (1f + push + nudge) * if (slant != 0f) 0.93f else 1f
                scale(s, s, center)
            }) {
                val lit = if (other) lerp(Color.White, second, 0.45f) else Color.White
                signs.forEachIndexed { i, s -> sign(s, i, now, from, lit, accent, line.alpha, line.soft, dress, signs.getOrNull(i + 1)?.time?.startMs ?: Long.MAX_VALUE / 2) }
                behind.forEachIndexed { i, s -> sign(s, i, now, from, lerp(Color.White, accent, 0.55f), accent, line.alpha * 0.85f, line.soft, Style.Poster, 0) }
            }
        }

        private fun DrawScope.sign(s: Sign, order: Int, now: Long, from: Long, lit: Color, accent: Color, alpha: Float, soft: Float, dress: Style, next: Long) {
            val loud = synced.power(now).coerceIn(0f, 1f)
            val p = s.time.progress(now)
            pose.word(feel.move, now, s.time.startMs, s.time.endMs, p, now - from, order, s.lean, loud, room = (width / s.w - 1f).coerceIn(0.06f, 0.5f))
            pose.dress(dress, now, s.time.startMs, order, s.lean, loud, next)
            val a = (pose.alpha * alpha).coerceIn(0f, 1f)
            if (a <= 0.004f) return
            val out = if (prefs.blur) max(pose.soft, soft).coerceIn(0f, 1f) else 0f
            // Darker rather than see-through, so what's behind doesn't show through words that have been sung.
            val color = lerp(if (s.key) lerp(lit, accent, 0.6f * Pose.ease((now - s.time.startMs) / 300f)) else lit, lerp(accent, Color.Black, 0.3f), 0.42f * pose.dim)
            withTransform({
                translate(s.x + pose.x * s.h, s.y + pose.y * s.h)
                rotate(pose.turn, Offset(s.w / 2, s.h / 2))
                scale(pose.scale, pose.scale * pose.tall, Offset(s.w / 2, s.h * 0.62f))
            }) {
                // The held word has a shape turning behind it.
                if (s.key && now > s.time.startMs) backdrop.halo(this, accent, alpha * Pose.ease((now - s.time.startMs) / 250f) * (1f - Pose.ease((now - s.time.endMs) / 700f)), now, s.w, s.h)
                if (prefs.glow && pose.glow > 0.01f) s.glow.draw(this, accent, pose.glow * alpha)
                if (out > 0.01f) s.blurred.draw(this, color, a * out)
                if (out > 0.99f) return@withTransform
                val sharp = color.copy(alpha = a * (1f - out))
                val waiting = color.copy(alpha = sharp.alpha * 0.36f)
                val after = (now - s.time.endMs) / 450f
                val letters = s.letters
                if (letters != null && p > 0f && after < 1f) {
                    letters.forEachIndexed { i, (l, x) ->
                        letter.letter(i, letters.size, p, (now - s.time.startMs) / 1000f, after, loud)
                        val f = if (feel.move == Move.Slam) 1f else Pose.ease(p * (letters.size + 1) - i)
                        withTransform({
                            translate(x + letter.x * s.h, letter.y * s.h)
                            scale(letter.scale, letter.scale, Offset(l.size.width / 2f, s.h * 0.75f))
                        }) { drawText(l, lerp(waiting, sharp, f)) }
                    }
                } else if (pose.fill <= 0f || pose.fill >= 1f) drawText(s.text, sharp)
                else {
                    val edge = min(s.h * 0.45f, s.w)
                    val f = if (s.rtl) 1f - pose.fill else pose.fill
                    val x = -edge / 2 + (s.w + edge) * f
                    drawText(s.text, Brush.horizontalGradient(if (s.rtl) listOf(waiting, sharp) else listOf(sharp, waiting), startX = x - edge / 2, endX = x + edge / 2))
                }
            }
        }

        /** The line in outline, once across, to run past behind the words over and over. */
        private val outline: ImageBitmap by lazy {
            val px = height * 0.3f
            // Half as sharp as the screen will do: it's faint, and never stands still.
            fun set(size: Float) = with(screen) { measurer.measure(text.trim(), style.copy(fontSize = size.toSp()), overflow = TextOverflow.Visible, softWrap = false, maxLines = 1, density = screen) }
            var l = set(px / 2)
            if (l.size.width > 1_800) l = set(px / 2 * 1_800 / l.size.width)
            val gap = l.size.height * 0.35f
            paint(screen, ceil(l.size.width + gap).toInt(), l.size.height) {
                translate(gap / 2) { drawText(l, Color.White, drawStyle = Stroke(l.size.height * 0.012f)) }
            }
        }

        fun echo(scope: DrawScope, now: Long, from: Long, accent: Color, kick: Float) = with(scope) {
            val rows = 4
            val h = height / (rows - 0.6f)
            val w = h * outline.width / outline.height
            val here = Pose.ease((now - from) / 500f)
            val filter = ColorFilter.tint(accent)
            for (r in 0 until rows) {
                val way = if (r % 2 == 0) 1f else -1f
                // From the song's own time, so it's in the same place whenever this moment's played.
                val on = ((now / 1000f) * width * (0.035f + 0.05f * feel.heat) * way + r * w * 0.37f) % w
                val y = r * h - h * 0.3f
                var x = on - w - (1 - here) * way * width * 0.2f
                while (x < width) {
                    if (x + w > 0) drawImage(
                        outline, dstOffset = IntOffset(x.toInt(), y.toInt()), dstSize = IntSize(w.toInt(), h.toInt()),
                        // Faint where the words are.
                        alpha = here * (0.10f + 0.20f * kick) * if (r == 0 || r == rows - 1) 1f else 0.5f, colorFilter = filter, filterQuality = FilterQuality.Low,
                    )
                    x += w
                }
            }
        }
    }

    /** A small soft picture of something, drawn as big as the thing was. */
    private class Soft(private val image: ImageBitmap, private val pad: Float, private val step: Float) {
        fun draw(scope: DrawScope, color: Color, alpha: Float) = with(scope) {
            scale(step, step, Offset.Zero) {
                translate(-pad / step, -pad / step) {
                    drawImage(image, alpha = alpha.coerceIn(0f, 1f), colorFilter = ColorFilter.tint(color), filterQuality = FilterQuality.Low)
                }
            }
        }

        private fun DrawScope.drawImage(image: ImageBitmap, alpha: Float, colorFilter: ColorFilter, filterQuality: FilterQuality) =
            drawImage(image, dstSize = IntSize(image.width, image.height), alpha = alpha, colorFilter = colorFilter, filterQuality = filterQuality)
    }

    /** [draw], [size] big, blurred by [radius]: made small, and smeared across and then down. */
    private fun soften(size: Size, radius: Float, draw: DrawScope.() -> Unit): Soft {
        val step = (radius / 2f).coerceAtLeast(1f)
        val pad = radius * 3.8f
        val w = ceil((size.width + pad * 2) / step).toInt().coerceIn(1, 1_000)
        val h = ceil((size.height + pad * 2) / step).toInt().coerceIn(1, 1_000)
        val sharp = paint(screen, w, h) {
            scale(1 / step, 1 / step, Offset.Zero) { translate(pad, pad) { draw() } }
        }
        fun smear(image: ImageBitmap, x: Int, y: Int) = paint(screen, w, h) {
            for (i in -7..7) drawImage(image, Offset((i * x).toFloat(), (i * y).toFloat()), alpha = Smear[i + 7], blendMode = BlendMode.Plus)
        }
        return Soft(smear(smear(sharp, 1, 0), 0, 1).finished(), pad, step)
    }

    private companion object {
        /** A bell curve, two pictures' pixels wide, that adds up to 1. */
        val Smear = FloatArray(15) { i -> exp(-(i - 7f) * (i - 7f) / 8f) / (2f * kotlin.math.sqrt(2 * PI.toFloat())) }

        fun paint(density: Density, w: Int, h: Int, block: DrawScope.() -> Unit): ImageBitmap = ImageBitmap(w, h).also {
            CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(it), Size(w.toFloat(), h.toFloat()), block)
        }
    }
}
