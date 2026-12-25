package com.rigatoni534.pastaplayer.integrations

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.player.artist
import com.rigatoni534.pastaplayer.player.title
import org.json.JSONObject
import java.io.IOException
import javax.swing.SwingUtilities
import kotlin.math.abs

/** The song, the way Discord shows it. [startedAt]: when it would have begun, had it played straight through. */
internal data class DiscordSong(
    val title: String, val artist: String, val album: String, val startedAt: Long, val lengthMs: Long,
    /** The first artist, if there are several: who to look for a cover by. */
    val lead: String = artist,
) {
    /** The same thing on Discord, give or take a second. */
    fun looksLike(o: DiscordSong?) = o != null && copy(startedAt = 0) == o.copy(startedAt = 0) && abs(startedAt - o.startedAt) < 1_500

    /** With the [cover] at that address, if there is one. [plain] leaves out what older versions of Discord might not know. */
    fun activity(cover: String? = null, plain: Boolean = false) = JSONObject().apply {
        put("type", 2) // Listening to
        put("details", fit(title))
        if (artist.isNotBlank()) put("state", fit(artist))
        put("timestamps", JSONObject().put("start", startedAt).apply { if (lengthMs > 0) put("end", startedAt + lengthMs) })
        put("assets", JSONObject().put("large_image", cover ?: Icon).put("large_text", fit(album.ifBlank { "PastaPlayer" })).apply {
            // The app's icon in the corner of the cover.
            if (cover != null) put("small_image", Icon).put("small_text", "PastaPlayer")
        })
        // "Listening to <the song>" in the list of friends, instead of "Listening to PastaPlayer".
        if (!plain) put("status_display_type", 2)
        // Instead of what the application is called on discord.com.
        if (!plain) put("name", "PastaPlayer")
    }

    private companion object {
        const val Icon = "https://raw.githubusercontent.com/rigatoni534/PastaPlayer-Redux/main/desktop/icons/PastaPlayer.png"

        /** Discord turns down texts under 2 or over 128 characters. */
        fun fit(s: String) = s.trim().let { if (it.length > 128) it.take(127).trimEnd() + "…" else it.padEnd(2, '\u200B') }
    }
}

/**
 * Keeps Discord up to date, on a thread of its own: only the newest song counts, not more often than
 * Discord allows (5 times in 20 seconds), and it finds Discord again when that's restarted.
 */
internal class DiscordLink(
    private val id: String, private val gap: Long = 4_000, private val retry: Long = 15_000,
    /** Finds the address of a song's cover; may take a while. */
    private val cover: (DiscordSong) -> String? = { null },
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
        var pipe: DiscordPipe? = null
        var sentAt = 0L
        var plain = false
        var wasOn = false
        fun drop() { pipe?.close(); pipe = null }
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
                val p = pipe ?: DiscordPipe.open(id)?.also { pipe = it }
                if (p == null) {
                    onState(Discord.State.Looking)
                    continue
                }
                val picture = what?.let(cover)
                // Skipped or turned off while looking for the cover: never mind this one.
                if (synchronized(lock) { changed }) continue
                fun tell(a: JSONObject?) = p.ask("SET_ACTIVITY", JSONObject().put("pid", ProcessHandle.current().pid()).apply { if (a != null) put("activity", a) })
                var answer = tell(what?.activity(picture, plain))
                sentAt = now()
                if (answer.optString("evt") == "ERROR" && what != null && !plain) {
                    plain = true
                    answer = tell(what?.activity(picture, plain = true))
                }
                if (answer.optString("evt") == "ERROR") Log.w("Discord", "Didn't take the song: $answer")
                onState(Discord.State.Connected)
            } catch (e: DiscordPipe.Refused) {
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

/** Shows the song that's playing on the user's Discord profile, through the Discord app on this computer. Off until they turn it on. */
object Discord {
    /**
     * PastaPlayer's application ID, from discord.com/developers/applications. It isn't a secret. A
     * Discord that doesn't take a name from the app itself shows the one it has there.
     */
    private const val AppId = "1405290307788214282"

    enum class State { Off, Looking, Connected, Refused }

    private val id: String = System.getProperty("pastaplayer.discord.id") ?: AppId
    val available: Boolean get() = id.isNotEmpty()

    private val prefs get() = Context.app.getSharedPreferences("discord", Context.MODE_PRIVATE)
    var on by mutableStateOf(prefs.getBoolean("on", false))
        private set
    var state by mutableStateOf(State.Off)
        private set
    /** Whether covers are looked for online. */
    var covers by mutableStateOf(prefs.getBoolean("covers", true))
        private set
    private val finder = DiscordCovers()
    /** The song Discord shows with its cover, by title and album. */
    private var covered by mutableStateOf<Pair<String, String>?>(null)

    private var link: DiscordLink? = null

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

    /** Whether friends see the cover of [item]. */
    internal fun showsCover(item: MediaItem) = covers && covered == item.title to item.album

    private fun cover(song: DiscordSong): String? {
        val url = if (covers) finder.find(song) else null
        SwingUtilities.invokeLater { covered = if (url != null) song.title to song.album else null }
        return url
    }

    internal fun attach(player: Player) {
        if (!available) return
        val l = DiscordLink(id, cover = ::cover) { s -> SwingUtilities.invokeLater { state = if (on) s else State.Off } }
        link = l
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = l.show(song(player))
        })
        l.show(song(player))
        l.turn(on)
    }

    /** What's on, or null while nothing is: a paused song isn't being listened to. */
    private fun song(player: Player): DiscordSong? {
        val item = player.currentMediaItem?.takeIf { player.isPlaying } ?: return null
        return DiscordSong(
            item.title, ArtistNames.display(item.artist), item.album,
            startedAt = System.currentTimeMillis() - player.currentPosition,
            lengthMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L,
            lead = ArtistNames.parse(item.artist).firstOrNull().orEmpty(),
        )
    }
}
