package com.rigatoni534.pastaplayer.player

import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.layout.Block
import com.rigatoni534.pastaplayer.layout.BlockChoice
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.layout.BlockSpec
import com.rigatoni534.pastaplayer.layout.ScreenLayout

/** The blocks the player and its lyrics are built from, and the layouts to start from. */

internal val TitleAlign = BlockChoice("align", "Alignment", listOf("left" to "Left", "center" to "Center", "right" to "Right"), "center")
internal val LinePlace = BlockChoice("place", "Where", listOf("cover" to "On the cover", "below" to "With the controls"), "cover")
internal val ButtonsPlace = BlockChoice("place", "Where", listOf("times" to "Between the times", "row" to "Own row"), "times")
internal val CoverPlace = BlockChoice("place", "Where", listOf("left" to "Left", "center" to "Center", "right" to "Right"), "center")
internal val SyncedPlace = BlockChoice("place", "Where", listOf("lyrics" to "Above the words", "card" to "With the controls"), "lyrics")

private fun title(canHide: Boolean) = BlockSpec("title", "Title and artist", R.drawable.ms_text_fields, BlockSize.entries, canHide, listOf(TitleAlign))
private val seek = BlockSpec("seek", "Seek bar", R.drawable.ms_timer)
private val buttons = BlockSpec("buttons", "Small buttons", R.drawable.ms_interests, choices = listOf(ButtonsPlace))
private fun controls(canHide: Boolean) = BlockSpec("controls", "Play controls", R.drawable.ms_play_arrow_fill, BlockSize.entries, canHide)
private val volume = BlockSpec("volume", "Volume", R.drawable.ms_volume_up)

/** Phones have buttons of their own for the volume. */
internal val PlayerBlocks: List<BlockSpec> = listOfNotNull(
    BlockSpec(CoverKind, "Cover", R.drawable.ms_album, BlockSize.entries, canHide = false),
    BlockSpec("lyric", "Lyric line", R.drawable.ms_lyrics, choices = listOf(LinePlace)),
    title(canHide = false),
    seek,
    buttons,
    controls(canHide = false),
    volume.takeIf { Device.isPc },
    BlockSpec("upnext", "Up next", R.drawable.ms_queue_music),
    BlockSpec("output", "Playing on", R.drawable.ms_speaker),
    BlockSpec("details", "Song details", R.drawable.ms_info),
)

internal val LyricsBlocks: List<BlockSpec> = listOfNotNull(
    BlockSpec(CoverKind, "Small cover", R.drawable.ms_album, BlockSize.entries, choices = listOf(CoverPlace)),
    BlockSpec("synced", "Find synced lyrics", R.drawable.ms_search, choices = listOf(SyncedPlace)),
    title(canHide = true),
    seek,
    buttons,
    controls(canHide = true),
    volume.takeIf { Device.isPc },
)

/** The player as designed. */
internal val DefaultPlayer = ScreenLayout(
    listOf(
        Block(CoverKind), Block("lyric"), Block("title"), Block("seek"), Block("buttons"), Block("controls"), Block("volume"),
        Block("upnext", on = false), Block("output", on = false), Block("details", on = false),
    ),
)

/** The lyrics screen as designed. */
internal val DefaultLyricsScreen = ScreenLayout(
    listOf(Block(CoverKind), Block("synced"), Block("title"), Block("seek"), Block("buttons"), Block("controls"), Block("volume")),
)

/** A layout to start from, and what it's called. Null is the one as designed. */
internal class Starting(val name: String, val layout: ScreenLayout?)

private fun off(kind: String) = Block(kind, on = false)
private fun left(kind: String, size: BlockSize = BlockSize.Normal) = Block(kind, size = size, options = mapOf(TitleAlign.key to "left"))

internal val PlayerStarts: List<Starting> = listOf(
    Starting("Classic", null),
    Starting(
        "Big cover",
        ScreenLayout(
            listOf(
                Block(CoverKind, size = BlockSize.Large), Block("lyric"), left("title"), Block("seek"), Block("buttons"),
                Block("controls", size = BlockSize.Small), off("volume"), off("upnext"), off("output"), off("details"),
            ),
        ),
    ),
    Starting(
        "Minimal",
        ScreenLayout(
            listOf(
                Block(CoverKind, size = BlockSize.Large), Block("lyric"), Block("title", size = BlockSize.Large), Block("controls"),
                off("seek"), off("buttons"), off("volume"), off("upnext"), off("output"), off("details"),
            ),
        ),
    ),
    Starting(
        "Controls up top",
        ScreenLayout(
            listOf(
                Block("title"), Block("controls"), Block("seek"), Block("buttons"), Block(CoverKind), Block("lyric"),
                Block("upnext"), off("volume"), off("output"), off("details"),
            ),
        ),
    ),
)

internal val LyricsStarts: List<Starting> = listOf(
    Starting("Classic", null),
    Starting(
        "Just words",
        ScreenLayout(
            listOf(
                off(CoverKind), Block("synced"), off("title"), off("seek"), off("buttons"),
                Block("controls", size = BlockSize.Small), off("volume"),
            ),
        ),
    ),
    Starting(
        "Controls up top",
        ScreenLayout(
            listOf(
                left("title", BlockSize.Small), Block("seek"), Block("controls", size = BlockSize.Small), Block(CoverKind, on = false),
                Block("synced"), off("buttons"), off("volume"),
            ),
        ),
    ),
)
