package com.rigatoni534.pastaplayer.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class EqProcessorTest {
    private val rate = 48_000

    private fun db(sound: FloatArray, of: FloatArray): Double {
        fun size(s: FloatArray) = sqrt((s.size / 2 until s.size).sumOf { s[it].toDouble() * s[it] })
        return 20 * log10(size(sound) / size(of))
    }

    @Test fun thePhonesSoundGoesThroughIt() {
        fun play(on: Boolean): Pair<ShortArray, ShortArray> {
            Equalizer.use(on, List(10) { if (it == 5) -12f else 0f })
            try {
                val p = EqProcessor()
                p.configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
                p.flush()
                val tone = FloatArray(rate) { (0.25 * sin(2 * PI * 1_000 * it / rate)).toFloat() }
                // Left has the tone, right is silent: they mustn't mix.
                val sent = ShortArray(rate * 2) { if (it % 2 == 0) (tone[it / 2] * 32767).toInt().toShort() else 0 }
                val buffer = ByteBuffer.allocateDirect(sent.size * 2).order(ByteOrder.nativeOrder())
                buffer.asShortBuffer().put(sent)
                p.queueInput(buffer)
                assertEquals(0, buffer.remaining())
                val got = p.output.asShortBuffer()
                return sent to ShortArray(got.remaining()).also { got.get(it) }
            } finally {
                Equalizer.use(false, Equalizer.Flat)
            }
        }
        val (sent, same) = play(false)
        assertArrayEquals(sent, same)
        val (_, softer) = play(true)
        assertEquals(sent.size, softer.size)
        fun left(s: ShortArray) = FloatArray(rate) { s[it * 2].toFloat() }
        assertEquals(-12.0, db(left(softer), left(sent)), 0.1)
        assertTrue((0 until rate).all { softer[it * 2 + 1].toInt() == 0 })
    }
}
