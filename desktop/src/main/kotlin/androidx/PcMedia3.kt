// The parts of Media3's player the shared code uses. PcPlayer is the player behind them.
@file:Suppress("unused")

package androidx.media3.common

import android.net.Uri
import android.os.Bundle

object C {
    const val INDEX_UNSET = -1
    const val TIME_UNSET = Long.MIN_VALUE + 1
}

class MediaMetadata private constructor(b: Builder) {
    val title: CharSequence? = b.title
    val artist: CharSequence? = b.artist
    val albumTitle: CharSequence? = b.albumTitle
    val albumArtist: CharSequence? = b.albumArtist
    val artworkUri: Uri? = b.artworkUri
    val durationMs: Long? = b.durationMs
    val trackNumber: Int? = b.trackNumber
    val releaseYear: Int? = b.releaseYear
    val extras: Bundle? = b.extras

    class Builder {
        internal var title: CharSequence? = null
        internal var artist: CharSequence? = null
        internal var albumTitle: CharSequence? = null
        internal var albumArtist: CharSequence? = null
        internal var artworkUri: Uri? = null
        internal var durationMs: Long? = null
        internal var trackNumber: Int? = null
        internal var releaseYear: Int? = null
        internal var extras: Bundle? = null

        fun setTitle(v: CharSequence?) = apply { title = v }
        fun setArtist(v: CharSequence?) = apply { artist = v }
        fun setAlbumTitle(v: CharSequence?) = apply { albumTitle = v }
        fun setAlbumArtist(v: CharSequence?) = apply { albumArtist = v }
        fun setArtworkUri(v: Uri?) = apply { artworkUri = v }
        fun setDurationMs(v: Long?) = apply { durationMs = v }
        fun setTrackNumber(v: Int?) = apply { trackNumber = v }
        fun setReleaseYear(v: Int?) = apply { releaseYear = v }
        fun setMediaType(@Suppress("UNUSED_PARAMETER") v: Int?) = this
        fun setIsPlayable(@Suppress("UNUSED_PARAMETER") v: Boolean?) = this
        fun setIsBrowsable(@Suppress("UNUSED_PARAMETER") v: Boolean?) = this
        fun setExtras(v: Bundle?) = apply { extras = v }
        fun build() = MediaMetadata(this)
    }

    companion object {
        const val MEDIA_TYPE_MUSIC = 1
        val EMPTY = Builder().build()
    }
}

class MediaItem private constructor(val mediaId: String, val uri: Uri?, val requestMetadata: RequestMetadata, val mediaMetadata: MediaMetadata) {
    class RequestMetadata private constructor(val mediaUri: Uri?) {
        class Builder {
            private var uri: Uri? = null
            fun setMediaUri(v: Uri?) = apply { uri = v }
            fun build() = RequestMetadata(uri)
        }
    }

    class Builder {
        private var id = ""
        private var uri: Uri? = null
        private var request = RequestMetadata.Builder().build()
        private var metadata = MediaMetadata.EMPTY
        fun setMediaId(v: String) = apply { id = v }
        fun setUri(v: Uri?) = apply { uri = v }
        fun setRequestMetadata(v: RequestMetadata) = apply { request = v }
        fun setMediaMetadata(v: MediaMetadata) = apply { metadata = v }
        fun build() = MediaItem(id, uri, request, metadata)
    }
}

/** What's in a song's file: here only its tags. */
class Tracks(val groups: List<Group>) {
    class Group(private val format: Format) {
        val length = 1
        fun getTrackFormat(@Suppress("UNUSED_PARAMETER") i: Int) = format
    }
}

class Format(val metadata: Metadata?)

class Metadata(private val entries: List<Any>) {
    fun length() = entries.size
    fun get(i: Int): Any = entries[i]
}

/** The queue, and the order it plays in. */
interface Timeline {
    val windowCount: Int
    val isEmpty: Boolean get() = windowCount == 0
    fun getFirstWindowIndex(shuffled: Boolean): Int
    fun getNextWindowIndex(index: Int, repeatMode: Int, shuffled: Boolean): Int
    fun getPreviousWindowIndex(index: Int, repeatMode: Int, shuffled: Boolean): Int
}

