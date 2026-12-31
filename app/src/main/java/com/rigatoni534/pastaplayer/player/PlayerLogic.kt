package com.rigatoni534.pastaplayer.player

import com.rigatoni534.pastaplayer.layout.Block
import com.rigatoni534.pastaplayer.layout.ScreenLayout
import com.rigatoni534.pastaplayer.settings.ButtonChoice
import com.rigatoni534.pastaplayer.settings.DefaultButtons
import com.rigatoni534.pastaplayer.settings.GestureAction
import com.rigatoni534.pastaplayer.settings.PlayerButton
import kotlin.math.abs

/** The player's decisions, apart from how anything looks. */

/**
 * The blocks above the cover and the ones below it, in order. With [merged] (the cover is beside
 * them, or there's no room for two panes) they're all below. The cover itself is in neither.
 */
internal fun panes(layout: ScreenLayout, merged: Boolean = false): Pair<List<Block>, List<Block>> {
    val at = layout.blocks.indexOfFirst { it.kind == CoverKind }
    val above = if (at < 0 || merged) emptyList() else layout.blocks.take(at)
    val below = layout.blocks.filter { it.kind != CoverKind && it !in above }
    return above.filter { it.on } to below.filter { it.on }
}

internal const val CoverKind = "cover"

/** A block's height in a pane, in dp: as designed, and squeezed. */
internal class Part(val kind: String, val height: Float, val compact: Float = height)

internal data class Fit(val compact: Boolean = false, val dropped: Set<String> = emptySet(), val scroll: Boolean = false)

/** What can be left out when there isn't room, the least missed first. Seeking and the controls never are. */
private val Spare = listOf("details", "upnext", "output", "lyric", "synced", "volume")

/**
 * How [parts] fit into [room] dp: as they are if they can; squeezed if not; then without the
 * spare ones; and if even that's too tall, scrolling.
 */
internal fun fitBlocks(parts: List<Part>, room: Float): Fit {
    if (parts.sumOf { it.height.toDouble() } <= room) return Fit()
    val dropped = LinkedHashSet<String>()
    fun tall() = parts.filter { it.kind !in dropped }.sumOf { it.compact.toDouble() }
    for (kind in Spare) {
        if (tall() <= room) break
        if (parts.any { it.kind == kind }) dropped.add(kind)
    }
    return Fit(compact = true, dropped = dropped, scroll = tall() > room)
}

/** How many of [count] buttons, each [each] wide, show in [width]: all, or as many as leave room for the menu. */
internal fun visibleButtons(count: Int, width: Float, each: Float): Int {
    if (count <= 0 || each <= 0f) return 0
    val room = (width / each).toInt()
    return if (room >= count) count else (room - 1).coerceAtLeast(0)
}

/** Previous, play and next, the ones that are on, in the user's order. Play is always there. */
internal fun controlButtons(buttons: List<ButtonChoice>): List<PlayerButton> {
    val main = setOf(PlayerButton.Previous, PlayerButton.Play, PlayerButton.Next)
    val out = buttons.filter { it.button in main && (it.on || it.button == PlayerButton.Play) }.map { it.button }
    return if (PlayerButton.Play in out) out else out + PlayerButton.Play
}

/** The order the small buttons under the seek bar were designed in. */
private val Designed = listOf(PlayerButton.SleepTimer, PlayerButton.Output, PlayerButton.Favorite, PlayerButton.Share, PlayerButton.Equalizer)

/**
 * The small buttons, in order. While the user hasn't moved them around, that's the order they were
 * designed in. With [modes] (no title for shuffle and repeat to sit beside), those come along too.
 */
internal fun rowButtons(buttons: List<ButtonChoice>, modes: Boolean = false): List<PlayerButton> {
    val on = buttons.filter { it.on }.map { it.button }
    val small = on.filter { it in Designed }
    val usual = DefaultButtons.map { it.button }.filter { it in small }
    val row = if (small == usual) Designed.filter { it in small } else small
    if (!modes) return row
    return on.filter { it == PlayerButton.Shuffle } + row + on.filter { it == PlayerButton.Repeat }
}

/** Shuffle and repeat beside the title: which is on the left, and which on the right (either may be off). */
internal fun modeSides(buttons: List<ButtonChoice>): Pair<PlayerButton?, PlayerButton?> {
    val modes = buttons.filter { it.button == PlayerButton.Shuffle || it.button == PlayerButton.Repeat }
    val first = modes.getOrNull(0)
    val second = modes.getOrNull(1)
    return first?.takeIf { it.on }?.button to second?.takeIf { it.on }?.button
}

/** Something a gesture on the cover does. */
internal enum class CoverAct { Next, Previous, PlayPause, Favorite, Lyrics, FullLyrics, UpNext, AddToPlaylist, SleepTimer, Share }

/** What a double tap or a hold set to [action] does, if anything. */
internal fun tapped(action: GestureAction): CoverAct? = when (action) {
    GestureAction.None -> null
    GestureAction.Skip -> CoverAct.Next
    GestureAction.Favorite -> CoverAct.Favorite
    GestureAction.Lyrics -> CoverAct.Lyrics
    GestureAction.FullLyrics -> CoverAct.FullLyrics
    GestureAction.UpNext -> CoverAct.UpNext
    GestureAction.PlayPause -> CoverAct.PlayPause
    GestureAction.AddToPlaylist -> CoverAct.AddToPlaylist
    GestureAction.SleepTimer -> CoverAct.SleepTimer
    GestureAction.Share -> CoverAct.Share
}

/** What letting go of a swipe [dx] pixels sideways does; nothing until it's gone past [limit]. */
internal fun swiped(action: GestureAction, dx: Float, limit: Float): CoverAct? = when {
    abs(dx) <= limit -> null
    action == GestureAction.Skip -> if (dx < 0) CoverAct.Next else CoverAct.Previous
    else -> tapped(action)
}
