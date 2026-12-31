package com.rigatoni534.pastaplayer.integrations

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.music.MusicSource
import com.rigatoni534.pastaplayer.player.artist
import com.rigatoni534.pastaplayer.player.cover
import com.rigatoni534.pastaplayer.player.title
import com.rigatoni534.pastaplayer.sync.Around
import org.json.JSONObject
import java.io.Closeable
import java.io.IOException
import kotlin.math.abs

/** The song, the way Discord shows it. [startedAt]: when it would have begun, had it played straight through. */
internal data class DiscordSong(
    val title: String, val artist: String, val album: String, val startedAt: Long, val lengthMs: Long,
    /** The first artist, if there are several: who to look for a cover by. */
    val lead: String = artist,
    /** The local album art URI, if there is one. */
    val coverUri: String? = null,
    /** The song's library ID, for reading embedded art directly from the file. */
    val songId: Long? = null,
    /** What the list of friends says they're listening to: 0 the app, 1 the artist, 2 the song. */
    val says: Int = Discord.SaysSong,
    /** How far along the song is. */
    val progress: Boolean = true,
    /** The album's name, on the cover. */
    val showAlbum: Boolean = true,
) {
    /** The same thing on Discord, give or take a second. */
    fun looksLike(o: DiscordSong?) = o != null && copy(startedAt = 0) == o.copy(startedAt = 0) && abs(startedAt - o.startedAt) < 1_500

    /** With the [cover] at that address, if there is one. [plain] leaves out what older versions of Discord might not know. [badge] shows the app's icon in the corner of the cover. */
    fun activity(cover: String? = null, plain: Boolean = false, badge: Boolean = true) = JSONObject().apply {
        put("type", 2) // Listening to
        put("details", fit(title))
        if (artist.isNotBlank()) put("state", fit(artist))
        if (progress) put("timestamps", JSONObject().put("start", startedAt).apply { if (lengthMs > 0) put("end", startedAt + lengthMs) })
        put("assets", JSONObject().put("large_image", cover ?: Icon).put("large_text", fit(album.takeIf { showAlbum && it.isNotBlank() } ?: "PastaPlayer")).apply {
            // The app's icon in the corner of the cover.
            if (cover != null && badge) put("small_image", Icon).put("small_text", "PastaPlayer")
        })
        // "Listening to <the song>" in the list of friends, instead of "Listening to PastaPlayer".
        if (!plain) put("status_display_type", says)
        // Instead of what the application is called on discord.com.
        if (!plain) put("name", "PastaPlayer")
    }

    private companion object {
        const val Icon = "https://raw.githubusercontent.com/rigatoni534/PastaPlayer-Redux/main/desktop/icons/PastaPlayer.png"

        /** Discord turns down texts under 2 or over 128 characters. */
        fun fit(s: String) = s.trim().let { if (it.length > 128) it.take(127).trimEnd() + "…" else it.padEnd(2, '\u200B') }
    }
}

/** The way to the Discord app on this device. How it goes is in DiscordDoor.kt: the PC's and the phone's are nothing alike. */
internal interface DiscordLine : Closeable {
    /** Puts [song] on the profile (null: takes it off), with its [cover] if there's one. Waits until Discord has it; an [IOException] if it's gone. */
    fun show(song: DiscordSong?, cover: String?, badge: Boolean)

    /** Discord doesn't want to talk to this app at all (a wrong ID, say): trying again won't help. */
    class Refused(message: String) : IOException(message)
}

/**
 * Keeps Discord up to date, on a thread of its own: only the newest song counts, not more often than
 * Discord allows (5 times in 20 seconds), and it finds Discord again when that's restarted.
 */
