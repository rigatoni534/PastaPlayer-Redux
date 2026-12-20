package com.rigatoni534.pastaplayer.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.AudioEffect
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.rigatoni534.pastaplayer.MainActivity

/**
 * Plays music in the background. Media3 gives it the playback notification, lock-screen and
 * headphone controls, and keeps it running in the foreground while something plays.
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            // Pause when headphones are unplugged.
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setCallback(Callback)
            .build()
        SleepTimer.attach(player)
        // Let the phone's equalizer (and other sound effects apps) work on PastaPlayer's sound.
        audioSession = player.audioSessionId
        sendBroadcast(effectsIntent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION, player.audioSessionId))
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Swiped away from recents: keep playing if music is on, otherwise stop. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        SleepTimer.detach()
        session?.player?.let { sendBroadcast(effectsIntent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION, (it as ExoPlayer).audioSessionId)) }
        audioSession = null
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private fun effectsIntent(action: String, id: Int) = Intent(action)
        .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, id)
        .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
        .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)

    companion object {
        /** The player's audio session while the service runs, for opening the phone's equalizer. */
        var audioSession: Int? = null
            private set

        /** The phone's equalizer screen for PastaPlayer's sound, or null if music hasn't started yet. */
        fun equalizerIntent(packageName: String): Intent? = audioSession?.let { id ->
            Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
                .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, id)
                .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        }
    }

    private object Callback : MediaSession.Callback {
        /**
         * Items from a controller arrive without their playable address (only the request
         * metadata survives the trip), so rebuild each from the content URI it carries.
         */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
            mediaItems.mapTo(ArrayList()) { item ->
                val uri = item.requestMetadata.mediaUri
                if (item.localConfiguration == null && uri != null) item.buildUpon().setUri(uri).build() else item
            },
        )
    }
}
