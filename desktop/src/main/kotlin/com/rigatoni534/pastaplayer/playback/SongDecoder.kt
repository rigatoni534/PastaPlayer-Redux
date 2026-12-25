package com.rigatoni534.pastaplayer.playback

import android.content.Context
import android.net.Uri
import com.rigatoni534.pastaplayer.music.MusicSource
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Turns a song's file into sound, to listen to it (not to play it). See the phone's for the rules. */
object SongDecoder {
    class Chunk {
        var left = FloatArray(0)
        var right = FloatArray(0)
        var count = 0
        var rate = 0
        var atUs = 0L
    }

    suspend fun decode(@Suppress("UNUSED_PARAMETER") context: Context, uri: Uri, startAt: (Long) -> Long = { 0L }, hear: (Chunk) -> Boolean): Boolean {
        val file = MusicSource.file(uri) ?: return false
        SoundFile(file).use { sound ->
            sound.startSound()
            val from = startAt(sound.durationMs * 1000)
            if (from > 0) sound.seek(from)
            val chunk = Chunk().apply { rate = sound.rate }
            var any = false
            while (sound.read()) {
                currentCoroutineContext().ensureActive()
                any = true
                chunk.left = sound.left
                chunk.right = sound.right
                chunk.count = sound.count
                chunk.atUs = sound.atUs
                if (!hear(chunk)) break
            }
            return any
        }
    }
}
