package com.rigatoni534.pastaplayer.playback

import android.os.Bundle
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.rigatoni534.pastaplayer.sync.Around
import com.rigatoni534.pastaplayer.sync.Peer
import com.rigatoni534.pastaplayer.sync.QueuedSong
import com.rigatoni534.pastaplayer.sync.RemoteSongs
import com.rigatoni534.pastaplayer.sync.SongElsewhere
import com.rigatoni534.pastaplayer.sync.Sync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Another device's song as a [Player], for the media session on the TV: a home screen connected to
 * it (Better Together) sees and controls that song as if the TV played it. Nothing sounds here, so
 * it never asks for audio focus. Main thread only.
 */
@OptIn(UnstableApi::class)
class MirrorPlayer(
    private val scope: CoroutineScope,
    /** How another device's song is put into this one. */
    private val itemFor: (Peer, QueuedSong) -> MediaItem? = { peer, song -> RemoteSongs.item(peer, song) },
) : SimpleBasePlayer(Looper.getMainLooper()) {
    private var song: SongElsewhere? = null
    private var entry: MediaItemData? = null
    /** The other device isn't answering: the song stands still where it was. */
    private var lostAt: Long? = null
    private var jumped = false

    fun stall() {
        if (lostAt != null) return
        lostAt = song?.positionMs() ?: return
        invalidateState()
    }

    /** Takes the latest from [peer]. False if there's nothing of it to show. */
    fun show(peer: Peer, around: Around): Boolean {
        val playing = around.playing ?: return false
        val before = song?.takeIf { it.peer.id == peer.id }
        val same = before?.takeIf { it.song == playing.song }
        // Marked, so this app's own screens don't take it for something on here (see PlayerController).
        val item = same?.item ?: itemFor(peer, playing.song)?.let { made ->
            val extras = Bundle(made.mediaMetadata.extras ?: Bundle.EMPTY).apply { putString(PlayerController.MirrorKey, peer.id) }
            made.buildUpon().setMediaMetadata(made.mediaMetadata.buildUpon().setExtras(extras).build()).build()
        } ?: return false
        val now = SongElsewhere(peer, item, around, before)
        // Someone moved to another place in it over there: the progress bar has to hear of it.
        jumped = before != null && before.item.mediaId == item.mediaId && abs(before.positionMs() - now.positionMs()) > 1_500
        lostAt = null
        song = now
        entry = MediaItemData.Builder(item.mediaId)
            .setMediaItem(item)
            .setDurationUs(if (now.durationMs > 0) now.durationMs * 1000 else C.TIME_UNSET)
            .setIsSeekable(true)
            .build()
        invalidateState()
        return true
    }

    override fun getState(): State {
        val state = State.Builder().setAvailableCommands(Commands)
        val now = song ?: return state.build()
        if (jumped) {
            jumped = false
            state.setPositionDiscontinuity(Player.DISCONTINUITY_REASON_SEEK, now.positionMs())
        }
        val stalled = lostAt
        return state
            .setPlaylist(listOfNotNull(entry))
            .setCurrentMediaItemIndex(0)
            .setPlaybackState(Player.STATE_READY)
            .setPlayWhenReady(now.playing && stalled == null, Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE)
            .setContentPositionMs(PositionSupplier { stalled ?: now.positionMs() })
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean) = ask(if (playWhenReady) "play" else "pause")

    override fun handleStop() = ask("pause")

    override fun handlePrepare(): ListenableFuture<*> = Futures.immediateVoidFuture()

    override fun handleRelease(): ListenableFuture<*> = Futures.immediateVoidFuture()

    // There's only the one song in this list: next and previous are the other device's to work out.
    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int) = when (seekCommand) {
        Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> ask("next")
        Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> ask("previous")
        else -> ask("seek", if (positionMs == C.TIME_UNSET) 0 else positionMs)
    }

    /** Asks the other device, and is done once what came of it has been heard. */
    private fun ask(action: String, ms: Long = 0): ListenableFuture<*> {
        val peer = song?.peer ?: return Futures.immediateVoidFuture()
        val done = SettableFuture.create<Unit>()
        scope.launch {
            try {
                Sync.controlNow(peer, action, ms)
                Sync.around[peer.id]?.let { show(peer, it) }
            } finally {
                done.set(Unit)
            }
        }
        return done
    }

    private companion object {
        val Commands = Player.Commands.Builder()
            .addAll(
                Player.COMMAND_PLAY_PAUSE, Player.COMMAND_PREPARE, Player.COMMAND_STOP, Player.COMMAND_RELEASE,
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
                Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD,
                Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_TIMELINE, Player.COMMAND_GET_METADATA,
            )
            .build()
    }
}
