package com.rigatoni534.pastaplayer.playback

import androidx.media3.exoplayer.source.ShuffleOrder
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayOrderTest {
    private fun ShuffleOrder.all(): List<Int> = generateSequence(firstIndex.takeIf { it >= 0 }) { i -> getNextIndex(i).takeIf { it >= 0 } }.toList()

    @Test fun playsEverySongFromTheFirst() {
        for (start in listOf(0, 57, 119)) {
            val o = PlayOrder.startingWith(0, 3).cloneAndSet(120, start)
            assertEquals(start, o.firstIndex)
            assertEquals((0 until 120).toList(), o.all().sorted())
            assertEquals(o.all().reversed(), generateSequence(o.lastIndex) { i -> o.getPreviousIndex(i).takeIf { it >= 0 } }.toList())
        }
        assertEquals(emptyList(), PlayOrder.startingWith(-1, 0).all())
    }

    @Test fun keepsSongsWhereTheyWereAsked() {
        val o = PlayOrder.startingWith(4, 10)
        val before = o.all()
        // "Play next": put in the list where the next song is.
        val next = before[1]
        val played = o.cloneAndInsert(next, 1).all()
        assertEquals(next, played[1])
        assertEquals(before, (played - next).map { if (it > next) it - 1 else it })
        // "Add to queue".
        assertEquals(before + 10, o.cloneAndInsert(10, 1).all())
        // Taken out: the rest stay in order.
        assertEquals(before.filter { it != 6 }.map { if (it > 6) it - 1 else it }, o.cloneAndRemove(6, 7).all())
        // Moved in the list: the same songs still play in the same order.
        val names = "abcdefghij".toList()
        val moved = names.toMutableList().apply { add(7, removeAt(2)) }
        assertEquals(before.map { names[it] }, o.cloneAndMove(2, 3, 7).all().map { moved[it] })
    }
}
