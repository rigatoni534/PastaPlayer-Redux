package com.rigatoni534.pastaplayer.lyrics

import android.content.Context
import android.net.Uri
import com.rigatoni534.pastaplayer.PcFiles
import com.rigatoni534.pastaplayer.music.MusicSource
import java.io.File

/**
 * `.lrc` files in a folder the user picked, matched to songs by name just like on the phone. (Ones
 * right beside their song are found without this.)
 */
object LyricsFolder {
    private class Entry(val uri: File, val parent: String)

    private var indexed: String? = null
    private var indexedAt = 0L
    private var index: Map<String, List<Entry>> = emptyMap()
    private const val Fresh = 5 * 60_000L

    val musicFolder: Uri get() = Uri.fromFile(PcFiles.music)

    fun keep(@Suppress("UNUSED_PARAMETER") context: Context, @Suppress("UNUSED_PARAMETER") tree: Uri) = forget()

    fun label(tree: String): String = Uri.parse(tree).file?.path ?: "Chosen folder"

    @Synchronized
    fun forget() {
        indexed = null
        index = emptyMap()
    }

    /** Lyrics for the song at [song] from the folder [tree], or null. */
    fun find(@Suppress("UNUSED_PARAMETER") context: Context, tree: String, song: Uri, title: String?, artist: String?): Lyrics? {
        val files = files(tree)
        if (files.isEmpty()) return null
        val (fileName, folder) = songFile(song)
        val names = listOfNotNull(
            fileName?.substringBeforeLast('.'),
            if (artist != null && title != null) "$artist - $title" else null,
            if (artist != null && title != null) "$title - $artist" else null,
            title,
        ).map(::simple).filter { it.isNotEmpty() }.distinct()
        for (n in names) {
            val matches = files[n] ?: continue
            val best = matches.firstOrNull { folder != null && simple(it.parent) == simple(folder) } ?: matches.first()
            val text = read(best.uri) ?: continue
            LrcParser.parse(text, LyricsSource.Folder)?.let { return it }
        }
        return null
    }

    @Synchronized
    private fun files(tree: String): Map<String, List<Entry>> {
        val now = System.currentTimeMillis()
        if (indexed == tree && now - indexedAt < Fresh) return index
        index = Uri.parse(tree).file?.walkTopDown()?.maxDepth(8)?.onEnter { !it.name.startsWith(".") }
            ?.filter { it.extension.equals("lrc", true) && it.isFile }
            ?.map { Entry(it, it.parentFile.name) }?.groupBy { simple(it.uri.nameWithoutExtension) }.orEmpty()
        indexed = tree
        indexedAt = now
        return index
    }

    private fun songFile(song: Uri): Pair<String?, String?> = MusicSource.file(song).let { it?.name to it?.parentFile?.name }

    private fun read(file: File): String? = runCatching { decode(file.readBytes()) }.getOrNull()

    /** Lowercase letters and digits only, so "01 - Song Title.lrc" and "01. song title" meet. */
    fun simple(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }
}
