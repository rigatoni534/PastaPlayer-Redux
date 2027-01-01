package com.rigatoni534.pastaplayer.lyrics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.music.ArtistNames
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
 * of the song, sparks that the beat pushes around, and notes while nobody sings. Words that mean
 * something ([Meaning]) get a show of their own.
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
    artists: List<String> = ArtistNames.parse(artist),
    private val tv: Boolean = Device.isTv,
    /** The handwriting the artists' names are signed in. */
    private val script: FontFamily = FontFamily.Cursive,
) {
    /** The song's cover, for its name to show it through, once it's been loaded. */
    var art: Art? by mutableStateOf(null)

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

    /** A line's words as they're sung: the singer's, or the backing's if that's all there is. */
    private class Sung(val text: String, val words: List<WordTiming>, val alone: Boolean)

    private val sung = Array(lines.size) { i ->
        val v = synced.timing.vocals[i]
        val alone = v.lead.isEmpty()
        val text = if (alone) v.backing else v.lead
        val words = if (lines[i].isBreak) emptyList() else if (alone) synced.timing.backing(i) else synced.timing.words(i)
        Sung(text, words.filter { it.from < it.to && it.to <= text.length }, alone)
    }
    private val meaning = Meaning(title, artists)
    private val cues = meaning.read(sung.map { s -> Said(s.words.map { s.text.substring(it.from, it.to) }, s.words.map { it.startMs }) })

    /** What a line's words ask of the whole stage. */
    private val names = Array(lines.size) { i -> cues[i].firstOrNull { it.means == Means.Name } }
    private val bigs = Array(lines.size) { i -> cues[i].firstOrNull { it.means.big } }
    /** Lines that are mostly counting: the numbers get the screen. */
    private val counts = BooleanArray(lines.size) { i -> cues[i].count { it.means == Means.Number }.let { it >= 2 && it * 2 >= sung[i].words.size } }

    private val weather = Weather(width, height, screen, tv)
    private val charms = Charms()
    private val nameShows = HashMap<Int, NameShow>()

    private fun wordAt(line: Int, word: Int): Long = sung[line].words[word].startMs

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
            Scene(Feel(Move.Flow, 0.3f, echo = false), Style.Poster, 0.5f, 0f, false, title, words(title, 500), artist, words(artist, 1_100), artistFirst = false, shot = Shot(Camera.PushIn, false, false, false), until = min(until, 9_000))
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
        names[index]?.let { nameShow(index, it) }
    }

    private fun nameShow(line: Int, cue: Cue): NameShow = nameShows.getOrPut(line) {
        if (nameShows.size > 3) nameShows.clear()
        val start = wordAt(line, cue.from)
        NameShow(meaning.name, measurer, font, screen, width, height, cue.nth, cue.of, LongArray(cue.to - cue.from + 1) { wordAt(line, cue.from + it) - start })
    }

    private fun scene(i: Int): Scene = scenes.getOrPut(i) {
        // They take up some memory, and only a line or two is ever on.
        if (scenes.size > 8) scenes.keys.removeAll { it < i - 3 || it > i + 3 }
        val line = lines[i]
        val v = synced.timing.vocals[i]
        val said = sung[i]
        val text = said.text
        val words = said.words
        val from = words.firstOrNull()?.startMs ?: line.startMs
        val to = max(words.lastOrNull()?.endMs ?: from, from + 1)
        val repeats = i > 0 && plain(lines[i - 1].text).let { it.isNotEmpty() && it == plain(line.text) }
        val energy = pulse?.energy(from, to) ?: 0.5f
        var feel = feelOf(text, words.size, (to - from) / 1000f, energy, pulse?.drive(from - 1_500, to + 500) ?: 0.5f, synced.chorus[i], repeats)
        val shot = shotOf(seed, i, feel.heat, energy, pulse?.energy(max(0, from - 7_000), max(1, from - 300)) ?: energy)
        if (shot.breakdown) feel = Feel(Move.Drift, feel.heat * 0.5f, echo = false)
        if (shot.drop) feel = Feel(Move.Slam, max(feel.heat, 0.8f), feel.echo)
        // Two singers have a side each. Otherwise loud lines lean one way and then the other.
        val align = when {
            synced.duet -> if (line.second) 1f else 0f
            feel.move == Move.Slam && words.size > 3 -> if (i % 2 == 0) 0f else 1f
            else -> 0.5f
        }
        Scene(
            feel, styleOf(feel.move, i, words.size, (to - from) / 1000f, seed), align, if (i % 2 == 0) 1f else -1f, line.second && synced.duet, text, words,
            if (said.alone) "" else v.backing, if (said.alone) emptyList() else synced.timing.backing(i), artistFirst = v.after.firstOrNull() == 0,
            shot = shot, cues = cues[i], counting = counts[i],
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

    // What the words are asking for right now, worked out anew at every frame.
    /** The colour the words are written in, on top of a stage that's [bright] (0..1) turned light. */
    private var bright = 0f
    /** How much scenery from the words is up, which wants a shadow behind them. */
    private var busy = 0f
    private var floodFrom = Offset.Zero

    fun draw(scope: DrawScope, ms: Long, accent: Color, second: Color) = with(scope) {
        val now = ms + synced.wordLead
        val kick = pulse?.kick(ms) ?: 0f
        val energy = pulse?.energy(ms) ?: 0.45f
        val i = turns.at(now)
        shown = i
        val on = lines.getOrNull(i)
        val scene = if (on != null && !on.isBreak) scene(i) else null
        val from = if (i >= 0) turns.from(i) else 0L
        val step = (ms - lastMs).takeIf { lastMs >= 0 && it in 0..200 } ?: 0L
        lastMs = ms
        // "Stop" stops everything for a moment.
        if (!(i >= 0 && justSaid(i, Means.Stop, now, 1_400) >= 0)) flown += step / 1000f * (0.35f + 1.1f * energy + 2.4f * kick * energy)

        // A scream, or a drop, shakes the whole stage.
        var jolt = 0f
        if (i >= 0) {
            val loud = justSaid(i, Means.Loud, now, 900)
            if (loud >= 0) jolt = exp(-loud / 230f) * 0.026f
            if (scene?.shot?.drop == true && now - from in 0..700) jolt = max(jolt, exp(-(now - from) / 200f) * 0.02f)
        }
        if (jolt > 0.0005f) withTransform({ translate(sin(now * 0.11f) * jolt * height, sin(now * 0.087f + 2f) * jolt * height) }) {
            everything(i, now, ms, from, scene, accent, second, kick, energy)
        } else everything(i, now, ms, from, scene, accent, second, kick, energy)
    }

    /** How long ago, in ms, line [line] said a word that [means] this, if that was within [within]. Otherwise -1. */
    private fun justSaid(line: Int, means: Means, now: Long, within: Long): Long {
        for (c in cues[line]) if (c.means == means) {
            val since = now - wordAt(line, c.from)
            if (since in 0..within) return since
        }
        return -1
    }

    private fun DrawScope.everything(i: Int, now: Long, ms: Long, from: Long, scene: Scene?, accent: Color, second: Color, kick: Float, energy: Float) {
        val on = lines.getOrNull(i)
        val section = if (i >= 0) sections[i] else 0
        // Each part of the song leans on the other of the two colours.
        val tone = if (section % 2 == 0) accent else second

        // The song's name, if it's up: the line it's in, how strong, and when it began.
        var named = -1
        var naming = 0f
        for (j in max(0, i - 2)..i) {
            val cue = names[j] ?: continue
            val strength = nameStrength(j, cue, now)
            if (strength > 0f) {
                named = j
                naming = strength
            }
        }
        val gone = if (named >= 0) Pose.ease((now - wordAt(named, names[named]!!.from) + 260) / 260f) * naming else 0f

        // Once the name has the whole screen, there's no point painting what's under it.
        val under = gone < 0.999f
        busy = 0f
        bright = 0f
        if (under) {
            light(tone, section, kick, energy)
            var sky = 0f
            for (j in max(0, i - 3)..i) if (bigs[j] != null) sky = max(sky, bigAlpha(j, now))
            if (scenery.isNotEmpty() && sky < 0.99f) {
                // The last part's scenery fades as this one's comes up.
                val since = if (i >= 0) now - turns.from(opens[section]) else Long.MAX_VALUE
                val here = Pose.ease(since / 800f)
                val strong = (if (i >= 0 && chorus[i]) 1f else 0.7f) * (1f - sky) * if (scene?.shot?.breakdown == true) 0.35f else 1f
                if (section > 0 && here < 1f) backdrop.draw(this, scenery[section - 1], (1f - here) * strong, if (section % 2 == 0) second else accent, flown, ms, kick, energy)
                backdrop.draw(this, scenery[section], here * strong, tone, flown, ms, kick, energy)
            }
            turnScenery(i, now, ms, kick)
            if (scene != null && scene.feel.echo && sky < 0.5f) scene.echo(this, now, from, accent, kick)
            if (sky < 0.99f && scene?.shot?.breakdown != true) sparks(accent, second, kick, energy)
            if (i >= 0 && scene != null) {
                // Quiet words hush the rest.
                val quiet = justSaid(i, Means.Quiet, now, 4_000)
                weather.hush(this, max(if (quiet >= 0) Pose.ease(quiet / 300f) * 0.85f else 0f, if (scene.shot.breakdown) 0.5f * Pose.ease((now - from) / 900f) else 0f))
            }
            // A chorus starts with a bang.
            if (i >= 0 && chorus[i] && (i == 0 || !chorus[i - 1])) backdrop.burst(this, now - turns.from(i), accent, second, i)
            if (scene?.shot?.drop == true) weather.boom(this, tone, now - from)
        }
        if (named >= 0) {
            val cue = names[named]!!
            val start = wordAt(named, cue.from)
            nameShow(named, cue).draw(this, art, now - start, naming, ms, accent, second, kick)
        }
        if (i >= 0) number(i, now, accent, kick)

        // The one before, on its way out.
        val whip = scene?.shot?.whip == true && named != i
        if (i > 0 && !lines[i - 1].isBreak && named != i - 1) scene(i - 1).draw(this, now, turns.from(i - 1), from, accent, second, kick, sweep = if (whip) scene!!.side else 0f)
        when {
            scene != null -> {
                // Everything else clears away for the name, and the words that aren't it wait underneath.
                val away = if (named == i) gone else 0f
                if (away < 0.999f) scene.draw(this, now, from, null, accent, second, kick, alpha = 1f - away, sweep = if (whip) scene.side else 0f)
                if (away > 0.01f && names[i]!!.let { it.to - it.from + 1 < sung[i].words.size }) scene.caption(this, now, away, accent)
                if (whip) streaks(now - from, scene.side, accent)
            }
            on == null -> Unit
            i == 0 && card != null && now < card.until + 700 -> card.draw(this, now, 0L, card.until.takeIf { now >= it }, accent, second, kick)
            else -> notes(ms, if (i == 0 && card != null) card.until + 500 else from, synced.full.endOf(i, Long.MAX_VALUE / 2).let { e -> lines.getOrNull(i + 1)?.let { turns.from(i + 1) } ?: e }, accent, kick)
        }
    }

    /** How much of line [j]'s name is up at [now]. It stays a moment past the word, and the last one much longer. */
    private fun nameStrength(j: Int, cue: Cue, now: Long): Float {
        val start = wordAt(j, cue.from)
        if (now < start - 260) return 0f
        val end = sung[j].words[cue.to].endMs
        val next = if (j + 1 < lines.size) turns.from(j + 1) else Long.MAX_VALUE / 2
        if (!cue.last) {
            val out = max(start + 1_100, min(end + 900, next))
            return 1f - Pose.ease((now - out) / 320f)
        }
        // Time for the letters to open up, and the cover to settle back.
        val out = max(end + 900, wordAt(j, cue.to) + 4_200)
        // If the singing carries on, the cover waits behind it.
        val behind = max(next, wordAt(j, cue.to) + 2_200)
        return (1f - 0.72f * Pose.ease((now - behind) / 500f)) * (1f - Pose.ease((now - out) / 700f))
    }

    /** When line [j]'s scenery comes up, and how much of it there is at [now]. */
    private fun bigAlpha(j: Int, now: Long): Float {
        val cue = bigs[j] ?: return 0f
        val up = wordAt(j, cue.from) - 250
        if (now < up) return 0f
        var out = max(if (j + 1 < lines.size) turns.from(j + 1) else sung[j].words.last().endMs + 1_500, up + 2_400)
        // The next one takes over.
        for (k in j + 1..min(j + 3, lines.lastIndex)) {
            if (bigs[k] == null) continue
            out = min(out, wordAt(k, bigs[k]!!.from) - 250)
            break
        }
        return Pose.ease((now - up) / 420f) * (1f - Pose.ease((now - out) / 550f))
    }

    /** The scenery the words ask for. */
    private fun DrawScope.turnScenery(i: Int, now: Long, ms: Long, kick: Float) {
        for (j in max(0, i - 3)..i) {
            val cue = bigs[j] ?: continue
            var a = bigAlpha(j, now)
            if (a <= 0.01f) continue
            val age = now - wordAt(j, cue.from) + 250
            // The same thing twice running just stays, instead of fading out to come back.
            var before = false
            for (k in max(0, j - 3) until j) if (bigs[k]?.let { it.means == cue.means && it.value == cue.value } == true && bigAlpha(k, now) > 0.01f) before = true
            var again = false
            for (k in j + 1..i) if (bigs[k]?.let { it.means == cue.means && it.value == cue.value } == true && bigAlpha(k, now) > 0.01f) again = true
            if (again) continue
            if (before) a = 1f
            busy = max(busy, a)
            when (cue.means) {
                Means.Light, Means.Dark, Means.Colour -> {
                    val color = when (cue.means) {
                        Means.Light -> Daylight
                        Means.Dark -> Black
                        else -> Color(cue.value.toInt())
                    }
                    val luminance = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
                    // It floods out from where the word is.
                    if (j == i) floodFrom = scene(i).middleOf(cue.from) ?: center
                    val open = if (before) 10_000L else age - 250
                    weather.flood(this, color, dark = luminance < 0.08f, alpha = a, age = max(0, open), from = floodFrom, kick = kick)
                    if (luminance > 0.55f) bright = max(bright, a * Pose.ease(open / 260f))
                }
                else -> weather.draw(this, cue.means, a, ms, age, kick, seed + j)
            }
        }
    }

    /** Lines of speed, for the moment the camera whips from one line to the next. */
    private fun DrawScope.streaks(age: Long, side: Float, accent: Color) {
        if (age !in 0..WhipMs) return
        val t = age / WhipMs.toFloat()
        val much = sin(t * PI.toFloat())
        for (k in 0 until if (tv) 12 else 28) {
            val y = height * chance(k * 7 + 1)
            val long = width * (0.15f + 0.35f * chance(k * 7 + 2))
            val x = width * (chance(k * 7 + 3) * 1.6f - 0.3f) - side * width * (t - 0.5f) * 1.2f
            drawLine(if (k % 3 == 0) accent else Color.White, Offset(x, y), Offset(x + long, y), height * (0.002f + 0.005f * chance(k * 7 + 4)), StrokeCap.Round, alpha = 0.45f * much)
        }
    }

    // ---- Counting ----

    private val digits = arrayOfNulls<TextLayoutResult>(11)
    private val digitSize = height * 0.7f
    private val rim = Stroke(height * 0.012f)

    private fun digit(c: Int): TextLayoutResult = digits[c] ?: with(screen) {
        measurer.measure(if (c == 10) "," else c.toString(), font.copy(fontWeight = FontWeight.Black, fontSize = digitSize.toSp(), lineHeight = TextUnit.Unspecified, letterSpacing = TextUnit.Unspecified), softWrap = false, maxLines = 1, density = screen)
    }.also { digits[c] = it }

    private val shownDigits = IntArray(24)

    /** The number that's just been sung, big enough to count along with. */
    private fun DrawScope.number(i: Int, now: Long, accent: Color, kick: Float) {
        var cue: Cue? = null
        for (c in cues[i]) if (c.means == Means.Number && now >= wordAt(i, c.from)) cue = c
        cue ?: return
        val since = now - wordAt(i, cue.from)
        val until = max(sung[i].words[cue.to].endMs - wordAt(i, cue.from), 0) + 800
        val a = 1f - Pose.ease((since - until) / 300f)
        if (a <= 0.01f) return
        // Big ones run up to where they're going.
        val value = if (cue.value >= 20) (cue.value * (1f - exp(-since / 130f).let { if (since > 700) 0f else it }).toDouble()).toLong() else cue.value
        var n = 0
        var rest = value
        var group = 0
        do {
            if (group == 3) {
                shownDigits[n++] = 10
                group = 0
            }
            shownDigits[n++] = (rest % 10).toInt()
            rest /= 10
            group++
        } while (rest > 0 && n < shownDigits.size - 1)
        var wide = 0f
        for (k in 0 until n) wide += digit(shownDigits[k]).size.width
        val alone = counts[i]
        val t = since / 1000f
        val grown = (if (alone) 1f else 1.25f) * (1f + 0.45f * exp(-11f * t) * kotlin.math.cos(9f * t) + 0.04f * kick) * min(1f, width * 0.8f / wide)
        val mid = Offset(width / 2, height * if (alone) 0.41f else 0.5f)
        val tall = digit(shownDigits[0]).size.height.toFloat()
        // A ring that runs out, like a countdown's.
        if (alone && since < 700) drawCircle(Color.White, height * (0.3f + 0.5f * since / 700f), mid, alpha = 0.6f * (1f - since / 700f), style = Stroke(height * 0.02f * (1f - since / 700f)))
        val face = lerp(accent, Color.White, if (alone) 0.7f else 0.15f)
        withTransform({
            translate(mid.x, mid.y)
            scale(grown, grown, Offset.Zero)
        }) {
            var x = -wide / 2
            for (k in n - 1 downTo 0) {
                val d = digit(shownDigits[k])
                translate(x, -tall / 2) {
                    drawText(d, if (alone) face else lerp(face, Color.Black, 0.25f), alpha = a * if (alone) 1f else 0.62f)
                    drawText(d, Color.White, alpha = a * if (alone) 0.9f else 0.55f, drawStyle = rim)
                }
                x += d.size.width
            }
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
        /** What the word means, if that has a show of its own. */
        var means: Means? = null
        /** Its place among the line's words. */
        var index = 0
        val paint: Brush? by lazy { means?.let { charms.paint(it, text.size.height.toFloat()) } }
        val shards: Charms.Shards by lazy { charms.shards(w, h, time.startMs.toInt()) }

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
            paint
            if (means == Means.Break) shards
        }
    }

    private inner class Scene(
        val feel: Feel, private val dress: Style, private val align: Float, private val way: Float, private val other: Boolean,
        private val text: String, words: List<WordTiming>, backText: String, back: List<WordTiming>, artistFirst: Boolean,
        val shot: Shot, cues: List<Cue> = emptyList(), private val counting: Boolean = false, val until: Long = 0,
    ) {
        val side: Float get() = way
        private val words = words.filter { it.from < it.to && it.to <= text.length }
        private val view = View()
        private val signatures: List<Signature>
        /** How long it's likely to be on, for the camera to take its time over. */
        private val lasts = max(1_500L, (words.lastOrNull()?.endMs ?: 0) - (words.firstOrNull()?.startMs ?: 0) + 900)

        private val style = font.copy(
            // Heavier the harder it hits.
            fontWeight = when (feel.move) { Move.Drift -> FontWeight.SemiBold; Move.Flow -> FontWeight.Bold; Move.Slam -> FontWeight.Black },
            fontSynthesis = FontSynthesis.None, letterSpacing = TextUnit.Unspecified, lineHeight = TextUnit.Unspecified,
        )
        private val signs: List<Sign>
        private val behind: List<Sign>
        /** Some loud lines sit at a slant. */
        private val slant = if (feel.move != Move.Drift && dress == Style.Poster && !counting && chance(text.hashCode()) > 0.4f) way * 4.5f else 0f

        init {
            // The backing vocals get a strip of their own, under the words (or over them, if that's how they're written).
            val strip = if (back.isEmpty()) 0f else roomH * 0.2f
            val room = roomH - strip * 1.15f
            signs = if (counting) set(text, words, left, height * 0.77f, height * 0.17f, 1f, Style.Poster)
            else set(text, words, left, top + if (artistFirst) strip * 1.15f else 0f, room, 1f, dress)
            for (c in cues) {
                if (c.means == Means.Name || c.means == Means.Number) continue
                for (k in c.from..c.to) signs.getOrNull(k)?.means = c.means
            }
            signatures = signs.filter { it.means == Means.Artist && !it.rtl }.groupBy { it.y }.values.map { Signature(it) }
            behind = if (back.isEmpty()) emptyList() else {
                // Close to the words, wherever those ended up.
                val y = if (artistFirst) (signs.minOfOrNull { it.y } ?: top) - strip * 1.05f else (signs.maxOfOrNull { it.y + it.h } ?: top) + strip * 0.05f
                set(backText, back, left, y.coerceIn(top * 0.5f, top + roomH - strip * 0.9f), strip, 0.5f, Style.Poster)
            }
        }

        private fun set(text: String, words: List<WordTiming>, x: Float, y: Float, room: Float, big: Float, dress: Style): List<Sign> =
            place(text, words, x, y, room, big, dress).onEachIndexed { i, s -> s.index = i }

        private fun place(text: String, words: List<WordTiming>, x: Float, y: Float, room: Float, big: Float, dress: Style): List<Sign> {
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
                val step = if (stairs && rows.size > 1) (roomW - r.width) * (if (way > 0) row else rows.lastIndex - row) / rows.lastIndex else r.x
                var at = step
                (r.from..r.to).map { i ->
                    val l = measure(ok[i], base * r.scale)
                    val w = first[i].size.width * r.scale
                    val px = if (rtl) step + r.width - (at - step) - w else at
                    at += w + gaps[i] * r.scale
                    // With one row, the words step down instead.
                    val down = if (stairs && rows.size == 1) (i - (ok.size - 1) / 2f) * l.size.height * 0.24f * way else 0f
                    Sign(ok[i], l, x + px, y + r.y + down, chance(ok[i].startMs.toInt() + i) * 2 - 1, rtl, ok[i] === key)
                }
            }
        }

        fun warm() {
            (signs + behind).forEach { it.warm() }
            if (feel.echo) outline
        }

        /** The middle of the word at [index] on the screen. */
        fun middleOf(index: Int): Offset? = signs.getOrNull(index)?.let { Offset(it.x + it.w / 2, it.y + it.h / 2) }

        /** [sweep] is the way the camera's whipping past, if it is: -1 or 1. */
        fun draw(scope: DrawScope, now: Long, from: Long, left: Long?, accent: Color, second: Color, kick: Float, alpha: Float = 1f, sweep: Float = 0f) = with(scope) {
            val gone = if (left == null) 0L else now - left
            if (gone >= if (sweep != 0f) WhipMs else Pose.leaveMs(feel.move)) return@with
            var swept = 0f
            if (sweep != 0f) {
                // One move takes the old line off and brings the new one on.
                val k = Pose.ease((if (left == null) now - from else gone) / WhipMs.toFloat())
                swept = sweep * if (left == null) 1.05f * (1f - k) else -1.05f * k
                line.arrive(feel.move, Long.MAX_VALUE / 2, way)
            } else if (left == null) line.arrive(feel.move, now - from, way) else line.leave(feel.move, gone, way)
            val long = (now - from).coerceAtLeast(0) / 1000f
            view.at(shot.camera, (now - from) / lasts.toFloat(), feel.heat)
            // A nudge from every beat, and a drop lands with a punch.
            val nudge = kick * (0.006f + 0.022f * feel.heat) + if (shot.drop && now >= from) 0.2f * exp(-long * 9f) else 0f
            val sway = if (feel.move == Move.Drift && !shot.breakdown) sin(long * 0.7f) * 0.006f else 0f
            val shake = if (feel.move == Move.Slam) sin(now * 0.09f) * kick * feel.heat * 0.0035f else 0f
            withTransform({
                translate((line.x + shake + view.x + swept) * width, (line.y + sway + view.y) * height)
                rotate(line.turn + slant + view.turn, center)
                // Smaller when it's slanted, to stay on the screen.
                val s = line.scale * view.scale * (1f + nudge) * if (slant != 0f) 0.93f else 1f
                scale(s, s, center)
            }) {
                val lit = if (other) lerp(Color.White, second, 0.45f) else Color.White
                val a = line.alpha * alpha
                signs.forEachIndexed { i, s ->
                    if (s.means == Means.Artist && !s.rtl) return@forEachIndexed
                    sign(s, i, now, from, lit, accent, a, line.soft, if (counting) Style.Poster else dress, signs)
                }
                signatures.forEach { it.draw(this, now, from, accent, a) }
                behind.forEachIndexed { i, s -> sign(s, i, now, from, lerp(Color.White, accent, 0.55f), accent, a * 0.85f, line.soft, Style.Poster, behind) }
            }
        }

        /** Where word [s] is at [now], into [pose]. */
        private fun poseOf(s: Sign, order: Int, now: Long, from: Long, dress: Style, all: List<Sign>, kick: Float) {
            val loud = synced.power(now).coerceIn(0f, 1f)
            // It grows from its middle, so what counts is the nearer edge of the screen.
            val middle = s.x + s.w / 2
            val room = (min(middle, width - middle) * 2 / s.w - 1f).coerceIn(0.06f, 0.5f)
            pose.word(feel.move, now, s.time.startMs, s.time.endMs, s.time.progress(now), now - from, order, s.lean, loud, room)
            val means = s.means
            // A word with a show of its own doesn't do the line's trick as well, unless it's the only way it gets there.
            val own = if (means != null && means != Means.Artist && dress != Style.Punch) Style.Poster else dress
            pose.dress(own, now, s.time.startMs, order, s.lean, loud, all.getOrNull(order + 1)?.time?.startMs ?: Long.MAX_VALUE / 2)
            if (own == Style.Push) {
                // Each word that lands shoves its neighbours, and they swing back.
                for (other in all) {
                    if (other === s) continue
                    val age = (now - other.time.startMs) / 1000f
                    if (age <= 0f || age > 0.9f) continue
                    val dx = s.x + s.w / 2 - (other.x + other.w / 2)
                    val dy = s.y + s.h / 2 - (other.y + other.h / 2)
                    val near = exp(-(dx * dx + dy * dy) / (height * height * 0.16f))
                    val shove = near * sin(age * 13f) * exp(-5.5f * age) * 0.3f
                    val far = max(1f, kotlin.math.sqrt(dx * dx + dy * dy))
                    pose.x += dx / far * shove
                    pose.y += dy / far * shove
                    pose.turn += shove * 9f * s.lean
                }
            }
            if (means != null) pose.act(means, now, s.time.startMs, s.time.endMs, s.lean, kick, room)
        }

        private fun DrawScope.sign(s: Sign, order: Int, now: Long, from: Long, lit: Color, accent: Color, alpha: Float, soft: Float, dress: Style, all: List<Sign>) {
            val p = s.time.progress(now)
            val kick = pulse?.kick(now - synced.wordLead) ?: 0f
            val means = s.means
            val age = (now - s.time.startMs) / 1000f
            val ink = if (bright > 0f) lerp(lit, Ink, bright) else lit
            // A word that leaves a trail: where it was a moment ago, faintly.
            if (!tv && age in 0f..0.75f && (means?.trails == true || means == null && (dress == Style.Sides || dress == Style.Drop))) {
                for (k in 3 downTo 1) {
                    val then = now - k * 45L
                    if (then < s.time.startMs) continue
                    poseOf(s, order, then, from, dress, all, kick)
                    val a = pose.alpha * alpha * (0.3f - 0.07f * k) * (1f - age / 0.75f)
                    if (a > 0.01f) placed(s) { drawText(s.text, lerp(ink, accent, 0.6f), alpha = a) }
                }
            }
            poseOf(s, order, now, from, dress, all, kick)
            val a = (pose.alpha * alpha).coerceIn(0f, 1f)
            if (a <= 0.004f) return
            val out = if (prefs.blur) max(pose.soft, soft).coerceIn(0f, 1f) else 0f
            // Darker rather than see-through, so what's behind doesn't show through words that have been sung.
            val after0 = if (bright > 0f) lerp(lerp(accent, Color.Black, 0.3f), lerp(Ink, accent, 0.25f), bright) else lerp(accent, Color.Black, 0.3f)
            // Over scenery, sung words keep more of their brightness, to stay clear of it.
            val color = lerp(if (s.key) lerp(ink, accent, 0.6f * (1f - 0.7f * max(bright, busy)) * Pose.ease((now - s.time.startMs) / 300f)) else ink, after0, 0.42f * pose.dim * (1f - 0.75f * busy))
            placed(s) {
                if (means != null) charms.draw(this, means, s.w, s.h, age, alpha * (1f - Pose.ease((now - s.time.endMs - 900) / 600f)), kick, s.time.startMs.toInt())
                // The held word has a shape turning behind it.
                else if (s.key && now > s.time.startMs && busy < 0.5f) backdrop.halo(this, accent, alpha * Pose.ease((now - s.time.startMs) / 250f) * (1f - Pose.ease((now - s.time.endMs) / 700f)), now, s.w, s.h)
                // A shadow where there's a lot going on behind; a glow otherwise.
                if (busy > 0.05f && bright < 0.5f) s.glow.draw(this, Black, min(1f, busy * 1.3f) * a)
                if (prefs.glow && pose.glow > 0.01f && bright < 0.3f) s.glow.draw(this, means?.let { paints(it)?.last() } ?: accent, pose.glow * alpha * (1f - 0.5f * busy))
                if (out > 0.01f) s.blurred.draw(this, color, a * out)
                if (out > 0.99f) return@placed
                val sharp = color.copy(alpha = a * (1f - out))
                val waiting = color.copy(alpha = sharp.alpha * if (bright > 0.5f) 0.45f else 0.36f + 0.14f * busy)
                val after = (now - s.time.endMs) / 450f
                val letters = s.letters
                val painted = if (bright < 0.4f) s.paint else null
                if (means == Means.Break && age > 0f) {
                    charms.shatter(this, s.text, s.shards, age, color, s.time.startMs.toInt()) {
                        if (painted != null) drawText(s.text, painted, alpha = sharp.alpha) else drawText(s.text, sharp)
                    }
                } else if (painted != null && age > 0f) {
                    // Painted in its own colours as it's sung.
                    val f = if (feel.move == Move.Slam || means.let { it != null && it.ordinal >= Means.Rise.ordinal && it.ordinal <= Means.Float.ordinal }) 1f else pose.fill.coerceIn(0f, 1f)
                    if (f < 1f) drawText(s.text, waiting)
                    clipRect(if (s.rtl) s.w * (1f - f) else -s.h, -s.h, if (s.rtl) s.w + s.h else s.w * f + if (f >= 1f) s.h else 0f, s.h * 2) {
                        drawText(s.text, painted, alpha = sharp.alpha)
                    }
                } else if (letters != null && p > 0f && after < 1f && means == null) {
                    val loud = synced.power(now).coerceIn(0f, 1f)
                    letters.forEachIndexed { i, (l, x) ->
                        letter.letter(i, letters.size, p, (now - s.time.startMs) / 1000f, after, loud)
                        val f = if (feel.move == Move.Slam) 1f else Pose.ease(p * (letters.size + 1) - i)
                        withTransform({
                            translate(x + letter.x * s.h, letter.y * s.h)
                            scale(letter.scale, letter.scale, Offset(l.size.width / 2f, s.h * 0.75f))
                        }) { drawText(l, lerp(waiting, sharp, f)) }
                    }
                } else if (pose.fill <= 0f || pose.fill >= 1f) drawText(s.text, if (age > 0f) sharp else waiting.copy(alpha = sharp.alpha))
                else {
                    val edge = min(s.h * 0.45f, s.w)
                    val f = if (s.rtl) 1f - pose.fill else pose.fill
                    val x = -edge / 2 + (s.w + edge) * f
                    drawText(s.text, Brush.horizontalGradient(if (s.rtl) listOf(waiting, sharp) else listOf(sharp, waiting), startX = x - edge / 2, endX = x + edge / 2))
                }
            }
        }

        private inline fun DrawScope.placed(s: Sign, crossinline block: DrawScope.() -> Unit) = withTransform({
            translate(s.x + pose.x * s.h, s.y + pose.y * s.h)
            rotate(pose.turn, Offset(s.w / 2, s.h / 2))
            scale(pose.scale, pose.scale * pose.tall, Offset(s.w / 2, s.h * 0.62f))
        }) { block() }

        /** The line, small at the bottom, while something else has the screen. */
        private val strip: List<Sign> by lazy { set(text, words, left, height * 0.865f, height * 0.095f, 0.4f, Style.Poster) }

        fun caption(scope: DrawScope, now: Long, alpha: Float, accent: Color) = with(scope) {
            val first = strip.firstOrNull() ?: return@with
            val pad = first.h * 0.4f
            val x0 = strip.minOf { it.x }
            val x1 = strip.maxOf { it.x + it.w }
            val y0 = strip.minOf { it.y }
            val y1 = strip.maxOf { it.y + it.h }
            drawRoundRect(Black, Offset(x0 - pad, y0), Size(x1 - x0 + pad * 2, y1 - y0), CornerRadius(pad), alpha = 0.66f * alpha)
            for (s in strip) {
                val sung = Pose.ease((now - s.time.startMs + 60) / 120f)
                translate(s.x, s.y) { drawText(s.text, Color.White, alpha = (0.4f + 0.6f * sung) * alpha) }
            }
        }

        /** An artist's name, written out as it's sung, and underlined with a flourish. */
        private inner class Signature(signs: List<Sign>) {
            private val start = signs.minOf { it.time.startMs }
            private val writes = max(signs.maxOf { it.time.endMs } - start, 700L).coerceAtMost(1_600L)
            private val x0 = signs.minOf { it.x }
            private val x1 = signs.maxOf { it.x + it.w }
            private val y0 = signs.first().y
            private val tall = signs.maxOf { it.h }
            private val name = text.substring(signs.minOf { it.time.from }, signs.maxOf { it.time.to }).trim { !it.isLetterOrDigit() }
            private val written: TextLayoutResult
            private val x: Float
            private val y: Float
            private val flourish = Path()
            private val measure = PathMeasure()
            private val drawn = Path()
            private val pen: Stroke

            init {
                fun set(px: Float) = with(screen) {
                    measurer.measure(name, style.copy(fontFamily = script, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold, fontSynthesis = FontSynthesis.All, fontSize = px.toSp()), overflow = TextOverflow.Visible, softWrap = false, maxLines = 1, density = screen)
                }
                val probe = set(100f)
                val px = 100f * minOf(min(width * 0.8f, max((x1 - x0) * 1.3f, width * 0.45f)) / probe.size.width, height * 0.42f / probe.size.height)
                written = set(px)
                val w = written.size.width.toFloat()
                x = ((x0 + x1) / 2 - w / 2).coerceIn(width * 0.04f, max(width * 0.04f, width * 0.96f - w))
                y = y0 + tall / 2 - written.size.height / 2f
                val base = y + written.size.height * 0.93f
                val h = written.size.height.toFloat()
                flourish.moveTo(x - w * 0.02f, base + h * 0.02f)
                flourish.cubicTo(x + w * 0.3f, base - h * 0.04f, x + w * 0.75f, base - h * 0.08f, x + w * 1.03f, base - h * 0.07f)
                flourish.cubicTo(x + w * 0.9f, base + h * 0.02f, x + w * 0.62f, base + h * 0.07f, x + w * 0.45f, base + h * 0.11f)
                flourish.quadraticTo(x + w * 0.8f, base + h * 0.07f, x + w * 0.98f, base + h * 0.1f)
                measure.setPath(flourish, false)
                pen = Stroke(h * 0.03f, cap = StrokeCap.Round)
            }

            fun draw(scope: DrawScope, now: Long, from: Long, accent: Color, alpha: Float) = with(scope) {
                val here = Pose.ease((now - from) / 350f) * alpha
                if (here <= 0.004f) return@with
                val p = ((now - start) / writes.toFloat()).coerceIn(0f, 1f)
                val color = if (bright > 0.4f) Ink else Color.White
                val ink = if (bright > 0.4f) Ink else lerp(accent, Color.White, 0.35f)
                val w = written.size.width.toFloat()
                val h = written.size.height.toFloat()
                // Faint until the pen gets there, so it can be read ahead.
                translate(x, y) { drawText(written, color, alpha = 0.2f * here) }
                if (p <= 0f) return@with
                clipRect(x - h, y - h, x + w * p + if (p >= 1f) h else 0f, y + h * 2) {
                    translate(x + h * 0.015f, y + h * 0.025f) { drawText(written, Black, alpha = 0.55f * here) }
                    translate(x, y) { drawText(written, color, alpha = here) }
                }
                val under = ((now - start - writes * 0.7f) / 550f).coerceIn(0f, 1f)
                if (under > 0f) {
                    drawn.reset()
                    measure.getSegment(0f, measure.length * Pose.ease(under), drawn, true)
                    drawPath(drawn, ink, alpha = here, style = pen)
                }
                // The nib.
                if (p < 1f) {
                    val at = Offset(x + w * p, y + h * (0.55f + 0.2f * sin(now * 0.03f)))
                    drawCircle(ink, h * 0.1f, at, alpha = 0.35f * here)
                    drawCircle(Color.White, h * 0.035f, at, alpha = here)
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
        const val WhipMs = 300L
        val Black = Color(0xFF000000)
        val Daylight = Color(0xFFF6F0E2)
        /** What words are written in on a light stage. */
        val Ink = Color(0xFF16121C)

        /** A bell curve, two pictures' pixels wide, that adds up to 1. */
        val Smear = FloatArray(15) { i -> exp(-(i - 7f) * (i - 7f) / 8f) / (2f * kotlin.math.sqrt(2 * PI.toFloat())) }

        fun paint(density: Density, w: Int, h: Int, block: DrawScope.() -> Unit): ImageBitmap = ImageBitmap(w, h).also {
            CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(it), Size(w.toFloat(), h.toFloat()), block)
        }
    }
}
