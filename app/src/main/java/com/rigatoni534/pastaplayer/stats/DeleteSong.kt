package com.rigatoni534.pastaplayer.stats

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.ui.glass.AlertDialog
import com.rigatoni534.pastaplayer.ui.glass.TextButton

/** Whether songs' files can be deleted from here: not from a TV, nor before Android 10 (that would take another permission). */
val canDeleteSongs: Boolean get() = !Device.isTv && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

/** Takes a song that's about to go out of the queue. */
internal fun dropFromQueue(song: Song) {
    val id = song.id.toString()
    // From the back, so the places of the ones still to go don't change.
    PlayerController.queue.filter { it.item.mediaId == id }.map { it.index }.sortedDescending().forEach(PlayerController::remove)
}

/**
 * Returns a function that deletes a song's file, always asking first: with Android's own question
 * where there is one (11 and up), otherwise ours.
 */
@Composable
fun rememberDeleteSong(): (Song) -> Unit {
    val context = LocalContext.current
    var asking by remember { mutableStateOf<Song?>(null) }
    var going by remember { mutableStateOf<Song?>(null) }

    fun gone(song: Song) {
        dropFromQueue(song)
        MusicLibrary.refresh(context)
        Toast.makeText(context, "Deleted \"${song.title}\"", Toast.LENGTH_SHORT).show()
    }

    fun failed() = Toast.makeText(context, "Couldn't delete it", Toast.LENGTH_SHORT).show()

    val system = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val song = going ?: return@rememberLauncherForActivityResult
        going = null
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        // On Android 10 that only gave the permission; from 11 the system has deleted it already.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && !delete(context, song)) failed() else gone(song)
    }

    asking?.let { song ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text("Delete this song?") },
            text = { Text("\"${song.title}\" is deleted from your phone for good.") },
            confirmButton = {
                TextButton(onClick = {
                    asking = null
                    try {
                        if (context.contentResolver.delete(song.uri, null, null) > 0) gone(song) else failed()
                    } catch (e: SecurityException) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                            going = song
                            system.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
                        } else failed()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { asking = null }) { Text("Keep it") } },
        )
    }

    return { song ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            going = song
            runCatching { system.launch(IntentSenderRequest.Builder(MediaStore.createDeleteRequest(context.contentResolver, listOf(song.uri)).intentSender).build()) }
                .onFailure { going = null; failed() }
        } else asking = song
    }
}

private fun delete(context: Context, song: Song): Boolean = runCatching { context.contentResolver.delete(song.uri, null, null) > 0 }.getOrDefault(false)
