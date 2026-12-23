package com.rigatoni534.pastaplayer.extras

import com.rigatoni534.pastaplayer.lyrics.CarbonaraSync
import com.rigatoni534.pastaplayer.lyrics.LyricsTags
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The songs in the repository are the ones the app expects, and their lyrics work. */
class PastaSongsTest {
    private val folder = File("../songs")

    @Test fun filesAreTheListedOnes() {
        assertEquals(PastaTracks.map { it.file }.sorted(), folder.list()!!.filter { it.endsWith(".mp3") }.sorted())
        for (t in PastaTracks) {
            val bytes = File(folder, t.file).readBytes()
            assertEquals(t.size, bytes.size, t.file)
            assertEquals(t.sha256, MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }, t.file)
        }
    }

    @Test fun lyricsAreTimedToTheWord() {
        val found = PastaTracks.mapNotNull { t -> Files.newByteChannel(File(folder, t.file).toPath()).use(LyricsTags::read)?.let { t.file to it } }.toMap()
        assertEquals(7, found.size)
        for ((name, l) in found) {
            assertTrue(l.synced, name)
            assertTrue(l.lines.filter { !it.isBreak }.all { it.words.isNotEmpty() }, name)
        }
        // "We're at the boiling point (boiling point)": the answer is timed on its own, after the line.
        val l = found.getValue("boiling-point.mp3")
        val s = CarbonaraSync(l.lines) { l.endOf(it, 100_000) }
        val i = l.lines.indexOfFirst { "boiling point (" in it.text }
        assertEquals(5, s.words(i).size)
        assertEquals(2, s.backing(i).size)
        assertTrue(s.words(i).last().startMs < s.backing(i).first().startMs)
        assertEquals(27_690L, s.words(i).first().startMs)
    }
}
