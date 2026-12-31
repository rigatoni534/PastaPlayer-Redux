package com.rigatoni534.pastaplayer.stats

import com.rigatoni534.pastaplayer.sync.Sync
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.music.albumArtUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** What counts as listening to a song, and as skipping it. */
object ListeningRules {
    /** Heard for 30 seconds, or half of it if it's shorter than a minute. */
    fun isPlay(listenedMs: Long, durationMs: Long): Boolean =
        listenedMs >= if (durationMs in 1 until 60_000) durationMs / 2 else 30_000

    /** Moved on by hand to a later song before hearing half of this one. */
    fun isSkip(listenedMs: Long, durationMs: Long, byHand: Boolean, goingBack: Boolean): Boolean =
        byHand && !goingBack && (durationMs <= 0 || listenedMs < durationMs / 2)
}

/** A stretch of time to look back over. */
enum class StatsRange(val label: String, val title: String) {
    Day("Day", "Today"),
    Week("Week", "This week"),
    Month("Month", "This month"),
    Year("Year", "This year");

    /** When it began, in [zone]. */
    fun start(now: LocalDateTime, firstDay: DayOfWeek): LocalDateTime = when (this) {
        Day -> now.toLocalDate()
        Week -> now.toLocalDate().with(TemporalAdjusters.previousOrSame(firstDay))
        Month -> now.toLocalDate().withDayOfMonth(1)
        Year -> now.toLocalDate().withDayOfYear(1)
    }.atStartOfDay()

    /** How many bars its chart has: hours, days, days, months. */
    fun bars(now: LocalDate): Int = when (this) {
        Day -> 24
        Week -> 7
        Month -> now.lengthOfMonth()
        Year -> 12
    }

    /** Which bar a moment falls in. */
    fun barOf(at: LocalDateTime, start: LocalDateTime): Int = when (this) {
        Day -> at.hour
        Week -> (at.toLocalDate().toEpochDay() - start.toLocalDate().toEpochDay()).toInt()
        Month -> at.dayOfMonth - 1
        Year -> at.monthValue - 1
    }
}

/** A song's place in a leaderboard. */
data class SongStat(val songId: Long, val title: String, val artist: String, val albumId: Long, val plays: Int, val listenedMs: Long, val skips: Int) {
    /** Its cover. A song only heard on another device may be in this library too, under an id of its own. */
    fun art(library: LibraryState): Uri? =
        if (albumId >= 0) albumArtUri(albumId) else (library as? LibraryState.Ready)?.song(SongKey(title, artist, "", 0))?.artUri
}

/** Listening time over a [StatsRange]: the total, and each bar's share of it. */
data class RangeStats(val totalMs: Long, val bars: List<Long>)

/** The short version, for Home and More. */
data class ListeningSummary(val todayMs: Long, val weekMs: Long, val allMs: Long, val plays: Int, val top: SongStat?)

/**
 * What's been listened to, kept in a small database ([PlayStore]) that nobody gets but your own
 * devices, if you sync them. [ListeningRecorder] writes it from the playback service; screens read it here.
 */
object ListeningStats {
    /**
     * To be called before anything's on screen. A song that's counted in the background may be the first to need this
     * object, and state that's made while the screen's being put together can't be read by it: the app would crash.
     */
    fun wake(): Int = version

    /** Goes up when something new is written, so screens showing stats load again. Compose state. */
    var version by mutableIntStateOf(0)
        private set

    @Volatile private var store: PlayStore? = null

    fun store(context: Context): PlayStore = store ?: synchronized(this) { store ?: PlayStore(context).also { store = it } }

    private fun open(context: Context): SQLiteDatabase = store(context).db

    /** Something new came in from another device. */
    suspend fun changed() = withContext(Dispatchers.Main) { version++ }

    data class Entry(val songId: Long, val title: String, val artist: String, val albumId: Long, val atMs: Long, val listenedMs: Long, val played: Boolean, val skipped: Boolean, val picked: Boolean = false)

