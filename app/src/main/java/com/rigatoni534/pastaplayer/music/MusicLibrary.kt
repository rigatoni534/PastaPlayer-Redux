package com.rigatoni534.pastaplayer.music

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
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

/** Formats a length like 3:07 or 1:02:45. */
fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/**
 * The songs on this device. Gets them from [MusicSource],
 * sorts them into albums and artists, and rescans by itself when music is added or removed.
 */
object MusicLibrary {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow<LibraryState>(LibraryState.Loading)
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    private var scanJob: Job? = null

    fun hasPermission(context: Context) = MusicSource.allowed(context)

    /** Call when the app comes to the front (and after the permission is granted). */
    fun refresh(context: Context) {
        val app = context.applicationContext
        if (!hasPermission(app)) {
            _state.value = LibraryState.NeedsPermission
            return
        }
        // A moment after something changes (many changes come in a row while the phone indexes).
        MusicSource.watch(app) { scan(app, wait = 1500) }
        scan(app)
    }

    private fun scan(context: Context, wait: Long = 0) {
        scanJob?.cancel()
        scanJob = scope.launch {
            if (wait > 0) delay(wait)
            if (_state.value !is LibraryState.Ready) _state.value = LibraryState.Loading
            val songs = runCatching { withContext(Dispatchers.IO) { MusicSource.songs(context) } }.getOrElse { emptyList() }
            _state.value = withContext(Dispatchers.Default) { organize(songs) }
        }
    }

    /** Sorts the songs again (say, after the artist separators change). */
    fun reorganize() {
        val ready = _state.value as? LibraryState.Ready ?: return
        scope.launch { _state.value = withContext(Dispatchers.Default) { organize(ready.songs) } }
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
