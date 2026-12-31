package com.rigatoni534.pastaplayer.playback

import androidx.media3.exoplayer.source.ShuffleOrder
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WeightedOrderTest {
    private fun ShuffleOrder.all(): List<Int> = generateSequence(firstIndex.takeIf { it >= 0 }) { i -> getNextIndex(i).takeIf { it >= 0 } }.toList()

    private fun plain(count: Int, first: Int, seed: Int) = (0 until count).filter { it != first }.shuffled(Random(seed)).let { if (first in 0 until count) listOf(first) + it else it }

    @Test fun withNothingToMindItsTheOrderItAlwaysWas() {
        for (seed in 0 until 20) {
            val songs = List(80) { ShuffleSong(artist = "a${it % 3}") }
            for (first in listOf(-1, 0, 41)) {
                val expected = plain(80, first, seed)
                assertEquals(expected, PlayOrder.startingWith(first, 80, Random(seed)).all())
                assertEquals(expected, weightedOrder(first, songs, favorites = false, random = Random(seed)).toList())
            }
        }
    }

    @Test fun favoritesComeSoonerAndSpreadOut() {
        val songs = List(200) { ShuffleSong(favorite = it % 10 == 3) }
        var early = 0
        for (seed in 0 until 40) {
            val order = weightedOrder(5, songs, favorites = true, random = Random(seed)).toList()
            assertEquals((0 until 200).toList(), order.sorted())
            assertEquals(5, order[0])
            val at = order.indices.filter { it > 0 && songs[order[it]].favorite }
            assertEquals(20, at.size)
            // Spaced out: never bunched, never a long wait while there are any left.
            assertTrue(at.zipWithNext().all { (a, b) -> b - a in 3..10 }, "$seed: $at")
            assertTrue(at.first() <= 10)
            early += at.count { it <= 100 }
        }
        // By chance about 10 of the 20 would be in the first half.
        assertTrue(early / 40 >= 14, "$early")
    }

    @Test fun theOnesToHearLessComeLast() {
        val songs = List(60) { ShuffleSong(favorite = it < 6, rare = it >= 50) }
        for (seed in 0 until 20) for (favorites in listOf(true, false)) {
            val order = weightedOrder(0, songs, favorites, Random(seed)).toList()
            assertEquals((0 until 60).toList(), order.sorted())
            assertEquals((50 until 60).toList(), order.takeLast(10).sorted())
        }
        // All of them favorites, or all rare: still every song once.
        for (one in listOf(ShuffleSong(favorite = true), ShuffleSong(rare = true))) {
            assertEquals((0 until 7).toList(), weightedOrder(2, List(7) { one }, true, Random(1)).sorted())
        }
        assertEquals(emptyList(), weightedOrder(-1, emptyList(), true, Random(1)).toList())
    }

    @Test fun anArtistDoesNotFollowItself() {
        val songs = List(40) { ShuffleSong(favorite = it % 7 == 0, artist = "artist ${it % 4}") }
        for (seed in 0 until 30) {
            val order = weightedOrder(3, songs, favorites = true, random = Random(seed)).toList()
            assertEquals((0 until 40).toList(), order.sorted())
            assertEquals(3, order[0])
            assertTrue(order.zipWithNext().none { (a, b) -> songs[a].artist == songs[b].artist }, "$seed: ${order.map { songs[it].artist }}")
        }
        // Where it can't be helped, everything still plays.
        val one = List(12) { ShuffleSong(artist = "only") }
        assertEquals((0 until 12).toList(), weightedOrder(0, one, true, Random(2)).sorted())
    }

    @Test fun insertsAndRemovesStillWork() {
        val songs = List(30) { ShuffleSong(favorite = it % 3 == 0) }
        val order = PlayOrder.weighted(4, songs, favorites = true, random = Random(9))
        val before = order.all()
        val next = before[1]
        assertEquals(next, order.cloneAndInsert(next, 1).all()[1])
        assertEquals(before + 30, order.cloneAndInsert(30, 1).all())
        assertEquals(before.filter { it != 6 }.map { if (it > 6) it - 1 else it }, order.cloneAndRemove(6, 7).all())
    }

    @Test fun aNewQueueSaysSo() {
        val queue = PlayOrder.NewQueue()
        val order = PlayOrder.startingWith(-1, 0, queue = queue)
        val new = order.cloneAndClear().cloneAndSet(10, 2)
        assertTrue(queue.unweighed)
        queue.unweighed = false
        // Adding and taking out isn't a new queue.
        new.cloneAndInsert(3, 1).cloneAndRemove(0, 1)
        assertTrue(!queue.unweighed)
    }

    @Test fun startsByWeight() {
        val random = Random(3)
        val times = IntArray(3)
        repeat(3_100) { times[ShuffleTaste.pick(listOf(20, 10, 1), random)]++ }
        assertTrue(times[0] > times[1] * 3 / 2 && times[2] < times[1] / 4, times.toList().toString())
    }
}
