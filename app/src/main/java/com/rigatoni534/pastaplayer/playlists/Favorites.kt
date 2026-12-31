package com.rigatoni534.pastaplayer.playlists

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.pastaplayer.music.SongFinder
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.sync.Sync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Whether a song's a favorite, and since when. One that's been taken off again is remembered too, so other
 * devices take it off instead of bringing it back.
 */
data class Favorite(val song: SongKey, val on: Boolean, val changed: Long) {
    /** Which of two answers about the same song to keep: every device has to pick the same one. */
    fun newerThan(other: Favorite): Boolean = if (changed != other.changed) changed > other.changed else !on && other.on
}

/**
 * The favorites' database. Each song is its own entry, so favorites picked on two devices add up (a
 * playlist is one thing, where the newer copy wins). Slow: use it away from the main thread.
 */
class FavoriteStore(context: Context, file: String = "favorites.db") {
    private class Db(context: Context, file: String) : SQLiteOpenHelper(context, file, null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE favorites (title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL, duration INTEGER NOT NULL, " +
                    "liked INTEGER NOT NULL, changed INTEGER NOT NULL)",
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    private val db = Db(context.applicationContext, file)

    /** Every entry, the ones taken off too. */
    @Synchronized
    fun all(): List<Favorite> =
        db.writableDatabase.rawQuery("SELECT title, artist, album, duration, liked, changed FROM favorites", null).use { c ->
            buildList {
                while (c.moveToNext()) add(Favorite(SongKey(c.getString(0), c.getString(1), c.getString(2), c.getLong(3)), c.getInt(4) != 0, c.getLong(5)))
            }
        }

    @Synchronized
    fun set(song: SongKey, on: Boolean, now: Long = System.currentTimeMillis()) {
        val all = all()
        val (same, others) = all.partition { it.song.matches(song) }
        if (same.isEmpty() && !on || same.isNotEmpty() && same.all { it.on == on }) return
        // Always later than what it replaces, even if a clock is off.
        write(others + Favorite(song, on, maxOf(now, (same.maxOfOrNull { it.changed } ?: 0L) + 1)))
    }

    /** Takes in another device's favorites: the newer answer about each song wins. Says whether anything changed here. */
    @Synchronized
    fun merge(theirs: List<Favorite>): Boolean {
        val mine = all().toMutableList()
        val byName = mine.indices.groupByTo(HashMap()) { mine[it].song.name }
        var news = false
        for (t in theirs) {
            val at = byName[t.song.name]?.firstOrNull { mine[it].song.matches(t.song) }
            if (at == null) {
                byName.getOrPut(t.song.name) { ArrayList() } += mine.size
                mine += t
                news = true
            } else if (t.newerThan(mine[at])) {
                mine[at] = t
                news = true
            }
        }
        if (news) write(mine)
        return news
    }

    private fun write(all: List<Favorite>) {
        val d = db.writableDatabase
        // All or nothing.
        d.beginTransaction()
        try {
            d.delete("favorites", null, null)
            for (f in all) {
                d.insert("favorites", null, ContentValues().apply {
                    put("title", f.song.title)
                    put("artist", f.song.artist)
                    put("album", f.song.album)
                    put("duration", f.song.durationMs)
                    put("liked", if (f.on) 1 else 0)
                    put("changed", f.changed)
                })
            }
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }
}

/** This device's favorites, for the screens. */
object Favorites {
    /** What its page is known by, where a playlist's id would be. */
    const val Id = "favorites"

    /** The newest first. Compose state. */
    var songs by mutableStateOf<List<SongKey>>(emptyList())
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    // One at a time, in the order they were asked for.
    private val line = Dispatchers.IO.limitedParallelism(1)
    @Volatile private var store: FavoriteStore? = null

    /** Told when they've been read or changed (the phone's widgets). */
    var changed: (Context) -> Unit = {}

    fun store(context: Context): FavoriteStore = store ?: synchronized(this) { store ?: FavoriteStore(context).also { store = it } }

    // Looked up by name, so a long list of hearts costs no more than a short one.
    private val finder by derivedStateOf { SongFinder(songs) { it } }

    operator fun contains(song: SongKey) = finder.find(song) != null

    /** As its page shows it: like a playlist. */
    fun asPlaylist() = Playlist(Id, "Favorites", songs, changed = 0)

    /** Reads them (again, after a sync). */
    fun load(context: Context) = edit(context, tell = false) { }

    fun set(context: Context, song: SongKey, on: Boolean) = edit(context) { it.set(song, on) }

    /** A whole album at once. The first of [all] comes first on the favorites' page. */
    fun setAll(context: Context, all: List<SongKey>, on: Boolean) = edit(context) { s ->
        val now = System.currentTimeMillis()
        all.asReversed().forEachIndexed { i, song -> s.set(song, on, now + i) }
    }

    private fun edit(context: Context, tell: Boolean = true, how: (FavoriteStore) -> Unit) {
        val app = context.applicationContext
        scope.launch {
            songs = withContext(line) {
                val s = store(app)
                how(s)
                s.all().filter { it.on }.sortedByDescending { it.changed }.map { it.song }.distinct()
            }
            changed(app)
            if (tell) Sync.nudge()
        }
    }
}
