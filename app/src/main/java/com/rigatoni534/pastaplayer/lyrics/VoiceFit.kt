package com.rigatoni534.pastaplayer.lyrics

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/** A word heard in the song: when it starts and ends, and when its syllables do. */
internal class Heard(val startMs: Long, val endMs: Long, val beats: List<Long>)

/** A line to find: its words' sounds, whether there's a pause to expect after each, and when it should be. */
internal class Sought(val words: List<List<Sound.Piece>>, val pauses: BooleanArray, val startMs: Long, val endMs: Long)

/**
 * Finds the words of a song in its [voice], by their sounds. Each line is laid over its stretch of
 * the song so that every moment is explained: an S where it hisses, a vowel where it rings, nothing
 * where nobody sings. Any sound can be held if the singer holds it. After each round it knows better
 * what this singer's sounds are like in this mix, and does it again.
 */
internal class VoiceFit(private val voice: VoiceMap, private val lines: List<Sought>, private val check: () -> Unit = {}) {
    private val sounds = Sound.entries
    private val dims = Sound.Dims
    private val mean = Array(sounds.size) { sounds[it].like.copyOf() }
    private val spread = FloatArray(dims) { 0.8f }

    /** For each sound, how well every frame up to here fits it, added up. */
    private val fit = Array(sounds.size) { FloatArray(voice.size + 1) }

    /** How long a vowel usually takes here, in frames. */
    private var vowel = 14f

    private class Path(val from: Int, val units: List<Step>, val ends: IntArray)

    /** One step of a line: a sound, or a rest that may be skipped. */
    private class Step(val sound: Sound, val word: Int, val syllable: Boolean, val first: Boolean, val rest: Boolean, val cost: Float = 0f)

    fun run(): List<List<Heard>?> {
        val units = lines.map(::unitsOf)
        var paths: List<Path?> = emptyList()
        repeat(Rounds) { round ->
            score()
            var free = 0
            paths = lines.mapIndexed { i, l ->
                check()
                place(l, units[i], free)?.also { p -> free = p.lastSung() }
            }
            if (round < Rounds - 1) learn(paths.filterNotNull())
        }
        return paths.map { it?.let(::heard) }
    }

    private fun Path.lastSung(): Int {
        val i = units.indexOfLast { !it.rest }
        return ends[i]
    }

    private fun unitsOf(l: Sought): List<Step> {
        val out = ArrayList<Step>()
        out += Step(Sound.Rest, -1, syllable = false, first = false, rest = true)
        for ((w, pieces) in l.words.withIndex()) {
            for ((k, p) in pieces.withIndex()) out += Step(p.sound, w, p.syllable, k == 0, false)
            if (w < l.words.lastIndex) out += Step(Sound.Rest, w, false, false, true, if (l.pauses[w]) Pause else Gap)
        }
        out += Step(Sound.Rest, l.words.lastIndex, false, false, true)
        return out
    }

    private fun score() {
        for ((s, sums) in fit.withIndex()) {
            val m = mean[s]
            var total = 0f
            for (t in 0 until voice.size) {
                var d = 0f
                for (k in 0 until dims) {
                    val x = (voice.colour(t, k) - m[k]) / spread[k]
                    d += x * x
                }
                // Very odd moments (a crash, a shout) count for only so much.
                total -= Trust * minOf(d, 30f)
                sums[t + 1] = total
            }
        }
    }

