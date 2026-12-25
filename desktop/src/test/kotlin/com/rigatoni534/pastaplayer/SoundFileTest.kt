package com.rigatoni534.pastaplayer

import com.rigatoni534.pastaplayer.playback.SoundFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class SoundFileTest {
    @get:Rule val folder = TemporaryFolder()

    private fun all(f: SoundFile, most: Int = Int.MAX_VALUE): Pair<FloatArray, FloatArray> {
        val l = ArrayList<Float>()
        val r = ArrayList<Float>()
        while (l.size < most && f.read()) for (i in 0 until f.count) { l += f.left[i]; r += f.right[i] }
        return l.toFloatArray() to r.toFloatArray()
    }

    private fun tone(i: Int, rate: Int) = 0.5f * sin(2 * PI * 440 * i / rate).toFloat()

    @Test fun monoIsAsLoudOnBothSides() {
        val file = wav(folder.newFile("mono.wav"), 48_000, 1, 1.0) { i, _ -> tone(i, 48_000) }
        SoundFile(file).use { f ->
            f.startSound(48_000)
            val (l, r) = all(f)
            assertEquals(0.5f, l.max(), 0.01f)
            assertEquals(0.5f, r.max(), 0.01f)
        }
    }

    @Test fun everySampleComesThroughResampled() {
        val file = wav(folder.newFile("cd.wav"), 44_100, 2, 2.0) { i, c -> if (c == 0) tone(i, 44_100) else 0f }
        SoundFile(file).use { f ->
            f.startSound(48_000)
            val (l, r) = all(f)
            // No gap at the end: two seconds stay two seconds.
            assertTrue("${l.size} samples", abs(l.size - 96_000) <= 2)
            assertTrue(r.max() < 0.01f)
            for (i in 1_000 until 95_000) assertEquals("sample $i", tone(i, 48_000), l[i], 0.01f)
        }
    }

    @Test fun seeksToTheExactSample() {
        // Every sample says where it is.
        val file = wav(folder.newFile("ramp.wav"), 48_000, 2, 3.0) { i, c -> if (c == 0) (i % 30_000) / 32_767f else (i / 30_000) / 100f }
        SoundFile(file).use { f ->
            f.startSound(48_000)
            for (ms in listOf(2_345L, 0L, 1L, 999L, 2_990L)) {
                f.seek(ms * 1000)
                assertTrue(f.read())
                val at = Math.round(f.left[0] * 32_767f) + Math.round(f.right[0] * 100) * 30_000
                assertTrue("$ms ms: sample $at", abs(at - ms * 48) <= 1)
            }
        }
    }

    @Test fun mp3SoundsTheSameAfterSeeking() {
        SoundFile(java.io.File(songsFolder, "golden-crust.mp3")).use { f ->
            assertTrue(f.durationMs > 30_000)
            assertNotNull(f.picture())
            assertEquals("Golden Crust", f.tags["title"])
            f.startSound(f.rate)
            val whole = all(f, f.rate * 12).first
            f.seek(10_000_000)
            val part = all(f, f.rate).first
            // Lyrics follow this: within 2 ms of where it should be.
            val here = 10 * f.rate
            val best = (-200..200).minBy { shift -> (0 until 4_000).sumOf { abs(whole[here + shift + it] - part[it]).toDouble() } }
            assertTrue("off by $best samples", abs(best) <= f.rate / 500)
        }
    }

    @Test(expected = java.io.IOException::class) fun notMusic() {
        SoundFile(folder.newFile("text.mp3").apply { writeText("not a song at all") })
    }
}
