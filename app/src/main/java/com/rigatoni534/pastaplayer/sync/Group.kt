package com.rigatoni534.pastaplayer.sync

import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import com.rigatoni534.pastaplayer.integrations.Discord
import com.rigatoni534.pastaplayer.integrations.DiscordDoor
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.playback.LivePlayer
import com.rigatoni534.pastaplayer.playback.PlayerController
import kotlinx.coroutines.delay
import java.io.IOException
import kotlin.math.abs

/**
 * A sync group: the paired devices that switch it on share one Now Playing. Whichever started the
 * music last **holds** it (the queue and the clock are its player's). The others follow: they show
 * its song, their buttons work on it, and the ones picked under "Play on" play it too, keeping in
 * time. Main thread only.
 */
object Group {
    var on by mutableStateOf(false)
        private set
    /** The ids of the devices that sound; null: every one in the group. The holder's say, copied by the rest. */
    var outputs by mutableStateOf<Set<String>?>(null)
        private set
    /** The id of the device that holds the music this one is following. */
    var host by mutableStateOf<String?>(null)
        private set
    /** How far ahead of the holder this device plays, to make up for speakers that are late. */
    var timingMs by mutableIntStateOf(0)
        private set
    /** This device holds the music. */
    var holding = false
        private set
    private var heldSince = 0L
    /** How long this device has held it. */
    fun heldMs() = if (holding) SystemClock.elapsedRealtime() - heldSince else 0L

    private var prefs: SharedPreferences? = null

    internal fun prepare(p: SharedPreferences) {
        prefs = p
        on = p.getBoolean("group", false)
        timingMs = p.getInt("group_timing", 0)
    }

    fun turn(on: Boolean) {
        this.on = on
        prefs?.edit()?.putBoolean("group", on)?.apply()
        dropped = false
    }

    fun setTiming(ms: Int) {
        timingMs = ms.coerceIn(-500, 500)
        prefs?.edit()?.putInt("group_timing", timingMs)?.apply()
    }

    /** Picks which devices sound; null for all of them. */
    fun choose(ids: Set<String>?) {
        dropped = false
        outputs = ids
        holder()?.let { Sync.control(it, "outputs:" + (ids?.joinToString(",") ?: "all")) }
    }

    /** Another device's pick, as it arrives at the holder. */
    internal fun chosen(said: String) {
        dropped = false
        outputs = if (said == "all") null else said.split(',').toSet()
    }

    /** Whether this device sounds. */
    val sounds: Boolean
        // If none of the devices picked is around any more, the music shouldn't just go silent.
        get() = outputs?.let { ids -> Sync.node.id in ids || ids.none { Sync.around[it]?.here == true } } != false

    private var player: Player? = null
    /** The ids of the holder's songs as put on here. */
    private var copies = emptySet<String>()
    private var loadedAt = 0L
    private var soughtAt = 0L
    /** This device's own changes are being made: not the user's. */
    private var ours = false
    /** Something else took the sound here (a call, unplugged headphones): don't take it back. */
    private var dropped = false
    private var holderPlayed = false
    private var muted = false
    private var shown: SongElsewhere? = null
    private var heard: Around? = null
    /** Since when the holder hasn't been heard from, or 0. */
    private var lostAt = 0L

    /** Whether [mediaId] is a copy of the holder's song, not something this device put on itself. */
    fun isCopy(mediaId: String?) = host != null && mediaId in copies

    private fun holder(): Peer? = host?.let { Sync.node.peer(it) }

