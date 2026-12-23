package com.rigatoni534.pastaplayer.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CarbonaraSyncTest {
    private fun parse(t: String) = LrcParser.parse(t, LyricsSource.Embedded)!!
    private fun sync(l: Lyrics, duration: Long = 0) = CarbonaraSync(l.lines) { l.endOf(it, duration) }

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
        assertEquals(listOf(1, 1, 5, 2, 1, 1, 2), listOf("I", "make", "imagination", "table", "asked", "the", "wanted").map(CarbonaraSync::syllables))
        assertEquals(4, CarbonaraSync.words("愛してる").size)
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

    @Test fun spellsOutSounds() {
        fun of(w: String) = Sound.of(w, CarbonaraSync.syllables(w)).map { it.sound.name }
        assertEquals(listOf("Hiss", "I"), of("see"))
        assertEquals(listOf("Hum", "U", "Hum"), of("moon"))
        // The e of "time" isn't sung, and its i is two sounds.
        assertEquals(listOf("Stop", "A", "I", "Hum"), of("time"))
        for (w in listOf("imagination", "carbonara", "everybody", "holding", "water", "beautiful"))
            assertEquals(CarbonaraSync.syllables(w), Sound.of(w, CarbonaraSync.syllables(w)).count { it.syllable }, w)
        assertEquals(2, Sound.of("愛し", 2).count { it.syllable })
    }

    /** A made-up singer: hisses for S, a dark hum for "oo" and a bright one for "ee", over a kick drum. */
    private fun sing(words: List<Triple<String, Long, Long>>, seconds: Int): VoiceMap {
        val rate = 22_050
        val rnd = java.util.Random(1)
        val x = FloatArray(seconds * rate)
        fun tone(from: Long, to: Long, vararg hz: Float) {
            for (i in (from * rate / 1000).toInt() until (to * rate / 1000).toInt())
                for (h in hz) x[i] += 0.12f * kotlin.math.sin(2 * Math.PI * h * i / rate).toFloat()
        }
        for ((w, a, b) in words) {
            for (i in (a * rate / 1000).toInt() until ((a + 90) * rate / 1000).toInt()) x[i] += 0.12f * rnd.nextGaussian().toFloat()
            if (w == "sue") tone(a + 90, b, 300f, 450f, 600f, 800f) else tone(a + 90, b, 300f, 1_900f, 2_500f, 3_300f)
        }
        for (beat in 0 until seconds * 2) for (i in 0 until rate / 10) x[beat * rate / 2 + i] += 0.5f * kotlin.math.sin(2 * Math.PI * 60 * i / rate).toFloat() * (1 - i * 10f / rate)
        return VoiceEar(rate).run {
            hear(x, x, x.size)
            finish()
        }
    }

    @Test fun findsWordsByEar() {
        // Each line rushes and holds different words, which the text alone can't tell.
        val truth = ArrayList<List<Triple<String, Long, Long>>>()
        for (k in 0 until 12) {
            val at = 2_000L + k * 3_000L
            val words = if (k % 2 == 0) listOf("see", "sue", "see") else listOf("sue", "see", "sue")
            val long = k % 3
            var t = at
            truth += words.mapIndexed { i, w ->
                val d = if (i == long) 1_100L else 300L
                Triple(w, t, t + d).also { t += d + 20 }
            }
        }
        // And the lyrics are 400 ms late, all through.
        val lrc = truth.joinToString("\n") { l ->
            val s = l.first().second + 400
            "[%02d:%02d.%03d]%s".format(s / 60_000, s / 1000 % 60, s % 1000, l.joinToString(" ") { it.first })
        }
        val l = parse(lrc)
        val p = CarbonaraSync.listen(l.lines, sing(truth.flatten(), 40), { l.endOf(it, 40_000) })
        assertTrue(p.shiftMs in -480..-320, "shift ${p.shiftMs}")
        val s = CarbonaraSync(l.lines, Performance.fromBytes(p.toBytes())) { l.endOf(it, 40_000) }
        val off = truth.flatMapIndexed { i, line -> s.words(i).mapIndexed { k, w -> kotlin.math.abs(w.startMs - line[k].second) } }.sorted()
        assertTrue(off[off.size / 2] <= 40 && off[off.size * 9 / 10] <= 120, "off by $off")
        assertTrue((0 until 12).all { s.words(it)[it % 3].held }, "held notes")
        // Louder while there's singing.
        assertTrue(p.loudness(2_300) > p.loudness(1_700) + 0.3f)
        assertEquals(null, Performance.fromBytes(byteArrayOf(1, 2, 3)))
    }

    @Test fun silenceChangesNothingMuch() {
        val l = parse((1..10).joinToString("\n") { "[00:%02d.00]Nobody sings this line".format(it * 3) })
        val s = CarbonaraSync(l.lines, CarbonaraSync.listen(l.lines, sing(emptyList(), 40), { l.endOf(it, 40_000) })) { l.endOf(it, 40_000) }
        for (i in l.lines.indices) {
            assertTrue(kotlin.math.abs(s.startOf(i) - l.lines[i].startMs) < 700, "line $i starts at ${s.startOf(i)}")
            assertTrue(s.words(i).zipWithNext().all { (a, b) -> a.startMs <= b.startMs })
        }
    }

    @Test fun duetsAndChoruses() {
        val l = parse("[00:01.00]v1: Hello there\n[00:02.00]v2: Hi yourself\n[00:03.00]Both of us")
        assertEquals(listOf("Hello there", "Hi yourself", "Both of us"), l.lines.map { it.text })
        assertEquals(listOf(false, true, false), l.lines.map { it.second })
        // One "F:" isn't a duet.
        assertEquals("F: is for pasta", parse("[00:01.00]F: is for pasta").lines[0].text)
        val song = listOf("Verse one is here", "And goes on", "This is the big chorus", "Everybody sing along (hey)", "Verse two is new", "Oh", "This is the big chorus", "Everybody sing along")
        val c = chorus(song.mapIndexed { i, t -> LyricLine(i * 1000L, t) })
        assertEquals(listOf(2, 3, 6, 7), c.indices.filter { c[it] })
    }
}
