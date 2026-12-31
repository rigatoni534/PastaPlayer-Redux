package com.rigatoni534.pastaplayer.library

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the library can be sorted by. [ascendingFirst]: the way round that makes sense to start with. */
internal enum class SortBy(val label: String, val ascendingFirst: Boolean) {
    Title("Title", true),
    Artist("Artist", true),
    Added("Recently added", false),
    Plays("Most played", false),
    Length("Length", false),
}

internal data class Sort(val by: SortBy, val ascending: Boolean = by.ascendingFirst) {
    /** Picking [by] from the menu: the same one again turns it around. */
    fun pick(by: SortBy): Sort = if (by == this.by) copy(ascending = !ascending) else Sort(by)

    fun write(): String = by.name + if (ascending) ":up" else ":down"

    companion object {
        fun read(text: String?, default: Sort = Sort(SortBy.Title)): Sort {
            val parts = text?.split(':') ?: return default
            val by = SortBy.entries.firstOrNull { it.name == parts[0] } ?: return default
            return Sort(by, if (parts.size > 1) parts[1] == "up" else by.ascendingFirst)
        }
    }
}

/** How to get each thing that's sorted on, from one entry. */
internal class SortKeys<T>(
    val artist: (T) -> String = { "" },
    val added: (T) -> Long = { 0L },
    val plays: (T) -> Int = { 0 },
    val length: (T) -> Long = { 0L },
)

/** "The Beatles" goes under B, "Édith" under E. */
internal fun sortName(text: String): String = fold(text).removePrefix("the ")

/**
 * [items], which come in title order, sorted as [sort] says. Entries that are level stay in title order,
 * whichever way round the rest goes.
 */
internal fun <T> sortItems(items: List<T>, sort: Sort, keys: SortKeys<T>): List<T> {
    if (sort.by == SortBy.Title) return if (sort.ascending) items else items.asReversed().toList()
    // Each key is worked out once, not at every comparison.
    fun <K : Comparable<K>> ordered(key: (T) -> K): List<T> {
        val keyed = items.map { key(it) to it }
        val order = compareBy<Pair<K, T>> { it.first }
        return keyed.sortedWith(if (sort.ascending) order else order.reversed()).map { it.second }
    }
    return when (sort.by) {
        SortBy.Title -> items
        SortBy.Artist -> ordered { sortName(keys.artist(it)) }
        SortBy.Added -> ordered { keys.added(it) }
        SortBy.Plays -> ordered { keys.plays(it) }
        SortBy.Length -> ordered { keys.length(it) }
    }
}

/** The letter something is filed under: "#" for numbers and signs. */
internal fun initial(text: String): String {
    val c = sortName(text).firstOrNull { !it.isWhitespace() } ?: return "#"
    return if (c.isLetter()) c.uppercaseChar().toString() else "#"
}

private val Month = DateTimeFormatter.ofPattern("MMM yyyy")

/** What the fast scroller says beside an entry, to show where in the sorting it is. */
internal fun <T> scrollLabel(item: T, sort: Sort, title: (T) -> String, keys: SortKeys<T>): String = when (sort.by) {
    SortBy.Title -> initial(title(item))
    SortBy.Artist -> initial(keys.artist(item))
    // Favorites are "added" in the order they were picked, not on a date: their place in it, then.
    SortBy.Added -> keys.added(item).let {
        if (it <= 0) "${1 - it}" else Month.withLocale(Locale.getDefault()).format(Instant.ofEpochSecond(it).atZone(ZoneId.systemDefault()))
    }
    SortBy.Plays -> keys.plays(item).let { if (it == 1) "1 play" else "$it plays" }
    SortBy.Length -> "${keys.length(item) / 60_000} min"
}

/** What a song's plays are counted under: the same song heard on another device counts too. */
internal fun playKey(title: String, artist: String): String = "$title\n$artist".lowercase(Locale.ROOT)
