package com.rigatoni534.pastaplayer.lyrics

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LyricsTest {
    private val lrc = """
        [ti:Test]
        [ar:Someone]
        [00:05.00]First line
        [00:07.5]Second line
        [00:09.120][00:20.00]Chorus twice
        [00:12.00]
        [00:16.00]After a gap
    """.trimIndent()

    @Test fun parsesLrc() {
        val l = assertNotNull(LrcParser.parse(lrc, LyricsSource.Embedded))
        assertTrue(l.synced)
        // A break goes in front because the first line starts after 4 seconds.
        assertTrue(l.lines[0].isBreak)
        assertEquals(listOf(0L, 5000L, 7500L, 9120L, 12000L, 16000L, 20000L), l.lines.map { it.startMs })
        assertEquals("Chorus twice", l.lines[3].text)
        assertEquals("Chorus twice", l.lines.last().text)
        assertEquals(-1, l.copy(lines = l.lines.drop(1)).indexAt(1000))
        assertEquals(2, l.indexAt(8000))
        assertEquals(6, l.indexAt(60_000))
    }

    @Test fun appliesOffset() {
        val l = assertNotNull(LrcParser.parse("[offset:+500]\n[00:01.00]Hi", LyricsSource.Embedded))
        assertEquals(500L, l.lines.single().startMs)
    }

    @Test fun parsesWordTimings() {
        val l = assertNotNull(LrcParser.parse("[00:01.00]<00:01.00>Hel<00:01.40>lo <00:02.00>there", LyricsSource.Embedded))
        val line = l.lines.single()
        assertEquals("Hello there", line.text)
        assertEquals(listOf(1000L, 1400L, 2000L), line.words.map { it.startMs })
    }

    @Test fun plainLyrics() {
        val l = assertNotNull(LrcParser.parse("\n\nVerse one\nline two\n\n[Chorus]\nLa la\n", LyricsSource.Online))
        assertFalse(l.synced)
        assertEquals(listOf("Verse one", "line two", "", "[Chorus]", "La la"), l.lines.map { it.text })
        assertEquals(-1, l.indexAt(5000))
    }

    @Test fun blankIsNothing() = assertNull(LrcParser.parse("  \n ", LyricsSource.Embedded))

    // ---- tags ----

    private fun read(bytes: ByteArray): Lyrics? {
        val f = File.createTempFile("lyrics", ".bin").apply { deleteOnExit(); writeBytes(bytes) }
        return RandomAccessFile(f, "r").use { LyricsTags.read(it.channel) }
    }

    private fun synchsafe(n: Int) = byteArrayOf((n shr 21 and 0x7F).toByte(), (n shr 14 and 0x7F).toByte(), (n shr 7 and 0x7F).toByte(), (n and 0x7F).toByte())
    private fun be(n: Int) = ByteBuffer.allocate(4).putInt(n).array()
    private fun le(n: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array()

    private fun id3(vararg frames: Pair<String, ByteArray>): ByteArray {
        val body = ByteArrayOutputStream()
        // A big picture frame first, to check it's skipped over.
        body.write("APIC".toByteArray()); body.write(synchsafe(5000)); body.write(byteArrayOf(0, 0)); body.write(ByteArray(5000))
        for ((id, data) in frames) {
            body.write(id.toByteArray()); body.write(synchsafe(data.size)); body.write(byteArrayOf(0, 0)); body.write(data)
        }
        val b = body.toByteArray()
        return "ID3".toByteArray() + byteArrayOf(4, 0, 0) + synchsafe(b.size) + b + byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0, 0)
    }

    @Test fun readsUslt() {
        val text = "[00:01.00]Hello\n[00:03.00]World"
        val frame = byteArrayOf(3) + "eng".toByteArray() + byteArrayOf(0) + text.toByteArray()
        val l = assertNotNull(read(id3("USLT" to frame)))
        assertTrue(l.synced)
        assertEquals(listOf("Hello", "World"), l.lines.map { it.text })
    }

    @Test fun readsUtf16Uslt() {
        val frame = byteArrayOf(1) + "eng".toByteArray() + "desc".toByteArray(Charsets.UTF_16) + byteArrayOf(0, 0) + "Plain words".toByteArray(Charsets.UTF_16)
        val l = assertNotNull(read(id3("USLT" to frame)))
        assertFalse(l.synced)
        assertEquals("Plain words", l.lines.single().text)
    }

    @Test fun prefersSylt() {
        val uslt = byteArrayOf(3) + "eng".toByteArray() + byteArrayOf(0) + "Unsynced".toByteArray()
        val sylt = ByteArrayOutputStream().apply {
            write(byteArrayOf(3) + "eng".toByteArray() + byteArrayOf(2, 1) + byteArrayOf(0))
            write("One".toByteArray()); write(0); write(be(1000))
            write("Two".toByteArray()); write(0); write(be(2500))
        }.toByteArray()
        val l = assertNotNull(read(id3("USLT" to uslt, "SYLT" to sylt)))
        assertTrue(l.synced)
        assertEquals(listOf(1000L to "One", 2500L to "Two"), l.lines.map { it.startMs to it.text })
    }

    @Test fun readsFlac() {
        val comment = "LYRICS=[00:00.50]Flac line"
        val block = le(3) + "abc".toByteArray() + le(2) + le(9) + "TITLE=Hey".toByteArray() + le(comment.length) + comment.toByteArray()
        val streamInfo = byteArrayOf(0, 0, 0, 34) + ByteArray(34)
        val vc = byteArrayOf(0x84.toByte(), 0, 0, block.size.toByte()) + block
        val l = assertNotNull(read("fLaC".toByteArray() + streamInfo + vc + ByteArray(16)))
        assertEquals("Flac line", l.lines.single().text)
    }

    @Test fun readsOggVorbis() {
        fun page(packet: ByteArray): ByteArray {
            val segs = ArrayList<Byte>()
            var left = packet.size
            while (left >= 255) { segs += 255.toByte(); left -= 255 }
            segs += left.toByte()
            return "OggS".toByteArray() + ByteArray(22) + byteArrayOf(segs.size.toByte()) + segs.toByteArray() + packet
        }
        val ident = byteArrayOf(1) + "vorbis".toByteArray() + ByteArray(23)
        val long = "UNSYNCEDLYRICS=" + "word ".repeat(80)
        val comments = byteArrayOf(3) + "vorbis".toByteArray() + le(0) + le(1) + le(long.length) + long.toByteArray() + byteArrayOf(1)
        val l = assertNotNull(read(page(ident) + page(comments)))
        assertEquals("word ".repeat(80).trim(), l.lines.single().text)
    }

    @Test fun readsMp4() {
        fun box(type: String, body: ByteArray) = be(8 + body.size) + type.toByteArray(Charsets.ISO_8859_1) + body
        val data = box("data", be(1) + be(0) + "[00:02.00]M4A line".toByteArray())
        val ilst = box("ilst", box("\u00A9nam", box("data", be(1) + be(0) + "Name".toByteArray())) + box("\u00A9lyr", data))
        val meta = box("meta", be(0) + box("hdlr", ByteArray(25)) + ilst)
        val moov = box("moov", box("mvhd", ByteArray(100)) + box("udta", meta))
        val file = box("ftyp", "M4A ".toByteArray() + be(0)) + box("mdat", ByteArray(300)) + moov
        val l = assertNotNull(read(file))
        assertEquals(2000L, l.lines.single().startMs)
    }

    @Test fun noLyrics() {
        assertNull(read(id3()))
        assertNull(read(ByteArray(3)))
    }

    @Test fun decodesLyricsFiles() {
        val lrc = "[00:01.00]Café"
        assertEquals(lrc, decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + lrc.toByteArray(Charsets.UTF_16LE)))
        assertEquals(lrc, decode(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + lrc.toByteArray()))
        assertEquals(lrc, decode(lrc.toByteArray(charset("windows-1252"))))
        assertEquals(lrc, decode(lrc.toByteArray()))
        assertTrue(LrcParser.parse(decode(lrc.toByteArray(Charsets.UTF_16LE).let { byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + it }), LyricsSource.Folder)!!.synced)
    }

    @Test fun matchesNames() {
        assertEquals(LyricsFolder.simple("01 - Boiling Point"), LyricsFolder.simple("01. boiling point"))
        assertEquals("thenoodlesboilingpoint", LyricsFolder.simple("The Noodles - Boiling Point"))
    }

    @Test fun readsItunesStyleId3v24() {
        // ID3v2.4 with frame sizes written the v2.3 way (not synchsafe), a big cover first.
        val text = "[00:01.00]Found me\n[00:03.00]At last"
        val uslt = byteArrayOf(3) + "eng".toByteArray() + byteArrayOf(0) + text.toByteArray()
        val body = ByteArrayOutputStream().apply {
            write("APIC".toByteArray()); write(be(5000)); write(byteArrayOf(0, 0)); write(ByteArray(5000) { if (it < 2600) 0 else 0x41 }) // blank bytes inside the picture must not look like padding
            write("USLT".toByteArray()); write(be(uslt.size)); write(byteArrayOf(0, 0)); write(uslt)
            write(ByteArray(64))
        }.toByteArray()
        val file = "ID3".toByteArray() + byteArrayOf(4, 0, 0) + synchsafe(body.size) + body + byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0, 0)
        val l = assertNotNull(read(file))
        assertEquals(listOf("Found me", "At last"), l.lines.map { it.text })
    }

    @Test fun framesFromThePlayer() {
        val uslt = byteArrayOf(1) + "eng".toByteArray() + byteArrayOf(0, 0) + "[00:02.00]From the player".toByteArray(Charsets.UTF_16)
        assertEquals("From the player", LyricsTags.fromFrame("USLT", uslt)!!.lines.single().text)
        assertEquals("Vorbis", LyricsTags.fromText("lyrics", "[00:01.00]Vorbis")!!.lines.single().text)
        assertNull(LyricsTags.fromText("TITLE", "Not lyrics"))
    }

    @Test fun lenientTimestamps() {
        val l = assertNotNull(LrcParser.parse("[00:01,50]Comma\n[00:03.4567]Long\n\u200B[00:05.00]Zero width\n[ 00:07.00 ]Spaced\n[00:09:50]Colon\n[1:00:10.00]Hour", LyricsSource.Embedded))
        assertTrue(l.synced)
        assertEquals(listOf(1500L, 3456L, 5000L, 7000L, 9500L, 3_610_000L), l.lines.map { it.startMs })
    }

    @Test fun syltTimedInMpegFrames() {
        val sylt = ByteArrayOutputStream().apply {
            write(byteArrayOf(0) + "eng".toByteArray() + byteArrayOf(1, 1) + byteArrayOf(0))
            write("First".toByteArray()); write(0); write(be(100))
            write("Second".toByteArray()); write(0); write(be(200))
        }.toByteArray()
        val plain = byteArrayOf(3) + "eng".toByteArray() + byteArrayOf(0) + "First\nSecond".toByteArray()
        // id3() puts an MPEG-1 Layer III, 44.1 kHz frame header after the tag: 1152 / 44100 s a frame.
        val l = assertNotNull(read(id3("USLT" to plain, "SYLT" to sylt)))
        assertTrue(l.synced)
        assertEquals(listOf(2612L, 5224L), l.lines.map { it.startMs })
    }

    @Test
    fun musicNotesAreBreaks() {
        val l = LrcParser.parse("[00:01.00]One\n[00:05.00]♪\n[00:09.00]♪ ♫\n[00:12.00]🎵🎶\n[00:20.00]♪ Two and a half ♪\n[00:30.00]♪\n[00:35.00]♪", LyricsSource.Sidecar)!!
        assertEquals(listOf("One", "", "Two and a half"), l.lines.map { it.text })
        assertEquals(5_000L, l.lines[1].startMs)
        assertEquals(30_000L, l.endMs)
        // The end is one break too.
        assertEquals(listOf(30_000L), l.withOutro(400_000).lines.drop(3).map { it.startMs })
        assertEquals(listOf("One", "", "Two"), LrcParser.parse("One\n♪\n\n♫\nTwo ♪", LyricsSource.Sidecar)!!.lines.map { it.text })
    }
}
