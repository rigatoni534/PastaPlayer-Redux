package com.rigatoni534.pastaplayer.playback

import android.util.Log
import java.io.File
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import javax.swing.SwingUtilities

/** Where the sound goes. Counts in frames (one sample for each side). */
private interface Speaker {
    /** Frames taken so far. */
    val written: Long
    /** Frames heard so far. */
    val heard: Long
    /** Frames it has room for right now. */
    val room: Int
    fun write(bytes: ByteArray, offset: Int, frames: Int): Int
    fun start()
    fun stop()
    /** Drops what hasn't been heard. */
    fun flush()
    fun close() = Unit
}

/** The output called [name], or the PC's own choice. */
private class RealSpeaker(name: String?) : Speaker {
    private val line: SourceDataLine = AudioFormat(PcSound.Rate.toFloat(), 16, 2, true, false).let { f ->
        val on = name?.let(Outputs::mixer)
        (if (on != null) AudioSystem.getSourceDataLine(f, on) else AudioSystem.getSourceDataLine(f)).apply { open(f, PcSound.Rate * 4 / 5) }
    }
    override var written = 0L
        private set
    private val waiting get() = ((line.bufferSize - line.available()) / 4).coerceAtLeast(0)
    override val heard get() = written - waiting
    override val room get() = line.available() / 4
    override fun write(bytes: ByteArray, offset: Int, frames: Int): Int = (line.write(bytes, offset, frames * 4) / 4).also { written += it }
    override fun start() = line.start()
    override fun stop() = line.stop()
    override fun flush() = line.flush()
    override fun close() = line.close()
}

/** For a computer with nothing to hear it on: the song still goes by. */
private class SilentSpeaker : Speaker {
    private var since: Long? = null
    private var before = 0L
    override var written = 0L
        private set
    override val heard: Long get() = minOf(written, before + (since?.let { (System.nanoTime() - it) * PcSound.Rate / 1_000_000_000 } ?: 0L))
    override val room get() = (PcSound.Rate / 5 - (written - heard)).toInt().coerceAtLeast(0)
    override fun write(bytes: ByteArray, offset: Int, frames: Int) = frames.also { written += it }
    override fun start() { if (since == null) since = System.nanoTime() }
    override fun stop() { before = heard; since = null }
    override fun flush() { before = written; if (since != null) since = System.nanoTime() }
}

/**
 * Plays files, one into the next without a gap. A thread of its own reads them ahead a fifth of a
 * second; what happens is reported on the UI thread, about the song's [Song.ticket].
 */
class PcSound(private val listener: Listener) {
    /** A song to play. Every one gets a new number, so old news about another can be told apart. */
    class Song(val ticket: Int, val file: File?, val fromMs: Long = 0L)

    interface Listener {
        fun onOpened(ticket: Int, durationMs: Long, tags: Map<String, String>)
        /** The song put on with [next] can now be heard. */
        fun onMovedOn(ticket: Int)
        fun onEnded(ticket: Int)
        fun onFailed(ticket: Int)
    }

    private val lock = Object()
    private var wanted: Song? = null
    private var stopped = false
    private var following: Song? = null
    private var playing = false

    @Volatile var volume = 1f

    /** Which output to play on (null: the PC's own choice). Counts from the next [put] on. */
    @Volatile var output: String? = null
    private var openOutput: String? = null

    /** Which song is heard from which frame on. */
    private class Stretch(val song: Song, val from: Long)

    @Volatile private var stretches = emptyList<Stretch>()
    @Volatile private var speaker: Speaker? = null

