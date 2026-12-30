package com.rigatoni534.pastaplayer

import com.rigatoni534.pastaplayer.music.SongKey
import com.rigatoni534.pastaplayer.sync.Around
import com.rigatoni534.pastaplayer.sync.Peer
import com.rigatoni534.pastaplayer.sync.Playing
import com.rigatoni534.pastaplayer.sync.QueuedSong
import com.rigatoni534.pastaplayer.sync.pickElsewhere
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Whose song the TV shows while it has none of its own playing. */
class ElsewhereTest {
    private val phone = Peer("phone", "Phone", "phone", "k")
    private val pc = Peer("pc", "PC", "pc", "k")
    private val peers = listOf(phone, pc)

    private fun has(playing: Boolean) =
        Around(here = true, playing = Playing(QueuedSong(SongKey("Song", "Artist", "Album", 1_000), 1), 0, playing, false, 0))

    private fun pick(around: Map<String, Around>, ownPlaying: Boolean = false, hasOwn: Boolean = false) =
        pickElsewhere(peers, around, ownPlaying, hasOwn)?.first?.id

    @Test
    fun itsOwnMusicComesFirst() {
        assertNull(pick(mapOf("phone" to has(true)), ownPlaying = true, hasOwn = true))
    }

    @Test
    fun whoeverIsPlayingIsShown() {
        val around = mapOf("phone" to has(false), "pc" to has(true))
        assertEquals("pc", pick(around))
        assertEquals("pc", pick(around, hasOwn = true))
    }

    @Test
    fun aPausedSongElsewhereOnlyShowsWithNothingOnHere() {
        assertEquals("phone", pick(mapOf("phone" to has(false))))
        assertNull(pick(mapOf("phone" to has(false)), hasOwn = true))
    }

    @Test
    fun aDeviceThatIsAwayIsNotShown() {
        assertNull(pick(mapOf("phone" to has(true).copy(here = false))))
    }
}
