package com.rigatoni534.pastaplayer.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlin.random.Random

/**
 * The order a shuffled queue plays in: the song it starts with comes first, then all the others.
 * (Media3's own order leaves that song wherever it lands, so everything shuffled in front of it
 * never plays.) Songs put in later go where they're asked to: "play next" really is next, and
 * "add to queue" is at the end.
 */
@OptIn(UnstableApi::class)
class PlayOrder private constructor(private val order: IntArray, private val queue: NewQueue = NewQueue()) : ShuffleOrder {
    private val place = IntArray(order.size).also { for (i in order.indices) it[order[i]] = i }

    override fun getLength() = order.size
    override fun getNextIndex(index: Int) = order.getOrElse(place[index] + 1) { C.INDEX_UNSET }
    override fun getPreviousIndex(index: Int) = order.getOrElse(place[index] - 1) { C.INDEX_UNSET }
    override fun getFirstIndex() = order.firstOrNull() ?: C.INDEX_UNSET
    override fun getLastIndex() = order.lastOrNull() ?: C.INDEX_UNSET

    /** New songs go right before the one whose place in the list they take, or at the very end. */
    override fun cloneAndInsert(insertionIndex: Int, insertionCount: Int): ShuffleOrder {
        if (order.isEmpty()) return cloneAndSet(insertionCount, C.INDEX_UNSET)
        val at = if (insertionIndex < order.size) place[insertionIndex] else order.size
        val moved = order.map { if (it >= insertionIndex) it + insertionCount else it }
        val new = List(insertionCount) { insertionIndex + it }
        return PlayOrder((moved.take(at) + new + moved.drop(at)).toIntArray(), queue)
    }

    /** A whole new queue. */
    override fun cloneAndSet(insertionCount: Int, startIndex: Int): ShuffleOrder {
        queue.unweighed = true
        return startingWith(startIndex, insertionCount, queue = queue)
    }

    override fun cloneAndRemove(indexFrom: Int, indexToExclusive: Int): ShuffleOrder {
        val gone = indexToExclusive - indexFrom
        return PlayOrder(order.filter { it !in indexFrom until indexToExclusive }.map { if (it >= indexToExclusive) it - gone else it }.toIntArray(), queue)
    }

    /** Moving songs in the list doesn't change when they play. */
    override fun cloneAndMove(indexFrom: Int, indexToExclusive: Int, newIndexFrom: Int): ShuffleOrder {
        val list = order.indices.toMutableList()
        val taken = list.subList(indexFrom, indexToExclusive).toList()
        list.subList(indexFrom, indexToExclusive).clear()
        list.addAll(newIndexFrom.coerceAtMost(list.size), taken)
        val now = IntArray(order.size).also { for ((new, old) in list.withIndex()) it[old] = new }
        return PlayOrder(IntArray(order.size) { now[order[it]] }, queue)
    }

    override fun cloneAndClear(): ShuffleOrder = PlayOrder(IntArray(0), queue)

    /** Shared by an order and everything made from it: set when a whole new queue comes in, which is when to [weigh] it. */
    class NewQueue { var unweighed = false }

    companion object {
        /** All [count] songs in a random order, with [first] in front. */
        fun startingWith(first: Int, count: Int, random: Random = Random.Default, queue: NewQueue = NewQueue()): PlayOrder {
            val rest = (0 until count).filter { it != first }.shuffled(random)
            return PlayOrder((if (first in 0 until count) listOf(first) + rest else rest).toIntArray(), queue)
        }

        /** Like [startingWith], minding what's known about each of the songs: see [weightedOrder]. */
        fun weighted(first: Int, songs: List<ShuffleSong>, favorites: Boolean, random: Random = Random.Default, queue: NewQueue = NewQueue()): PlayOrder =
            PlayOrder(weightedOrder(first, songs, favorites, random), queue)
    }
}

/** What shuffle minds about a song. */
data class ShuffleSong(val favorite: Boolean = false, val rare: Boolean = false, val artist: String = "")

/**
 * A shuffled order of [songs], [first] in front, each once. The ones to hear less of go last. With
 * [favorites], favorites also come sooner, evenly spaced between the others rather than in clumps,
 * and one artist doesn't follow itself where that can be helped. Without it, and with nothing rare,
 * this is [PlayOrder.startingWith]'s own order.
 */
