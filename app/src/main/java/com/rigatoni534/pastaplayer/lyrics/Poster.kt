package com.rigatoni534.pastaplayer.lyrics

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * The thinking behind the full screen lyrics, without any drawing: how a line is laid out to fill
 * the screen, how it should move, and where that puts each word at any moment. Everything's worked
 * out from the time in the song alone, so pausing, seeking and slow phones can't confuse it.
 */

/** How a line moves. */
internal enum class Move {
    /** Quiet and slow: words come into focus as they're sung, and the line drifts away. */
    Drift,

    /** Most singing: words swing up into place, and lines push each other along. */
    Flow,

    /** Loud, fast or shouted: words land, and the line flies past you when it's done. */
    Slam,
}

/** What a line feels like, from the song around it and what it says. */
internal class Feel(
    val move: Move,
    /** 0 calm .. 1 wild. */
    val heat: Float,
    /** Outlines of the words run past behind it. */
    val echo: Boolean,
)

/**
 * How a line of [words] words, sung in [seconds], should move. [energy] is how loud the song is there
 * next to the rest of it, and [drive] how much beat there is (each 0..1, a half if it's not known).
 */
internal fun feelOf(text: String, words: Int, seconds: Float, energy: Float, drive: Float, chorus: Boolean, repeats: Boolean): Feel {
    val speed = ((words / seconds.coerceAtLeast(0.4f) - 0.9f) / 3.1f).coerceIn(0f, 1f)
    val letters = text.filter { it.isLetter() }
    val shouted = '!' in text || (letters.length > 3 && letters.any { it.isLowerCase() || it.isUpperCase() } && letters.none { it.isLowerCase() } && letters.any { it.isUpperCase() })
    val heat = (0.42f * energy + 0.28f * drive + 0.30f * speed + (if (chorus) 0.08f else 0f) + (if (shouted) 0.16f else 0f)).coerceIn(0f, 1f)
    val move = when {
        heat < 0.40f -> Move.Drift
        heat < 0.64f -> Move.Flow
        else -> Move.Slam
    }
    return Feel(move, heat, echo = repeats || (words in 1..3 && move == Move.Slam) || (chorus && words <= 6))
}

/** How a line's words come on, on top of how the line moves. */
internal enum class Style {
    /** Set like a poster, coming up into place. */
    Poster,

    /** A wave runs along them. */
    Wave,

    /** Each drops in from above and bounces. */
    Drop,

    /** They shoot in from the left and the right in turn. */
    Sides,

    /** Each spins up out of nothing. */
    Spin,

    /** Each flips up from lying flat. */
    Flip,

    /** Rows step down across the screen. */
    Stairs,

    /** One word at a time, as big as the screen. */
    Punch,

    /** Words build up out of nothing, each as it's sung. */
    Build,

    /** The word being sung comes forward, and the ones before fall back. */
    Depth,

    /** Each word shoves the others as it lands. */
    Push,
}

/**
 * The style for line [index] of a song. Lines in a row that move the same way never look alike, and
 * [seed] gives every song an order of its own.
 */
internal fun styleOf(move: Move, index: Int, words: Int, seconds: Float, seed: Int): Style {
    val choices = when (move) {
        Move.Drift -> listOf(Style.Poster, Style.Wave, Style.Depth, Style.Stairs, Style.Build)
        Move.Flow -> listOf(Style.Poster, Style.Sides, Style.Wave, Style.Build, Style.Flip, Style.Depth, Style.Stairs, Style.Push, Style.Drop)
        Move.Slam -> listOf(Style.Drop, Style.Punch, Style.Push, Style.Spin, Style.Poster, Style.Sides, Style.Depth, Style.Flip, Style.Build)
    }
    // Each song goes through them in steps of its own.
    var step = 1 + Math.floorMod(seed / 11, choices.size - 1)
    while (commonest(step, choices.size) != 1) step = step % (choices.size - 1) + 1
    val at = Math.floorMod(seed + index.toLong() * step, choices.size.toLong()).toInt()
    val style = choices[at]
    // One at a time takes a short line, with time to see each word.
    return if (style == Style.Punch && (words !in 2..6 || seconds / words < 0.25f)) Style.Spin else style
}

