package com.rigatoni534.pastaplayer.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PosterTest {
    private fun widths(text: String) = text.split(' ').map { it.length * 55f }.toFloatArray()
    private fun set(text: String, w: Float = 1600f, h: Float = 560f, variety: Float = 1f, align: Float = 0.5f) = widths(text).let { ws ->
        poster(ws, FloatArray(ws.size) { if (it < ws.size - 1) 25f else 0f }, 117f, w, h, 4f, variety, align)
    }

    @Test
    fun everyWordIsThereOnceAndOnTheScreen() {
        for (text in listOf("Oh", "Run away", "Salt it like the sea before the storm", List(28) { "word$it" }.joinToString(" "), "Supercalifragilisticexpialidocious"))
            for (v in listOf(0f, 0.5f, 1f)) for ((w, h) in listOf(1600f to 560f, 700f to 1300f)) {
                val rows = set(text, w, h, v)
                assertEquals(text.split(' ').indices.toList(), rows.flatMap { it.from..it.to })
                for (r in rows) {
                    assertTrue(r.x >= -0.5f && r.x + r.width <= w + 0.5f)
                    assertTrue(r.y > -h * 0.1f && r.y + 117 * r.scale < h * 1.1f)
                }
            }
    }

    @Test
    fun shortLinesAreHuge() {
        assertTrue(set("Oh no").first().scale > 2 * set("I guess you knew an advantage and everything that comes after it").first().scale)
    }

    @Test
    fun shortRowsGrowOnlyWithVariety() {
        val calm = set("Hold on to something wonderful", variety = 0f)
        assertEquals(calm.first().scale, calm.last().scale, 0.001f)
    }

    @Test
    fun quietLinesDriftAndLoudOnesSlam() {
        assertEquals(Move.Drift, feelOf("Ribbons in the water, turning slow", 6, 5f, 0.3f, 0.2f, chorus = false, repeats = false).move)
        assertEquals(Move.Flow, feelOf("Salt it like the sea", 5, 2f, 0.6f, 0.5f, chorus = false, repeats = false).move)
        val loud = feelOf("TURN IT UP!", 3, 0.9f, 1f, 1f, chorus = false, repeats = false)
        assertEquals(Move.Slam, loud.move)
        assertTrue(loud.echo)
    }

    @Test
    fun wordsWaitThenLight() {
        val p = Pose()
        for (m in Move.entries) {
            p.word(m, 900, 1_000, 1_400, 0f, 5_000, 0, 0.5f, 0.6f, 0.5f)
            val before = p.alpha
            assertEquals(0f, p.glow, 0f)
            p.word(m, 1_390, 1_000, 1_400, 0.97f, 5_000, 0, 0.5f, 0.6f, 0.5f)
            assertTrue(p.alpha > before * 2)
            assertTrue(p.glow > 0.3f)
            p.word(m, 9_000, 1_000, 1_400, 1f, 9_000, 0, 0.5f, 0.6f, 0.5f)
            assertEquals(1f, p.scale, 0.01f)
            assertEquals(0f, p.y, 0.01f)
        }
    }

    @Test
    fun turnsComeInOrderAndBeforeTheirWords() {
        val l = LrcParser.parse("[00:10.00]One line here\n[00:12.00]Another one\n[00:12.05]Right on top\n[00:30.00]Later on", LyricsSource.Sidecar)!!
        val synced = CarbonaraLyrics(l, 60_000)
        val turns = Turns(synced)
        val lines = synced.full.lines
        for (i in lines.indices) {
            assertTrue(turns.from(i) <= synced.timing.startOf(i))
            if (i > 0) assertTrue(turns.from(i) > turns.from(i - 1))
            assertEquals(i, turns.at(turns.from(i)))
        }
    }
}
