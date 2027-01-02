package com.rigatoni534.pastaplayer.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.ui.motionDamping
import com.rigatoni534.pastaplayer.ui.motionStiffness
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Everything new, away from how it came. */
private val Changed = AppSettings(
    layouts = mapOf(ScreenId.Home to "L1:cover,1,N", ScreenId.NowPlaying to "L1:a,0,L"),
    tabs = DefaultTabs.reversed().map { it.copy(on = it.tab != AppTab.More) },
    startTab = AppTab.Library,
    playerButtons = DefaultButtons.reversed().map { it.copy(on = it.button != PlayerButton.Share) },
    playerButtonSize = 1.3f, playerButtonShape = ButtonShape.Cookie,
    coverSwipe = GestureAction.None, coverDoubleTap = GestureAction.Favorite, coverHold = GestureAction.UpNext,
    roundness = 0f, motion = 2f, vibration = 1f,
    vibrateButtons = false, vibrateLongPress = false, vibrateSliders = false, vibrateLyrics = true,
    lyricsAlign = LyricsAlign.Center, lyricsSpacing = 1.4f, lyricsFont = "Lexend", lyricsWeight = 500,
    lyricsWordStyle = LyricsWordStyle.Bounce, lyricsSungColor = 0, lyricsUpcomingColor = -1, lyricsBackingColor = 5,
    libraryView = LibraryView.Grid, libraryColumns = 4, libraryDensity = LibraryDensity.Roomy,
    rowShows = emptySet(), swipeRight = SwipeAction.Queue, swipeLeft = SwipeAction.Delete,
    favoriteShuffle = true, suggestions = false, rarer = false, setupDone = true, feedback = false, feedbackAskedAt = 5L,
)

class CustomizingTest {
    @get:Rule val folder = TemporaryFolder()
    private fun data() = PreferenceDataStoreFactory.create { File(folder.root, "${UUID.randomUUID()}.preferences_pb") }

    @Test fun everythingIsKept() = runBlocking {
        val file = data()
        SettingsStore(file).update { Changed }
        assertEquals(Changed, SettingsStore(file).flow.first())
    }

    @Test fun someStayOnTheirDevice() = runBlocking {
        val a = SettingsStore(data())
        val b = SettingsStore(data())
        a.update(100) { Changed }
        assertTrue(b.merge(a.synced()))
        val d = AppSettings()
        assertEquals(
            Changed.copy(
                layouts = d.layouts, tabs = d.tabs, startTab = d.startTab, vibration = d.vibration, vibrateButtons = d.vibrateButtons,
                vibrateLongPress = d.vibrateLongPress, vibrateSliders = d.vibrateSliders, vibrateLyrics = d.vibrateLyrics, setupDone = false, feedbackAskedAt = 0L,
            ),
            b.flow.first(),
        )
        // Unsetting travels too.
        a.update(200) { it.copy(lyricsFont = null, lyricsWeight = null, lyricsSungColor = null) }
        assertTrue(b.merge(a.synced()))
        val after = b.flow.first()
        assertNull(after.lyricsFont)
        assertNull(after.lyricsWeight)
        assertNull(after.lyricsSungColor)
    }

    @Test fun ordersArePutRight() = runBlocking {
        val file = data()
        file.edit {
            it[stringPreferencesKey("tabs")] = "More,Nonsense,-Settings,-Home,More"
            it[stringPreferencesKey("player_buttons")] = "-Play,Next"
            it[floatPreferencesKey("roundness")] = 99f
            it[floatPreferencesKey("motion")] = Float.NaN
        }
        val s = SettingsStore(file).flow.first()
        assertEquals(AppTab.entries.size, s.tabs.size)
        assertEquals(listOf(AppTab.More, AppTab.Settings), s.shownTabs.filter { it == AppTab.More || it == AppTab.Settings })
        assertFalse(AppTab.Home in s.shownTabs)
        assertEquals(AppTab.More, s.openTab)
        assertTrue(s.shows(PlayerButton.Play))
        assertEquals(PlayerButton.entries.size, s.playerButtons.size)
        assertEquals(2f, s.roundness)
        assertEquals(1f, s.motion)
        assertEquals(listOf(AppTab.Home, AppTab.Library, AppTab.Settings, AppTab.More), AppSettings().shownTabs)
    }

    @Test fun aNewInstallNeedsSettingUp() = runBlocking {
        val file = data()
        val store = SettingsStore(file)
        store.settle()
        assertFalse(store.flow.first().setupDone)
        // Updated before the setup was finished: it still needs it.
        assertFalse(SettingsStore(file) { true }.flow.first().setupDone)
    }

    @Test fun anUpdateDoesNot() = runBlocking {
        val store = SettingsStore(data()) { true }
        assertTrue(store.flow.first().setupDone)
        store.settle()
        store.update { it.copy(amoled = true) }
        assertTrue(store.flow.first().setupDone)
        // Something stored by an earlier version is enough by itself.
        val old = data().also { d -> d.edit { it[booleanPreferencesKey("amoled")] = true } }
        assertTrue(SettingsStore(old).flow.first().setupDone)
    }

    @Test fun syncingDuringSetupDoesNotSkipIt() = runBlocking {
        val other = SettingsStore(data())
        other.update { it.copy(amoled = true, setupDone = true) }
        val new = SettingsStore(data())
        assertTrue(new.merge(other.synced()))
        assertFalse(new.flow.first().setupDone)
    }

    @Test fun motionLeavesTheDesignAlone() {
        assertEquals(0.6f, motionDamping(0.6f, 1f))
        assertEquals(380f, motionStiffness(380f, 1f))
        assertEquals(1f, motionDamping(0.6f, 0f))
        assertTrue(motionDamping(0.6f, 2f) < 0.6f)
    }
}
