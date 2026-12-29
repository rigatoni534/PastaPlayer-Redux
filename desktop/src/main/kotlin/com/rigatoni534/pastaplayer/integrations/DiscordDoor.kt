package com.rigatoni534.pastaplayer.integrations

import android.content.Context
import android.net.Uri
import android.util.Log
import com.rigatoni534.pastaplayer.music.MusicSource
import org.json.JSONObject

internal val discordContext: Context get() = Context.app

/** The PC's way to Discord: its app listens on this computer (see [DiscordPipe]). */
internal object DiscordDoor {
    const val isThere = true
    const val Retry = 15_000L
    const val Closed = "Open the Discord app on this PC. Discord in a browser can't do this"
    const val Hidden = "Can't see it? In Discord: Settings → Activity Privacy → Share my activity"

    const val CoversAbout = "Discord can't show the covers in your files, so PastaPlayer uploads them to catbox.moe (or searches online if a song has none) so Discord can display them."

    /** The picture in the song's file, or next to it. */
    fun localCover(song: DiscordSong): ByteArray? {
        val embedded = song.songId?.let { MusicSource.file(Uri.parse("content://media/external/audio/media/$it")) }?.let(MusicSource::inside)
        return embedded ?: song.coverUri?.let { MusicSource.picture(Uri.parse(it)) }
    }

    fun open(id: String): DiscordLine? = DiscordPipe.open(id)?.let(::Line)

    private class Line(private val pipe: DiscordPipe) : DiscordLine {
        /** Whether this Discord turned down what older versions don't know. */
        private var plain = false

        override fun show(song: DiscordSong?, cover: String?, badge: Boolean) {
            var answer = tell(song?.activity(cover, plain, badge))
            if (answer.optString("evt") == "ERROR" && song != null && !plain) {
                plain = true
                answer = tell(song.activity(cover, plain = true, badge = badge))
            }
            if (answer.optString("evt") == "ERROR") Log.w("Discord", "Didn't take the song: $answer")
        }

        private fun tell(a: JSONObject?) = pipe.ask("SET_ACTIVITY", JSONObject().put("pid", ProcessHandle.current().pid()).apply { if (a != null) put("activity", a) })

        override fun close() = pipe.close()
    }
}
