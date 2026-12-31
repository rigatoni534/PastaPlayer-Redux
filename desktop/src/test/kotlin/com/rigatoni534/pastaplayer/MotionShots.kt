package com.rigatoni534.pastaplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.AppTab
import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.PlayPauseGlyph
import org.junit.Test

/** A few pictures on the way through each main transition, as designed and with Motion all the way down. */
class MotionShots {
    private val settings = AppSettings(setupDone = true, dynamicColor = false)

    /** Pictures at about 50, 130, 230 and 800 ms. */
    private fun Shots.Scene.during(name: String) {
        var at = 0
        for (ms in listOf(48, 80, 96, 576)) {
            frame(ms.toLong())
            at += ms
            save("motion-$name-$at")
        }
    }

    private fun each(tab: AppTab, steps: Shots.Scene.(suffix: String) -> Unit) {
        Shots.only()
        Shots.song()
        for ((suffix, motion) in listOf("" to 1f, "-calm" to 0f)) {
            Shots.phone(settings.copy(startTab = tab, motion = motion)).use {
                it.frame(1_500)
                it.steps(suffix)
            }
        }
    }

    @Test fun arriving() {
        Shots.only()
        Shots.song()
        for (tab in listOf(AppTab.Home, AppTab.Library)) {
            Shots.phone(settings.copy(startTab = tab)).use { it.during("arrive-${tab.name}") }
        }
    }

    @Test fun player() = each(AppTab.Library) { suffix ->
        // Left of the mini player's buttons, on the song's name: nothing there starts it playing.
        val next = checkNotNull(find("Next song"))
        click(next.x - 400f, next.y)
        during("player-open$suffix")
    }

    /** The turning button by itself: pressing the real one would make a sound. */
    @Test fun playPause() {
        Shots.only()
        for ((suffix, motion) in listOf("" to 1f, "-calm" to 0f)) {
            var playing by mutableStateOf(false)
            Shots.Scene(240, 240, 4f) {
                MaterialTheme {
                    CompositionLocalProvider(LocalMotion provides motion, LocalContentColor provides Color.Black) {
                        Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) { PlayPauseGlyph(playing, 48.dp) }
                    }
                }
            }.use {
                it.frame(300)
                Shots.ui { playing = true }
                it.during("play-pause$suffix")
            }
        }
    }

    @Test fun tabs() = each(AppTab.Home) { suffix ->
        clickOn(AppTab.Settings.label)
        during("tab$suffix")
    }

    @Test fun albumAndBack() = each(AppTab.Library) { suffix ->
        clickOn("Albums")
        frame(800)
        val titles = Shots.library().songs.map { it.album }.distinct().toTypedArray()
        clickOn(*titles, highest = true)
        during("album$suffix")
        clickOn("Back")
        during("album-back$suffix")
    }

    @Test fun layoutEditor() = each(AppTab.Home) { suffix ->
        clickOn("Edit layout")
        during("editor$suffix")
    }

    @Test fun search() = each(AppTab.Library) { suffix ->
        clickOn("Search your library")
        during("search$suffix")
    }

    @Test fun listAndGrid() = each(AppTab.Library) { suffix ->
        clickOn("Show as a grid", "Show as a list", "Grid view", "List view")
        during("grid$suffix")
    }
}
