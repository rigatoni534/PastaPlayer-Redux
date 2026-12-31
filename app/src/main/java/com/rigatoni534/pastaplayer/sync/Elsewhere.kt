package com.rigatoni534.pastaplayer.sync

import android.os.SystemClock
import androidx.media3.common.MediaItem
import com.rigatoni534.pastaplayer.playback.PlayerController
import kotlin.math.abs

/**
 * Which paired device's song to show in place of this one's own (the TV does that): whoever's
 * playing, or else, with nothing on here, whoever has something on. Null for this device's own.
 */
fun pickElsewhere(peers: List<Peer>, around: Map<String, Around>, ownPlaying: Boolean, hasOwn: Boolean): Pair<Peer, Around>? {
    if (ownPlaying) return null
    // One that's only following a sync group has a copy of someone else's.
    val candidates = peers.mapNotNull { p -> around[p.id]?.takeIf { it.here && it.playing?.let { s -> s.holding || !s.group } == true }?.let { p to it } }
    return candidates.firstOrNull { it.second.playing!!.playing } ?: if (hasOwn) null else candidates.firstOrNull()
}

/** A song on another device as last heard of, with a clock that goes on by itself. */
class SongElsewhere(val peer: Peer, val item: MediaItem, now: Around, before: SongElsewhere?) {
    val playing = now.playing!!.playing
    val durationMs = now.playing!!.song.key.durationMs
    val song = now.playing!!.song
    val shuffle = now.playing!!.shuffle
    val repeat = now.playing!!.repeat
    /** Whether its device can be told to shuffle and repeat. */
    val modes = now.playing!!.modes
    private val from: Long
    private val at: Long

    init {
        val heard = now.positionMs()
        val same = before?.takeIf { it.item.mediaId == item.mediaId && it.playing == playing }
        // News takes a moment to arrive, and never quite the same moment: only a real jump moves it.
        if (same != null && abs(same.positionMs() - heard) < 350) {
            from = same.from
            at = same.at
        } else {
            from = heard
            at = SystemClock.elapsedRealtime()
        }
    }

    fun positionMs() = (from + if (playing) SystemClock.elapsedRealtime() - at else 0L).coerceIn(0L, durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE)
}

/** A [SongElsewhere] as the player screens take it: the buttons work on the device it's on. */
class Followed(private val song: SongElsewhere) : PlayerController.Elsewhere {
    override val item get() = song.item
    override val playing get() = song.playing
    override val durationMs get() = song.durationMs
    override fun positionMs() = song.positionMs()
    override fun toggle() = Sync.control(song.peer, if (playing) "pause" else "play")
    override fun next() = Sync.control(song.peer, "next")
    override fun previous() = Sync.control(song.peer, "previous")
    override fun seekTo(ms: Long) = Sync.control(song.peer, "seek", ms)
    val shuffle get() = song.shuffle
    val repeat get() = song.repeat
    val modes get() = song.modes
    fun shuffle(on: Boolean) = Sync.control(song.peer, "shuffle", if (on) 1L else 0L)
    fun repeat(mode: Int) = Sync.control(song.peer, "repeat", mode.toLong())
}

/**
 * When the phone's notification for a sync group's song stays and when it goes (see GroupNotice).
 * A short gap doesn't take it away: once gone, Android may not let it come back until the app's opened.
 */
class NoticeClock(private val lostMs: Long = 30_000, private val pausedMs: Long = 10 * 60_000L) {
    enum class Say { Show, Wait, Gone }

    private var lostAt: Long? = null
    private var pausedAt: Long? = null

    /**
     * [inGroup]: sync and the group are on. [here]: the music is on this device itself, which has its
     * own notification. [playing]: whether the group's song is, or null while its holder isn't heard from.
     */
    fun look(now: Long, inGroup: Boolean, here: Boolean, playing: Boolean?): Say {
        if (!inGroup || here) return Say.Gone
        if (playing == null) return if (now - (lostAt ?: now.also { lostAt = it }) >= lostMs) Say.Gone else Say.Wait
        lostAt = null
        if (playing) pausedAt = null
        else if (now - (pausedAt ?: now.also { pausedAt = it }) >= pausedMs) return Say.Gone
        return Say.Show
    }
}
