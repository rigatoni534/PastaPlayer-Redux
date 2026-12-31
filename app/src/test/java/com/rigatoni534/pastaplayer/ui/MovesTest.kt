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
        CoverFlights.leave("album:1", tile, now = 1_000)
        assertNull(CoverFlights.take("album:2", now = 1_010))
        assertEquals(tile, CoverFlights.take("album:1", now = 1_010))
        assertNull(CoverFlights.take("album:1", now = 1_020))
        CoverFlights.leave("album:1", tile, now = 2_000)
        assertNull(CoverFlights.take("album:1", now = 3_000))
    }

    @Test fun aFlightRunsFromOneRectToTheOther() {
        val from = Rect(0f, 0f, 100f, 100f)
        val to = Rect(100f, 200f, 500f, 600f)
        assertEquals(from, flightRect(from, to, 0f))
        assertEquals(to, flightRect(from, to, 1f))
        assertEquals(Rect(50f, 100f, 300f, 350f), flightRect(from, to, 0.5f))
    }

    @Test fun aCoverWithNowhereToLandShrinksAboutItsMiddle() {
        val from = Rect(0f, 0f, 100f, 100f)
        val gone = goneRect(from)
        assertEquals(20f, gone.left, 0.001f)
        assertEquals(80f, gone.right, 0.001f)
        assertEquals(60f, gone.height, 0.001f)
        assertEquals(from.center.x, gone.center.x, 0.001f)
    }

    @Test fun playTurnsIntoPause() {
        val play = playPauseCorners(0f)
        val pause = playPauseCorners(1f)
        // The triangle's tip, and the right bar's far side.
        assertEquals(690f, play[10], 0.001f)
        assertEquals(480f, play[11], 0.001f)
        assertEquals(690f, pause[10], 0.001f)
        assertEquals(230f, pause[11], 0.001f)
    }

    @Test fun atZeroSpringsAreTooStiffToSee() {
        assertEquals(10_000f, motionStiffness(380f, 0f))
        assertEquals(380f, motionStiffness(380f, 1f))
    }
}
