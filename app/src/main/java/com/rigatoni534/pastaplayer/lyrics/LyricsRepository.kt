package com.rigatoni534.pastaplayer.lyrics

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Tracks
import androidx.media3.extractor.metadata.id3.BinaryFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import androidx.media3.common.MediaItem
import com.rigatoni534.pastaplayer.AppChannel
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.playback.PlayerController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import android.os.ParcelFileDescriptor
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/** What the lyrics view has to show. */
sealed interface LyricsState {
    data object Loading : LyricsState
    data class Found(val lyrics: Lyrics) : LyricsState
    /** Nothing on the phone. [searched] is true once LRCLIB has been asked too. */
    data class Missing(val searched: Boolean, val error: Boolean = false) : LyricsState
}

/**
 * Finds lyrics for a song: first inside the file, then in a `.lrc` file beside it, then (only when
 * allowed) on LRCLIB, a free, open lyrics database. Online finds are kept on the phone so each song
 * is only looked up once.
 */
object LyricsRepository {
    private val memory = LruCache<String, Lyrics>(40)
    /** Songs with nothing on the phone, so we don't read them again this session. */
    private val noneLocal = HashSet<String>()
    /** Songs LRCLIB had nothing for, this session. */
    private val noneOnline = HashSet<String>()

    /** Songs LRCLIB has no timed lyrics for, this session. */
    private val noneSynced = HashSet<String>()

    private const val Api = "https://lrclib.net/api"
    private const val Agent = "PastaPlayer ${AppChannel.displayVersion} (https://github.com/rigatoni534/PastaPlayer-Redux)"

    /** Goes up each time the player hands over lyrics, so a "no lyrics" screen can look again. Compose state. */
    var arrivals by mutableIntStateOf(0)
        private set

    /**
     * Lyrics the player found in the song's tags as it opened it: a second reader, in case ours
     * missed them. Called on the main thread from the playback service.
     */
    fun fromPlayer(mediaId: String?, tracks: Tracks) {
        if (mediaId == null || memory.get(mediaId) != null) return
        val found = ArrayList<Lyrics>()
        for (group in tracks.groups) for (i in 0 until group.length) {
            val meta = group.getTrackFormat(i).metadata ?: continue
            for (k in 0 until meta.length()) {
                when (val e = meta.get(k)) {
                    is BinaryFrame -> LyricsTags.fromFrame(e.id, e.data)
                    is TextInformationFrame -> LyricsTags.fromText(if (e.id == "TXXX") e.description else e.id, e.values.joinToString("\n"))
                    is VorbisComment -> LyricsTags.fromText(e.key, e.value)
                    else -> null
                }?.let(found::add)
            }
        }
        val best = found.firstOrNull { it.synced } ?: return
        memory.put(mediaId, best)
        arrivals++
    }

    /** Already-known lyrics, without any work. */
    fun cached(item: MediaItem): Lyrics? = memory.get(item.mediaId)

    /** [folder] is the lyrics folder the user picked (a document tree URI), if any. */
    suspend fun load(context: Context, item: MediaItem, online: Boolean, folder: String? = null): LyricsState = withContext(Dispatchers.IO) {
        val key = item.mediaId
        memory.get(key)?.let { return@withContext LyricsState.Found(it) }
        val cacheFile = cacheFile(context, key)
        // A new lyrics folder might have what the last one didn't.
        val localKey = "$key|$folder"
        var plain: Lyrics? = null
        if (localKey !in noneLocal) {
            // Synced beats plain wherever it's from: an MP3 with plain lyrics inside shouldn't hide
            // a timed .lrc, or the synced copy "Get synced lyrics" saved.
            val sources = sequenceOf(
                { embedded(context, item) },
                { folder?.let { f -> runCatching { inFolder(context, item, f) }.onFailure { Log.w("Lyrics", "Lyrics folder", it) }.getOrNull() } },
                { sidecar(context, item) },
                { cacheFile.takeIf { it.isFile }?.readText()?.let { LrcParser.parse(it, LyricsSource.Online) } },
            )
            for (source in sources) {
                val l = runCatching { source() }.getOrNull() ?: continue
                if (l.synced) {
                    memory.put(key, l)
                    return@withContext LyricsState.Found(l)
                }
                if (plain == null) plain = l
            }
            if (plain == null) noneLocal += localKey
        }
        // Only plain lyrics here: look online for timed ones, when allowed.
        if (online && key !in noneOnline) {
            val found = search(context, item)
            if (found is LyricsState.Found && (found.lyrics.synced || plain == null)) return@withContext found
        }
        plain?.let {
            memory.put(key, it)
            return@withContext LyricsState.Found(it)
        }
        LyricsState.Missing(searched = online)
    }

    /**
     * For "Get synced lyrics": finds timed lyrics online for a song that has none on the phone and
     * keeps them. Returns true if the song has synced lyrics afterwards.
     */
    fun syncOne(context: Context, item: MediaItem): Boolean {
        val key = item.mediaId
        val cacheFile = cacheFile(context, key)
        val have = runCatching { cacheFile.takeIf { it.isFile }?.readText()?.let { LrcParser.parse(it, LyricsSource.Online) } }.getOrNull()
            ?: runCatching { embedded(context, item) }.getOrNull()
        if (have?.synced == true) return true
        val text = runCatching { lrclib(item, syncedOnly = true) }.getOrNull() ?: return false
        val lyrics = LrcParser.parse(text, LyricsSource.Online)?.takeIf { it.synced } ?: return false
        runCatching { cacheFile.apply { parentFile?.mkdirs() }.writeText(text) }
        memory.put(key, lyrics)
        noneOnline -= key
        return true
    }

    /** Whether LRCLIB has already been asked for timed lyrics for [item], and had none. */
    fun knownUnsynced(item: MediaItem): Boolean = item.mediaId in noneSynced

