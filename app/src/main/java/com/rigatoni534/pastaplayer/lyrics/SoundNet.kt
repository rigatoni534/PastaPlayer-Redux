package com.rigatoni534.pastaplayer.lyrics

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * A small neural net that hears which [Sound] is being sung at every moment of a song. Unlike
 * Carbonara-Sync 1.5's, which started from nothing on every phone, it's been taught beforehand:
 * by 59 hours of people reading aloud (LibriSpeech), sped up, stretched, tuned to notes, echoed and
 * buried under music, so it knows a voice when the band's as loud as the singer.
 *
 * It looks at about a second around each moment: one layer that takes in the voice's colour, a few
 * that each look further to either side than the last (every channel on its own, then all of them
 * together), and one that says how likely every sound is.
 */
internal class SoundNet private constructor(from: DataInputStream) {
    private class Around(val weights: FloatArray, val bias: FloatArray, val far: Int)
    private class Mix(val weights: FloatArray, val bias: FloatArray, val inputs: Int, val outputs: Int)

    private val width = from.readInt()
    private val first: Mix
    private val firstReach: Int
    private val around: List<Around>
    private val mix: List<Mix>
    private val last: Verdict

    /** How common each sound is in talking, as a logarithm. */
    private val common: FloatArray

    init {
        fun floats(n: Int) = FloatArray(n) { from.readFloat() }

        /** Weights are kept in a byte each, with a scale for every output. */
        fun weights(outputs: Int, inputs: Int): FloatArray {
            val out = FloatArray(outputs * inputs)
            for (o in 0 until outputs) {
                val scale = from.readFloat()
                for (i in 0 until inputs) out[o * inputs + i] = from.readByte() * scale
            }
            return out
        }
        firstReach = from.readInt()
        first = Mix(weights(width, VoiceMap.Bands * firstReach), floats(width), VoiceMap.Bands * firstReach, width)
        val blocks = from.readInt()
        val a = ArrayList<Around>()
        val m = ArrayList<Mix>()
        repeat(blocks) {
            val far = from.readInt()
            a += Around(weights(width, Reach), floats(width), far)
            m += Mix(weights(width, width), floats(width), width, width)
        }
        around = a
        mix = m
        last = Verdict(weights(Sound.Real, width), floats(Sound.Real))
        common = floats(Sound.Real)
    }

    /** What it says before it's learned anything on this phone. */
    val taughtVerdict: Verdict get() = last

    /**
     * The net's last layer, which turns what it noticed into sounds. It's the part that goes on
     * learning, from the songs on this phone.
     */
    inner class Verdict(val weights: FloatArray, val bias: FloatArray) {
        fun copy() = Verdict(weights.copyOf(), bias.copyOf())

        fun of(noticed: FloatArray, frame: Int, p: FloatArray) {
            val row = frame * width
            var top = Float.NEGATIVE_INFINITY
            for (o in p.indices) {
                var s = bias[o]
                val w = o * width
                for (i in 0 until width) s += noticed[row + i] * weights[w + i]
                p[o] = s
                if (s > top) top = s
            }
            var sum = 0f
            for (o in p.indices) {
                p[o] = exp(p[o] - top)
                sum += p[o]
            }
            for (o in p.indices) p[o] /= sum
        }

        /**
         * One lesson: [labels] says which sound each of [noticed]'s frames was, or -1. It never strays
         * far from [home], so a song that was misheard can't undo what it was taught.
         */
        fun learn(noticed: FloatArray, labels: ByteArray, home: Verdict, times: Int, rate: Float, pull: Float, seed: Int) {
            val frames = labels.indices.filter { labels[it] >= 0 }.toMutableList()
            val p = FloatArray(Sound.Real)
            val rnd = java.util.Random(seed.toLong())
            repeat(times) {
                frames.shuffle(rnd)
                for ((n, t) in frames.withIndex()) {
                    of(noticed, t, p)
                    val row = t * width
                    val y = labels[t].toInt()
                    for (o in p.indices) {
                        val g = (p[o] - (if (o == y) 1f else 0f)) * rate
                        if (g < 1e-6f && g > -1e-6f) continue
                        val w = o * width
                        for (i in 0 until width) weights[w + i] -= g * noticed[row + i]
                        bias[o] -= g
                    }
                    if (n % 64 == 63) {
                        for (i in weights.indices) weights[i] += (home.weights[i] - weights[i]) * pull
                        for (i in bias.indices) bias[i] += (home.bias[i] - bias[i]) * pull
                    }
                }
            }
        }

        /** How well [labels] match what it thinks itself, on average: how much likelier than usual it finds each. */
        fun agrees(noticed: FloatArray, labels: ByteArray): Float {
            val p = FloatArray(Sound.Real)
            var sum = 0.0
            var n = 0
            for (t in labels.indices) if (labels[t] > 0) {
                of(noticed, t, p)
                sum += ln(p[labels[t].toInt()] + Doubt) - common[labels[t].toInt()]
                n++
            }
            return if (n == 0) Float.NEGATIVE_INFINITY else (sum / n).toFloat()
        }

        fun write(out: java.io.DataOutputStream) = listOf(weights, bias).forEach { it.forEach(out::writeFloat) }

        fun read(from: DataInputStream) = listOf(weights, bias).forEach { w -> for (i in w.indices) w[i] = from.readFloat() }
    }

