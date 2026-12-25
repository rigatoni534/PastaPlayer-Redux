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

/** MediaStore's cover picture for an album (the system makes and caches these). */
fun albumArtUri(albumId: Long): Uri =
    ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)

/**
 * Where the songs come from: Android's MediaStore, so it sees everything the system has indexed.
 * (The PC version has its own, which looks through folders.)
 */
object MusicSource {
    private var observer: ContentObserver? = null

    /** The permission that lets the app read music: audio only on Android 13+, storage before. */
    val permission: String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun allowed(context: Context) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Calls [changed] whenever MediaStore says music was added, changed or removed. */
    fun watch(context: Context, changed: () -> Unit) {
        if (observer != null) return
        val o = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = changed()
        }
        context.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, o)
        observer = o
    }

    fun songs(context: Context): List<Song> {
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
                val artistName = c.getString(artist).clean() ?: MusicLibrary.UnknownArtist
                // TRACK is disc * 1000 + track.
                val rawTrack = c.getInt(track)
                out += Song(
                    id = songId,
                    title = c.getString(title).clean() ?: "Untitled",
                    artist = artistName,
                    album = c.getString(album).clean() ?: MusicLibrary.UnknownAlbum,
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

    private fun String?.clean(): String? = this?.trim()?.takeIf { it.isNotEmpty() && it != MediaStore.UNKNOWN_STRING }
}
