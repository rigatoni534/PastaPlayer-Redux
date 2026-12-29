package com.rigatoni534.pastaplayer.playback

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class EqualizerTest {
    private val rate = 48_000

    private fun only(band: Int, db: Float) = Equalizer.Flat.toMutableList().also { it[band] = db }.toList()

    private fun tone(hz: Int, n: Int = rate, loud: Float = 0.25f) = FloatArray(n) { (loud * sin(2 * PI * hz * it / rate)).toFloat() }

    private fun db(sound: FloatArray, of: FloatArray): Double {
        fun size(s: FloatArray) = sqrt((s.size / 2 until s.size).sumOf { s[it].toDouble() * s[it] })
        return 20 * log10(size(sound) / size(of))
    }

    private fun through(gains: List<Float>, sound: FloatArray): FloatArray {
        val out = sound.copyOf()
        EqFilter(rate, 1) { gains }.run(arrayOf(out), out.size)
        return out
    }

    @Test fun flatChangesNothing() {
        val sound = tone(440)
        assertArrayEquals(sound, through(Equalizer.Flat, sound), 0f)
    }

    @Test fun aBandTurnedDownIsThatMuchSofter() {
        for (band in listOf(1, 5, 8)) {
            val sound = tone(Equalizer.Bands[band])
            assertEquals(-9.0, db(through(only(band, -9f), sound), sound), 0.1)
        }
    }

    @Test fun otherBandsStayAsTheyWere() {
        val sound = tone(1_000)
        assertEquals(0.0, db(through(only(1, -12f), sound), sound), 0.1)
    }

    @Test fun whatsHeardIsWhatTheCurveShows() {
        for (p in Equalizer.Presets) for (hz in listOf(60, 700, 9_000)) {
            val sound = tone(hz)
            val room = Equalizer.peak(p.gains, rate)
            assertEquals(p.name, (Equalizer.response(p.gains, hz.toFloat()) - room).toDouble(), db(through(p.gains, sound), sound), 0.15)
        }
    }

    @Test fun fullBoostDoesntDistort() {
        val all = List(10) { Equalizer.Most }
        for (hz in Equalizer.Bands) {
            val out = through(all, tone(hz, loud = 1f))
            assertTrue("$hz", (rate / 2 until rate).all { abs(out[it]) <= 1.01f })
        }
    }

    @Test fun changesGlideAndEndUpExact() {
        var gains = Equalizer.Flat
        val filter = EqFilter(rate, 1) { gains }
        val sound = tone(62, rate * 2)
        val out = sound.copyOf()
        val block = FloatArray(512)
        var at = 0
        while (at + 512 <= out.size) {
            if (at > rate / 2) gains = only(1, 12f)
            if (at > rate) gains = Equalizer.Flat
            out.copyInto(block, 0, at, at + 512)
            filter.run(arrayOf(block), 512)
            block.copyInto(out, at)
            at += 512
        }
        // A click is a jump much bigger than the tone's own steps.
        val step = (1 until sound.size).maxOf { abs(sound[it] - sound[it - 1]) }
        assertTrue((1 until at).all { abs(out[it] - out[it - 1]) < step * 3 })
        assertEquals(false, filter.busy)
    }

    @Test fun lowRatesSkipBandsTheyDontHave() {
        val out = FloatArray(8_000) { sin(it * 0.3f) }
        EqFilter(8_000, 1) { List(10) { 6f } }.run(arrayOf(out), out.size)
        assertTrue(out.all { it.isFinite() })
    }

    @Test fun gainsAreRememberedAndTidied() {
        val rock = Equalizer.Presets.first { it.name == "Rock" }.gains
        assertEquals(rock, Equalizer.read(Equalizer.write(rock)))
        assertEquals(listOf(12f, -12f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), Equalizer.read("99;-99;NaN;x"))
        assertTrue(Equalizer.Presets.all { it.gains.size == Equalizer.Bands.size })
    }
}
