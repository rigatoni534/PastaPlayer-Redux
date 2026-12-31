package com.rigatoni534.pastaplayer.settings

import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsModelTest {
    private val phone = Here(Where.Phone)
    private val pc = Here(Where.Pc)
    private val tv = Here(Where.Tv)

    private val all = Catalog.values.flatten().flatMap { it.items }

    private val fields = AppSettings::class.java.declaredFields.filter { !Modifier.isStatic(it.modifiers) }.onEach { it.isAccessible = true }

    /** Which fields differ between the two. */
    private fun changed(a: AppSettings, b: AppSettings) = fields.filter { it.get(a) != it.get(b) }.map { it.name }.toSet()

    @Test fun idsAreUnique() {
        assertEquals(emptyList(), all.groupBy { it.id }.filter { it.value.size > 1 }.keys.toList())
    }

    @Test fun everyPageHasSomethingAndEveryItemIsOnADevice() {
        for (page in PageId.entries) assertTrue(Catalog.getValue(page).sumOf { it.items.size } > 0, page.name)
        for (item in all) assertTrue(item.on.isNotEmpty(), item.id)
    }

    @Test fun nothingIsLost() {
        val reachable = all.flatMap { it.keys }.toSet()
        val names = fields.map { it.name }.toSet()
        assertEquals(emptySet(), names - reachable - Elsewhere.keys, "Not on any page")
        assertEquals(emptySet(), reachable - names, "Not a setting")
    }

    @Test fun whatTheTvHadItStillHas() {
        val keys = pagesFor(AppSettings(), tv).flatMap { sectionsOf(it, AppSettings(), tv) }.flatMap { it.items }.flatMap { it.keys }.toSet()
        val had = listOf("tvCoverButtons", "tvFrost", "tvPlayerShapes", "layouts", "snowfall", "snowPile", "snowRate", "snowSpeed", "lyricsGlow", "lyricsBlur", "lyricsEffects", "equalizer", "eqGains")
        assertEquals(emptyList(), had.filter { it !in keys })
    }

    @Test fun controlsOnlyChangeWhatTheySayTheyDo() {
        // With things switched on, so the ones that hang on them have something to change.
        val starts = listOf(AppSettings(), AppSettings(liquidGlass = true, dynamicColor = false, snowfall = true), AppSettings(frostedGlass = true, libraryView = LibraryView.Grid))
        for (item in all) for (s in starts) {
            val after = when (val c = item.control) {
                is Control.Toggle -> listOf(c.set(s, !c.get(s)))
                is Control.Slide -> listOf(c.set(s, c.range.start), c.set(s, c.range.endInclusive))
                is Control.Choice -> c.names(s).indices.map { c.pick(s, it) }
                is Control.Many -> c.names.indices.map { c.flip(s, it) }
                is Control.Colour -> c.swatches.map { c.set(s, it) }
                else -> emptyList()
            }
            for (a in after) assertEquals(emptySet(), changed(s, a) - item.keys.toSet(), item.id)
        }
    }

    @Test fun aChoiceShowsWhatWasPicked() {
        val s = AppSettings(dynamicColor = false)
        for (item in all) {
            val c = item.control as? Control.Choice ?: continue
            for (i in c.names(s).indices) {
                val after = c.pick(s, i)
                assertEquals(c.names(s)[i], c.names(after).getOrNull(c.picked(after)), item.id)
            }
        }
    }

    @Test fun eachDeviceHasItsOwnPages() {
        val s = AppSettings()
        assertEquals(PageId.entries.toList(), pagesFor(s, phone))
        assertTrue(PageId.Connections in pagesFor(s, pc))
        assertTrue(PageId.Connections !in pagesFor(s, tv))
        assertTrue(PageId.Notifications !in pagesFor(s, tv))
        assertTrue(PageId.Snow !in pagesFor(s, tv.copy(season = false)))
    }

    @Test fun searchFindsByNameFirstAndOnlyWhatIsThere() {
        val s = AppSettings()
        assertEquals("look.font", findSettings("font", s, phone).first().item.id)
        assertEquals("notifications.strength", findSettings("vibration strength", s, phone).first().item.id)
        assertTrue(findSettings("haptics", s, phone).isNotEmpty())
        assertTrue(findSettings("haptics", s, pc).isEmpty())
        assertTrue(findSettings("zzzzqq", s, phone).isEmpty())
        assertTrue(findSettings("preview", s, phone).none { !it.item.findable })
        // Rainbow edges are only there with liquid glass on.
        assertTrue(findSettings("rainbow edges", s, phone).none { it.item.id == "glass.rainbow" })
        assertTrue(findSettings("rainbow edges", s.copy(liquidGlass = true), phone).any { it.item.id == "glass.rainbow" })
    }

    @Test fun aPresetCodeIsFoundAmongOtherWords() {
        val preset = Presets.of("Mine", AppSettings(roundness = 0.4f))
        assertEquals("Mine", presetIn("try this:\n  ${preset.encode()}  thanks")?.name)
        assertNull(presetIn("no code here"))
        assertNull(presetIn("PASTA1:abc"))
    }

    @Test fun builtInPresetsWorkAndLeaveTheUsersThingsAlone() {
        val mine = AppSettings(snowfall = true, tvFrost = false, startTab = AppTab.Library, swipeLeft = SwipeAction.Favorite, hqBlur = true)
        assertEquals(BuiltInPresets.all.size, BuiltInPresets.all.map { it.name }.toSet().size)
        for (preset in BuiltInPresets.all) {
            assertNotNull(Preset.decode(preset.encode()), preset.name)
            val after = Presets.apply(preset, mine)
            val touched = changed(mine, after)
            assertEquals(emptySet(), touched intersect setOf("snowfall", "tvFrost", "startTab", "swipeLeft", "hqBlur", "layouts", "tabs"), preset.name)
        }
    }
}