    init {
        Thread(::work, "pasta-sound").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    /** Puts [song] on right now, instead of whatever's on. */
    fun put(song: Song) = synchronized(lock) {
        wanted = song
        stopped = false
        following = null
        stretches = emptyList()
        lock.notifyAll()
    }

    fun silence() = synchronized(lock) {
        wanted = null
        following = null
        stopped = true
        lock.notifyAll()
    }

    /**
     * What plays by itself when the song that's on is over (null: nothing). False if the one from
     * before is already on its way to the speakers: too late to change it without a jump.
     */
    fun next(song: Song?): Boolean = synchronized(lock) {
        following = song
        lock.notifyAll()
        stretches.size <= 1
    }

    fun play(on: Boolean) = synchronized(lock) {
        playing = on
        speaker?.let { if (on) it.start() else it.stop() }
        lock.notifyAll()
    }

    // ---- Where it is ----

    private var shown = 0.0
    private var shownAt = 0L
    private var shownFor = -1

    /**
     * How far song [ticket] is, in ms, or null if it isn't on yet. Speakers only say so in steps, so
     * in between it runs on by the clock (lyrics move every frame).
     */
    fun position(ticket: Int): Long? {
        val s = speaker ?: return null
        val at = stretches.firstOrNull { it.song.ticket == ticket } ?: return null
        val raw = at.song.fromMs + ((s.heard - at.from).coerceAtLeast(0) * 1000.0 / Rate)
        val now = System.nanoTime()
        val guess = shown + (now - shownAt) / 1e6
        shown = if (shownFor != ticket || !playing || kotlin.math.abs(guess - raw) > 60) raw else guess + (raw - guess) * 0.04
        shownFor = ticket
        shownAt = now
        return shown.toLong()
    }

    // ---- The thread ----

    private var file: SoundFile? = null
    private var song: Song? = null
    private var heard = -1

    private fun say(what: Listener.() -> Unit) = SwingUtilities.invokeLater { listener.what() }

    private fun open(s: Song): SoundFile? = try {
        SoundFile(checkNotNull(s.file) { "The file is gone" }).also {
            try {
                it.startSound(Rate)
                if (s.fromMs > 0) it.seek(s.fromMs * 1000)
            } catch (e: Throwable) {
                it.close()
                throw e
            }
            val (length, tags) = it.durationMs to it.tags
            say { onOpened(s.ticket, length, tags) }
        }
    } catch (e: Throwable) {
        Log.w("PcSound", "Couldn't play ${s.file?.name}", e)
        null
    }

    private fun work() {
        var bytes = ByteArray(0)
        var have = 0
        var done = 0
        var gain = volume * 32767f
        val eq = EqFilter(Rate, 2)
        while (true) {
            // Something else to put on, or stop?
            var fresh: Song? = null
            var stop = false
            synchronized(lock) {
                while (wanted == null && !stopped && (file == null || !playing)) lock.wait()
                fresh = wanted.also { wanted = null }
                stop = stopped.also { stopped = false }
            }
            if (fresh != null || stop) {
                file?.close()
                file = null
                have = 0
                done = 0
                speaker?.stop()
                speaker?.flush()
                if (speaker != null && output != openOutput) {
                    speaker?.close()
                    speaker = null
                }
                val s = speaker ?: if (fresh != null) newSpeaker() else null
                song = fresh
                heard = fresh?.ticket ?: -1
                synchronized(lock) { if (wanted == null) stretches = if (fresh != null && s != null) listOf(Stretch(fresh, s.written)) else emptyList() }
                fresh?.let { f ->
                    file = open(f)
                    if (file == null) say { onFailed(f.ticket) }
                }
                synchronized(lock) { if (playing && file != null) s?.start() }
                continue
            }
            val s = speaker ?: continue
            val f = file ?: continue
            // The song after can be heard now.
            stretches.lastOrNull { s.heard >= it.from }?.let { now ->
                if (now.song.ticket != heard) {
                    heard = now.song.ticket
                    synchronized(lock) { stretches = stretches.filter { it.from >= now.from } }
                    say { onMovedOn(now.song.ticket) }
                }
            }
            if (done < have) {
                val n = minOf(s.room, (have - done) / 4)
                if (n <= 0) {
                    pause(8)
                    continue
                }
                done += s.write(bytes, done, n) * 4
                continue
            }
            if (runCatching { f.read() }.getOrDefault(false)) {
                have = f.count * 4
                done = 0
                if (bytes.size < have) bytes = ByteArray(have)
                eq.run(arrayOf(f.left, f.right), f.count)
                // Glides to a new volume over the block; a jump would click.
                val to = volume * 32767f
                val step = if (f.count > 0) (to - gain) / f.count else 0f
                for (i in 0 until f.count) {
                    val v = gain + step * (i + 1)
                    val l = (f.left[i] * v).toInt().coerceIn(-32768, 32767)
                    val r = (f.right[i] * v).toInt().coerceIn(-32768, 32767)
                    bytes[i * 4] = l.toByte()
                    bytes[i * 4 + 1] = (l shr 8).toByte()
                    bytes[i * 4 + 2] = r.toByte()
                    bytes[i * 4 + 3] = (r shr 8).toByte()
                }
                gain = to
                continue
            }
            // That was all of it. On into the next one, if there is one, else let it ring out.
            val then = synchronized(lock) {
                if (wanted != null) null
                else following.also { n -> following = null; if (n != null) stretches = stretches + Stretch(n, s.written) }
            }
            if (then != null) {
                f.close()
                song = then
                file = open(then)
                if (file == null) say { onFailed(then.ticket) }
                continue
            }
            if (s.heard < s.written) {
                pause(8)
                continue
            }
            f.close()
            file = null
            val over = song
            if (over != null) say { onEnded(over.ticket) }
        }
    }

    /** Waits a moment, unless there's something to do. */
    private fun pause(ms: Long) = synchronized(lock) { if (wanted == null && !stopped) lock.wait(ms) }

    private fun newSpeaker(): Speaker {
        val on = output
        openOutput = on
        return (runCatching { RealSpeaker(on) }.recoverCatching { if (on == null) throw it else RealSpeaker(null) }.getOrElse {
            Log.w("PcSound", "Nothing to play sound on", it)
            SilentSpeaker()
        }).also { speaker = it }
    }

    companion object {
        const val Rate = 48_000
    }
}
