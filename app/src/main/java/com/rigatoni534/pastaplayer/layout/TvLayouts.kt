package com.rigatoni534.pastaplayer.layout

import com.rigatoni534.pastaplayer.R

/** Which side of the TV's screen something's on. */
const val SideOption = "side"
const val LeftSide = "left"
const val RightSide = "right"

private fun sideChoice(default: String) = listOf(BlockChoice(SideOption, "Side", listOf(LeftSide to "Left", RightSide to "Right"), default))

/** The blocks of the TV's Now Playing. Its default is the screen as it's always been. */
object TvNowPlaying {
    const val Cover = "cover"
    const val Lyrics = "lyrics"
    const val UpNext = "upnext"
    const val Clock = "clock"
    const val Stats = "stats"
    const val Move = "move"
    const val Library = "library"
    const val Devices = "devices"
    const val Home = "home"
    const val Settings = "settings"
    const val Favorite = "favorite"
    const val Shuffle = "shuffle"
    const val Repeat = "repeat"

    /** The buttons that are in one column, in whatever order. */
    val Buttons = listOf(Move, Library, Devices, Home, Settings)

    val specs = listOf(
        BlockSpec(Cover, "Cover", R.drawable.ms_album, sizes = BlockSize.entries, canHide = false, choices = sideChoice(LeftSide)),
        BlockSpec(Lyrics, "Lyrics", R.drawable.ms_lyrics),
        BlockSpec(UpNext, "Up next", R.drawable.ms_queue_music),
        BlockSpec(Clock, "Clock", R.drawable.ms_schedule, choices = sideChoice(RightSide)),
        BlockSpec(Stats, "Listening time", R.drawable.ms_bar_chart, choices = sideChoice(LeftSide)),
        BlockSpec(Move, "Play here or there", R.drawable.ms_tv),
        BlockSpec(Library, "Library", R.drawable.ms_library_music),
        BlockSpec(Devices, "Devices", R.drawable.ms_devices),
        BlockSpec(Home, "Home", R.drawable.ms_home),
        BlockSpec(Settings, "Settings", R.drawable.ms_settings),
        BlockSpec(Favorite, "Favorite", R.drawable.ms_favorite),
        BlockSpec(Shuffle, "Shuffle", R.drawable.ms_shuffle),
        BlockSpec(Repeat, "Loop", R.drawable.ms_repeat),
    )

    val default = ScreenLayout(specs.map { Block(it.kind, on = it.kind != Stats) })
}

/** The blocks of the TV's Ready screen, shown when nothing's on. */
object TvReady {
    const val Title = "title"
    const val Status = "status"
    const val Stats = "stats"
    const val Clock = "clock"
    const val Carry = "carry"
    const val Library = "library"
    const val Devices = "devices"
    const val Settings = "settings"

    val Buttons = listOf(Carry, Library, Devices, Settings)

    val specs = listOf(
        BlockSpec(Title, "Ready when you are", R.drawable.ms_text_fields),
        BlockSpec(Status, "What's going on", R.drawable.ms_info),
        BlockSpec(Stats, "Statistics", R.drawable.ms_bar_chart, choices = sideChoice(RightSide)),
        BlockSpec(Clock, "Clock", R.drawable.ms_schedule, choices = sideChoice(RightSide)),
        BlockSpec(Carry, "Carry on", R.drawable.ms_play_arrow_fill),
        BlockSpec(Library, "Library", R.drawable.ms_library_music),
        BlockSpec(Devices, "Devices", R.drawable.ms_devices),
        // The way back to the settings, and so to this.
        BlockSpec(Settings, "Settings", R.drawable.ms_settings, canHide = false),
    )

    val default = ScreenLayout(specs.map { Block(it.kind, on = it.kind != Clock) })
}

fun ScreenLayout.shows(kind: String): Boolean = blocks.any { it.kind == kind && it.on }

fun ScreenLayout.side(kind: String, default: String): String = blocks.firstOrNull { it.kind == kind }?.options?.get(SideOption) ?: default

fun ScreenLayout.size(kind: String): BlockSize = blocks.firstOrNull { it.kind == kind }?.size ?: BlockSize.Normal

/** Those of [group] that are shown, in the order they're in. */
fun ScreenLayout.ordered(group: List<String>): List<String> = blocks.filter { it.on && it.kind in group }.map { it.kind }

/** A remote's arrow. */
enum class Arrow { Up, Down, Left, Right }

/**
 * [kind], picked up, moved with an arrow: one of a [group] goes up or down among the others, and
 * something with a side goes over to the left or right. Anything else stays where it is.
 */
fun ScreenLayout.nudge(kind: String, way: Arrow, group: List<String>, spec: BlockSpec): ScreenLayout {
    if (kind in group) {
        if (way != Arrow.Up && way != Arrow.Down) return this
        val at = blocks.indexOfFirst { it.kind == kind }
        val others = blocks.indices.filter { blocks[it].kind in group }
        val to = others.getOrNull(others.indexOf(at) + if (way == Arrow.Up) -1 else 1) ?: return this
        return move(at, to)
    }
    if (spec.choices.none { it.key == SideOption }) return this
    val side = when (way) {
        Arrow.Left -> LeftSide
        Arrow.Right -> RightSide
        else -> return this
    }
    return change(kind) { it.copy(options = it.options + (SideOption to side)) }
}
