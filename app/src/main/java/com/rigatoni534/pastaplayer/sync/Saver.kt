package com.rigatoni534.pastaplayer.sync

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.Closeable
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

/** A song file on its way here, from byte [start] of [total]. */
class SavePart(val total: Long, val start: Long, val body: InputStream, private val end: () -> Unit = {}) : Closeable {
    override fun close() = end()
}

/** That device hasn't got the song. */
class NotThere : IOException("It isn't on that device any more")

/** The file isn't the one that was half fetched: start over. */
class FileChanged : IOException("The file changed")

/** Where songs to be saved come from. A "from" is "device/number". */
interface SaveSource {
    fun open(from: String, at: Long): SavePart
    /** Null if it has none. */
    fun cover(from: String): ByteArray?
    suspend fun lyrics(from: String): String?
}

/** How full saving may make the device: a good bit is always left for the TV itself. */
object SaveRoom {
    private const val Least = 500L * 1024 * 1024

    /** What's never used, on a device with [total] bytes of storage. */
    fun reserve(total: Long): Long = maxOf(Least, total / 20)

    /** Whether [need] more bytes fit, with [usable] free now. */
    fun fits(usable: Long, need: Long, total: Long): Boolean = usable - need >= reserve(total)
}

/** How saving a song went. */
sealed interface SaveResult {
    data object Done : SaveResult
    /** The device is nearly full. */
    data object Full : SaveResult
    /** None of the devices it was on has it. */
    data object Missing : SaveResult
    /** It was taken out of the queue on the way. */
    data object Stopped : SaveResult
    class Unreachable(val why: String) : SaveResult
}

/** Fetches the songs in a [SavedStore]'s queue, one at a time, going on where it left off. */
class Saver(private val store: SavedStore, private val source: SaveSource, private val usable: () -> Long, private val total: () -> Long) {
    private val lyricTries = HashMap<Long, Int>()

    suspend fun save(n: Long, here: (String) -> Boolean = { true }, progress: (Float) -> Unit = {}): SaveResult {
        val song = store.get(n) ?: return SaveResult.Stopped
        val places = song.from.sortedByDescending { here(it.substringBefore('/')) }
        var why = ""
        var missing = 0
        for (from in places) {
            try {
                return from(n, from, progress)
            } catch (_: NotThere) {
                missing++
            } catch (e: IOException) {
                why = e.message.orEmpty()
            }
        }
        return if (missing == places.size) SaveResult.Missing else SaveResult.Unreachable(why)
    }

    private suspend fun from(n: Long, from: String, progress: (Float) -> Unit): SaveResult {
        val song = store.get(n) ?: return SaveResult.Stopped
        // All here already, and only the rest to go.
        if (!(song.bytes > 0 && store.part(n).length() == song.bytes)) {
            val result = fetch(n, from, progress)
            if (result != SaveResult.Done) return result
        }
        if (!store.cover(n).exists()) source.cover(from)?.let { store.cover(n).writeBytes(it) }
        if (!store.lyrics(n).exists()) {
            val words = try {
                source.lyrics(from)
            } catch (e: IOException) {
                // Looking them up can take the other device too long: after a few goes, without.
                val tried = (lyricTries[n] ?: 0) + 1
                lyricTries[n] = tried
                if (tried < 3) throw e
                null
            }
            if (words != null) store.lyrics(n).writeText(words)
        }
        return if (store.finish(n)) SaveResult.Done else if (store.get(n) == null) SaveResult.Stopped else SaveResult.Unreachable("It didn't come over whole")
    }

    /** The song file itself. [SaveResult.Done] once all of it is in the part file. */
    private suspend fun fetch(n: Long, from: String, progress: (Float) -> Unit): SaveResult {
        val file = store.part(n)
        val known = store.get(n)?.bytes ?: return SaveResult.Stopped
        fun fresh(): SavePart {
            file.delete()
            return source.open(from, 0)
        }
        var have = file.length()
        var part = if (have == 0L || have >= known) fresh() else try {
            source.open(from, have)
        } catch (_: FileChanged) {
            fresh()
        }
        // Another size, or not from where it was asked: not the same file as the half that's here.
        if (part.start != 0L && (part.start != file.length() || part.total != known)) {
            part.close()
            part = fresh()
        }
        part.use {
            val size = part.total
            if (size <= 0) throw IOException("Nothing came over")
            have = part.start
            if (have == 0L) file.delete()
            if (!SaveRoom.fits(usable(), size - have, total())) return SaveResult.Full
            store.sized(n, size)
            FileOutputStream(file, have > 0).use { out ->
                val buffer = ByteArray(64 * 1024)
                var checked = have
                var said = have
                while (have < size) {
                    currentCoroutineContext().ensureActive()
                    val read = part.body.read(buffer, 0, minOf(buffer.size.toLong(), size - have).toInt())
                    if (read < 0) throw IOException("Cut off")
                    out.write(buffer, 0, read)
                    have += read
                    if (have - said >= 256 * 1024 || have == size) {
                        said = have
                        if (store.get(n) == null) {
                            file.delete()
                            return SaveResult.Stopped
                        }
                        progress(have.toFloat() / size)
                    }
                    // Something else may be filling it too.
                    if (have - checked >= 4 * 1024 * 1024) {
                        checked = have
                        if (!SaveRoom.fits(usable(), size - have, total())) return SaveResult.Full
                    }
                }
            }
        }
        return SaveResult.Done
    }
}