private fun commonest(a: Int, b: Int): Int = if (b == 0) a else commonest(b, a % b)

/** What's going on behind the words. */
internal enum class Scenery { Rays, Rings, Shapes, Bars, Bubbles, Warp }

/** Which part of the song each line is in: a new one at every break, where a chorus starts or ends, and every few lines. */
internal fun sectionsOf(breaks: BooleanArray, chorus: BooleanArray): IntArray {
    var section = 0
    var long = 0
    return IntArray(breaks.size) { i ->
        if (i > 0 && (breaks[i] || breaks[i - 1] || chorus[i] != chorus[i - 1] || long >= 4)) {
            section++
            long = 0
        }
        long++
        section
    }
}

/** The scenery of each section, never the same twice running. A chorus gets the big ones. */
internal fun sceneryOf(sections: IntArray, chorus: BooleanArray, seed: Int): List<Scenery> {
    val big = listOf(Scenery.Rays, Scenery.Warp, Scenery.Rings)
    val calm = listOf(Scenery.Shapes, Scenery.Bubbles, Scenery.Bars, Scenery.Rings)
    val out = ArrayList<Scenery>()
    var choruses = 0
    var verses = 0
    for (i in sections.indices) {
        if (sections[i] < out.size) continue
        val of = if (chorus[i]) big else calm
        var at = Math.floorMod(seed, of.size) + if (chorus[i]) choruses++ else verses++
        if (of[at % of.size] == out.lastOrNull()) at++
        out.add(of[at % of.size])
    }
    return out
}

/** Some of a line's words side by side: the first and last of them, how much they're scaled, and where they start. */
internal class PosterRow(val from: Int, val to: Int, val scale: Float, val x: Float, val y: Float, val width: Float)

/**
 * Sets words like on a poster: in as many rows as makes them biggest, short rows larger than long ones
 * as far as [variety] (0..1) lets them be. [widths] and [height] are the words' at their normal size,
 * and [gaps] how much space comes after each. [align] is 0 for the left, 0.5 the middle, 1 the right.
 */
internal fun poster(
    widths: FloatArray, gaps: FloatArray, height: Float, roomW: Float, roomH: Float, largest: Float, variety: Float, align: Float = 0.5f,
): List<PosterRow> {
    val n = widths.size
    if (n == 0 || roomW <= 0f || roomH <= 0f) return emptyList()
    fun width(from: Int, to: Int): Float {
        var w = 0f
        for (i in from..to) w += widths[i] + if (i < to) gaps[i] else 0f
        return w.coerceAtLeast(1f)
    }
    var best: List<Pair<IntRange, Float>> = emptyList()
    var bestScore = -1f
    for (rows in 1..min(n, 7)) {
        val split = split(n, rows, ::width)
        val widest = split.maxOf { width(it.first, it.last) }
        val base = min(largest, roomW / widest)
        val scales = split.map { r ->
            val full = min(roomW / width(r.first, r.last), min(largest * 1.3f, base * 2.4f))
            base + (max(full, base) - base) * variety
        }
        val tall = scales.sumOf { (it * height * RowStep).toDouble() }.toFloat()
        val fit = min(1f, roomH / tall)
        // The smallest words count most: they're the ones that are hard to read from across the room.
        val score = fit * (0.7f * scales.min() + 0.3f * scales.average().toFloat())
        if (score > bestScore * 1.02f) {
            bestScore = score
            best = split.mapIndexed { i, r -> r to scales[i] * fit }
        }
    }
    val total = best.sumOf { (it.second * height * RowStep).toDouble() }.toFloat()
    var y = (roomH - total) / 2
    return best.map { (r, s) ->
        val w = width(r.first, r.last) * s
        PosterRow(r.first, r.last, s, (roomW - w) * align, y - height * s * (1 - RowStep) / 2, w).also { y += height * s * RowStep }
    }
}

