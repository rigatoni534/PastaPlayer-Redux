package com.rigatoni534.pastaplayer.sync

import com.rigatoni534.pastaplayer.music.SongFinder
import com.rigatoni534.pastaplayer.music.SongKey
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** A song to save: what it is, and where it can be had from ("device/number"). */
data class SaveWish(val key: SongKey, val albumArtist: String, val track: Int, val from: String)

/** A song that's saved here, or waiting to be. */
data class SavedSong(
    /** Its own number, never used twice: its files are named after it. */
    val n: Long,
    val key: SongKey,
    val albumArtist: String,
    val track: Int,
    /** Where it can be had from, each "device/number". */
    val from: List<String>,
    /** All of it is here. */
    val done: Boolean = false,
    /** How big its file is, once a device has said. */
    val bytes: Long = 0,
)

/**
 * The songs saved on this device, in [dir]: the song files, their covers and lyrics, and a list of
 * them, which is also the queue of what's still to come. Safe to use from any thread.
 */
class SavedStore(private val dir: File) {
    private val index = File(dir, "index.json")
    private var next = 1L
    private var list: List<SavedSong> = emptyList()
    private var finder: SongFinder<SavedSong>? = null

    /** Told after every change. */
    @Volatile var changed: () -> Unit = {}

    init {
        dir.mkdirs()
        load()
    }

    fun song(n: Long) = File(dir, "$n.song")
    fun part(n: Long) = File(dir, "$n.part")
    fun cover(n: Long) = File(dir, "$n.cover")
    fun lyrics(n: Long) = File(dir, "$n.lrc")

    @Synchronized
    fun all(): List<SavedSong> = list

    @Synchronized
    fun get(n: Long): SavedSong? = list.firstOrNull { it.n == n }

    /** The one that's this song, saved or waiting. */
    @Synchronized
    fun match(key: SongKey): SavedSong? = (finder ?: SongFinder(list) { it.key }.also { finder = it }).find(key)

    /** Puts [wishes] in the queue. One that's here already only learns another place to get it from. */
    fun add(wishes: List<SaveWish>) {
        synchronized(this) {
            val out = list.toMutableList()
            val have = HashMap<String, MutableList<Int>>()
            out.forEachIndexed { i, s -> have.getOrPut(s.key.name) { ArrayList() } += i }
            for (w in wishes) {
                val at = have[w.key.name]?.firstOrNull { out[it].key.matches(w.key) }
                if (at == null) {
                    have.getOrPut(w.key.name) { ArrayList() } += out.size
                    out += SavedSong(next++, w.key, w.albumArtist, w.track, listOf(w.from))
                } else if (w.from !in out[at].from) out[at] = out[at].copy(from = (listOf(w.from) + out[at].from).take(4))
            }
            put(out)
        }
        changed()
    }

    fun remove(numbers: Set<Long>) {
        synchronized(this) {
            put(list.filter { it.n !in numbers })
            for (n in numbers) listOf(song(n), part(n), cover(n), lyrics(n)).forEach { it.delete() }
        }
        changed()
    }

    /** How big [n]'s file is going to be. */
    fun sized(n: Long, bytes: Long) {
        synchronized(this) { put(list.map { if (it.n == n) it.copy(bytes = bytes) else it }) }
        changed()
    }

    /** Counts [n] as saved, if its file really is whole. */
    fun finish(n: Long): Boolean {
        synchronized(this) {
            val s = list.firstOrNull { it.n == n } ?: return false
            if (s.bytes <= 0 || part(n).length() != s.bytes || !part(n).renameTo(song(n))) return false
            put(list.map { if (it.n == n) it.copy(done = true) else it })
        }
        changed()
        return true
    }

    /** The next to fetch: the oldest one whose device is here, or else just the oldest. */
    @Synchronized
    fun next(skip: Set<Long> = emptySet(), here: (String) -> Boolean = { true }): SavedSong? {
        val waiting = list.filter { !it.done && it.n !in skip }
        return waiting.firstOrNull { s -> s.from.any { here(it.substringBefore('/')) } } ?: waiting.firstOrNull()
    }

    /** How much room it all takes. */
    fun used(): Long = dir.listFiles().orEmpty().sumOf { it.length() }

    private fun put(now: List<SavedSong>) {
        list = now
        finder = null
        val o = JSONObject().put("next", next).put(
            "songs",
            JSONArray().also { a ->
                for (s in now) a.put(
                    JSONObject().put("n", s.n).put("title", s.key.title).put("artist", s.key.artist).put("album", s.key.album)
                        .put("ms", s.key.durationMs).put("by", s.albumArtist).put("track", s.track)
                        .put("from", JSONArray().also { f -> s.from.forEach { f.put(it) } }).put("done", s.done).put("bytes", s.bytes),
                )
            },
        )
        // All or nothing: the list is never left half written.
        runCatching {
            val new = File(dir, "index.new")
            new.writeText(o.toString())
            Files.move(new.toPath(), index.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        }
    }

    private fun load() {
        val o = runCatching { JSONObject(index.readText()) }.getOrNull() ?: return
        val songs = o.optJSONArray("songs") ?: return
        list = (0 until songs.length()).mapNotNull { i ->
            val s = songs.optJSONObject(i) ?: return@mapNotNull null
            val from = s.optJSONArray("from") ?: return@mapNotNull null
            val n = s.optLong("n")
            val bytes = s.optLong("bytes")
            SavedSong(
                n, SongKey(s.optString("title"), s.optString("artist"), s.optString("album"), s.optLong("ms")), s.optString("by"), s.optInt("track"),
                (0 until from.length()).map { from.getString(it) },
                // Believed only while the file is as big as it should be.
                s.optBoolean("done") && bytes > 0 && song(n).length() == bytes,
                bytes,
            )
        }
        next = maxOf(o.optLong("next", 1L), (list.maxOfOrNull { it.n } ?: 0L) + 1)
        // Anything left over from a song that's gone.
        val kept = list.mapTo(HashSet()) { it.n }
        for (f in dir.listFiles().orEmpty()) f.name.substringBefore('.').toLongOrNull()?.let { if (it !in kept) f.delete() }
    }
}
