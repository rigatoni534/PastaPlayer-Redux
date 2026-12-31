package com.rigatoni534.pastaplayer.setup

import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.AppTab
import com.rigatoni534.pastaplayer.settings.CoverShape
import com.rigatoni534.pastaplayer.settings.DefaultButtons
import com.rigatoni534.pastaplayer.settings.DefaultTabs
import com.rigatoni534.pastaplayer.settings.PlayerButton
import com.rigatoni534.pastaplayer.settings.ThemeMode
import com.rigatoni534.pastaplayer.settings.ThemePresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupFlowTest {
    private val fresh = AppSettings()

    @Test
    fun `a new phone or PC sees it, a TV never does`() {
        assertTrue(SetupFlow.shows(isTv = false, setupDone = false, asked = false))
        assertFalse(SetupFlow.shows(isTv = false, setupDone = true, asked = false))
        assertTrue(SetupFlow.shows(isTv = false, setupDone = true, asked = true))
        assertFalse(SetupFlow.shows(isTv = true, setupDone = false, asked = true))
        assertTrue(SetupFlow.steps(isTv = true, restoring = false).isEmpty())
    }

    @Test
    fun `the steps come in order, and back retraces them`() {
        val steps = SetupFlow.steps(isTv = false, restoring = false)
        assertEquals(
            listOf(SetupStep.Welcome, SetupStep.Music, SetupStep.Look, SetupStep.Layout, SetupStep.Lyrics, SetupStep.Devices, SetupStep.Done),
            steps,
        )
        var at = steps.first()
        for (next in steps.drop(1)) {
            val from = at
            at = SetupFlow.next(steps, at)
            assertEquals(next, at)
            assertEquals(from, SetupFlow.back(steps, at))
        }
        assertNull(SetupFlow.back(steps, SetupStep.Welcome))
        assertEquals(SetupStep.Done, SetupFlow.next(steps, SetupStep.Done))
    }

    @Test
    fun `someone coming back pairs, finds their music and picks a layout`() {
        assertEquals(
            listOf(SetupStep.Welcome, SetupStep.Restore, SetupStep.Music, SetupStep.Layout, SetupStep.Done),
            SetupFlow.steps(isTv = false, restoring = true),
        )
    }

    @Test
    fun `skipping the welcome skips it all, and any other step just that one`() {
        val steps = SetupFlow.steps(isTv = false, restoring = false)
        assertEquals(SetupStep.Done, SetupFlow.skip(steps, SetupStep.Welcome))
        assertEquals(SetupStep.Layout, SetupFlow.skip(steps, SetupStep.Look))
    }

    @Test
    fun `picking colours, theme and look writes just those`() {
        val preset = ThemePresets.first { it.amoled }
        val picked = fresh.withSetupColors(preset)
        assertTrue(picked.hasSetupColors(preset))
        assertFalse(picked.hasSetupColors(null))
        assertEquals(ThemeMode.Dark, picked.themeMode)
        val back = picked.withSetupColors(null)
        assertTrue(back.hasSetupColors(null))
        assertFalse(back.amoled)
        assertEquals(fresh.copy(themeMode = ThemeMode.Light), fresh.withSetupTheme(ThemeMode.Light))
        for (look in SetupLook.entries) assertEquals(look, fresh.withSetupLook(look).setupLook)
        assertEquals(fresh, fresh.withSetupLook(SetupLook.Liquid).withSetupLook(SetupLook.Solid))
    }

    @Test
    fun `lyrics stay offline until asked, and finishing says it's done`() {
        assertFalse(fresh.lyricsOnline)
        assertEquals(fresh.copy(setupDone = true), fresh.withSetupDone())
    }

    @Test
    fun `the first starting style is the app as it comes`() {
        for ((screen, styles) in StartingStyles) {
            assertEquals(fresh, fresh.withStartStyle(screen, styles.first()))
            assertEquals(styles.first(), fresh.startStyle(screen))
        }
    }

    @Test
    fun `each starting style can be told apart and undone`() {
        for ((screen, styles) in StartingStyles) for (style in styles) {
            val picked = fresh.withStartStyle(screen, style)
            assertEquals(style, picked.startStyle(screen))
            assertEquals(fresh, picked.withStartStyle(screen, styles.first()))
        }
    }

    @Test
    fun `styles never lose Settings or Play, and one that's the user's own matches none`() {
        for (style in StartingStyles.getValue(ScreenId.Home)) assertTrue((style.tabs ?: DefaultTabs).any { it.tab == AppTab.Settings && it.on })
        for (style in StartingStyles.getValue(ScreenId.NowPlaying)) {
            val buttons = style.buttons ?: DefaultButtons
            assertTrue(buttons.any { it.button == PlayerButton.Play && it.on })
            assertEquals(PlayerButton.entries.size, buttons.size)
        }
        assertNull(fresh.copy(coverShape = CoverShape.Circle, playerButtons = DefaultButtons.reversed()).startStyle(ScreenId.NowPlaying))
    }
}
