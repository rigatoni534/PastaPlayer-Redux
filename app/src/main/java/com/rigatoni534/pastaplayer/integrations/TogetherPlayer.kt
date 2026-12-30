package com.rigatoni534.pastaplayer.integrations

import android.content.Context
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import com.rigatoni534.pastaplayer.lyrics.CarbonaraEar
import com.rigatoni534.pastaplayer.lyrics.CarbonaraLyrics
import com.rigatoni534.pastaplayer.lyrics.LeadMs
import com.rigatoni534.pastaplayer.lyrics.Lyrics
import com.rigatoni534.pastaplayer.lyrics.LyricsRepository
import com.rigatoni534.pastaplayer.lyrics.LyricsState
import com.rigatoni534.pastaplayer.lyrics.NowLine
import com.rigatoni534.pastaplayer.lyrics.Performance
import com.rigatoni534.pastaplayer.lyrics.nowLine
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Better Together's player side: another app (a home screen) connects a media controller to the
 * playback service for the song and the buttons, and asks here for the lyrics, which the session
 * itself has no way to carry. Whoever asks is then told each new line.
 *
 * It's found by [ActionPlayer] on the service. Like the rest of the protocol (see [CoolIntegrations]),
 * the names don't change once an app depends on them. Main thread only.
 */
