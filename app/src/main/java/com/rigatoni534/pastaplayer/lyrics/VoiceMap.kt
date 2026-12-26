package com.rigatoni534.pastaplayer.lyrics

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What the singer does through a song, a hundred times a second: the colour of the voice (how much
 * of it is in each of [Bands] bands, compared with the rest of the song), how much it sounds like a
 * syllable is starting, and how loud the voice is.
 */
class VoiceMap internal constructor(val size: Int, private val colour: FloatArray, private val onset: FloatArray, private val level: FloatArray) {
    fun onset(frame: Int): Float = if (frame in 0 until size) onset[frame] else 0f
    fun level(frame: Int): Float = if (frame in 0 until size) level[frame] else 0f

    /** The voice's loudness on its own, to keep: 0 to 255. */
    fun levels() = ByteArray(size) { (level[it] * 255).toInt().toByte() }

    /** The colours of [count] frames around [frame], band by band, into [into]. Before and after the song there's nothing. */
    internal fun around(frame: Int, count: Int, into: FloatArray) {
        for (k in 0 until count) {
            val f = frame + k - count / 2
            if (f in 0 until size) for (b in 0 until Bands) into[b * count + k] = colour[f * Bands + b]
            else for (b in 0 until Bands) into[b * count + k] = 0f
        }
    }

    companion object {
        const val FrameMs = 10L

        /** From the bottom of a voice up to the hiss of an S, as far apart as the ear hears them. */
        const val Bands = 32
    }
}

/** A song's sound, ready to look for words in: the singer in the middle, and what's spread [wide] (if anything is). */
class Hearing(val voice: VoiceMap, val wide: VoiceMap?)

/**
 * Listens for the singer. Voices are nearly always mixed in the middle, between the two speakers,
 * so it takes what both sides share, less what's spread wide (guitars, synths). Backing vocals are
 * often spread wide instead, so it listens to the sides on their own too.
 */
class VoiceEar(rate: Int) {
    /** Nothing above ~11,000 Hz matters, so fewer samples do: every [skip]th, after taking out what's too high for that. */
    private val skip = max(1, (rate / 22_050f).roundToInt())
    private val pace = rate.toFloat() / skip
    private val filter: FloatArray = FloatArray(8 * skip + 1).also { f ->
        for (i in f.indices) {
            val t = i - f.size / 2
            val x = PI * t * 0.8 / skip
            f[i] = ((if (t == 0) 1.0 else sin(x) / x) * (0.5 + 0.5 * cos(2 * PI * t / (f.size + 1)))).toFloat()
        }
        val all = f.sum()
        for (i in f.indices) f[i] /= all
    }

    /** 20 ms at a time. */
    private val window = (pace * 0.02f).toInt()
    private val points = if (window <= 512) 512 else 1024
    private val fade = FloatArray(window) { (0.5 - 0.5 * cos(2 * PI * it / window)).toFloat() }
    private val hop = pace / 100.0
    private val transform = Transform(points)

    /** The last few samples as they came, and then as many as a [window] needs, each side and middle in turn. */
    private val raw = FloatArray(filter.size * 2)
    private var rawAt = 0
    private var came = 0L
    private val recent = FloatArray(Keep * 2)
    private var kept = 0L

    private val re = FloatArray(points)
    private val im = FloatArray(points)
    private val from = IntArray(VoiceMap.Bands)
    private val shape: Array<FloatArray>

    private val middle = Curve()
    private val sides = Curve()
    private val bass = Curve()
    private var frames = 0
    private var low = 0f
    private var lowSum = 0f
    private val lowK = 1 - exp(-2 * PI.toFloat() * 110f / pace)

