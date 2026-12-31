package com.rigatoni534.pastaplayer.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.rigatoni534.pastaplayer.layout.escape
import com.rigatoni534.pastaplayer.layout.splitEscaped
import com.rigatoni534.pastaplayer.layout.unescape
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater

/** Turns settings into a preset's values and back; it stores nothing itself. */
private val codec = SettingsStore(object : DataStore<Preferences> {
    override val data: Flow<Preferences> = emptyFlow()
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = error("Nothing to store")
})

private const val Code = "PASTA1:"
private const val MaxCode = 32_000
private const val MaxBytes = 128_000
private const val MaxName = 60

/** A saved look and layout. [text] has a line per value: "name=value", or just the name for unset. */
data class Preset(val name: String, val text: String) {
    /** A code to share it as. */
    fun encode(): String {
        val bytes = (escape(name) + "\n" + text).toByteArray()
        val deflate = Deflater(Deflater.BEST_COMPRESSION)
        val out = ByteArrayOutputStream()
        try {
            deflate.setInput(bytes)
            deflate.finish()
            val part = ByteArray(1024)
            while (!deflate.finished()) out.write(part, 0, deflate.deflate(part))
        } finally {
            deflate.end()
        }
        return Code + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
    }

    companion object {
        /** The preset in a share code, with only what makes sense kept; null if it isn't one. Never throws. */
        fun decode(text: String): Preset? = runCatching {
            val code = text.trim()
            if (!code.startsWith(Code) || code.length > MaxCode) return null
            val packed = Base64.getUrlDecoder().decode(code.removePrefix(Code))
            val inflate = Inflater()
            val out = ByteArrayOutputStream()
            try {
                inflate.setInput(packed)
                val part = ByteArray(1024)
                while (!inflate.finished()) {
                    val n = inflate.inflate(part)
                    // Cut short, or too big to be a preset.
                    if (n == 0 && !inflate.finished() || out.size() + n > MaxBytes) return null
                    out.write(part, 0, n)
                }
            } finally {
                inflate.end()
            }
            val all = out.toByteArray().decodeToString()
            val name = unescape(all.substringBefore('\n')).trim().take(MaxName)
            val values = read(all.substringAfter('\n', ""))
            if (name.isEmpty() || values.isEmpty()) null else Preset(name, write(values))
        }.getOrNull()
    }
}

private fun write(values: Map<String, Any?>): String =
    values.entries.joinToString("\n") { (name, value) -> if (value == null) name else name + "=" + escape(value.toString()) }

private fun read(text: String): Map<String, Any?> = buildMap {
    for (line in text.split('\n')) {
        val name = line.substringBefore('=')
        if ('=' in line) codec.lookValue(name, unescape(line.substringAfter('=')))?.let { put(name, it) }
        else if (codec.lookOptional(name)) put(name, null)
    }
}

internal fun readPresets(text: String): List<Preset> = text.split('\n').mapNotNull { line ->
    val parts = splitEscaped(line, '\t')
    if (parts.size != 2 || parts[0].isEmpty()) null else Preset(unescape(parts[0]), unescape(parts[1]))
}

internal fun writePresets(presets: List<Preset>): String = presets.joinToString("\n") { escape(it.name) + "\t" + escape(it.text) }

/** The user's saved presets. */
object Presets {
    /** A preset of how [settings] look now. */
    fun of(name: String, settings: AppSettings): Preset = Preset(name.trim().take(MaxName), write(codec.look(settings)))

    /** [settings] with [preset]'s look. Folders, sound, lookups and the like stay as they are. */
    fun apply(preset: Preset, settings: AppSettings): AppSettings = codec.withLook(settings, read(preset.text))

    fun list(context: Context): Flow<List<Preset>> = list(SettingsRepository.store(context))

    /** Saves how the app looks now, over any preset of the same name. */
    suspend fun save(context: Context, name: String) = save(SettingsRepository.store(context), of(name, SettingsRepository.current(context)))

    /** Adds one from elsewhere (see [Preset.decode]), under another name if that one's taken. Returns it as saved. */
    suspend fun add(context: Context, preset: Preset): Preset = add(SettingsRepository.store(context), preset)

    suspend fun apply(context: Context, preset: Preset) = SettingsRepository.update(context) { apply(preset, it) }

    /** False if there's no such preset, or the new name is empty or taken. */
    suspend fun rename(context: Context, old: String, new: String): Boolean = rename(SettingsRepository.store(context), old, new)

    suspend fun delete(context: Context, name: String) = delete(SettingsRepository.store(context), name)

    internal fun list(store: SettingsStore): Flow<List<Preset>> = store.presets.map(::readPresets)

    internal suspend fun save(store: SettingsStore, preset: Preset) {
        if (preset.name.isEmpty()) return
        store.editPresets { text ->
            val all = readPresets(text)
            writePresets(if (all.any { it.name == preset.name }) all.map { if (it.name == preset.name) preset else it } else all + preset)
        }
    }

    internal suspend fun add(store: SettingsStore, preset: Preset): Preset {
        var added = preset
        store.editPresets { text ->
            val all = readPresets(text)
            var n = 2
            while (all.any { it.name == added.name }) added = preset.copy(name = "${preset.name} ${n++}")
            writePresets(all + added)
        }
        return added
    }

    internal suspend fun rename(store: SettingsStore, old: String, new: String): Boolean {
        val name = new.trim().take(MaxName)
        var done = false
        store.editPresets { text ->
            val all = readPresets(text)
            done = name.isNotEmpty() && all.any { it.name == old } && (name == old || all.none { it.name == name })
            if (done) writePresets(all.map { if (it.name == old) it.copy(name = name) else it }) else text
        }
        return done
    }

    internal suspend fun delete(store: SettingsStore, name: String) = store.editPresets { text -> writePresets(readPresets(text).filter { it.name != name }) }
}
