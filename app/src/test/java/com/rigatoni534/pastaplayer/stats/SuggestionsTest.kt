package com.rigatoni534.pastaplayer.stats

import com.rigatoni534.pastaplayer.music.SongKey
import kotlin.test.Test
import kotlin.test.assertEquals

class SuggestionsTest {
    private val now = 1_000_000_000_000L
    private val day = 24 * 60 * 60_000L

    private fun song(title: String) = SongKey(title, "Someone", "", 0)
    private fun heard(title: String, ago: Int, skipped: Boolean = false, picked: Boolean = false) =
        Heard(title, "Someone", now - ago * day, played = !skipped, skipped = skipped, picked = picked)
    private fun skips(title: String, n: Int, from: Int = 1) = List(n) { heard(title, from + it, skipped = true) }
    private fun picks(title: String, n: Int) = List(n) { heard(title, 1 + it, picked = true) }

    private fun suggest(
        history: List<Heard>,
        favorites: List<SongKey> = emptyList(),
        less: List<SongKey> = emptyList(),
        keptSkips: List<SongKey> = emptyList(),
        notFavorites: List<SongKey> = emptyList(),
    ) = SuggestionRules.suggest(history, now, favorites, less, keptSkips, notFavorites).map { it.song.title to it.kind }

    @Test fun skippedALotLately() {
        assertEquals(listOf("A" to SuggestionKind.HearLess), suggest(skips("A", 4)))
        assertEquals(emptyList(), suggest(skips("A", 3)))
        // Long ago doesn't count.
        assertEquals(emptyList(), suggest(skips("A", 8, from = 70)))
        // Mostly listened to, only now and then passed over.
        assertEquals(emptyList(), suggest(skips("A", 4) + List(4) { heard("A", 10 + it) }))
        // Come round on it: only the last ten count.
        assertEquals(emptyList(), suggest(skips("A", 6, from = 20) + List(8) { heard("A", 1 + it) }))
    }

    @Test fun pickedALot() {
        assertEquals(listOf("B" to SuggestionKind.Favorite), suggest(picks("B", 5)))
        assertEquals(emptyList(), suggest(picks("B", 4)))
        // Just coming round isn't picking.
        assertEquals(emptyList(), suggest(List(20) { heard("B", it + 1) }))
        assertEquals(emptyList(), suggest(picks("B", 5), favorites = listOf(song("B"))))
    }

    @Test fun neverNags() {
        assertEquals(emptyList(), suggest(skips("A", 5), keptSkips = listOf(song("A"))))
        assertEquals(emptyList(), suggest(skips("A", 5), less = listOf(song("A"))))
        assertEquals(emptyList(), suggest(skips("A", 5), favorites = listOf(song("A"))))
        assertEquals(emptyList(), suggest(picks("B", 6), notFavorites = listOf(song("B"))))
        // Turned down one way, it can still come up the other.
        assertEquals(listOf("B" to SuggestionKind.Favorite), suggest(picks("B", 6), keptSkips = listOf(song("B"))))
    }

    @Test fun onlyAFewAndOnlyWhatsHere() {
        val history = (1..5).flatMap { skips("S$it", 4 + it) } + (1..5).flatMap { picks("P$it", 5 + it) }
        assertEquals(listOf("P5" to SuggestionKind.Favorite, "S5" to SuggestionKind.HearLess, "P4" to SuggestionKind.Favorite), suggest(history))
        val here = SuggestionRules.suggest(history, now, emptyList(), emptyList(), emptyList(), emptyList(), here = { it.title == "S1" })
        assertEquals(listOf("S1"), here.map { it.song.title })
    }
}
