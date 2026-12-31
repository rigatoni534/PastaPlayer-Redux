package com.rigatoni534.pastaplayer

import com.rigatoni534.pastaplayer.library.LibrarySearch
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.music.key
import com.rigatoni534.pastaplayer.playlists.Favorites
import com.rigatoni534.pastaplayer.playlists.Playlists
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.AppTab
import com.rigatoni534.pastaplayer.settings.DefaultRowParts
import com.rigatoni534.pastaplayer.settings.LibraryDensity
import com.rigatoni534.pastaplayer.settings.LibraryView
import com.rigatoni534.pastaplayer.settings.RowPart
import com.rigatoni534.pastaplayer.settings.SwipeAction
import com.rigatoni534.pastaplayer.settings.TabChoice
import com.rigatoni534.pastaplayer.settings.ThemeMode
import org.junit.Test

/** The Library, Favorites, Playlists and tab bars. */
class LibraryShots {
    private val base = AppSettings(setupDone = true, dynamicColor = false, themeMode = ThemeMode.Dark, startTab = AppTab.Library, snowfall = false)

    private fun tabs(vararg on: AppTab) = on.map { TabChoice(it) } + AppTab.entries.filter { it !in on }.map { TabChoice(it, false) }

    private fun prefs() = android.content.Context.app.getSharedPreferences("library", android.content.Context.MODE_PRIVATE)

    /** A phone and a PC picture of the app as [settings] has it; the Library starts on [section]. */
    private fun shot(name: String, settings: AppSettings, section: String? = null, search: String? = null, pc: Boolean = false) {
        // The library opens on the section it was left on.
        prefs().edit().putString("section", section ?: "Songs").apply()
        val scene = if (pc) Shots.pc(settings) else Shots.phone(settings)
        scene.use {
            it.frame(1_000)
            if (search != null) Shots.ui { LibrarySearch.ask(search) }
            it.frame(1_500)
            it.save(name)
        }
    }

    private fun favorite(count: Int) {
        val songs = Shots.library().songs
        Shots.ui { Favorites.setAll(android.content.Context.app, songs.take(count).map { it.key }, true) }
        Thread.sleep(800)
    }

    private fun clearFavorites() {
        val all: List<SongKey> = Favorites.songs
        Shots.ui { Favorites.setAll(android.content.Context.app, all, false) }
        Thread.sleep(800)
    }

    @Test fun library() {
        Shots.only()
        Shots.library()
        Shots.ui { prefs().edit().clear().apply() }
        for ((mode, theme) in listOf("dark" to ThemeMode.Dark, "light" to ThemeMode.Light)) {
            val s = base.copy(themeMode = theme)
            for (section in listOf("Songs", "Albums", "Artists", "Playlists", "Favorites")) shot("library-$mode-$section", s, section)
            shot("library-$mode-glass", s.copy(liquidGlass = true))
            shot("search-$mode", s, search = "a")
            shot("search-$mode-none", s, search = "qqqzzz")
            shot("pc-library-$mode", s, pc = true)
        }
        shot("search-pc", base, search = "a", pc = true)
        for (density in LibraryDensity.entries) shot("density-$density", base.copy(libraryDensity = density))
        val everything = base.copy(rowShows = DefaultRowParts + setOf(RowPart.Album, RowPart.Plays, RowPart.Favorite), swipeRight = SwipeAction.Queue, swipeLeft = SwipeAction.Delete)
        shot("rows-everything", everything)
        shot("rows-nothing", base.copy(rowShows = emptySet()))
        shot("grid-songs", base.copy(libraryView = LibraryView.Grid))
        shot("grid-songs-4", base.copy(libraryView = LibraryView.Grid, libraryColumns = 4, libraryDensity = LibraryDensity.Compact))
        shot("grid-artists", base.copy(libraryView = LibraryView.Grid), "Artists")
        shot("pc-grid-songs", base.copy(libraryView = LibraryView.Grid), pc = true)
    }

    @Test fun favoritesAndPlaylists() {
        Shots.only()
        Shots.library()
        clearFavorites()
        val fav = base.copy(startTab = AppTab.Favorites, tabs = tabs(AppTab.Home, AppTab.Favorites, AppTab.Playlists, AppTab.Settings))
        shot("favorites-empty", fav)
        favorite(12)
        shot("favorites-full", fav)
        shot("favorites-light", fav.copy(themeMode = ThemeMode.Light))
        shot("favorites-glass", fav.copy(liquidGlass = true))
        shot("favorites-pc", fav, pc = true)
        val some = Shots.library().songs.take(9).map { it.key }
        Shots.ui { Playlists.create(android.content.Context.app, "A playlist with a rather long name that has to be cut off somewhere", some) }
        Thread.sleep(800)
        shot("playlists", fav.copy(startTab = AppTab.Playlists))
        shot("playlists-pc", fav.copy(startTab = AppTab.Playlists), pc = true)
        clearFavorites()
    }

    @Test fun tabBars() {
        Shots.only()
        Shots.song()
        val sets = mapOf(
            2 to tabs(AppTab.Library, AppTab.Settings),
            4 to tabs(AppTab.Home, AppTab.Library, AppTab.Settings, AppTab.More),
            7 to tabs(*AppTab.entries.toTypedArray()),
        )
        for ((n, t) in sets) {
            shot("tabs-$n", base.copy(tabs = t))
            shot("tabs-$n-glass", base.copy(tabs = t, liquidGlass = true))
            shot("tabs-$n-usual-light", base.copy(tabs = t, glassTabBar = false, themeMode = ThemeMode.Light))
            shot("tabs-$n-pc", base.copy(tabs = t), pc = true)
        }
        shot("tabs-stats", base.copy(tabs = sets.getValue(7), startTab = AppTab.Stats))
    }
}
