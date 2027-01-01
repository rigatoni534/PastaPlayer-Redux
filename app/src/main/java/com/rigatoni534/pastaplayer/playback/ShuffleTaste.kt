package com.rigatoni534.pastaplayer.playback

import android.content.Context
import androidx.media3.common.Player
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.music.key
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.settings.SettingsRepository
import com.rigatoni534.pastaplayer.stats.HearLess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Songs by what they are, for asking quickly whether one's among them. */
class SongSet(songs: List<SongKey>) {
    private val byName = songs.groupBy { it.name }
    operator fun contains(song: SongKey) = byName[song.name]?.any { it.matches(song) } == true
}

/** What shuffle goes by: the two settings, the favorites and the songs to hear less. */
object ShuffleTaste {
    var favoriteShuffle = false
    var rarer = true

    /** Keeps up with the settings, for as long as [scope] lasts (the player's). */
    fun follow(context: Context, scope: CoroutineScope) {
        Favorites.load(context)
        HearLess.load(context)
        scope.launch {
            SettingsRepository.flow(context).collect {
                favoriteShuffle = it.favoriteShuffle
                rarer = it.rarer
            }
        }
    }

    private fun rare() = if (rarer) HearLess.less else emptyList()

    /** What to mind about each song in [player]'s queue; null when shuffle is just shuffle. */
    fun of(player: Player): List<ShuffleSong>? {
        val rare = rare()
        if (!favoriteShuffle && rare.isEmpty()) return null
        val songs = weighed(player.mediaItemCount) { i ->
            val item = player.getMediaItemAt(i)
            val m = item.mediaMetadata
            val tag = PlayerController.artistTag(item)
            SongKey(m.title?.toString().orEmpty(), tag, m.albumTitle?.toString().orEmpty(), m.durationMs ?: 0L)
        }
        return songs.takeIf { favoriteShuffle || songs.any { it.rare } }
    }

    private fun weighed(count: Int, key: (Int) -> SongKey): List<ShuffleSong> {
        val less = SongSet(rare())
        val liked = SongSet(if (favoriteShuffle) Favorites.songs else emptyList())
        return List(count) { i -> key(i).let { ShuffleSong(it in liked, it in less, ArtistNames.parse(it.artist).firstOrNull()?.lowercase().orEmpty()) } }
    }

    /** [songs] in a shuffled order, for a queue that's handed over already shuffled (the TV's). */
    fun <T> mix(songs: List<T>, key: (T) -> SongKey): List<T> {
        if (songs.isEmpty() || !favoriteShuffle && rare().isEmpty()) return songs.shuffled()
        val known = weighed(songs.size) { key(songs[it]) }
        val first = pick(known.map { if (it.rare) 1 else if (it.favorite) 20 else 10 })
        return weightedOrder(first, known, favoriteShuffle).map { songs[it] }
    }

    /** Where a shuffle of [songs] starts: anywhere, but favorites more readily and songs to hear less hardly ever. */
    fun start(songs: List<Song>): Int {
        val rare = rare()
        if (!favoriteShuffle && rare.isEmpty()) return songs.indices.random()
        val less = SongSet(rare)
        val liked = SongSet(if (favoriteShuffle) Favorites.songs else emptyList())
        return pick(songs.map { val k = it.key; if (k in less) 1 else if (k in liked) 20 else 10 })
    }

    /** An index, as likely as its weight. */
    internal fun pick(weights: List<Int>, random: Random = Random.Default): Int {
        var left = random.nextInt(weights.sum())
        return weights.indexOfFirst { left -= it; left < 0 }
    }
}
