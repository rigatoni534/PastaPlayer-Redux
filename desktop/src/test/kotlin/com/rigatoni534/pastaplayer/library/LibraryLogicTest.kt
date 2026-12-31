package com.rigatoni534.pastaplayer.library

import com.rigatoni534.pastaplayer.settings.AppTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryLogicTest {
    private data class Entry(val title: String, val artist: String = "", val added: Long = 0, val plays: Int = 0, val length: Long = 0)

    private val keys = SortKeys<Entry>({ it.artist }, { it.added }, { it.plays }, { it.length })

    @Test
    fun foldingDropsAccentsCapitalsAndApostrophes() {
        assertEquals("beyonce", fold("Beyoncé"))
        assertEquals("dont stop", fold("Don’t Stop"))
        assertEquals("sigur ros", fold("Sigur Rós"))
        assertEquals("motorhead strasse", fold("Mötorhead Straße"))
    }

    private val songs = listOf(
        searchable("Night Drive", "Night Drive", "Pasta Band", "Sauce"),
        searchable("Overnight", "Overnight", "Someone", "Else"),
        searchable("Sunrise", "Sunrise", "The Nightingales", "Morning"),
        searchable("The Night", "The Night", "Penne", "Dusk"),
    )

    @Test
    fun startOfTitleBeatsStartOfWordBeatsMiddleBeatsOtherFields() {
        assertEquals(listOf("Night Drive", "The Night", "Overnight", "Sunrise"), search(songs, searchWords("night")))
    }

    @Test
    fun everyWordHasToBeSomewhereInAnyOrder() {
        assertEquals(listOf("Night Drive"), search(songs, searchWords("pasta nig")))
        assertEquals(emptyList<String>(), search(songs, searchWords("night lasagne")))
        assertEquals(emptyList<String>(), search(songs, searchWords("   ")))
    }

    @Test
    fun theExactTitleComesFirst() {
        val two = listOf(searchable(1, "Rain Again"), searchable(2, "Rain"))
        assertEquals(listOf(2, 1), search(two, searchWords("rain")))
    }

    @Test
    fun recentSearchesKeepTheLastWordingAndNoRepeats() {
        var recent = emptyList<String>()
        for (q in listOf("pen", "penne", "rigatoni", "Penne", "a", "  ")) recent = addRecent(recent, q)
        assertEquals(listOf("Penne", "rigatoni"), recent)
        assertEquals(RecentSearches, (1..20).fold(emptyList<String>()) { all, i -> addRecent(all, "search $i!") }.size)
    }

    @Test
    fun sortingKeepsTitleOrderWithinTiesBothWaysRound() {
        // As the library hands them over: by title.
        val all = listOf(Entry("a", "Zed", plays = 2), Entry("b", "The Abbey", plays = 5), Entry("c", "Émile", plays = 2))
        assertEquals(listOf("a", "b", "c"), sortItems(all, Sort(SortBy.Title), keys).map { it.title })
        assertEquals(listOf("c", "b", "a"), sortItems(all, Sort(SortBy.Title, false), keys).map { it.title })
        assertEquals(listOf("b", "c", "a"), sortItems(all, Sort(SortBy.Artist), keys).map { it.title })
        assertEquals(listOf("b", "a", "c"), sortItems(all, Sort(SortBy.Plays), keys).map { it.title })
        assertEquals(listOf("a", "c", "b"), sortItems(all, Sort(SortBy.Plays, true), keys).map { it.title })
    }

    @Test
    fun pickingASortAgainTurnsItAroundAndItIsRemembered() {
        val first = Sort(SortBy.Title)
        assertEquals(Sort(SortBy.Title, false), first.pick(SortBy.Title))
        assertEquals(Sort(SortBy.Added, false), first.pick(SortBy.Added))
        val kept = Sort(SortBy.Length, true)
        assertEquals(kept, Sort.read(kept.write()))
        assertEquals(Sort(SortBy.Added), Sort.read("Nonsense", Sort(SortBy.Added)))
        assertEquals(Sort(SortBy.Title), Sort.read(null))
    }

    @Test
    fun fastScrollerLetters() {
        assertEquals("B", initial("The Beatles"))
        assertEquals("E", initial("Édith"))
        assertEquals("#", initial("22 Steps"))
        assertEquals("#", initial(""))
        assertEquals("3 min", scrollLabel(Entry("x", length = 200_000), Sort(SortBy.Length), { it.title }, keys))
        assertEquals("1 play", scrollLabel(Entry("x", plays = 1), Sort(SortBy.Plays), { it.title }, keys))
    }

    @Test
    fun aHiddenTabGivesWayToTheFirstOne() {
        val shown = listOf(AppTab.Favorites, AppTab.Settings)
        assertEquals(AppTab.Favorites, repairTab(AppTab.Library, shown))
        assertEquals(AppTab.Settings, repairTab(AppTab.Settings, shown))
        assertEquals(listOf(AppTab.Favorites, AppTab.Settings), barTabs(AppTab.Settings, shown))
        assertEquals(listOf(AppTab.Favorites, AppTab.Settings, AppTab.Library), barTabs(AppTab.Library, shown))
    }

    @Test
    fun tabsSlideTheWayTheyAreArranged() {
        val shown = listOf(AppTab.More, AppTab.Home, AppTab.Settings)
        assertTrue(tabStep(AppTab.More, AppTab.Settings, shown) > 0)
        assertTrue(tabStep(AppTab.Settings, AppTab.Home, shown) < 0)
        // A hidden one is past the end.
        assertTrue(tabStep(AppTab.Settings, AppTab.Library, shown) > 0)
        assertTrue(tabStep(AppTab.Library, AppTab.More, shown) < 0)
    }

    @Test
    fun tabNamesShowAsFarAsThereIsRoom() {
        assertEquals(TabLabels.All, tabLabels(4, 411f))
        assertEquals(TabLabels.All, tabLabels(5, 360f))
        assertEquals(TabLabels.Selected, tabLabels(7, 411f))
        assertEquals(TabLabels.Selected, tabLabels(7, 360f))
        assertEquals(TabLabels.None, tabLabels(7, 280f))
    }

    @Test
    fun swipesArmPastAThirdAndOnlyWhereSomethingIsSet() {
        val trigger = swipeTrigger(300f, 112f)
        assertEquals(96f, trigger, 0.01f)
        assertEquals(112f, swipeTrigger(2_000f, 112f), 0.01f)
        assertFalse(swipeArmed(95f, trigger, right = true, left = true))
        assertTrue(swipeArmed(97f, trigger, right = true, left = false))
        assertFalse(swipeArmed(-200f, trigger, right = true, left = false))
        assertEquals(0f, swipeOffset(-50f, trigger, right = true, left = false), 0.01f)
        assertEquals(50f, swipeOffset(50f, trigger, right = true, left = false), 0.01f)
        // Past the trigger it holds back.
        assertEquals(-(96f + 35f), swipeOffset(-196f, trigger, right = false, left = true), 0.01f)
    }

    @Test
    fun swipesFromTheSideOfTheScreenAreLeftToTheSystem() {
        assertTrue(atScreenEdge(10f, 400f, 32f))
        assertTrue(atScreenEdge(390f, 400f, 32f))
        assertFalse(atScreenEdge(200f, 400f, 32f))
    }

    @Test
    fun gridColumnsFollowTheRoomUnlessPicked() {
        assertEquals(2, gridColumns(0, 379f, wide = false))
        assertEquals(6, gridColumns(0, 1180f, wide = true))
        assertEquals(4, gridColumns(4, 379f, wide = false))
        assertEquals(5, gridColumns(12, 379f, wide = false))
    }
}
