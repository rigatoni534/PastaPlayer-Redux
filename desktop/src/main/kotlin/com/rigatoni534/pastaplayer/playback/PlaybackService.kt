package com.rigatoni534.pastaplayer.playback

import android.content.Context
import android.content.Intent
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import com.rigatoni534.pastaplayer.lyrics.LyricsRepository
import com.rigatoni534.pastaplayer.stats.ListeningRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The player and what goes with it, for as long as the app is open. */
class PlaybackService private constructor() {
    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

        val player: PcPlayer by lazy {
            PcPlayer().also { player ->
                val prefs = Context.app.getSharedPreferences("player", Context.MODE_PRIVATE)
                player.loudness = prefs.getFloat("volume", 1f)
                player.playInOrder()
                player.addListener(object : Player.Listener {
                    override fun onTracksChanged(tracks: Tracks) {
                        LyricsRepository.fromPlayer(player.currentMediaItem?.mediaId, tracks)
                        Tempo.fromPlayer(player.currentMediaItem?.mediaId, tracks)
                    }
                })
                SleepTimer.attach(player)
                ListeningRecorder(Context.app, player, scope).also { it.start() }
            }
        }

        /** Up or down by [by]; remembered for next time. Returns the new volume, 0..1. */
        fun changeVolume(by: Float): Float {
            player.loudness += by
            Context.app.getSharedPreferences("player", Context.MODE_PRIVATE).edit().putFloat("volume", player.loudness).apply()
            return player.loudness
        }

        /** Windows has its own; the app doesn't open it. */
        fun equalizerIntent(@Suppress("UNUSED_PARAMETER") packageName: String): Intent? = null
    }
}
