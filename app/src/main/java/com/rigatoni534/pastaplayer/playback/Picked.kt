package com.rigatoni534.pastaplayer.playback

/**
 * The songs just chosen by hand (tapped, or put next), for the statistics to note when they come on:
 * the player itself can't tell a song that was picked from one that just came round.
 */
object Picked {
    private const val Fresh = 6 * 60 * 60_000L
    private val asked = HashMap<String, Long>()

    @Synchronized
    fun note(mediaId: String, now: Long = System.currentTimeMillis()) {
        asked[mediaId] = now
    }

    /** Whether [mediaId] was chosen, asked once as it comes on. */
    @Synchronized
    fun take(mediaId: String, now: Long = System.currentTimeMillis()): Boolean = asked.remove(mediaId)?.let { now - it < Fresh } == true
}
