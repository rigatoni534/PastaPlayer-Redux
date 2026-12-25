package com.rigatoni534.pastaplayer

import java.awt.Desktop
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
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) Desktop.getDesktop().browse(URI(url))
        else ProcessBuilder("xdg-open", url).start()
    }.isSuccess

    /** Closes the app. */
    var quit: () -> Unit = { kotlin.system.exitProcess(0) }

    fun chooseFolder(start: File?): File? {
        val chooser = JFileChooser((start ?: music).takeIf { it.isDirectory } ?: home).apply {
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            dialogTitle = "Choose a folder"
        }
        return if (chooser.showDialog(null, "Choose") == JFileChooser.APPROVE_OPTION) chooser.selectedFile?.takeIf { it.isDirectory } else null
    }
}

object PcColors {
    /** The accent colour picked in Windows (ARGB), or PastaPlayer's own where there isn't one. */
    val accent: Int by lazy {
        val abgr = if (PcFiles.windows) PcFiles.registry("HKCU\\Software\\Microsoft\\Windows\\DWM", "AccentColor") else null
        val v = abgr?.removePrefix("0x")?.toLongOrNull(16)?.toInt()
        if (v == null) com.rigatoni534.pastaplayer.settings.AppSettings().seedColor
        else (0xFF shl 24) or ((v and 0xFF) shl 16) or (v and 0xFF00) or ((v shr 16) and 0xFF)
    }
}