    /** How "Find synced lyrics" went. */
    enum class Sought { Found, None, Error }

    /** For a song that only has lyrics without times: asks LRCLIB for timed ones, and keeps them. */
    suspend fun findSynced(context: Context, item: MediaItem): Sought = withContext(Dispatchers.IO) {
        val key = item.mediaId
        val text = try {
            lrclib(item, syncedOnly = true)
        } catch (_: Exception) {
            return@withContext Sought.Error
        }
        val lyrics = text?.let { LrcParser.parse(it, LyricsSource.Online) }?.takeIf { it.synced }
        if (lyrics == null) {
            noneSynced += key
            return@withContext Sought.None
        }
        runCatching { cacheFile(context, key).apply { parentFile?.mkdirs() }.writeText(text) }
        memory.put(key, lyrics)
        Sought.Found
    }

    /** Asks LRCLIB, even when automatic lookups are off (the person tapped "Search online"). */
    suspend fun search(context: Context, item: MediaItem): LyricsState = withContext(Dispatchers.IO) {
        val key = item.mediaId
        if (key in noneOnline) return@withContext LyricsState.Missing(searched = true)
        val text = try {
            lrclib(item)
        } catch (_: Exception) {
            return@withContext LyricsState.Missing(searched = true, error = true)
        }
        val lyrics = text?.let { LrcParser.parse(it, LyricsSource.Online) }
        if (lyrics?.synced != true) noneSynced += key
        if (lyrics == null) {
            noneOnline += key
            return@withContext LyricsState.Missing(searched = true)
        }
        runCatching { cacheFile(context, key).apply { parentFile?.mkdirs() }.writeText(text) }
        memory.put(key, lyrics)
        LyricsState.Found(lyrics)
    }

    private fun cacheFile(context: Context, key: String) = File(context.filesDir, "lyrics/${key.filter(Char::isLetterOrDigit)}.lrc")

    private fun songUri(item: MediaItem): Uri? =
        item.mediaId.toLongOrNull()?.let { ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it) }
            ?: item.requestMetadata.mediaUri

    private fun embedded(context: Context, item: MediaItem): Lyrics? {
        val uri = songUri(item) ?: return null
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).use { LyricsTags.read(it.channel) }
    }

    private fun inFolder(context: Context, item: MediaItem, folder: String): Lyrics? {
        val uri = songUri(item) ?: return null
        val m = item.mediaMetadata
        val title = m.title?.toString()
        val tag = PlayerController.artistTag(item).takeIf { it.isNotBlank() && it != "<unknown>" }
        return LyricsFolder.find(context, folder, uri, title, tag)
            // Files are often named after just the first of several artists.
            ?: tag?.let { ArtistNames.parse(it) }?.takeIf { it.size > 1 }?.let { LyricsFolder.find(context, folder, uri, title, it[0]) }
    }

    /** A `song.lrc` next to `song.mp3`. Android only lets us see it on older versions, or with broad file access. */
    @Suppress("DEPRECATION")
    private fun sidecar(context: Context, item: MediaItem): Lyrics? {
        val uri = songUri(item) ?: return null
        val path = context.contentResolver.query(uri, arrayOf(MediaStore.Audio.Media.DATA), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: return null
        val base = path.substringBeforeLast('.')
        val file = listOf("$base.lrc", "$base.LRC").map(::File).firstOrNull { it.isFile && it.canRead() } ?: return null
        return LrcParser.parse(decode(file.readBytes()), LyricsSource.Sidecar)
    }

    /** Synced lyrics if LRCLIB has them, else plain ones, else null. */
    private fun lrclib(item: MediaItem, syncedOnly: Boolean = false): String? {
        val m = item.mediaMetadata
        val title = m.title?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val names = ArtistNames.parse(PlayerController.artistTag(item)).takeIf { it.isNotEmpty() && it[0] != "<unknown>" } ?: return null
        val artist = names.joinToString(", ")
        val album = m.albumTitle?.toString().orEmpty()
        val seconds = (m.durationMs ?: 0L) / 1000
        // An exact match first.
        val exact = buildString {
            append("$Api/get?track_name=").append(enc(title)).append("&artist_name=").append(enc(artist))
            if (album.isNotBlank()) append("&album_name=").append(enc(album))
            if (seconds > 0) append("&duration=").append(seconds)
        }
        val match = get(exact)?.let { JSONObject(it) }
        match?.let { pick(it, syncedOnly = true) }?.let { return it }
        // Then a search for another version of the song with times, near enough as long.
        val found = get("$Api/search?track_name=${enc(title)}&artist_name=${enc(names[0])}")?.let { JSONArray(it) } ?: JSONArray()
        val results = (0 until found.length()).map { found.getJSONObject(it) }
            .filter { !it.optBoolean("instrumental") }
            .filter { seconds <= 0 || abs(it.optDouble("duration", 0.0) - seconds) <= 4 }
        return results.firstNotNullOfOrNull { r -> r.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" } }
            ?: if (syncedOnly) null else match?.let { pick(it) } ?: results.firstNotNullOfOrNull { pick(it) }
    }

    private fun pick(o: JSONObject, syncedOnly: Boolean = false): String? =
        (if (syncedOnly) listOf("syncedLyrics") else listOf("syncedLyrics", "plainLyrics")).firstNotNullOfOrNull { k ->
            o.optString(k).takeIf { !o.isNull(k) && it.isNotBlank() }
        }

    /** The body for a 200, null for a 404; anything else throws. */
    private fun get(url: String): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", Agent)
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        try {
            return when (conn.responseCode) {
                200 -> conn.inputStream.bufferedReader().readText()
                404 -> null
                else -> error("LRCLIB returned ${conn.responseCode}")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}
