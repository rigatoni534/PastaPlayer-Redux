package com.rigatoni534.pastaplayer.share

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.rigatoni534.pastaplayer.PcFiles
import java.io.File
import javax.swing.SwingUtilities

/** A preset as a file on a computer: saved into Documents and shown there, or picked to be read. */
object PresetFiles {
    fun share(@Suppress("UNUSED_PARAMETER") context: Context, name: String, code: String): String? = runCatching {
        val into = File(File(System.getProperty("user.home"), "Documents"), "PastaPlayer").apply { mkdirs() }
        val safe = name.map { if (it.isLetterOrDigit() || it == ' ' || it == '-') it else '_' }.joinToString("").trim().ifEmpty { "Preset" }
        val file = generateSequence(1) { it + 1 }.map { File(into, if (it == 1) "$safe.pasta.txt" else "$safe ($it).pasta.txt") }.first { !it.exists() }
        file.writeText(code)
        runCatching {
            ProcessBuilder(
                when {
                    PcFiles.windows -> listOf("explorer.exe", "/select,", file.path)
                    PcFiles.mac -> listOf("open", "-R", file.path)
                    else -> listOf("xdg-open", file.parent)
                },
            ).start()
        }
        "Saved in ${file.parent}"
    }.getOrElse { "Couldn't save that" }
}

@Composable
fun rememberPresetOpener(onText: (String?) -> Unit): () -> Unit {
    val latest by rememberUpdatedState(onText)
    return {
        SwingUtilities.invokeLater {
            val file = PcFiles.chooseFile() ?: return@invokeLater
            // A preset is small; anything bigger isn't one.
            latest(runCatching { if (file.length() > 64_000) null else file.readText() }.getOrNull())
        }
    }
}
