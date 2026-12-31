package com.rigatoni534.pastaplayer.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvLayoutsTest {
    private val specs = TvNowPlaying.specs
    private val default = TvNowPlaying.default
    private fun spec(kind: String) = specs.first { it.kind == kind }
    private fun ScreenLayout.nudge(kind: String, way: Arrow) = nudge(kind, way, TvNowPlaying.Buttons, spec(kind))

    @Test fun theDefaultIsTheScreenAsItWas() {
        val fitted = default.fit(specs, default)
        assertEquals(default, fitted)
        assertEquals(listOf("move", "library", "devices", "home", "settings"), fitted.ordered(TvNowPlaying.Buttons))
        assertEquals(LeftSide, fitted.side(TvNowPlaying.Cover, LeftSide))
        assertEquals(RightSide, fitted.side(TvNowPlaying.Clock, RightSide))
        assertEquals(BlockSize.Normal, fitted.size(TvNowPlaying.Cover))
        assertTrue(fitted.shows(TvNowPlaying.Lyrics))
        assertFalse(fitted.shows(TvNowPlaying.Stats))
        val ready = TvReady.default.fit(TvReady.specs, TvReady.default)
        assertEquals(listOf("carry", "library", "devices", "settings"), ready.ordered(TvReady.Buttons))
        assertFalse(ready.shows(TvReady.Clock))
        assertEquals(RightSide, ready.side(TvReady.Stats, RightSide))
    }

    @Test fun aButtonGoesUpAndDownAmongTheButtonsOnly() {
        val moved = default.nudge(TvNowPlaying.Devices, Arrow.Up)
        assertEquals(listOf("move", "devices", "library", "home", "settings"), moved.ordered(TvNowPlaying.Buttons))
        // The ends stay put, and so does everything that isn't a button.
        assertEquals(default, default.nudge(TvNowPlaying.Move, Arrow.Up))
        assertEquals(default, default.nudge(TvNowPlaying.Settings, Arrow.Down))
        assertEquals(default, default.nudge(TvNowPlaying.Devices, Arrow.Left))
        assertEquals(default, default.nudge(TvNowPlaying.Lyrics, Arrow.Up))
    }

    @Test fun aSideIsKeptThroughStoring() {
        val moved = default.nudge(TvNowPlaying.Cover, Arrow.Right).nudge(TvNowPlaying.Clock, Arrow.Left)
        val read = readLayout(moved.write())!!.fit(specs, default)
        assertEquals(RightSide, read.side(TvNowPlaying.Cover, LeftSide))
        assertEquals(LeftSide, read.side(TvNowPlaying.Clock, RightSide))
        assertEquals(default.nudge(TvNowPlaying.Cover, Arrow.Up), default)
    }

    @Test fun theWayBackToSettingsCantBeHidden() {
        val off = TvReady.default.change(TvReady.Settings) { it.copy(on = false) }
        assertTrue(off.fit(TvReady.specs, TvReady.default).shows(TvReady.Settings))
    }
}
