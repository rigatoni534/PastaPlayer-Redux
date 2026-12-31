package com.rigatoni534.pastaplayer.player

import com.rigatoni534.pastaplayer.settings.ButtonChoice
import com.rigatoni534.pastaplayer.settings.DefaultButtons
import com.rigatoni534.pastaplayer.settings.GestureAction
import com.rigatoni534.pastaplayer.settings.PlayerButton
import com.rigatoni534.pastaplayer.settings.PlayerButton.Equalizer
import com.rigatoni534.pastaplayer.settings.PlayerButton.Favorite
import com.rigatoni534.pastaplayer.settings.PlayerButton.Next
import com.rigatoni534.pastaplayer.settings.PlayerButton.Output
import com.rigatoni534.pastaplayer.settings.PlayerButton.Play
import com.rigatoni534.pastaplayer.settings.PlayerButton.Previous
import com.rigatoni534.pastaplayer.settings.PlayerButton.Repeat
import com.rigatoni534.pastaplayer.settings.PlayerButton.Share
import com.rigatoni534.pastaplayer.settings.PlayerButton.Shuffle
import com.rigatoni534.pastaplayer.settings.PlayerButton.SleepTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLogicTest {
    private fun kinds(blocks: List<com.rigatoni534.pastaplayer.layout.Block>) = blocks.map { it.kind }

    @Test fun asDesignedEverythingIsUnderTheCover() {
        val (above, below) = panes(DefaultPlayer)
        assertEquals(emptyList<String>(), kinds(above))
        assertEquals(listOf("lyric", "title", "seek", "buttons", "controls", "volume"), kinds(below))
    }

    @Test fun blocksBeforeTheCoverGoAboveIt() {
        val top = PlayerStarts.first { it.name == "Controls up top" }.layout!!
        assertEquals(listOf("title", "controls", "seek", "buttons"), kinds(panes(top).first))
        assertEquals(emptyList<String>(), kinds(panes(top, merged = true).first))
        assertTrue("title" in kinds(panes(top, merged = true).second))
    }

    private val parts = listOf(Part("title", 64f), Part("seek", 92f), Part("controls", 88f, 64f), Part("volume", 64f), Part("details", 44f))

    @Test fun whatFitsIsLeftAlone() = assertEquals(Fit(), fitBlocks(parts, 400f))

    @Test fun tooTallSqueezesThenDropsTheSpareOnes() {
        assertEquals(Fit(compact = true), fitBlocks(parts, 330f))
        assertEquals(Fit(compact = true, dropped = setOf("details")), fitBlocks(parts, 300f))
        assertEquals(Fit(compact = true, dropped = setOf("details", "volume")), fitBlocks(parts, 230f))
    }

    @Test fun theControlsAreNeverDropped() {
        val fit = fitBlocks(parts, 100f)
        assertTrue(fit.scroll)
        assertTrue("controls" !in fit.dropped && "seek" !in fit.dropped && "title" !in fit.dropped)
    }

    @Test fun buttonsThatDontFitMakeRoomForTheMenu() {
        assertEquals(4, visibleButtons(4, 212f, 47f))
        assertEquals(2, visibleButtons(6, 150f, 47f))
        assertEquals(0, visibleButtons(3, 40f, 47f))
        assertEquals(0, visibleButtons(0, 400f, 47f))
    }

    @Test fun theSmallButtonsKeepTheirDesignedOrderUntilMoved() {
        assertEquals(listOf(SleepTimer, Output, Favorite, Share), rowButtons(DefaultButtons))
        val moved = listOf(ButtonChoice(Share), ButtonChoice(Favorite), ButtonChoice(SleepTimer), ButtonChoice(Equalizer, on = false))
        assertEquals(listOf(Share, Favorite, SleepTimer), rowButtons(moved))
    }

    @Test fun withoutATitleShuffleAndRepeatJoinTheRow() =
        assertEquals(listOf(Shuffle, SleepTimer, Output, Favorite, Share, Repeat), rowButtons(DefaultButtons, modes = true))

    @Test fun playIsAlwaysThere() {
        assertEquals(listOf(Previous, Play, Next), controlButtons(DefaultButtons))
        assertEquals(listOf(Next, Play), controlButtons(listOf(ButtonChoice(Next), ButtonChoice(Play, on = false), ButtonChoice(Previous, on = false))))
        assertEquals(listOf(Play), controlButtons(emptyList()))
    }

    @Test fun shuffleAndRepeatKeepTheirOrderAroundTheTitle() {
        assertEquals(Shuffle to Repeat, modeSides(DefaultButtons))
        assertEquals(Repeat to Shuffle, modeSides(listOf(ButtonChoice(Repeat), ButtonChoice(Shuffle))))
        assertEquals(null to Repeat, modeSides(listOf(ButtonChoice(Shuffle, on = false), ButtonChoice(Repeat))))
    }

    @Test fun swipingSkipsAsItAlwaysHas() {
        assertEquals(CoverAct.Next, swiped(GestureAction.Skip, -100f, 90f))
        assertEquals(CoverAct.Previous, swiped(GestureAction.Skip, 100f, 90f))
        assertNull(swiped(GestureAction.Skip, 50f, 90f))
        assertNull(swiped(GestureAction.None, 500f, 90f))
        assertEquals(CoverAct.Favorite, swiped(GestureAction.Favorite, 100f, 90f))
    }

    @Test fun everyActionDoesSomethingButNothing() {
        for (action in GestureAction.entries) assertEquals(action.name, action == GestureAction.None, tapped(action) == null)
        assertEquals(CoverAct.Next, tapped(GestureAction.Skip))
    }

    @Test fun everyButtonIsSomewhere() {
        val placed = controlButtons(DefaultButtons) + rowButtons(DefaultButtons.map { it.copy(on = true) }, modes = true) +
            PlayerButton.Lyrics + PlayerButton.Queue
        assertEquals(PlayerButton.entries.toSet(), placed.toSet())
    }
}
