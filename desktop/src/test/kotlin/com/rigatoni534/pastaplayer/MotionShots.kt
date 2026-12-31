package com.rigatoni534.pastaplayer

import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.AppTab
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

    @Test fun player() = each(AppTab.Home) { suffix ->
        click(300f, 1640f)
        during("player-open$suffix")
    }

    @Test fun tabs() = each(AppTab.Home) { suffix ->
        // The last tab of the bar.
        click(740f, 1730f)
        during("tab$suffix")
    }

    @Test fun album() = each(AppTab.Library) { suffix ->
        save("motion-library$suffix")
        // The first cover of "Recently added".
        click(160f, 760f)
        during("album$suffix")
    }

    @Test fun layoutEditor() = each(AppTab.Home) { suffix ->
        // The edit button in the title bar.
        click(760f, 90f)
        during("editor$suffix")
    }
}
