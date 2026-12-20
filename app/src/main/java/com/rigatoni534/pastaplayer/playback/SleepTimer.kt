package com.rigatoni534.pastaplayer.playback

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

/**
 * Pauses the music after a while, or when the song that's on ends. It runs next to the player in
 * [PlaybackService], so it keeps going with the screen off and the app closed. The last few
 * seconds fade out instead of stopping dead.
 */
@OptIn(UnstableApi::class)
object SleepTimer {
    /** When the music will pause ([SystemClock.elapsedRealtime]), or null. */
    var endsAt by mutableStateOf<Long?>(null)
        private set

    /** Pausing when the current song ends. */
    var endOfSong by mutableStateOf(false)
        private set

    /** The timer only works while the service (and its player) is running. */
    var available by mutableStateOf(false)
        private set

    private const val FadeMillis = 10_000L
    private var player: ExoPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val step = Runnable { tick() }

    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // Paused at the end of the song, as asked: that's the timer done.
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && endOfSong) {
                pauseAtEnd(false)
            }
        }
    }

    internal fun attach(exo: ExoPlayer) {
        player = exo
        exo.addListener(listener)
        available = true
    }

    internal fun detach() {
        cancel()
        player?.removeListener(listener)
        player = null
        available = false
    }

    /** Pause in [minutes] (replacing any timer that's set). */
    fun start(minutes: Int) {
        val exo = player ?: return
        pauseAtEnd(false)
        exo.volume = 1f
        endsAt = SystemClock.elapsedRealtime() + minutes * 60_000L
        handler.removeCallbacks(step)
        tick()
    }

    /** Pause when the song that's on ends. */
    fun atEndOfSong() {
        cancel()
        pauseAtEnd(true)
    }

    fun cancel() {
        handler.removeCallbacks(step)
        endsAt = null
        player?.volume = 1f
        pauseAtEnd(false)
    }

    private fun pauseAtEnd(on: Boolean) {
        endOfSong = on
        player?.pauseAtEndOfMediaItems = on
    }

    private fun tick() {
        val end = endsAt ?: return
        val exo = player ?: return
        val left = end - SystemClock.elapsedRealtime()
        when {
            left <= 0 -> {
                exo.pause()
                exo.volume = 1f
                endsAt = null
            }
            left <= FadeMillis -> {
                exo.volume = (left.toFloat() / FadeMillis).coerceIn(0f, 1f)
                handler.postDelayed(step, 200)
            }
            else -> {
                exo.volume = 1f
                handler.postDelayed(step, minOf(left - FadeMillis, 30_000L))
            }
        }
    }
}
