package com.rigatoni534.pastaplayer.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.rigatoni534.pastaplayer.ui.keepMoving
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.music.Song
import kotlinx.coroutines.delay

/** One entry in the play queue: where it sits in the player's list, and what it is. */
data class QueueEntry(val index: Int, val item: MediaItem)

/**
 * The app's side of playback. Talks to [PlaybackService] through a Media3 controller and
 * mirrors what's playing as Compose state, so any screen can show it or change it.
 */
object PlayerController {
    private var controller: MediaController? = null
    private var pending: ListenableFuture<MediaController>? = null
    /** Things asked for before the connection was ready. */
    private val waiting = ArrayList<(MediaController) -> Unit>()

    var current by mutableStateOf<MediaItem?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var duration by mutableLongStateOf(0L)
        private set
    var shuffle by mutableStateOf(false)
        private set
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF)
        private set
    /** The whole queue, in the order it will play (shuffle order when shuffle is on). */
    var queue by mutableStateOf<List<QueueEntry>>(emptyList())
        private set
    var currentIndex by mutableIntStateOf(C.INDEX_UNSET)
        private set
    /** Which way the last song change went: 1 on to a later song, -1 back to an earlier one. */
    var direction by mutableIntStateOf(1)
        private set

    /** The library id of the song that's on, if any. */
    val currentSongId: Long? get() = current?.mediaId?.toLongOrNull()

    /** What's on in this device's own player, whatever is being shown. */
    var own by mutableStateOf<MediaItem?>(null)
        private set
    var ownPlaying by mutableStateOf(false)
        private set

    /** Something playing on another device, shown and controlled as if it were here (the TV does that). */
    interface Elsewhere {
        val item: MediaItem
        val playing: Boolean
        val durationMs: Long
        fun positionMs(): Long
        fun toggle()
        fun next()
        fun previous()
        fun seekTo(ms: Long)
    }

    var elsewhere by mutableStateOf<Elsewhere?>(null)
        private set

    /** Shows [e] instead of this device's own player; null goes back to that. */
    fun show(e: Elsewhere?) {
        if (e == null && elsewhere == null) return
        elsewhere = e
        if (e != null) {
            direction = 1
            current = e.item
            isPlaying = e.playing
            duration = e.durationMs
            currentIndex = C.INDEX_UNSET
            queue = emptyList()
        } else {
            current = null
            isPlaying = false
            controller?.let(::sync)
        }
    }

    private fun positionNow(): Long? = elsewhere?.positionMs() ?: controller?.currentPosition

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) =
            // Going through the whole queue is a lot of work for a long one: only when it's changed.
            sync(player, events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED))
    }

    /** Connects to the playback service (call when the app comes to the front). */
    fun connect(context: Context) {
        if (controller != null || pending != null) return
        val app = context.applicationContext
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        pending = future
        future.addListener({
            if (pending !== future) return@addListener
            pending = null
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(listener)
            sync(c)
            waiting.forEach { it(c) }
            waiting.clear()
        }, ContextCompat.getMainExecutor(app))
    }

    /** Lets go of the service (call when the app leaves the front); music keeps playing. */
    fun disconnect() {
        pending?.let { MediaController.releaseFuture(it) }
        pending = null
        controller?.run {
            removeListener(listener)
            release()
        }
        controller = null
        waiting.clear()
    }

    private fun withPlayer(action: (MediaController) -> Unit) {
        controller?.let(action) ?: waiting.add(action)
    }

    private fun sync(p: Player, queueToo: Boolean = true) {
        // The session is showing a home screen another device's song (the TV): that isn't on here. See [show].
        if (p.currentMediaItem?.mediaMetadata?.extras?.getString(MirrorKey) != null) {
            own = null
            ownPlaying = false
            return
        }
        own = p.currentMediaItem
        ownPlaying = p.isPlaying
        if (elsewhere != null) return
        val next = p.currentMediaItem
        if (next?.mediaId != current?.mediaId) {
            // Where the new song sits in the old queue's play order says which way this went.
            val at = queue.indexOfFirst { it.index == currentIndex }
            val to = queue.indexOfFirst { it.item.mediaId == next?.mediaId }
            val wrapped = at == queue.lastIndex && to == 0
            direction = if (at >= 0 && to in 0 until at && !wrapped) -1 else 1
        }
        current = next
        isPlaying = p.isPlaying
        duration = p.duration.takeIf { it != C.TIME_UNSET } ?: (current?.mediaMetadata?.durationMs ?: 0L)
        shuffle = p.shuffleModeEnabled
        repeat = p.repeatMode
        currentIndex = p.currentMediaItemIndex
        if (queueToo) queue = orderedQueue(p)
    }

    private fun orderedQueue(p: Player): List<QueueEntry> {
        val timeline = p.currentTimeline
        if (timeline.isEmpty) return emptyList()
        val out = ArrayList<QueueEntry>(timeline.windowCount)
        var i = timeline.getFirstWindowIndex(p.shuffleModeEnabled)
        while (i != C.INDEX_UNSET && out.size < timeline.windowCount) {
            out += QueueEntry(i, p.getMediaItemAt(i))
            i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, p.shuffleModeEnabled)
        }
        return out
    }

    /** Plays [songs] from [startIndex] (or in a random order, starting anywhere, when [shuffled]). */
    fun play(songs: List<Song>, startIndex: Int = 0, shuffled: Boolean = false) {
        if (songs.isEmpty()) return
        val items = songs.map { it.toMediaItem() }
        val start = if (shuffled) ShuffleTaste.start(songs) else startIndex.coerceIn(songs.indices)
        if (!shuffled) Picked.note(songs[start].id.toString())
        withPlayer {
            it.shuffleModeEnabled = shuffled
            it.setMediaItems(items, start, 0L)
            it.prepare()
            it.play()
        }
    }

    /** Puts on [items] from [index], [ms] into it: what another device was playing. Works with the app's screens closed too. */
    fun playItems(items: List<MediaItem>, index: Int, ms: Long, repeatMode: Int, play: Boolean) {
        fun put(p: Player) {
            p.shuffleModeEnabled = false
            p.repeatMode = repeatMode
            p.setMediaItems(items, index, ms)
            p.prepare()
            if (play) p.play() else p.pause()
        }
        LivePlayer.now?.let(::put) ?: withPlayer(::put)
    }

    /** [song] as the player takes it. */
    fun itemOf(song: Song): MediaItem = song.toMediaItem()

    /** Puts [song] right after the one that's on. */
    fun playNext(song: Song) = withPlayer {
        Picked.note(song.id.toString())
        if (it.mediaItemCount == 0) {
            it.setMediaItem(song.toMediaItem())
            it.prepare()
        } else {
            it.addMediaItem(it.nextMediaItemIndex.takeIf { n -> n != C.INDEX_UNSET } ?: it.mediaItemCount, song.toMediaItem())
        }
    }

    fun addToQueue(song: Song) = withPlayer {
        Picked.note(song.id.toString())
        it.addMediaItem(song.toMediaItem())
        if (it.mediaItemCount == 1) it.prepare()
    }

    fun toggle() = elsewhere?.toggle() ?: withPlayer {
        if (it.isPlaying) it.pause()
        else {
            if (it.playbackState == Player.STATE_IDLE) it.prepare()
            if (it.playbackState == Player.STATE_ENDED) it.seekToDefaultPosition()
            it.play()
        }
    }

    fun pause() = withPlayer { it.pause() }

    fun next() = elsewhere?.next() ?: withPlayer { it.seekToNext() }

    /** Back to the start of the song, or to the one before if it only just began. */
    fun previous() = elsewhere?.previous() ?: withPlayer { it.seekToPrevious() }

    fun seekTo(ms: Long) = elsewhere?.seekTo(ms) ?: withPlayer { it.seekTo(ms) }

    fun skipTo(index: Int) = withPlayer {
        if (index in 0 until it.mediaItemCount) Picked.note(it.getMediaItemAt(index).mediaId)
        it.seekToDefaultPosition(index)
        it.play()
    }

    fun remove(index: Int) = withPlayer { it.removeMediaItem(index) }

    /**
     * Has the song at [index] play just before the one at [before]. It's taken out and put back in,
     * which moves it in the order it plays in whether or not that's shuffled.
     */
    fun playBefore(index: Int, before: Int) {
        fun move(p: Player) {
            val all = 0 until p.mediaItemCount
            if (index == before || index == p.currentMediaItemIndex || index !in all || before !in all) return
            val item = p.getMediaItemAt(index)
            p.removeMediaItem(index)
            p.addMediaItem(if (before > index) before - 1 else before, item)
        }
        LivePlayer.now?.let(::move) ?: withPlayer(::move)
    }

    fun toggleShuffle() = withPlayer { it.shuffleModeEnabled = !it.shuffleModeEnabled }

    /** Off → all → one → off. */
    fun cycleRepeat() = withPlayer {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    /** Where playback is, kept fresh a few times a second while music plays. */
    @Composable
    fun rememberPosition(): State<Long> = produceState(positionNow() ?: 0L, isPlaying, current) {
        while (true) {
            value = positionNow() ?: 0L
            delay(250)
        }
    }

    /**
     * Where playback is, fresh every frame while music plays: for lyrics that follow along word by
     * word. Read it only while drawing (or through derivedStateOf) so it doesn't recompose much.
     */
    @Composable
    fun rememberFramePosition(): State<Long> = produceState(positionNow() ?: 0L, isPlaying, current) {
        value = positionNow() ?: 0L
        // The controller works out the position between updates from the service by itself.
        if (isPlaying) keepMoving(smooth = true) { value = positionNow() ?: value }
        // Paused, it only moves if someone looks for a place in the song.
        while (true) {
            delay(120)
            value = positionNow() ?: value
        }
    }

    private fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        // The URI travels to the service in the request metadata (see PlaybackService).
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                // Written out for people ("A and B"), here and in the notification; the tag itself goes along too.
                .setArtist(ArtistNames.display(artist))
                .setAlbumTitle(album)
                .setAlbumArtist(albumArtist)
                .setArtworkUri(artUri)
                .setDurationMs(durationMs)
                .setTrackNumber(track.takeIf { it > 0 })
                .setReleaseYear(year.takeIf { it > 0 })
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setExtras(Bundle().apply { putLong(AlbumIdKey, albumId); putString(ArtistTagKey, artist) })
                .build(),
        )
        .build()

    const val AlbumIdKey = "pastaplayer.albumId"
    /** On a song that's another device's, shown through the session (see MirrorPlayer). */
    const val MirrorKey = "pastaplayer.elsewhere"
    internal const val ArtistTagKey = "pastaplayer.artistTag"

    /** A queue item's artist exactly as its file says, before it's written out for people. */
    fun artistTag(item: MediaItem): String =
        item.mediaMetadata.extras?.getString(ArtistTagKey) ?: item.mediaMetadata.artist?.toString().orEmpty()
}
