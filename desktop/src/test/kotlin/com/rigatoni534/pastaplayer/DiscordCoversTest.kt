package com.rigatoni534.pastaplayer

import com.rigatoni534.pastaplayer.integrations.DiscordCovers
import com.rigatoni534.pastaplayer.integrations.DiscordSong
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class DiscordCoversTest {
    private val asked = ArrayList<String>()
    private var albums = listOf<JSONObject>()
    private var songs = listOf<JSONObject>()
    private var offline = false
    private val covers = DiscordCovers { url ->
        asked += url
        if (offline) throw IOException("offline")
        JSONObject().put("results", JSONArray(if ("entity=album" in url) albums else songs)).toString()
    }

    private fun result(artist: String, album: String, title: String? = null) = JSONObject().put("artistName", artist).put("collectionName", album)
        .put("artworkUrl100", "https://art.example/$album/100x100bb.jpg".replace(" ", "_")).apply { if (title != null) put("trackName", title) }

    private fun song(title: String, artist: String, album: String) = DiscordSong(title, artist, album, 0, 1000)

    @Test fun findsTheAlbumAndRemembersItForItsOtherSongs() {
        albums = listOf(result("Penne Lane", "Basil II"), result("Basil", "Something"), result("Penne Lane", "Basil (Deluxe Edition)"))
        assertEquals("https://art.example/Basil_(Deluxe_Edition)/512x512bb.jpg", covers.find(song("Butter", "Penne Lane", "Basil")))
        covers.find(song("Sage", "Penne Lane", "Basil"))
        assertEquals(1, asked.size)
    }

    @Test fun neverSomeoneElsesCover() {
        albums = listOf(result("The Cover Band", "Basil"), result("Fairground", "Air"))
        songs = listOf(result("The Cover Band", "Hits", "Butter"))
        assertNull(covers.find(song("Butter", "Penne Lane", "Basil")))
        assertNull(covers.find(song("Song", "Air", "Air")))
        // And it doesn't keep asking.
        val before = asked.size
        covers.find(song("Butter", "Penne Lane", "Basil"))
        assertEquals(before, asked.size)
    }

    @Test fun singlesGoByTheSong() {
        songs = listOf(result("Penne Lane & Farfalle", "Butter - Single", "Butter (feat. Farfalle)"))
        assertEquals("https://art.example/Butter_-_Single/512x512bb.jpg", covers.find(song("Butter ft. Farfalle", "Penne Lane", "")))
    }

    @Test fun accentsAndSignsDoNotMatter() {
        albums = listOf(result("Beyoncé", "Don’t & Do"))
        assertEquals("https://art.example/Don’t_&_Do/512x512bb.jpg", covers.find(song("x", "beyonce", "Dont and Do")))
    }

    @Test fun triesAgainOnceThereIsInternet() {
        offline = true
        albums = listOf(result("Penne Lane", "Basil"))
        val s = song("Butter", "Penne Lane", "Basil")
        assertNull(covers.find(s))
        offline = false
        assertEquals("https://art.example/Basil/512x512bb.jpg", covers.find(s))
    }

    @Test fun nobodyToLookFor() {
        assertNull(covers.find(song("Track 1", "", "Unknown")))
        assertEquals(0, asked.size)
    }
}
