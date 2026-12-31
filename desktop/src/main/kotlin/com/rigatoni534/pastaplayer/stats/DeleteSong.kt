package com.rigatoni534.pastaplayer.stats

import android.content.Context
import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.music.MusicSource
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.ui.glass.AlertDialog
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import java.awt.Desktop

/** Whether songs' files can be deleted from here: when this computer has a bin to put them in. */
val canDeleteSongs: Boolean by lazy { runCatching { Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.MOVE_TO_TRASH) }.getOrDefault(false) }

/** Takes a song that's about to go out of the queue (and lets go of its file). */
internal fun dropFromQueue(song: Song) {
    val id = song.id.toString()
    PlayerController.queue.filter { it.item.mediaId == id }.map { it.index }.sortedDescending().forEach(PlayerController::remove)
}

/** Returns a function that moves a song's file to the recycle bin, after asking. Never deletes for good. */
@Composable
fun rememberDeleteSong(): (Song) -> Unit {
    val context = LocalContext.current
    var asking by remember { mutableStateOf<Song?>(null) }
    asking?.let { song ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text("Move to the recycle bin?") },
            text = { Text("\"${song.title}\" leaves your library. You can get it back from the recycle bin.") },
            confirmButton = {
                TextButton(onClick = {
                    asking = null
                    bin(context, song)
                }) { Text("Move it") }
            },
            dismissButton = { TextButton(onClick = { asking = null }) { Text("Keep it") } },
        )
    }
    return { asking = it }
}

private fun bin(context: Context, song: Song) {
    val file = MusicSource.file(song.uri)
    dropFromQueue(song)
    val done = file != null && runCatching { Desktop.getDesktop().moveToTrash(file) }.getOrDefault(false)
    if (done) MusicLibrary.refresh(context)
    Toast.makeText(context, if (done) "\"${song.title}\" is in the recycle bin" else "Couldn't move it to the recycle bin", Toast.LENGTH_SHORT).show()
}
