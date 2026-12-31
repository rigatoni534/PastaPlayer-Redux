package com.rigatoni534.pastaplayer.music

import android.content.Context
import com.rigatoni534.pastaplayer.playback.PlayerController

/** Takes a song that's about to go (or has gone) out of the queue. */
internal fun unqueueDeleted(id: Long) {
    val name = id.toString()
    PlayerController.queue.filter { it.item.mediaId == name }.map { it.index }.sortedDescending().forEach(PlayerController::remove)
}

/** Has the library notice that a song is gone, without waiting to be told. */
internal fun afterDelete(context: Context, id: Long) {
    unqueueDeleted(id)
    MusicLibrary.refresh(context)
}
