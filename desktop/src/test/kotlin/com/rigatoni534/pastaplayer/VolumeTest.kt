package com.rigatoni534.pastaplayer

import android.content.Context
import com.rigatoni534.pastaplayer.playback.PlaybackService
import com.rigatoni534.pastaplayer.playback.Volume
import org.junit.Assert.assertEquals
import org.junit.Test
import javax.swing.SwingUtilities

class VolumeTest {
    @Test fun mutesAndComesBackToWhereItWas() = SwingUtilities.invokeAndWait {
        Volume.set(0.7f)
        Volume.toggleMute()
        assertEquals(0f, Volume.level)
        assertEquals(0f, PlaybackService.player.loudness)
        Volume.toggleMute()
        assertEquals(0.7f, Volume.level)
        assertEquals(0.7f, PlaybackService.player.loudness)
        assertEquals(0.7f, Context.app.getSharedPreferences("player", Context.MODE_PRIVATE).getFloat("volume", 1f))
        // Dragged down to nothing is muted too, and unmutes to before the drag.
        Volume.set(0.3f, keep = false)
        Volume.set(0f, keep = false)
        Volume.keep()
        Volume.toggleMute()
        assertEquals(0.7f, Volume.level)
        Volume.set(3f)
        assertEquals(1f, Volume.level)
    }
}
