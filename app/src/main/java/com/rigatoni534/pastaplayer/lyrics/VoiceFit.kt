package com.rigatoni534.pastaplayer.lyrics

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/** A word heard in the song: when it starts and ends, and when its syllables do. */
internal class Heard(val startMs: Long, val endMs: Long, val beats: List<Long>)

/** A line to find: its words' sounds, whether there's a pause to expect after each, and when it should be. */
internal class Sought(
    val words: List<List<Sound.Piece>>,
    val pauses: BooleanArray,
    val startMs: Long,
    val endMs: Long,
    /** Lines with the same words have the same number: they're sung much alike. */
    val same: Int = -1,
    /** When each word starts, for a line that comes with word times: a lesson in what the singer sounds like. */
    val stamps: List<Long>? = null,
)

/** Backing vocals to find: which line (of the [Sought] ones) they go with, and how many of its words come first. */
internal class Behind(val line: Int, val after: Int, val words: List<List<Sound.Piece>>)

/**
 * Finds the words of a song in it, by their sounds. Each line is laid over its stretch of the song
 * so that every moment is explained: an S where it hisses, a vowel where it rings, nothing where
 * nobody sings. Any sound can be held if the singer holds it. It starts from what it
 * [expects][Expectation] of this singer; after each round it knows better what their sounds are like
 * in this mix, and does it again.
 *
 * Backing vocals are looked for after that, on their own: where the singer isn't, or spread wide
 * behind them.
 */
