package com.rigatoni534.pastaplayer.extras

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.pastaplayer.music.MusicLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * The songs from PastaPlayer's screenshots, for real: made for the app, with covers and synced
 * lyrics. They're downloaded from the repository into Music/PastaPlayer (so they're ordinary songs,
 * for any music app), and deleted again when the setting is turned off. Only the files listed in
 * [All] are ever touched.
 */
object PastaSongs {
    /** One file: its name, its size in bytes, and its SHA-256 (the download is checked against it). */
    class Track(val file: String, val size: Int, val sha256: String)

    internal var from = "https://raw.githubusercontent.com/rigatoni534/PastaPlayer-Redux/main/songs/"
    internal var All = PastaTracks

    val count get() = All.size
    val megabytes get() = (All.sumOf { it.size } + 500_000) / 1_000_000

    /** How many are on the phone (null until it's been checked). */
    var here by mutableStateOf<Int?>(null)
        private set

    /** How far the download is, 0..1, while there is one. */
    var progress by mutableStateOf<Float?>(null)
        private set

    /** The song that's coming in, from 1. */
    var current by mutableIntStateOf(0)
        private set

    /** What went wrong the last time. */
    var problem by mutableStateOf<String?>(null)
        private set

    private const val Folder = "PastaPlayer"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    suspend fun check(context: Context) {
        val app = context.applicationContext
        here = withContext(Dispatchers.IO) { runCatching { present(app).size }.getOrDefault(0) }
    }

    /** Downloads the ones that aren't here yet. Goes on when the settings are closed. */
    fun add(context: Context) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        problem = null
        progress = 0f
        job = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val missing = present(app).let { have -> All.filter { it.file !in have } }
                    val total = missing.sumOf { it.size }.coerceAtLeast(1)
                    var done = 0
                    for (track in missing) {
                        withContext(Dispatchers.Main) { current = All.indexOf(track) + 1 }
                        val before = done
                        save(app, track) { got -> done = before + got; progress = done.toFloat() / total }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                problem = "The download stopped. Check your connection and storage, then try again"
            } finally {
                progress = null
            }
            check(app)
            MusicLibrary.refresh(app)
        }
    }

    /**
     * Deletes them. If Android wants to ask first (after a reinstall it no longer knows they're
     * PastaPlayer's), returns what to ask with; call this again once that's been allowed.
     */
    suspend fun remove(context: Context): IntentSender? {
        val app = context.applicationContext
        job?.cancelAndJoin()
        progress = null
        problem = null
        val ask = withContext(Dispatchers.IO) { runCatching { delete(app) }.getOrNull() }
        check(app)
        MusicLibrary.refresh(app)
        return ask
    }

    // ---- Files ----

    /** Before Android 10 they go in the app's own media folder, which needs no permission to write. */
    private fun oldFolder(context: Context): File? =
        @Suppress("DEPRECATION") context.externalMediaDirs.firstOrNull { it != null }?.let { File(it, Folder) }

    private val names get() = All.mapTo(HashSet()) { it.file }

    private fun present(context: Context): Map<String, Uri> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val dir = oldFolder(context) ?: return emptyMap()
            return All.map { File(dir, it.file) }.filter { it.exists() }.associate { it.name to Uri.fromFile(it) }
        }
        val out = HashMap<String, Uri>()
        val columns = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME)
        context.contentResolver.query(collection(), columns, "${MediaStore.Audio.Media.RELATIVE_PATH} = ?", arrayOf(path), null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                if (name in names) out[name] = ContentUris.withAppendedId(collection(), c.getLong(0))
            }
        }
        return out
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun collection(): Uri = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    private val path = "${Environment.DIRECTORY_MUSIC}/$Folder/"

    private suspend fun save(context: Context, track: Track, onProgress: (Int) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val dir = requireNotNull(oldFolder(context)) { "No storage" }.apply { mkdirs() }
            // Not a song until it's whole.
            val part = File(dir, track.file + ".part")
            val file = File(dir, track.file)
            try {
                part.outputStream().use { download(track, it, onProgress) }
                check(part.renameTo(file)) { "Couldn't save ${track.file}" }
            } finally {
                part.delete()
            }
            MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf("audio/mpeg"), null)
            return
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, track.file)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
            put(MediaStore.Audio.Media.RELATIVE_PATH, path)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(collection(), values)) { "Couldn't save ${track.file}" }
        var whole = false
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { download(track, it, onProgress) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            whole = true
        } finally {
            if (!whole) runCatching { resolver.delete(uri, null, null) }
        }
    }

    private suspend fun download(track: Track, out: OutputStream, onProgress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        val conn = URL(from + track.file).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        try {
            check(conn.responseCode == 200) { "${track.file} returned ${conn.responseCode}" }
            conn.inputStream.use { input ->
                val buffer = ByteArray(64 * 1024)
                var done = 0
                while (true) {
                    ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    done += n
                    check(done <= track.size) { "${track.file} is too big" }
                    out.write(buffer, 0, n)
                    digest.update(buffer, 0, n)
                    onProgress(done)
                }
            }
        } finally {
            conn.disconnect()
        }
        check(digest.digest().joinToString("") { "%02x".format(it) } == track.sha256) { "${track.file} was damaged" }
    }

    private fun delete(context: Context): IntentSender? {
        val songs = present(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val dir = oldFolder(context) ?: return null
            val files = songs.keys.map { File(dir, it) }.onEach { it.delete() }
            dir.delete() // Only if it's empty.
            // Looking at a file that's gone takes it out of the phone's music.
            if (files.isNotEmpty()) MediaScannerConnection.scanFile(context, files.map { it.path }.toTypedArray(), null, null)
            return null
        }
        val refused = ArrayList<Uri>()
        var ask: IntentSender? = null
        for (uri in songs.values) {
            try {
                context.contentResolver.delete(uri, null, null)
            } catch (e: SecurityException) {
                refused += uri
                if (ask == null && e is RecoverableSecurityException) ask = e.userAction.actionIntent.intentSender
            }
        }
        if (refused.isEmpty()) return null
        // Android 11 and up can ask for all of them at once.
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) MediaStore.createDeleteRequest(context.contentResolver, refused).intentSender else ask
    }
}
