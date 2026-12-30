package com.rigatoni534.pastaplayer.playback

import com.rigatoni534.pastaplayer.R
import com.google.common.collect.ImmutableList
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionError
import androidx.media3.session.SessionCommand
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.CommandButton
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import com.rigatoni534.pastaplayer.lyrics.LyricsRepository
import com.rigatoni534.pastaplayer.settings.SettingsRepository
import com.rigatoni534.pastaplayer.stats.ListeningRecorder
import android.os.Bundle
import android.os.PowerManager
import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.AudioEffect
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import android.content.Context
import java.nio.ByteBuffer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.rigatoni534.pastaplayer.MainActivity
import com.rigatoni534.pastaplayer.integrations.Discord
import com.rigatoni534.pastaplayer.integrations.NowPlayingLink
import com.rigatoni534.pastaplayer.integrations.TogetherPlayer
import com.rigatoni534.pastaplayer.integrations.discordContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.rigatoni534.pastaplayer.sync.RemoteSongs
import com.rigatoni534.pastaplayer.sync.Sync

/**
 * Plays music in the background. Media3 gives it the playback notification, lock-screen and
 * headphone controls, and keeps it running in the foreground while something plays.
 *
 * The notification (and what Samsung's Now Bar, the lock screen and Quick Settings show) has
 * PastaPlayer's own icon, shuffle and repeat buttons on either side of previous / play / next,
 * a seek bar, and opens straight into the player when tapped.
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** Notes what's listened to, for the statistics page. */
    private var listening: ListeningRecorder? = null
    /** Tells Pastaboard what's playing (Better Together). */
    private var pastaboard: NowPlayingLink? = null
    /** Gives a home screen the lyrics (Better Together). */
    private var home: TogetherPlayer? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        scope.launch { SettingsRepository.flow(this@PlaybackService).collect { Equalizer.use(it.equalizer, it.eqGains) } }
        val player = ExoPlayer.Builder(this, EqRenderers(this))
            .setMediaSourceFactory(DefaultMediaSourceFactory(RemoteSongs.sources(this)))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            // Pause when headphones are unplugged.
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.playInOrder()
        // Tapping the notification or the Now Bar opens the full player.
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java)
                .setAction(MainActivity.ActionOpenPlayer)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelName(R.string.playback_channel)
                .build()
                .apply { setSmallIcon(R.drawable.ic_notification) },
        )
        val together = TogetherPlayer(this, player, scope).also { home = it }
        val built = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setCallback(Callback())
            .setMediaButtonPreferences(buttons(player))
            .build()
        session = built
        together.start(built)
        // Keep the shuffle and repeat buttons showing what's on.
        player.addListener(object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = built.setMediaButtonPreferences(buttons(player))
            override fun onRepeatModeChanged(repeatMode: Int) = built.setMediaButtonPreferences(buttons(player))
            // The player reads each song's tags as it opens it; lyrics among them go to the lyrics view.
            override fun onTracksChanged(tracks: Tracks) {
                LyricsRepository.fromPlayer(player.currentMediaItem?.mediaId, tracks)
                Tempo.fromPlayer(player.currentMediaItem?.mediaId, tracks)
            }
        })
        LivePlayer.now = player
        Outputs.apply()
        // Other devices can reach this one while music plays, and a while after (see Sync).
        player.addListener(object : Player.Listener {
            private var letGo: Job? = null
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                letGo?.cancel()
                if (isPlaying) Sync.hold(this@PlaybackService, "music")
                else letGo = scope.launch {
                    delay(10 * 60_000L)
                    Sync.release("music")
                }
            }
        })
        // Paused here because it went on on the TV, which still gets the songs from here: don't fall asleep.
        val awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pastaplayer:lending").apply { setReferenceCounted(false) }
        scope.launch {
            try {
                Sync.lending.collectLatest { on ->
                    triggerNotificationUpdate()
                    while (on) {
                        awake.acquire(2 * 60_000L)
                        delay(60_000)
                    }
                    awake.release()
                }
            } finally {
                awake.release()
            }
        }
        SleepTimer.attach(player)
        listening = ListeningRecorder(this, player, scope).also { it.start() }
        pastaboard = NowPlayingLink(this, player, scope).also { it.start() }
        discordContext = applicationContext
        Discord.attach(player)
        // Let the phone's equalizer (and other sound effects apps) work on PastaPlayer's sound.
        audioSession = player.audioSessionId
        sendBroadcast(effectsIntent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION, player.audioSessionId))
    }

    /** In the foreground while music plays, as usual, and while another device plays songs from here. */
    @OptIn(UnstableApi::class)
    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) =
        super.onUpdateNotification(session, startInForegroundRequired || Sync.lending.value)

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Swiped away from recents: keep playing if music is on, otherwise stop. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (Sync.lending.value) return
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        LivePlayer.now = null
        Sync.release("music")
        SleepTimer.detach()
        listening?.stop()
        listening = null
        Discord.detach()
        pastaboard?.stop()
        pastaboard = null
        home?.stop()
        home = null
        scope.cancel()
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
        private const val ShuffleAction = "pastaplayer.shuffle"
        private const val RepeatAction = "pastaplayer.repeat"
        private val ShuffleCommand = SessionCommand(ShuffleAction, Bundle.EMPTY)
        private val RepeatCommand = SessionCommand(RepeatAction, Bundle.EMPTY)

        /**
         * Shuffle (before previous) and repeat (after next), each showing whether it's on. Phones
         * put these two either side of the usual three buttons in the notification and Now Bar.
         */
        @OptIn(UnstableApi::class)
        private fun buttons(player: Player): ImmutableList<CommandButton> {
            val shuffle = player.shuffleModeEnabled
            val shuffleButton = CommandButton.Builder(if (shuffle) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF)
                .setDisplayName(if (shuffle) "Shuffle is on" else "Shuffle")
                .setSessionCommand(ShuffleCommand)
                .setSlots(CommandButton.SLOT_BACK_SECONDARY, CommandButton.SLOT_OVERFLOW)
                .build()
            val repeatButton = CommandButton.Builder(
                when (player.repeatMode) {
                    Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                    Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                    else -> CommandButton.ICON_REPEAT_OFF
                },
            )
                .setDisplayName(
                    when (player.repeatMode) {
                        Player.REPEAT_MODE_ONE -> "Repeating this song"
                        Player.REPEAT_MODE_ALL -> "Repeating all"
                        else -> "Repeat"
                    },
                )
                .setSessionCommand(RepeatCommand)
                .setSlots(CommandButton.SLOT_FORWARD_SECONDARY, CommandButton.SLOT_OVERFLOW)
                .build()
            return ImmutableList.of(shuffleButton, repeatButton)
        }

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

    private inner class Callback : MediaSession.Callback {
        @OptIn(UnstableApi::class)
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(ShuffleCommand).add(RepeatCommand).add(TogetherPlayer.LyricsCommand).build(),
                )
                .setMediaButtonPreferences(buttons(session.player))
                .build()

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            val player = session.player
            when (customCommand.customAction) {
                ShuffleAction -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                RepeatAction -> player.repeatMode = when (player.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                TogetherPlayer.CommandLyrics -> {
                    val lyrics = home?.ask(controller, args) ?: return Futures.immediateFuture(SessionResult(SessionError.ERROR_INVALID_STATE))
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS, lyrics))
                }
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
            home?.gone(controller)
        }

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

