package com.rigatoni534.pastaplayer.lyrics

/**
 * A line of lyrics taken apart: what the singer sings ([lead]) and what the backing vocals do
 * ([backing], the parts in brackets). They're different voices that often sing at the same time, so
 * everything about them is separate: their words, their timing and how they're shown.
 */
class Vocals(val text: String) {
    val lead: String
    val backing: String

    /** Where every character of the line went: its place in [lead], or -1 - its place in [backing], or [Gone]. */
    private val place = IntArray(text.length) { Gone }

    /** Each pair of brackets' part of [backing]. */
    val groups: List<IntRange>

    /** For each group, how many characters of [lead] come before it. */
    val after: List<Int>

    init {
        val l = StringBuilder()
        val b = StringBuilder()
        val g = ArrayList<IntRange>()
        val before = ArrayList<Int>()
        var depth = 0
        var start = 0
        fun put(to: StringBuilder, i: Int, sign: Boolean) {
            val c = text[i]
            // One space between words, none at the start.
            if (c.isWhitespace() && (to.isEmpty() || to.last().isWhitespace())) return
            place[i] = if (sign) -1 - to.length else to.length
            to.append(if (c.isWhitespace()) ' ' else c)
        }
        fun close() {
            while (b.length > start && b.last().isWhitespace()) b.deleteCharAt(b.lastIndex)
            if (b.length > start) {
                g += start until b.length
                before += l.toString().trimEnd().length
            } else b.setLength(maxOf(0, minOf(start, b.length)))
        }
        for (i in text.indices) when (text[i]) {
            '(', '（' -> if (depth++ == 0) {
                if (b.isNotEmpty() && !b.last().isWhitespace()) b.append(' ')
                start = b.length
            }
            ')', '）' -> if (depth > 0 && --depth == 0) close() else if (depth == 0) put(l, i, false) // Not a pair, just a :)
            else -> if (depth > 0) put(b, i, true) else put(l, i, false)
        }
        // A bracket nobody closed goes on to the end of the line.
        if (depth > 0) close()
        lead = l.toString().trimEnd()
        backing = b.toString().trimEnd()
        groups = g
        after = before
    }

    /** Where characters [from] until [to] of the line are now, and whether that's in the backing. Null if they're split up or gone. */
    fun find(from: Int, to: Int): Pair<IntRange, Boolean>? {
        val at = (from until to).map { place[it] }.filter { it != Gone }
        if (at.isEmpty()) return null
        val back = at.first() < 0
        if (at.any { (it < 0) != back }) return null
        val p = at.map { if (back) -1 - it else it }
        return (p.first()..p.last()) to back
    }

    /** Where characters [from] until [to] of [lead] (or of [backing], if [back]) are in the line itself. */
    fun inLine(from: Int, to: Int, back: Boolean): IntRange? {
        val at = text.indices.filter { place[it] != Gone && (place[it] < 0) == back && (if (back) -1 - place[it] else place[it]) in from until to }
        return if (at.isEmpty()) null else at.first()..at.last()
    }

    private companion object {
        const val Gone = Int.MAX_VALUE
    }
}
