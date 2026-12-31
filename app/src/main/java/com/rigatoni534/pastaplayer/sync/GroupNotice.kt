package com.rigatoni534.pastaplayer.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper
import com.google.common.util.concurrent.ListenableFuture
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.MainActivity
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.playback.MirrorPlayer
import com.rigatoni534.pastaplayer.playback.PlayerController
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The phone's media notification (and with it the lock screen and Now Bar) for a sync group's song
 * while it plays on other devices only. What plays on this phone has PlaybackService's.
 */
object GroupNotice {
    /**
     * Runs while sync does, and starts [GroupService] when there's something for it to show. Android
     * 12 and later only allow that with the app on screen, just left, or with another of its services
     * in the foreground (music that was playing here, lending); refused, it's tried again later.
     */
    internal suspend fun watch(context: Context) {
        if (Device.isTv) return
        var triedAt = 0L
        while (true) {
            delay(1_000)
            val now = SystemClock.elapsedRealtime()
            val playing = elsewhere()?.second?.playing?.playing
            // Swiped away: not back until the music has stopped and started again.
            if (playing != true) GroupService.dismissed = false
            if (playing != true || GroupService.running || GroupService.dismissed || now - triedAt < 5_000) continue
            triedAt = now
            runCatching { ContextCompat.startForegroundService(context, Intent(context, GroupService::class.java)) }
                .onFailure { Log.i("GroupNotice", "Not allowed to start from here: ${it.message}") }
        }
    }

    /** The holder of the group this phone follows without sounding, with what was last heard of it. */
    internal fun elsewhere(): Pair<Peer, Around>? {
        if (!Sync.running || !Group.on || Group.holding || Group.sounds) return null
        val peer = Group.host?.let { Sync.node.peer(it) } ?: return null
        return Sync.around[peer.id]?.takeIf { it.here && it.playing != null }?.let { peer to it }
    }
}

/**
 * The group's song as a media session of its own, apart from the player's: nothing sounds here and
 * it never asks for audio focus. It keeps sync running (and so the network) while it's up, and goes
 * when the group ends, has been paused for a while or can't be reached (see [NoticeClock]).
 */
@OptIn(UnstableApi::class)
class GroupService : Service() {
    private val scope = MainScope()
    private var watching: Job? = null
    private var mirror: MirrorPlayer? = null
    private var session: MediaSession? = null
    private var art: Pair<String, Bitmap>? = null
    private var loading: Pair<String, ListenableFuture<Bitmap>>? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            Toggle -> mirror?.let { if (it.playWhenReady) it.pause() else it.play() }
            Next -> mirror?.seekToNext()
            Previous -> mirror?.seekToPrevious()
            Dismiss -> {
                dismissed = true
                stopSelf()
                return START_NOT_STICKY
            }
        }
        if (intent?.action != null && watching != null) return START_NOT_STICKY
        // Right away: Android gives a service a few seconds to show something, or takes the app down.
        makeSession()
        show()
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        if (runCatching { ServiceCompat.startForeground(this, Id, notification(), type) }.isFailure) {
            stopSelf()
            return START_NOT_STICKY
        }
        running = true
        if (watching == null) {
            Sync.hold(this, Holder)
            watching = scope.launch { keepUp() }
        }
        return START_NOT_STICKY
    }

    private suspend fun keepUp() {
        val clock = NoticeClock()
        var played = true
        while (true) {
            val there = GroupNotice.elsewhere()
            val playing = there?.second?.playing?.playing
            val here = Group.holding || Group.host != null && Group.sounds
            when (clock.look(SystemClock.elapsedRealtime(), Sync.running && Group.on, here, playing)) {
                NoticeClock.Say.Gone -> break
                NoticeClock.Say.Wait -> mirror?.stall()
                NoticeClock.Say.Show -> show()
            }
            if (playing == true && !played) dismissed = false
            played = playing ?: played
            delay(500)
        }
        stopSelf()
    }

    private fun show() {
        val (peer, around) = GroupNotice.elsewhere() ?: return
        mirror?.show(peer, around)
    }

    private fun makeSession() {
        if (session != null) return
        // This phone's own copy of the song if it has it, else the holder's, cover and all.
        val player = MirrorPlayer(scope) { peer, song ->
            (MusicLibrary.state.value as? LibraryState.Ready)?.song(song.key)?.let(PlayerController::itemOf) ?: RemoteSongs.item(peer, song, stream = true)
        }
        mirror = player
        session = MediaSession.Builder(this, player)
            .setId("group")
            .setSessionActivity(open())
            .setBitmapLoader(CacheBitmapLoader(DataSourceBitmapLoader.Builder(this).setDataSourceFactory(RemoteSongs.sources(this)).build()))
            .build()
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = update()
        })
    }

    /** The notification again, with what's on now. */
    private fun update() {
        if (running && watching?.isActive == true) runCatching { getSystemService(NotificationManager::class.java).notify(Id, notification()) }
    }

    private fun open() = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).setAction(MainActivity.ActionOpenPlayer).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(name: String) = PendingIntent.getService(this, 0, Intent(this, GroupService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE)

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(Channel, "Sync group", NotificationManager.IMPORTANCE_LOW))
        val player = mirror
        val item = player?.currentMediaItem
        val playing = player?.playWhenReady == true
        val host = Group.host?.let { Sync.node.peer(it) }?.name
        item?.let(::cover)
        return NotificationCompat.Builder(this, Channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(item?.mediaMetadata?.title ?: "Sync group")
            .setContentText(item?.mediaMetadata?.artist)
            .setSubText(host?.let { "On $it" })
            .setLargeIcon(art?.takeIf { it.first == item?.mediaId }?.second)
            .setContentIntent(open())
            .setDeleteIntent(action(Dismiss))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(playing)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            // Android 13 and later take the buttons and progress from the session; these are for older ones.
            .addAction(R.drawable.ms_skip_previous_fill, "Previous", action(Previous))
            .addAction(if (playing) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill, if (playing) "Pause" else "Play", action(Toggle))
            .addAction(R.drawable.ms_skip_next_fill, "Next", action(Next))
            .apply { session?.let { setStyle(MediaStyleNotificationHelper.MediaStyle(it).setShowActionsInCompactView(0, 1, 2)) } }
            .build()
    }

    private fun cover(item: MediaItem) {
        val id = item.mediaId
        if (art?.first == id || loading?.first == id) return
        val coming = session?.bitmapLoader?.loadBitmapFromMetadata(item.mediaMetadata) ?: return
        loading = id to coming
        coming.addListener({
            runCatching { coming.get() }.getOrNull()?.let {
                art = id to it
                update()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onDestroy() {
        running = false
        scope.cancel()
        session?.release()
        mirror?.release()
        session = null
        mirror = null
        Sync.release(Holder)
        super.onDestroy()
    }

    internal companion object {
        private const val Channel = "group"
        private const val Id = 7302
        private const val Holder = "group"
        private const val Toggle = "pastaplayer.group.toggle"
        private const val Next = "pastaplayer.group.next"
        private const val Previous = "pastaplayer.group.previous"
        private const val Dismiss = "pastaplayer.group.dismiss"

        var running = false
        var dismissed = false
    }
}
