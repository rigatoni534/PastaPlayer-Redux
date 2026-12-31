package com.rigatoni534.pastaplayer.ui

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MovesTest {
    @Test fun calmMovesNothingAndAsDesignedIsUnchanged() {
        assertEquals(0f, travelAt(0f))
        assertEquals(1f, travelAt(1f))
        assertEquals(1f, travelAt(2f))
        assertEquals(0L, staggerDelay(4, 0f))
        assertEquals(160L, staggerDelay(4, 1f))
    }

    @Test fun aLongListDoesNotKeepWaiting() {
        assertEquals(400L, staggerDelay(10, 1f))
        assertEquals(400L, staggerDelay(500, 1f))
        assertEquals(0L, staggerDelay(-1, 1f))
    }

    @Test fun theHeldButtonGrowsAndItsNeighbourGivesWay() {
        assertEquals(1f, squeezeShare(0, -1, 1f))
        assertEquals(1.16f, squeezeShare(0, 0, 1f), 0.001f)
        assertEquals(0.92f, squeezeShare(1, 0, 1f), 0.001f)
        assertEquals(1f, squeezeShare(1, 0, 0f))
    }

    @Test fun aCoverFliesOnceAndOnlyRightAfterItWasLeft() {
        val tile = Rect(10f, 20f, 110f, 120f)
        CoverFlight.leave("album:1", tile, now = 1_000)
        assertNull(CoverFlight.take("album:2", now = 1_010))
        assertEquals(tile, CoverFlight.take("album:1", now = 1_010))
        assertNull(CoverFlight.take("album:1", now = 1_020))
        CoverFlight.leave("album:1", tile, now = 2_000)
        assertNull(CoverFlight.take("album:1", now = 3_000))
    }
}
