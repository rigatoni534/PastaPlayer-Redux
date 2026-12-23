package com.rigatoni534.pastaplayer.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SupersyncTest {
    private fun parse(t: String) = LrcParser.parse(t, LyricsSource.Embedded)!!
    private fun sync(l: Lyrics, duration: Long = 0) = Supersync(l.lines) { l.endOf(it, duration) }

    @Test fun longerWordsTakeLonger() {
        val w = sync(parse("[00:00.00]I imagination go\n[00:04.00]Next line here")).words(0)
        assertEquals(3, w.size)
        assertTrue(w[1].endMs - w[1].startMs > 2 * (w[0].endMs - w[0].startMs))
        assertEquals("imagination", "I imagination go".substring(w[1].from, w[1].to))
        // In order, inside the line, no overlaps.
        assertTrue(w.zipWithNext().all { (a, b) -> a.endMs <= b.startMs + 1 })
        assertTrue(w.last().endMs <= 4000)
    }

    @Test fun aLineBeforeAGapEndsWhenItsSung() {
        val l = parse((0 until 8).joinToString("\n") { "[00:%02d.00]These are five little words".format(it * 2) } + "\n[00:16.00]These are five little words\n[00:40.00]Back again now")
        val s = sync(l)
        assertTrue(s.sungUntil(0) in 1_200..2_000)
        // 24 seconds until the next line, but it's sung like all the others.
        assertTrue(s.sungUntil(8) < 16_000 + 3_500, "${s.sungUntil(8)}")
    }

    @Test fun keepsStampedWords() {
        val l = parse("[00:29.80]<00:29.80>Al <00:30.30>dente, <00:31.00>never <00:31.60>overdone\n[00:50.00]Next")
        // Line 0 is the break before the first line.
        val w = sync(l).words(1)
        assertEquals(listOf(29_800L, 30_300L, 31_000L, 31_600L), w.map { it.startMs })
        assertEquals(listOf("Al", "dente,", "never", "overdone"), w.map { l.lines[1].text.substring(it.from, it.to) })
        assertTrue(w.last().endMs < 36_000)
    }

    @Test fun countsSyllables() {
        assertEquals(listOf(1, 1, 5, 2, 1, 1, 2), listOf("I", "make", "imagination", "table", "asked", "the", "wanted").map(Supersync::syllables))
        assertEquals(4, Supersync.words("愛してる").size)
    }

    @Test fun notesFillTheEnd() {
        val l = parse("[00:10.00]Only line\n[00:12.00]\n").withOutro(60_000)
        assertEquals(12_000, l.lines.first { it.isNote }.startMs)
        assertEquals(6, l.lines.count { it.isNote })
        assertEquals("♪", l.lines.last().text)
        // Without an end stamp, from when the last line's been sung.
        val open = parse("[00:10.00]Only line").withOutro(60_000)
        assertTrue(open.lines.first { it.isNote }.startMs in 10_500..14_000)
        // Nothing to fill.
        assertTrue(parse("[00:10.00]Only line").withOutro(13_000).lines.none { it.isNote })
        // Twice does nothing more.
        assertEquals(l, l.withOutro(60_000))
    }

    @Test fun lateBlankStampsDontCutLinesShort() {
        val l = parse("[00:01.00]One\n[00:03.99]\n[00:03.44]Two\n[00:06.80]Three\n[00:09.00]\n[00:09.50]Four\n[00:12.00]\n[00:20.00]Five")
        assertEquals(listOf("One", "Two", "Three", "Four", "", "Five"), l.lines.map { it.text })
        // A short breath ends the line without becoming a break.
        assertEquals(9_000L, l.endOf(2, 0))
    }
}
