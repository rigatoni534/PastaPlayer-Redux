package com.rigatoni534.pastaplayer.sync

import com.rigatoni534.pastaplayer.music.SongKey
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.IOException

class SavedTest {
    @get:Rule val folder = TemporaryFolder()

    private val file = ByteArray(700_000) { (it % 251).toByte() }
    private val mb = 1024L * 1024

    /** A device with one song, which can break off partway. */
    private inner class Phone(var bytes: ByteArray = file) : SaveSource {
        var breakAfter = Int.MAX_VALUE
        var has = true
        var words: String? = "[00:01.00]la"
        var lyricsFail = false
        val asked = ArrayList<Long>()

        override fun open(from: String, at: Long): SavePart {
            if (!has) throw NotThere()
            asked += at
            if (at >= bytes.size) throw FileChanged()
            val rest = bytes.copyOfRange(at.toInt(), bytes.size)
            return SavePart(bytes.size.toLong(), at, ByteArrayInputStream(rest.copyOf(minOf(rest.size, breakAfter))))
        }

        override fun cover(from: String) = byteArrayOf(1, 2, 3)

        override suspend fun lyrics(from: String): String? = if (lyricsFail) throw IOException("Slow") else words
    }

    private fun wish(title: String, from: String = "phone/1", album: String = "Album") = SaveWish(SongKey(title, "Artist", album, 200_000), "", 1, from)

    private fun saver(store: SavedStore, source: SaveSource, usable: Long = 2_000 * mb) = Saver(store, source, { usable }, { 8_000 * mb })

    @Test fun aWholeSongIsKeptAndSurvivesARestart() = runBlocking {
        val dir = folder.newFolder()
        val store = SavedStore(dir)
        store.add(listOf(wish("One")))
        val n = store.next()!!.n
        assertEquals(SaveResult.Done, saver(store, Phone()).save(n))
        val again = SavedStore(dir)
        assertTrue(again.get(n)!!.done)
        assertArrayEquals(file, again.song(n).readBytes())
        assertEquals("[00:01.00]la", again.lyrics(n).readText())
        assertArrayEquals(byteArrayOf(1, 2, 3), again.cover(n).readBytes())
        assertNull(again.next())
    }

    @Test fun whatBreaksOffGoesOnFromThere() = runBlocking {
        val store = SavedStore(folder.newFolder())
        store.add(listOf(wish("One")))
        val n = store.next()!!.n
        val phone = Phone().apply { breakAfter = 300_000 }
        assertTrue(saver(store, phone).save(n) is SaveResult.Unreachable)
        assertFalse(store.get(n)!!.done)
        assertEquals(300_000L, store.part(n).length())
        phone.breakAfter = Int.MAX_VALUE
        assertEquals(SaveResult.Done, saver(store, phone).save(n))
        assertEquals(listOf(0L, 300_000L), phone.asked)
        assertArrayEquals(file, store.song(n).readBytes())
    }

    @Test fun aFileThatChangedStartsOver() = runBlocking {
        val store = SavedStore(folder.newFolder())
        store.add(listOf(wish("One")))
        val n = store.next()!!.n
        val phone = Phone().apply { breakAfter = 300_000 }
        saver(store, phone).save(n)
        phone.breakAfter = Int.MAX_VALUE
        phone.bytes = ByteArray(500_000) { 7 }
        assertEquals(SaveResult.Done, saver(store, phone).save(n))
        assertArrayEquals(phone.bytes, store.song(n).readBytes())
    }

    @Test fun aSongCutShortLaterIsNotBelieved() = runBlocking {
        val dir = folder.newFolder()
        val store = SavedStore(dir)
        store.add(listOf(wish("One")))
        val n = store.next()!!.n
        saver(store, Phone()).save(n)
        store.song(n).writeBytes(ByteArray(5))
        assertFalse(SavedStore(dir).get(n)!!.done)
    }

    @Test fun roomIsAlwaysLeftForTheTv() = runBlocking {
        assertEquals(500 * mb, SaveRoom.reserve(4_000 * mb))
        assertEquals(1_000 * mb, SaveRoom.reserve(20_000 * mb))
        val store = SavedStore(folder.newFolder())
        store.add(listOf(wish("One")))
        val n = store.next()!!.n
        assertEquals(SaveResult.Full, saver(store, Phone(), usable = 500 * mb + 100).save(n))
        assertFalse(store.get(n)!!.done)
        assertFalse(store.song(n).exists())
    }

    @Test fun oneThatsGoneSaysSoAndOneThatsSlowWithItsWordsGoesWithout() = runBlocking {
        val store = SavedStore(folder.newFolder())
        store.add(listOf(wish("One")))
        val n = store.next()!!.n
        assertEquals(SaveResult.Missing, saver(store, Phone().apply { has = false }).save(n))
        val saver = saver(store, Phone().apply { lyricsFail = true })
        assertTrue(saver.save(n) is SaveResult.Unreachable)
        assertTrue(saver.save(n) is SaveResult.Unreachable)
        assertEquals(SaveResult.Done, saver.save(n))
        assertFalse(store.lyrics(n).exists())
    }

    @Test fun theSameSongIsQueuedOnceAndRemovingTakesItsFiles() = runBlocking {
        val dir = folder.newFolder()
        val store = SavedStore(dir)
        store.add(listOf(wish("One"), wish("Two", "phone/2")))
        store.add(listOf(wish("one ", "pc/9")))
        assertEquals(2, store.all().size)
        assertEquals(listOf("pc/9", "phone/1"), store.all()[0].from)
        // The one whose device is here comes first.
        assertEquals("Two", store.next(here = { false })!!.let { store.next(skip = setOf(it.n))!!.key.title })
        assertEquals("One", store.next(here = { it == "pc" })!!.key.title)
        val n = store.match(SongKey("ONE", "artist", "Album", 201_000))!!.n
        saver(store, Phone()).save(n)
        store.remove(setOf(n))
        assertFalse(store.song(n).exists() || store.cover(n).exists() || store.lyrics(n).exists())
        store.add(listOf(wish("Three")))
        // A number is never used twice.
        assertTrue(store.all().all { it.n != n })
        assertNotNull(SavedStore(dir).match(SongKey("Three", "Artist", "Album", 200_000)))
    }
}
