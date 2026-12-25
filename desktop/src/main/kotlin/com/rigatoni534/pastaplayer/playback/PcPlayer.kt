package com.rigatoni534.pastaplayer.playback

import android.widget.Toast
import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import com.rigatoni534.pastaplayer.music.MusicSource
import java.io.File

/**
 * The PC's player: a queue, going the way Media3's does on the phone (so everything written for that
 * one works the same), with [PcSound] making the sound. Only touched from the UI thread.
 */
class PcPlayer(private val fileOf: (MediaItem) -> File? = { item -> item.uri?.let(MusicSource::file) }) : ExoPlayer, PcSound.Listener {
    private class Entry(val item: MediaItem)

    private var entries = emptyList<Entry>()
    private var order: ShuffleOrder = PlayOrder.startingWith(C.INDEX_UNSET, 0)
    private var index = 0
    private var state = Player.STATE_IDLE
    private val sound = PcSound(this)
    private val listeners = ArrayList<Player.Listener>()

    private var tickets = 0
    /** The number of the song that's on, and of the one that follows it by itself. */
    private var ticket = -1
    private var nextTicket = -1
    private var nextEntry: Entry? = null
    private var startMs = 0L
    private var knownDuration: Long? = null
    private var failures = 0

    // ---- What there is ----

    private class Queue(private val count: Int, private val order: ShuffleOrder) : Timeline {
        override val windowCount get() = count
        override fun getFirstWindowIndex(shuffled: Boolean) = if (count == 0) C.INDEX_UNSET else if (shuffled) order.getFirstIndex() else 0

        override fun getNextWindowIndex(index: Int, repeatMode: Int, shuffled: Boolean): Int {
            if (index !in 0 until count) return C.INDEX_UNSET
            if (repeatMode == Player.REPEAT_MODE_ONE) return index
            val next = if (shuffled) order.getNextIndex(index) else (index + 1).takeIf { it < count } ?: C.INDEX_UNSET
            return if (next == C.INDEX_UNSET && repeatMode == Player.REPEAT_MODE_ALL) getFirstWindowIndex(shuffled) else next
        }

        override fun getPreviousWindowIndex(index: Int, repeatMode: Int, shuffled: Boolean): Int {
            if (index !in 0 until count) return C.INDEX_UNSET
            if (repeatMode == Player.REPEAT_MODE_ONE) return index
            val before = if (shuffled) order.getPreviousIndex(index) else index - 1
            return if (before == C.INDEX_UNSET && repeatMode == Player.REPEAT_MODE_ALL) (if (shuffled) order.getLastIndex() else count - 1) else before
        }
    }

    private var queue = Queue(0, order)
    override val currentTimeline: Timeline get() = queue
    override val currentMediaItem get() = entries.getOrNull(index)?.item
    override val currentMediaItemIndex get() = index
    override val mediaItemCount get() = entries.size
    override fun getMediaItemAt(index: Int) = entries[index].item
    override val playbackState get() = state
    override val isPlaying get() = playWhenReady && state == Player.STATE_READY && entries.isNotEmpty()
    override val duration get() = knownDuration ?: currentMediaItem?.mediaMetadata?.durationMs ?: C.TIME_UNSET

    override val currentPosition: Long
        get() = when {
            entries.isEmpty() -> 0L
            state == Player.STATE_ENDED -> duration.coerceAtLeast(0L)
            else -> (sound.position(ticket) ?: startMs).let { p -> if (duration > 0) p.coerceAtMost(duration) else p }
        }