internal class DiscordLink(
    private val gap: Long = 4_000, private val retry: Long = 15_000,
    /** Finds Discord. Null if it isn't there. */
    private val open: () -> DiscordLine?,
    /** Finds the address of a song's cover; may take a while. */
    private val cover: (DiscordSong) -> String? = { null },
    private val showBadge: () -> Boolean = { true },
    private val onState: (Discord.State) -> Unit,
) {
    private val lock = Object()
    private var song: DiscordSong? = null
    private var on = false
    private var changed = false
    private var closed = false

    init { Thread(::work, "pasta-discord").apply { isDaemon = true; start() } }

    /** What's playing (null: nothing). */
    fun show(new: DiscordSong?) = synchronized(lock) {
        if (new == song || new?.looksLike(song) == true) return@synchronized
        song = new
        changed = true
        lock.notifyAll()
    }

    fun turn(to: Boolean) = synchronized(lock) {
        if (on == to) return@synchronized
        on = to
        changed = true
        lock.notifyAll()
    }

    /** The same song again, shown differently. */
    fun again() = synchronized(lock) {
        changed = true
        lock.notifyAll()
    }

    fun close() = synchronized(lock) { closed = true; lock.notifyAll() }

    private fun work() {
        var line: DiscordLine? = null
        var sentAt = 0L
        var wasOn = false
        fun drop() { line?.close(); line = null }
        while (true) {
            var wanted = false
            var what: DiscordSong? = null
            synchronized(lock) {
                // While it's on, a look now and then whether Discord is (still) there.
                if (!changed && !closed) if (on) lock.wait(retry) else while (!changed && !closed) lock.wait()
                if (closed) { drop(); return }
                changed = false
                wanted = on
            }
            if (!wanted) {
                // Hanging up takes the song off Discord too. A song from before it's turned on is no news.
                drop()
                if (wasOn) onState(Discord.State.Off)
                wasOn = false
                continue
            }
            wasOn = true
            val wait = sentAt + gap - now()
            if (sentAt != 0L && wait > 0) {
                Thread.sleep(wait)
                synchronized(lock) { wanted = on }
                if (!wanted) { synchronized(lock) { changed = true }; continue }
            }
            // The newest there is by now.
            synchronized(lock) { what = song; changed = false }
            try {
                val l = line ?: open()?.also { line = it }
                if (l == null) {
                    onState(Discord.State.Looking)
                    continue
                }
                val picture = what?.let(cover)
                // Skipped or turned off while looking for the cover: never mind this one.
                if (synchronized(lock) { changed }) continue
                l.show(what, picture, showBadge())
                sentAt = now()
                onState(Discord.State.Connected)
            } catch (e: DiscordLine.Refused) {
                Log.w("Discord", "Refused: ${e.message}")
                drop()
                onState(Discord.State.Refused)
            } catch (_: IOException) {
                // It was closed. Look again in a while, or right now if it's only been restarted.
                drop()
                onState(Discord.State.Looking)
            } catch (e: Exception) {
                Log.w("Discord", "Something odd", e)
                drop()
                onState(Discord.State.Looking)
            }
        }
    }

    private fun now() = System.nanoTime() / 1_000_000 + 1
}

private val MediaItem.album get() = mediaMetadata.albumTitle?.toString().orEmpty()

/** Shows the song that's playing on the user's Discord profile, through the Discord app on this device. Off until they turn it on. */
object Discord {
    /**
     * PastaPlayer's application ID, from discord.com/developers/applications. It isn't a secret. A
     * Discord that doesn't take a name from the app itself shows the one it has there.
     */
    private const val AppId = "1405290307788214282"

    enum class State { Off, Looking, Connected, Refused }

    private val id: String = System.getProperty("pastaplayer.discord.id") ?: AppId
    val available: Boolean get() = id.isNotEmpty() && DiscordDoor.isThere

    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { discordContext.getSharedPreferences("discord", Context.MODE_PRIVATE) }
    var on by mutableStateOf(prefs.getBoolean("on", false))
        private set
    var state by mutableStateOf(State.Off)
        private set
    /** Whether covers are uploaded from local files (or looked for online if missing). */
    var covers by mutableStateOf(prefs.getBoolean("covers", true))
        private set
    /** Whether PastaPlayer's icon appears in the corner of the album cover. */
    var badge by mutableStateOf(prefs.getBoolean("badge", true))
        private set
    const val SaysApp = 0
    const val SaysArtist = 1
    const val SaysSong = 2
    var says by mutableStateOf(prefs.getInt("says", SaysSong))
        private set
    var progress by mutableStateOf(prefs.getBoolean("progress", true))
        private set
    var showAlbum by mutableStateOf(prefs.getBoolean("album", true))
        private set
    /** Tells Discord about the song again, after a choice about how it's shown has changed. */
    private var retell: (() -> Unit)? = null

    fun say(what: Int) {
        says = what
        prefs.edit().putInt("says", what).apply()
        retell?.invoke()
    }

    fun turnProgress(to: Boolean) {
        progress = to
        prefs.edit().putBoolean("progress", to).apply()
        retell?.invoke()
    }

    fun turnAlbum(to: Boolean) {
        showAlbum = to
        prefs.edit().putBoolean("album", to).apply()
        retell?.invoke()
    }
    private val uploadedCache = JSONObject(prefs.getString("uploaded_covers", "{}") ?: "{}")
    private val finder = DiscordCovers(
        readLocal = DiscordDoor::localCover,
        saved = uploadedCache.keys().asSequence().associateWith { uploadedCache.optString(it) }.filterValues { it.startsWith("https://") },
        onSaved = { hash, url ->
            synchronized(uploadedCache) {
                uploadedCache.put(hash, url)
                prefs.edit().putString("uploaded_covers", uploadedCache.toString()).apply()
            }
        },
    )
    /** The song Discord shows with its cover, by title and album. */
    private var covered by mutableStateOf<Pair<String, String>?>(null)

