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
        val best = found.firstOrNull { it.synced } ?: found.firstOrNull() ?: return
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
        if (localKey !in noneLocal) {
            val local = runCatching { embedded(context, item) }.getOrNull()
                ?: folder?.let { f -> runCatching { inFolder(context, item, f) }.onFailure { Log.w("Lyrics", "Lyrics folder", it) }.getOrNull() }
                ?: runCatching { sidecar(context, item) }.getOrNull()
                ?: runCatching { cacheFile.takeIf { it.isFile }?.readText()?.let { LrcParser.parse(it, LyricsSource.Online) } }.getOrNull()
            if (local != null) {
                memory.put(key, local)
                return@withContext LyricsState.Found(local)
            }
            noneLocal += localKey
        }
        if (!online) return@withContext LyricsState.Missing(searched = false)
        search(context, item)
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
        return LyricsFolder.find(context, folder, uri, m.title?.toString(), m.artist?.toString()?.takeIf { it != "<unknown>" })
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
    private fun lrclib(item: MediaItem): String? {
        val m = item.mediaMetadata
        val title = m.title?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val artist = m.artist?.toString().orEmpty().takeIf { it.isNotBlank() && it != "<unknown>" } ?: return null
        val album = m.albumTitle?.toString().orEmpty()
        val seconds = (m.durationMs ?: 0L) / 1000
        // An exact match first.
        val exact = buildString {
            append("$Api/get?track_name=").append(enc(title)).append("&artist_name=").append(enc(artist))
            if (album.isNotBlank()) append("&album_name=").append(enc(album))
            if (seconds > 0) append("&duration=").append(seconds)
        }
        get(exact)?.let { JSONObject(it) }?.let { pick(it) }?.let { return it }
        // Then a search, taking the closest in length.
        val found = get("$Api/search?track_name=${enc(title)}&artist_name=${enc(artist)}")?.let { JSONArray(it) } ?: return null
        val results = (0 until found.length()).map { found.getJSONObject(it) }
            .filter { !it.optBoolean("instrumental") }
            .filter { seconds <= 0 || abs(it.optDouble("duration", 0.0) - seconds) <= 4 }
        return results.firstNotNullOfOrNull { r -> r.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" } }
            ?: results.firstNotNullOfOrNull { pick(it) }
    }

    private fun pick(o: JSONObject): String? =
        listOf("syncedLyrics", "plainLyrics").firstNotNullOfOrNull { k ->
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
