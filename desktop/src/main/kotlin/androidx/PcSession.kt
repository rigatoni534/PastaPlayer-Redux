package androidx.media3.session

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.Player
import com.google.common.util.concurrent.ListenableFuture
import com.rigatoni534.pastaplayer.playback.PlaybackService

class SessionToken(@Suppress("UNUSED_PARAMETER") context: Context, @Suppress("UNUSED_PARAMETER") service: ComponentName)

/** On the phone the player lives in a service and this talks to it. Here it's the player itself. */
class MediaController private constructor(player: Player) : Player by player {
    fun release() = Unit

    class Builder(@Suppress("UNUSED_PARAMETER") context: Context, @Suppress("UNUSED_PARAMETER") token: SessionToken) {
        fun buildAsync() = ListenableFuture(MediaController(PlaybackService.player))
    }

    companion object {
        fun releaseFuture(@Suppress("UNUSED_PARAMETER") future: ListenableFuture<MediaController>) = Unit
    }
}
