// Stand-ins for the bits of Android the shared code mentions, doing the same on a PC. Only what's used is here.
@file:Suppress("UNUSED_PARAMETER", "unused")

package android.content

import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.rigatoni534.pastaplayer.BuildConfig
import com.rigatoni534.pastaplayer.PcFiles
import com.rigatoni534.pastaplayer.music.MusicSource
import java.io.File
import java.io.InputStream
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap

/** The app itself. There's only one of it on a PC. */
open class Context {
    val applicationContext: Context get() = this
    val packageName get() = BuildConfig.APPLICATION_ID
    val filesDir: File get() = PcFiles.data
    val cacheDir: File get() = PcFiles.cache
    val contentResolver = ContentResolver()

    fun getSharedPreferences(name: String, mode: Int): SharedPreferences = stores.getOrPut(name) { SharedPreferences(File(PcFiles.data, "$name.properties")) }

    /** There are no such things here (motion sensors). */
    fun <T> getSystemService(service: Class<T>): T? = null

    /** The only screens outside the app are web pages. */
    fun startActivity(intent: Intent) {
        val url = intent.data?.toString()?.takeIf { it.startsWith("https://") || it.startsWith("http://") } ?: throw ActivityNotFoundException()
        if (!PcFiles.browse(url)) throw ActivityNotFoundException()
    }

    companion object {
        const val MODE_PRIVATE = 0
        private val stores = ConcurrentHashMap<String, SharedPreferences>()

        /** The app. */
        val app = Context()
    }
}

class ActivityNotFoundException : RuntimeException("Nothing opens this")

class ComponentName(context: Context, cls: Class<*>)

class Intent(val action: String, val data: Uri? = null) {
    fun addFlags(flags: Int) = this

    companion object {
        const val ACTION_VIEW = "view"
        const val FLAG_ACTIVITY_NEW_TASK = 1
        const val FLAG_GRANT_READ_URI_PERMISSION = 2
    }
}

/** Small settings of parts of the app, in a file each. */
class SharedPreferences(private val file: File) {
    private val values = Properties().apply { if (file.isFile) runCatching { file.inputStream().use(::load) } }

    @Synchronized fun getString(key: String, default: String?): String? = values.getProperty(key) ?: default
    fun getFloat(key: String, default: Float) = getString(key, null)?.toFloatOrNull() ?: default
    fun getInt(key: String, default: Int) = getString(key, null)?.toIntOrNull() ?: default
    fun getBoolean(key: String, default: Boolean) = getString(key, null)?.toBooleanStrictOrNull() ?: default
    fun edit() = Editor()

    @Synchronized private fun change(changes: List<(Properties) -> Unit>) {
        changes.forEach { it(values) }
        file.parentFile.mkdirs()
        // Written beside it first, so a crash halfway never leaves half a file.
        val part = File(file.path + ".part")
        runCatching {
            part.outputStream().use { values.store(it, null) }
            java.nio.file.Files.move(part.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
    }

    inner class Editor {
        private val changes = ArrayList<(Properties) -> Unit>()
        private fun put(key: String, value: Any?) = apply { changes += { p -> if (value == null) p.remove(key) else p.setProperty(key, value.toString()) } }
        fun putString(key: String, value: String?) = put(key, value)
        fun putFloat(key: String, value: Float) = put(key, value)
        fun putInt(key: String, value: Int) = put(key, value)
        fun putBoolean(key: String, value: Boolean) = put(key, value)
        fun remove(key: String) = put(key, null)
        fun clear() = apply { changes += { p -> p.clear() } }
        fun apply() = change(changes)
    }
}

/** Opens songs and covers by the same addresses the phone uses; [MusicSource] knows which file each one is. */
class ContentResolver {
    fun openFileDescriptor(uri: Uri, mode: String): ParcelFileDescriptor? = MusicSource.file(uri)?.let(::ParcelFileDescriptor)

    fun openInputStream(uri: Uri): InputStream? = MusicSource.picture(uri)?.inputStream() ?: MusicSource.file(uri)?.inputStream()

    /** The only thing the shared code asks about a song here is where its file is. */
    fun query(uri: Uri, columns: Array<String>, where: String?, args: Array<String>?, order: String?): Cursor? =
        MusicSource.file(uri)?.let { Cursor.of(listOf(listOf(it.path))) }

    fun releasePersistableUriPermission(uri: Uri, flags: Int) = Unit
}

class ContentValues {
    internal val values = LinkedHashMap<String, Any?>()
    fun put(key: String, value: Any?) { values[key] = value }
}

object ContentUris {
    fun withAppendedId(uri: Uri, id: Long): Uri = Uri.parse("$uri/$id")
}

/** What Android asks before deleting files another app made. Never needed here. */
class IntentSender private constructor()