    private val listener = object : Player.Listener {
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            // A new list put on by the user: this device holds the music from now.
            if (ours || reason != 0 || timeline.isEmpty) return
            if (SystemClock.elapsedRealtime() - loadedAt < 3_000 && isCopy(player?.currentMediaItem?.mediaId)) return
            claim()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (ours) return
            if (reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                if (!playWhenReady && isCopy(player?.currentMediaItem?.mediaId)) dropped = true
                return
            }
            // The notification or headset on a follower is for the whole group.
            val there = holder()
            if (there != null && isCopy(player?.currentMediaItem?.mediaId)) Sync.control(there, if (playWhenReady) "play" else "pause")
            else if (playWhenReady) claim()
        }
    }

    private fun claim() {
        if (!on) return
        holding = true
        heldSince = SystemClock.elapsedRealtime()
        stopFollowing()
        copies = emptySet()
        dropped = false
    }

    private inline fun quietly(block: () -> Unit) {
        ours = true
        try {
            block()
        } finally {
            ours = false
        }
    }

    /** Runs while sync does. */
    internal suspend fun run() {
        var looking = false
        try {
            while (true) {
                if (on != looking) {
                    looking = on
                    if (on) Sync.startLooking() else {
                        Sync.stopLooking()
                        leave()
                    }
                }
                if (on && Shared.Song in Sync.wanted) tick()
                tellDiscord()
                delay(500)
            }
        } finally {
            if (looking) Sync.stopLooking()
            leave()
            tellDiscord()
        }
    }

    private var toldDiscord = false

    /** While this device follows another, Discord hears of the group's song, sounding here or not. */
    private fun tellDiscord() {
        val following = host != null
        // Not on the TV, or a build without it: there's nothing there to even ask.
        if (!DiscordDoor.isThere || !following && !toldDiscord) return
        toldDiscord = following
        val there = host?.let { Sync.around[it] }
        Discord.follow(there, hostShares = there?.playing?.discord == true, following = following)
    }

    private fun leave() {
        stopFollowing()
        mute(false)
        holding = false
        player?.removeListener(listener)
        player = null
    }

    private suspend fun tick() {
        val p = LivePlayer.now
        if (p !== player) {
            player?.removeListener(listener)
            player = p
            muted = false
            p?.addListener(listener)
        }
        val now = SystemClock.elapsedRealtime()
        // Whoever took hold of it last.
        val newest = Sync.node.peers.value.mapNotNull { peer ->
            val around = Sync.around[peer.id]
            val playing = around?.playing
            if (around == null || !around.here || playing == null || !playing.group || !playing.holding) null
            else Triple(peer, around, playing.heldMs + (now - around.heardAt))
        }.minByOrNull { it.third }
        if (holding && p?.currentMediaItem == null) holding = false
        // One missed word from the holder isn't it leaving: don't grab the music off it.
        if (newest == null && host != null) {
            if (lostAt == 0L) lostAt = now
            if (now - lostAt < 8_000) return
        }
        lostAt = 0
        // Music going and nobody holding it: this device does.
        if (!holding && newest == null && p?.isPlaying == true) claim()
        if (newest != null && (!holding || newest.third < heldMs())) {
            follow(newest.first, newest.second, p)
        } else {
            stopFollowing()
            if (holding) mute(!sounds)
        }
    }

    private suspend fun follow(peer: Peer, around: Around, p: Player?) {
        val there = around.playing ?: return
        // Someone else put music on: what was on here makes way.
        if (holding) quietly { p?.pause() }
        holding = false
        mute(false)
        host = peer.id
        outputs = there.outputs?.toSet()
        show(peer, around)
        if (there.playing && !holderPlayed) dropped = false
        holderPlayed = there.playing
        if (!sounds) {
            if (p != null && p.playWhenReady && isCopy(p.currentMediaItem?.mediaId)) quietly { p.pause() }
            return
        }
        if (dropped) return
        val item = p?.currentMediaItem
        if (p != null && item != null && item.mediaId in copies && same(item, there.song.key)) return keepUp(p, around)
        // At the very end of a song, the two may move on a moment apart: let it happen.
        val length = there.song.key.durationMs
        if (item != null && item.mediaId in copies && length > 0 && length - around.positionMs() < 1_500) return
        load(peer, around, p)
    }

    private fun same(item: MediaItem, key: SongKey): Boolean {
        val m = item.mediaMetadata
        return SongKey(m.title?.toString().orEmpty(), PlayerController.artistTag(item), m.albumTitle?.toString().orEmpty(), m.durationMs ?: 0L).matches(key)
    }

    private fun wanted(around: Around) = (around.positionMs() + timingMs).coerceAtLeast(0)

    /** Puts the holder's song on here. */
    private suspend fun load(peer: Peer, around: Around, p: Player?) {
        val key = around.playing!!.song.key
        if (p != null) for (i in 0 until p.mediaItemCount) {
            val item = p.getMediaItemAt(i)
            if (item.mediaId in copies && same(item, key)) return quietly { p.seekTo(i, wanted(around)) }
        }
        if (SystemClock.elapsedRealtime() - loadedAt < 3_000) return
        val there = try {
            Sync.node.playing(peer, queue = true)
        } catch (_: IOException) {
            null
        } ?: return
        val (items, at) = Sync.itemsOf(peer, there, stream = true) ?: return
        copies = items.mapTo(HashSet()) { it.mediaId }
        loadedAt = SystemClock.elapsedRealtime()
        quietly { PlayerController.playItems(items, at, wanted(around), there.repeat, there.playing) }
    }

    /** The same song is on: play or pause with the holder, and close any gap, gently if it's small. */
    private fun keepUp(p: Player, around: Around) = quietly {
        val playing = around.playing!!.playing
        if (p.playWhenReady != playing) {
            if (playing) {
                if (p.playbackState == Player.STATE_IDLE) p.prepare()
                p.play()
            } else p.pause()
        }
        val to = wanted(around)
        val ahead = p.currentPosition - to
        if (!playing) {
            if (abs(ahead) > 300) p.seekTo(to)
            p.setPlaybackSpeed(1f)
        } else if (p.playbackState == Player.STATE_READY) {
            val now = SystemClock.elapsedRealtime()
            if (abs(ahead) > 400 && now - soughtAt > 2_000) {
                soughtAt = now
                p.setPlaybackSpeed(1f)
                // Seeking takes a moment itself.
                p.seekTo(to + 100)
            } else p.setPlaybackSpeed(if (ahead > 40) 0.97f else if (ahead < -40) 1.03f else 1f)
        }
    }

    /** The holder's song, on this device's screens, with the buttons working on the holder. */
    private fun show(peer: Peer, around: Around) {
        if (around === heard) return
        val song = around.playing!!.song
        val before = shown?.takeIf { it.peer.id == peer.id }
        val item = before?.takeIf { it.song == song }?.item
            ?: (MusicLibrary.state.value as? LibraryState.Ready)?.song(song.key)?.let(PlayerController::itemOf)
            ?: RemoteSongs.item(peer, song, stream = true)
            ?: return
        heard = around
        shown = SongElsewhere(peer, item, around, shown).also { PlayerController.show(Followed(it)) }
    }

    private fun stopFollowing() {
        if (host == null) return
        host = null
        heard = null
        if (shown != null) {
            shown = null
            PlayerController.show(null)
        }
        player?.let { quietly { it.setPlaybackSpeed(1f) } }
    }

    /** The holder, left out of "Play on", keeps time without being heard. */
    private fun mute(yes: Boolean) {
        val p = player ?: return
        if (yes) p.volume = 0f else if (muted) p.volume = 1f
        muted = yes
    }
}
