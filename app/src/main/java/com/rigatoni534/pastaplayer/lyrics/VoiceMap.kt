package com.rigatoni534.pastaplayer.lyrics

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What the singer does through a song, a hundred times a second: the colour of the voice (how much
 * of it is in each of [Sound.Dims] bands, compared with the rest of the song), how much it sounds
 * like a syllable is starting, and how loud the voice is.
 */
class VoiceMap(val size: Int, private val data: ByteArray) {
    /** Band [k] at [frame], in steps of what's usual for it in this song: about -4..4. */
    fun colour(frame: Int, k: Int): Float = if (frame in 0 until size) data[frame * Stride + k] / 32f else 0f

    fun onset(frame: Int): Float = if (frame in 0 until size) (data[frame * Stride + Sound.Dims].toInt() and 255) / 255f else 0f
    fun level(frame: Int): Float = if (frame in 0 until size) (data[frame * Stride + Sound.Dims + 1].toInt() and 255) / 255f else 0f

    /** The voice's loudness on its own, to keep. */
    fun levels() = ByteArray(size) { data[it * Stride + Sound.Dims + 1] }

    companion object {
        const val FrameMs = 10L
        internal const val Stride = Sound.Dims + 2
    }
}

/** A song's sound, ready to look for words in: the singer in the middle, and what's spread [wide] (if anything is). */
class Hearing(val voice: VoiceMap, val wide: VoiceMap?)

/**
 * Listens for the singer. Voices are nearly always mixed in the middle, between the two speakers,
 * so it takes what both sides share, less what's spread wide (guitars, synths) and less what stays
 * put (held chords), in bands from the bottom of the voice to the hiss of an S. Backing vocals are
 * often spread wide instead, so it listens to the sides on their own too.
 */
class VoiceEar(rate: Int) {
    /** One band-pass filter, over the middle and over the sides. */
    private class Band(hz: Float, q: Float, rate: Float) {
        private val b0: Float
        private val a1: Float
        private val a2: Float
        private var x1 = 0f
        private var x2 = 0f
        private var y1 = 0f
        private var y2 = 0f
        private var u1 = 0f
        private var u2 = 0f
        private var v1 = 0f
        private var v2 = 0f
        var mid = 0f
        var side = 0f

        init {
            val w = 2 * PI.toFloat() * hz.coerceAtMost(rate * 0.42f) / rate
            val alpha = sin(w) / (2 * q)
            b0 = alpha / (1 + alpha)
            a1 = -2 * cos(w) / (1 + alpha)
            a2 = (1 - alpha) / (1 + alpha)
        }

        fun hear(m: Float, s: Float) {
            val y = b0 * (m - x2) - a1 * y1 - a2 * y2
            x2 = x1; x1 = m; y2 = y1; y1 = y
            mid += y * y
            val v = b0 * (s - u2) - a1 * v1 - a2 * v2
            u2 = u1; u1 = s; v2 = v1; v1 = v
            side += v * v
        }
    }

    // The lower bands need no more than ~11,000 samples a second.
    private val skip = (rate / 11_000).coerceAtLeast(1)
    private val frame = rate / (1000.0 / VoiceMap.FrameMs)
    private val lower = floatArrayOf(300f, 480f, 750f, 1_150f, 1_700f, 2_500f, 3_500f).map { Band(it, 1.7f, rate / skip.toFloat()) }
    private val upper = floatArrayOf(5_500f, 8_000f).map { Band(it, 1.2f, rate.toFloat()) }
    private val bands = lower + upper
    private val energy = Array(bands.size) { Curve() }
    private val sides = Array(bands.size) { Curve() }
    private val bass = Curve()

    private var sumM = 0f
    private var sumS = 0f
    private var have = 0
    private var bassState = 0f
    private var bassSum = 0f
    private val bassK = 1 - exp(-2 * PI.toFloat() * 110f / (rate / skip))
    private var heard = 0L
    private var frames = 0
    private val all = DoubleArray(2)

    private class Curve {
        var v = FloatArray(4096)
        var n = 0
        fun add(x: Float) {
            if (n == v.size) v = v.copyOf(n * 2)
            v[n++] = x
        }
    }

    fun hear(left: FloatArray, right: FloatArray, count: Int) {
        for (i in 0 until count) {
            val m = (left[i] + right[i]) * 0.5f
            val s = (left[i] - right[i]) * 0.5f
            for (b in upper) b.hear(m, s)
            sumM += m
            sumS += s
            if (++have == skip) {
                val a = sumM / skip
                val b = sumS / skip
                for (band in lower) band.hear(a, b)
                bassState += (a - bassState) * bassK
                bassSum += bassState * bassState
                have = 0
                sumM = 0f
                sumS = 0f
            }
            if (++heard >= ((frames + 1) * frame).toLong()) endFrame()
        }
    }

