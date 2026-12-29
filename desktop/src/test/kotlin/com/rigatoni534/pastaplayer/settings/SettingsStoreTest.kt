package com.rigatoni534.pastaplayer.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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

class SettingsStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private fun data() = PreferenceDataStoreFactory.create { File(folder.root, "${UUID.randomUUID()}.preferences_pb") }

    @Test fun theEqualizerIsKeptButStaysOnItsDevice() = runBlocking {
        val a = SettingsStore(data())
        val b = SettingsStore(data())
        val mine = List(10) { it - 4.5f }
        a.update { it.copy(equalizer = true, eqGains = mine, eqOwn = mine) }
        assertEquals(AppSettings(equalizer = true, eqGains = mine, eqOwn = mine), a.flow.first())
        assertFalse(b.merge(a.synced()))
        assertEquals(AppSettings(), b.flow.first())
    }

    @Test fun theLastChangeWins() = runBlocking {
        val a = SettingsStore(data())
        val b = SettingsStore(data())
        // Nothing's been picked on either: nothing to say.
        assertFalse(b.merge(a.synced()))
        a.update(100) { it.copy(themeMode = ThemeMode.Dark, contrast = 0.5f, fontName = "Lexend", lyricsFolder = "content://here") }
        b.update(200) { it.copy(themeMode = ThemeMode.Light, snowfall = true) }
        assertTrue(b.merge(a.synced()))
        assertTrue(a.merge(b.synced()))
        val both = a.flow.first()
        assertEquals(ThemeMode.Light, both.themeMode)
        assertEquals(0.5f, both.contrast)
        assertEquals("Lexend", both.fontName)
        assertTrue(both.snowfall)
        // The folder stays on its own device.
        assertEquals("content://here", both.lyricsFolder)
        assertNull(b.flow.first().lyricsFolder)
        assertEquals(both.copy(lyricsFolder = null), b.flow.first())
        assertFalse(a.merge(b.synced()))
        assertFalse(b.merge(a.synced()))
        // Back to how it came is a change too.
        a.update(300) { it.copy(fontName = null, snowfall = false) }
        assertTrue(b.merge(a.synced()))
        assertNull(b.flow.first().fontName)
        assertFalse(b.flow.first().snowfall)
    }

    @Test fun whatWasPickedBeforeCounts() = runBlocking {
        val old = data().also { d -> d.edit { it[booleanPreferencesKey("liquid_glass")] = true } }
        val new = SettingsStore(data())
        assertTrue(new.merge(SettingsStore(old).synced()))
        assertTrue(new.flow.first().liquidGlass)
    }

    @Test fun nonsenseIsLeftOut() = runBlocking {
        val a = SettingsStore(data())
        assertFalse(a.merge(listOf(SyncedSetting("amoled", "yes", 9), SyncedSetting("no_such_thing", true, 9), SyncedSetting("contrast", null, 9), SyncedSetting("lyrics_folder", "x", 9))))
        assertEquals(AppSettings(), a.flow.first())
    }
}