    /** For every sound, how much likelier than usual it is at every frame of what's been [noticed] (as a logarithm). */
    fun judge(noticed: FloatArray, by: Verdict): Array<FloatArray> {
        val n = noticed.size / width
        val out = Array(Sound.Real) { FloatArray(n) }
        val p = FloatArray(Sound.Real)
        for (t in 0 until n) {
            by.of(noticed, t, p)
            val voiced = 1f - p[0] + 1e-6f
            out[0][t] = ln(p[0] + Unsure) - common[0]
            // Whether anyone's singing, and which sound it'd be if so, are two questions.
            val v = Voiced * (ln(voiced + Unsure) - ln(1f - exp(common[0])))
            for (o in 1 until p.size) out[o][t] = v + Which * ln(p[o] / voiced * exp(-common[o]) * (1f - exp(common[0])) + Doubted)
        }
        return out
    }

    /** From what it [judged]: whether somebody's singing at [frame]. */
    fun sung(judged: Array<FloatArray>, frame: Int) = exp(judged[0][frame] + common[0]) - Unsure < 0.5f

    /** Only the frames of [noticed] that have a label in [labels], and not more than [most] of them. */
    fun some(noticed: FloatArray, labels: ByteArray, most: Int, seed: Int): Pair<FloatArray, ByteArray> {
        val frames = labels.indices.filter { labels[it] >= 0 }.shuffled(java.util.Random(seed.toLong())).take(most)
        val out = FloatArray(frames.size * width)
        for ((i, f) in frames.withIndex()) noticed.copyInto(out, i * width, f * width, (f + 1) * width)
        return out to ByteArray(frames.size) { labels[frames[it]] }
    }

    /** Listens: what it notices at every frame of [voice], for a [Verdict] to make sounds of. */
    fun listen(voice: VoiceMap, check: () -> Unit = {}): FloatArray {
        val out = FloatArray(voice.size * width)
        // In pieces that overlap by as far as it sees, so a long song doesn't take much memory.
        val see = firstReach / 2 + around.sumOf { it.far * (Reach / 2) }
        var at = 0
        while (at < voice.size) {
            check()
            val end = minOf(at + Piece, voice.size)
            think(voice, at - see, end + see, see, end - at, at, out)
            at = end
        }
        return out
    }

    private fun think(voice: VoiceMap, from: Int, to: Int, skip: Int, count: Int, at: Int, out: FloatArray) {
        val n = to - from
        val c = width
        var x = FloatArray(n * c)
        val seen = FloatArray(first.inputs)
        for (t in 0 until n) {
            voice.around(from + t, firstReach, seen)
            for (o in 0 until c) {
                var s = first.bias[o]
                val row = o * first.inputs
                for (i in seen.indices) s += seen[i] * first.weights[row + i]
                x[t * c + o] = if (s > 0) s else 0f
            }
        }
        val h = FloatArray(c)
        for (k in around.indices) {
            val a = around[k]
            val m = mix[k]
            val y = x.copyOf()
            for (t in 0 until n) {
                a.bias.copyInto(h)
                for (r in 0 until Reach) {
                    val f = t + (r - Reach / 2) * a.far
                    if (f < 0 || f >= n) continue
                    val row = f * c
                    for (o in 0 until c) h[o] += x[row + o] * a.weights[o * Reach + r]
                }
                val row = t * c
                for (o in 0 until c) y[row + o] += m.bias[o]
                for (i in 0 until c) {
                    val v = h[i]
                    if (v <= 0f) continue
                    val w = i * c
                    // Turned on its side, so this is one straight run through memory.
                    for (o in 0 until c) y[row + o] += v * m.weights[w + o]
                }
            }
            x = y
        }
        for (i in 0 until count * c) out[at * c + i] = max(x[skip * c + i], 0f)
    }

    companion object {
        /** It can always be wrong: about whether anyone's singing, and about which sound it is. */
        private const val Unsure = 0.15f
        private const val Doubted = 0.02f

        /** How much each of those two says: which sound it is counts for more than whether anyone's singing. */
        private const val Voiced = 0.25f
        private const val Which = 0.8f

        /** How many moments each layer looks at. */
        private const val Reach = 7
        private const val Piece = 2_000

        private const val Doubt = 1e-3f

        val taught: SoundNet by lazy {
            SoundNet(DataInputStream(ByteArrayInputStream(SoundNet::class.java.getResourceAsStream("/carbonara/ear")!!.use { it.readBytes() })))
        }
    }
}
