package com.rigatoni534.pastaplayer.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.rigatoni534.pastaplayer.layout.ScreenId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Base64
import java.util.UUID
import java.util.zip.Deflater
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PresetsTest {
    @get:Rule val folder = TemporaryFolder()
    private fun data() = PreferenceDataStoreFactory.create { File(folder.root, "${UUID.randomUUID()}.preferences_pb") }

    private val look = AppSettings(
        themeMode = ThemeMode.Dark, fontName = "Lexend", amoled = true, roundness = 0.4f, motion = 1.7f,
        layouts = mapOf(ScreenId.Home to "L1:a,1,N,k=v\\;w"), startTab = AppTab.Library,
        lyricsSungColor = -256, rowShows = setOf(RowPart.Plays), swipeLeft = SwipeAction.Favorite,
        playerButtonShape = ButtonShape.Pill,
    )

    /** What's the user's own business. */
    private val private = AppSettings(
        lyricsFolder = "content://secret/folder", equalizer = true, eqGains = List(10) { 3f }, eqOwn = List(10) { 3f },
        lyricsOnline = true, lyricsListen = false, songNotices = true, coolNowPlaying = false, artistSeparators = "|",
        vibration = 1f, favoriteShuffle = true, suggestions = false, rarer = false, setupDone = true, feedback = false, feedbackAskedAt = 5L,
    )

    private fun code(payload: String): String {
        val deflate = Deflater()
        deflate.setInput(payload.toByteArray())
        deflate.finish()
        val out = ByteArray(payload.length * 2 + 1000)
        val n = deflate.deflate(out)
        return "PASTA1:" + Base64.getUrlEncoder().withoutPadding().encodeToString(out.copyOf(n))
    }

    @Test fun aCodeBringsTheLookBack() {
        val preset = Presets.of("Night\tand\nday", look)
        val back = Preset.decode(" " + preset.encode() + "\n")!!
        assertEquals(preset, back)
        assertEquals(look, Presets.apply(back, AppSettings()))
        // Unset things are part of the look: back to the usual.
        assertEquals(AppSettings(), Presets.apply(Presets.of("Plain", AppSettings()), look))
    }

    @Test fun privateThingsStayOut() {
        val preset = Presets.of("Mine", private)
        for (word in listOf("secret", "lyrics_folder", "equalizer", "eq_", "lyrics_online", "lyrics_listen", "song_notices", "cool_", "artist_", "vibrat", "favorite_shuffle", "suggestions", "rarer", "setup_done"))
            assertFalse(word in preset.text, word)
        assertEquals(private, Presets.apply(Presets.of("Plain", AppSettings()), private))
        // Nor can a made-up code put them there.
        val sly = Preset.decode(code("Sly\nlyrics_folder=x\nsetup_done=true\nlyrics_online=true\namoled=true"))!!
        assertEquals("amoled=true", sly.text)
        assertEquals(AppSettings(amoled = true), Presets.apply(Preset("x", "setup_done=true\nlyrics_online=true\namoled=true"), AppSettings()))
    }

    @Test fun rubbishIsNothing() {
        val good = Presets.of("Good", look).encode()
        for (bad in listOf("", "hello", "PASTA1:", "PASTA1:!!!", "PASTA1:abcd", good.dropLast(10), "PASTA2:" + good.drop(7), code("\namoled=true"), code("Empty"), code("Name\nnothing=1"), code("Big\n" + "a".repeat(200_000)), "PASTA1:" + "A".repeat(40_000)))
            assertNull(Preset.decode(bad), bad.take(40))
        val random = Random(1)
        repeat(500) { Preset.decode("PASTA1:" + Base64.getUrlEncoder().encodeToString(random.nextBytes(random.nextInt(200)))) }
        val odd = Preset.decode(code("Odd\namoled=perhaps\nroundness=NaN\nmotion=1e30\ncontrast=0.5\nseed_color=x\ntheme_mode=Purple"))!!
        val applied = Presets.apply(odd, AppSettings())
        assertEquals(AppSettings(contrast = 0.5f), applied)
    }

    @Test fun savingRenamingAndDeleting() = runBlocking {
        val store = SettingsStore(data())
        Presets.save(store, Presets.of("A", look))
        Presets.save(store, Presets.of("B", AppSettings()))
        Presets.save(store, Presets.of("A", AppSettings(amoled = true)))
        assertEquals("A 2", Presets.add(store, Presets.of("A", look)).name)
        assertEquals(listOf("A", "B", "A 2"), Presets.list(store).first().map { it.name })
        assertFalse(Presets.rename(store, "A", "B"))
        assertFalse(Presets.rename(store, "A", " "))
        assertTrue(Presets.rename(store, "A", "C"))
        Presets.delete(store, "B")
        val left = Presets.list(store).first()
        assertEquals(listOf("C", "A 2"), left.map { it.name })
        assertEquals(look, Presets.apply(left[1], AppSettings()))
        // They're not settings: nothing changes or syncs, and changing settings keeps them.
        assertEquals(AppSettings(), store.flow.first())
        store.update { it.copy(amoled = true) }
        assertEquals(2, Presets.list(store).first().size)
        assertTrue(store.synced().none { it.name == "presets" })
    }
}
