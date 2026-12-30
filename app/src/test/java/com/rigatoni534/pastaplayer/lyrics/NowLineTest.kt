package com.rigatoni534.pastaplayer.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NowLineTest {
    private val lyrics = LrcParser.parse("[00:10.00]one\n[00:14.00]\n[00:20.00]two\n[00:24.00]three", LyricsSource.Sidecar)!!

    @Test
    fun beforeTheFirstLine() {
        val now = lyrics.nowLine(0, 30_000)
        assertTrue(now.isBreak)
        assertEquals("one", now.next)
        assertEquals(10_000, now.nextStartMs)
    }

    @Test
    fun aLineKnowsWhenItEndsAndWhatComesAfterTheBreak() {
        val now = lyrics.nowLine(12_000, 30_000)
        assertEquals("one", now.line)
        assertEquals(10_000, now.startMs)
        assertEquals(14_000, now.endMs)
        assertEquals("two", now.next)
        assertEquals(20_000, now.nextStartMs)
    }

    @Test
    fun aBreak() {
        val now = lyrics.nowLine(15_000, 30_000)
        assertTrue(now.isBreak)
        assertEquals("two", now.next)
    }

    @Test
    fun wordsAreWhereTheyAreInTheLineBackingVocalsToo() {
        val backed = LrcParser.parse("[00:10.00]hold on (hold on) to me\n[00:14.00]", LyricsSource.Sidecar)!!
        // There's an intro before it.
        val at = backed.lines.indexOfFirst { !it.isBreak }
        val words = CarbonaraSync(backed.lines) { backed.endOf(it, 20_000) }.inLine(at)
        val line = backed.lines[at].text
        assertEquals(listOf("hold", "on", "hold", "on", "to", "me"), words.map { line.substring(it.from, it.to) })
        assertTrue(words.all { it.endMs > it.startMs && it.startMs >= 10_000 })
    }

    @Test
    fun theLastLine() {
        val now = lyrics.nowLine(25_000, 30_000)
        assertEquals("three", now.line)
        assertEquals(30_000, now.endMs)
        assertNull(now.next)
        assertNull(now.nextStartMs)
    }
}
