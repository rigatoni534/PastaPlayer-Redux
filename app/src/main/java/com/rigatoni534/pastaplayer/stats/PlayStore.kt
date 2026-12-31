package com.rigatoni534.pastaplayer.stats

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.UUID

/** A play as other devices get it. Ids of songs and albums stay behind: they only mean something on one device. */
data class Play(
    /** Made once, and the same on every device. */
    val uid: String,
    /** The device it was heard on; empty for this one. */
    val device: String,
    val title: String,
    val artist: String,
    val atMs: Long,
    val listenedMs: Long,
    val played: Boolean,
    val skipped: Boolean,
    /** When it was last written: a play is written again and again while its song goes on. */
    val changed: Long,
    /** Chosen by hand. Versions up to 1.5.4 don't say. */
    val picked: Boolean = false,
)

/** Some plays, and how far along the store they go: ask for what comes after [upTo] next. */
data class PlayPage(val plays: List<Play>, val upTo: Long, val more: Boolean)

/**
 * The statistics' database. Everything written gets the next number ([PlayPage.upTo]), wherever it
 * came from, so another device only has to remember the last number it's seen to know what's new.
 * Slow: use it away from the main thread.
 */
class PlayStore(context: Context, file: String = "listening.db") {
    private class Db(context: Context, file: String) : SQLiteOpenHelper(context, file, null, 3) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE plays (id INTEGER PRIMARY KEY AUTOINCREMENT, song_id INTEGER NOT NULL, title TEXT NOT NULL, " +
                    "artist TEXT NOT NULL, album_id INTEGER NOT NULL, at INTEGER NOT NULL, listened INTEGER NOT NULL, " +
                    "played INTEGER NOT NULL, skipped INTEGER NOT NULL)",
            )
            db.execSQL("CREATE INDEX plays_at ON plays(at)")
            onUpgrade(db, 1, 3)
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                db.execSQL("ALTER TABLE plays ADD COLUMN uid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE plays ADD COLUMN device TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE plays ADD COLUMN changed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE plays ADD COLUMN seq INTEGER NOT NULL DEFAULT 0")
                // What's there already gets an id once, now.
                db.execSQL("UPDATE plays SET uid = lower(hex(randomblob(16))), changed = at, seq = id")
                db.execSQL("CREATE UNIQUE INDEX plays_uid ON plays(uid)")
                db.execSQL("CREATE INDEX plays_seq ON plays(seq)")
                db.execSQL("CREATE TABLE marks (name TEXT PRIMARY KEY NOT NULL, value INTEGER NOT NULL)")
                db.execSQL("INSERT INTO marks SELECT 'seq', COALESCE(MAX(seq), 0) FROM plays")
                db.execSQL("INSERT INTO marks VALUES ('cleared', 0)")
            }
            if (oldVersion < 3) db.execSQL("ALTER TABLE plays ADD COLUMN picked INTEGER NOT NULL DEFAULT 0")
        }
    }

    private val helper: Db

    init {
        val app = context.applicationContext
        keepOld(app.getDatabasePath(file))
        helper = Db(app, file)
    }

    internal val db: SQLiteDatabase get() = helper.writableDatabase

    private fun mark(name: String): Long = db.rawQuery("SELECT value FROM marks WHERE name = ?", arrayOf(name)).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
    private fun mark(name: String, value: Long) { db.update("marks", ContentValues().apply { put("value", value) }, "name = ?", arrayOf(name)) }
    private fun next(): Long = (mark("seq") + 1).also { mark("seq", it) }

    /** The number of the last thing written. */
    @get:Synchronized val last: Long get() = mark("seq")
    /** When the statistics were last cleared: nothing from before then counts any more, on any device. */
    @get:Synchronized val cleared: Long get() = mark("cleared")

    private fun <T> together(block: () -> T): T {
        val d = db
        d.beginTransaction()
        try {
            return block().also { d.setTransactionSuccessful() }
        } finally {
            d.endTransaction()
        }
    }

    /** Adds [e], or updates row [row] with it. Returns the row. */
    @Synchronized
    fun write(e: ListeningStats.Entry, row: Long?, now: Long = System.currentTimeMillis()): Long = together {
        val v = ContentValues().apply {
            put("song_id", e.songId)
            put("title", e.title)
            put("artist", e.artist)
            put("album_id", e.albumId)
            put("at", e.atMs)
            put("listened", e.listenedMs)
            put("played", if (e.played) 1 else 0)
            put("skipped", if (e.skipped) 1 else 0)
            put("picked", if (e.picked) 1 else 0)
            put("changed", now)
            put("seq", next())
        }
        if (row != null) {
            db.update("plays", v, "id = ?", arrayOf(row.toString()))
            row
        } else {
            v.put("uid", UUID.randomUUID().toString())
            db.insert("plays", null, v)
        }
    }

    /** What was written after number [seq], oldest first. */
    @Synchronized
    fun since(seq: Long, limit: Int = 2_000): PlayPage {
        var upTo = seq
        val plays = db.rawQuery(
            "SELECT seq, uid, device, title, artist, at, listened, played, skipped, changed, picked FROM plays WHERE seq > ? ORDER BY seq LIMIT $limit",
            arrayOf(seq.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    upTo = c.getLong(0)
                    add(Play(c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getLong(5), c.getLong(6), c.getInt(7) != 0, c.getInt(8) != 0, c.getLong(9), c.getInt(10) != 0))
                }
            }
        }
        val more = plays.size == limit
        return PlayPage(plays, if (more) upTo else maxOf(upTo, last), more)
    }

    /** Takes in another device's plays: ones that aren't here, or newer copies. Says whether anything changed. */
    @Synchronized
    fun merge(plays: List<Play>, theirCleared: Long): Boolean = together {
        var news = false
        if (theirCleared > cleared) {
            clearUpTo(theirCleared)
            news = true
        }
        val from = cleared
        for (p in plays) {
            if (p.atMs <= from || p.uid.isEmpty()) continue
            val here = db.rawQuery("SELECT changed FROM plays WHERE uid = ?", arrayOf(p.uid)).use { c -> if (c.moveToFirst()) c.getLong(0) else null }
            if (here != null && here >= p.changed) {
                // The same play by way of an older version loses that it was picked: take it from whoever still knows.
                if (here == p.changed && p.picked) db.update("plays", ContentValues().apply { put("picked", 1) }, "uid = ?", arrayOf(p.uid))
                continue
            }
            val v = ContentValues().apply {
                put("title", p.title)
                put("artist", p.artist)
                put("at", p.atMs)
                put("listened", p.listenedMs)
                put("played", if (p.played) 1 else 0)
                put("skipped", if (p.skipped) 1 else 0)
                put("picked", if (p.picked) 1 else 0)
                put("changed", p.changed)
                put("seq", next())
            }
            if (here != null) db.update("plays", v, "uid = ?", arrayOf(p.uid))
            else {
                v.put("uid", p.uid)
                v.put("device", p.device)
                v.put("song_id", -1L)
                v.put("album_id", -1L)
                db.insert("plays", null, v)
            }
            news = true
        }
        news
    }

    /** Every listen since [since], oldest first: what suggestions are made from. */
    @Synchronized
    fun heard(since: Long): List<Heard> =
        db.rawQuery("SELECT title, artist, at, played, skipped, picked FROM plays WHERE at >= ? ORDER BY at", arrayOf(since.toString())).use { c ->
            buildList {
                while (c.moveToNext()) add(Heard(c.getString(0), c.getString(1), c.getLong(2), c.getInt(3) != 0, c.getInt(4) != 0, c.getInt(5) != 0))
            }
        }

    @Synchronized
    fun clear(now: Long = System.currentTimeMillis()) = together { clearUpTo(maxOf(now, cleared + 1)) }

    private fun clearUpTo(at: Long) {
        db.delete("plays", "at <= ?", arrayOf(at.toString()))
        mark("cleared", at)
        next()
    }

    companion object {
        /**
         * Copies the statistics as they were before there was sync, once, next to the ones in use
         * ("listening.db.v1"), before anything opens and changes them. Android has no other copy to
         * go back to. Everything that belongs to the database is copied: what was written last can
         * still be in its log.
         */
        internal fun keepOld(file: File) {
            val copy = File(file.path + ".v1")
            if (!file.exists() || copy.exists() || version(file) >= 2) return
            val parts = listOf("-wal", "-journal", "").filter { File(file.path + it).exists() }
            // The database itself goes last and gets its name when it's whole, so a copy that's there is a good one.
            for (part in parts) {
                val to = File(copy.path + part)
                val half = File(to.path + ".part")
                File(file.path + part).copyTo(half, overwrite = true)
                if (!half.renameTo(to)) throw IOException("Couldn't keep a copy of the statistics")
            }
        }

        /** The version in a database's file, without opening it. */
        private fun version(file: File): Int = RandomAccessFile(file, "r").use { if (it.length() < 64) 0 else { it.seek(60); it.readInt() } }
    }
}
