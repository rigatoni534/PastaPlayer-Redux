package com.rigatoni534.pastaplayer.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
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
class PlayOrder private constructor(private val order: IntArray) : ShuffleOrder {
    private val place = IntArray(order.size).also { for (i in order.indices) it[order[i]] = i }

    override fun getLength() = order.size
    override fun getNextIndex(index: Int) = order.getOrElse(place[index] + 1) { C.INDEX_UNSET }
    override fun getPreviousIndex(index: Int) = order.getOrElse(place[index] - 1) { C.INDEX_UNSET }
    override fun getFirstIndex() = order.firstOrNull() ?: C.INDEX_UNSET
    override fun getLastIndex() = order.lastOrNull() ?: C.INDEX_UNSET

    /** New songs go right before the one whose place in the list they take, or at the very end. */
    override fun cloneAndInsert(insertionIndex: Int, insertionCount: Int): ShuffleOrder {
        if (order.isEmpty()) return startingWith(C.INDEX_UNSET, insertionCount)
        val at = if (insertionIndex < order.size) place[insertionIndex] else order.size
        val moved = order.map { if (it >= insertionIndex) it + insertionCount else it }
        val new = List(insertionCount) { insertionIndex + it }
        return PlayOrder((moved.take(at) + new + moved.drop(at)).toIntArray())
    }

    /** A whole new queue. */
    override fun cloneAndSet(insertionCount: Int, startIndex: Int): ShuffleOrder = startingWith(startIndex, insertionCount)

    override fun cloneAndRemove(indexFrom: Int, indexToExclusive: Int): ShuffleOrder {
        val gone = indexToExclusive - indexFrom
        return PlayOrder(order.filter { it !in indexFrom until indexToExclusive }.map { if (it >= indexToExclusive) it - gone else it }.toIntArray())
    }

    /** Moving songs in the list doesn't change when they play. */
    override fun cloneAndMove(indexFrom: Int, indexToExclusive: Int, newIndexFrom: Int): ShuffleOrder {
        val list = order.indices.toMutableList()
        val taken = list.subList(indexFrom, indexToExclusive).toList()
        list.subList(indexFrom, indexToExclusive).clear()
        list.addAll(newIndexFrom.coerceAtMost(list.size), taken)
        val now = IntArray(order.size).also { for ((new, old) in list.withIndex()) it[old] = new }
        return PlayOrder(IntArray(order.size) { now[order[it]] })
    }

    override fun cloneAndClear(): ShuffleOrder = PlayOrder(IntArray(0))

    companion object {
        /** All [count] songs in a random order, with [first] in front. */
        fun startingWith(first: Int, count: Int): PlayOrder {
            val rest = (0 until count).filter { it != first }.shuffled(Random.Default)
            return PlayOrder((if (first in 0 until count) listOf(first) + rest else rest).toIntArray())
        }
    }
}

/** Has this player shuffle by [PlayOrder]. */
@OptIn(UnstableApi::class)
fun ExoPlayer.playInOrder() {
    setShuffleOrder(PlayOrder.startingWith(C.INDEX_UNSET, mediaItemCount))
    addListener(object : Player.Listener {
        // Switched on part way through a queue: from this song on, everything else.
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (shuffleModeEnabled && mediaItemCount > 0) setShuffleOrder(PlayOrder.startingWith(currentMediaItemIndex, mediaItemCount))
        }
    })
}
