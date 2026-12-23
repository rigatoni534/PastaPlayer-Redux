package com.rigatoni534.pastaplayer.lyrics

/** When one word of a line is sung: characters [from] until [to] of the line's text. */
data class WordTiming(
    val from: Int,
    val to: Int,
    val startMs: Long,
    val endMs: Long,
    /** When each of its syllables after the first starts, if that was heard. */
    val beats: List<Long> = emptyList(),
) {
    /** Held longer than its length explains: the singer is holding the note. */
    val held: Boolean get() = endMs - startMs > 650

    fun progress(now: Long): Float {
        if (endMs <= startMs) return if (now >= startMs) 1f else 0f
        if (beats.isEmpty() || now <= startMs || now >= endMs) return ((now - startMs).toFloat() / (endMs - startMs)).coerceIn(0f, 1f)
        // Syllable by syllable, each an equal part of the word.
        var k = 0
        while (k < beats.size && beats[k] <= now) k++
        val a = if (k == 0) startMs else beats[k - 1]
        val b = if (k == beats.size) endMs else beats[k]
        return (k + (now - a).toFloat() / (b - a).coerceAtLeast(1)) / (beats.size + 1)
    }
}

/**
 * Carbonara-Sync's timing: works out when each word is sung.
 *
 * Most synced lyrics only say when a line starts. How long a word takes to sing follows its
 * syllables more than its letters, so each word gets a weight from both (with a breath after
 * commas and full stops, and a longer last word, which singers tend to hold). The song itself says
 * how fast it's sung: the usual time per unit of weight across its lines is its pace. A line then
 * takes about as long as its words need at that pace, instead of stretching to the next line, so a
 * short line before a long gap finishes when the singer does.
 *
 * When the song's been listened to, [heard] says where the words really are. Then every word goes where it's heard, notes are held for as long as the singer holds them,
 * lines start when the singing does, and lyrics that run early or late all through are put right.
 *
 * Lyrics that already time each word keep their times; only how long each word stays lit is worked
 * out, so the last word before a pause doesn't crawl.
 */
class CarbonaraSync(val lines: List<LyricLine>, val heard: Performance? = null, private val endOf: (Int) -> Long) {
    /** Milliseconds per unit of weight in this song. */
    val pace: Float = run {
        val rates = lines.indices.mapNotNull { i ->
            val line = lines[i]
            if (line.isBreak || line.isNote || line.words.isNotEmpty()) return@mapNotNull null
            // When the last line ends is mostly a guess, so it doesn't count.
            if (i == lines.lastIndex && line.endMs == null) return@mapNotNull null
            val weight = words(line.text).sumOf { it.weight.toDouble() }.toFloat()
            val span = endOf(i) - line.startMs
            if (weight <= 0f || span <= 0) null else span / weight
        }.sorted()
        // Lines followed by a gap look slow, so the pace sits a little under the middle.
        (if (rates.isEmpty()) DefaultPace else rates[(rates.size * 0.4f).toInt()]).coerceIn(90f, 420f)
    }

    private val timed = arrayOfNulls<List<WordTiming>>(lines.size)

    /** Lines found by ear start when their first word does. */
    private val starts = LongArray(lines.size) { lines[it].startMs }

    init {
        if (heard != null) place(heard)
    }

    /** When line [index] starts. */
    fun startOf(index: Int): Long = starts[index]

    private fun place(p: Performance) {
        val at = lines.indices.filter { byEar(lines[it]) }
        for ((n, i) in at.withIndex()) {
            starts[i] = lines[i].startMs + p.shiftMs
            val found = p.lines.getOrNull(n) ?: continue
            val words = words(lines[i].text)
            if (found.size != words.size) continue
            timed[i] = words.mapIndexed { k, w -> WordTiming(w.from, w.to, found[k].startMs, found[k].endMs, found[k].beats) }
            starts[i] = found.first().startMs
        }
        for (i in 1 until lines.size) if (lines[i].isBreak && at.isNotEmpty()) {
            // The band plays on from when the last word's really over.
            starts[i] = maxOf(lines[i].startMs + p.shiftMs, timed[i - 1]?.last()?.endMs ?: 0)
        }
        // Still in order, whatever happened.
        for (i in 1 until starts.size) if (starts[i] <= starts[i - 1]) starts[i] = starts[i - 1] + 1
    }

    fun words(index: Int): List<WordTiming> = timed[index] ?: work(index).also { timed[index] = it }

    /** When the last word of line [index] is done. */
    fun sungUntil(index: Int): Long = words(index).lastOrNull()?.endMs ?: endOf(index)

    private fun work(index: Int): List<WordTiming> {
        val line = lines[index]
        val end = endOf(index)
        if (line.isBreak) return emptyList()
        // A music note fills slowly over the whole of its stretch.
        if (line.isNote) return listOf(WordTiming(0, line.text.length, line.startMs, end))
        if (line.words.isNotEmpty()) stamped(line, end)?.let { return it }
        val words = words(line.text)
        if (words.isEmpty()) return emptyList()
        val total = words.sumOf { it.weight.toDouble() }.toFloat()
        val space = (end - line.startMs).coerceAtLeast(1)
        // As long as the words need, up to nearly all the time there is.
        val span = minOf(space * 0.94f, total * pace * 1.12f).coerceAtLeast(minOf(space.toFloat(), 260f))
        var at = line.startMs.toFloat()
        return words.map { w ->
            val whole = span * w.weight / total
            val sung = whole * w.sung / w.weight
            WordTiming(w.from, w.to, at.toLong(), (at + sung).toLong()).also { at += whole }
        }
    }

