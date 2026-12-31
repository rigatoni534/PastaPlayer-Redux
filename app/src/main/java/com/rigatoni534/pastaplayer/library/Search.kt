package com.rigatoni534.pastaplayer.library

import java.text.Normalizer
import java.util.Locale

/*
 * How the library's search matches and ranks: parts of words, any order, and no minding accents or capitals.
 */

private val Marks = Regex("\\p{Mn}+")

/** [text] as search sees it: small letters, no accents, no apostrophes ("Beyoncé" is "beyonce", "Don't" is "dont"). */
internal fun fold(text: String): String {
    val lower = text.lowercase(Locale.ROOT)
    // Most titles are plain English: nothing to take apart.
    val plain = if (lower.all { it.code < 128 }) lower else Normalizer.normalize(lower, Normalizer.Form.NFD).replace(Marks, "")
    return buildString(plain.length) {
        for (c in plain) when (c) {
            '\'', '’', '‘' -> Unit
            'ø' -> append('o')
            'ł' -> append('l')
            'đ' -> append('d')
            'ß' -> append("ss")
            'æ' -> append("ae")
            'œ' -> append("oe")
            else -> append(c)
        }
    }
}

/** Something to search: [title] counts for more than the [others] (its artist, its album). All folded. */
internal class Searchable<T>(val item: T, val title: String, val others: List<String> = emptyList())

internal fun <T> searchable(item: T, title: String, vararg others: String) = Searchable(item, fold(title), others.map(::fold))

/** What was typed, folded and split into words. */
internal fun searchWords(query: String): List<String> = fold(query).split(' ').filter { it.isNotEmpty() }

private fun startsAWord(text: String, word: String): Boolean {
    var at = text.indexOf(word)
    while (at >= 0) {
        if (at == 0 || !text[at - 1].isLetterOrDigit()) return true
        at = text.indexOf(word, at + 1)
    }
    return false
}

/** How well [words] fit: 0 if one of them is nowhere in it. */
internal fun matchScore(words: List<String>, title: String, others: List<String>): Int {
    if (words.isEmpty()) return 0
    var score = 0
    for (w in words) {
        score += when {
            title.startsWith(w) -> 60
            startsAWord(title, w) -> 45
            title.contains(w) -> 25
            others.any { startsAWord(it, w) } -> 15
            others.any { it.contains(w) } -> 8
            else -> return 0
        }
    }
    val whole = words.joinToString(" ")
    if (title == whole) score += 100 else if (title.startsWith(whole)) score += 50
    return score
}

/** Those of [all] that match, the best first; equally good ones stay in the order they came. */
internal fun <T> search(all: List<Searchable<T>>, words: List<String>): List<T> {
    if (words.isEmpty()) return emptyList()
    val found = ArrayList<Pair<Int, T>>()
    for (s in all) {
        val score = matchScore(words, s.title, s.others)
        if (score > 0) found.add(score to s.item)
    }
    return found.sortedByDescending { it.first }.map { it.second }
}

/** How many searches are remembered. */
internal const val RecentSearches = 8

/** [recent] with [query] first. One that's only a shorter or longer start of it (typed on the way) is replaced. */
internal fun addRecent(recent: List<String>, query: String): List<String> {
    val q = query.trim().replace('\n', ' ')
    if (q.length < 2) return recent
    val folded = fold(q)
    return (listOf(q) + recent.filterNot { val r = fold(it); r.startsWith(folded) || folded.startsWith(r) }).take(RecentSearches)
}
