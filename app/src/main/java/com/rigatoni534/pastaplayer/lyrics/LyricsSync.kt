package com.rigatoni534.pastaplayer.lyrics

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.rigatoni534.pastaplayer.music.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * "Get synced lyrics" in More: goes through the whole library and, for every song without timed
 * lyrics, fetches them from LRCLIB and keeps them on the phone. Runs on after leaving the screen.
 */
object LyricsSync {
    data class Progress(val done: Int, val total: Int, val synced: Int, val running: Boolean)

    /** Null until the first run. Compose state. */
    var progress by mutableStateOf<Progress?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    fun start(context: Context, songs: List<Song>) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        job = scope.launch {
            var synced = 0
            progress = Progress(0, songs.size, 0, true)
            for ((i, song) in songs.withIndex()) {
                if (!isActive) break
                if (LyricsRepository.syncOne(app, song.toLyricsItem())) synced++
                progress = Progress(i + 1, songs.size, synced, true)
                delay(120) // Be gentle with LRCLIB.
            }
            progress = progress?.copy(running = false)
        }
    }

    fun stop() {
        job?.cancel()
        progress = progress?.copy(running = false)
    }

    private fun Song.toLyricsItem() = MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album).setDurationMs(durationMs).build(),
        )
        .build()
}