class TogetherPlayer(
    private val context: Context,
    private val player: Player,
    private val scope: CoroutineScope,
) : Player.Listener {
    /** What a subscriber is told: compared to what they were told last, so only news goes out. */
    private data class Told(val state: String, val mediaId: String? = null, val line: NowLine? = null) {
        fun bundle() = Bundle().also { b ->
            b.putInt(CoolIntegrations.KeyProtocol, 1)
            b.putString(KeyState, state)
            mediaId?.let { b.putString(KeyMediaId, it) }
            line?.let { l ->
                b.putInt(KeyIndex, l.index)
                b.putString(KeyLine, l.line)
                b.putBoolean(KeyBreak, l.isBreak)
                l.startMs?.let { b.putLong(KeyLineStartMs, it) }
                l.endMs?.let { b.putLong(KeyLineEndMs, it) }
                l.next?.let { b.putString(KeyNextLine, it) }
                l.nextStartMs?.let { b.putLong(KeyNextStartMs, it) }
            }
        }
    }

    private var session: MediaSession? = null
    private val subscribers = HashMap<MediaSession.ControllerInfo, Told>()
    private var settings: AppSettings? = null
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var telling: Job? = null

    /** The lyrics of the song that's on, as they were loaded, and as they're shown. */
    private var loadKey: String? = null
    private var loadJob: Job? = null
    private var loading = false
    private var found: Lyrics? = null
    private var heardFor: Lyrics? = null
    private var heard: Performance? = null
    private var shown: CarbonaraLyrics? = null
    private var shownDuration = 0L

    fun start(session: MediaSession) {
        this.session = session
        player.addListener(this)
        scope.launch {
            SettingsRepository.flow(context).collect {
                settings = it
                wake.trySend(Unit)
            }
        }
    }

    fun stop() {
        player.removeListener(this)
        subscribers.clear()
        session = null
        wake.trySend(Unit)
    }

    /** [controller] asked for the lyrics: where they're at now, and from here on each change unless it says not to. */
    fun ask(controller: MediaSession.ControllerInfo, args: Bundle): Bundle {
        val now = current()
        if (args.getBoolean(KeySubscribe, true)) {
            subscribers[controller] = now
            if (telling?.isActive != true) telling = scope.launch { tell() }
        } else {
            subscribers.remove(controller)
        }
        wake.trySend(Unit)
        return now.bundle()
    }

    fun gone(controller: MediaSession.ControllerInfo) {
        if (subscribers.remove(controller) != null) wake.trySend(Unit)
    }

    override fun onEvents(player: Player, events: Player.Events) {
        wake.trySend(Unit)
    }

    private suspend fun tell() {
        while (subscribers.isNotEmpty()) {
            val now = current()
            for ((controller, last) in subscribers.toList()) {
                if (last == now) continue
                subscribers[controller] = now
                session?.sendCustomCommand(controller, LyricsCommand, now.bundle())
            }
            val wait = waitMs(now)
            if (wait == null) wake.receive() else withTimeoutOrNull(wait) { wake.receive() }
        }
    }

    /** How long until there might be news, or null to wait for the player to say so. */
    private fun waitMs(now: Told): Long? = when {
        now.state == StateSynced && player.isPlaying -> {
            val next = shown?.full?.lines?.getOrNull((now.line?.index ?: -1) + 1)?.startMs
            if (next == null) LookAgainMs
            else ((next - player.currentPosition - LeadMs) / player.playbackParameters.speed).toLong().coerceIn(20, LookAgainMs)
        }
        now.state == StateSynced || now.state == StateNothing || now.state == StateOff -> null
        // Lyrics can still turn up: from the app's own lyrics page, say.
        else -> LookAgainMs
    }

    private fun current(): Told {
        val s = settings ?: return Told(StateLoading)
        if (!s.coolNowPlaying) return Told(StateOff)
        val item = player.currentMediaItem
        if (item == null || player.playbackState == Player.STATE_ENDED) return Told(StateNothing)
        load(item, s)
        val id = item.mediaId
        val lyrics = LyricsRepository.cached(item) ?: found
            ?: return Told(if (loading) StateLoading else StateNone, id)
        if (!lyrics.synced) return Told(StateUnsynced, id)
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: item.mediaMetadata.durationMs ?: 0L
        // What Carbonara-Sync heard in the song moves its lines, the same as in the app.
        if (heardFor !== lyrics) {
            heardFor = lyrics
            heard = null
            shown = null
            if (s.lyricsListen) scope.launch {
                val before = CarbonaraEar.recall(context, id, lyrics) ?: return@launch
                if (heardFor !== lyrics) return@launch
                heard = before
                shown = null
                wake.trySend(Unit)
            }
        }
        val timed = shown?.takeIf { shownDuration == duration }
            ?: CarbonaraLyrics(lyrics, duration, heard).also { shown = it; shownDuration = duration }
        return Told(StateSynced, id, timed.full.nowLine(player.currentPosition + LeadMs, duration))
    }

    private fun load(item: MediaItem, s: AppSettings) {
        val key = "${item.mediaId}|${s.lyricsOnline}|${s.lyricsFolder}"
        if (key == loadKey) return
        loadKey = key
        found = null
        loading = true
        loadJob?.cancel()
        loadJob = scope.launch {
            val result = LyricsRepository.load(context, item, s.lyricsOnline, s.lyricsFolder)
            if (loadKey != key) return@launch
            found = (result as? LyricsState.Found)?.lyrics
            loading = false
            wake.trySend(Unit)
        }
    }

    companion object {
        /** The intent action on the playback service, for finding PastaPlayer. */
        const val ActionPlayer = "com.rigatoni534.coolintegration.PLAYER"
        const val CommandLyrics = "com.rigatoni534.coolintegration.LYRICS"
        val LyricsCommand = SessionCommand(CommandLyrics, Bundle.EMPTY)

        const val KeySubscribe = "subscribe"
        const val KeyState = "state"
        const val KeyMediaId = "media_id"
        const val KeyIndex = "index"
        const val KeyLine = "line"
        const val KeyBreak = "break"
        const val KeyLineStartMs = "line_start_ms"
        const val KeyLineEndMs = "line_end_ms"
        const val KeyNextLine = "next_line"
        const val KeyNextStartMs = "next_start_ms"

        const val StateNothing = "nothing"
        const val StateLoading = "loading"
        const val StateSynced = "synced"
        const val StateUnsynced = "unsynced"
        const val StateNone = "none"
        const val StateOff = "off"

        private const val LookAgainMs = 2_000L
    }
}