    private var link: DiscordLink? = null
    private var letGo: (() -> Unit)? = null
    private var player: Player? = null
    /** A sync group's song held by another device is what's on: it's told about instead of this player. */
    private var followed = false
    private var groupSong: DiscordSong? = null

    /** Whether the song is getting to Discord from here: said to the rest of a sync group (see Group). */
    internal val sharing: Boolean get() = available && on && state == State.Connected

    fun turn(to: Boolean) {
        on = to
        prefs.edit().putBoolean("on", to).apply()
        if (to) state = State.Looking
        link?.turn(to)
    }

    fun turnCovers(to: Boolean) {
        covers = to
        prefs.edit().putBoolean("covers", to).apply()
        link?.again()
    }

    fun turnBadge(to: Boolean) {
        badge = to
        prefs.edit().putBoolean("badge", to).apply()
        link?.again()
    }

    /** Whether friends see the cover of [item]. */
    internal fun showsCover(item: MediaItem) = covers && covered == item.title to item.album

    private fun cover(song: DiscordSong): String? {
        val url = if (covers) finder.find(song) else null
        main.post { covered = if (url != null) song.title to song.album else null }
        return url
    }

    private fun now(): DiscordSong? = if (followed) groupSong else player?.let(::song)

    private fun open() {
        if (link != null) return
        val l = DiscordLink(retry = DiscordDoor.Retry, open = { DiscordDoor.open(id) }, cover = ::cover, showBadge = { badge }) { s -> main.post { state = if (on) s else State.Off } }
        link = l
        retell = { l.show(now()) }
        l.show(now())
        l.turn(on)
    }

    private fun close() {
        retell = null
        link?.close()
        link = null
        state = if (on) State.Looking else State.Off
    }

    internal fun attach(player: Player) {
        if (!available) return
        detach()
        this.player = player
        val ear = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                link?.show(now())
            }
        }
        player.addListener(ear)
        letGo = { player.removeListener(ear) }
        open()
        link?.show(now())
    }

    /** The player is going away: hangs up, which takes the song off the profile (unless a sync group's is on). */
    internal fun detach() {
        letGo?.invoke()
        letGo = null
        player = null
        if (followed) link?.show(now()) else close()
    }

    /**
     * What a sync group says is on, now and then (see Group): [there] while [following] another device.
     * If that one puts it on Discord itself ([hostShares]), this one says nothing, so the two don't
     * take turns. This device's own Discord switch still decides.
     */
    internal fun follow(there: Around?, hostShares: Boolean, following: Boolean) {
        if (!DiscordDoor.isThere || !following && !followed || !available) return
        followed = following
        groupSong = there?.takeIf { following && it.playing?.playing == true && !hostShares }?.let(::song)
        if (!following && player == null) return close()
        if (following) open()
        link?.show(now())
    }

    /** What's on, or null while nothing is: a paused song isn't being listened to. */
    private fun song(player: Player): DiscordSong? {
        val item = player.currentMediaItem?.takeIf { player.isPlaying } ?: return null
        return song(item, player.currentPosition, player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L)
    }

    /** The song on another device, with this device's own copy's cover if it has one. */
    private fun song(there: Around): DiscordSong? {
        val key = there.playing?.song?.key ?: return null
        val here = (MusicLibrary.state.value as? LibraryState.Ready)?.song(key)
        val artist = ArtistNames.display(key.artist)
        return DiscordSong(
            key.title, artist, key.album,
            startedAt = System.currentTimeMillis() - there.positionMs(),
            lengthMs = key.durationMs,
            lead = ArtistNames.parse(artist).firstOrNull().orEmpty(),
            coverUri = here?.artUri?.toString(),
            songId = here?.id,
            says = says,
            progress = progress,
            showAlbum = showAlbum,
        )
    }

    private fun song(item: MediaItem, positionMs: Long, lengthMs: Long) = DiscordSong(
        item.title, ArtistNames.display(item.artist), item.album,
        startedAt = System.currentTimeMillis() - positionMs,
        lengthMs = lengthMs,
        lead = ArtistNames.parse(item.artist).firstOrNull().orEmpty(),
        coverUri = item.cover?.toString(),
        songId = item.mediaId.toLongOrNull(),
        says = says,
        progress = progress,
        showAlbum = showAlbum,
    )
}
