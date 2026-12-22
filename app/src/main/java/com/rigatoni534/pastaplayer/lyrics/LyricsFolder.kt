package com.rigatoni534.pastaplayer.lyrics

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * `.lrc` files in a folder the user picked. Since Android 11 a music app can read songs but not the
 * other files beside them, so `song.lrc` next to `song.mp3` is invisible unless the user hands us
 * the folder (Android's folder picker gives lasting access to it, and everything inside).
 *
 * The folder is listed once (and again every few minutes, or when it changes), keeping every .lrc
 * file by a simplified name. A song's lyrics are the file named like the song's file, or like
 * "Artist - Title", or just the title; when several match, the one in a folder named like the song's
 * folder wins.
 */
object LyricsFolder {
    private class Entry(val uri: Uri, val parent: String)

    private var indexed: String? = null
    private var indexedAt = 0L
    private var index: Map<String, List<Entry>> = emptyMap()
    private const val Fresh = 5 * 60_000L

    /** The folder picker's starting point: the Music folder. */
    val musicFolder: Uri get() = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Music")

    /** Keeps access to [tree] after a restart (the picker's grant is otherwise only for now). */
    fun keep(context: Context, tree: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.onFailure { Log.w("Lyrics", "Couldn't keep access to $tree", it) }
        forget()
    }

    /** A name to show for the folder, like "Music/Lyrics". */
    fun label(tree: String): String = runCatching {
        DocumentsContract.getTreeDocumentId(Uri.parse(tree)).substringAfter(':').ifEmpty { "Phone storage" }
    }.getOrDefault("Chosen folder")

    @Synchronized
    fun forget() {
        indexed = null
        index = emptyMap()
    }

    /** Lyrics for the song at [song] (a MediaStore URI), from the folder [tree], or null. */
    fun find(context: Context, tree: String, song: Uri, title: String?, artist: String?): Lyrics? {
        val files = files(context, tree)
        if (files.isEmpty()) return null
        val (fileName, folder) = songFile(context, song)
        val names = listOfNotNull(
            fileName?.substringBeforeLast('.'),
            if (artist != null && title != null) "$artist - $title" else null,
            if (artist != null && title != null) "$title - $artist" else null,
            title,
        ).map(::simple).filter { it.isNotEmpty() }.distinct()
        for (n in names) {
            val matches = files[n] ?: continue
            val best = matches.firstOrNull { folder != null && simple(it.parent) == simple(folder) } ?: matches.first()
            val text = read(context, best.uri) ?: continue
            LrcParser.parse(text, LyricsSource.Folder)?.let { return it }
        }
        return null
    }

    @Synchronized
    private fun files(context: Context, tree: String): Map<String, List<Entry>> {
        val now = System.currentTimeMillis()
        if (indexed == tree && now - indexedAt < Fresh) return index
        val treeUri = Uri.parse(tree)
        val out = HashMap<String, MutableList<Entry>>()
        val started = System.currentTimeMillis()
        try {
            walk(context, treeUri, DocumentsContract.getTreeDocumentId(treeUri), "", 0, out)
        } catch (e: Exception) {
            Log.w("Lyrics", "Couldn't list the lyrics folder", e)
        }
        Log.d("Lyrics", "Lyrics folder: ${out.values.sumOf { it.size }} files in ${System.currentTimeMillis() - started} ms")
        index = out
        indexed = tree
        indexedAt = now
        return out
    }

    private fun walk(context: Context, tree: Uri, docId: String, name: String, depth: Int, out: HashMap<String, MutableList<Entry>>) {
        if (depth > 8) return
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val dirs = ArrayList<Pair<String, String>>()
        context.contentResolver.query(children, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val display = c.getString(1) ?: continue
                if (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (!display.startsWith(".")) dirs += id to display
                } else if (display.endsWith(".lrc", ignoreCase = true)) {
                    out.getOrPut(simple(display.substringBeforeLast('.'))) { ArrayList() } +=
                        Entry(DocumentsContract.buildDocumentUriUsingTree(tree, id), name)
                }
            }
        }
        for ((id, display) in dirs) walk(context, tree, id, display, depth + 1, out)
    }

    /** The song's file name and the name of the folder it's in. */
    @Suppress("DEPRECATION")
    private fun songFile(context: Context, song: Uri): Pair<String?, String?> {
        val cols = if (Build.VERSION.SDK_INT >= 29) {
            arrayOf(MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.RELATIVE_PATH)
        } else {
            arrayOf(MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.DATA)
        }
        return runCatching {
            context.contentResolver.query(song, cols, null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use null to null
                val path = c.getString(1).orEmpty().trimEnd('/')
                val folder = if (Build.VERSION.SDK_INT >= 29) path.substringAfterLast('/') else path.substringBeforeLast('/').substringAfterLast('/')
                c.getString(0) to folder.ifEmpty { null }
            }
        }.getOrNull() ?: (null to null)
    }

    private fun read(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let(::decode)
    }.getOrNull()

    /** Lowercase letters and digits only, so "01 - Song Title.lrc" and "01. song title" meet. */
    fun simple(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }
}

/**
 * Text from a lyrics file in whatever it was saved as: UTF-8 (with or without a BOM), UTF-16 with a
 * BOM, or, failing those, the old Windows encoding many lyrics tools still write.
 */
fun decode(bytes: ByteArray): String {
    fun bom(vararg b: Int) = bytes.size >= b.size && b.indices.all { bytes[it] == b[it].toByte() }
    return when {
        bom(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        bom(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        bom(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        else -> try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            String(bytes, Charset.forName("windows-1252"))
        }
    }
}
