package com.rigatoni534.pastaplayer.tv

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import coil3.SingletonImageLoader
import com.rigatoni534.pastaplayer.AppChannel
import com.rigatoni534.pastaplayer.MainActivity
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.sync.Nearby
import com.rigatoni534.pastaplayer.sync.RemoteSongs
import com.rigatoni534.pastaplayer.sync.Sync
import com.rigatoni534.pastaplayer.update.UpdateNotice

private val MusicKeys = setOf(
    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE,
    KeyEvent.KEYCODE_MEDIA_STOP, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
)

/** The TV app: the phone app's activity, with the TV's one screen in it. */
class TvActivity : MainActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        RemoteSongs.keep(this)
        SingletonImageLoader.setSafe { RemoteSongs.images(it) }
        // It's no use without, so there's nothing to turn on.
        Sync.prepare(this)
        if (!Sync.on) Sync.turn(true)
        super.onCreate(savedInstanceState)
        // Goes on with anything still to be saved.
        TvSaving.start(this)
    }

    override fun onStart() {
        super.onStart()
        UpdateNotice.onAppOpened(this, AppChannel.displayVersion)
    }

    @Composable
    override fun Screen(settings: AppSettings, change: SettingsChange) {
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Sync.update() }
        LaunchedEffect(Unit) { if (!Nearby.allowed(this@TvActivity)) ask.launch(Nearby.permission) }
        // No screensaver of the TV's over the lyrics, nor over our own.
        val playing = PlayerController.isPlaying || Screensaver.holding
        LaunchedEffect(playing) {
            if (playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        TvScreen(settings, change, onAllow = { ask.launch(Nearby.permission) })
    }

    /** The remote's own music buttons, if it has them, work on whatever's shown: here or on another device. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val music = event.keyCode in MusicKeys
        // The button that ends the screensaver does only that, however long it's held.
        if (Screensaver.touched(event) && !music) return true
        val action: () -> Unit = when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> PlayerController::toggle
            KeyEvent.KEYCODE_MEDIA_PLAY -> { { if (!PlayerController.isPlaying) PlayerController.toggle() } }
            KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> { { if (PlayerController.isPlaying) PlayerController.toggle() } }
            KeyEvent.KEYCODE_MEDIA_NEXT -> PlayerController::next
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> PlayerController::previous
            else -> return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && PlayerController.current != null) action()
        return true
    }
}