/** Rows sit a little closer than usual text: big letters have plenty of air of their own. */
private const val RowStep = 0.9f

/** Splits [n] words into [rows] rows so that the widest is as narrow as it can be, and the others are about as wide. */
private fun split(n: Int, rows: Int, width: (Int, Int) -> Float): List<IntRange> {
    val aim = width(0, n - 1) / rows
    // cost[r][i]: the best way to set the first i words in r rows.
    val cost = Array(rows + 1) { FloatArray(n + 1) { Float.MAX_VALUE } }
    val cut = Array(rows + 1) { IntArray(n + 1) }
    cost[0][0] = 0f
    for (r in 1..rows) for (i in r..n) for (k in r - 1 until i) {
        if (cost[r - 1][k] == Float.MAX_VALUE) continue
        val off = (width(k, i - 1) - aim) / aim
        val c = cost[r - 1][k] + (if (off > 0) 2f else 1f) * off * off
        if (c < cost[r][i]) {
            cost[r][i] = c
            cut[r][i] = k
        }
    }
    val out = ArrayList<IntRange>(rows)
    var end = n
    for (r in rows downTo 1) {
        val start = cut[r][end]
        out.add(0, start until end)
        end = start
    }
    return out
}

/** Where and how something is drawn, next to where it rests. [x] and [y] are in its own heights. */
internal class Pose {
    var alpha = 1f
    var x = 0f
    var y = 0f
    var scale = 1f
    var turn = 0f

    /** How tall it is next to how wide: under 1 is squashed. */
    var tall = 1f

    /** How far it's stepped back after being sung. */
    var dim = 0f

    /** 0 sharp .. 1 out of focus. */
    var soft = 0f

    /** How far through it the light is. */
    var fill = 1f

    /** How strongly it glows. */
    var glow = 0f

    /**
     * One word at [now]. It's sung from [start] to [end], is [progress] of the way through that, and has
     * been on the screen for [shown] ms; [order] is its place in the line and [lean] (-1..1) its own
     * little oddness. [loud] is how loud the singer is, and
     * [room] how much bigger than itself it can get without leaving the screen.
     */
    fun word(move: Move, now: Long, start: Long, end: Long, progress: Float, shown: Long, order: Int, lean: Float, loud: Float, room: Float) {
        x = 0f
        tall = 1f
        val age = (now - start) / 1000f
        // Before it's sung it waits, faintly, so you can read ahead.
        val here = ease((shown - order * 22L) / 380f)
        val sung = if (age <= 0f) 0f else 1f
        when (move) {
            Move.Drift -> {
                val k = sung * (1f - exp(-4.4f * age))
                alpha = here * (0.26f + 0.74f * k)
                soft = 0.6f * (1f - k)
                y = 0.09f * (1f - k)
                scale = 0.97f + 0.03f * k
                turn = 0f
            }
            Move.Flow -> {
                val k = sung * (1f - exp(-9f * age) * cos(10f * age))
                val a = sung * (1f - exp(-16f * age))
                alpha = here * (0.2f + 0.8f * a)
                soft = 0.3f * (1f - a)
                y = 0.26f * (1f - k)
                scale = 0.92f + 0.08f * k
                turn = 4f * lean * (1f - k)
            }
            Move.Slam -> {
                val a = sung * (1f - exp(-38f * age))
                val over = if (sung > 0) exp(-13f * age) * cos(17f * age) else 0f
                alpha = here * (0.14f + 0.86f * a)
                soft = 0f
                y = 0f
                scale = 1f + min(0.5f, room) * over
                turn = 6f * lean * over
            }
        }
        // Slams light up whole; the others fill as they're sung.
        fill = if (move == Move.Slam) sung else progress
        val after = ((now - end) / 900f).coerceIn(0f, 1f)
        // It breathes with the voice while it's sung, and steps back a bit afterwards.
        scale += 0.045f * loud * sung * (1f - after) * ease(progress * 4f)
        dim = ease(after)
        glow = sung * (0.12f + (0.33f + 0.55f * loud) * (1f - ease(after)) * ease(age * 7f))
    }

