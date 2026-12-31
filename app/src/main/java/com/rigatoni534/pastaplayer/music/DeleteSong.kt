package com.rigatoni534.pastaplayer.music

import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.Context
import android.content.pm.PackageManager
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.rigatoni534.pastaplayer.ui.glass.AlertDialog
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Deletes a song's file, always asking first: with Android's own "Allow PastaPlayer to delete this?" from
 * Android 11, and with a question of the app's before that (where Android has none of its own). The PC
 * version has its own, which uses the recycle bin.
 */
@Composable
fun rememberDeleteSong(): (Song) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The song being deleted, by id, so it survives the app being redrawn under Android's question.
    var pending by rememberSaveable { mutableStateOf(-1L) }
    var asking by remember { mutableStateOf<Song?>(null) }

    fun done() {
        val id = pending
        pending = -1L
        if (id >= 0) afterDelete(context, id)
    }

    fun failed() {
        pending = -1L
        Toast.makeText(context, "That song couldn't be deleted", Toast.LENGTH_SHORT).show()
    }

    // Android 10: after the user lets the app change the file, it still has to be deleted.
    val allowed = remember { arrayOfNulls<() -> Unit>(1) }
    val system = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            pending = -1L
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            done()
        } else {
            allowed[0]?.invoke()
        }
    }

    fun remove(id: Long) {
        val uri = android.content.ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
        pending = id
        scope.launch {
            try {
                val gone = withContext(Dispatchers.IO) { context.contentResolver.delete(uri, null, null) }
                if (gone > 0) done() else failed()
            } catch (e: SecurityException) {
                val recoverable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) e as? RecoverableSecurityException else null
                if (recoverable == null) failed()
                else {
                    allowed[0] = { remove(id) }
                    system.launch(IntentSenderRequest.Builder(recoverable.userAction.actionIntent.intentSender).build())
                }
            }
        }
    }

    // Android 9 and before: writing to storage is a permission of its own.
    val write = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && pending >= 0) {
            remove(pending)
        } else {
            pending = -1L
        }
    }

    asking?.let { song ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text("Delete ${song.title}?") },
            text = { Text("The file is removed from your phone. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    asking = null
                    unqueueDeleted(song.id)
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !canWrite(context)) {
                        pending = song.id
                        write.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else remove(song.id)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { asking = null }) { Text("Keep it") } },
        )
    }

    val delete = remember<(Song) -> Unit> {
        { song ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    pending = song.id
                    val request = MediaStore.createDeleteRequest(context.contentResolver, listOf(song.uri))
                    system.launch(IntentSenderRequest.Builder(request.intentSender).build())
                }.onFailure { failed() }
            } else {
                asking = song
            }
        }
    }
    return delete
}

private fun canWrite(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