    /** The best way through a line: a sound's score, how likely its length is, and a bit for starting where one's heard. */
    private fun place(l: Sought, units: List<Step>, free: Int): Path? {
        val f = VoiceMap.FrameMs
        val from = maxOf(free, ((l.startMs - 400) / f).toInt()).coerceIn(0, voice.size)
        val to = minOf((l.endMs / f).toInt(), voice.size, from + 1_600)
        val w = to - from
        val n = units.size
        if (w < units.count { !it.rest } * 2 + 4) return null
        val home = (l.startMs / f).toInt() - from
        var before = FloatArray(w + 1) { Float.NEGATIVE_INFINITY }
        before[0] = 0f
        val back = Array(n) { ShortArray(w + 1) }
        for ((i, u) in units.withIndex()) {
            val now = FloatArray(w + 1) { Float.NEGATIVE_INFINITY }
            val sums = fit[u.sound.ordinal]
            val b = back[i]
            if (u.rest) {
                // Skipped, or as long as it likes.
                var run = Float.NEGATIVE_INFINITY
                var since = 0
                for (t in 0..w) {
                    if (t > 0) run += sums[from + t] - sums[from + t - 1]
                    if (before[t] > now[t]) {
                        now[t] = before[t]
                        b[t] = 0
                    }
                    if (run > now[t]) {
                        now[t] = run
                        b[t] = (t - since).toShort()
                    }
                    if (before[t] - u.cost > run) {
                        run = before[t] - u.cost
                        since = t
                    }
                }
                if (i == 0) for (t in 0..w) {
                    // The first word starts near where the lyrics say.
                    val late = (t - home) * f / 260f
                    now[t] -= late * late * (if (late > 0) Late else Early)
                }
            } else {
                val usual = if (u.sound.vowel) (if (u.syllable) vowel else vowel * 0.6f) else if (u.sound == Sound.Stop) 5f else 7f
                val least = if (u.sound.vowel) 3 else 2
                val most = if (u.sound.vowel) 260 else if (u.sound == Sound.Hum) 60 else 26
                val cost = FloatArray(most + 1) { d ->
                    if (d < least) 0f else {
                        val r = ln(d / usual)
                        (if (u.sound.vowel) (if (r > 0) Held else Brisk) else Steady) * r * r
                    }
                }
                val bonus = if (u.first) First else if (u.syllable) Beat else 0f
                for (t in least..w) {
                    var top = Float.NEGATIVE_INFINITY
                    var at = 0
                    val end = sums[from + t]
                    for (d in least..minOf(most, t)) {
                        val p = before[t - d]
                        if (p == Float.NEGATIVE_INFINITY) continue
                        val s = p + end - sums[from + t - d] - cost[d] + (if (bonus > 0f) bonus * (peak(from + t - d) - 0.25f) else 0f)
                        if (s > top) {
                            top = s
                            at = d
                        }
                    }
                    now[t] = top
                    b[t] = at.toShort()
                }
            }
            before = now
        }
        if (before[w] == Float.NEGATIVE_INFINITY) return null
        val ends = IntArray(n)
        var t = w
        for (i in n - 1 downTo 0) {
            ends[i] = from + t
            t -= back[i][t]
        }
        return Path(from + t, units, ends)
    }

    private fun peak(t: Int) = maxOf(voice.onset(t), 0.8f * voice.onset(t - 1), 0.8f * voice.onset(t + 1))

    /** What the sounds are really like, from where they were found. */
    private fun learn(paths: List<Path>) {
        val sum = Array(sounds.size) { FloatArray(dims) }
        val count = FloatArray(sounds.size)
        val lengths = ArrayList<Int>()
        fun each(p: Path, act: (Int, Int, Int) -> Unit) {
            var a = p.from
            for ((i, u) in p.units.withIndex()) {
                val z = p.ends[i]
                if (z > a) act(u.sound.ordinal, a, z)
                if (u.syllable && u.sound.vowel) lengths += z - a
                a = z
            }
        }
        for (p in paths) each(p) { s, a, z ->
            for (t in a until z) for (k in 0 until dims) sum[s][k] += voice.colour(t, k)
            count[s] += (z - a).toFloat()
        }
        for (s in sounds.indices) for (k in 0 until dims) {
            mean[s][k] = (sounds[s].like[k] * Prior + sum[s][k]) / (Prior + count[s])
        }
        val off = FloatArray(dims)
        for (p in paths) each(p) { s, a, z ->
            for (t in a until z) for (k in 0 until dims) {
                val x = voice.colour(t, k) - mean[s][k]
                off[k] += x * x
            }
        }
        val all = count.sum().coerceAtLeast(1f)
        for (k in 0 until dims) spread[k] = sqrt(off[k] / all).coerceIn(0.35f, 1.2f)
        if (lengths.size > 20) {
            lengths.sort()
            vowel = lengths[lengths.size / 2].toFloat().coerceIn(7f, 40f)
        }
    }

