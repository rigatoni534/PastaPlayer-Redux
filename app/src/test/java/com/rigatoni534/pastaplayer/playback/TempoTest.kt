package com.rigatoni534.pastaplayer.playback

import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TempoTest {
    /** Drum hits that die away, with some noise, as a loudness curve. */
    private fun drums(bpm: Float, rate: Int = 100, seconds: Int = 30): FloatArray {
        val r = Random(1)
        val beat = 60f * rate / bpm
        return FloatArray(rate * seconds) { i ->
            val since = i % beat
            0.02f + 0.01f * r.nextFloat() + 0.5f * exp(-since / 8f)
        }
    }

    @Test fun findsTheBeat() {
        for (bpm in listOf(75f, 92f, 100f, 128f, 140f, 174f)) {
            val got = assertNotNull(Tempo.estimate(drums(bpm), 100f), "$bpm")
            assertTrue(abs(got - bpm) < 2.5f, "$bpm came out as $got")
        }
    }

    @Test fun silenceHasNoBeat() {
        assertNull(Tempo.estimate(FloatArray(3000), 100f))
        assertNull(Tempo.estimate(FloatArray(100) { 1f }, 100f))
    }

    @Test fun readsTags() {
        assertEquals(128f, Tempo.tagged("128"))
        assertEquals(92.5f, Tempo.tagged(" 92,5 "))
        assertNull(Tempo.tagged("fast"))
        assertNull(Tempo.tagged("0"))
    }
}