    init {
        fun mel(hz: Double) = 2595 * log10(1 + hz / 700)
        fun hz(mel: Double) = 700 * (10.0.pow(mel / 2595) - 1)
        val edges = DoubleArray(VoiceMap.Bands + 2) { hz(mel(80.0) + (mel(7_600.0) - mel(80.0)) * it / (VoiceMap.Bands + 1)) }
        val energy = fade.sumOf { (it * it).toDouble() }
        shape = Array(VoiceMap.Bands) { k ->
            val (a, b, c) = Triple(edges[k], edges[k + 1], edges[k + 2])
            val w = DoubleArray(points / 2 + 1) { i ->
                val f = i * pace.toDouble() / points
                max(0.0, min((f - a) / (b - a), (c - f) / (c - b)))
            }
            val all = max(w.sum(), 1e-9)
            from[k] = w.indexOfFirst { it > 0 }.coerceAtLeast(0)
            FloatArray(w.indexOfLast { it > 0 } + 1 - from[k]) { (w[from[k] + it] / all / energy).toFloat() }
        }
    }

    private class Curve {
        var v = FloatArray(1 shl 16)
        var n = 0
        fun add(x: Float) {
            if (n == v.size) v = v.copyOf(n * 2)
            v[n++] = x
        }
    }

    fun hear(left: FloatArray, right: FloatArray, count: Int) {
        for (i in 0 until count) {
            raw[rawAt] = (left[i] + right[i]) * 0.5f
            raw[rawAt + 1] = (left[i] - right[i]) * 0.5f
            rawAt = (rawAt + 2) % raw.size
            if (came++ % skip != 0L) continue
            var m = 0f
            var s = 0f
            var at = rawAt
            for (f in filter) {
                m += raw[at] * f
                s += raw[at + 1] * f
                at += 2
                if (at == raw.size) at = 0
            }
            val to = (kept++ % Keep).toInt() * 2
            recent[to] = m
            recent[to + 1] = s
            low += (m - low) * lowK
            lowSum += low * low
            while (kept >= startOf(frames) + window) frame()
        }
    }

    private fun startOf(frame: Int) = (frame * hop + hop / 2 - window / 2.0).toLong()

    /** Both at once: the middle as a complex number's one half, the sides as the other. */
    private fun frame() {
        val start = startOf(frames++)
        re.fill(0f)
        im.fill(0f)
        for (i in 0 until window) {
            val at = start + i
            if (at < 0) continue
            val p = (at % Keep).toInt() * 2
            re[i] = recent[p] * fade[i]
            im[i] = recent[p + 1] * fade[i]
        }
        transform.run(re, im)
        for (k in shape.indices) {
            var m = 0f
            var s = 0f
            val w = shape[k]
            for (j in w.indices) {
                val a = from[k] + j
                val b = (points - a) and (points - 1)
                val mr = re[a] + re[b]
                val mi = im[a] - im[b]
                val sr = im[a] + im[b]
                val si = re[b] - re[a]
                m += (mr * mr + mi * mi) * w[j]
                s += (sr * sr + si * si) * w[j]
            }
            m *= 0.25f
            s *= 0.25f
            middle.add(max(m - 0.9f * s, 0.04f * m))
            sides.add(s)
        }
        bass.add(lowSum)
        lowSum = 0f
    }

    fun finish(): Hearing {
        var m = 0.0
        var s = 0.0
        for (i in 0 until middle.n) {
            m += middle.v[i]
            s += sides.v[i]
        }
        return Hearing(map(middle), if (s > m * 0.01) map(sides) else null)
    }

