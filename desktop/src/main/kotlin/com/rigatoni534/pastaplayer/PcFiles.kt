package com.rigatoni534.pastaplayer

import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit
import javax.swing.JFileChooser

/** Where things are kept on this computer, and the few things asked of it. */
object PcFiles {
    private val os = System.getProperty("os.name").lowercase()
    val windows = "win" in os
    val mac = "mac" in os
    private val home = File(System.getProperty("user.home"))

    private fun env(name: String) = System.getenv(name)?.takeIf { it.isNotBlank() }?.let(::File)

    /** Settings, statistics, lyrics. `-Dpastaplayer.home=…` keeps everything somewhere else. */
    val data: File = (System.getProperty("pastaplayer.home")?.let { File(it, "data") } ?: when {
        windows -> File(env("APPDATA") ?: File(home, "AppData/Roaming"), "PastaPlayer")
        mac -> File(home, "Library/Application Support/PastaPlayer")
        else -> File(env("XDG_DATA_HOME") ?: File(home, ".local/share"), "PastaPlayer")
    }).apply { mkdirs() }

    /** Things that can be made again. */
    val cache: File = (System.getProperty("pastaplayer.home")?.let { File(it, "cache") } ?: when {
        windows -> File(env("LOCALAPPDATA") ?: File(home, "AppData/Local"), "PastaPlayer/cache")
        mac -> File(home, "Library/Caches/PastaPlayer")
        else -> File(env("XDG_CACHE_HOME") ?: File(home, ".cache"), "PastaPlayer")
    }).apply { mkdirs() }

    /** The user's Music folder, wherever Windows has it (OneDrive often moves it). */
    val music: File by lazy {
        System.getProperty("pastaplayer.music")?.let { return@lazy File(it) }
        val named = if (windows) registry("HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\User Shell Folders", "My Music") else null
        named?.replace(Regex("%([^%]+)%")) { System.getenv(it.groupValues[1]) ?: it.value }?.let(::File)?.takeIf { it.isDirectory } ?: File(home, "Music")
    }

    /** A value from the Windows registry, or null. */
    fun registry(key: String, name: String): String? = runCatching {
        val p = ProcessBuilder("reg", "query", key, "/v", name).redirectErrorStream(true).start()
        val text = p.inputStream.bufferedReader().readText()
        p.waitFor(3, TimeUnit.SECONDS)
        text.lineSequence().firstNotNullOfOrNull { Regex("\\s+${Regex.escape(name)}\\s+REG_\\w+\\s+(.+)").matchEntire(it.trimEnd())?.groupValues?.get(1) }
    }.getOrNull()

    fun browse(url: String): Boolean = runCatching {
        // On Linux Java would bring in GTK to ask it the same.
        if ((windows || mac) && Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) Desktop.getDesktop().browse(URI(url))
        else if (mac) ProcessBuilder("open", url).start()
        else ProcessBuilder("xdg-open", url).start()
    }.isSuccess

    /** Closes the app. */
    var quit: () -> Unit = { kotlin.system.exitProcess(0) }

    /** Asks for a file to open. */
    fun chooseFile(): File? {
        if (mac) {
            val dialog = FileDialog(null as Frame?, "Open a file", FileDialog.LOAD).apply { isVisible = true }
            val dir = dialog.directory
            val name = dialog.file
            return if (dir != null && name != null) File(dir, name).takeIf { it.isFile } else null
        }
        val chooser = JFileChooser(home).apply { dialogTitle = "Open a file" }
        return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile?.takeIf { it.isFile } else null
    }

    fun chooseFolder(start: File?): File? {
        if (mac) {
            val prev = System.getProperty("apple.awt.fileDialogForDirectories")
            return try {
                System.setProperty("apple.awt.fileDialogForDirectories", "true")
                val dialog = FileDialog(null as Frame?, "Choose a folder", FileDialog.LOAD).apply {
                    (start ?: music).takeIf { it.isDirectory }?.let { directory = it.path }
                    isVisible = true
                }
                val dir = dialog.directory
                val file = dialog.file
                if (dir != null && file != null) File(dir, file).takeIf { it.isDirectory } else null
            } finally {
                if (prev != null) System.setProperty("apple.awt.fileDialogForDirectories", prev)
                else System.clearProperty("apple.awt.fileDialogForDirectories")
            }
        }
        val chooser = JFileChooser((start ?: music).takeIf { it.isDirectory } ?: home).apply {
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            dialogTitle = "Choose a folder"
        }
        return if (chooser.showDialog(null, "Choose") == JFileChooser.APPROVE_OPTION) chooser.selectedFile?.takeIf { it.isDirectory } else null
    }
}

object PcColors {
    /** The accent colour picked in Windows or macOS (ARGB), or PastaPlayer's own where there isn't one. */
    val accent: Int by lazy {
        when {
            PcFiles.windows -> {
                val abgr = PcFiles.registry("HKCU\\Software\\Microsoft\\Windows\\DWM", "AccentColor")
                val v = abgr?.removePrefix("0x")?.toLongOrNull(16)?.toInt()
                if (v == null) com.rigatoni534.pastaplayer.settings.AppSettings().seedColor
                else (0xFF shl 24) or ((v and 0xFF) shl 16) or (v and 0xFF00) or ((v shr 16) and 0xFF)
            }
            PcFiles.mac -> macAccent() ?: com.rigatoni534.pastaplayer.settings.AppSettings().seedColor
            else -> com.rigatoni534.pastaplayer.settings.AppSettings().seedColor
        }
    }

    private fun macAccent(): Int? = runCatching {
        val p = ProcessBuilder("defaults", "read", "-g", "AppleAccentColor").redirectErrorStream(true).start()
        val text = p.inputStream.bufferedReader().readText().trim()
        p.waitFor(2, TimeUnit.SECONDS)
        when (text.toIntOrNull()) {
            -1 -> 0xFF8E8E93.toInt() // Graphite
            0 -> 0xFFFF3B30.toInt()  // Red
            1 -> 0xFFFF9500.toInt()  // Orange
            2 -> 0xFFFFCC00.toInt()  // Yellow
            3 -> 0xFF34C759.toInt()  // Green
            4 -> 0xFF007AFF.toInt()  // Blue
            5 -> 0xFFAF52DE.toInt()  // Purple
            6 -> 0xFFFF2D55.toInt()  // Pink
            else -> null
        }
    }.getOrNull()
}
