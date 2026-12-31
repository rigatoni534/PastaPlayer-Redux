package com.rigatoni534.pastaplayer.lyrics

import kotlin.math.abs
import kotlin.math.min

/** How long the wave takes to pass all three notes of a break. */
internal const val NoteWaveMs = 4_200

/**
 * How lit note [note] (0, 1 or 2) is, [phase] (0..1) of the way through the wave: 1 with the crest
 * right on it. The crest passes from one note to the next at an even pace and comes round to the
 * first again, so each of the three is lit for the same length of time, and just as long.
 */
internal fun noteNear(phase: Float, note: Int): Float {
    val d = abs(phase.mod(1f) * 3f - note)
    val near = (1f - min(d, 3f - d)).coerceIn(0f, 1f)
    // Eased in and out, the same for every note.
    return near * near * (3f - 2f * near)
}
