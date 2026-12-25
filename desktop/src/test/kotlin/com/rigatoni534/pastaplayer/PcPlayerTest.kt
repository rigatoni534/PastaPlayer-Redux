package com.rigatoni534.pastaplayer

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rigatoni534.pastaplayer.playback.PcPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import javax.swing.SwingUtilities

/** The queue, played for real (with no sound, where there's nothing to hear it on). */
class PcPlayerTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var player: PcPlayer
    private val heard = CopyOnWriteArrayList<String>()
    private val files = HashMap<String, File?>()

    private fun <T> ui(block: () -> T): T {
        var out: Result<T>? = null
        SwingUtilities.invokeAndWait { out = runCatching(block) }
        return out!!.getOrThrow()
    }

    private fun waitFor(what: String, ms: Long = 8_000, check: () -> Boolean) {
        val until = System.currentTimeMillis() + ms
        while (!ui(check)) {
            assertTrue("$what (heard $heard)", System.currentTimeMillis() < until)
            Thread.sleep(10)
        }
    }

    private fun song(name: String, seconds: Double = 0.4): MediaItem {
        files[name] = wav(File(folder.root, "$name.wav"), 48_000, 2, seconds) { _, _ -> 0f }
        return MediaItem.Builder().setMediaId(name).build()
    }

    @Before fun start() = ui {
        player = PcPlayer { files[it.mediaId] }
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { heard += "${mediaItem?.mediaId}:$reason" }
        })
    }

    private fun play(vararg songs: MediaItem) = ui {
        player.setMediaItems(songs.toList(), 0, 0L)
        player.prepare()
        player.playWhenReady = true
    }

    private val auto = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
    private val start = Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED

    @Test fun playsThroughAndEnds() {
        play(song("a"), song("b"), song("c"))
        val from = System.nanoTime()
        waitFor("the end") { player.playbackState == Player.STATE_ENDED }
        val took = (System.nanoTime() - from) / 1e9
        assertEquals(listOf("a:$start", "b:$auto", "c:$auto"), heard.toList())
        assertFalse(ui { player.isPlaying })
        // Three times 0.4 s, with no gaps to speak of.
        assertTrue("took $took s", took in 1.1..2.0)
    }

    @Test fun repeatsOneAndSkipsByHand() {
        ui { player.repeatMode = Player.REPEAT_MODE_ONE }
        play(song("a"), song("b"))
        val again = Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
        waitFor("a second go") { heard.count { it == "a:$again" } >= 2 }
        ui { player.seekToNext() }
        assertEquals("b", ui { player.currentMediaItem?.mediaId })
    }

    @Test fun repeatsAll() {
        ui { player.repeatMode = Player.REPEAT_MODE_ALL }
        play(song("a"), song("b"))
        waitFor("round again") { heard.size >= 4 }
        assertEquals(listOf("a:$start", "b:$auto", "a:$auto", "b:$auto"), heard.take(4))
    }

    @Test fun seeksAndPauses() {
        play(song("long", 5.0), song("b"))
        waitFor("moving") { player.currentPosition > 100 }
        ui { player.seekTo(0, 3_000) }
        waitFor("moving on") { player.currentPosition in 3_050..4_000 }
        ui { player.playWhenReady = false }
        Thread.sleep(100)
        val at = ui { player.currentPosition }
        Thread.sleep(300)
        assertEquals(at.toDouble(), ui { player.currentPosition }.toDouble(), 5.0)
        ui { player.seekToPrevious() }
        assertEquals(0.0, ui { player.currentPosition }.toDouble(), 5.0)
    }

    @Test fun changesToTheQueueWhilePlaying() {
        play(song("a", 1.0), song("b"), song("c"))
        val d = song("d")
        ui {
            player.addMediaItem(1, d)
            player.removeMediaItem(2)
        }
        waitFor("the end") { player.playbackState == Player.STATE_ENDED }
        assertEquals(listOf("a:$start", "d:$auto", "c:$auto"), heard.toList())
    }

    @Test fun takingOutTheSongThatIsOnGoesToTheNext() {
        play(song("a", 5.0), song("b", 5.0))
        ui { player.removeMediaItem(0) }
        assertEquals("b", ui { player.currentMediaItem?.mediaId })
        assertEquals(1, ui { player.mediaItemCount })
        assertTrue(ui { player.isPlaying })
    }

    @Test fun stopsAfterThisSongWhenAsked() {
        play(song("a"), song("b"))
        ui { player.pauseAtEndOfMediaItems = true }
        waitFor("stopping") { !player.playWhenReady }
        assertEquals("b", ui { player.currentMediaItem?.mediaId })
        assertEquals(0L, ui { player.currentPosition })
    }

    @Test fun goesPastASongItCannotPlay() {
        val gone = song("gone")
        files["gone"] = null
        play(song("a"), gone, song("c"))
        waitFor("the end") { player.playbackState == Player.STATE_ENDED }
        assertTrue("$heard", heard.last().startsWith("c:"))
    }

    @Test fun nothingComesAfterTheLast() {
        play(song("a", 5.0))
        assertEquals(C.INDEX_UNSET, ui { player.nextMediaItemIndex })
    }
}