    /** Word times from the lyrics themselves, matched up with the line's text. */
    private fun stamped(line: LyricLine, end: Long): List<WordTiming>? {
        val joined = line.words.joinToString("") { it.text }
        val lead = joined.length - joined.trimStart().length
        var at = -lead
        val out = ArrayList<WordTiming>()
        for ((i, w) in line.words.withIndex()) {
            val from = at + (w.text.length - w.text.trimStart().length)
            val to = at + w.text.trimEnd().length
            at += w.text.length
            if (to <= from) continue
            if (from < 0 || to > line.text.length) return null
            val next = line.words.getOrNull(i + 1)?.startMs ?: end
            val natural = words(w.text).sumOf { it.weight.toDouble() }.toFloat() * pace
            // Up to three times its natural length: a held note, not a pause.
            val stop = minOf(next, w.startMs + (natural * 3f).toLong().coerceAtLeast(180L))
            out += WordTiming(from, to, w.startMs, maxOf(stop, w.startMs + 1))
        }
        return out.takeIf { it.isNotEmpty() }
    }

    internal class Word(val from: Int, val to: Int, val sung: Float, val pause: Float, val syllables: Int) {
        val weight get() = sung + pause
    }

    companion object {
        const val DefaultPace = 210f

        /** Whether the line's words can be found by ear: there are some, and they aren't timed already. */
        internal fun byEar(line: LyricLine) = !line.isBreak && !line.isNote && line.words.isEmpty() && line.text.any { it.isLetterOrDigit() }

        /** Finds [lines]' words in [voice]. Takes a while; [check] is called along the way, to stop it. */
        fun listen(lines: List<LyricLine>, voice: VoiceMap, endOf: (Int) -> Long, check: () -> Unit = {}): Performance {
            val at = lines.indices.filter { byEar(lines[it]) }
            val shift = VoiceFit.shift(voice, at.map { lines[it].startMs })
            val sought = at.map { i ->
                val words = words(lines[i].text)
                Sought(
                    words.map { Sound.of(lines[i].text.substring(it.from, it.to), it.syllables) },
                    BooleanArray(words.size) { words[it].pause > 0.1f },
                    lines[i].startMs + shift,
                    endOf(i) + shift + 150,
                )
            }
            return Performance(VoiceFit(voice, sought, check).run(), shift, voice.levels())
        }

        /** The words of a line with how long each takes to sing, relative to one another. */
        internal fun words(text: String): List<Word> {
            val spans = ArrayList<IntRange>()
            var i = 0
            while (i < text.length) {
                if (text[i].isWhitespace()) { i++; continue }
                val start = i
                // Chinese, Japanese and the like don't put spaces between words: go character by character.
                if (isIdeograph(text[i])) i++
                else while (i < text.length && !text[i].isWhitespace() && !isIdeograph(text[i])) i++
                // Closing punctuation stays with the word before it.
                while (i < text.length && isIdeograph(text[i - 1]) && !text[i].isLetterOrDigit() && !text[i].isWhitespace()) i++
                spans += start until i
            }
            return spans.mapIndexed { n, r ->
                val w = text.substring(r)
                val letters = w.count { it.isLetterOrDigit() }
                var sung = (syllables(w) * 0.8f + letters * 0.07f).coerceAtLeast(0.35f)
                if (n == spans.lastIndex) sung *= 1.35f
                val pause = when (w.trimEnd(')', '"', '\'', '”', '’').lastOrNull()) {
                    ',', ';', '、', '，' -> 0.45f
                    '.', '!', '?', '…', '。', '！', '？', '-', '–', '—' -> 0.7f
                    else -> 0.06f
                }
                Word(r.first, r.last + 1, sung, if (n == spans.lastIndex) 0f else pause, syllables(w).coerceAtLeast(1))
            }
        }

        private fun isIdeograph(c: Char) =
            c in '\u3040'..'\u30FF' || c in '\u3400'..'\u9FFF' || c in '\uAC00'..'\uD7AF'

        private const val Vowels = "aeiouyàáâãäåæèéêëìíîïòóôõöøœùúûüýÿ"

        /** About how many syllables a word has: its groups of vowels, without a silent final e. */
        fun syllables(word: String): Int {
            val w = word.lowercase().filter { it.isLetterOrDigit() }
            if (w.isEmpty()) return 0
            if (w.any(::isIdeograph)) return w.length
            if (w.all { it.isDigit() }) return w.length
            var n = 0
            var inVowel = false
            for (c in w) {
                val v = c in Vowels
                if (v && !inVowel) n++
                inVowel = v
            }
            if (n > 1 && w.endsWith("e") && !w.endsWith("le") && !w.endsWith("ee")) n--
            // "asked", "called": the e is silent (but not in "wanted", "needed").
            if (n > 1 && w.endsWith("ed") && w.length > 3 && w[w.length - 3] !in "td") n--
            // Other alphabets (Cyrillic, Arabic, Hindi…): go by length.
            return if (n == 0) (w.length + 2) / 3 else n
        }
    }
}