interface Player {
    val currentMediaItem: MediaItem?
    val currentMediaItemIndex: Int
    val nextMediaItemIndex: Int
    val mediaItemCount: Int
    val currentTimeline: Timeline
    val currentPosition: Long
    val duration: Long
    val isPlaying: Boolean
    val playbackState: Int
    var playWhenReady: Boolean
    var shuffleModeEnabled: Boolean
    var repeatMode: Int
    var volume: Float

    /** The PC's sound plays at one speed: a sync group lines it up by seeking. */
    fun setPlaybackSpeed(speed: Float) = Unit

    fun getMediaItemAt(index: Int): MediaItem
    fun setMediaItem(item: MediaItem) = setMediaItems(listOf(item), 0, 0L)
    fun setMediaItems(items: List<MediaItem>, startIndex: Int, startMs: Long)
    fun addMediaItem(item: MediaItem) = addMediaItem(mediaItemCount, item)
    fun addMediaItem(index: Int, item: MediaItem)
    fun removeMediaItem(index: Int)
    fun prepare()
    fun play() { playWhenReady = true }
    fun pause() { playWhenReady = false }
    fun seekTo(ms: Long) = seekTo(currentMediaItemIndex, ms)
    fun seekTo(index: Int, ms: Long)
    fun seekToDefaultPosition() = seekTo(currentMediaItemIndex, 0L)
    fun seekToDefaultPosition(index: Int) = seekTo(index, 0L)
    fun seekToNext()
    fun seekToPrevious()
    fun addListener(listener: Listener)
    fun removeListener(listener: Listener)

    /** What changed, all at once. */
    class Events(private val flags: Set<Int>) {
        fun contains(event: Int) = event in flags
        fun containsAny(vararg events: Int) = events.any { it in flags }
    }

    class PositionInfo(val mediaItemIndex: Int, val mediaItem: MediaItem?, val positionMs: Long)

    interface Listener {
        fun onEvents(player: Player, events: Events) = Unit
        fun onTimelineChanged(timeline: Timeline, reason: Int) = Unit
        fun onPositionDiscontinuity(oldPosition: PositionInfo, newPosition: PositionInfo, reason: Int) = Unit
        fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = Unit
        fun onTracksChanged(tracks: Tracks) = Unit
        fun onPlaybackStateChanged(playbackState: Int) = Unit
        fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = Unit
        fun onIsPlayingChanged(isPlaying: Boolean) = Unit
        fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = Unit
        fun onRepeatModeChanged(repeatMode: Int) = Unit
    }

    companion object {
        const val STATE_IDLE = 1
        const val STATE_BUFFERING = 2
        const val STATE_READY = 3
        const val STATE_ENDED = 4

        const val REPEAT_MODE_OFF = 0
        const val REPEAT_MODE_ONE = 1
        const val REPEAT_MODE_ALL = 2

        const val EVENT_TIMELINE_CHANGED = 0
        const val EVENT_MEDIA_ITEM_TRANSITION = 1
        const val EVENT_TRACKS_CHANGED = 2
        const val EVENT_PLAYBACK_STATE_CHANGED = 4
        const val EVENT_PLAY_WHEN_READY_CHANGED = 5
        const val EVENT_IS_PLAYING_CHANGED = 7
        const val EVENT_REPEAT_MODE_CHANGED = 8
        const val EVENT_SHUFFLE_MODE_ENABLED_CHANGED = 9
        const val EVENT_POSITION_DISCONTINUITY = 11

        const val MEDIA_ITEM_TRANSITION_REASON_REPEAT = 0
        const val MEDIA_ITEM_TRANSITION_REASON_AUTO = 1
        const val MEDIA_ITEM_TRANSITION_REASON_SEEK = 2
        const val MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED = 3

        const val PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST = 1
        const val PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM = 5
    }
}
