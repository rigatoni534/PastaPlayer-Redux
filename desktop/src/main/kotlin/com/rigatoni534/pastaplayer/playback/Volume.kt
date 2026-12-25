package com.rigatoni534.pastaplayer.playback

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue

/** How loud the app is, 0..1; remembered for next time. */
object Volume {
    private val prefs = Context.app.getSharedPreferences("player", Context.MODE_PRIVATE)

    var level by mutableFloatStateOf(prefs.getFloat("volume", 1f).coerceIn(0f, 1f))
        private set
    /** What unmuting goes back to. */
    private var before = prefs.getFloat("volumeBefore", 0.5f)

    /** [keep] false: it's still being dragged, so it isn't written down yet. */
    fun set(to: Float, keep: Boolean = true) {
        level = to.coerceIn(0f, 1f)
        PlaybackService.player.loudness = level
        if (keep) keep()
    }

    fun keep() {
        if (level > 0f) before = level
        prefs.edit().putFloat("volume", level).putFloat("volumeBefore", before).apply()
    }

    fun toggleMute() = set(if (level > 0f) 0f.also { before = level } else before)
}
