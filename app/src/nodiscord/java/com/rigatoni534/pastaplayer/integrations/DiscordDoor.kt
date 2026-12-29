package com.rigatoni534.pastaplayer.integrations

import android.content.Context

/** Set as the app or its player starts. */
internal lateinit var discordContext: Context

/** For a build without Discord's SDK (see `src/discord`), and for TVs: there's no way to Discord, so no page for it either. */
internal object DiscordDoor {
    const val isThere = false
    const val Retry = 60_000L
    const val Closed = ""
    const val Hidden = ""

    const val CoversAbout = ""

    @Suppress("UNUSED_PARAMETER")
    fun localCover(song: DiscordSong): ByteArray? = null

    @Suppress("UNUSED_PARAMETER")
    fun open(id: String): DiscordLine? = null
}
