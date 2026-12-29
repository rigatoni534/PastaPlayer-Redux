package com.rigatoni534.pastaplayer.tv

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/** The bouncing shapes with nothing else, once the remote's been left alone for a while. */
internal object Screensaver {
    var on by mutableStateOf(false)
        private set
    /** Whether the TV's own screensaver (and its sleep) is being held off for this one. */
    var holding by mutableStateOf(false)
        private set
    private var pressed by mutableLongStateOf(0L)
    /** The press that ended it, whose release belongs to it too. */
    private var swallowing = 0

    /** For every button of the remote. True when it's one to do nothing else with. */
    fun touched(event: KeyEvent): Boolean {
        pressed = SystemClock.uptimeMillis()
        if (on) {
            on = false
            swallowing = event.keyCode
        }
        if (event.keyCode != swallowing) return false
        if (event.action == KeyEvent.ACTION_UP) swallowing = 0
        return true
    }

    /** For Back, which the TV doesn't hand out as a button press. */
    fun wake() {
        pressed = SystemClock.uptimeMillis()
        on = false
    }

    /** Starts it after [After] without a press, while [idle] is true: that's when there's nothing to watch. */
    @Composable
    fun Watch(idle: Boolean) {
        LaunchedEffect(idle, pressed) {
            on = false
            holding = false
            if (!idle) return@LaunchedEffect
            delay(After)
            holding = true
            on = true
            // Not all night: after this the TV may do what it does.
            delay(Longest)
            holding = false
        }
    }

    private const val After = 2 * 60_000L
    private const val Longest = 60 * 60_000L
}
