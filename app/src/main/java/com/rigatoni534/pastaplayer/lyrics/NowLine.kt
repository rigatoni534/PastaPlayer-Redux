package com.rigatoni534.pastaplayer.lyrics

/** Where synced lyrics are at: the line being sung and the next one with words, for showing somewhere else. */
data class NowLine(
    /** Which line of the lyrics, or -1 before the first one. */
    val index: Int,
    /** Blank before the first line and during a break. */
    val line: String,
    val startMs: Long?,
    val endMs: Long?,
    val next: String?,
    val nextStartMs: Long?,
) {
    val isBreak: Boolean get() = line.isBlank()
}

/** [Lyrics.indexAt], with the words around it. */
fun Lyrics.nowLine(positionMs: Long, durationMs: Long): NowLine {
    val i = indexAt(positionMs)
    val line = lines.getOrNull(i)
    val next = lines.drop(i + 1).firstOrNull { !it.isBreak }
    return NowLine(i, line?.text.orEmpty(), line?.startMs, line?.let { endOf(i, durationMs) }, next?.text, next?.startMs)
}
