package com.rigatoni534.pastaplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.Device

/**
 * True in a wide PC window (16:9, say): the tabs go down the side, and pages and the player put
 * things next to each other instead of on top of each other. Always false on a phone, and in a PC
 * window that's narrow or tall, which gets the phone's layout.
 */
val LocalWide = compositionLocalOf { false }

/** The room a page leaves on its left and right. The page itself always runs to the window's edges. */
data class PageSides(val start: Dp, val end: Dp)

val LocalPageSides = compositionLocalOf { PageSides(16.dp, 16.dp) }

/** The tabs down the side, in a wide window. */
val RailWidth = 96.dp

/** What's up next, beside the pages. */
val PanelWidth = 300.dp

/** Pages don't get wider than this: on a big screen they stay in the middle. */
private val PageMax = 1480.dp

@Composable
fun isWideWindow(): Boolean {
    if (!Device.isPc) return false
    val window = LocalWindowInfo.current.containerSize
    val width = with(LocalDensity.current) { window.width.toDp() }
    return width >= 840.dp && window.width * 10 >= window.height * 12
}

/** The sides of a page in a wide window: clear of the tabs, and in the middle of what's left. */
@Composable
fun widePageSides(): PageSides {
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val side = ((width - RailWidth - PageMax) / 2).coerceAtLeast(28.dp)
    return PageSides(RailWidth + side, side)
}

/** Whether the page keeps enough room for itself with [PanelWidth] less. */
@Composable
fun roomForPanel(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= 1120.dp
