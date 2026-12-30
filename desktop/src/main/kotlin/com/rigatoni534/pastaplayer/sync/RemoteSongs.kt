package com.rigatoni534.pastaplayer.sync

import androidx.media3.common.MediaItem

/** Songs that stay on another device. Only the TV plays those; the PC plays what it has. */
@Suppress("UNUSED_PARAMETER")
object RemoteSongs {
    fun item(peer: Peer, song: QueuedSong, stream: Boolean = false): MediaItem? = null
    suspend fun lyrics(item: MediaItem): String? = null
}
