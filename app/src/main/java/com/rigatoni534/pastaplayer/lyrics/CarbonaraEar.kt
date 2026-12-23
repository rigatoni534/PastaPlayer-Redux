package com.rigatoni534.pastaplayer.lyrics

import android.content.Context
import android.net.Uri
import android.os.Process
import android.util.Log
import android.util.LruCache
import com.rigatoni534.pastaplayer.playback.SongDecoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.concurrent.Executors

/**
 * A song listened to: where every line's words are sung (null for a line that wasn't found), how far
 * off the lyrics' own times are all through, and how loud the singer is from moment to moment.
 */
class Performance internal constructor(internal val lines: List<List<Heard>?>, val shiftMs: Long, private val level: ByteArray) {
    /** How loud the voice is at [ms], 0..1. */
    fun loudness(ms: Long): Float {
        fun at(i: Int) = if (i in level.indices) (level[i].toInt() and 255) / 255f else 0f
        val f = (ms / VoiceMap.FrameMs).toInt()
        val t = (ms % VoiceMap.FrameMs) / VoiceMap.FrameMs.toFloat()
        return at(f) + (at(f + 1) - at(f)) * t
    }

    fun toBytes(): ByteArray = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).run {
            writeInt(Version)
            writeLong(shiftMs)
            writeInt(lines.size)
            for (l in lines) {
                writeInt(l?.size ?: -1)
                l?.forEach { h ->
                    writeLong(h.startMs)
                    writeLong(h.endMs)
                    writeInt(h.beats.size)
                    h.beats.forEach(::writeLong)
                }
            }
            writeInt(level.size)
            write(level)
        }
    }.toByteArray()

    companion object {
        /** Goes up when songs should be listened to again. */
        private const val Version = 1

        fun fromBytes(b: ByteArray): Performance? = runCatching {
            DataInputStream(ByteArrayInputStream(b)).run {
                if (readInt() != Version) return null
                val shift = readLong()
                val lines = List(readInt()) {
                    val n = readInt()
                    if (n < 0) null else List(n) { Heard(readLong(), readLong(), List(readInt()) { readLong() }) }
                }
                Performance(lines, shift, ByteArray(readInt()).also(::readFully))
            }
        }.getOrNull()
    }
}

/**
 * Carbonara-Sync's ear: listens to a song on the phone, ahead of the music, and finds its lyrics'
 * words in it. Once per song; what it heard is kept.
 */
object CarbonaraEar {
    private val memory = LruCache<String, Performance>(12)

    /** One song at a time, on a thread that gets out of the music's way. */
    private val thread = Executors.newSingleThreadExecutor { work ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            work.run()
        }, "carbonara-ear").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    private const val Keep = 300

    private fun key(id: String, lyrics: Lyrics) = "$id-${lyrics.lines.map { it.startMs to it.text }.hashCode().toUInt().toString(16)}"

    fun cached(id: String, lyrics: Lyrics): Performance? = memory.get(key(id, lyrics))

    /** Listens to the song at [uri] for its [lyrics], or remembers. Null if there's nothing to find or it can't be read. */
    suspend fun listen(context: Context, id: String, uri: Uri, lyrics: Lyrics, durationMs: Long): Performance? {
        if (!lyrics.synced || lyrics.lines.none(CarbonaraSync::byEar)) return null
        val key = key(id, lyrics)
        memory.get(key)?.let { return it }
        return withContext(thread) {
            memory.get(key)?.let { return@withContext it }
            val dir = File(context.cacheDir, "carbonara")
            val file = File(dir, key)
            val kept = runCatching { if (file.exists()) Performance.fromBytes(file.readBytes()) else null }.getOrNull()
            val heard = kept ?: try {
                hear(context, uri, lyrics, durationMs)?.also { p ->
                    runCatching {
                        dir.mkdirs()
                        file.writeBytes(p.toBytes())
                        val all = dir.listFiles().orEmpty()
                        if (all.size > Keep) all.sortedBy { it.lastModified() }.take(all.size - Keep).forEach { it.delete() }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.i("CarbonaraEar", "Couldn't listen to the song", e)
                null
            }
            heard?.also { memory.put(key, it) }
        }
    }

    private suspend fun hear(context: Context, uri: Uri, lyrics: Lyrics, durationMs: Long): Performance? {
        var ear: VoiceEar? = null
        var rate = 0
        var samples = 0L
        val ok = SongDecoder.decode(context, uri) { chunk ->
            if (rate == 0) rate = chunk.rate
            val e = ear ?: VoiceEar(rate).also {
                ear = it
                // A file whose sound starts a moment in.
                val wait = (chunk.atUs * rate / 1_000_000).coerceIn(0, rate.toLong()).toInt()
                if (wait > 0) it.hear(FloatArray(wait), FloatArray(wait), wait)
            }
            samples += chunk.count
            // The first few packets can still be at the wrong rate; and nobody syncs lyrics to a two-hour mix.
            e.hear(chunk.left, chunk.right, chunk.count)
            chunk.rate == rate && samples < rate * 1_200L
        }
        val voice = ear?.takeIf { ok }?.finish() ?: return null
        if (voice.size < 1_000) return null
        val job = currentCoroutineContext()
        return CarbonaraSync.listen(lyrics.lines, voice, { lyrics.endOf(it, durationMs) }) { job.ensureActive() }
    }
}
