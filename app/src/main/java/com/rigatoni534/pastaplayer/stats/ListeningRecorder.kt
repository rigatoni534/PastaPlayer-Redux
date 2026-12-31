package com.rigatoni534.pastaplayer.stats

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rigatoni534.pastaplayer.playback.Picked
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.sync.Group
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Notes what's listened to, from inside the playback service, so it counts with the app closed
 * too. Only time with sound coming out counts: pauses and buffering don't, and jumping around in a
 * song doesn't add or lose any. Saved every half minute, so a killed app loses next to nothing.
 */
class ListeningRecorder(context: Context, private val player: Player, private val scope: CoroutineScope) : Player.Listener {
    private val app = context.applicationContext

    private inner class Session(val item: MediaItem) {
        /** A sync group plays the same song on several devices: only the one holding it counts it. */
        val copy = Group.isCopy(item.mediaId)
        val startedAt = System.currentTimeMillis()
        /** Chosen by hand, not just next in line. */
        val picked = Picked.take(item.mediaId)
        var listened = 0L
        var since: Long? = null
        var duration = item.mediaMetadata.durationMs ?: 0L
        var row: Long? = null
        // Saves run in the background and could pass each other: an older one never replaces a newer one.
        var asked = 0
        var written = 0
        val saving = Mutex()

        fun total() = listened + (since?.let { SystemClock.elapsedRealtime() - it } ?: 0L)
    }

    private var session: Session? = null

    fun start() {
        player.addListener(this)
        begin(player.currentMediaItem)
        scope.launch {
            while (isActive) {
                delay(30_000)
                session?.takeIf { it.since != null }?.let { save(it, skipped = false) }
            }
        }
    }

    fun stop() {
        player.removeListener(this)
        finish(byHand = false, goingBack = false)
    }

    private fun begin(item: MediaItem?) {
        session = item?.let { Session(it) }?.also { if (player.isPlaying) it.since = SystemClock.elapsedRealtime() }
    }

    private fun finish(byHand: Boolean, goingBack: Boolean) {
        val s = session ?: return
        session = null
        s.listened = s.total()
        s.since = null
        save(s, skipped = ListeningRules.isSkip(s.listened, s.duration, byHand, goingBack))
    }

    private fun save(s: Session, skipped: Boolean) {
        if (s.copy) return
        // On the TV songs come from another device, and have no number here.
        val id = s.item.mediaId.toLongOrNull() ?: -1L
        val listened = s.total()
        // A song passed over in under a second (skipping through several) still counts as skipped.
        if (listened < 1_000 && !skipped) return
        val m = s.item.mediaMetadata
        val entry = ListeningStats.Entry(
            songId = id,
            title = m.title?.toString() ?: "Untitled",
            artist = PlayerController.artistTag(s.item),
            albumId = m.extras?.getLong(PlayerController.AlbumIdKey, -1L) ?: -1L,
            atMs = s.startedAt,
            listenedMs = listened,
            played = ListeningRules.isPlay(listened, s.duration),
            skipped = skipped,
            picked = s.picked,
        )
        val turn = ++s.asked
        // Outlives the service: the last song is written as it shuts down.
        CoroutineScope(Dispatchers.IO).launch {
            
            s.saving.withLock {
                if (turn < s.written) return@withLock
                s.written = turn
                runCatching { s.row = ListeningStats.write(app, entry, s.row) }.onFailure { Log.w("ListeningStats", "Couldn't save", it) }
            }
       
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        // The song can finish loading before the service hears which one it is.
        val s = session ?: run { begin(player.currentMediaItem); session } ?: return
        if (isPlaying) {
            if (s.since == null) s.since = SystemClock.elapsedRealtime()
        } else {
            s.listened = s.total()
            s.since = null
            save(s, skipped = false)
        }
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.contains(Player.EVENT_TIMELINE_CHANGED) || events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED)) {
            player.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.let { session?.duration = it }
        }
    }

    /** Which way the last jump between songs went. */
    private var goingBack = false

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        val timeline = player.currentTimeline
        val old = oldPosition.mediaItemIndex
        val new = newPosition.mediaItemIndex
        goingBack = old != new && old < timeline.windowCount &&
            timeline.getPreviousWindowIndex(old, player.repeatMode, player.shuffleModeEnabled) == new &&
            timeline.getNextWindowIndex(old, player.repeatMode, player.shuffleModeEnabled) != new
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        // Moving to another song by hand (next, or picking one from the queue) can be a skip; the
        // song ending, repeating or a new list being put on isn't.
        finish(byHand = reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK, goingBack = goingBack)
        goingBack = false
        begin(mediaItem)
    }
}