    /** Adds [e], or updates row [row] with it. Returns the row, for updating it as the song goes on. */
    suspend fun write(context: Context, e: Entry, row: Long?): Long = withContext(Dispatchers.IO) { store(context).write(e, row).also { Sync.nudge() } }
        .also { withContext(Dispatchers.Main) { version++ } }

    // Grouped by title and artist rather than id: the phone gives a song a new id when its file moves.
    private const val Songs = "SELECT MAX(song_id), title, artist, MAX(album_id), SUM(played) p, SUM(listened) l, SUM(skipped) s FROM plays GROUP BY title, artist "

    private fun songs(context: Context, tail: String): List<SongStat> =
        open(context).rawQuery(Songs + tail, null).use { c ->
            buildList {
                while (c.moveToNext()) add(SongStat(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3), c.getInt(4), c.getLong(5), c.getInt(6)))
            }
        }

    suspend fun mostPlayed(context: Context, limit: Int = 25) = withContext(Dispatchers.IO) { songs(context, "HAVING p > 0 ORDER BY p DESC, l DESC LIMIT $limit") }
    suspend fun mostListened(context: Context, limit: Int = 25) = withContext(Dispatchers.IO) { songs(context, "HAVING l >= 1000 ORDER BY l DESC LIMIT $limit") }
    suspend fun mostSkipped(context: Context, limit: Int = 25) = withContext(Dispatchers.IO) { songs(context, "HAVING s > 0 ORDER BY s DESC, l ASC LIMIT $limit") }

    /** What was on last, the latest first. */
    suspend fun recentlyPlayed(context: Context, limit: Int = 25) = withContext(Dispatchers.IO) { songs(context, "HAVING p > 0 ORDER BY MAX(at) DESC LIMIT $limit") }

    /** Every listen since [since], for [SuggestionRules]. */
    suspend fun heard(context: Context, since: Long): List<Heard> = withContext(Dispatchers.IO) { store(context).heard(since) }

    suspend fun range(context: Context, range: StatsRange, firstDay: DayOfWeek): RangeStats = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val start = range.start(now, firstDay)
        val bars = LongArray(range.bars(now.toLocalDate()))
        open(context).rawQuery("SELECT at, listened FROM plays WHERE at >= ?", arrayOf(start.atZone(zone).toInstant().toEpochMilli().toString())).use { c ->
            while (c.moveToNext()) {
                val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(c.getLong(0)), zone)
                val i = range.barOf(at, start)
                if (i in bars.indices) bars[i] += c.getLong(1)
            }
        }
        RangeStats(bars.sum(), bars.toList())
    }

    suspend fun summary(context: Context, firstDay: DayOfWeek): ListeningSummary {
        val day = range(context, StatsRange.Day, firstDay).totalMs
        val week = range(context, StatsRange.Week, firstDay).totalMs
        return withContext(Dispatchers.IO) {
            val (all, plays) = open(context).rawQuery("SELECT COALESCE(SUM(listened), 0), COALESCE(SUM(played), 0) FROM plays", null).use { c ->
                c.moveToFirst()
                c.getLong(0) to c.getInt(1)
            }
            ListeningSummary(day, week, all, plays, songs(context, "HAVING p > 0 ORDER BY p DESC, l DESC LIMIT 1").firstOrNull())
        }
    }

    suspend fun clear(context: Context) = withContext(Dispatchers.IO) { store(context).clear().also { Sync.nudge() } }
        .let { withContext(Dispatchers.Main) { version++ } }
}

/** "3 h 12 min", "12 min", "40 s". */
fun listeningTime(ms: Long): String {
    val s = ms / 1000
    val m = s / 60
    return when {
        m >= 60 -> "${m / 60} h" + if (m % 60 > 0) " ${m % 60} min" else ""
        m >= 1 -> "$m min"
        else -> "$s s"
    }
}
