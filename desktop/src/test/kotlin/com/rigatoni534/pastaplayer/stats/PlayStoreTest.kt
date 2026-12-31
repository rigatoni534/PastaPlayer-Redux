package com.rigatoni534.pastaplayer.stats

import android.content.Context
import java.io.File
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayStoreTest {
    private fun store(name: String = UUID.randomUUID().toString()) = PlayStore(Context.app, "$name.db")
    private fun entry(title: String, at: Long, listened: Long = 40_000) = ListeningStats.Entry(7, title, "Someone", 3, at, listened, played = true, skipped = false)
    private fun PlayStore.titles() = since(0).plays.map { it.title }.sorted()

    @Test fun upgradesWhatWasThere() {
        val name = UUID.randomUUID().toString()
        val file = File(Context.app.filesDir, "$name.db").apply { parentFile.mkdirs() }
        DriverManager.getConnection("jdbc:sqlite:${file.path}").use { c ->
            c.createStatement().use { s ->
                s.execute(
                    "CREATE TABLE plays (id INTEGER PRIMARY KEY AUTOINCREMENT, song_id INTEGER NOT NULL, title TEXT NOT NULL, " +
                        "artist TEXT NOT NULL, album_id INTEGER NOT NULL, at INTEGER NOT NULL, listened INTEGER NOT NULL, " +
                        "played INTEGER NOT NULL, skipped INTEGER NOT NULL)",
                )
                s.execute("CREATE INDEX plays_at ON plays(at)")
                for (i in 1..3) s.execute("INSERT INTO plays (song_id, title, artist, album_id, at, listened, played, skipped) VALUES ($i, 'Song $i', 'Someone', 1, ${i * 100}, 40000, 1, 0)")
                s.execute("PRAGMA user_version = 1")
            }
        }
        val plays = store(name).since(0).plays
        assertEquals(listOf("Song 1", "Song 2", "Song 3"), plays.map { it.title })
        assertEquals(3, plays.map { it.uid }.toSet().size)
        assertTrue(plays.all { it.uid.length == 32 })
        // Only once: opened again, they're the same.
        val again = store(name)
        assertEquals(plays, again.since(0).plays)
        assertEquals(3, again.last)
        // And there's a copy from before, just as it was.
        DriverManager.getConnection("jdbc:sqlite:${file.path}.v1").use { c ->
            c.createStatement().use { s ->
                s.executeQuery("PRAGMA user_version").use { it.next(); assertEquals(1, it.getInt(1)) }
                s.executeQuery("SELECT COUNT(*), SUM(listened) FROM plays").use { it.next(); assertEquals(3, it.getInt(1)); assertEquals(120_000, it.getInt(2)) }
            }
        }
    }

    @Test fun remembersWhatWasPicked() {
        val a = store()
        val b = store()
        a.write(entry("One", 100).copy(picked = true), null, now = 100)
        // Through a version that doesn't know about picking, then straight from the one that does.
        b.merge(a.since(0).plays.map { it.copy(picked = false) }, 0)
        assertFalse(b.heard(0).single().picked)
        b.merge(a.since(0).plays, 0)
        assertTrue(b.heard(0).single().picked)
        assertTrue(a.heard(0).single().picked)
        assertTrue(a.heard(101).isEmpty())
    }

    @Test fun mergesBothWaysOnce() {
        val a = store()
        val b = store()
        val row = a.write(entry("One", 100), null, now = 100)
        b.write(entry("Two", 200), null, now = 200)
        assertTrue(b.merge(a.since(0).plays, a.cleared))
        assertTrue(a.merge(b.since(0).plays, b.cleared))
        assertEquals(listOf("One", "Two"), a.titles())
        assertEquals(listOf("One", "Two"), b.titles())
        assertFalse(b.merge(a.since(0).plays, a.cleared))
        assertFalse(a.merge(b.since(0).plays, b.cleared))
        // The song goes on: the same play, longer, and only that is new.
        val seen = a.last
        a.write(entry("One", 100, listened = 70_000), row, now = 130)
        val news = a.since(seen).plays
        assertEquals(listOf(70_000L), news.map { it.listenedMs })
        b.merge(news, 0)
        assertEquals(70_000L, b.since(0).plays.single { it.title == "One" }.listenedMs)
    }

    @Test fun clearingTravels() {
        val a = store()
        val b = store()
        a.write(entry("Old", 100), null, now = 100)
        b.merge(a.since(0).plays, a.cleared)
        val seen = a.last
        a.clear(now = 500)
        a.write(entry("New", 600), null, now = 600)
        // The old one doesn't come back from the other device.
        a.merge(b.since(0).plays, b.cleared)
        assertEquals(listOf("New"), a.titles())
        b.merge(a.since(seen).plays, a.cleared)
        assertEquals(listOf("New"), b.titles())
    }

    @Test fun comesInPages() {
        val a = store()
        for (i in 1..5) a.write(entry("Song $i", i * 100L), null)
        val first = a.since(0, limit = 3)
        assertTrue(first.more)
        val rest = a.since(first.upTo, limit = 3)
        assertFalse(rest.more)
        assertEquals(listOf("Song 1", "Song 2", "Song 3", "Song 4", "Song 5"), (first.plays + rest.plays).map { it.title })
        assertEquals(a.last, rest.upTo)
    }
}
