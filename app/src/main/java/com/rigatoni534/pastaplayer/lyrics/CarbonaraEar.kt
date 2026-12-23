package com.rigatoni534.pastaplayer.lyrics

import android.content.Context
import android.net.Uri
import android.os.Process
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.pastaplayer.playback.SongDecoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
class Performance internal constructor(
    internal val lines: List<List<Heard>?>,
    val shiftMs: Long,
    private val level: ByteArray,
    /** The same for the lines' backing vocals. */
    internal val backing: List<List<Heard>?> = emptyList(),
    /** What there was to learn from it. */
    internal val lesson: Lesson? = null,
    /** How many songs had been learned from when it was listened to. */
    internal val knew: Int = 0,
) {
    /** The lesson's a lot to hold on to once it's been learned. */
    internal fun withoutLesson() = Performance(lines, shiftMs, level, backing, null, knew)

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
            writeInt(knew)
            for (all in listOf(lines, backing)) {
                writeInt(all.size)
                for (l in all) {
                    writeInt(l?.size ?: -1)
                    l?.forEach { h ->
                        writeLong(h.startMs)
                        writeLong(h.endMs)
                        writeInt(h.beats.size)
                        h.beats.forEach(::writeLong)
                    }
                }
            }
            writeInt(level.size)
            write(level)
        }
    }.toByteArray()

    companion object {
        /** Goes up when songs should be listened to again. */
        private const val Version = 3

        fun fromBytes(b: ByteArray): Performance? = runCatching {
            DataInputStream(ByteArrayInputStream(b)).run {
                if (readInt() != Version) return null
                val shift = readLong()
                val knew = readInt()
                fun read() = List(readInt()) {
                    val n = readInt()
                    if (n < 0) null else List(n) { Heard(readLong(), readLong(), List(readInt()) { readLong() }) }
                }
                val lines = read()
                val backing = read()
                Performance(lines, shift, ByteArray(readInt()).also(::readFully), backing, knew = knew)
            }
        }.getOrNull()
    }
}

/**
 * Carbonara-Sync's ear: listens to a song on the phone, ahead of the music, and finds its lyrics'
 * words in it. What it heard is kept, and so is what it learned ([Experience]), which makes it better
 * at the next song. Songs it heard back when it knew much less get another listen.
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

    /** How many songs it's learned from. Null until it's looked. Compose state. */
    var learned by mutableStateOf<Int?>(null)
        private set
    private var experience: Experience? = null

    /** Kept with the app's own files, not the cache: it's worth more the longer it's there. */
    private fun experienceFile(context: Context) = File(context.filesDir, "carbonara/experience")

    /** Only on [thread]. */
    private fun experience(context: Context): Experience = experience
        ?: (runCatching { experienceFile(context).takeIf { it.exists() }?.readBytes()?.let(Experience::fromBytes) }.getOrNull() ?: Experience())
            .also {
                experience = it
                learned = it.songs
            }

    /** Finds out how much it's [learned], to show. */
    suspend fun remember(context: Context) {
        withContext(thread) { experience(context) }
    }

    /** Starts over, knowing nothing. */
    suspend fun forget(context: Context) = withContext(thread) {
        experienceFile(context).delete()
        experience = Experience()
        learned = 0
    }

    private fun learn(context: Context, id: String, lesson: Lesson) {
        val x = experience(context)
        if (!x.learn(id, lesson)) return
        learned = x.songs
        runCatching {
            // Written whole or not at all.
            val file = experienceFile(context)
            file.parentFile?.mkdirs()
            val next = File(file.path + ".new")
            next.writeBytes(x.toBytes())
            next.renameTo(file)
        }.onFailure { Log.w("CarbonaraEar", "Couldn't keep what it learned", it) }
    }

    /** Whether it knows so much more now than when it heard [p] that it's worth another go. */
    fun outgrown(p: Performance, songs: Int = learned ?: 0) = p.knew < 20 && songs >= p.knew * 3 + 6

    private fun key(id: String, lyrics: Lyrics) = "$id-${lyrics.lines.map { it.startMs to it.text }.hashCode().toUInt().toString(16)}"

    fun cached(id: String, lyrics: Lyrics): Performance? = memory.get(key(id, lyrics))

    /** What it heard before, if anything. */
    suspend fun recall(context: Context, id: String, lyrics: Lyrics): Performance? {
        val key = key(id, lyrics)
        return memory.get(key) ?: withContext(Dispatchers.IO) {
            runCatching { File(File(context.cacheDir, "carbonara"), key).takeIf { it.exists() }?.readBytes()?.let(Performance::fromBytes) }.getOrNull()
        }?.also { memory.put(key, it) }
    }

    /** Listens to the song at [uri] for its [lyrics], or remembers. Null if there's nothing to find or it can't be read. */
    suspend fun listen(context: Context, id: String, uri: Uri, lyrics: Lyrics, durationMs: Long): Performance? {
        if (!lyrics.synced || lyrics.lines.none(CarbonaraSync::byEar)) return null
        val key = key(id, lyrics)
        memory.get(key)?.takeIf { !outgrown(it) }?.let { return it }
        return withContext(thread) {
            val songs = experience(context).songs
            memory.get(key)?.takeIf { !outgrown(it, songs) }?.let { return@withContext it }
            val dir = File(context.cacheDir, "carbonara")
            val file = File(dir, key)
            val kept = runCatching { if (file.exists()) Performance.fromBytes(file.readBytes()) else null }.getOrNull()
            val again = kept != null && outgrown(kept, songs)
            val heard = kept?.takeIf { !again } ?: try {
                hear(context, uri, lyrics, durationMs)?.let { p ->
                    p.lesson?.let { learn(context, id, it) }
                    p.withoutLesson()
                }?.also { p ->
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
                kept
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
        val song = ear?.takeIf { ok }?.finish() ?: return null
        if (song.voice.size < 1_000) return null
        val job = currentCoroutineContext()
        val x = experience(context)
        return CarbonaraSync.listen(lyrics.lines, song, { lyrics.endOf(it, durationMs) }, x.expect(), x.songs) { job.ensureActive() }
    }
}