fun weightedOrder(first: Int, songs: List<ShuffleSong>, favorites: Boolean, random: Random = Random.Default): IntArray {
    val (rare, usual) = (songs.indices).filter { it != first }.shuffled(random).partition { songs[it].rare }
    val order = ArrayList<Int>(songs.size)
    if (first in songs.indices) order += first
    val start = order.size
    if (!favorites) {
        order += usual
        order += rare
        return order.toIntArray()
    }
    val (liked, others) = usual.partition { songs[it].favorite }
    order += spread(liked, others, random)
    val rareFrom = order.size
    order += rare
    apart(order, songs, maxOf(start, 1), rareFrom)
    apart(order, songs, maxOf(rareFrom, 1), order.size)
    return order.toIntArray()
}

/**
 * [liked] dealt out among [others]: about 1.6 times as thick on the ground as their share would be,
 * so they're through sooner, with room between them that's never much less than the usual.
 */
private fun spread(liked: List<Int>, others: List<Int>, random: Random): List<Int> {
    val n = liked.size + others.size
    if (liked.isEmpty() || others.isEmpty()) return liked + others
    val share = liked.size.toDouble() / n
    val thick = minOf(share * 1.6, (1 + share) / 2)
    val at = BooleanArray(n)
    // Each gets a little play in where it lands, no more than keeps it clear of the next.
    for (k in liked.indices) at[((k + random.nextDouble() * (1 - thick) / 2) / thick).toInt().coerceAtMost(n - 1)] = true
    val a = liked.iterator()
    val b = others.iterator()
    return List(n) { i -> if (at[i] && a.hasNext() || !b.hasNext()) a.next() else b.next() }
}

/**
 * Trades places within [from] until [to] so an artist doesn't follow itself, a favorite for a favorite
 * and the rest for the rest where possible, so the spacing stays.
 */
private fun apart(order: MutableList<Int>, songs: List<ShuffleSong>, from: Int, to: Int) {
    fun artist(i: Int) = order.getOrNull(i)?.let { songs[it].artist }.orEmpty()
    fun same(a: String, b: String) = a.isNotEmpty() && a == b
    // Whether the song at [j] could stand at [i] (and the one at [i] at [j]) with no new pair.
    fun trade(i: Int, j: Int): Boolean {
        fun fits(artist: String, at: Int, other: Int) =
            !same(artist, if (at - 1 == other) artist(at) else artist(at - 1)) && !same(artist, if (at + 1 == other) artist(at) else artist(at + 1))
        return fits(artist(j), i, j) && fits(artist(i), j, i)
    }
    for (i in from until to) {
        if (!same(artist(i - 1), artist(i))) continue
        val liked = songs[order[i]].favorite
        // The nearest one after it, then before it, that can take its place.
        val near = (i + 1 until to).asSequence() + (i - 1 downTo from).asSequence()
        val j = near.firstOrNull { songs[order[it]].favorite == liked && trade(i, it) } ?: near.firstOrNull { trade(i, it) } ?: continue
        order[i] = order[j].also { order[j] = order[i] }
    }
}

/** Has this player shuffle by [PlayOrder]. */
@OptIn(UnstableApi::class)
fun ExoPlayer.playInOrder() {
    val queue = PlayOrder.NewQueue()
    setShuffleOrder(PlayOrder.startingWith(C.INDEX_UNSET, mediaItemCount, queue = queue))
    addListener(object : Player.Listener {
        /** Puts the songs in an order that minds favorites and what to hear less, if there's anything to mind. */
        fun weigh(first: Int): Boolean {
            val songs = ShuffleTaste.of(this@playInOrder) ?: return false
            setShuffleOrder(PlayOrder.weighted(first, songs, ShuffleTaste.favoriteShuffle, queue = queue))
            return true
        }

        // Switched on part way through a queue: from this song on, everything else.
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (shuffleModeEnabled && mediaItemCount > 0 && !weigh(currentMediaItemIndex)) {
                setShuffleOrder(PlayOrder.startingWith(currentMediaItemIndex, mediaItemCount, queue = queue))
            }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (!queue.unweighed) return
            queue.unweighed = false
            if (shuffleModeEnabled && mediaItemCount > 0) weigh(currentMediaItemIndex)
        }
    })
}
