package com.rigatoni534.pastaplayer.playback

import com.rigatoni534.pastaplayer.integrations.Discord
import android.content.Context
import android.content.Intent
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import com.rigatoni534.pastaplayer.lyrics.LyricsRepository
import com.rigatoni534.pastaplayer.settings.SettingsRepository
import com.rigatoni534.pastaplayer.stats.ListeningRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The player and what goes with it, for as long as the app is open. */
class PlaybackService private constructor() {
    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

        val player: PcPlayer by lazy {
            PcPlayer().also { player ->
                player.loudness = Volume.level
                scope.launch { SettingsRepository.flow(Context.app).collect { Equalizer.use(it.equalizer, it.eqGains) } }
                ShuffleTaste.follow(Context.app, scope)
                player.playInOrder()
                player.addListener(object : Player.Listener {
                    override fun onTracksChanged(tracks: Tracks) {
                        LyricsRepository.fromPlayer(player.currentMediaItem?.mediaId, tracks)
                        Tempo.fromPlayer(player.currentMediaItem?.mediaId, tracks)
                    }
                })
                LivePlayer.now = player
                SleepTimer.attach(player)
                Discord.attach(player)
                ListeningRecorder(Context.app, player, scope).also { it.start() }
            }
        }

        /** Windows has its own; the app doesn't open it. */
        fun equalizerIntent(@Suppress("UNUSED_PARAMETER") packageName: String): Intent? = null
    }
}
