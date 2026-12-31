package com.rigatoni534.pastaplayer.setup

import com.rigatoni534.pastaplayer.lyrics.LrcParser
import com.rigatoni534.pastaplayer.lyrics.Lyrics
import com.rigatoni534.pastaplayer.lyrics.LyricsSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetupLyricsTest {
    private fun lrc(text: String): Lyrics = LrcParser.parse(text, LyricsSource.Embedded)!!

    private val timed = lrc("[00:05.00]Steam is rising off the stove\n[00:08.00]and every window starts to sing")
    private val words = lrc("[00:05.00]<00:05.00>Steam <00:05.50>rising\n[00:08.00]<00:08.00>windows <00:08.60>sing")
    private val plain = lrc("Steam is rising off the stove\nand every window starts to sing")
    private val has = SetupPick.Answer.Has(timed)

    private fun own(songs: List<Int>, lyrics: Map<Int, Lyrics>, read: MutableList<Int> = ArrayList()) = runBlocking {
        SetupPick.own(songs, { read += it; lyrics[it] }, now = { 0L })
    }

    private fun online(songs: List<Int>, asked: MutableList<Int>, allowed: () -> Boolean = { true }, answer: (Int) -> SetupPick.Answer) = runBlocking {
        SetupPick.online(songs, allowed, { asked += it; answer(it) }, pause = {})
    }

    @Test
    fun `lines timed come before words timed, and those before no times`() {
        assertEquals(LyricKind.Timed, SetupPick.kind(timed))
        assertEquals(LyricKind.Words, SetupPick.kind(words))
        assertEquals(LyricKind.Plain, SetupPick.kind(plain))
        assertEquals(LyricKind.None, SetupPick.kind(null))
        assertEquals(3, own(listOf(1, 2, 3), mapOf(1 to plain, 2 to words, 3 to timed))!!.song)
        assertEquals(2, own(listOf(1, 2, 3), mapOf(1 to plain, 2 to words, 3 to plain))!!.song)
        assertEquals(1, own(listOf(1, 2), mapOf(1 to plain, 2 to plain))!!.song)
        assertNull(own(listOf(1, 2), emptyMap()))
    }

    @Test
    fun `it stops at the first good one`() {
        val read = ArrayList<Int>()
        assertEquals(2, own((1..10).toList(), mapOf(2 to timed, 5 to timed), read)!!.song)
        assertEquals(listOf(1, 2), read)
    }

    @Test
    fun `it only looks so far`() {
        val read = ArrayList<Int>()
        assertNull(own((1..500).toList(), mapOf(400 to timed), read))
        assertEquals(SetupPick.MostSongs, read.size)
        var time = 0L
        var looked = 0
        runBlocking { SetupPick.own((1..500).toList(), { looked++; time += 1_000; null }, now = { time }) }
        assertEquals((SetupPick.MostMillis / 1_000).toInt(), looked)
    }

    @Test
    fun `a song that can't be read is passed over`() {
        val found = runBlocking { SetupPick.own(listOf(1, 2), { if (it == 1) error("broken") else timed }, now = { 0L }) }
        assertEquals(2, found!!.song)
    }

    @Test
    fun `the last one shown, then favorites, then the most played`() {
        val plays = mapOf(3 to 2, 4 to 9)
        assertEquals(listOf(5, 2, 4, 3, 1), SetupPick.order(listOf(1, 2, 3, 4, 5), { it == 5 }, { it == 2 }, { plays[it] ?: 0 }))
    }

    @Test
    fun `nothing is asked before the switch is on`() {
        val asked = ArrayList<Int>()
        assertNull(online(listOf(1, 2, 3), asked, allowed = { false }) { has })
        assertEquals(emptyList<Int>(), asked)
    }

    @Test
    fun `turning the switch off stops the asking`() {
        val asked = ArrayList<Int>()
        var on = true
        assertNull(online((1..6).toList(), asked, allowed = { on }) { on = false; SetupPick.Answer.Missing })
        assertEquals(listOf(1), asked)
    }

    @Test
    fun `a few songs at most, one after another`() {
        val asked = ArrayList<Int>()
        assertNull(online((1..50).toList(), asked) { SetupPick.Answer.Missing })
        assertEquals((1..SetupPick.MostAsks).toList(), asked)
    }

    @Test
    fun `the first hit wins`() {
        val asked = ArrayList<Int>()
        val found = online((1..6).toList(), asked) { if (it >= 3) has else SetupPick.Answer.Missing }
        assertEquals(3, found!!.song)
        assertEquals(LyricKind.Timed, found.kind)
        assertEquals(listOf(1, 2, 3), asked)
    }

    @Test
    fun `offline ends it`() {
        val asked = ArrayList<Int>()
        assertNull(online((1..6).toList(), asked) { SetupPick.Answer.Unreachable })
        assertEquals(listOf(1), asked)
        assertNull(online(emptyList(), asked) { has })
    }

    @Test
    fun `it starts at the chorus, or the first words`() {
        val verse = "[00:05.00]one small pot\n[00:08.00]two big spoons\n"
        val refrain = { at: Int -> "[00:$at.00]stir it round and round tonight\n[00:${at + 3}.00]till the kitchen fills with light\n" }
        val song = lrc(verse + refrain(11) + "[00:20.00]three more plates\n" + refrain(23))
        assertEquals("stir it round and round tonight", song.lines[SetupPick.spot(song.lines)].text)
        val late = lrc("[00:30.00]one small pot\n[00:33.00]two big spoons")
        assertEquals("one small pot", late.lines[SetupPick.spot(late.lines)].text)
        assertEquals(late.lines.lastIndex, SetupPick.until(late.lines, SetupPick.spot(late.lines)))
    }
}
