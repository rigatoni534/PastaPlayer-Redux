package com.rigatoni534.pastaplayer.widgets

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.rigatoni534.pastaplayer.music.MusicSource
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.SongFinder
import com.rigatoni534.pastaplayer.music.key
import com.rigatoni534.pastaplayer.playback.PlaybackService
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.playlists.Playlists
import com.rigatoni534.pastaplayer.sync.Sync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume as resumeWith

/**
 * What the widgets' buttons do, with the app running or not: through a controller on
 * [PlaybackService], like the app's own screens. A press on a widget is one of the things Android
 * lets an app start its music from the background for.
 */
internal object WidgetPlayback {
    private suspend fun <T> connected(context: Context, block: suspend (MediaController) -> T): T? = withContext(Dispatchers.Main) {
        val app = context.applicationContext
        val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
        try {
            val controller = withTimeoutOrNull(5_000) {
                suspendCancellableCoroutine<MediaController?> { wait ->
                    future.addListener({ wait.resumeWith(runCatching { future.get() }.getOrNull()) }, ContextCompat.getMainExecutor(app))
                }
            } ?: return@withContext null
            block(controller)
        } catch (e: RuntimeException) {
            Log.w("Widgets", "Couldn't control the player", e)
            null
        } finally {
            MediaController.releaseFuture(future)
        }
    }

    /** Starts [c] and holds on until the music's going, so the service is in the foreground before it's let go. */
    private suspend fun start(c: MediaController) {
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
        c.play()
        withTimeoutOrNull(4_000) { while (!c.isPlaying) delay(100) }
        delay(1_000)
    }

    private suspend fun songs(context: Context): List<Song> =
        if (!MusicSource.allowed(context)) emptyList()
        else withContext(Dispatchers.IO) { runCatching { MusicSource.songs(context) }.getOrDefault(emptyList()) }

    private fun put(c: MediaController, songs: List<Song>, at: Int, ms: Long, shuffle: Boolean) {
        c.shuffleModeEnabled = shuffle
        c.setMediaItems(songs.map(PlayerController::itemOf), at, ms)
        c.prepare()
    }

    /**
     * With nothing in the player (the app's been closed), puts the remembered queue back, at the
     * remembered song or the one asked for ([from]). False if there's nothing to put back.
     */
    private suspend fun restore(context: Context, c: MediaController, from: String? = null): Boolean {
        val saved = WidgetStore.load(context) ?: return false
        val there = songs(context).associateBy { it.id }
        val wanted = (from ?: saved.track.id).toLongOrNull()
        val (ids, at) = resume(saved.queue, wanted, there.keys) ?: return false
        c.repeatMode = saved.repeat
        // In the order it was going to play; shuffle goes back on after, or it would mix it all again.
        put(c, ids.map { there.getValue(it) }, at, if (ids[at].toString() == saved.track.id) saved.positionMs else 0L, shuffle = false)
        if (saved.shuffle) c.shuffleModeEnabled = true
        return true
    }

    /** Puts [list] on and plays it, from a random one when shuffled. */
    private suspend fun play(c: MediaController, list: List<Song>, shuffled: Boolean) {
        if (list.isEmpty()) return
        put(c, list, if (shuffled) list.indices.random() else 0, 0, shuffled)
        start(c)
    }

    /** Something to act on: what's there, the remembered queue, or everything shuffled. */
    private suspend fun ready(context: Context, c: MediaController): Boolean {
        if (c.mediaItemCount > 0 || restore(context, c)) return true
        val all = songs(context)
        if (all.isEmpty()) return false
        put(c, all, all.indices.random(), 0, shuffle = true)
        return true
    }

    suspend fun toggle(context: Context) = act(context) { c ->
        if (c.playWhenReady && c.playbackState != Player.STATE_ENDED && c.playbackState != Player.STATE_IDLE) {
            c.pause()
            delay(400)
        } else if (ready(context, c)) start(c)
    }

