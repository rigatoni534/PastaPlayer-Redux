package com.rigatoni534.pastaplayer

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.Here
import com.rigatoni534.pastaplayer.settings.PageId
import com.rigatoni534.pastaplayer.settings.Presets
import com.rigatoni534.pastaplayer.settings.SettingsPageScaffold
import com.rigatoni534.pastaplayer.settings.SettingsScreen
import com.rigatoni534.pastaplayer.settings.ThemeMode
import com.rigatoni534.pastaplayer.settings.Where
import com.rigatoni534.pastaplayer.settings.findSettings
import com.rigatoni534.pastaplayer.settings.pagesFor
import com.rigatoni534.pastaplayer.settings.searchResults
import com.rigatoni534.pastaplayer.settings.settingsItems
import com.rigatoni534.pastaplayer.ui.theme.PastaPlayerTheme
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** Every settings page as a phone and a PC have it, the search, and the presets. */
class SettingsShots {
    private val settings = AppSettings(setupDone = true, dynamicColor = false)

    private fun take(name: String, settings: AppSettings, width: Int = 822, height: Int = 4800, density: Float = 2f, content: @Composable () -> Unit) {
        Shots.Scene(width, height, density) { PastaPlayerTheme(settings) { Surface(Modifier.fillMaxSize()) { content() } } }.use {
            it.frame(1_800)
            it.save(name)
        }
    }

    private fun page(name: String, page: PageId, where: Where, settings: AppSettings = this.settings) {
        val pc = where == Where.Pc
        take(name, settings, if (pc) 1000 else 822, if (pc) 2400 else 4800, if (pc) 1f else 2f) {
            SettingsPageScaffold(page.title, onBack = {}) { settingsItems(page, settings, {}, Here(where), {}) }
        }
    }

    @Test fun pages() {
        Shots.only()
        for (where in listOf(Where.Phone, Where.Pc)) {
            for (p in pagesFor(settings, Here(where))) page("settings-${where.name.lowercase()}-${p.name.lowercase()}", p, where)
        }
        page("settings-phone-glass-liquid", PageId.Glass, Where.Phone, settings.copy(liquidGlass = true))
        page("settings-phone-glass-frosted", PageId.Glass, Where.Phone, settings.copy(frostedGlass = true))
        page("settings-phone-look-dark", PageId.Look, Where.Phone, settings.copy(themeMode = ThemeMode.Dark))
    }

    @Test fun homeAndSearch() {
        Shots.only()
        Shots.phone(settings).use {
            it.frame(1_500)
            it.save("settings-app-phone-start")
        }
        take("settings-home-phone", settings, height = 1782) { SettingsScreen(settings) {} }
        take("settings-home-pc", settings, 1400, 860, 1f) { SettingsScreen(settings) {} }
        take("settings-search", settings, height = 1782) {
            LazyColumn { searchResults(findSettings("color", settings, Here(Where.Phone)), "color") {} }
        }
        take("settings-search-nothing", settings, height = 900) {
            LazyColumn { searchResults(emptyList(), "zzzz") {} }
        }
        // Coming from the search, the item is scrolled to and picked out.
        take("settings-search-found", settings, height = 1782) {
            SettingsPageScaffold("Lyrics", onBack = {}, found = "lyrics.wordStyle") { settingsItems(PageId.Lyrics, settings, {}, Here(Where.Phone), {}) }
        }
    }

    @Test fun presets() {
        Shots.only()
        runBlocking {
            Presets.save(Context.app, "Evenings")
            Presets.save(Context.app, "A much longer name for a preset than fits")
        }
        page("settings-presets-phone", PageId.Presets, Where.Phone)
        page("settings-presets-pc-dark", PageId.Presets, Where.Pc, settings.copy(themeMode = ThemeMode.Dark))
        runBlocking {
            Presets.delete(Context.app, "Evenings")
            Presets.delete(Context.app, "A much longer name for a preset than fits")
        }
    }
}