    private fun heard(p: Path): List<Heard> {
        val f = VoiceMap.FrameMs
        val out = ArrayList<Heard>()
        var a = p.from
        var word = -1
        var start = 0
        var end = 0
        val beats = ArrayList<Long>()
        fun close() {
            // The first syllable starts with the word.
            if (word >= 0) out += Heard(start * f, end * f, beats.drop(1).filter { it > start * f && it < end * f })
            beats.clear()
        }
        for ((i, u) in p.units.withIndex()) {
            val z = p.ends[i]
            if (!u.rest) {
                if (u.first) {
                    close()
                    word = u.word
                    start = a
                }
                if (u.syllable) beats += a * f
                end = z
            }
            a = z
        }
        close()
        return out
    }

    companion object {
        // Tuned on made-up songs whose every word's time is known, and checked on others.
        private const val Rounds = 6
        /** How much each hundredth of a second's sound counts. */
        private const val Trust = 0.03f
        /** Frames of the singer's own sounds it takes to matter as much as [Sound.like]. */
        private const val Prior = 900f
        /** What it costs to hold a vowel, rush one, or stretch or rush a consonant. */
        private const val Held = 0.63f
        private const val Brisk = 1.66f
        private const val Steady = 3.1f
        /** What it costs to rest between words, after punctuation or anywhere. */
        private const val Pause = 0.66f
        private const val Gap = 9.7f
        /** What it's worth to start a word, or a syllable, just where one's heard. */
        private const val First = 0.28f
        private const val Beat = 1.27f
        /** What it costs to start a line late or early. */
        private const val Late = 0.3f
        private const val Early = 0.16f

        /**
         * How much later the singing is than the lyrics say, all through the song (negative: earlier),
         * or 0 when they agree or it can't be told. Tries every shift and sees at which one the lines
         * start just as the voice comes in; every other line has to agree with the rest.
         */
        fun shift(voice: VoiceMap, startsMs: List<Long>): Long {
            if (startsMs.size < 8) return 0
            val f = VoiceMap.FrameMs.toInt()
            val reach = 1_000 / f
            fun curve(lines: List<Long>): FloatArray {
                val c = FloatArray(2 * reach + 1)
                for (s in lines) for (d in -reach..reach) {
                    val t = (s / f).toInt() + d
                    var before = 0f
                    var after = 0f
                    for (k in 1..18) {
                        before += voice.level(t - k)
                        after += voice.level(t + k)
                    }
                    c[d + reach] += voice.onset(t) * 0.5f + (after - before) / 18f
                }
                // Lines aren't stamped to the millisecond, so near misses count.
                return FloatArray(c.size) { i ->
                    var s = 0f
                    var w = 0f
                    for (k in -16..16) {
                        val j = i + k
                        if (j !in c.indices) continue
                        val g = exp(-0.5f * (k / 6f) * (k / 6f))
                        s += c[j] * g
                        w += g
                    }
                    s / w / lines.size
                }
            }
            fun peak(c: FloatArray) = c.indices.maxBy { c[it] } - reach
            val all = curve(startsMs)
            val at = peak(all)
            val a = peak(curve(startsMs.filterIndexed { i, _ -> i % 2 == 0 }))
            val b = peak(curve(startsMs.filterIndexed { i, _ -> i % 2 == 1 }))
            if (abs(a - at) > 13 || abs(b - at) > 13 || abs(at) >= reach - 3 || all[at + reach] < all[reach] + 0.06f) return 0
            val ms = at * f.toLong()
            return if (abs(ms) < 90) 0 else ms
        }
    }
}
