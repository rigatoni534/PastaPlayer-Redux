package com.rigatoni534.pastaplayer.lyrics

/** One word of a line, for lyrics that time each word (enhanced LRC). */
data class LyricWord(val startMs: Long, val text: String)

/**
 * One line of lyrics. [startMs] is when it begins (0 for unsynced lyrics). A blank [text] marks a
 * break: a gap or an instrumental part.
 */
data class LyricLine(
    val startMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    /** When it ends, if that's before the next line and too short a gap to show as a break. */
    val endMs: Long? = null,
    /** Sung by the other singer of a duet. */
    val second: Boolean = false,
) {
    val isBreak: Boolean get() = text.isBlank()
}

/**
 * Which of the lines belong to the chorus: a run of two or more lines that comes back later in the
 * song. (A single line that repeats could be anything.)
 */
fun chorus(lines: List<LyricLine>): BooleanArray {
    val out = BooleanArray(lines.size)
    val at = lines.indices.filter { !lines[it].isBreak }
    val text = at.map { i -> lines[i].text.lowercase().replace(Regex("""\([^)]*\)"""), "").filter { it.isLetterOrDigit() || it == ' ' }.trim().replace(Regex(" +"), " ") }
    for (a in text.indices) for (b in a + 2 until text.size) {
        // Only from where a run begins.
        if (text[a].isEmpty() || text[a] != text[b] || (a > 0 && text[a - 1] == text[b - 1])) continue
        var n = 0
        while (b + n < text.size && a + n < b && text[a + n] == text[b + n]) n++
        // Not just "oh, oh" twice.
        if (n < 2 || (0 until n).flatMap { text[a + it].split(' ') }.distinct().size < 5) continue
        for (k in 0 until n) {
            out[at[a + k]] = true
            out[at[b + k]] = true
        }
    }
    return out
}

/** Where a song's lyrics came from. */
enum class LyricsSource(val label: String) {
    Embedded("From the song file"),
    Sidecar("From a .lrc file"),
    Folder("From your lyrics folder"),
    Online("From LRCLIB"),
}

data class Lyrics(
    val lines: List<LyricLine>,
    val synced: Boolean,
    val source: LyricsSource,
    /** When the last line ends, if the lyrics say (a blank last timestamp). */
    val endMs: Long? = null,
) {
    /** The line playing at [positionMs], or -1 before the first one. */
    fun indexAt(positionMs: Long): Int {
        if (!synced) return -1
        var lo = 0
        var hi = lines.lastIndex
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].startMs <= positionMs) {
                found = mid
                lo = mid + 1
            } else hi = mid - 1
        }
        return found
    }

    /** When line [index] ends: the next line's start, or a few seconds on for the last one. */
    fun endOf(index: Int, durationMs: Long): Long =
        lines[index].endMs
            ?: lines.getOrNull(index + 1)?.startMs
            ?: endMs?.takeIf { it > lines[index].startMs }
            ?: maxOf(lines[index].startMs + 5_000, durationMs.takeIf { it > lines[index].startMs } ?: 0L)
}

/**
 * Reads LRC (and plain) lyrics text. Handles several timestamps per line, `[offset:]`, and
 * enhanced LRC's per-word `<mm:ss.xx>` stamps. Text with no timestamps comes back unsynced.
 */
object LrcParser {
    // [mm:ss], [mm:ss.xx], [mm:ss:xx], [mm:ss,xxx], [m:ss.xxxx], and [h:mm:ss.xx] for long tracks.
    private val longStamp = Regex("""\[\s*(\d{1,2}):(\d{1,2}):(\d{1,2})[.,](\d{1,6})\s*]""")
    private val stamp = Regex("""\[\s*(\d{1,4}):(\d{1,2})(?:[.:,](\d{1,6}))?\s*]""")
    private val wordStamp = Regex("""<\s*(\d{1,4}):(\d{1,2})(?:[.:,](\d{1,6}))?\s*>""")
    /** Who sings a line, in lyrics for two: `v1:` and `v2:`, or `M:`, `F:` and `D:` (both). */
    private val singer = Regex("""^\s*(?:(v[12])|([MFD]))\s*:\s*""", RegexOption.IGNORE_CASE)
    private val tag = Regex("""^\[([a-zA-Z#]+):(.*)]$""")

    /** Gaps longer than this between lines (or before the first) get a break shown in them. */
    const val BreakAfterMs = 4_000L

    /** Gaps shorter than this aren't shown as breaks. */
    private const val ShortestBreakMs = 2_000L

    /** Music notes: the signs (♩♪♫♬…), the emoji (🎵🎶🎼), and the musical symbols nobody has a font for. */
    private val notes = Regex("""[\x{2669}-\x{266F}\x{1D100}-\x{1D1FF}\x{1F3B5}\x{1F3B6}\x{1F3BC}]\x{FE0F}?""")
    private val instrumental = Regex("""[(\[*]\s*(instrumental|music)( break| playing| plays)?\s*[)\]*]""", RegexOption.IGNORE_CASE)

    /**
     * [text] without any music notes written in it. If that's all it was, it's blank: a break, which
     * gets the notes the app draws itself (and several in a row are one long break).
     */
    internal fun withoutNotes(text: String): String {
        if (instrumental.matches(text.trim())) return ""
        val left = notes.replace(text, " ")
        if (left == text) return text
        return if (left.none { it.isLetterOrDigit() }) "" else left.replace(Regex(" {2,}"), " ").trim()
    }

