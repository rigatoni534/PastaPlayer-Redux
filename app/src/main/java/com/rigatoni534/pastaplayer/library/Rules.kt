package com.rigatoni534.pastaplayer.library

import com.rigatoni534.pastaplayer.settings.AppTab
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * The small decisions behind the tabs, the swipes and the grid, on their own so they can be tested.
 */

/** The tab to be on when [current] may have been hidden. */
internal fun repairTab(current: AppTab, shown: List<AppTab>): AppTab = if (current in shown) current else shown.firstOrNull() ?: AppTab.Settings

/** The tabs on the bar: the shown ones, and the one you're on if it was opened while hidden. */
internal fun barTabs(current: AppTab, shown: List<AppTab>): List<AppTab> = if (current in shown) shown else shown + current

/** How many tabs along [to] is from [from]: positive slides forward. */
internal fun tabStep(from: AppTab, to: AppTab, shown: List<AppTab>): Int {
    fun place(t: AppTab) = shown.indexOf(t).let { if (it < 0) shown.size else it }
    return (place(to) - place(from)).let { if (it != 0) it else to.ordinal - from.ordinal }
}

internal enum class TabLabels { All, Selected, None }

/** Which tabs have room for their name, with [count] of them across [width] dp. */
internal fun tabLabels(count: Int, width: Float): TabLabels {
    val each = width / count.coerceAtLeast(1)
    return when {
        count <= 5 && each >= 62f -> TabLabels.All
        each >= 44f -> TabLabels.Selected
        else -> TabLabels.None
    }
}

/** How far a row has to be swiped to do its thing: a third of it, but never more than [most]. */
internal fun swipeTrigger(width: Float, most: Float): Float = minOf(width * 0.32f, most)

/** Where a row is drawn for a finger that has gone [dragged]: it follows, then holds back past [trigger]. */
internal fun swipeOffset(dragged: Float, trigger: Float, right: Boolean, left: Boolean): Float {
    val allowed = if (dragged > 0 && !right || dragged < 0 && !left) 0f else dragged
    val far = abs(allowed)
    if (far <= trigger) return allowed
    return (trigger + (far - trigger) * 0.35f) * (if (allowed < 0) -1 else 1)
}

internal fun swipeArmed(dragged: Float, trigger: Float, right: Boolean, left: Boolean): Boolean =
    trigger > 0 && abs(dragged) >= trigger && if (dragged > 0) right else left

/** Swipes that start this close to the side of the window are the system's (going back). */
internal fun atScreenEdge(x: Float, windowWidth: Float, edge: Float): Boolean = x < edge || x > windowWidth - edge

/** How many tiles go across: what was picked, or as many as fit [width] dp (two on a phone). */
internal fun gridColumns(picked: Int, width: Float, wide: Boolean): Int = when {
    picked > 0 -> picked.coerceAtMost((width / 72f).toInt().coerceAtLeast(1))
    wide -> (width / 196f).roundToInt().coerceAtLeast(2)
    else -> (width / 180f).toInt().coerceAtLeast(2)
}
