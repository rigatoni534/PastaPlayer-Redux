package com.rigatoni534.pastaplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import java.awt.EventQueue

/** The app's window, and its full screen. */
object MainWindow {
    var state: WindowState? = null

    /** Filling the screen our own way ([WindowsFrame.fill]): on Windows, Java's way minimizes the window as soon as another gets the focus. */
    private var filled by mutableStateOf(false)
    private var before = WindowPlacement.Floating

    /** Whether it fills the screen. Compose state. */
    val full: Boolean get() = filled || state?.placement == WindowPlacement.Fullscreen

    fun fill(on: Boolean) {
        val window = state ?: return
        if (on == full) return
        if (if (on) TitleBar.fill(true) else filled && TitleBar.fill(false)) {
            filled = on
        } else if (on) {
            before = window.placement
            window.placement = WindowPlacement.Fullscreen
        } else {
            window.placement = before
        }
    }
}

/** While this is there, the window fills the screen. Afterwards it goes back to how it was. */
@Composable
fun WholeScreen() {
    DisposableEffect(Unit) {
        val already = MainWindow.full
        MainWindow.fill(true)
        // Not in the middle of taking this apart: the window lays itself out again as it changes size.
        onDispose { if (!already) EventQueue.invokeLater { MainWindow.fill(false) } }
    }
}
