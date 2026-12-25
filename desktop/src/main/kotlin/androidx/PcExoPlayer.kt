package androidx.media3.exoplayer

import androidx.media3.common.Player
import androidx.media3.exoplayer.source.ShuffleOrder

interface ExoPlayer : Player {
    var pauseAtEndOfMediaItems: Boolean
    fun setShuffleOrder(order: ShuffleOrder)
}