internal class VoiceFit(
    private val song: Hearing,
    private val lines: List<Sought>,
    private val behind: List<Behind> = emptyList(),
    expect: Expectation? = null,
    private val check: () -> Unit = {},
) {
    private val voice = song.voice
    private val sounds = Sound.entries
    private val dims = Sound.Dims
    private val prior = Array(sounds.size) { expect?.mean?.get(it) ?: sounds[it].like }
    private val sure = FloatArray(sounds.size) { Prior }
    private val net = expect?.net?.judge(voice)
    private var vowel = expect?.vowel ?: 14f

    /** Which sound every frame was, in the end: -1 outside the lines. */
    private val labels = ByteArray(voice.size) { -1 }

    private class Path(val from: Int, val steps: List<Step>, val ends: IntArray)

    /** One step of a line: a sound, or a rest that may be skipped. */
    private class Step(val sound: Sound, val word: Int, val syllable: Boolean, val first: Boolean, val rest: Boolean, val cost: Float = 0f)

    /** One way of hearing the song: what each sound looks like there, and how well every frame fits each. */
    private inner class Ear(val map: VoiceMap, start: Array<FloatArray>, val hold: FloatArray, val net: Array<FloatArray>? = null) {
        val base = start
        val mean = Array(sounds.size) { start[it].copyOf() }
        val spread = FloatArray(dims) { 0.8f }

        /** For each sound, how well every frame up to here fits it, added up. */
        val fit = Array(sounds.size) { FloatArray(map.size + 1) }

        fun score() {
            for ((s, sums) in fit.withIndex()) {
                val m = mean[s]
                var total = 0f
                for (t in 0 until map.size) {
                    var d = 0f
                    for (k in 0 until dims) {
                        val x = (map.colour(t, k) - m[k]) / spread[k]
                        d += x * x
                    }
                    // Very odd moments (a crash, a shout) count for only so much.
                    total -= Trust * minOf(d, 30f)
                    if (net != null) total += NetTrust * net[s][t]
                    sums[t + 1] = total
                }
            }
        }

        /** What the sounds are really like, from where they were found (and [use] says it's them). */
        fun learn(paths: List<Path>, use: (Int) -> Boolean = { true }): Lesson {
            val sum = Array(sounds.size) { FloatArray(dims) }
            val count = FloatArray(sounds.size)
            val lengths = ArrayList<Int>()
            fun each(act: (Int, Int) -> Unit) {
                for (p in paths) {
                    var a = p.from
                    for ((i, u) in p.steps.withIndex()) {
                        for (t in a until p.ends[i]) if (use(t)) act(u.sound.ordinal, t)
                        a = p.ends[i]
                    }
                }
            }
            for (p in paths) for ((i, u) in p.steps.withIndex()) if (u.syllable) lengths += p.ends[i] - (if (i == 0) p.from else p.ends[i - 1])
            each { s, t ->
                for (k in 0 until dims) sum[s][k] += map.colour(t, k)
                count[s]++
            }
            for (s in sounds.indices) for (k in 0 until dims) mean[s][k] = (base[s][k] * hold[s] + sum[s][k]) / (hold[s] + count[s])
            val off = FloatArray(dims)
            each { s, t ->
                for (k in 0 until dims) {
                    val x = map.colour(t, k) - mean[s][k]
                    off[k] += x * x
                }
            }
            val all = count.sum().coerceAtLeast(1f)
            for (k in 0 until dims) spread[k] = sqrt(off[k] / all).coerceIn(0.35f, 1.2f)
            lengths.sort()
            return Lesson(map, labels, sum, count, if (lengths.size > 20) lengths[lengths.size / 2].toFloat().coerceIn(7f, 40f) else vowel)
        }
    }

    private val main = Ear(voice, prior, sure, net)

    /** What this song taught. */
    var lesson: Lesson? = null
        private set

    /** Every line's words, and every backing group's, as they were heard. */
    fun run(): Pair<List<List<Heard>?>, List<List<Heard>?>> {
        val steps = lines.map { stepsOf(it.words, it.pauses) }
        var paths: List<Path?> = emptyList()
        repeat(Rounds) { round ->
            main.score()
            // From the lines that repeat: how the others were sung says how each one should be.
            val alike = if (round >= AlikeFrom) alike(paths) else emptyMap()
            var free = 0
            paths = lines.mapIndexed { i, l ->
                check()
                val start = (l.startMs / F).toInt()
                val from = maxOf(free, start - 40).coerceIn(0, voice.size)
                val to = minOf((l.endMs / F).toInt(), voice.size, from + 1_600)
                place(steps[i], from, to, main.fit, start, Early, Late, voice, alike[i], l.stamps)?.also { p -> free = p.lastSung() }
            }
            val found = main.learn(paths.filterNotNull())
            vowel = found.vowel
            if (round == Rounds - 1) lesson = found
        }
        for (p in paths) if (p != null) {
            var a = p.from
            val sung = p.sung
            for ((i, u) in p.steps.withIndex()) {
                for (t in a until p.ends[i]) if (t in sung || (t > sung.first - 30 && t < sung.last + 30)) labels[t] = u.sound.ordinal.toByte()
                a = p.ends[i]
            }
        }
        return paths.map { it?.let(::heard) } to backing(paths)
    }

    private val Path.sung: IntRange
        get() {
            val a = steps.indexOfFirst { !it.rest }
            val z = steps.indexOfLast { !it.rest }
            return (if (a == 0) from else ends[a - 1]) until ends[z]
        }

    private fun Path.lastSung() = sung.last + 1

    /**
     * For lines that come back (a chorus), how long each sound took the other times. One time it's
     * drowned out by the drums, another it isn't; together they know better.
     */
    private fun alike(paths: List<Path?>): Map<Int, FloatArray> {
        val out = HashMap<Int, FloatArray>()
        for ((same, group) in lines.indices.filter { lines[it].same >= 0 && paths[it] != null }.groupBy { lines[it].same }) {
            if (same < 0 || group.size < 2) continue
            for (i in group) {
                val n = paths[i]!!.steps.size
                val others = group.filter { it != i && paths[it]!!.steps.size == n }
                if (others.isEmpty()) continue
                out[i] = FloatArray(n) { k ->
                    others.map { o -> paths[o]!!.let { p -> p.ends[k] - (if (k == 0) p.from else p.ends[k - 1]) } }.sorted().let { l ->
                        if (l.size % 2 == 1) l[l.size / 2].toFloat() else sqrt((l[l.size / 2 - 1] + 0.5f) * (l[l.size / 2] + 0.5f))
                    }
                }
            }
        }
        return out
    }

    private fun backing(leads: List<Path?>): List<List<Heard>?> {
        if (behind.isEmpty()) return emptyList()
        // Where the singer's singing, the middle says nothing about anyone else.
        val taken = BooleanArray(voice.size)
        for (p in leads) p?.sung?.forEach { if (it in taken.indices) taken[it] = true }
        val steps = behind.map { b -> stepsOf(b.words, BooleanArray(b.words.size)) }
        // Someone else's voice: like singers in general, not like this one.
        val holds = FloatArray(sounds.size) { BackPrior }
        val middle = Ear(voice, main.mean, holds)
        val wide = song.wide?.let { Ear(it, main.mean, holds) }
        var paths: List<Path?> = emptyList()
        repeat(BackRounds) { round ->
            middle.score()
            wide?.score()
            val both = Array(sounds.size) { s ->
                val m = middle.fit[s]
                val w = wide?.fit?.get(s)
                var total = 0f
                FloatArray(voice.size + 1).also { sums ->
                    for (t in taken.indices) {
                        if (!taken[t]) total += (m[t + 1] - m[t]) * (if (w != null) MiddleShare else 1f)
                        if (w != null && t < w.size - 1) total += (w[t + 1] - w[t]) * WideShare
                        sums[t + 1] = total
                    }
                }
            }
            paths = behind.mapIndexed { i, b ->
                check()
                val lead = leads[b.line]
                val line = lines[b.line]
                val heard = lead?.let(::heard)
                val before = if (heard != null) heard.getOrNull(b.after - 1) else null
                val next = heard?.getOrNull(b.after)
                val from = ((before?.startMs ?: (line.startMs - 1_500)) / F).toInt().coerceIn(0, voice.size)
                val home = ((before?.endMs ?: line.startMs) / F).toInt()
                val need = steps[i].sumOf { if (it.syllable) vowel.toDouble() * 2.2 else if (it.rest) 0.0 else 7.0 }.toInt()
                val to = minOf(
                    home + maxOf(250, need * 2),
                    ((next?.endMs?.plus(900) ?: (line.endMs + 700)) / F).toInt().coerceAtLeast(home + need),
                    voice.size,
                )
                place(steps[i], from, to, both, home, BackEarly, BackLate, song.wide ?: voice, null, null)
            }
            if (round < BackRounds - 1) {
                middle.learn(paths.filterNotNull()) { it in taken.indices && !taken[it] }
                wide?.learn(paths.filterNotNull()) { it < wide.map.size }
            }
        }
        return paths.map { it?.let(::heard) }
    }

    private fun stepsOf(words: List<List<Sound.Piece>>, pauses: BooleanArray): List<Step> {
        val out = ArrayList<Step>()
        out += Step(Sound.Rest, -1, syllable = false, first = false, rest = true)
        for ((w, pieces) in words.withIndex()) {
            for ((k, p) in pieces.withIndex()) out += Step(p.sound, w, p.syllable, k == 0, false)
            if (w < words.lastIndex) out += Step(Sound.Rest, w, false, false, true, if (pauses[w]) Pause else Gap)
        }
        out += Step(Sound.Rest, words.lastIndex, false, false, true)
        return out
    }

    /**
     * The best way through a line between frames [from] and [to]: how well its sounds fit, how likely
     * their lengths are, and a bit for starting where a start is heard. It should begin around [home].
     */
    private fun place(
        steps: List<Step>, from: Int, to: Int, fit: Array<FloatArray>, home: Int, early: Float, late: Float,
        starts: VoiceMap, usually: FloatArray?, stamps: List<Long>?,
    ): Path? {
        val w = to - from
        val n = steps.size
        if (w < steps.count { !it.rest } * 2 + 4) return null
        var before = FloatArray(w + 1) { Float.NEGATIVE_INFINITY }
        before[0] = 0f
        val back = Array(n) { ShortArray(w + 1) }
        for ((i, u) in steps.withIndex()) {
            val now = FloatArray(w + 1) { Float.NEGATIVE_INFINITY }
            val sums = fit[u.sound.ordinal]
            val b = back[i]
            if (u.rest) {
                // Skipped, or as long as it likes before and after the line. Within it, the longer the
                // less likely: or an instrumental that sounds a bit like singing would pull the last word in.
                val drag = if (u.cost > 0f) Drag else 0f
                val cost = if (usually != null && usually[i] > 4f) u.cost * 0.15f else u.cost
                var run = Float.NEGATIVE_INFINITY
                var since = 0
                for (t in 0..w) {
                    if (t > 0) run += sums[from + t] - sums[from + t - 1] - drag
                    if (before[t] > now[t]) {
                        now[t] = before[t]
                        b[t] = 0
                    }
                    if (run > now[t]) {
                        now[t] = run
                        b[t] = (t - since).toShort()
                    }
                    if (before[t] - cost > run) {
                        run = before[t] - cost
                        since = t
                    }
                }
                if (i == 0) for (t in 0..w) {
                    val off = (from + t - home) * F / 260f
                    now[t] -= off * off * (if (off > 0) late else early)
                }
            } else {
                val other = usually?.get(i)?.takeIf { it >= 2f }
                val typical = if (u.sound.vowel) (if (u.syllable) vowel else vowel * 0.6f) else if (u.sound == Sound.Stop || u.sound == Sound.Tap) 5f else 7f
                val usual = other ?: typical
                val least = if (u.sound.vowel) 3 else 2
                val most = if (u.sound.vowel) 260 else if (u.sound == Sound.Nasal || u.sound == Sound.Glide) 60 else 26
                val cost = FloatArray(most + 1) { d ->
                    if (d < least) 0f else {
                        val r = ln(d / usual)
                        (if (other != null) Alike else if (u.sound.vowel) (if (r > 0) Held else Brisk) else Steady) * r * r
                    }
                }
                val bonus = if (u.first) First else if (u.syllable) Beat else 0f
                val stamp = if (u.first) stamps?.getOrNull(u.word) else null
                val gain = FloatArray(w + 1) { a ->
                    var g = if (bonus > 0f) bonus * (peak(starts, from + a) - 0.25f) else 0f
                    if (stamp != null) ((from + a) * F - stamp).let { off -> g -= off * off / 6_400f }
                    g
                }
                for (t in least..w) {
                    var top = Float.NEGATIVE_INFINITY
                    var at = 0
                    val end = sums[from + t]
                    for (d in least..minOf(most, t)) {
                        val a = t - d
                        val s = before[a] - sums[from + a] - cost[d] + gain[a]
                        if (s > top) {
                            top = s
                            at = d
                        }
                    }
                    now[t] = top + end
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
        return Path(from + t, steps, ends)
    }

    private fun peak(m: VoiceMap, t: Int) = maxOf(m.onset(t), 0.8f * m.onset(t - 1), 0.8f * m.onset(t + 1))

    private fun heard(p: Path): List<Heard> {
        val out = ArrayList<Heard>()
        var a = p.from
        var word = -1
        var start = 0
        var end = 0
        val beats = ArrayList<Long>()
        fun close() {
            // The first syllable starts with the word.
            if (word >= 0) out += Heard(start * F, end * F, beats.drop(1).filter { it > start * F && it < end * F })
            beats.clear()
        }
        for ((i, u) in p.steps.withIndex()) {
            val z = p.ends[i]
            if (!u.rest) {
                if (u.first) {
                    close()
                    word = u.word
                    start = a
                }
                if (u.syllable) beats += a * F
                end = z
            }
            a = z
        }
        close()
        return out
    }

    companion object {
        private const val F = VoiceMap.FrameMs

        /** How many times over it listens and learns, and how much each frame's fit counts. */
        private const val Rounds = 6
        private const val Trust = 0.03f

        /** How much what [SoundNet] thinks counts: enough to help, not enough to overrule the song itself. */
        private const val NetTrust = 0.03f

        /** How strongly it holds on to what sounds should be like, in frames. */
        private const val Prior = 900f

        /** What it costs for a vowel to be longer or shorter than usual, and for another sound to be either. */
        private const val Held = 0.63f
        private const val Brisk = 1.66f
        private const val Steady = 3.1f

        /** What a rest between words costs, where one's to be expected and where it isn't. */
        private const val Pause = 0.66f
        private const val Gap = 9.7f

        /** What every frame of a rest between words costs. */
        private const val Drag = 0.05f

        /** What it's worth for a word, or a syllable, to start where a start is heard. */
        private const val First = 0.28f
        private const val Beat = 1.27f

        /** What it costs for a line to start later or earlier than its lyrics say. */
        private const val Late = 0.3f
        private const val Early = 0.16f

        /** What it costs to sing a line unlike the other times it comes up, and from which round that counts. */
        private const val Alike = 1.2f
        private const val AlikeFrom = 3

        /** The same for backing vocals, and how much the middle and the sides of the sound say about them. */
        private const val BackRounds = 3
        private const val BackPrior = 300f
        private const val MiddleShare = 0.4f
        private const val WideShare = 0.8f
        private const val BackLate = 0.1f
        private const val BackEarly = 0.1f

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
