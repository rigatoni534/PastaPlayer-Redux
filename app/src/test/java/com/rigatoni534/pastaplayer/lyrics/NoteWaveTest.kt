package com.rigatoni534.pastaplayer.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteWaveTest {
    private val steps = 3_000
    private val wave = (0 until steps).map { i -> i / steps.toFloat() }

    @Test fun everyNoteIsLitForTheSameTime() {
        for (level in listOf(0.01f, 0.25f, 0.5f, 0.9f)) {
            val lit = (0..2).map { n -> wave.count { noteNear(it, n) > level } }
            assertEquals("lit above $level: $lit", lit[1].toFloat(), lit[0].toFloat(), 2f)
            assertEquals("lit above $level: $lit", lit[1].toFloat(), lit[2].toFloat(), 2f)
        }
    }

    @Test fun andEachGetsAThirdOfTheLight() {
        for (n in 0..2) assertEquals(1f / 3f, wave.sumOf { noteNear(it, n).toDouble() }.toFloat() / steps, 0.002f)
    }

    @Test fun theyTakeTurnsInOrder() {
        assertEquals(1f, noteNear(0f, 0), 0.001f)
        assertEquals(1f, noteNear(1f / 3f, 1), 0.001f)
        assertEquals(1f, noteNear(2f / 3f, 2), 0.001f)
        assertEquals(1f, noteNear(1f, 0), 0.001f)
    }
}
