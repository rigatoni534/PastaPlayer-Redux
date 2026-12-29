package com.rigatoni534.pastaplayer.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

/**
 * PastaPlayer's own equalizer: ten bands an octave apart, the same on every device. What's set here is heard a moment
 * later in whatever plays; the players run their sound through an [EqFilter].
 */
object Equalizer {
    /** The middle of each band, in Hz. */
    val Bands = listOf(31, 62, 125, 250, 500, 1_000, 2_000, 4_000, 8_000, 16_000)
    /** How far a band goes up or down, in dB. */
    const val Most = 12f

    val Flat = List(Bands.size) { 0f }

    class Preset(val name: String, vararg gains: Float) { val gains = gains.toList() }

    val Presets = listOf(
        Preset("Flat", 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        Preset("Bass boost", 6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f),
        Preset("Less bass", -6f, -5f, -4f, -2f, 0f, 0f, 0f, 0f, 0f, 0f),
        Preset("Treble boost", 0f, 0f, 0f, 0f, 0f, 1f, 2f, 4f, 5f, 6f),
        Preset("Vocals", -3f, -2f, -1f, 1f, 3f, 4f, 3.5f, 2f, 0f, -1f),
        Preset("Late night", 4f, 3f, 1.5f, 0f, 0f, 0f, 0f, 1f, 2f, 3f),
        Preset("Rock", 4f, 3f, 2f, 0f, -1f, -1f, 1f, 2.5f, 3.5f, 4f),
        Preset("Pop", -1f, 0f, 1.5f, 3f, 3.5f, 2f, 0.5f, 0f, 1f, 1.5f),
        Preset("Hip-hop", 5f, 4.5f, 2.5f, 1.5f, -0.5f, -0.5f, 1f, 0.5f, 1.5f, 2.5f),
        Preset("Electronic", 4.5f, 4f, 1.5f, 0f, -1.5f, 1f, 0.5f, 1.5f, 3.5f, 4.5f),
        Preset("Acoustic", 3.5f, 3f, 2f, 1f, 1.5f, 1.5f, 2.5f, 3f, 2.5f, 1.5f),
    )

    /** What the players should do now. Never changed, only replaced. */
    @Volatile
    internal var wanted: List<Float> = Flat
        private set

    fun use(on: Boolean, gains: List<Float>) {
        wanted = if (on) tidy(gains) else Flat
    }

    /** [gains] with one for every band, none of them too much. */
    fun tidy(gains: List<Float>) = List(Bands.size) { i -> (gains.getOrNull(i)?.takeIf { it.isFinite() } ?: 0f).coerceIn(-Most, Most) }

    fun write(gains: List<Float>) = gains.joinToString(";")
    fun read(text: String) = tidy(text.split(';').map { it.toFloatOrNull() ?: 0f })

    /** How much louder or softer (in dB) [gains] make a tone of [hz], in sound with [rate] samples a second. */
    fun response(gains: List<Float>, hz: Float, rate: Int = 48_000): Float {
        var all = 0.0
        val shape = Shape()
        val w = 2 * PI * hz / rate
        for (i in Bands.indices) if (gains[i] != 0f && shape.set(Bands[i], gains[i], rate)) all += shape.db(w)
        return all.toFloat()
    }

    /** The most [gains] boost anything, in dB: neighbouring bands add up. */
    internal fun peak(gains: List<Float>, rate: Int): Float {
        if (gains.all { it <= 0f }) return 0f
        var most = 0f
        var hz = 20f
        while (hz < minOf(20_000f, rate * 0.49f)) {
            most = maxOf(most, response(gains, hz, rate))
            hz *= 1.06f
        }
        return most
    }
}

/** One band's numbers: a bell around its middle (the peaking filter of Robert Bristow-Johnson's cookbook). */
internal class Shape {
    var b0 = 1.0; var b1 = 0.0; var b2 = 0.0; var a1 = 0.0; var a2 = 0.0

    /** False if sound with so few samples has nothing up there. */
    fun set(hz: Int, db: Float, rate: Int): Boolean {
        if (hz > rate * 0.45) return false
        val a = 10.0.pow(db / 40.0)
        val w = 2 * PI * hz / rate
        val alpha = sin(w) / (2 * Q)
        val a0 = 1 + alpha / a
        b0 = (1 + alpha * a) / a0
        b1 = -2 * cos(w) / a0
        b2 = (1 - alpha * a) / a0
        a1 = b1
        a2 = (1 - alpha / a) / a0
        return true
    }

