package android.net

import java.io.File
import java.net.URI

/** An address, compared by how it's written. */
class Uri private constructor(private val text: String) {
    val path: String? get() = file?.path ?: text.substringAfter("://").substringAfter('/', "").let { "/$it" }
    val lastPathSegment: String? get() = text.substringAfterLast('/').ifEmpty { null }

    /** The file this is, if it's one. */
    val file: File? get() = if (text.startsWith("file:")) runCatching { File(URI(text)) }.getOrNull() else null

    override fun toString() = text
    override fun equals(other: Any?) = other is Uri && other.text == text
    override fun hashCode() = text.hashCode()

    companion object {
        fun parse(text: String) = Uri(text)
        fun fromFile(file: File) = Uri(file.toURI().toString())
        fun fromParts(scheme: String, part: String, @Suppress("UNUSED_PARAMETER") fragment: String?) = Uri("$scheme:$part")
    }
}