    /**
     * What a [style] does to a word, on top of [word]. It's sung from [start], [order] is its place in
     * the line, and [next] is when the word after it is sung (never, if it's the last).
     */
    fun dress(style: Style, now: Long, start: Long, order: Int, lean: Float, loud: Float, next: Long) {
        val age = (now - start) / 1000f
        val on = age > 0f
        // There on a spring: past its place and back.
        val k = if (on) 1f - exp(-10f * age) * cos(12f * age) else 0f
        val seen = ease(age * 12f)
        when (style) {
            Style.Poster -> Unit
            Style.Wave -> {
                val at = now / 190f - order * 0.95f
                val much = if (on) 1f else 0.4f
                y += sin(at) * (0.045f + 0.08f * loud) * much
                turn += cos(at) * (1.5f + 3f * loud) * much
            }
            Style.Drop -> {
                y = if (on) -abs(exp(-6f * age) * cos(10f * age)) * 1.1f else -1.1f
                // Squashed for a moment each time it lands.
                tall = if (on) 1f - 0.28f * exp(-7f * age) * abs(sin(10f * age)) else 1f
                turn = if (on) lean * 12f * exp(-7f * age) else 0f
                alpha *= seen
                soft = 0f
            }
            Style.Sides -> {
                val from = if (order % 2 == 0) -3.2f else 3.2f
                x = from * (1f - k)
                y = 0f
                turn = from * 2f * (1f - k)
                alpha *= seen
                soft = 0f
            }
            Style.Spin -> {
                turn = (if (lean < 0) -130f else 130f) * (1f - k)
                scale *= 0.15f + 0.85f * k
                y = 0f
                alpha *= seen
                soft = 0f
            }
            Style.Flip -> {
                // Lying flat and faint until it's sung.
                tall = if (on) k.coerceAtLeast(0.5f) else 0.5f
                y = if (on) -0.25f * sin(min(1f, age * 3.2f) * 3.1416f) else 0f
                soft = 0f
            }
            Style.Stairs -> {
                // A hop as each one's reached. Waiting ones stay put, clear of the row above.
                val hop = if (on) exp(-7f * age) * sin(11f * age) else 0f
                y = -0.34f * hop
                turn = -9f * hop
            }
            Style.Punch -> {
                // The one before flies on through the camera.
                val gone = ease((now - next) / 280f)
                val over = if (on) exp(-11f * age) * cos(15f * age) else 0f
                x = 0f
                y = 0f
                scale = (1f + 0.45f * over + 0.04f * loud) * (1f + 1.5f * gone * gone)
                turn = lean * (2.5f + 9f * over + 7f * gone)
                alpha = seen * (1f - gone)
                soft = 0f
            }
            Style.Build -> {
                // Barely there until it's sung, then it springs up from nothing.
                if (on) {
                    scale *= 0.2f + 0.8f * k
                    y = 0.3f * (1f - k)
                    alpha *= seen
                } else alpha *= 0.55f
                soft = 0f
            }
            Style.Depth -> {
                val back = ease((now - next) / 320f)
                val near = k * (1f - back)
                scale *= 0.9f + 0.17f * near
                dim = max(dim, back)
                y = -0.05f * near
                soft = 0.18f * back
            }
            // The shoving takes the other words into account, so it's done where they're known.
            Style.Push -> if (on) {
                scale *= 1f + 0.3f * exp(-10f * age) * cos(12f * age)
                soft = 0f
            }
        }
    }

