package com.rigatoni534.pastaplayer.music

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The ways music files list several artists in one tag. [id] is what's saved in settings. */
enum class ArtistSeparator(val id: Char, val label: String, internal val pattern: String) {
    /** Not the semicolon that ends an HTML entity some taggers leave behind ("Simon &amp; Garfunkel"). */
    Semicolon(';', "Semicolon  ;", """(?<!&[A-Za-z]{2,8})(?<!&#\d{2,5});"""),
    Slash('/', "Slash  /", """\s*/+\s*"""),
    Comma(',', "Comma  ,", """,\s+"""),
    Pipe('|', "Bar  |", """\s*\|+\s*"""),
}

/**
 * Artist tags, taken apart and written out for people: `A; B; C` is "A, B, and C". Only the
 * separators picked in settings split a tag (just the semicolon to start with), since the others
 * turn up inside real names; and the best-known names with punctuation in them are never split.
 */
object ArtistNames {
    const val DefaultSeparators = ";"

    /** The separators in use, as their ids (set from settings). Compose state. */
    var separators by mutableStateOf(DefaultSeparators)

    /** Real names that contain a separator. */
    private val whole = listOf(
        "Tyler, The Creator", "Earth, Wind & Fire", "Earth, Wind and Fire", "AC/DC", "Crosby, Stills, Nash & Young",
        "Crosby, Stills & Nash", "Emerson, Lake & Palmer", "Blood, Sweat & Tears", "Peter, Paul and Mary",
        "Peter, Paul & Mary", "Steins;Gate", "Now, Now", "Me First and the Gimme Gimmes", "10,000 Maniacs",
    ).filter { n -> n.any { it in ";/,|" } }

    /** ", The Something" and ", Jr." belong to the name before the comma. */
    private val belongsToName = Regex(""",\s+(?=(?:the\s|jr\b|sr\b|i{2,3}\b))""", RegexOption.IGNORE_CASE)

    /** The artists in a tag, in order, each once. A tag with nothing to split comes back whole. */
    fun parse(tag: String, separators: String = this.separators): List<String> {
        if (tag.isBlank()) return emptyList()
        // Protected bits are swapped for private-use characters while splitting, then put back.
        val kept = ArrayList<String>()
        var text = tag
        fun keep(s: String): String {
            kept += s
            return (0xE000 + kept.lastIndex).toChar().toString()
        }
        for (name in whole) text = text.replace(Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(name) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)) { keep(it.value) }
        text = text.replace(belongsToName) { keep(it.value) }
        // ID3v2.4 and Vorbis lists arrive joined by a null character: always a separator.
        val patterns = listOf("\u0000") + ArtistSeparator.entries.filter { it.id in separators }.map { it.pattern }
        val seen = HashSet<String>()
        return text.split(Regex(patterns.joinToString("|")))
            .map { part -> part.map { c -> if (c.code - 0xE000 in kept.indices) kept[c.code - 0xE000] else c.toString() }.joinToString("").trim() }
            .filter { it.isNotEmpty() && seen.add(it.lowercase()) }
            .ifEmpty { listOf(tag.trim()) }
    }

    /** "A", "A and B", or "A, B, and C". */
    fun join(names: List<String>): String = when (names.size) {
        0 -> ""
        1 -> names[0]
        2 -> "${names[0]} and ${names[1]}"
        else -> names.dropLast(1).joinToString(", ") + ", and " + names.last()
    }

    fun display(tag: String, separators: String = this.separators): String = join(parse(tag, separators))
}

/** The artist tag, written out for people. */
val Song.artistText: String get() = ArtistNames.display(artist)
val Album.artistText: String get() = ArtistNames.display(artist)
