package com.rigatoni534.pastaplayer

import android.content.Context
import com.rigatoni534.pastaplayer.music.MusicSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Finds the music in the Music folder (here, the Pasta Collection). */
class MusicSourceTest {
    @Test fun readsTheMusicFolder() {
        val songs = MusicSource.songs(Context.app)
        assertEquals(songsFolder.listFiles()!!.count { it.extension == "mp3" }, songs.size)
        val crust = songs.single { it.title == "Golden Crust" }
        assertEquals("Rigatoni Five", crust.artist)
        assertTrue(crust.durationMs > 30_000)
        assertEquals("golden-crust.mp3", MusicSource.file(crust.uri)?.name)
        assertNotNull(MusicSource.picture(com.rigatoni534.pastaplayer.music.albumArtUri(crust.albumId)))
        // The same numbers every time: the statistics and lyrics go by them.
        assertEquals(songs, MusicSource.songs(Context.app))
    }
}