    /** Letter [i] of [n] of a word that's being held: a wave goes through them, and they drift apart. */
    fun letter(i: Int, n: Int, progress: Float, age: Float, after: Float, loud: Float) {
        val much = ease(age * 1.6f) * (1f - ease(after)) * (0.45f + 0.55f * loud)
        val at = (i - (progress * (n + 1f) - 0.5f)) / 1.6f
        val near = exp(-at * at)
        x = (i - (n - 1) / 2f) * 0.03f * much * min(1f, age / 1.5f)
        y = -sin(age * 5.2f - i * 0.7f) * 0.045f * much - 0.07f * near * much
        scale = 1f + 0.16f * near * much
    }

    /** A whole line as it comes on, [age] ms after it started to. */
    fun arrive(move: Move, age: Long, side: Float) {
        rest()
        val t = (age / arriveMs(move).toFloat()).coerceIn(0f, 1f)
        val k = 1f - (1f - t) * (1f - t) * (1f - t)
        when (move) {
            Move.Drift -> scale = 0.96f + 0.04f * k
            Move.Flow -> {
                x = side * 0.10f * (1f - k)
                y = 0.22f * (1f - k)
            }
            Move.Slam -> scale = 0.82f + 0.18f * k
        }
        alpha = k
    }

    /** A whole line as it leaves, [age] ms after it started to. */
    fun leave(move: Move, age: Long, side: Float) {
        rest()
        val t = (age / leaveMs(move).toFloat()).coerceIn(0f, 1f)
        when (move) {
            Move.Drift -> {
                y = -0.07f * ease(t)
                scale = 1f + 0.03f * t
                soft = ease(t * 1.5f)
            }
            Move.Flow -> {
                x = -side * 0.10f * t * t
                y = -0.30f * t * t
                turn = -side * 1.5f * t * t
            }
            Move.Slam -> scale = 1f + 0.75f * t * t
        }
        // Mostly gone before the next one's words come.
        alpha = 1f - ease(t * 1.7f)
    }

    private fun rest() {
        alpha = 1f
        x = 0f
        y = 0f
        scale = 1f
        turn = 0f
        soft = 0f
    }

    companion object {
        fun arriveMs(move: Move) = when (move) { Move.Drift -> 700L; Move.Flow -> 420L; Move.Slam -> 220L }
        fun leaveMs(move: Move) = when (move) { Move.Drift -> 620L; Move.Flow -> 340L; Move.Slam -> 240L }

        fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    }
}

/**
 * When each line has the screen: from [from] of it until the next one's. A line comes a bit before
 * it's sung, so there's time to see it, but not while the one before is still going.
 */
internal class Turns(synced: CarbonaraLyrics) {
    private val from = LongArray(synced.full.lines.size)

    init {
        val lines = synced.full.lines
        for (i in lines.indices) {
            val start = synced.timing.startOf(i)
            val last = i - 1
            from[i] = when {
                i == 0 -> if (lines[0].isBreak) Long.MIN_VALUE / 2 else start - 900
                lines[i].isBreak -> start
                lines[last].isBreak -> start - 650
                else -> max(start - 420, min(synced.timing.sungUntil(last), start - 170))
            }
            if (i > 0) from[i] = max(from[i], from[last] + 1)
        }
    }

    fun from(index: Int): Long = from[index]

    /** Whose turn it is at [ms]: -1 before the first line. */
    fun at(ms: Long): Int {
        var lo = 0
        var hi = from.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (from[mid] <= ms) {
                found = mid
                lo = mid + 1
            } else hi = mid - 1
        }
        return found
    }
}

/** A number between 0 and 1 that looks random but is always the same for [n]. */
internal fun chance(n: Int): Float {
    var h = n * -0x61c88647
    h = (h xor (h ushr 15)) * -0x7a143589
    return abs((h xor (h ushr 13)) % 10_000) / 10_000f
}