    /** Next and previous by hand go on even while one song repeats. */
    private val stepping get() = if (repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else repeatMode
    override val nextMediaItemIndex get() = queue.getNextWindowIndex(index, stepping, shuffleModeEnabled)

    // ---- Telling everyone ----

    private class Before(val entry: Entry?, val index: Int, val at: Long, val playing: Boolean, val ready: Boolean, val state: Int)

    /**
     * Makes a change, then tells the listeners everything that's different, in the order Media3 does.
     * [reason] is why the song changed, if it does; [again] says it's the same song from the top.
     */
    private fun change(
        reason: Int, timeline: Boolean = false, jump: Boolean = false, again: Boolean = false,
        pauseReason: Int = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST, extra: Int? = null, block: () -> Unit,
    ) {
        val b = Before(entries.getOrNull(index), index, currentPosition, isPlaying, playWhenReady, state)
        block()
        if (timeline) queue = Queue(entries.size, order)
        val now = entries.getOrNull(index)
        val moved = now !== b.entry || again
        val flags = HashSet<Int>()
        val calls = ArrayList<(Player.Listener) -> Unit>()
        fun add(flag: Int, call: (Player.Listener) -> Unit) { flags += flag; calls += call }
        if (timeline) add(Player.EVENT_TIMELINE_CHANGED) { it.onTimelineChanged(queue, 0) }
        if (moved || jump) {
            val old = Player.PositionInfo(b.index, b.entry?.item, b.at)
            val new = Player.PositionInfo(index, now?.item, startMs)
            add(Player.EVENT_POSITION_DISCONTINUITY) { it.onPositionDiscontinuity(old, new, if (jump) 1 else 0) }
        }
        if (moved) add(Player.EVENT_MEDIA_ITEM_TRANSITION) { it.onMediaItemTransition(now?.item, reason) }
        if (state != b.state) add(Player.EVENT_PLAYBACK_STATE_CHANGED) { it.onPlaybackStateChanged(state) }
        if (playWhenReady != b.ready) add(Player.EVENT_PLAY_WHEN_READY_CHANGED) { it.onPlayWhenReadyChanged(playWhenReady, pauseReason) }
        if (isPlaying != b.playing) add(Player.EVENT_IS_PLAYING_CHANGED) { it.onIsPlayingChanged(isPlaying) }
        when (extra) {
            Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED -> add(extra) { it.onShuffleModeEnabledChanged(shuffleModeEnabled) }
            Player.EVENT_REPEAT_MODE_CHANGED -> add(extra) { it.onRepeatModeChanged(repeatMode) }
            null -> Unit
            else -> flags += extra
        }
        if (flags.isEmpty()) return
        for (call in calls) listeners.toList().forEach(call)
        listeners.toList().forEach { it.onEvents(this, Player.Events(flags)) }
    }

    override fun addListener(listener: Player.Listener) { listeners += listener }
    override fun removeListener(listener: Player.Listener) { listeners -= listener }

    // ---- Doing things ----

    /** Puts song [at] on from [ms]. */
    private fun load(at: Int, ms: Long) {
        index = at
        startMs = ms.coerceAtLeast(0)
        knownDuration = null
        nextEntry = null
        val e = entries.getOrNull(at)
        if (e == null || state == Player.STATE_IDLE) {
            ticket = -1
            sound.silence()
            return
        }
        state = Player.STATE_READY
        ticket = ++tickets
        sound.play(playWhenReady)
        sound.put(PcSound.Song(ticket, fileOf(e.item), startMs))
        follow()
    }

    /** Lines up what comes after the song that's on. */
    private fun follow() {
        if (state != Player.STATE_READY) return
        val to = if (pauseAtEndOfMediaItems) C.INDEX_UNSET else queue.getNextWindowIndex(index, repeatMode, shuffleModeEnabled)
        val e = entries.getOrNull(to)
        if (e === nextEntry && e != null) return
        nextEntry = e
        nextTicket = if (e != null) ++tickets else -1
        val inTime = sound.next(e?.let { PcSound.Song(nextTicket, fileOf(it.item)) })
        // The one it was going to be can nearly be heard: go back a hair and let it end again.
        if (!inTime) load(index, currentPosition)
    }

    override fun setMediaItems(items: List<MediaItem>, startIndex: Int, startMs: Long) =
        change(Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED, timeline = true) {
            entries = items.map(::Entry)
            order = order.cloneAndClear().cloneAndSet(items.size, startIndex)
            queue = Queue(entries.size, order)
            failures = 0
            load(startIndex.coerceIn(0, maxOf(0, items.lastIndex)), startMs)
        }

    override fun addMediaItem(index: Int, item: MediaItem) = change(Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED, timeline = true) {
        val at = index.coerceIn(0, entries.size)
        val first = entries.isEmpty()
        entries = entries.toMutableList().apply { add(at, Entry(item)) }
        order = order.cloneAndInsert(at, 1)
        queue = Queue(entries.size, order)
        if (first) load(0, 0L) else {
            if (at <= this.index) this.index++
            follow()
        }
    }

    override fun removeMediaItem(index: Int) {
        if (index !in entries.indices) return
        change(Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED, timeline = true) {
            val here = index == this.index
            val then = queue.getNextWindowIndex(index, stepping, shuffleModeEnabled).takeIf { it != index } ?: C.INDEX_UNSET
            entries = entries.toMutableList().apply { removeAt(index) }
            order = order.cloneAndRemove(index, index + 1)
            queue = Queue(entries.size, order)
            if (!here) {
                if (index < this.index) this.index--
                follow()
            } else if (then != C.INDEX_UNSET) {
                load(if (then > index) then - 1 else then, 0L)
            } else {
                load(maxOf(0, entries.lastIndex), 0L)
                if (state != Player.STATE_IDLE) end()
            }
        }
    }

    override fun prepare() {
        if (state != Player.STATE_IDLE) return
        change(0) {
            state = if (entries.isEmpty()) Player.STATE_ENDED else Player.STATE_READY
            if (entries.isNotEmpty()) load(index, startMs)
        }
    }

    override var playWhenReady = false
        set(value) {
            if (field == value) return
            change(0) {
                field = value
                sound.play(value)
            }
        }

    override fun seekTo(index: Int, ms: Long) {
        if (index !in entries.indices) return
        change(Player.MEDIA_ITEM_TRANSITION_REASON_SEEK, jump = true) { load(index, ms) }
    }

    override fun seekToNext() {
        val to = nextMediaItemIndex
        if (to != C.INDEX_UNSET) seekTo(to, 0L)
    }

    override fun seekToPrevious() {
        val to = queue.getPreviousWindowIndex(index, stepping, shuffleModeEnabled)
        if (to != C.INDEX_UNSET && currentPosition <= 3_000) seekTo(to, 0L) else seekTo(index, 0L)
    }

    override var shuffleModeEnabled = false
        set(value) {
            if (field == value) return
            change(0, extra = Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED) { field = value }
            follow()
        }

    override var repeatMode = Player.REPEAT_MODE_OFF
        set(value) {
            if (field == value) return
            change(0, extra = Player.EVENT_REPEAT_MODE_CHANGED) { field = value }
            follow()
        }

    override var pauseAtEndOfMediaItems = false
        set(value) {
            if (field == value) return
            field = value
            nextEntry = null
            follow()
        }

    /** What the sleep timer turns down as it runs out. The user's own volume is [loudness]. */
    override var volume = 1f
        set(value) { field = value; sound.volume = value * loudness * loudness }

    var loudness = 1f
        set(value) { field = value.coerceIn(0f, 1f); volume = volume }

    override fun setShuffleOrder(order: ShuffleOrder) {
        if (order.getLength() != entries.size) return
        change(0, timeline = true) { this.order = order; queue = Queue(entries.size, order) }
        follow()
    }

    private fun end() {
        ticket = -1
        nextEntry = null
        state = Player.STATE_ENDED
        sound.silence()
    }

    // ---- What the sound says ----

    override fun onOpened(ticket: Int, durationMs: Long, tags: Map<String, String>) {
        if (ticket == nextTicket) early = Triple(ticket, durationMs, tags)
        if (ticket != this.ticket) return
        failures = 0
        opened(durationMs, tags)
    }

    /** Lengths and tags of a song that's lined up arrive before it's on. */
    private var early: Triple<Int, Long, Map<String, String>>? = null

    private fun opened(durationMs: Long, tags: Map<String, String>) {
        change(0, extra = Player.EVENT_PLAYBACK_STATE_CHANGED) { if (durationMs > 0) knownDuration = durationMs }
        val frames = tags.map { (k, v) -> if (k.length == 4 && k.startsWith("t")) TextInformationFrame(k.uppercase(), null, listOf(v)) else VorbisComment(k.uppercase(), v) }
        val tracks = Tracks(listOf(Tracks.Group(Format(Metadata(frames)))))
        listeners.toList().forEach { it.onTracksChanged(tracks) }
    }

    override fun onMovedOn(ticket: Int) {
        val e = nextEntry
        if (ticket != nextTicket || e == null) return
        val at = entries.indexOfFirst { it === e }
        if (at < 0) return
        val same = at == index
        change(if (same) Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT else Player.MEDIA_ITEM_TRANSITION_REASON_AUTO, again = same) {
            index = at
            startMs = 0L
            knownDuration = null
            this.ticket = ticket
            nextEntry = null
        }
        early?.takeIf { it.first == ticket }?.let { opened(it.second, it.third) }
        early = null
        failures = 0
        follow()
    }

    override fun onEnded(ticket: Int) {
        if (ticket != this.ticket) return
        if (pauseAtEndOfMediaItems) {
            // As asked: stop here, with the song after ready to go.
            val to = nextMediaItemIndex
            change(Player.MEDIA_ITEM_TRANSITION_REASON_AUTO, pauseReason = Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                stopPlaying()
                if (to != C.INDEX_UNSET) load(to, 0L) else end()
            }
        } else change(0) { end() }
    }

    /** Sets [playWhenReady] from inside a change. */
    private fun stopPlaying() {
        val all = listeners.toList()
        listeners.clear()
        playWhenReady = false
        listeners += all
    }

    override fun onFailed(ticket: Int) {
        val e = if (ticket == nextTicket) nextEntry else if (ticket == this.ticket) entries.getOrNull(index) else null
        e ?: return
        Toast.makeText(Context.app, "Couldn't play ${e.item.mediaMetadata.title}", Toast.LENGTH_SHORT).show()
        if (ticket == nextTicket) onMovedOn(ticket)
        // On to one that works, unless none of them do.
        val to = queue.getNextWindowIndex(index, stepping, shuffleModeEnabled)
        if (++failures < entries.size && to != C.INDEX_UNSET) change(Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) { load(to, 0L) }
        else change(0) { end() }
    }
}
