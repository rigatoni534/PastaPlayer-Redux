package com.rigatoni534.pastaplayer.extras

import android.content.Context
import android.content.IntentSender
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.pastaplayer.PcFiles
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
 * for any music player), and deleted again when the setting is turned off. Only the files listed in
 * [All] are ever touched.
 */
object PastaSongs {
    /** One file: its name, its size in bytes, and its SHA-256 (the download is checked against it). */
    class Track(val file: String, val size: Int, val sha256: String)

    internal var from = "https://raw.githubusercontent.com/rigatoni534/PastaPlayer-Redux/main/songs/"
    internal var All = PastaTracks

    val count get() = All.size
    val megabytes get() = (All.sumOf { it.size } + 500_000) / 1_000_000

    /** How many are here (null until it's been checked). */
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

    /** Deletes them. (Returns what to ask with first; a PC never needs to.) */
    suspend fun remove(context: Context): IntentSender? {
        val app = context.applicationContext
        job?.cancelAndJoin()
        progress = null
        problem = null
        withContext(Dispatchers.IO) {
            for (f in present(app).values) f.delete()
            folder.delete() // Only if it's empty.
        }
        check(app)
        MusicLibrary.refresh(app)
        return null
    }

    // ---- Files ----

    private val folder get() = File(PcFiles.music, Folder)

    private fun present(@Suppress("UNUSED_PARAMETER") context: Context): Map<String, File> =
        All.map { File(folder, it.file) }.filter { it.isFile }.associateBy { it.name }

    private suspend fun save(@Suppress("UNUSED_PARAMETER") context: Context, track: Track, onProgress: (Int) -> Unit) {
        folder.mkdirs()
        // Not a song until it's whole.
        val part = File(folder, track.file + ".part")
        try {
            part.outputStream().use { download(track, it, onProgress) }
            check(part.renameTo(File(folder, track.file))) { "Couldn't save ${track.file}" }
        } finally {
            part.delete()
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
}
