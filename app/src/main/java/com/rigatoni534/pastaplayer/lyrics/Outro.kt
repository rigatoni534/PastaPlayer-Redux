package com.rigatoni534.pastaplayer.lyrics

/** The words are done this long before the song is: the band plays on. */
private const val OutroFromMs = 6_000L

/**
 * These lyrics with a break after the last line, if there's music left after it, so the music notes
 * keep moving to the end instead of the display stopping on the last words. It's a single one,
 * however long that is.
 */
fun Lyrics.withOutro(durationMs: Long): Lyrics {
    val last = lines.lastOrNull() ?: return this
    if (!synced || durationMs <= 0 || last.isBreak) return this
    // The end of the last line: as the lyrics say, or as long as its words take to sing.
    val timing = CarbonaraSync(lines) { i -> lines.getOrNull(i + 1)?.startMs ?: (lines[i].startMs + 12_000L) }
    val from = endMs?.takeIf { it > last.startMs } ?: (timing.sungUntil(lines.lastIndex) + 600)
    return if (durationMs - from < OutroFromMs) this else copy(lines = lines + LyricLine(from, ""))
}