    /** What it does to a tone at [w] (radians a sample), in dB. */
    fun db(w: Double): Double {
        fun size(c0: Double, c1: Double, c2: Double): Double {
            val re = c0 + c1 * cos(w) + c2 * cos(2 * w)
            val im = c1 * sin(w) + c2 * sin(2 * w)
            return re * re + im * im
        }
        return 10 * log10(size(b0, b1, b2) / size(1.0, a1, a2))
    }

    private companion object {
        /** An octave wide. */
        const val Q = 1.41
    }
}

/**
 * Does what the [Equalizer] is set to to sound that goes through it, with [rate] samples a second. Changes glide in, so
 * there's no click. Boosting turns everything down as much as it could add, so nothing distorts. Set flat, the sound
 * comes out exactly as it went in.
 */
class EqFilter(private val rate: Int, private val channels: Int, private val wanted: () -> List<Float> = { Equalizer.wanted }) {
    private val bands = Equalizer.Bands.size
    private val now = FloatArray(bands)
    private var target: List<Float> = Equalizer.Flat
    private var room = 1f
    private var roomTarget = 1f
    private val shapes = Array(bands) { Shape() }
    private val used = BooleanArray(bands)
    /** Two numbers of memory for every band of every channel. */
    private val memory = Array(channels) { DoubleArray(bands * 2) }

    init {
        // A new song starts out the way it should sound.
        aim(wanted())
        for (b in 0 until bands) now[b] = target[b]
        room = roomTarget
        shape()
    }

    /** Whether it's changing anything. */
    val busy: Boolean get() = room != 1f || now.any { it != 0f }

    private fun aim(at: List<Float>) {
        target = at
        roomTarget = 10f.pow(-Equalizer.peak(at, rate) / 20)
    }

    private fun shape() {
        for (b in 0 until bands) used[b] = now[b] != 0f && shapes[b].set(Equalizer.Bands[b], now[b], rate)
    }

    /** Changes the first [frames] samples of each of [sound]'s channels. */
    fun run(sound: Array<FloatArray>, frames: Int) {
        val want = wanted()
        if (want !== target) aim(want)
        if (!busy && target.all { it == 0f }) return
        var at = 0
        while (at < frames) {
            val n = minOf(Step, frames - at)
            val before = room
            glide(n)
            for (c in 0 until channels) {
                val s = sound[c]
                val m = memory[c]
                for (i in 0 until n) s[at + i] *= before + (room - before) * (i + 1) / n
                for (b in 0 until bands) {
                    if (!used[b]) {
                        m[b * 2] = 0.0
                        m[b * 2 + 1] = 0.0
                        continue
                    }
                    val f = shapes[b]
                    var z1 = m[b * 2]
                    var z2 = m[b * 2 + 1]
                    for (i in at until at + n) {
                        val x = s[i].toDouble()
                        val y = f.b0 * x + z1
                        z1 = f.b1 * x - f.a1 * y + z2
                        z2 = f.b2 * x - f.a2 * y
                        s[i] = y.toFloat()
                    }
                    // Numbers next to nothing take a processor ages.
                    m[b * 2] = if (abs(z1) < 1e-20) 0.0 else z1
                    m[b * 2 + 1] = if (abs(z2) < 1e-20) 0.0 else z2
                }
            }
            at += n
        }
    }

    /** A little closer to what's wanted, over [n] samples. */
    private fun glide(n: Int) {
        val part = (n / (rate * 0.02f)).coerceAtMost(1f)
        var moved = false
        for (b in 0 until bands) {
            val gap = target[b] - now[b]
            if (gap == 0f) continue
            now[b] = if (abs(gap) < 0.02f) target[b] else now[b] + gap * part
            moved = true
        }
        val gap = roomTarget - room
        if (gap != 0f) room = if (abs(gap) < 0.001f) roomTarget else room + gap * part
        if (moved) shape()
    }

    private companion object {
        /** Samples between two steps of a glide. */
        const val Step = 64
    }
}
