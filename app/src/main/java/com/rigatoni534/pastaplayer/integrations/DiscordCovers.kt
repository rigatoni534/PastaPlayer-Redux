package com.rigatoni534.pastaplayer.integrations

import com.rigatoni534.pastaplayer.AppChannel
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Gets a public address for a song's cover. Discord only shows pictures that have an HTTPS URL,
 * so local covers are uploaded to catbox.moe (deduplicated by content hash) first. If a song has
 * no local cover, this falls back to Apple's music search. Better none than a wrong one.
 */
internal class DiscordCovers(
    private val get: (String) -> String = ::download,
    private val upload: (ByteArray, String) -> String = ::uploadToCatbox,
    private val readLocal: (DiscordSong) -> ByteArray? = { null },
    saved: Map<String, String> = emptyMap(),
    private val onSaved: (hash: String, url: String) -> Unit = { _, _ -> },
) {
    /** Uploaded local covers, keyed by SHA-256 hex digest of the image bytes. */
    private val uploaded = ConcurrentHashMap<String, String>(saved)

    /** What's been looked up online since the app opened; empty: there isn't one. */
    private val known = ConcurrentHashMap<String, String>()

    /** The albums of the artists that had to be looked through for one. */
    private val shelves = ConcurrentHashMap<String, List<JSONObject>>()

    private fun albumKey(s: DiscordSong) = "a\n${s.lead}\n${s.album}"
    private fun songKey(s: DiscordSong) = "s\n${s.lead}\n${s.album}\n${s.title}"

    /** The cover's address if it's been found online already. */
    fun found(s: DiscordSong): String? = (known[albumKey(s)] ?: known[songKey(s)])?.ifEmpty { null }

    /**
     * Uploads the song's local cover if there is one (reusing any previous upload of the same
     * image bytes), or looks it up online otherwise. Null if there's none or offline.
     */
    fun find(s: DiscordSong): String? {
        uploadLocal(s)?.let { return it }
        if (s.lead.isBlank()) return null
        found(s)?.let { return it }
        if (known.containsKey(songKey(s))) return null
        return try {
            val album = if (s.album.isBlank()) null else pick(search("album", "${s.lead} ${clean(s.album)}"), s, "collectionName", s.album)
                ?: pick(albumsBy(s.lead), s, "collectionName", s.album)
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

    private fun uploadLocal(s: DiscordSong): String? {
        val bytes = readLocal(s)?.takeIf { it.isNotEmpty() } ?: return null
        val hash = sha256(bytes)
        uploaded[hash]?.let { return it }
        return try {
            val url = upload(bytes, imageType(bytes).first).trim()
                .takeIf { it.startsWith("https://") && it.length <= 256 } ?: return null
            uploaded[hash] = url
            onSaved(hash, url)
            url
        } catch (_: IOException) {
            null
        }
    }

    /** Everything Apple has by [artist]. Its search leaves out some albums altogether, like Yeezus. */
    private fun albumsBy(artist: String): List<JSONObject> = shelves[plain(artist)] ?: run {
        val id = search("musicArtist", artist).firstOrNull { plain(it.optString("artistName")) == plain(artist) }?.optLong("artistId") ?: 0L
        (if (id == 0L) emptyList() else results("lookup?id=$id&entity=album&limit=200")).also { shelves[plain(artist)] = it }
    }

    private fun search(kind: String, words: String) = results("search?media=music&entity=$kind&limit=25&term=${URLEncoder.encode(words, "UTF-8")}")

    private fun results(question: String): List<JSONObject> {
        val results = JSONObject(get("https://itunes.apple.com/$question")).optJSONArray("results") ?: return emptyList()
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

        /** Returns (file extension, MIME type) inferred from the image header bytes. */
        internal fun imageType(bytes: ByteArray): Pair<String, String> = when {
            bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() ->
                "png" to "image/png"
            bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP" ->
                "webp" to "image/webp"
            bytes.size >= 4 && String(bytes, 0, 4, Charsets.US_ASCII) == "GIF8" ->
                "gif" to "image/gif"
            else -> "jpg" to "image/jpeg"
        }

        internal fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        private fun uploadToCatbox(bytes: ByteArray, ext: String): String {
            val (_, mime) = imageType(bytes)
            val boundary = "----PastaPlayer${UUID.randomUUID().toString().replace("-", "")}"
            val c = URI("https://catbox.moe/user/api.php").toURL().openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("User-Agent", "PastaPlayer ${AppChannel.displayVersion}")
            c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            c.connectTimeout = 8_000
            c.readTimeout = 15_000
            try {
                c.outputStream.use { out ->
                    fun write(s: String) = out.write(s.toByteArray(Charsets.UTF_8))
                    write("--$boundary\r\n")
                    write("Content-Disposition: form-data; name=\"reqtype\"\r\n\r\n")
                    write("fileupload\r\n")
                    write("--$boundary\r\n")
                    write("Content-Disposition: form-data; name=\"fileToUpload\"; filename=\"cover.$ext\"\r\n")
                    write("Content-Type: $mime\r\n\r\n")
                    out.write(bytes)
                    write("\r\n--$boundary--\r\n")
                }
                if (c.responseCode != 200) throw IOException("Upload returned ${c.responseCode}")
                return c.inputStream.bufferedReader().readText().trim()
            } finally {
                c.disconnect()
            }
        }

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
