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
        assertEquals(12_000, l.lines.last().startMs)
        // One break, however long the music goes on.
        assertEquals(1, l.lines.takeLastWhile { it.isBreak }.size)
        // Without an end stamp, from when the last line's been sung.
        val open = parse("[00:10.00]Only line").withOutro(60_000)
        assertTrue(open.lines.last().startMs in 10_500..14_000)
        // Nothing to fill.
        assertTrue(parse("[00:10.00]Only line").withOutro(13_000).lines.last().isBreak.not())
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
        fun of(w: String) = Sound.of(w, CarbonaraSync.syllables(w)).joinToString(" ") { it.sound.name }
        assertEquals("S IY", of("see"))
        assertEquals("T AY M", of("Time"))
        // Not said how they're spelled.
        assertEquals(listOf("TH R UW", "K ER N AH L", "N AY T"), listOf("through", "colonel", "night").map(::of))
        // Not in the dictionary as it is, but its parts are.
        assertEquals("R AH N IH N", of("runnin'"))
        assertEquals("S K ER T", of("skrrt"))
        assertEquals("JH IY EH L S IY", of("GLC"))
        for ((w, n) in listOf("imagination" to 5, "carbonara" to 4, "everybody" to 4, "holding" to 2, "beautiful" to 3, "wooooah" to 1, "flabbergastronomy" to 6, "808s" to 3, "1999" to 5, "zxqj" to 4))
            assertEquals(n, Sound.of(w, CarbonaraSync.syllables(w)).count { it.syllable }, w)
        assertTrue(Sound.of("x".repeat(300), 100).isNotEmpty())
        assertEquals(2, Sound.of("愛し", 2).count { it.syllable })
    }

    /** A made-up singer who only knows "see" and "sue": air for the S, and a buzz through a mouth in the shape of the vowel. Over a kick drum. */
    private fun sing(words: List<Triple<String, Long, Long>>, seconds: Int): Hearing {
        val rate = 22_050
        val rnd = java.util.Random(1)
        val x = FloatArray(seconds * rate)
        for ((w, a, b) in words) {
            var last = 0f
            for (i in (a * rate / 1000).toInt() until ((a + 100) * rate / 1000).toInt()) {
                val n = rnd.nextGaussian().toFloat()
                x[i] += 0.07f * (n - last)
                last = n
            }
            val from = ((a + 100) * rate / 1000).toInt()
            val y = FloatArray((b * rate / 1000).toInt() - from)
            var phase = 0.0
            for (i in y.indices) {
                phase += (150 + 4 * kotlin.math.sin(2 * Math.PI * 5 * i / rate)) / rate
                if (phase >= 1) { phase -= 1; y[i] = 1f }
            }
            for ((hz, wide) in if (w == "sue") listOf(310 to 70, 900 to 100, 2_250 to 160, 3_300 to 250) else listOf(280 to 60, 2_250 to 110, 2_950 to 170, 3_600 to 250)) {
                val r = kotlin.math.exp(-Math.PI * wide / rate)
                val c = 2 * r * kotlin.math.cos(2 * Math.PI * hz / rate)
                var y1 = 0.0
                var y2 = 0.0
                for (i in y.indices) {
                    val v = y[i] * (1 - c + r * r) + c * y1 - r * r * y2
                    y2 = y1
                    y1 = v
                    y[i] = v.toFloat()
                }
            }
            val loud = 0.4f / (y.maxOrNull() ?: 1f).coerceAtLeast(1e-6f)
            for (i in y.indices) x[from + i] += y[i] * loud * minOf(1f, i / 200f, (y.size - i) / 400f)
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

    @Test fun takesBackingVocalsApart() {
        val v = Vocals("Hold me now (hold me), forever (oh yeah)")
        assertEquals("Hold me now, forever", v.lead.replace(" ,", ","))
        assertEquals("hold me oh yeah", v.backing)
        assertEquals(listOf("hold me", "oh yeah"), v.groups.map { v.backing.substring(it) })
        assertEquals("(ooh) Wait", "(ooh) Wait".also { assertEquals(listOf(0), Vocals(it).after) })
        assertEquals("ooh" to "", Vocals("(ooh").run { backing to lead })
        assertEquals("Smile :)", Vocals("Smile :)").lead)
        assertEquals("" to "", Vocals("()").run { backing to lead })
        // Each keeps to its own words, however they're timed.
        val l = parse("[00:01.00]Hold me now (hold me)\n[00:05.00]<00:05.00>Stay <00:06.00>here <00:07.00>(stay)\n[00:09.00](Ooh)")
        val s = CarbonaraSync(l.lines) { l.endOf(it, 12_000) }
        fun lead(i: Int) = s.words(i).map { s.vocals[i].lead.substring(it.from, it.to) }
        fun back(i: Int) = s.backing(i).map { s.vocals[i].backing.substring(it.from, it.to) }
        assertEquals(listOf("Hold", "me", "now"), lead(0))
        assertEquals(listOf("hold", "me"), back(0))
        assertEquals(listOf("Stay", "here"), lead(1))
        assertEquals(listOf("stay") to 7_000L, back(1) to s.backing(1)[0].startMs)
        assertEquals(listOf<String>() to listOf("Ooh"), lead(2) to back(2))
    }

    @Test fun findsBackingVocalsByEar() {
        // The backing "sue" comes in a good while after the line's own words, further on than they'd suggest.
        val lines = (0 until 8).map { 2_000L + it * 4_000L }
        val sung = lines.flatMap { t -> listOf(Triple("see", t, t + 400), Triple("see", t + 420, t + 800), Triple("sue", t + 1_900, t + 2_500)) }
        val l = parse(lines.joinToString("\n") { "[00:%02d.000]see see (sue)".format(it / 1000) })
        val s = CarbonaraSync(l.lines, CarbonaraSync.listen(l.lines, sing(sung, 36), { l.endOf(it, 36_000) })) { l.endOf(it, 36_000) }
        val off = lines.indices.map { kotlin.math.abs(s.backing(it).single().startMs - lines[it] - 1_900) }.sorted()
        assertTrue(off[4] <= 80, "off by $off")
        // The singer's own words are theirs, wherever the backing is.
        assertTrue(lines.indices.all { i -> s.words(i).size == 2 && kotlin.math.abs(s.words(i)[0].startMs - lines[i]) <= 80 }, "lead")
    }

    @Test fun learnsFromSongs() {
        val words = (0 until 40).map { Triple(if (it % 3 == 0) "sue" else "see", 1_000L + it * 700L, 1_000L + it * 700L + 500) }
        val l = parse(words.chunked(4).joinToString("\n") { w -> "[00:%02d.%03d]%s".format(w[0].second / 1000, w[0].second % 1000, w.joinToString(" ") { it.first }) })
        val heard = CarbonaraSync.listen(l.lines, sing(words, 32), { l.endOf(it, 32_000) }).lesson!!
        val x = Experience()
        // A buzzing machine isn't a voice to learn from. A singer it's sure it heard right is.
        assertEquals(false, x.learn("machine", heard))
        val lesson = Lesson(heard.noticed, heard.labels, 2f)
        val before = x.verdict.agrees(lesson.noticed, lesson.labels)
        assertTrue(x.learn("song", lesson))
        assertTrue(x.verdict.agrees(lesson.noticed, lesson.labels) > before)
        // Once is enough.
        assertEquals(false, x.learn("song", lesson))
        // Lyrics that aren't what's sung are no lesson.
        val wrong = Lesson(lesson.noticed, ByteArray(lesson.labels.size) { ((it / 7 * 11) % 39 + 1).toByte() }, 0f)
        assertEquals(false, x.trusts(Lesson(wrong.noticed, wrong.labels, x.verdict.agrees(wrong.noticed, wrong.labels))))
        val back = Experience.fromBytes(x.toBytes())!!
        assertEquals(1, back.songs)
        assertTrue(back.verdict.weights.contentEquals(x.verdict.weights))
        assertEquals(null, Experience.fromBytes(byteArrayOf(0, 0)))
    }
}
