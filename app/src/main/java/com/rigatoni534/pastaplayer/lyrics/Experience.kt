package com.rigatoni534.pastaplayer.lyrics

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * What one song taught: which sound every moment of [voice] turned out to be ([labels], -1 for none),
 * how each [Sound] looked all in all (added up over [count] frames), and how long vowels took.
 */
class Lesson internal constructor(
    internal val voice: VoiceMap,
    internal val labels: ByteArray,
    internal val sum: Array<FloatArray>,
    internal val count: FloatArray,
    internal val vowel: Float,
) {
    /** How [bands] of sound [s] looked, on average. */
    internal fun look(s: Sound, vararg bands: Int): Float =
        bands.map { sum[s.ordinal][it] }.sum() / bands.size / count[s.ordinal].coerceAtLeast(1f)
}

/** What to expect of a song before hearing it: each sound's look, vowels' length, and a [net] that knows sounds (if it's any good yet). */
internal class Expectation(val mean: Array<FloatArray>, val vowel: Float, val net: SoundNet?)

/**
 * Everything Carbonara-Sync has learned from the songs it's listened to: what sounds look like in
 * music, averaged, and a small neural net ([SoundNet]) that's trained a bit more by every song. All
 * of it is made on this phone from the songs on it, and stays there.
 */
class Experience {
    private val sum = Array(Sound.entries.size) { FloatArray(Sound.Dims) }
    private val count = FloatArray(Sound.entries.size)
    private var vowel = 14f
    private val net = SoundNet()

    /** The songs it's learned from. */
    private val heard = LinkedHashSet<String>()
    val songs: Int get() = heard.size

    internal fun expect(): Expectation = Expectation(
        Array(sum.size) { s ->
            val n = minOf(count[s] * 0.05f, 900f)
            FloatArray(Sound.Dims) { k ->
                // Never quite lets go of what it knew at first, so a few odd songs can't lead it astray.
                (Sound.entries[s].like[k] * 600f + (if (n > 0) sum[s][k] / count[s] * n else 0f)) / (600f + n)
            }
        },
        vowel,
        net.takeIf { songs > 0 },
    )

    /** Takes in what [song] taught, if it's new and makes sense. Returns whether it did. */
    fun learn(song: String, lesson: Lesson): Boolean {
        if (song in heard || !trusts(lesson)) return false
        for (s in sum.indices) {
            for (k in sum[s].indices) sum[s][k] += lesson.sum[s][k]
            count[s] += lesson.count[s]
            // Full up: older songs fade.
            if (count[s] > 400_000f) {
                val f = 400_000f / count[s]
                for (k in sum[s].indices) sum[s][k] *= f
                count[s] = 400_000f
            }
        }
        val n = minOf(songs, 8)
        vowel = (vowel * n + lesson.vowel) / (n + 1)
        net.learn(lesson.voice, lesson.labels, song.hashCode())
        heard += song
        return true
    }

    /**
     * Whether a song's words really seem to be in it. The lyrics can be for another version, or
     * another song: there's nothing right to learn from those.
     */
    internal fun trusts(l: Lesson): Boolean {
        if (l.count[Sound.A.ordinal] < 100) return false
        // At first there's just this to go by: S should hiss more than A does.
        if (songs < Novice) return l.count[Sound.Hiss.ordinal] >= 60 && l.look(Sound.Hiss, 7, 8) - l.look(Sound.A, 7, 8) > 0.25f
        // Later it knows sounds itself, and can tell whether these are the ones the words should make.
        return net.agrees(l.voice, l.labels) > -0.8f
    }

    fun toBytes(): ByteArray = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).run {
            writeInt(Version)
            sum.forEach { it.forEach(::writeFloat) }
            count.forEach(::writeFloat)
            writeFloat(vowel)
            net.write(this)
            writeInt(heard.size)
            heard.forEach(::writeUTF)
        }
    }.toByteArray()

    companion object {
        /** Goes up when the sounds change, as what was learned about the old ones means nothing then. */
        private const val Version = 1

        /** Until it's learned from this many songs, it can't judge by itself. */
        internal const val Novice = 5

        fun fromBytes(b: ByteArray): Experience? = runCatching {
            DataInputStream(ByteArrayInputStream(b)).run {
                if (readInt() != Version) return null
                Experience().apply {
                    for (s in sum) for (k in s.indices) s[k] = readFloat()
                    for (s in count.indices) count[s] = readFloat()
                    vowel = readFloat()
                    net.read(this@run)
                    repeat(readInt()) { heard += readUTF() }
                }
            }
        }.getOrNull()
    }
}
