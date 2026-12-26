package com.rigatoni534.pastaplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import java.awt.EventQueue

/** The app's window, for [WholeScreen]. */
object MainWindow {
    var state: WindowState? = null
}

/** While this is there, the window fills the screen. Afterwards it goes back to how it was. */
@Composable
fun WholeScreen() {
    DisposableEffect(Unit) {
        val window = MainWindow.state
        val before = window?.placement
        window?.placement = WindowPlacement.Fullscreen
        onDispose {
            // Unless it's already been taken out of it (F11).
            // Not in the middle of taking this apart: the window lays itself out again as it changes size.
            if (before != null) EventQueue.invokeLater { if (window.placement == WindowPlacement.Fullscreen) window.placement = before }
        }
    }
}
