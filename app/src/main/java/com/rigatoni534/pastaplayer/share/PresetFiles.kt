package com.rigatoni534.pastaplayer.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File

/** A preset as a file: sent to another app, or read back from one. The PC version has its own. */
object PresetFiles {
    /** Offers [code] as a file to share. Returns something to say about it, or null. */
    fun share(context: Context, name: String, code: String): String? = runCatching {
        val folder = File(context.cacheDir, "share")
        folder.mkdirs()
        val file = File(folder, "${safeName(name)}.pasta.txt").apply { writeText(code) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri("", uri)
        context.startActivity(Intent.createChooser(send, "Share preset").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        null
    }.getOrElse { "Couldn't share that" }

    private fun safeName(name: String) = name.map { if (it.isLetterOrDigit() || it == ' ' || it == '-') it else '_' }.joinToString("").trim().ifEmpty { "Preset" }
}

/** A way to open a preset's file: [onText] gets what's in it, or null if it couldn't be read. */
@Composable
fun rememberPresetOpener(onText: (String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onText(
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    // A preset is small; anything bigger isn't one.
                    val part = ByteArray(64_000)
                    var n = 0
                    while (n < part.size) {
                        val read = input.read(part, n, part.size - n)
                        if (read < 0) break
                        n += read
                    }
                    part.decodeToString(0, n)
                }
            }.getOrNull(),
        )
    }
    return { pick.launch(arrayOf("*/*")) }
}
