package com.rigatoni534.pastaplayer.music

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A song on the phone, as MediaStore knows it. */
data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val albumArtist: String,
    val durationMs: Long,
    /** Track number within its disc (0 when unknown). */
    val track: Int,
    val disc: Int,
    val year: Int,
    /** When it was added to the phone, in seconds since 1970. */
    val dateAdded: Long,
    val uri: Uri,
) {
    val artUri: Uri get() = albumArtUri(albumId)
}

data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val year: Int,
    /** In track order. */
    val songs: List<Song>,
) {
    val artUri: Uri get() = albumArtUri(id)
    val durationMs: Long get() = songs.sumOf { it.durationMs }
}

data class Artist(
    val name: String,
    /** Newest first. */
    val albums: List<Album>,
    /** By album (newest first), then track. */
    val songs: List<Song>,
)

/** What the library knows right now. */
sealed interface LibraryState {
    /** The app hasn't been allowed to read music yet. */
    data object NeedsPermission : LibraryState
    data object Loading : LibraryState
    data class Ready(
        /** A to Z by title. */
        val songs: List<Song>,
        /** A to Z by title. */
        val albums: List<Album>,
        /** A to Z by name. */
        val artists: List<Artist>,
    ) : LibraryState {
        private val songsById by lazy { songs.associateBy { it.id } }
        private val albumsById by lazy { albums.associateBy { it.id } }
        private val artistsByName by lazy { artists.associateBy { it.name } }
        fun song(id: Long) = songsById[id]
        fun album(id: Long) = albumsById[id]
        fun artist(name: String) = artistsByName[name] ?: artists.firstOrNull { it.name.equals(name, ignoreCase = true) }

        /** Albums with the newest additions first. */
        val recentAlbums: List<Album> by lazy {
            albums.sortedByDescending { a -> a.songs.maxOfOrNull { it.dateAdded } ?: 0L }
        }
    }
}

/** MediaStore's cover picture for an album (the system makes and caches these). */
fun albumArtUri(albumId: Long): Uri =
    ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)

/** Formats a length like 3:07 or 1:02:45. */
fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/**
 * The songs on this phone. Reads MediaStore (so it sees everything the system has indexed),
 * sorts it into albums and artists, and rescans by itself when music is added or removed.
 */
object MusicLibrary {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow<LibraryState>(LibraryState.Loading)
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    private var observer: ContentObserver? = null
    private var scanJob: Job? = null

    /** The permission that lets the app read music: audio only on Android 13+, storage before. */
    val permission: String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun hasPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Call when the app comes to the front (and after the permission is granted). */
    fun refresh(context: Context) {
        val app = context.applicationContext
        if (!hasPermission(app)) {
            _state.value = LibraryState.NeedsPermission
            return
        }
        watch(app)
        scan(app)
    }

    private fun scan(context: Context, wait: Long = 0) {
        scanJob?.cancel()
        scanJob = scope.launch {
            if (wait > 0) delay(wait)
            if (_state.value !is LibraryState.Ready) _state.value = LibraryState.Loading
            val songs = runCatching { withContext(Dispatchers.IO) { query(context) } }.getOrElse { emptyList() }
            _state.value = withContext(Dispatchers.Default) { organize(songs) }
        }
    }

    /** Sorts the songs again (say, after the artist separators change). */
    fun reorganize() {
        val ready = _state.value as? LibraryState.Ready ?: return
        scope.launch { _state.value = withContext(Dispatchers.Default) { organize(ready.songs) } }
    }

    /** Rescans a moment after MediaStore changes (it sends many changes in a row while it indexes). */
    private fun watch(context: Context) {
        if (observer != null) return
        val o = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = scan(context, wait = 1500)
        }
        context.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, o)
        observer = o
    }

    private fun query(context: Context): List<Song> {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.ALBUM_ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        // Music only (no ringtones or voice notes), and nothing shorter than 10 seconds.
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 10000"
        val out = ArrayList<Song>()
        context.contentResolver.query(collection, projection, selection, null, null)?.use { c ->
            val id = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val title = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val album = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val albumArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ARTIST)
            val duration = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val track = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val year = c.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val added = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            while (c.moveToNext()) {
                val songId = c.getLong(id)
                val artistName = c.getString(artist).clean() ?: UnknownArtist
                // TRACK is disc * 1000 + track.
                val rawTrack = c.getInt(track)
                out += Song(
                    id = songId,
                    title = c.getString(title).clean() ?: "Untitled",
                    artist = artistName,
                    album = c.getString(album).clean() ?: UnknownAlbum,
                    albumId = c.getLong(albumId),
                    albumArtist = c.getString(albumArtist).clean() ?: artistName,
                    durationMs = c.getLong(duration),
                    track = rawTrack % 1000,
                    disc = rawTrack / 1000,
                    year = c.getInt(year),
                    dateAdded = c.getLong(added),
                    uri = ContentUris.withAppendedId(collection, songId),
                )
            }
        }
        return out
    }

    private fun organize(all: List<Song>): LibraryState.Ready {
        val songs = all.sortedWith(compareBy(Natural) { it.title.sortKey() })
        val albums = all.groupBy { it.albumId }.map { (id, s) ->
            val ordered = s.sortedWith(compareBy<Song>({ it.disc }, { it.track }, { it.title.lowercase() }))
            val first = ordered.first()
            Album(id, first.album, first.albumArtist, ordered.maxOf { it.year }, ordered)
        }.sortedWith(compareBy(Natural) { it.title.sortKey() })
        // Someone who shares an album ("A; B") gets it on their own page, next to their solo ones.
        val byArtist = LinkedHashMap<String, MutableList<Song>>()
        val spelling = HashMap<String, String>()
        for (s in all) for (name in ArtistNames.parse(s.albumArtist)) {
            byArtist.getOrPut(spelling.getOrPut(name.lowercase()) { name }) { ArrayList() } += s
        }
        val artists = byArtist.map { (name, s) ->
            val ids = s.mapTo(HashSet()) { it.albumId }
            val mine = s.mapTo(HashSet()) { it.id }
            val own = albums.filter { it.id in ids }.sortedByDescending { it.year }
            Artist(name, own, own.flatMap { a -> a.songs.filter { it.id in mine } })
        }.sortedWith(compareBy(Natural) { it.name.sortKey() })
        return LibraryState.Ready(songs, albums, artists)
    }

    private fun String?.clean(): String? = this?.trim()?.takeIf { it.isNotEmpty() && it != MediaStore.UNKNOWN_STRING }

    /** A to Z ignoring case, with numbers in number order ("Track 2" before "Track 10"). */
    private val Natural = Comparator<String> { a, b ->
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                val ei = (i until a.length).firstOrNull { !a[it].isDigit() } ?: a.length
                val ej = (j until b.length).firstOrNull { !b[it].isDigit() } ?: b.length
                val na = a.substring(i, ei).trimStart('0')
                val nb = b.substring(j, ej).trimStart('0')
                val byNumber = if (na.length != nb.length) na.length - nb.length else na.compareTo(nb)
                if (byNumber != 0) return@Comparator byNumber
                i = ei
                j = ej
            } else {
                val byChar = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (byChar != 0) return@Comparator byChar
                i++
                j++
            }
        }
        (a.length - i) - (b.length - j)
    }

    /** Sorts "The Beatles" under B. */
    private fun String.sortKey(): String = removePrefix("The ").removePrefix("the ")

    const val UnknownArtist = "Unknown artist"
    const val UnknownAlbum = "Unknown album"
}