/** ExoPlayer's own, with the equalizer on the way to the speakers. */
@OptIn(UnstableApi::class)
private class EqRenderers(context: Context) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink =
        DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
            .setAudioProcessors(arrayOf(EqProcessor()))
            .build()
}

/** Runs what plays through an [EqFilter]. It's always in the way, so turning the equalizer on doesn't interrupt the song. */
@OptIn(UnstableApi::class)
internal class EqProcessor : BaseAudioProcessor() {
    private var filter: EqFilter? = null
    private var made: AudioProcessor.AudioFormat? = null
    private var sound = emptyArray<FloatArray>()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val format = inputAudioFormat
        val f = filter?.takeIf { made == format } ?: EqFilter(format.sampleRate, format.channelCount).also { filter = it; made = format }
        val channels = format.channelCount
        val frames = inputBuffer.remaining() / (2 * channels)
        if (frames == 0) return
        val out = replaceOutputBuffer(inputBuffer.remaining())
        if (!f.busy && Equalizer.wanted.all { it == 0f }) {
            out.put(inputBuffer)
        } else {
            if (sound.size != channels || sound[0].size < frames) sound = Array(channels) { FloatArray(frames) }
            for (i in 0 until frames) for (c in 0 until channels) sound[c][i] = inputBuffer.short.toFloat()
            f.run(sound, frames)
            for (i in 0 until frames) for (c in 0 until channels) out.putShort(Math.round(sound[c][i]).coerceIn(-32768, 32767).toShort())
        }
        out.flip()
    }

    override fun onReset() {
        filter = null
        made = null
        sound = emptyArray()
    }
}
