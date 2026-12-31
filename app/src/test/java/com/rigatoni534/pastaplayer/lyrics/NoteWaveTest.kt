package com.rigatoni534.pastaplayer.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteWaveTest {
    private val steps = 4_000

    /** There and back, twice over: 0 to 2 to 0. */
    private val wave = (0 until steps * 4).map { i -> (i.toFloat() / steps).mod(2f).let { if (it <= 1f) it * 2 else (2 - it) * 2 } }

    /** How long each time a note is lit lasts, leaving out ones cut off by the start or the end. */
    private fun visits(note: Int, level: Float): List<Int> {
        val out = ArrayList<Int>()
        var run = 0
        var whole = false
        for (c in wave) {
            if (noteNear(c, note) > level) run++ else {
                if (run > 0 && whole) out += run
                run = 0
                whole = true
            }
        }
        return out
    }

    @Test fun everyNoteLastsAsLongAsTheMiddleOne() {
        for (level in listOf(0.05f, 0.25f, 0.5f, 0.9f)) {
            val middle = visits(1, level).average()
            for (edge in listOf(0, 2)) for (v in visits(edge, level)) assertEquals("note $edge above $level", middle, v.toDouble(), 3.0)
        }
    }

    @Test fun theCrestLightsTheNoteItsOn() {
        for (n in 0..2) {
            assertEquals(1f, noteNear(n.toFloat(), n), 0.001f)
            for (other in 0..2) if (other != n) assertEquals(0f, noteNear(n.toFloat(), other), 0.001f)
        }
    }
}
