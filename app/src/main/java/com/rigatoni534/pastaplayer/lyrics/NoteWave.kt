package com.rigatoni534.pastaplayer.lyrics

import kotlin.math.abs

/** How long the wave takes from the first note of a break to the last, and again to come back. */
internal const val NoteWaveMs = 4_200

/**
 * How lit note [note] (0, 1 or 2) is, with the wave's crest at [crest] (0..2, going back and forth):
 * 1 right on it. The crest keeps an even pace and turns straight around at the ends, so going to an
 * edge note and back takes just as long as going past the middle one: each lasts the same.
 */
internal fun noteNear(crest: Float, note: Int): Float {
    val near = (1f - abs(crest - note)).coerceIn(0f, 1f)
    // Eased in and out, the same for every note.
    return near * near * (3f - 2f * near)
}
