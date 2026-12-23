package com.rigatoni534.pastaplayer.lyrics

/** Shown for stretches of music after the singing's over. */
const val NoteText = "♪"

/** The words are done this long before the song is: fill the rest with notes. */
private const val OutroFromMs = 6_000L
private const val NoteEveryMs = 7_000L

/**
 * These lyrics with music notes after the last line for as long as the song goes on, one after
 * another, so the display keeps moving to the end instead of stopping on the last words.
 */
fun Lyrics.withOutro(durationMs: Long): Lyrics {
    val last = lines.lastOrNull() ?: return this
    if (!synced || durationMs <= 0 || last.isNote) return this
    // The end of the last line: as the lyrics say, or as long as its words take to sing.
    val timing = CarbonaraSync(lines) { i -> lines.getOrNull(i + 1)?.startMs ?: (lines[i].startMs + 12_000L) }
    val from = endMs?.takeIf { it > last.startMs } ?: (if (last.isBreak) last.startMs else timing.sungUntil(lines.lastIndex) + 600)
    val left = durationMs - from
    if (left < OutroFromMs) return this
    val count = (left / NoteEveryMs).toInt().coerceIn(1, 60)
    val notes = (0 until count).map { i -> LyricLine(from + left * i / count, NoteText, isNote = true) }
    return copy(lines = (if (last.isBreak) lines.dropLast(1) else lines) + notes)
}
