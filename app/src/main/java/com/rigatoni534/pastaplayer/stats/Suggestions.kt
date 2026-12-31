package com.rigatoni534.pastaplayer.stats

import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.playback.SongSet

/** One time a song was on. */
data class Heard(val title: String, val artist: String, val atMs: Long, val played: Boolean, val skipped: Boolean, val picked: Boolean)

enum class SuggestionKind { HearLess, Favorite }

/** Something to offer about a song. It was skipped, or picked, [count] of the last [of] times. */
data class Suggestion(val song: SongKey, val kind: SuggestionKind, val count: Int, val of: Int)

/** What's worth suggesting from how songs have been listened to lately. */
object SuggestionRules {
    /** Only the last two months count: tastes move on. */
    const val WindowMs = 60L * 24 * 60 * 60_000
    /** Skipped: at least this often among its last [Last] listens, and most of them. */
    const val MinSkips = 4
    const val Last = 10
    /** Picked by hand (and heard) at least this often. */
    const val MinPicks = 5
    /** Never more than a few at a time. */
    const val AtOnce = 3

    /**
     * The strongest few, both kinds taking turns. [keptSkips] and [notFavorites] are the ones turned
     * down before, which never come back; [here] says which songs can be acted on.
     */
    fun suggest(
        history: List<Heard>,
        now: Long,
        favorites: List<SongKey>,
        less: List<SongKey>,
        keptSkips: List<SongKey>,
        notFavorites: List<SongKey>,
        here: (SongKey) -> Boolean = { true },
        limit: Int = AtOnce,
    ): List<Suggestion> {
        val liked = SongSet(favorites)
        val rare = SongSet(less)
        val kept = SongSet(keptSkips)
        val no = SongSet(notFavorites)
        val skipped = ArrayList<Suggestion>()
        val picked = ArrayList<Suggestion>()
        val recent = history.filter { it.atMs >= now - WindowMs && it.atMs <= now }
        for ((name, times) in recent.groupBy { it.title to it.artist }) {
            val song = SongKey(name.first, name.second, "", 0)
            if (song in liked || song in rare || !here(song)) continue
            // Ones that were neither heard nor passed over (a pause, the app closing) say nothing.
            val last = times.filter { it.played || it.skipped }.sortedBy { it.atMs }.takeLast(Last)
            val skips = last.count { it.skipped }
            if (skips >= MinSkips && skips * 5 >= last.size * 3) {
                if (song !in kept) skipped += Suggestion(song, SuggestionKind.HearLess, skips, last.size)
                continue
            }
            val picks = times.count { it.picked && it.played && !it.skipped }
            if (picks >= MinPicks && song !in no) picked += Suggestion(song, SuggestionKind.Favorite, picks, times.size)
        }
        val order = compareByDescending<Suggestion> { it.count }.thenBy { it.song.title }
        skipped.sortWith(order)
        picked.sortWith(order)
        return (0 until maxOf(skipped.size, picked.size)).flatMap { listOfNotNull(picked.getOrNull(it), skipped.getOrNull(it)) }.take(limit)
    }
}
