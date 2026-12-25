package com.rigatoni534.pastaplayer.integrations

import com.rigatoni534.pastaplayer.AppChannel
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

/**
 * Finds a song's cover on the internet. Discord only shows pictures that have an address, and the
 * ones in the user's files don't, so this looks for the same cover in Apple's music search (which
 * gets the artist and the album or title, nothing else). Better none than a wrong one.
 */
internal class DiscordCovers(private val get: (String) -> String = ::download) {
    /** What's been looked up since the app opened; empty: there isn't one. */
    private val known = ConcurrentHashMap<String, String>()

    private fun albumKey(s: DiscordSong) = "a\n${s.lead}\n${s.album}"
    private fun songKey(s: DiscordSong) = "s\n${s.lead}\n${s.album}\n${s.title}"

    /** The cover's address if it's been found already. */
    fun found(s: DiscordSong): String? = (known[albumKey(s)] ?: known[songKey(s)])?.ifEmpty { null }

    /** Looks for it, if that hasn't been done. Takes a moment. Null if there's none, or no internet (then it's tried again next time). */
    fun find(s: DiscordSong): String? {
        if (s.lead.isBlank()) return null
        found(s)?.let { return it }
        if (known.containsKey(songKey(s))) return null
        return try {
            val album = if (s.album.isBlank()) null else pick(search("album", "${s.lead} ${clean(s.album)}"), s, "collectionName", s.album)
            if (album != null) return album.also { known[albumKey(s)] = it }
            val songs = search("song", "${s.lead} ${clean(s.title)}")
            val cover = (if (s.album.isBlank()) null else pick(songs, s, "collectionName", s.album)) ?: pick(songs, s, "trackName", s.title)
            known[songKey(s)] = cover.orEmpty()
            cover
        } catch (_: IOException) {
            null
        } catch (_: org.json.JSONException) {
            null
        }
    }

    private fun search(kind: String, words: String): List<JSONObject> {
        val results = JSONObject(get("https://itunes.apple.com/search?media=music&entity=$kind&limit=25&term=${URLEncoder.encode(words, "UTF-8")}")).optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).mapNotNull(results::optJSONObject)
    }

    /** The first one by this artist whose [field] is [name]. */
    private fun pick(results: List<JSONObject>, s: DiscordSong, field: String, name: String): String? {
        val want = plain(name).ifEmpty { return null }
        val by = plain(s.lead).ifEmpty { return null }
        val hit = results.firstOrNull { r ->
            val artist = plain(r.optString("artistName"))
            plain(r.optString(field)) == want && (" $artist ".contains(" $by ") || artist.isNotEmpty() && " $by ".contains(" $artist "))
        } ?: return null
        // They come small, but any size can be asked for. Discord takes addresses up to 256 long.
        return hit.optString("artworkUrl100").replace("100x100bb", "512x512bb").takeIf { it.startsWith("https://") && it.length <= 256 }
    }

    companion object {
        private val extras = Regex("""\s*[(\[][^)\]]*[)\]]""")
        private val release = Regex("""\s+-\s+(single|ep)\s*$""", RegexOption.IGNORE_CASE)
        private val guests = Regex("""\s+(feat|ft|featuring)\.?\s.*$""", RegexOption.IGNORE_CASE)

        /** Without "(Deluxe Edition)", "- Single" and "feat. Someone". */
        internal fun clean(s: String) = s.replace(release, "").replace(extras, "").replace(release, "").replace(guests, "").trim().ifEmpty { s.trim() }

        /** To compare names: small letters and digits only, no accents. */
        internal fun plain(s: String) = Normalizer.normalize(clean(s), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
            .replace("&", " and ").replace(Regex("['’]"), "").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

        private fun download(url: String): String {
            val c = URI(url).toURL().openConnection() as HttpURLConnection
            c.setRequestProperty("User-Agent", "PastaPlayer ${AppChannel.displayVersion}")
            c.connectTimeout = 4_000
            c.readTimeout = 4_000
            try {
                if (c.responseCode != 200) throw IOException("The search returned ${c.responseCode}")
                return c.inputStream.bufferedReader().readText()
            } finally {
                c.disconnect()
            }
        }
    }
}