    fun parse(text: String, source: LyricsSource): Lyrics? {
        val raw = text.replace("\r\n", "\n").replace('\r', '\n').trim('\uFEFF', ' ', '\n')
        if (raw.isBlank()) return null
        var offset = 0L
        val timed = ArrayList<LyricLine>()
        val plain = ArrayList<String>()
        // One "M:" could be anything; a few mean a duet.
        val letters = raw.lines().count { l -> singer.find(l.trim().replace(stamp, ""))?.groupValues?.get(2)?.isNotEmpty() == true } >= 4
        for (line in raw.lines()) {
            // Some tools leave byte-order marks or zero-width spaces at the start of lines.
            val trimmed = line.trim().trimStart('\uFEFF', '\u200B', '\u200E').trim()
            val stamps = ArrayList<Long>()
            var rest = trimmed
            while (true) {
                val long = longStamp.matchAt(rest, 0)
                val m = long ?: stamp.matchAt(rest, 0) ?: break
                stamps += if (long != null) {
                    long.groupValues[1].toLong() * 3_600_000 + ms(long.groupValues[2], long.groupValues[3], long.groupValues[4])
                } else toMs(m)
                rest = rest.substring(m.range.last + 1)
            }
            if (stamps.isEmpty()) {
                val m = tag.matchEntire(trimmed)
                if (m == null) plain += trimmed
                else if (m.groupValues[1].equals("offset", true)) offset = m.groupValues[2].trim().toLongOrNull() ?: 0L
                continue
            }
            val who = singer.find(rest)?.takeIf { it.groupValues[1].isNotEmpty() || letters }
            if (who != null) rest = rest.substring(who.range.last + 1)
            val second = who?.value?.trim()?.lowercase()?.let { it.startsWith("v2") || it.startsWith("f") } == true
            rest = withoutNotes(rest)
            val words = words(rest)
            val clean = if (words.isEmpty()) rest.trim() else words.joinToString("") { it.text }.trim()
            for (s in stamps) timed += LyricLine(s, clean, words, second = second)
        }
        if (timed.isEmpty()) {
            // Plain lyrics: drop any leading/trailing blank lines, keep the verse breaks.
            val said = plain.map(::withoutNotes)
            val lines = said.filterIndexed { i, l -> l.isNotBlank() || i == 0 || said[i - 1].isNotBlank() }.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }
            if (lines.isEmpty()) return null
            return Lyrics(lines.map { LyricLine(0, it) }, synced = false, source = source)
        }
        // Some files end a line with a blank stamp that's later than the next line's start. The next
        // line has begun by then, so the blank would cut it short: it goes.
        val kept = timed.filterIndexed { i, l -> !(l.isBreak && i < timed.lastIndex && timed[i + 1].startMs <= l.startMs) }
        // A positive offset shows lyrics sooner.
        val sorted = kept.map { l ->
            if (offset == 0L) l else l.copy(
                startMs = (l.startMs - offset).coerceAtLeast(0),
                words = l.words.map { w -> w.copy(startMs = (w.startMs - offset).coerceAtLeast(0)) },
            )
        }.sortedBy { it.startMs }
        val lines = withBreaks(sorted)
        val end = sorted.takeLastWhile { it.isBreak }.firstOrNull { it.startMs > lines.last().startMs }?.startMs
        return Lyrics(lines, synced = true, source = source, endMs = end)
    }

    /** Adds a break before the first line if it starts late, and collapses runs of blank lines. */
    private fun withBreaks(lines: List<LyricLine>): List<LyricLine> {
        val out = ArrayList<LyricLine>(lines.size + 1)
        if (lines.first().startMs >= BreakAfterMs && !lines.first().isBreak) out += LyricLine(0, "")
        for ((i, l) in lines.withIndex()) {
            if (l.isBreak && out.lastOrNull()?.isBreak == true) continue
            val next = lines.getOrNull(i + 1)
            if (l.isBreak && next != null && !next.isBreak && next.startMs - l.startMs < ShortestBreakMs && out.isNotEmpty()) {
                // Just a breath: the line before ends here, but there's no break to show.
                out[out.lastIndex] = out.last().copy(endMs = l.startMs)
                continue
            }
            out += l
        }
        // A trailing break (the outro) has nothing to count down to, so it goes.
        while (out.size > 1 && out.last().isBreak) out.removeAt(out.lastIndex)
        return out
    }

    private fun words(rest: String): List<LyricWord> {
        val ms = wordStamp.findAll(rest).toList()
        if (ms.isEmpty()) return emptyList()
        val out = ArrayList<LyricWord>()
        for ((i, m) in ms.withIndex()) {
            val end = ms.getOrNull(i + 1)?.range?.first ?: rest.length
            val text = rest.substring(m.range.last + 1, end)
            if (text.isNotEmpty()) out += LyricWord(toMs(m), text)
        }
        return out
    }

    private fun toMs(m: MatchResult): Long = ms(m.groupValues[1], m.groupValues[2], m.groupValues[3])

    private fun ms(min: String, sec: String, frac: String): Long {
        val part = when (frac.length) {
            0 -> 0L
            1 -> frac.toLong() * 100
            2 -> frac.toLong() * 10
            else -> frac.take(3).toLong()
        }
        return (min.toLong() * 60 + sec.toLong()) * 1000 + part
    }
}
