package com.rigatoni534.pastaplayer.lyrics

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * A small neural net that learns to tell [sounds][Sound] apart: it's shown a moment of a song with a
 * bit of what's around it, and says which sound it thinks that is. It starts out knowing nothing.
 * Every song that's been lined up is a lesson, so with each one it gets better at the next.
 */
internal class SoundNet {
    private val a = FloatArray((In + 1) * Hidden)
    private val b = FloatArray((Hidden + 1) * Out)
    private val ma = FloatArray(a.size)
    private val mb = FloatArray(b.size)

    /** How often each sound comes up, so it isn't biased to common ones. */
    private val often = FloatArray(Out) { 1f }

    init {
        val rnd = java.util.Random(534)
        for (i in a.indices) a[i] = (rnd.nextGaussian() / sqrt(In.toDouble())).toFloat()
        for (i in b.indices) b[i] = (rnd.nextGaussian() * 0.1 / sqrt(Hidden.toDouble())).toFloat()
    }

    /** One lesson: [labels] says which sound every frame of [voice] was, or -1. */
    fun learn(voice: VoiceMap, labels: ByteArray, seed: Int) {
        val frames = labels.indices.filter { labels[it] >= 0 }.toMutableList()
        if (frames.size < 500) return
        for (f in frames) often[labels[f].toInt()]++
        val total = often.sum()
        if (total > 200_000f) for (i in often.indices) often[i] *= 200_000f / total
        val weight = FloatArray(Out) { sqrt(often.sum() / Out / often[it]).coerceIn(0.4f, 3f) }
        val rnd = java.util.Random(seed.toLong())
        val x = FloatArray(In + 1)
        val h = FloatArray(Hidden + 1)
        val p = FloatArray(Out)
        val ga = FloatArray(a.size)
        val gb = FloatArray(b.size)
        repeat(Epochs) {
            frames.shuffle(rnd)
            for (batch in frames.chunked(32)) {
                ga.fill(0f)
                gb.fill(0f)
                for (t in batch) {
                    see(voice, t, x)
                    think(x, h, p)
                    val y = labels[t].toInt()
                    for (k in 0 until Out) p[k] = (p[k] - (if (k == y) 1f else 0f)) * weight[y] / batch.size
                    for (j in 0 until Hidden) {
                        var g = 0f
                        for (k in 0 until Out) g += p[k] * b[k * (Hidden + 1) + j]
                        g *= 1 - h[j] * h[j]
                        val row = j * (In + 1)
                        for (i in 0..In) ga[row + i] += g * x[i]
                    }
                    for (k in 0 until Out) for (j in 0..Hidden) gb[k * (Hidden + 1) + j] += p[k] * h[j]
                }
                step(a, ga, ma)
                step(b, gb, mb)
            }
        }
    }

    private fun step(w: FloatArray, g: FloatArray, m: FloatArray) {
        for (i in w.indices) {
            m[i] = 0.9f * m[i] + g[i]
            w[i] -= Rate * (m[i] + 1e-4f * w[i])
        }
    }

    /** For each sound, how much more likely than usual it is at every frame (as a logarithm). */
    fun judge(voice: VoiceMap): Array<FloatArray> {
        val out = Array(Out) { FloatArray(voice.size) }
        val x = FloatArray(In + 1)
        val h = FloatArray(Hidden + 1)
        val p = FloatArray(Out)
        val total = often.sum()
        // Half made up for how common they are: rare sounds are easily missed, but they're rare for a reason.
        val usual = FloatArray(Out) { ln(sqrt(often[it] / total)) }
        for (t in 0 until voice.size) {
            see(voice, t, x)
            think(x, h, p)
            for (k in 0 until Out) out[k][t] = ln(p[k] + 1e-4f) - usual[k]
        }
        return out
    }

    /** How well [labels] match what it thinks itself, on average: around 0 or a bit less if they're right, well under if not. */
    fun agrees(voice: VoiceMap, labels: ByteArray): Float {
        val j = judge(voice)
        var total = 0.0
        var n = 0
        for (t in labels.indices) if (labels[t] >= 0) {
            total += j[labels[t].toInt()][t]
            n++
        }
        return if (n == 0) Float.NEGATIVE_INFINITY else (total / n).toFloat()
    }

    private fun see(voice: VoiceMap, t: Int, x: FloatArray) {
        var i = 0
        for (o in Around) {
            val f = (t + o).coerceIn(0, voice.size - 1)
            for (k in 0 until Sound.Dims) x[i++] = voice.colour(f, k)
        }
        x[i++] = voice.onset(t)
        x[i++] = voice.onset(t - 3)
        x[i++] = voice.onset(t + 3)
        x[i] = 1f
    }

    private fun think(x: FloatArray, h: FloatArray, p: FloatArray) {
        for (j in 0 until Hidden) {
            var s = 0f
            val row = j * (In + 1)
            for (i in 0..In) s += a[row + i] * x[i]
            h[j] = kotlin.math.tanh(s)
        }
        h[Hidden] = 1f
        var top = Float.NEGATIVE_INFINITY
        for (k in 0 until Out) {
            var s = 0f
            val row = k * (Hidden + 1)
            for (j in 0..Hidden) s += b[row + j] * h[j]
            p[k] = s
            if (s > top) top = s
        }
        var sum = 0f
        for (k in 0 until Out) {
            p[k] = exp(p[k] - top)
            sum += p[k]
        }
        for (k in 0 until Out) p[k] /= sum
    }

    fun write(out: java.io.DataOutputStream) = listOf(a, b, often).forEach { it.forEach(out::writeFloat) }

    fun read(from: java.io.DataInputStream) = listOf(a, b, often).forEach { w -> for (i in w.indices) w[i] = from.readFloat() }

    private companion object {
        /** The moments looked at, in frames from the one in question. */
        val Around = intArrayOf(-10, -5, -2, 0, 2, 5, 10)
        val In = Around.size * Sound.Dims + 3
        const val Hidden = 32
        val Out = Sound.entries.size
        const val Epochs = 3
        const val Rate = 0.03f
    }
}
