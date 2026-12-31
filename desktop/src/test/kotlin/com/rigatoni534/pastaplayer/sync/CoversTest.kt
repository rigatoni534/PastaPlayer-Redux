package com.rigatoni534.pastaplayer.sync

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class CoversTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun waitingGetsLongerAndNeverStops() {
        assertEquals(1_000L, coverWait(1, false, true))
        assertEquals(4_000L, coverWait(3, false, true))
        assertEquals(30_000L, coverWait(50, false, true))
        assertEquals(60_000L, coverWait(1, false, false))
        assertEquals(5_000L, coverWait(1, true, true))
        assertEquals(300_000L, coverWait(9, true, true))
    }

    @Test fun aDeviceThatIsntAnsweringIsLeftAloneForAWhile() {
        var now = 0L
        val gate = CoverGate { now }
        gate.failed("phone")
        gate.failed("phone")
        assertTrue(gate.blocked("phone"))
        assertFalse(gate.blocked("pc"))
        now = 2_000
        assertFalse(gate.blocked("phone"))
        gate.failed("phone")
        now = 5_000
        assertTrue(gate.blocked("phone"))
        gate.worked("phone")
        assertFalse(gate.blocked("phone"))
    }

    @Test fun aCoverIsAskedForOnceThenComesFromDisk() = runBlocking {
        val covers = Covers(CoverCache(folder.newFolder()), CoverGate { 0L })
        var asked = 0
        val ask = { asked++; byteArrayOf(1, 2) }
        assertArrayEquals(byteArrayOf(1, 2), covers.get("phone", "phone-1", ask))
        assertArrayEquals(byteArrayOf(1, 2), covers.get("phone", "phone-1", ask))
        assertEquals(1, asked)
    }

    @Test fun nothingMoreIsSentWhileNothingAnswers() = runBlocking {
        val covers = Covers(CoverCache(folder.newFolder()), CoverGate { 0L })
        var asked = 0
        repeat(5) {
            try {
                covers.get("phone", "phone-$it") { asked++; throw IOException("Gone") }
                fail()
            } catch (_: IOException) {
            }
        }
        assertEquals(1, asked)
    }

    @Test fun theCacheStaysSmall() {
        val cache = CoverCache(folder.newFolder(), limit = 100)
        for (i in 1..10) {
            cache.put("c$i", ByteArray(20))
            Thread.sleep(20)
        }
        assertEquals(null, cache.get("c1"))
        assertEquals(20, cache.get("c10")!!.size)
    }
}
