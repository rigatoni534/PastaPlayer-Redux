package com.rigatoni534.pastaplayer.home

import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.layout.Block
import com.rigatoni534.pastaplayer.layout.BlockChoice
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.layout.BlockSpec
import com.rigatoni534.pastaplayer.layout.HalfWidth
import com.rigatoni534.pastaplayer.layout.ScreenLayout
import com.rigatoni534.pastaplayer.layout.Sketch
import com.rigatoni534.pastaplayer.layout.WidthOption

/** Home's blocks, and how they're set out to start with. */
internal object HomeLayout {
    val HeroLook = BlockChoice("look", "Look", listOf("cover" to "Big cover", "shape" to "Shape"), "cover")
    val PlayedLook = BlockChoice("look", "Look", listOf("tiles" to "Tiles", "list" to "List", "row" to "Covers"), "tiles")
    val AddedLook = BlockChoice("look", "Look", listOf("row" to "Row", "grid" to "Grid"), "row")
    val PlaylistLook = BlockChoice("look", "Look", listOf("grid" to "Grid", "row" to "Row"), "grid")
    val FavoritesLook = BlockChoice("look", "Look", listOf("row" to "Covers", "list" to "List"), "row")

    private val sizes = BlockSize.entries
    private val two = listOf(BlockSize.Normal, BlockSize.Large)

    val specs = listOf(
        BlockSpec("devices", "Other devices", R.drawable.ms_devices),
        BlockSpec("greeting", "Today", R.drawable.ms_light_mode, half = true),
        BlockSpec("hero", "Now playing", R.drawable.ms_play_arrow_fill, sizes, choices = listOf(HeroLook)),
        BlockSpec("shuffle", "Shuffle all", R.drawable.ms_shuffle, two, half = true),
        BlockSpec("favShuffle", "Shuffle favorites", R.drawable.ms_favorite, two, half = true),
        BlockSpec("suggestions", "Suggestions", R.drawable.ms_auto_awesome),
        BlockSpec("recentPlayed", "Recently played", R.drawable.ms_history, sizes, choices = listOf(PlayedLook)),
        BlockSpec("recentAdded", "Recently added", R.drawable.ms_album, sizes, choices = listOf(AddedLook)),
        BlockSpec("stats", "Listening time", R.drawable.ms_bar_chart, sizes, half = true),
        BlockSpec("mostPlayed", "Most played", R.drawable.ms_new_releases, sizes, half = true),
        BlockSpec("picks", "Quick picks", R.drawable.ms_music_note, sizes),
        BlockSpec("favorites", "Favorites", R.drawable.ms_favorite_fill, sizes, choices = listOf(FavoritesLook)),
        BlockSpec("playlists", "Playlists", R.drawable.ms_queue_music, choices = listOf(PlaylistLook)),
        BlockSpec("artists", "Artists", R.drawable.ms_person, sizes),
        BlockSpec("rediscover", "Rediscover", R.drawable.ms_visibility, sizes),
        BlockSpec("sleep", "Sleep timer", R.drawable.ms_bedtime, half = true),
    )

    private fun half(kind: String) = Block(kind, options = mapOf(WidthOption to HalfWidth))

    val default = ScreenLayout(
        listOf(
            Block("devices"),
            Block("greeting", on = false),
            Block("hero", size = BlockSize.Large),
            half("shuffle"),
            half("favShuffle"),
            Block("suggestions"),
            Block("recentPlayed"),
            Block("recentAdded", size = BlockSize.Large),
            half("stats"),
            half("mostPlayed"),
            Block("picks"),
            Block("favorites", on = false),
            Block("playlists"),
            Block("artists"),
            Block("rediscover"),
            Block("sleep", on = false),
        ),
    )

    fun sketch(block: Block): Sketch = when (block.kind) {
        "hero" -> if (block.size == BlockSize.Small) Sketch.Card else Sketch.Hero
        "recentPlayed" -> when (block.option(PlayedLook)) { "list" -> Sketch.Rows; "row" -> Sketch.Tiles; else -> Sketch.Chips }
        "recentAdded" -> if (block.option(AddedLook) == "grid") Sketch.Grid else Sketch.Tiles
        "playlists" -> if (block.option(PlaylistLook) == "grid") Sketch.Chips else Sketch.Tiles
        "favorites" -> if (block.option(FavoritesLook) == "list") Sketch.Rows else Sketch.Tiles
        "picks" -> Sketch.Rows
        "rediscover" -> Sketch.Tiles
        "artists" -> Sketch.Circles
        "mostPlayed" -> if (block.isHalf || block.size == BlockSize.Small) Sketch.Card else Sketch.Rows
        else -> Sketch.Card
    }

    /** Roughly how tall a block is, for sharing them out between two columns. */
    fun height(block: Block): Int {
        val h = when (sketch(block)) {
            Sketch.Hero -> 8
            Sketch.Rows -> 7
            Sketch.Grid -> 8
            Sketch.Tiles -> 5
            Sketch.Chips -> 4
            Sketch.Circles -> 3
            Sketch.Card -> 3
        }
        return if (block.kind == "devices") 0 else h + if (block.size == BlockSize.Large) 2 else 0
    }
}
