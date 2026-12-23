package com.rigatoni534.pastaplayer.integrations

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.rigatoni534.pastaplayer.integrations.CoolIntegrations.CoolHost
import com.rigatoni534.pastaplayer.settings.SeedColors
import com.rigatoni534.pastaplayer.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Tells Pastaboard what the player is playing (Better Together: Cool Integrations' `now_playing`), from inside the
 * playback service so it keeps working while PastaPlayer is in the background.
 *
 * Sends on track change, play / pause, seek, and when the cover's colors are worked out, but at
 * most once a second: changes in between are folded into the next call. Calls run one at a time,
 * off the main thread. When playback stops for good (or the setting is turned off) it sends
 * `clear_now_playing` so the keyboard goes back to its own colors straight away.
 */
class NowPlayingLink(
    private val context: Context,
    private val player: Player,
    private val scope: CoroutineScope,
) : Player.Listener {
    private val wake = Channel<Unit>(Channel.CONFLATED)
    /** One round of calls at a time, the final clear included. */
    private val calls = Mutex()
    private var enabled = false
    /** Hosts to talk to; looked up again whenever playback starts or the song changes. */
    @Volatile private var hosts: List<CoolHost> = emptyList()
    @Volatile private var refreshHosts = true
    /** A song was sent and not cleared since, so a clear is owed when we stop. */
    @Volatile private var showing = false

    private class Colors(val seed: Int, val primary: Int?, val secondary: Int?, val background: Int?)
    private class Audio(val uri: Uri, val mime: String, val name: String)
    private var colorsFor: String? = null
    private var colors: Colors? = null
    private var colorJob: Job? = null
    private var audioFor: String? = null
    private var audio: Audio? = null
    /** The file each host can read now, so access goes back when the song changes. */
    private val granted = HashMap<String, Uri>()
    private var accent: Int = SeedColors.first()

    private class Snapshot(
        val id: String,
        val title: String,
        val artist: String?,
        val album: String?,
        val playing: Boolean,
        val durationMs: Long,
        val positionMs: Long,
    )

    fun start() {
        player.addListener(this)
        scope.launch {
            SettingsRepository.flow(context).collect { s ->
                accent = s.seedColor
                if (s.coolNowPlaying != enabled) {
                    enabled = s.coolNowPlaying
                    refreshHosts = true
                    wake.trySend(Unit)
                }
            }
        }
        scope.launch { run() }
        onSong(player.currentMediaItem)
    }

    /**
     * Called as the service shuts down: clears the song and takes back file access. Runs outside the
     * service's scope (which is about to end), after any call still under way.
     */
    fun stop() {
        player.removeListener(this)
        wake.close()
        CoroutineScope(Dispatchers.IO).launch {
            calls.withLock {
                if (showing) for (h in hosts) CoolIntegrations.call(context, h, CoolIntegrations.MethodClearNowPlaying)
                showing = false
                synchronized(granted) {
                    granted.forEach { (pkg, uri) -> revoke(pkg, uri) }
                    granted.clear()
                }
            }
        }
    }

    // ---- What the player tells us ----

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        refreshHosts = true
        onSong(mediaItem)
        poke()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) refreshHosts = true
        poke()
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = poke()

    override fun onPlaybackStateChanged(playbackState: Int) = poke()

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) poke()
    }

    override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
        if (timeline.isEmpty) poke()
    }

    private fun poke() {
        wake.trySend(Unit)
    }

    /** A new song: work out its colors and file once, off the main thread, then send again. */
    private fun onSong(item: MediaItem?) {
        val id = item?.mediaId ?: return
        if (id == colorsFor) return
        colorsFor = id
        colors = null
        audio = null
        audioFor = null
        colorJob?.cancel()
        val art = item.mediaMetadata.artworkUri
        colorJob = scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { coverColors(art) }.getOrNull() }
            val file = withContext(Dispatchers.IO) { runCatching { audioFile(id) }.getOrNull() }
            if (colorsFor != id) return@launch
            colors = found ?: Colors(accent, null, null, null)
            audio = file
            audioFor = id
            poke()
        }
    }

    // ---- Sending ----

    private suspend fun run() {
        for (unused in wake) {
            val snap = if (enabled) snapshot() else null
            val wanted = colors.takeIf { snap != null && colorsFor == snap.id }
            val file = audio.takeIf { snap != null && audioFor == snap.id }
            val again = withContext(Dispatchers.IO) { calls.withLock { send(snap, wanted, file) } }
            delay(1_000)
            if (again) poke()
        }
    }

    /** What's playing now, or null when nothing is (the queue is empty or it finished). */
    private fun snapshot(): Snapshot? {
        val item = player.currentMediaItem ?: return null
        val state = player.playbackState
        if (state == Player.STATE_ENDED || player.mediaItemCount == 0) return null
        if (state == Player.STATE_IDLE && !player.playWhenReady) return null
        val m = item.mediaMetadata
        val title = m.title?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: (m.durationMs ?: 0L)
        return Snapshot(
            id = item.mediaId,
            title = title,
            artist = m.artist?.toString()?.takeIf { it.isNotBlank() && it != "<unknown>" },
            album = m.albumTitle?.toString()?.takeIf { it.isNotBlank() },
            // Buffering between songs still counts as playing, so the keyboard doesn't flicker.
            playing = player.playWhenReady && (state == Player.STATE_READY || state == Player.STATE_BUFFERING),
            durationMs = duration,
            positionMs = player.currentPosition.coerceAtLeast(0),
        )
    }

    /** One round of calls to every host. Returns true if it's worth sending again soon. */
    private suspend fun send(snap: Snapshot?, colors: Colors?, file: Audio?): Boolean {
        if (refreshHosts && (snap != null || showing)) {
            refreshHosts = false
            val found = CoolIntegrations.findHosts(context)
            // Hosts that went away keep nothing of ours.
            (hosts - found.toSet()).forEach { gone -> synchronized(granted) { granted.remove(gone.packageName) }?.let { revoke(gone.packageName, it) } }
            hosts = found
            if (found.isEmpty() && CoolIntegrations.hosts.isNotEmpty()) CoolIntegrations.record(emptyList(), emptyMap())
        }
        if (snap == null) {
            if (showing) {
                for (h in hosts) CoolIntegrations.call(context, h, CoolIntegrations.MethodClearNowPlaying)
                showing = false
            }
            synchronized(granted) {
                for ((pkg, uri) in granted) revoke(pkg, uri)
                granted.clear()
            }
            return false
        }
        if (hosts.isEmpty()) return false
        val known = CoolIntegrations.hosts.associateBy { it.host }
        val replies = HashMap<CoolHost, CoolIntegrations.HostStatus>()
        var again = false
        for (h in hosts) {
            // The file only goes to a Pastaboard the user allowed, and only while it's this song.
            val allowed = known[h]?.allowed == true
            val shared = file?.takeIf { allowed }?.let { a -> a.takeIf { grant(h.packageName, a.uri) } }
            if (shared == null) synchronized(granted) { granted.remove(h.packageName) }?.let { revoke(h.packageName, it) }
            val reply = CoolIntegrations.call(context, h, CoolIntegrations.MethodNowPlaying, extras(snap, colors, shared))
            val status = CoolIntegrations.read(h, CoolIntegrations.MethodNowPlaying, reply)
            replies[h] = status
            // Just allowed: send again so Share Song gets the file too.
            if (status.allowed && !allowed && file != null) again = true
        }
        showing = true
        if (snap.playing && snap.id != counted && replies.values.any { it.allowed }) {
            counted = snap.id
            Together.add(context)
        }
        CoolIntegrations.record(hosts, replies)
        return again
    }

    /** The last song that counted toward [Together.songs]. */
    private var counted: String? = null

    private fun extras(s: Snapshot, c: Colors?, a: Audio?) = Bundle().apply {
        putString(CoolIntegrations.KeyTitle, s.title.take(300))
        s.artist?.let { putString(CoolIntegrations.KeyArtist, it.take(300)) }
        s.album?.let { putString(CoolIntegrations.KeyAlbum, it.take(300)) }
        putBoolean(CoolIntegrations.KeyPlaying, s.playing)
        if (s.durationMs > 0) putLong(CoolIntegrations.KeyDurationMs, s.durationMs)
        putLong(CoolIntegrations.KeyPositionMs, s.positionMs)
        if (c != null) {
            putInt(CoolIntegrations.KeySeedColor, c.seed)
            c.primary?.let { putInt(CoolIntegrations.KeyPrimaryColor, it) }
            c.secondary?.let { putInt(CoolIntegrations.KeySecondaryColor, it) }
            c.background?.let { putInt(CoolIntegrations.KeyBackgroundColor, it) }
        }
        if (a != null) {
            putString(CoolIntegrations.KeyAudioUri, a.uri.toString())
            putString(CoolIntegrations.KeyAudioMime, a.mime)
            putString(CoolIntegrations.KeyAudioName, a.name)
        }
    }

    private fun grant(pkg: String, uri: Uri): Boolean = synchronized(granted) {
        if (granted[pkg] == uri) return true
        granted.remove(pkg)?.let { revoke(pkg, it) }
        return try {
            context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            granted[pkg] = uri
            true
        } catch (e: Exception) {
            Log.i("CoolIntegrations", "Couldn't share the song file with $pkg: $e")
            false
        }
    }

    private fun revoke(pkg: String, uri: Uri) {
        try {
            context.revokeUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
        }
    }

    // ---- Working things out ----

    /** Palette swatches from the cover: vibrant for the seed (else dominant), muted, dark muted. */
    private suspend fun coverColors(art: Uri?): Colors? {
        art ?: return null
        val request = ImageRequest.Builder(context).data(art).size(160).allowHardware(false).build()
        val bitmap = (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap() ?: return null
        val p = withContext(Dispatchers.Default) { Palette.from(bitmap).generate() }
        val vibrant = p.vibrantSwatch?.rgb
        val seed = vibrant ?: p.dominantSwatch?.rgb ?: return null
        return Colors(
            seed = seed or 0xFF000000.toInt(),
            primary = vibrant,
            secondary = p.mutedSwatch?.rgb,
            background = p.darkMutedSwatch?.rgb,
        )
    }

    /** The song's own file in MediaStore, with its type and name, if it's a local audio file. */
    private fun audioFile(id: String): Audio? {
        val songId = id.toLongOrNull() ?: return null
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, songId)
        val cols = arrayOf(MediaStore.Audio.Media.MIME_TYPE, MediaStore.Audio.Media.DISPLAY_NAME)
        return context.contentResolver.query(uri, cols, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return@use null
            val mime = c.getString(0)?.takeIf { it.startsWith("audio/") } ?: return@use null
            val name = c.getString(1)?.takeIf { it.isNotBlank() } ?: return@use null
            Audio(uri, mime, name)
        }
    }
}
