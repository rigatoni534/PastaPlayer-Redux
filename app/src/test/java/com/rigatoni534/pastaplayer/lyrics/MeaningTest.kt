package com.rigatoni534.pastaplayer.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeaningTest {
    /** Lines 8 seconds apart (or [gap]), their words 400 ms apart. */
    private fun read(title: String, vararg lines: String, artists: List<String> = emptyList(), gap: Long = 8_000): List<List<Cue>> =
        Meaning(title, artists).read(lines.mapIndexed { i, l -> l.split(' ').let { words -> Said(words, words.indices.map { i * gap + it * 400L }) } })

    private fun means(line: String, title: String = "Zebra Crossing") = read(title, line)[0].map { it.means }

    private fun name(title: String, line: String) = read(title, line)[0].firstOrNull { it.means == Means.Name }

    @Test
    fun theTitleLosesWhatIsNotItsName() {
        assertEquals("Paper Lanterns", Meaning.cleanTitle("Paper Lanterns (feat. Mira Vale)"))
        assertEquals("Paper Lanterns", Meaning.cleanTitle("Paper Lanterns [Remaster]"))
        assertEquals("Paper Lanterns", Meaning.cleanTitle("Paper Lanterns - Live"))
        assertEquals("Paper Lanterns", Meaning.cleanTitle("Paper Lanterns - Remastered 2011"))
        assertEquals("Paper Lanterns", Meaning.cleanTitle("Paper Lanterns (Live) [2011 Mix] ft. Somebody"))
        assertEquals("Twenty - Twenty", Meaning.cleanTitle("Twenty - Twenty"))
        assertEquals("(Untitled)", Meaning.cleanTitle("(Untitled)"))
    }

    @Test
    fun theNameIsFoundWhateverItsWrittenLike() {
        assertEquals(1 to 2, name("Paper Lanterns", "hang PAPER, lanterns!").let { it!!.from to it.to })
        assertEquals(0 to 1, name("Café Déjà", "cafe deja again").let { it!!.from to it.to })
        assertTrue(name("Running Home (feat. A)", "i'm runnin' home") != null)
        assertTrue(name("Runnin'", "keep running") != null)
        assertTrue(name("Paper Lantern", "those paper lanterns") != null)
        assertTrue(name("Moon-Light Drive", "a moon light drive") != null)
        assertTrue(name("(I Just) Wandered", "i just wandered") != null)
    }

    @Test
    fun onlyWholeWordsCount() {
        assertNull(name("Fire", "the fireman came"))
        assertNull(name("Rain", "the train is late"))
        assertEquals(emptyList<Means>(), means("the fireman took a train"))
        assertNull(name("Paper Lanterns", "paper and lanterns"))
    }

    @Test
    fun commonOneWordTitlesOnlyCountWhenSungAlone() {
        assertNull(name("You", "i love you so"))
        assertTrue(name("You", "you you you") != null)
        assertTrue(name("You", "oh you") != null)
        assertTrue(name("Hello", "i said hello to her") != null)
        assertTrue(name("Stay", "please stay with me") != null)
    }

    @Test
    fun itKnowsWhichTimeThisIsAndWhichIsLast() {
        val cues = read("Lanterns", "lanterns up", "nothing here", "more lanterns", "lanterns")
        val names = cues.mapNotNull { line -> line.firstOrNull { it.means == Means.Name } }
        assertEquals(listOf(0, 1, 2), names.map { it.nth })
        assertEquals(listOf(3, 3, 3), names.map { it.of })
        assertEquals(listOf(false, false, true), names.map { it.last })
        // Everything else clears away for it.
        assertEquals(listOf(Means.Name), cues[0].map { it.means })
    }

    @Test
    fun repeatsCloseTogetherDontAllTakeOverButTheLastOneDoes() {
        val cues = read("Lanterns", "lanterns", "lanterns", "lanterns", "lanterns", "lanterns", gap = 2_000)
        val which = cues.indices.filter { i -> cues[i].any { it.means == Means.Name } }
        assertEquals(listOf(0, 4), which)
        assertTrue(cues[4][0].last)
    }

    @Test
    fun artistsAreFoundFromTheTagAndTheTitle() {
        fun artist(line: String, title: String = "Zebra", artists: List<String> = listOf("Mira Vale")) =
            read(title, line, artists = artists)[0].firstOrNull { it.means == Means.Artist }
        assertEquals(2 to 3, artist("love from mira vale")!!.let { it.from to it.to })
        assertTrue(artist("shout out Otto Penn", title = "Zebra (feat. Otto Penn)") != null)
        assertTrue(artist("here's Juno", artists = listOf("Mira Vale feat. Juno & Rex")) != null)
        assertTrue(artist("mira vale here", artists = listOf("Mira Vale feat. Juno")) != null)
        assertNull(artist("a vale of tears"))
        assertNull(artist("you and me", artists = listOf("You")))
    }

    @Test
    fun wordsCallForTheirEffects() {
        assertEquals(listOf(Means.Fire), means("set it on fire"))
        assertEquals(listOf(Means.Sea), means("across the ocean"))
        assertEquals(listOf(Means.Storm), means("then thunder"))
        assertEquals(listOf(Means.Jump, Means.Spin), means("jump and spin"))
        assertEquals(listOf(Means.Break), means("it's broken"))
        assertEquals(listOf(Means.Heart), means("my hearts"))
        assertEquals(listOf(Means.Quiet), means("Whisper, please"))
        assertEquals(listOf(Means.Loud), means("SCREAMIN'"))
        assertEquals(listOf(Means.Fire), means("quema el fuego"))
        assertEquals(listOf(Means.Heart), means("mi corazón"))
        assertEquals(listOf(Means.Night), means("esta noche"))
        assertEquals(0xFF1B55D9, read("Zebra", "a blue door")[0][0].value)
    }

    @Test
    fun aLineChangesTheSceneryOnlyOnce() {
        assertEquals(listOf(Means.Fire), means("fire and rain and snow in the dark"))
    }

    @Test
    fun theSameSmallEffectWaitsBeforeItComesAgain() {
        val cues = read("Zebra", "fall fall fall", "fall again", "fall", gap = 3_000)
        assertEquals(1, cues[0].count { it.means == Means.Fall })
        assertEquals(0, cues[1].count { it.means == Means.Fall })
        assertEquals(1, cues[2].count { it.means == Means.Fall })
    }

    @Test
    fun numbersAreCounted() {
        assertEquals(listOf(3L, 2L, 1L), read("Zebra", "three two one")[0].map { it.value })
        assertEquals(listOf(100L), read("Zebra", "a hundred reasons")[0].map { it.value })
        assertEquals(listOf(7L), read("Zebra", "at 7 sharp")[0].map { it.value })
        assertEquals(listOf(1L, 2L), read("Zebra", "uno dos")[0].map { it.value })
        // "One" on its own is mostly just a word.
        assertEquals(emptyList<Cue>(), read("Zebra", "the only one")[0])
    }

    @Test
    fun emptyAndOddSongsAreFine() {
        assertEquals(listOf(emptyList<Cue>()), Meaning("", listOf("")).read(listOf(Said(emptyList(), emptyList()))))
        assertEquals(listOf(emptyList<Cue>()), read("!!!", "... --- ..."))
    }
}
