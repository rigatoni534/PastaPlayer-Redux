package com.rigatoni534.pastaplayer

import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.ThemeMode
import org.junit.Test

/** Pictures of every step of the first-time setup, phone and PC, light and dark. Nothing plays. */
class SetupShots {
    private val steps = listOf("welcome", "music", "look", "layout", "lyrics", "devices", "done")

    private fun settings(dark: Boolean) = AppSettings(dynamicColor = false, themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light)

    /** Goes through the steps with the Enter key, taking a picture of each once it's settled. */
    private fun walk(name: String, scene: Shots.Scene) {
        steps.forEachIndexed { i, step ->
            scene.frame(if (step == "done") 1_600 else 2_500)
            scene.save("$name-$i-$step")
            if (step != "done") scene.enter()
        }
    }

    private fun Shots.Scene.enter() {
        press(androidx.compose.ui.input.key.Key.Enter)
        frame(96)
    }

    @Test fun phone() {
        Shots.only()
        Shots.library()
        for (dark in listOf(false, true)) Shots.phone(settings(dark)).use { walk("phone-${if (dark) "dark" else "light"}", it) }
    }

    @Test fun pc() {
        Shots.only()
        Shots.library()
        for (dark in listOf(false, true)) Shots.pc(settings(dark)).use { walk("pc-${if (dark) "dark" else "light"}", it) }
    }

    @Test fun glass() {
        Shots.only()
        Shots.library()
        for ((look, settings) in listOf("frosted" to settings(true).copy(frostedGlass = true), "liquid" to settings(false).copy(liquidGlass = true))) {
            Shots.phone(settings).use {
                it.frame(1_000)
                it.enter()
                it.frame(1_500)
                it.enter()
                it.frame(2_500)
                it.save("phone-look-$look")
            }
        }
    }

    @Test fun moving() {
        Shots.only()
        Shots.library()
        Shots.phone(settings(true)).use {
            for (ms in listOf(250, 250, 300)) {
                it.frame(ms.toLong())
                it.save("moving-welcome-${ms}-${System.nanoTime() % 1000}")
            }
            it.enter()
            it.frame(350)
            it.save("moving-covers-flying")
            it.frame(400)
            it.save("moving-covers-settling")
        }
        Shots.pc(settings(false)).use {
            it.frame(600)
            repeat(steps.size - 1) { _ -> it.enter(); it.frame(900) }
            // The end: the setup opening up into Home.
            it.enter()
            it.frame(350)
            it.save("moving-reveal")
            it.frame(1_200)
            it.save("moving-home")
        }
    }

    @Test fun restore() {
        Shots.only()
        Shots.library()
        // "I've used PastaPlayer before" is under the name on the welcome.
        Shots.phone(settings(false)).use {
            it.frame(2_000)
            it.tap(411f, 1276f)
            it.frame(1_500)
            it.save("phone-restore")
        }
    }
}
