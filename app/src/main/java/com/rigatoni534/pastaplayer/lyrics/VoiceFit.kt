package com.rigatoni534.pastaplayer.lyrics

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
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
 * Finds the words of a song in it, by their sounds. [SoundNet] says how much every moment sounds like
 * every sound; this lays all the lyrics' sounds, in order, over the whole song at once, in the way
 * that explains the most of it. So a line that's stamped wrong is kept in its place by its neighbours,
 * and words never go where another line's are. Any sound can be held if the singer holds it, and some
 * can be swallowed.
 *
 * It goes over the song twice. The first time it looks far around every line's own time, hardly minding
 * how far off that is; the second time it knows how fast every line's sung, how lines that come
 * back were sung the other times, and where the lyrics' own times run ahead or behind. It trusts
 * the lyrics' own times less than it did, so a wrong time can give way to where the singing is heard.
 *
 * Lines sung on vowels alone ("aw ah aw") are then aligned again on their own, so held notes can be long
 * without moving any other line.
 *
 * Backing vocals are looked for after that, on their own: where the singer isn't, or spread wide
 * behind them.
 */
internal class VoiceFit(
    private val song: Hearing,
    private val lines: List<Sought>,
    private val behind: List<Behind> = emptyList(),
    private val verdict: SoundNet.Verdict = SoundNet.taught.taughtVerdict,
    private val net: SoundNet = SoundNet.taught,
    private val check: () -> Unit = {},
) {
    private val voice = song.voice

    /** Where every step of a line ends; the first starts at [from]. */
    private class Path(val from: Int, val steps: List<Step>, val ends: IntArray) {
        fun start(i: Int) = if (i == 0) from else ends[i - 1]
        val sung: IntRange get() = ends[0] until ends.last()

        /** Lets words go on for as long as something's [sung], up to the next one or [next]. */
        fun ring(sung: BooleanArray, next: Int) {
            for (i in 1 until steps.size) {
                if (steps[i].rest || i < steps.lastIndex && !steps[i + 1].rest) continue
                val to = min(if (i == steps.lastIndex) next else ends[i + 1], ends[i] + Ring)
                var off = 0
                var t = ends[i]
                while (t < to && off < 8) if (sung[t++]) off = 0 else off++
                ends[i] = max(ends[i], t - off)
            }
        }
    }

    /** One step of a line: a sound, or a rest that may be skipped. */
    private class Step(val sound: Sound, val word: Int, val first: Boolean, val rest: Boolean, val cost: Float = 0f) {
        val syllable get() = sound.vowel
    }

    /** Something to find, and where: from frame [from] until [to], starting around [home] if it can. */
    private class Item(
        val steps: List<Step>, val from: Int, val to: Int, val home: Int, val early: Float, val late: Float,
        /** How much slower than talking it's sung. */
        val slow: Float,
        /** How long each step took the other times this was sung. */
        val usually: FloatArray? = null,
        val stamps: List<Long>? = null,
        /** How much being far off [home] counts, next to usual. */
        val far: Float = 1f,
        /** A line sung on vowels alone ("aw ah aw"): any vowel fits, and held notes may be long. */
        val vocalise: Boolean = false,
        /** How long a vocalise word usually lasts here, in frames. */
        val vocUsual: Float = 0f,
    )

    /** For each sound, how well every frame up to here fits it, added up. */
    private fun sums(judged: Array<FloatArray>, counts: (Int) -> Float = { 1f }): Array<FloatArray> {
        val n = judged[0].size
        val out = Array(Sound.entries.size) { FloatArray(n + 1) }
        for (s in 0 until Sound.Real) {
            var total = 0f
            for (t in 0 until n) {
                total += judged[s][t] * Trust * counts(t)
                out[s][t + 1] = total
            }
        }
        // Words nobody here can read: vowels are whatever sounds most like one.
        val vowels = Sound.entries.filter { it.vowel && it.ordinal < Sound.Real }.map { it.ordinal }
        val others = (1 until Sound.Real) - vowels.toSet()
        for ((s, of) in listOf(Sound.Vowel to vowels, Sound.Other to others)) {
            var total = 0f
            for (t in 0 until n) {
                total += (of.maxOf { judged[it][t] } - 0.7f) * Trust * counts(t)
                out[s.ordinal][t + 1] = total
            }
        }
        return out
    }

    /** Every line's words, and every backing group's, as they were heard. */
    fun run(): Pair<List<List<Heard>?>, List<List<Heard>?>> {
        val noticed = net.listen(voice, check)
        val judged = net.judge(noticed, verdict)
        val steps = lines.map { stepsOf(it.words, it.pauses) }
        var paths: List<Path?> = emptyList()
        var first: List<Path?> = emptyList()
        var slow = guess(steps)
        val fits = sums(judged)
        val rawD2 = if (lines.size >= 4) (1 until lines.size - 1).map {
            abs((lines[it + 1].startMs - 2 * lines[it].startMs + lines[it - 1].startMs).toFloat() / F)
        }.sorted().let { it[it.size / 2] } else 0f
        repeat(Rounds) { round ->
            val alike = if (round > 0) alike(paths) else emptyMap()
            val drift = drift(paths)
            val wide = if (round == 0) Wide else 0
            val tight = if (round == 0) Loose else 1f
            val residual = if (round > 0) lines.indices.mapNotNull { i ->
                first[i]?.ends?.get(0)?.let { abs(it - ((lines[i].startMs / F).toInt() + drift[i])) }
            }.sorted() else emptyList()
            val jitter = if (residual.isEmpty()) 0f else residual[residual.size / 2].toFloat()
            val unreliable = round > 0 && jitter >= Adapt && rawD2 >= Erratic
            paths = chain(
                lines.indices.map { i ->
                    val l = lines[i]
                    val start = (l.startMs / F).toInt() + drift[i]
                    val span = (need(steps[i]) * slow[i] * Longest).toInt() + Spare
                    val seenPath = if (round > 0) first[i] else null
                    val seen = seenPath?.ends?.get(0)
                    val follow = unreliable && seen != null
                    val home = if (follow) seen else start
                    var from = start - Before - wide
                    var to = min((l.endMs / F).toInt() + After + drift[i].coerceAtLeast(0), start + span) + wide
                    if (seen != null && abs(seen - start) >= Extend && unreliable) {
                        from = min(from, seen - Before)
                        to = max(to, seen + span)
                    }
                    if (follow) {
                        from = min(from, seen - Before)
                        to = max(to, seenPath.ends.last() + After)
                    }
                    Item(
                        steps[i], from, to,
                        home, Early * tight, Late * tight, slow[i], alike[i], l.stamps, if (round == 0) FarLoose else 1f,
                    )
                },
                fits, voice,
            )
            slow = paces(paths, slow)
            if (round == 0) first = paths
        }
        paths = redoVocalise(paths, steps, fits)
        val labels = labels(paths)
        val (some, theirs) = net.some(noticed, labels, 6_000, 534)
        lesson = Lesson(some, theirs, verdict.agrees(some, theirs))
        // Held notes ring on into what would be a rest, for as long as there's singing.
        val sung = BooleanArray(voice.size) { net.sung(judged, it) }
        for (i in paths.indices) paths[i]?.ring(sung, (i + 1 until paths.size).firstNotNullOfOrNull { paths[it] }?.sung?.first ?: voice.size)
        return paths.map { it?.let(::heard) } to backing(paths, judged)
    }

    /** What this song taught. */
    var lesson: Lesson? = null
        private set

    /** Which sound every frame was: -1 away from the lines. */
    private fun labels(paths: List<Path?>): ByteArray {
        val out = ByteArray(voice.size) { -1 }
        for (p in paths) if (p != null) {
            // All of the rest before it, too: it has to go on knowing what nobody singing sounds like.
            for (t in p.from until p.ends[0]) out[t] = 0
            for (i in 1 until p.steps.size) if (p.steps[i].sound.ordinal < Sound.Real) for (t in p.ends[i - 1] until p.ends[i]) out[t] = p.steps[i].sound.ordinal.toByte()
        }
        return out
    }

    /**
     * How far off the lyrics' own times are around every line, in frames, going by where the lines
     * around it were found. Whoever stamped them was late for a verse, or early, more than for a line.
     */
    private fun drift(paths: List<Path?>): IntArray {
        val off = paths.mapIndexed { i, p -> p?.let { it.ends[0] - (lines[i].startMs / F).toInt() } }
        return IntArray(lines.size) { i ->
            val around = (max(0, i - Near)..min(lines.lastIndex, i + Near)).filter { off.getOrNull(it) != null }
            val near = around.map { off[it]!! }.sorted()
            if (near.size <= Near) return@IntArray 0
            val middle = near[near.size / 2]
            // A line can end up somewhere wrong by itself, but not most of them equally far off.
            if (abs(middle) > Believed && around.count { abs(off[it]!! - middle) < Agrees * (1 + abs(it - i)) } <= near.size / 2) 0 else middle
        }
    }

    /** How long a line's sounds take when they're said, in frames. */
    private fun need(steps: List<Step>) = steps.sumOf { if (it.rest) 0 else it.sound.usual }.coerceAtLeast(1)

    /** How slow lines seem, by the time there is for them. One before a long break isn't any slower than the others. */
    private fun guess(steps: List<List<Step>>): FloatArray {
        val each = lines.indices.map { (lines[it].endMs - lines[it].startMs) / F * 0.75f / need(steps[it]) }
        val usual = each.sorted().getOrElse(each.size / 2) { 1f }
        return FloatArray(each.size) { min(each[it], usual * 1.25f).coerceIn(0.6f, 2f) }
    }

    /** How slow each line was sung, as far as its vowels tell; short lines go by the whole song too. */
    private fun paces(paths: List<Path?>, last: FloatArray): FloatArray {
        val each = paths.map { p ->
            p?.steps?.indices?.filter { p.steps[it].syllable }?.map { i -> ln(max(p.ends[i] - p.start(i), 1).toFloat() / p.steps[i].sound.usual) }.orEmpty()
        }
        val all = each.flatten().sorted()
        if (all.size < 10) return last
        val usual = all[all.size / 2]
        return FloatArray(paths.size) { i ->
            val s = each[i].sorted()
            if (s.isEmpty()) exp(usual) else exp((s[s.size / 2] * s.size + usual * 6) / (s.size + 6)).coerceIn(0.5f, Slowcap)
        }
    }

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
                    others.map { o -> paths[o]!!.let { p -> p.ends[k] - p.start(k) } }.sorted().let { l ->
                        if (l.size % 2 == 1) l[l.size / 2].toFloat() else sqrt((l[l.size / 2 - 1] + 0.5f) * (l[l.size / 2] + 0.5f))
                    }
                }
            }
        }
        return out
    }

    private fun backing(leads: List<Path?>, judged: Array<FloatArray>): List<List<Heard>?> {
        if (behind.isEmpty()) return emptyList()
        // Where the singer's singing, the middle says nothing about anyone else.
        val taken = BooleanArray(voice.size)
        for (p in leads) p?.sung?.forEach { if (it in taken.indices) taken[it] = true }
        val wide = song.wide
        val middle = sums(judged) { if (taken[it]) 0f else if (wide != null) MiddleShare else 1f }
        val both = if (wide == null) middle else {
            val sides = sums(net.judge(net.listen(wide, check), verdict)) { WideShare }
            Array(middle.size) { s -> FloatArray(voice.size + 1) { middle[s][it] + sides[s][it] } }
        }
        return behind.map { b ->
            check()
            val line = lines[b.line]
            val heard = leads[b.line]?.let(::heard)
            val before = heard?.getOrNull(b.after - 1)
            val next = heard?.getOrNull(b.after)
            val steps = stepsOf(b.words, BooleanArray(b.words.size))
            val from = ((before?.startMs ?: (line.startMs - 1_500)) / F).toInt()
            val home = ((before?.endMs ?: line.startMs) / F).toInt()
            val need = steps.sumOf { if (it.rest) 0 else it.sound.usual } * 2
            val to = min(home + max(250, need * 2), max(((next?.endMs?.plus(900) ?: (line.endMs + 700)) / F).toInt(), home + need))
            chain(listOf(Item(steps, from, to, home, BackEarly, BackLate, 1.2f)), both, wide ?: voice)[0]?.let(::heard)
        }
    }

    /** Re-aligns lines sung on vowels alone, apart from the rest of the song, so held notes can be long. */
    private fun redoVocalise(paths: List<Path?>, steps: List<List<Step>>, fits: Array<FloatArray>): List<Path?> {
        val voc = steps.map { st ->
            val sung = st.filter { !it.rest }
            sung.count { it.first } >= 2 && sung.all { it.sound.vowel }
        }
        if (voc.none { it }) return paths
        val vowels = Sound.entries.filter { it.vowel && it.ordinal < Sound.Real }.map { it.ordinal }
        val vowelFit = fits[Sound.Vowel.ordinal]
        val vFits = Array(Sound.entries.size) { s -> if (s in vowels) vowelFit else fits[s] }
        val out = paths.toMutableList()
        var i = 0
        while (i < lines.size) {
            if (!voc[i] || paths[i] == null) { i++; continue }
            var j = i
            while (j + 1 < lines.size && voc[j + 1] && paths[j + 1] != null) j++
            val prevEnd = (0 until i).mapNotNull { paths[it] }.lastOrNull()?.ends?.last() ?: 0
            val nextStart = (j + 1 until lines.size).firstNotNullOfOrNull { k -> paths[k]?.ends?.get(0) } ?: voice.size
            val items = (i..j).map { k ->
                val l = lines[k]
                val base = paths[k]!!
                val start = (l.startMs / F).toInt()
                val end = (l.endMs / F).toInt()
                val words = steps[k].count { it.first }
                val usual = ((end - start) * VocFactor / max(1, words)).coerceIn(15f, 500f)
                Item(
                    steps[k], max(prevEnd, start - Before), min(nextStart, end + After), base.ends[0],
                    Early, Late, 1f, null, l.stamps, 1f, vocalise = true, vocUsual = usual,
                )
            }
            val redone = chain(items, vFits, voice)
            for (k in i..j) if (redone[k - i] != null) out[k] = redone[k - i]
            i = j + 1
        }
        return out
    }

    private fun stepsOf(words: List<List<Sound.Piece>>, pauses: BooleanArray): List<Step> {
        val out = ArrayList<Step>()
        out += Step(Sound.Rest, -1, first = false, rest = true)
        for ((w, pieces) in words.withIndex()) {
            for ((k, p) in pieces.withIndex()) out += Step(p.sound, w, k == 0, false)
            if (w < words.lastIndex) out += Step(Sound.Rest, w, false, true, if (pauses[w]) Pause else Gap)
        }
        return out
    }

    /**
     * The best way through all [items], one after another: how well their sounds fit, how likely
     * their lengths are, and a bit for starting where a start is heard. Every one of them starts with
     * a rest, as long as it likes. One that there's no room for is left out (null).
     */
    private fun chain(items: List<Item>, fit: Array<FloatArray>, starts: VoiceMap): List<Path?> {
        class Laid(val item: Item, val from: Int, val width: Int, val back: Array<ShortArray>, val entry: IntArray)

        val rest = fit[0]
        val size = rest.size - 1
        val laid = arrayOfNulls<Laid>(items.size)
        // The best score of everything so far having been sung by each frame from doneAt on.
        var done = floatArrayOf(0f)
        var doneAt = 0
        var last = -1
        val before = IntArray(items.size) { -1 }
        var floor = 0
        for ((n, item) in items.withIndex()) {
            check()
            val count = item.steps.size
            val least = item.steps.sumOf { if (it.rest || it.sound.shy) 0 else least(it.sound) }
            val from = item.from.coerceIn(floor, size)
            val to = item.to.coerceIn(from, min(size, from + 3_000))
            val w = to - from
            if (w < least + 4 || doneAt >= to) continue
            // What came before, up to the start of this one's stretch, and then from moment to moment.
            val entry = IntArray(w + 1) { from + it }
            var now = FloatArray(w + 1) { Float.NEGATIVE_INFINITY }
            for (i in done.indices) {
                val t = doneAt + i
                val at = max(t, from)
                if (at > to || done[i] == Float.NEGATIVE_INFINITY) continue
                val s = done[i] + rest[at] - rest[t]
                if (s > now[at - from]) {
                    now[at - from] = s
                    entry[at - from] = t
                }
            }
            val back = Array(count) { ShortArray(w + 1) }
            for ((i, u) in item.steps.withIndex()) {
                val was = now
                now = FloatArray(w + 1) { Float.NEGATIVE_INFINITY }
                val sums = fit[u.sound.ordinal]
                if (u.rest) pause(item, i, was, now, sums, back[i], from, w)
                else sing(item, i, was, now, sums, back[i], from, w, starts, rest)
            }
            if (now.all { it == Float.NEGATIVE_INFINITY }) continue
            laid[n] = Laid(item, from, w, back, entry)
            before[n] = last
            last = n
            done = now
            doneAt = from
            floor = from
        }
        val out = arrayOfNulls<Path>(items.size)
        if (last < 0) return out.asList()
        // The end that's best with nothing sung after it, and back from there.
        var t = doneAt + done.indices.maxBy { done[it] + rest[size] - rest[doneAt + it] }
        while (last >= 0) {
            val l = laid[last]!!
            var at = t - l.from
            val ends = IntArray(l.item.steps.size)
            for (i in ends.indices.reversed()) {
                ends[i] = l.from + at
                at -= l.back[i][at]
            }
            out[last] = Path(l.from + at, l.item.steps, ends)
            t = l.entry[at]
            last = before[last]
        }
        return out.asList()
    }

    /** A rest: skipped, or as long as it likes before a line. Within one, the longer the less likely. */
    private fun pause(item: Item, i: Int, was: FloatArray, now: FloatArray, sums: FloatArray, back: ShortArray, from: Int, w: Int) {
        val u = item.steps[i]
        val lead = i == 0
        val other = item.usually?.get(i)
        val cost = if (other != null && other > 4f) u.cost * 0.15f else u.cost
        var run = Float.NEGATIVE_INFINITY
        var since = 0
        for (t in 0..w) {
            if (t > 0) run += sums[from + t] - sums[from + t - 1]
            if (was[t] > now[t]) {
                now[t] = was[t]
                back[t] = 0
            }
            if (run > now[t]) {
                now[t] = run
                back[t] = (t - since).toShort()
            }
            if (was[t] - cost > run) {
                run = was[t] - cost
                since = t
            }
        }
        if (lead) for (t in 0..w) {
            val off = (from + t - item.home) * F / 260f
            // Far off is far off: a stamp that's wrong altogether shouldn't drag the words along.
            now[t] -= min(off * off * (if (off > 0) item.late else item.early), (abs(off) * 1.2f + 4f) * item.far)
        }
    }

    private fun least(s: Sound) = if (s.vowel) 3 else 2

    private fun sing(item: Item, i: Int, was: FloatArray, now: FloatArray, sums: FloatArray, back: ShortArray, from: Int, w: Int, starts: VoiceMap, rest: FloatArray) {
        val u = item.steps[i]
        val sound = u.sound
        val other = item.usually?.get(i)?.takeIf { it >= 2f }
        val voc = item.vocalise && sound.vowel
        val usual = if (voc) item.vocUsual.coerceAtLeast(1f) else if (sound.vowel) sound.usual * item.slow else sound.usual * sqrt(item.slow).coerceAtMost(1.15f)
        val least = least(sound)
        val most = if (voc) 500 else if (sound.vowel) 300 else if (sound in Hummed) 70 else 30
        val held = if (voc) VocHeld else Held
        val cost = FloatArray(most + 1) { d ->
            if (d < least) 0f else {
                val r = ln(d / usual)
                val own = r * r * (if (sound.vowel) (if (r > 0) held else Brisk) else Steady)
                if (other == null) own else ln(d / other).let { a -> min(own, own * 0.3f + Alike * a * a) }
            }
        }
        // As it sounds when it's swallowed.
        if (sound.shy && !u.first) for (t in 0..w) {
            now[t] = was[t] - Swallowed
            back[t] = 0
        }
        val afterPause = i > 0 && item.steps[i - 1].rest && item.steps[i - 1].cost == Pause
        // After a comma, the next line often starts softly: penalize its onset and reward quiet.
        val firstBonus = if (afterPause) First * AfterCommaFirst else First
        val bonus = if (u.first) firstBonus else if (u.syllable) Beat else 0f
        val stamp = if (u.first) item.stamps?.getOrNull(u.word) else null
        val gain = FloatArray(w + 1) { a ->
            var g = if (bonus != 0f) bonus * (peak(starts, from + a) - 0.25f) else 0f
            if (afterPause) g += AfterCommaLevel * levelAt(starts, from + a)
            if (stamp != null) ((from + a) * F - stamp).let { off -> g -= off * off / 6_400f }
            was[a] - sums[from + a] + g
        }
        for (t in least..w) {
            var top = Float.NEGATIVE_INFINITY
            var at = 0
            for (d in least..min(most, t)) {
                val s = gain[t - d] - cost[d]
                if (s > top) {
                    top = s
                    at = d
                }
            }
            top += sums[from + t]
            if (top > now[t]) {
                now[t] = top
                back[t] = at.toShort()
            }
        }
    }

    private fun peak(m: VoiceMap, t: Int) = max(m.onset(t), 0.8f * max(m.onset(t - 1), m.onset(t + 1)))

    /** Average vocal level around [t], over a window of [LevelReach] frames on each side. */
    private fun levelAt(m: VoiceMap, t: Int): Float {
        var s = 0f
        for (d in -LevelReach..LevelReach) s += m.level(t + d)
        return s / (2 * LevelReach + 1)
    }

    private fun heard(p: Path): List<Heard> {
        val out = ArrayList<Heard>()
        var word = -1
        var start = 0
        var shift = 0L
        var end = 0
        val beats = ArrayList<Long>()
        fun close() {
            // The first syllable starts with the word.
            if (word >= 0) out += Heard(start * F + shift, end * F, beats.drop(1).filter { it > start * F && it < end * F })
            beats.clear()
        }
        for ((i, u) in p.steps.withIndex()) {
            if (u.rest) continue
            if (u.first) {
                close()
                word = u.word
                start = p.start(i)
                shift = 0L
                if (i > 0 && p.steps[i - 1].rest && p.steps[i - 1].cost == Pause) {
                    val lm = levelAt(voice, start - 1)
                    val l0 = levelAt(voice, start)
                    val lp = levelAt(voice, start + 1)
                    val den = lm - 2 * l0 + lp
                    val delta = if (den > 1e-5f) (0.5f * (lm - lp) / den).coerceIn(-1f, 1f) else 0f
                    shift = (SubframeShare * delta * F).toLong()
                }
            }
            if (u.syllable) beats += p.start(i) * F
            end = p.ends[i]
        }
        close()
        return out
    }

    companion object {
        private const val F = VoiceMap.FrameMs
        private val Hummed = setOf(Sound.M, Sound.N, Sound.NG, Sound.L, Sound.R, Sound.W, Sound.Y, Sound.V)

        /**
         * How many times over it listens, and how much each frame's fit counts. Not much: moments next to
         * each other are misheard together, so ten frames in a row aren't ten times as sure as one.
         */
        private const val Rounds = 2
        private const val Trust = 0.026f
        private const val LevelReach = 4
        private const val AfterCommaFirst = -0.5f
        private const val AfterCommaLevel = -0.4f
        private const val SubframeShare = 0.3f
        private const val Slowcap = 2.6f

        /** How far around a line's own time its words can be, in frames. */
        private const val Before = 200
        private const val After = 120

        /** How many times over its usual length a line can take, and how much more than that. */
        private const val Longest = 1.4f
        private const val Spare = 200

        /** What it costs for a vowel to be longer or shorter than usual, and for another sound to be either. */
        private const val Held = 2.2f
        private const val Brisk = 0.475f
        private const val Steady = 1f

        /** What it costs for a sound to be left out, if that's likely at all. */
        private const val Swallowed = 0.3f

        /** How much longer than was found a note can ring on. */
        private const val Ring = 300

        /** What a rest between words costs, where one's to be expected (that's worth something, rather) and where it isn't. */
        private const val Pause = -1.5f
        private const val Gap = 1.5f

        /** What it's worth for a word, or a syllable, to start where a start is heard. */
        private const val First = 1.5f
        private const val Beat = 0.8f

        /** How many lines before and after one tell how far off its time is. */
        private const val Near = 2

        /**
         * How far a line may move from its first finding, and when stamps are too jittery to trust: the
         * median gap from its first finding and the median second difference of its stamped times.
         */
        private const val Extend = 45f
        private const val Adapt = 31f
        private const val Erratic = 190f

        /** How long a vocalise word usually lasts, and what it costs for a vowel to be held there. */
        private const val VocFactor = 0.75f
        private const val VocHeld = 0.4f

        /** How much it cares about the lyrics' times before it knows that. */
        private const val Loose = 0.05f
        private const val FarLoose = 0.12f

        /** How much further around a line it looks then, in frames: some lyrics are seconds off. */
        private const val Wide = 400

        /**
         * How far off lyrics can be without most of the lines nearby agreeing on it, and how closely they have
         * to, in frames. That's for the line itself; the times can run off a bit more with every line between.
         */
        private const val Believed = 100
        private const val Agrees = 80

        /**
         * What it costs for a line to start later or earlier than its lyrics say, or than its neighbours
         * suggest. Less than what the sound says: a wrong time gives way to where the singing is heard.
         */
        private const val Late = 0.2f
        private const val Early = 0.2f

        /** What it costs to sing a line unlike the other times it comes up. */
        private const val Alike = 4f

        /** The same for backing vocals, and how much the middle and the sides of the sound say about them. */
        private const val MiddleShare = 1.2f
        private const val WideShare = 2f
        private const val BackLate = 0.05f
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