    private fun map(energy: Curve): VoiceMap {
        val n = frames
        val bands = VoiceMap.Bands
        if (n < 50) return VoiceMap(0, FloatArray(0), FloatArray(0), FloatArray(0))
        val colour = FloatArray(n * bands)
        val onset = FloatArray(n)
        val voice = FloatArray(n)
        for (k in 0 until bands) {
            var mean = 0.0
            for (i in 0 until n) mean += energy.v[i * bands + k]
            mean = mean / n + 1e-12
            var sum = 0.0
            var squares = 0.0
            for (i in 0 until n) {
                val l = ln(energy.v[i * bands + k] / mean + 0.003)
                colour[i * bands + k] = l.toFloat()
                sum += l
                squares += l * l
            }
            val usual = sum / n
            val dev = sqrt(max(squares / n - usual * usual, 0.0)) + 1e-3
            for (i in 0 until n) colour[i * bands + k] = ((colour[i * bands + k] - usual) / dev).toFloat()
            // Where the singing is.
            if (k !in 3..24) continue
            val e = smooth(FloatArray(n) { energy.v[it * bands + k] })
            // What's always there around this moment isn't the singer.
            val floor = floorOf(e)
            var above = 0.0
            for (i in 0 until n) {
                e[i] = max(e[i] - floor[i], 0f)
                above += e[i]
            }
            val quiet = (above / n).toFloat() * 0.03f + 1e-12f
            val l = FloatArray(n) { ln(e[it] + quiet) }
            for (i in 0 until n) {
                onset[i] += rise(l, i).coerceIn(0f, 2.5f)
                voice[i] += e[i]
            }
        }
        // A syllable makes several bands jump at once. So does a drum, but that jumps far below the voice too.
        val b = FloatArray(n) { ln(bass.v[it] + 1e-7f) }
        for (i in 0 until n) onset[i] = max(onset[i] / 3 - min(max(rise(b, i) - 0.8f, 0f), 3f), 0f)
        // Compared with what's usual around it, so quiet verses count as much as loud choruses.
        val sum = DoubleArray(n + 1)
        for (i in 0 until n) sum[i + 1] = sum[i] + onset[i] * onset[i]
        val overall = sqrt(sum[n] / n).toFloat()
        // Loudness in steps the ear hears, from 26 dB under the loudest singing up to it.
        val v = smooth(smooth(voice))
        val loud = v.copyOf().also { it.sort() }[(n * 0.96f).toInt()] + 1e-12f
        for (i in 0 until n) v[i] = (1 + 10 * log10(v[i] / loud + 1e-6f) / 26f).coerceIn(0f, 1f)
        val starts = FloatArray(n) { i ->
            val a = max(0, i - 300)
            val z = min(n, i + 300)
            val usual = max(sqrt((sum[z] - sum[a]) / (z - a)).toFloat(), overall * 0.35f) + 1e-6f
            (onset[i] / (3.2f * usual)).coerceIn(0f, 1f)
        }
        return VoiceMap(n, colour, starts, v)
    }

    /** How much [l] goes up around frame [i], over about 40 ms. */
    private fun rise(l: FloatArray, i: Int): Float {
        val a = (l[max(i - 3, 0)] + l[max(i - 2, 0)]) / 2
        val b = (l[min(i + 1, l.lastIndex)] + l[min(i + 2, l.lastIndex)]) / 2
        return b - a
    }

    private fun smooth(x: FloatArray) = FloatArray(x.size) { i -> (x[max(i - 1, 0)] + 2 * x[i] + x[min(i + 1, x.lastIndex)]) / 4 }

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

    private companion object {
        /** Samples held on to: more than two windows. */
        const val Keep = 2048
    }
}

/** A fast Fourier transform of [n] points (a power of two): how much there is of every pitch. */
private class Transform(private val n: Int) {
    private val bits = Integer.numberOfTrailingZeros(n)
    private val swap = IntArray(n) { Integer.reverse(it) ushr (32 - bits) }
    private val c = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }
    private val s = FloatArray(n / 2) { -sin(2 * PI * it / n).toFloat() }

    fun run(re: FloatArray, im: FloatArray) {
        for (i in 0 until n) {
            val j = swap[i]
            if (j <= i) continue
            val a = re[i]
            re[i] = re[j]
            re[j] = a
            val b = im[i]
            im[i] = im[j]
            im[j] = b
        }
        var half = 1
        while (half < n) {
            val step = n / (2 * half)
            var start = 0
            while (start < n) {
                for (k in 0 until half) {
                    val a = start + k
                    val b = a + half
                    val wr = c[k * step]
                    val wi = s[k * step]
                    val xr = re[b] * wr - im[b] * wi
                    val xi = re[b] * wi + im[b] * wr
                    re[b] = re[a] - xr
                    im[b] = im[a] - xi
                    re[a] += xr
                    im[a] += xi
                }
                start += 2 * half
            }
            half *= 2
        }
    }
}
