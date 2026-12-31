package com.rigatoni534.pastaplayer.music

import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.rigatoni534.pastaplayer.PcFiles
import com.rigatoni534.pastaplayer.ui.glass.AlertDialog
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Deletes a song's file on a PC: after asking, and only ever into the recycle bin. */
@Composable
fun rememberDeleteSong(): (Song) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf<Song?>(null) }
    val bin = if (PcFiles.windows) "Recycle Bin" else "Trash"
    asking?.let { song ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text("Delete ${song.title}?") },
            text = { Text("The file goes to the $bin, where you can get it back.") },
            confirmButton = {
                TextButton(onClick = {
                    asking = null
                    val file = MusicSource.file(song.uri)
                    unqueueDeleted(song.id)
                    scope.launch {
                        // A moment for the player to let go of the file.
                        delay(400)
                        val gone = file != null && withContext(Dispatchers.IO) { recycle(file) }
                        if (gone) afterDelete(context, song.id)
                        else Toast.makeText(context, "That song couldn't be moved to the $bin", Toast.LENGTH_LONG).show()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { asking = null }) { Text("Keep it") } },
        )
    }
    return remember<(Song) -> Unit> { { asking = it } }
}

/**
 * Moves [file] to the recycle bin, through the system's own tools (nothing that needs looking up by name in
 * the app). False if it's still there, which includes drives that have no bin: nothing is deleted for good.
 */
private fun recycle(file: File): Boolean = runCatching {
    val process = when {
        PcFiles.windows -> ProcessBuilder(
            "powershell", "-NoProfile", "-NonInteractive", "-Command",
            // The path comes through the environment, so no name can be taken for part of the command.
            "\$p = \$env:PASTA_DELETE; " +
                "if ((New-Object IO.DriveInfo([IO.Path]::GetPathRoot(\$p))).DriveType -ne 'Fixed') { exit 2 }; " +
                "Add-Type -AssemblyName Microsoft.VisualBasic; " +
                "[Microsoft.VisualBasic.FileIO.FileSystem]::DeleteFile(\$p, 'AllDialogs', 'SendToRecycleBin', 'DoNothing')",
        ).apply { environment()["PASTA_DELETE"] = file.absolutePath }
        PcFiles.mac -> ProcessBuilder(
            "osascript", "-e", "on run argv", "-e", "tell application \"Finder\" to delete (POSIX file (item 1 of argv) as alias)", "-e", "end run",
            file.absolutePath,
        )
        else -> ProcessBuilder("gio", "trash", "--", file.absolutePath)
    }.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    process.waitFor() == 0 && !file.exists()
}.getOrDefault(false)