    suspend fun skip(context: Context, forward: Boolean) = act(context) { c ->
        if (!ready(context, c)) return@act
        if (forward) c.seekToNext() else c.seekToPrevious()
        // Skipping while paused stays paused.
        if (c.playWhenReady) start(c) else delay(600)
    }

    /** Jumps to a song from Up next, by its id and how far ahead it was. */
    suspend fun jump(context: Context, id: String, ahead: Int) = act(context) { c ->
        if (c.mediaItemCount == 0) {
            if (!restore(context, c, id)) return@act
        } else {
            val timeline = c.currentTimeline
            var i = c.currentMediaItemIndex
            // Where it was: so the right one of a song that's queued twice is picked.
            val round = if (c.repeatMode == Player.REPEAT_MODE_ALL) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
            var left = ahead + 1
            while (left-- > 0 && i >= 0) i = timeline.getNextWindowIndex(i, round, c.shuffleModeEnabled)
            if (i !in 0 until c.mediaItemCount || c.getMediaItemAt(i).mediaId != id) {
                i = (0 until c.mediaItemCount).firstOrNull { c.getMediaItemAt(it).mediaId == id } ?: return@act
            }
            c.seekToDefaultPosition(i)
        }
        start(c)
    }

    /** Plays a Quick play tile at once. */
    suspend fun tile(context: Context, kind: Tile.Kind, id: String) = act(context) { c ->
        val all = songs(context)
        val list = withContext(Dispatchers.IO) {
            when (kind) {
                Tile.Kind.Shuffle -> all
                Tile.Kind.Favorites -> {
                    val finder = SongFinder(all) { it.key }
                    Favorites.store(context).all().filter { it.on }.sortedByDescending { it.changed }.mapNotNull { finder.find(it.song) }.distinct()
                }
                Tile.Kind.Playlist -> {
                    val finder = SongFinder(all) { it.key }
                    Playlists.store(context).all().firstOrNull { it.id == id && !it.deleted }?.songs?.mapNotNull(finder::find).orEmpty()
                }
                Tile.Kind.Album -> all.filter { it.albumId.toString() == id }.sortedWith(compareBy<Song>({ it.disc }, { it.track }, { it.title.lowercase() }))
            }
        }
        play(c, list, shuffled = kind == Tile.Kind.Shuffle)
    }

    /** Opened from a widget with nothing in the player: the remembered song comes back, paused. */
    suspend fun restorePaused(context: Context) {
        connected(context) { c -> if (c.mediaItemCount == 0 && restore(context, c)) delay(500) }
    }

    suspend fun favorite(context: Context) {
        val saved = withContext(Dispatchers.Main) { com.rigatoni534.pastaplayer.playback.LivePlayer.now?.let(WidgetHub::snapshot) } ?: WidgetStore.load(context) ?: return
        val key = WidgetHub.key(saved.track)
        withContext(Dispatchers.IO) {
            val store = Favorites.store(context)
            store.set(key, store.all().none { it.on && it.song.matches(key) })
        }
        withContext(Dispatchers.Main) {
            // The app's screens, and the other devices.
            Favorites.load(context)
            Sync.nudge()
        }
        WidgetHub.refresh(context)
    }

    private suspend fun act(context: Context, block: suspend (MediaController) -> Unit) {
        connected(context, block)
        WidgetHub.refresh(context)
    }
}

internal val TrackKey = ActionParameters.Key<String>("track")
internal val AheadKey = ActionParameters.Key<Int>("ahead")
internal val TileKindKey = ActionParameters.Key<String>("kind")
internal val TileIdKey = ActionParameters.Key<String>("tile")

class ToggleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlayback.toggle(context)
    }
}

class NextAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlayback.skip(context, forward = true)
    }
}

class PreviousAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlayback.skip(context, forward = false)
    }
}

class FavoriteAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlayback.favorite(context)
    }
}

class JumpAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlayback.jump(context, parameters[TrackKey] ?: return, parameters[AheadKey] ?: 0)
    }
}

class TileAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val kind = Tile.Kind.entries.firstOrNull { it.name == parameters[TileKindKey] } ?: return
        WidgetPlayback.tile(context, kind, parameters[TileIdKey].orEmpty())
    }
}