    private fun endFrame() {
        for ((i, b) in bands.withIndex()) {
            energy[i].add((b.mid - 0.9f * b.side).coerceAtLeast(0.04f * b.mid))
            sides[i].add(b.side)
            all[0] += b.mid.toDouble()
            all[1] += b.side.toDouble()
            b.mid = 0f
            b.side = 0f
        }
        bass.add(bassSum)
        bassSum = 0f
        frames++
    }

    fun finish(): Hearing = Hearing(map(energy), if (all[1] > all[0] * 0.01) map(sides) else null)

    private fun map(energy: Array<Curve>): VoiceMap {
        val n = frames
        if (n < 50) return VoiceMap(0, ByteArray(0))
        val onset = FloatArray(n)
        val voice = FloatArray(n)
        val logs = Array(bands.size) { k ->
            val e = smooth(energy[k].v.copyOf(n))
            // What's always there around this moment isn't the singer.
            val floor = floorOf(e)
            var mean = 0.0
            for (i in 0 until n) {
                e[i] = (e[i] - floor[i]).coerceAtLeast(0f)
                mean += e[i]
            }
            val quiet = (mean / n).toFloat() * 0.03f + 1e-9f
            val l = FloatArray(n) { ln(e[it] + quiet) }
            if (k < lower.size) for (i in 0 until n) {
                onset[i] += rise(l, i).coerceIn(0f, 2.5f)
                voice[i] += e[i]
            }
            l
        }
        // A syllable makes several bands jump at once. So does a drum, but that jumps far below the voice too.
        val b = FloatArray(n) { ln(bass.v[it] + 1e-7f) }
        for (i in 0 until n) onset[i] = (onset[i] - maxOf(rise(b, i) - 0.8f, 0f).coerceAtMost(3f)).coerceAtLeast(0f)
        // Compared with what's usual around it, so quiet verses count as much as loud choruses.
        val sum = DoubleArray(n + 1)
        for (i in 0 until n) sum[i + 1] = sum[i] + onset[i] * onset[i]
        val overall = sqrt(sum[n] / n).toFloat()
        // Loudness in steps the ear hears, from 26 dB under the loudest singing up to it.
        val v = smooth(smooth(voice))
        val loud = v.copyOf().also { it.sort() }[(n * 0.96f).toInt()] + 1e-9f

        val out = ByteArray(n * VoiceMap.Stride)
        for ((k, l) in logs.withIndex()) {
            val mean = l.average().toFloat()
            var s = 0.0
            for (x in l) s += (x - mean) * (x - mean)
            val dev = sqrt(s / n).toFloat() + 1e-6f
            for (i in 0 until n) out[i * VoiceMap.Stride + k] = (32 * (l[i] - mean) / dev).toInt().coerceIn(-127, 127).toByte()
        }
        for (i in 0 until n) {
            val a = maxOf(0, i - 300)
            val z = minOf(n, i + 300)
            val usual = maxOf(sqrt((sum[z] - sum[a]) / (z - a)).toFloat(), overall * 0.35f) + 1e-6f
            out[i * VoiceMap.Stride + Sound.Dims] = (255 * (onset[i] / (3.2f * usual)).coerceIn(0f, 1f)).toInt().toByte()
            out[i * VoiceMap.Stride + Sound.Dims + 1] = (255 * (1 + 10 * log10(v[i] / loud + 1e-6f) / 26f).coerceIn(0f, 1f)).toInt().toByte()
        }
        return VoiceMap(n, out)
    }

    /** How much [l] goes up around frame [i], over about 40 ms. */
    private fun rise(l: FloatArray, i: Int): Float {
        val a = (l[maxOf(i - 3, 0)] + l[maxOf(i - 2, 0)]) / 2
        val b = (l[minOf(i + 1, l.lastIndex)] + l[minOf(i + 2, l.lastIndex)]) / 2
        return b - a
    }

    private fun smooth(x: FloatArray) = FloatArray(x.size) { i -> (x[maxOf(i - 1, 0)] + 2 * x[i] + x[minOf(i + 1, x.lastIndex)]) / 4 }

    /** The quiet end of the second and a half on either side, worked out every quarter second. */
    private fun floorOf(x: FloatArray): FloatArray {
        val step = 25
        val points = FloatArray(x.size / step + 2)
        for (p in points.indices) {
            val a = (p * step - 150).coerceIn(0, x.size - 1)
            val z = (p * step + 150).coerceIn(a + 1, x.size)
            val part = x.copyOfRange(a, z)
            part.sort()
            points[p] = part[(part.size * 0.12f).toInt()]
        }
        return FloatArray(x.size) { i ->
            val p = i / step
            val t = (i % step) / step.toFloat()
            points[p] + (points[p + 1] - points[p]) * t
        }
    }
}
