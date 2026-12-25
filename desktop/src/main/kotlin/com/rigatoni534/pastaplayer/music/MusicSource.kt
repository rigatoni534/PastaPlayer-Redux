package com.rigatoni534.pastaplayer.music

import android.content.Context
import android.net.Uri
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.pastaplayer.PcFiles
import com.rigatoni534.pastaplayer.playback.SoundFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private const val Covers = "content://media/external/audio/albumart"

fun albumArtUri(albumId: Long): Uri = Uri.parse("$Covers/$albumId")

/**
 * Where the PC version's songs come from: the Music folder, and any others added in the settings.
 * Each file is read once and remembered until it changes. Songs and albums get a number made from
 * where they are and what they're called, so they keep it from one start to the next.
 */
object MusicSource {
    const val permission = ""
    fun allowed(@Suppress("UNUSED_PARAMETER") context: Context) = true

    private val prefs by lazy { Context.app.getSharedPreferences("music", Context.MODE_PRIVATE) }
    private val Kinds = setOf("mp3", "m4a", "m4b", "aac", "flac", "ogg", "oga", "opus", "wav", "wma", "aif", "aiff", "ape", "wv", "mka", "webm", "alac", "mpc", "tta")

    /** Folders the user added besides Music. Compose state. */
    var added by mutableStateOf(prefs.getString("folders", null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty())
        private set

    val folders: List<File> get() = (listOf(PcFiles.music) + added.map(::File)).distinct()

    fun addFolder(folder: File) = keep((added + folder.path).distinct() - PcFiles.music.path)
    fun removeFolder(folder: File) = keep(added - folder.path)

    private fun keep(new: List<String>) {
        added = new
        prefs.edit().putString("folders", new.joinToString("\n")).apply()
    }

    // ---- What's there ----

    @Volatile private var songFiles = emptyMap<Long, File>()
    @Volatile private var albumFiles = emptyMap<Long, List<File>>()

    /** The file a song's address stands for, if it's still there. */
    fun file(uri: Uri): File? = (uri.file ?: uri.lastPathSegment?.toLongOrNull()?.takeIf { !uri.toString().startsWith(Covers) }?.let { songFiles[it] })?.takeIf { it.isFile }

    private val pictures = LruCache<String, ByteArray>(24)
    private val Nothing = ByteArray(0)

    /** The cover at [uri], as it's stored in the music (or lying next to it), or null. */
    fun picture(uri: Uri): ByteArray? {
        val text = uri.toString()
        if (!text.startsWith(Covers)) return null
        val known = pictures.get(text)
        if (known != null) return known.takeIf { it.isNotEmpty() }
        val files = albumFiles[uri.lastPathSegment?.toLongOrNull()] ?: return null
        val found = files.take(4).firstNotNullOfOrNull(::inside) ?: files.firstOrNull()?.parentFile?.let(::beside)
        pictures.put(text, found ?: Nothing)
        return found
    }

    /** The picture in one song's file. */
    fun inside(song: File): ByteArray? = runCatching { SoundFile(song).use { it.picture() } }.getOrNull()

    private fun beside(folder: File): ByteArray? {
        val images = folder.listFiles { f -> f.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") }.orEmpty()
        val names = listOf("cover", "folder", "front", "album", "albumart")
        return names.firstNotNullOfOrNull { n -> images.firstOrNull { it.nameWithoutExtension.lowercase() == n } }?.let { runCatching { it.readBytes() }.getOrNull() }
    }

    private fun walk(): List<File> = folders.flatMap { top ->
        top.walkTopDown().maxDepth(12).onEnter { !it.name.startsWith(".") && !it.name.startsWith("$") }
            .filter { it.extension.lowercase() in Kinds && !it.name.startsWith(".") && it.isFile }.toList()
    }.distinctBy { it.path }

    private class Known(val size: Long, val changed: Long, val song: Song?)

    private val index = File(PcFiles.cache, "library.json")
    private var known: HashMap<String, Known>? = null

    @Synchronized
    fun songs(@Suppress("UNUSED_PARAMETER") context: Context): List<Song> {
        val before = known ?: load()
        val files = walk()
        val stale = files.filter { f -> before[f.path].let { it == null || it.size != f.length() || it.changed != f.lastModified() } }
        val now = HashMap<String, Known>()
        for (f in files) before[f.path]?.let { now[f.path] = it }
        if (stale.isNotEmpty()) {
            val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors().coerceIn(2, 6)) { Thread(it, "pasta-library").apply { isDaemon = true } }
            try {
                val read = pool.invokeAll(stale.map { f -> Callable { f.path to Known(f.length(), f.lastModified(), read(f)) } })
                for (r in read) r.get().let { (path, k) -> now[path] = k }
            } finally {
                pool.shutdown()
            }
        }
        known = now
        if (stale.isNotEmpty() || now.size != before.size) runCatching { save(now) }.onFailure { Log.w("MusicSource", "Couldn't remember the library", it) }
        // Nothing shorter than 10 seconds, like on the phone.
        val songs = files.mapNotNull { f -> now[f.path]?.song?.takeIf { it.durationMs >= 10_000 }?.let { f to it } }
        songFiles = songs.associate { (f, s) -> s.id to f }
        albumFiles = songs.groupBy({ it.second.albumId }, { it.first })
        pictures.evictAll()
        return songs.map { it.second }
    }

    private fun number(text: String): Long =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(8).fold(0L) { n, b -> (n shl 8) or (b.toLong() and 0xFF) } and Long.MAX_VALUE

    /** What a file says about itself, or null if there's no sound in it. */
    internal fun read(file: File): Song? = runCatching {
        SoundFile(file).use { s ->
            val t = s.tags
            fun tag(vararg names: String) = names.firstNotNullOfOrNull { t[it]?.trim()?.takeIf(String::isNotEmpty) }
            fun first(v: String?) = v?.let { Regex("\\d+").find(it)?.value?.toIntOrNull() } ?: 0
            val artist = tag("artist") ?: MusicLibrary.UnknownArtist
            val albumArtist = tag("album_artist", "albumartist", "album artist") ?: artist
            // Without an album tag, the folder's name (as the phone does it).
            val album = tag("album") ?: file.parentFile?.name?.takeIf { it.isNotEmpty() } ?: MusicLibrary.UnknownAlbum
            // Songs of one album, in one folder or with one album artist, belong together.
            val by = tag("album_artist", "albumartist", "album artist") ?: file.parent.orEmpty()
            val id = number(file.path)
            Song(
                id = id, title = tag("title") ?: file.nameWithoutExtension, artist = artist, album = album,
                albumId = number("$album\n$by"), albumArtist = albumArtist, durationMs = s.durationMs,
                track = first(tag("track", "tracknumber")) % 1000, disc = first(tag("disc", "discnumber")),
                year = tag("date", "year", "tyer", "tdrc", "originaldate")?.let { Regex("\\d{4}").find(it)?.value?.toInt() } ?: 0,
                dateAdded = added(file), uri = Uri.parse("content://media/external/audio/media/$id"),
            )
        }
    }.getOrNull()

    /** When it came to this computer, in seconds since 1970. */
    private fun added(file: File): Long = runCatching {
        java.nio.file.Files.readAttributes(file.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java).creationTime().toMillis() / 1000
    }.getOrDefault(file.lastModified() / 1000)

    // ---- Remembering ----

    private const val Version = 1

    private fun load(): HashMap<String, Known> {
        val out = HashMap<String, Known>()
        runCatching {
            if (!index.isFile) return out
            val o = JSONObject(index.readText())
            if (o.optInt("version") != Version) return out
            val all = o.getJSONArray("files")
            for (i in 0 until all.length()) {
                val f = all.getJSONArray(i)
                val song = if (f.length() < 5) null else Song(
                    f.getLong(3), f.getString(4), f.getString(5), f.getString(6), f.getLong(7), f.getString(8), f.getLong(9),
                    f.getInt(10), f.getInt(11), f.getInt(12), f.getLong(13), Uri.parse("content://media/external/audio/media/${f.getLong(3)}"),
                )
                out[f.getString(0)] = Known(f.getLong(1), f.getLong(2), song)
            }
        }.onFailure { Log.w("MusicSource", "Reading the library again", it) }
        return out
    }

    private fun save(all: Map<String, Known>) {
        val files = JSONArray()
        for ((path, k) in all) {
            val a = JSONArray().put(path).put(k.size).put(k.changed)
            k.song?.let { s -> a.put(s.id).put(s.title).put(s.artist).put(s.album).put(s.albumId).put(s.albumArtist).put(s.durationMs).put(s.track).put(s.disc).put(s.year).put(s.dateAdded) }
            files.put(a)
        }
        index.writeText(JSONObject().put("version", Version).put("files", files).toString())
    }

    // ---- Changes ----

    private val watching = AtomicBoolean()

    /** Looks every so often whether files came or went, and says so. */
    fun watch(@Suppress("UNUSED_PARAMETER") context: Context, changed: () -> Unit) {
        if (!watching.compareAndSet(false, true)) return
        Thread({
            var last: Int? = null
            while (true) {
                Thread.sleep(15_000)
                val now = runCatching { walk().sumOf { (it.path.hashCode() * 31 + it.length().toInt()) * 31 + (it.lastModified() / 1000).toInt() } }.getOrNull() ?: continue
                if (last != null && now != last) changed()
                last = now
            }
        }, "pasta-watch").apply { isDaemon = true; priority = Thread.MIN_PRIORITY; start() }
    }
}
