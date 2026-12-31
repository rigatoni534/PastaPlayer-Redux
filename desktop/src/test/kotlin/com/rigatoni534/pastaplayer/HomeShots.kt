package com.rigatoni534.pastaplayer

import com.rigatoni534.pastaplayer.home.HomeLayout
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.layout.HalfWidth
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.layout.WidthOption
import com.rigatoni534.pastaplayer.layout.withLayout
import com.rigatoni534.pastaplayer.more.MoreScreen
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.ThemeMode
import com.rigatoni534.pastaplayer.stats.StatsScreen
import com.rigatoni534.pastaplayer.ui.theme.PastaPlayerTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.junit.Test

/** Home, More and the statistics, and their editors. */
class HomeShots {
    private val settings = AppSettings(setupDone = true, dynamicColor = false)

    /** Every look and size that isn't the default one. */
    private val edited = settings.withLayout(
        ScreenId.Home,
        HomeLayout.default.let { start ->
            var l = start.change("hero") { it.copy(size = BlockSize.Normal, options = mapOf("look" to "shape")) }
            l = l.change("greeting") { it.copy(on = true) }
            l = l.change("sleep") { it.copy(on = true, options = mapOf(WidthOption to HalfWidth)) }
            l = l.change("favorites") { it.copy(on = true, options = mapOf("look" to "list")) }
            l = l.change("recentPlayed") { it.copy(size = BlockSize.Large, options = mapOf("look" to "row")) }
            l = l.change("recentAdded") { it.copy(size = BlockSize.Normal, options = mapOf("look" to "grid")) }
            l = l.change("shuffle") { it.copy(options = emptyMap(), size = BlockSize.Large) }
            l.change("stats") { it.copy(options = emptyMap(), size = BlockSize.Large) }
        },
    )

    /** A picture from the top, and one a screen further down. */
    private fun take(name: String, settings: AppSettings, wide: Boolean = false) {
        (if (wide) Shots.pc(settings) else Shots.phone(settings)).use {
            it.frame(1_800)
            it.save(name)
        }
        (if (wide) Shots.app(settings, 1400, 2400, 1f) else Shots.app(settings, 411, 2400, 2f)).use {
            it.frame(1_800)
            it.save("$name-whole")
        }
    }

    @Test fun home() {
        Shots.only()
        // Nothing on first: once a song's put on, there's no taking it off.
        take("home-idle", settings)
        take("home-idle-dark", settings.copy(themeMode = ThemeMode.Dark))
        Shots.song()
        take("home", settings)
        take("home-dark", settings.copy(themeMode = ThemeMode.Dark))
        take("home-glass", settings.copy(liquidGlass = true))
        take("home-edited", edited)
        take("home-wide", settings, wide = true)
        take("home-wide-dark-edited", edited.copy(themeMode = ThemeMode.Dark), wide = true)
    }

    @Test fun editor() {
        Shots.only()
        Shots.song()
        for ((name, s) in listOf("editor" to settings, "editor-glass" to settings.copy(liquidGlass = true))) Shots.phone(s).use {
            it.frame(1_500)
            // The pencil, at the top right.
            it.tap(766f, 64f)
            it.frame(1_000)
            it.save(name)
        }
        Shots.pc(settings).use {
            it.frame(1_500)
            it.tap(1348f, 32f)
            it.frame(1_000)
            it.save("editor-wide")
        }
    }

    private fun page(name: String, settings: AppSettings, height: Int = 891, content: @Composable () -> Unit) {
        Shots.Scene(822, height * 2, 2f) { PastaPlayerTheme(settings) { Surface(Modifier.fillMaxSize()) { content() } } }.use {
            it.frame(1_800)
            it.save(name)
        }
    }

    @Test fun moreAndStatistics() {
        Shots.only()
        Shots.library()
        page("more", settings) { MoreScreen(settings) {} }
        val halves = settings.withLayout(
            ScreenId.More,
            com.rigatoni534.pastaplayer.layout.readLayout("L1:about,1,S;updates,1,N;snow,1,N,width=half;rescan,1,N,width=half;stats,1,N,width=half;lyricsSync,1,N,width=half;library,1,N"),
        )
        page("more-tiles-dark", halves.copy(themeMode = ThemeMode.Dark), 1400) { MoreScreen(halves) {} }
        page("stats", settings, 2000) { StatsScreen(settings, {}, onBack = {}) }
        page("stats-dark", settings.copy(themeMode = ThemeMode.Dark)) { StatsScreen(settings, {}, onBack = {}) }
    }
}
