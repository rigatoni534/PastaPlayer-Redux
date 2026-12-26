package com.rigatoni534.pastaplayer.lyrics

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/** What one song taught: what [SoundNet] noticed at some of its moments, which sound each turned out to be, and how much it [agrees] that they were. */
class Lesson internal constructor(internal val noticed: FloatArray, internal val labels: ByteArray, internal val agrees: Float)

/**
 * Everything Carbonara-Sync has learned on this phone, from the songs on it, on top of what
 * [SoundNet] was taught beforehand: how that shows in the voices this phone's owner listens to. It
 * never leaves the phone.
 */
class Experience {
    private val net = SoundNet.taught

    /** How it tells sounds apart by now. */
    internal val verdict = net.taughtVerdict.copy()

    /** The songs it's learned from. */
    private val heard = LinkedHashSet<String>()
    val songs: Int get() = heard.size

    /** Takes in what [song] taught, if it's new and makes sense. Returns whether it did. */
    fun learn(song: String, lesson: Lesson): Boolean {
        if (song in heard || !trusts(lesson)) return false
        verdict.learn(lesson.noticed, lesson.labels, net.taughtVerdict, Times, Rate, Pull, song.hashCode())
        heard += song
        return true
    }

    /**
     * Whether a song's words really seem to be in it. The lyrics can be for another version, or
     * another song: there's nothing right to learn from those.
     */
    internal fun trusts(l: Lesson) = l.labels.size > 500 && l.agrees > Enough

    fun toBytes(): ByteArray = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).run {
            writeInt(Version)
            verdict.write(this)
            writeInt(heard.size)
            heard.forEach(::writeUTF)
        }
    }.toByteArray()

    companion object {
        /** Goes up when [SoundNet] is taught anew, as what was learned on top of the old one means nothing then. */
        private const val Version = 2

        /** How often it goes over a song, how much it takes from it, how much it's pulled back to what it was taught, and how well a song has to agree. */
        private const val Times = 2
        private const val Rate = 0.0003f
        private const val Pull = 0.005f
        private const val Enough = 1.35f

        fun fromBytes(b: ByteArray): Experience? = runCatching {
            DataInputStream(ByteArrayInputStream(b)).run {
                if (readInt() != Version) return null
                Experience().apply {
                    verdict.read(this@run)
                    repeat(readInt()) { heard += readUTF() }
                }
            }
        }.getOrNull()
    }
}
