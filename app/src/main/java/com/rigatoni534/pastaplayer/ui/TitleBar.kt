package com.rigatoni534.pastaplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The top of the window, where the PC version draws its own title bar. Phones don't have one. */
object TitleBar {
    /** How tall it is; 0 when there isn't one. */
    val height: Dp get() = 0.dp

    /** The room its buttons take on the right. */
    val buttons: Dp get() = 0.dp
}

/** Minimize, maximize and close. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun WindowButtons(modifier: Modifier = Modifier) = Unit

/** Dragging what's empty here moves the window: everywhere, or just as far down as the title bar goes. */
@Suppress("UNUSED_PARAMETER")
fun Modifier.movesWindow(everywhere: Boolean = false): Modifier = this
