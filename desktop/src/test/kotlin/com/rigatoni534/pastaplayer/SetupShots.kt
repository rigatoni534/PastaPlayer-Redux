package com.rigatoni534.pastaplayer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.lyrics.CarbonaraEar
import com.rigatoni534.pastaplayer.lyrics.LrcParser
import com.rigatoni534.pastaplayer.lyrics.Lyrics
import com.rigatoni534.pastaplayer.lyrics.LyricsSource
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.ThemeMode
import com.rigatoni534.pastaplayer.setup.LyricsStep
import com.rigatoni534.pastaplayer.setup.SetupPick
import com.rigatoni534.pastaplayer.setup.SingFinder
import com.rigatoni534.pastaplayer.ui.theme.PastaPlayerTheme
import kotlinx.coroutines.awaitCancellation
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

    // ---- The lyrics page, in each of its states ----

    /** Lines of our own for the pictures. */
    private val made = "Steam is rising off the stove|and every window starts to sing|salt the water, let it roll|twirl it slowly on the fork|stay a while, the night is warm|we can clean it up tomorrow"
        .split('|')

    /** [salt] makes them new to Carbonara-Sync, so that it has them to listen to again. */
    private fun timed(salt: Int): Lyrics =
        LrcParser.parse(made.mapIndexed { i, l -> "[00:%02d.%03d]%s".format(6 + i * 4, salt % 1000, l) }.joinToString("\n"), LyricsSource.Embedded)!!

    private fun plain(): Lyrics = LrcParser.parse(made.joinToString("\n"), LyricsSource.Embedded)!!

    /** The page on its own, with the room the setup's top and bottom bars take. */
    private fun page(width: Int, height: Int, density: Float, settings: AppSettings, finder: SingFinder) =
        Shots.Scene((width * density).toInt(), (height * density).toInt(), density) {
            PastaPlayerTheme(settings) {
                Surface(Modifier.fillMaxSize()) {
                    val wide = width > height
                    Box(Modifier.padding(start = if (wide) 40.dp else 16.dp, end = if (wide) 40.dp else 16.dp, top = 56.dp, bottom = 88.dp)) {
                        LyricsStep(wide, settings, {}, finder)
                    }
                }
            }
        }

    private val sizes = listOf(Triple("phone", 411 to 891, 2f), Triple("small", 360 to 640, 2f), Triple("pc", 1400 to 860, 1f))

    private fun looks() = listOf("light" to settings(false), "dark" to settings(true), "glass" to settings(true).copy(liquidGlass = true))

    @Test fun lyricsWaiting() {
        Shots.only()
        Shots.library()
        val states = listOf(
            "looking" to (settings(false) to SingFinder(read = { _, _, _ -> awaitCancellation() })),
            "asking" to (settings(false).copy(lyricsOnline = true) to SingFinder(read = { _, _, _ -> null }, ask = { _, _ -> awaitCancellation() })),
            "none-off" to (settings(false) to SingFinder(read = { _, _, _ -> null })),
            "none-found" to (settings(true).copy(lyricsOnline = true) to SingFinder(read = { _, _, _ -> null }, ask = { _, _ -> SetupPick.Answer.Unreachable })),
        )
        for ((name, state) in states) for ((size, dp, density) in sizes) page(dp.first, dp.second, density, state.first, state.second).use {
            it.frame(2_000)
            it.save("lyrics-$name-$size")
        }
    }

    @Test fun lyricsFound() {
        Shots.only()
        val song = Shots.library().songs.first()
        var salt = (System.currentTimeMillis() % 900).toInt()
        val id = PlayerController.itemOf(song).mediaId
        for ((look, settings) in looks()) for ((size, dp, density) in sizes) {
            val lyrics = timed(salt++)
            page(dp.first, dp.second, density, settings, SingFinder(read = { _, s, _ -> lyrics.takeIf { s.id == song.id } })).use {
                // Guessed times first, listening to the real song (silently), then the words where it heard them.
                it.frame(500)
                it.save("lyrics-listening-$size-$look")
                val until = System.currentTimeMillis() + 30_000
                while (CarbonaraEar.cached(id, lyrics) == null && System.currentTimeMillis() < until) it.frame(200)
                it.frame(1_800)
                it.save("lyrics-synced-$size-$look")
            }
        }
        // With listening off it's simply found.
        val lyrics = timed(salt)
        page(411, 891, 2f, settings(false).copy(lyricsListen = false), SingFinder(read = { _, s, _ -> lyrics.takeIf { s.id == song.id } })).use {
            it.frame(2_500)
            it.save("lyrics-found-phone")
        }
    }

    @Test fun lyricsPlain() {
        Shots.only()
        val songs = Shots.library().songs
        val long = songs.maxBy { it.title.length }
        val finder = SingFinder(read = { _, s, _ -> plain().takeIf { s.id == long.id } })
        for ((size, dp, density) in sizes) page(dp.first, dp.second, density, settings(false).copy(lyricsOnline = true), finder).use {
            it.frame(2_000)
            it.save("lyrics-plain-$size")
        }
    }
}
