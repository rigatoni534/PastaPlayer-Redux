package com.rigatoni534.pastaplayer.setup

import com.rigatoni534.pastaplayer.layout.Block
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.layout.HalfWidth
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.layout.ScreenLayout
import com.rigatoni534.pastaplayer.layout.WidthOption
import com.rigatoni534.pastaplayer.layout.withLayout
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.AppTab
import com.rigatoni534.pastaplayer.settings.ButtonChoice
import com.rigatoni534.pastaplayer.settings.CoverShape
import com.rigatoni534.pastaplayer.settings.DefaultButtons
import com.rigatoni534.pastaplayer.settings.DefaultTabs
import com.rigatoni534.pastaplayer.settings.PlayerButton
import com.rigatoni534.pastaplayer.settings.TabChoice

/** A piece of a starting style's little picture, from top to bottom. */
internal enum class Sketch { Title, Halves, Card, Covers, BigCovers, Songs, Circles, Cover, Disc, SquareCover, Name, Seek, Buttons, FewButtons }

/**
 * A way for a screen to start out. Whatever is null or empty stays as the app comes.
 * Block kinds a screen doesn't have (or doesn't have yet) are dropped when its layout is read.
 */
internal data class StartStyle(
    val id: String,
    val label: String,
    val sketch: List<Sketch>,
    val layout: ScreenLayout? = null,
    val tabs: List<TabChoice>? = null,
    val coverShape: CoverShape? = null,
    val buttons: List<ButtonChoice>? = null,
)

private fun half(kind: String) = Block(kind, options = mapOf(WidthOption to HalfWidth))

private fun tabs(vararg on: AppTab): List<TabChoice> =
    on.map { TabChoice(it) } + AppTab.entries.filter { it !in on }.map { TabChoice(it, false) }

private fun only(vararg on: PlayerButton): List<ButtonChoice> = DefaultButtons.map { ButtonChoice(it.button, it.button in on) }

/** The starting styles of the screens the setup asks about. The first of each is the app as it comes. */
internal val StartingStyles: Map<ScreenId, List<StartStyle>> = mapOf(
    ScreenId.Home to listOf(
        StartStyle("classic", "Classic", listOf(Sketch.Title, Sketch.Card, Sketch.Covers, Sketch.Songs)),
        StartStyle(
            "songs", "Songs first", listOf(Sketch.Title, Sketch.Halves, Sketch.Songs, Sketch.Covers),
            layout = ScreenLayout(
                listOf(
                    Block("devices"), Block("hero", size = BlockSize.Small), half("shuffle"), half("favShuffle"), Block("picks", size = BlockSize.Large),
                    Block("recentPlayed"), Block("suggestions"), Block("favorites"), half("stats"), half("mostPlayed"), Block("playlists"), Block("artists"),
                    Block("recentAdded", on = false), Block("rediscover", on = false),
                ),
            ),
            tabs = tabs(AppTab.Home, AppTab.Favorites, AppTab.Library, AppTab.Settings, AppTab.More),
        ),
        StartStyle(
            "albums", "Albums", listOf(Sketch.Title, Sketch.BigCovers, Sketch.Circles, Sketch.Covers),
            layout = ScreenLayout(
                listOf(
                    Block("devices"), Block("hero"), Block("recentAdded", size = BlockSize.Large), Block("rediscover", size = BlockSize.Large), Block("artists"),
                    Block("shuffle"), Block("playlists"), Block("favShuffle", on = false), Block("suggestions", on = false), Block("recentPlayed", on = false),
                    Block("stats", on = false), Block("mostPlayed", on = false), Block("picks", on = false),
                ),
            ),
        ),
    ),
    ScreenId.NowPlaying to listOf(
        StartStyle("classic", "Classic", listOf(Sketch.Cover, Sketch.Name, Sketch.Seek, Sketch.Buttons)),
        StartStyle("record", "Record", listOf(Sketch.Disc, Sketch.Name, Sketch.Seek, Sketch.Buttons), coverShape = CoverShape.Circle),
        StartStyle(
            "simple", "Just music", listOf(Sketch.SquareCover, Sketch.Name, Sketch.Seek, Sketch.FewButtons), coverShape = CoverShape.Square,
            buttons = only(PlayerButton.Previous, PlayerButton.Play, PlayerButton.Next, PlayerButton.Lyrics, PlayerButton.Queue),
        ),
    ),
)

/**
 * THE PLACE TO CONNECT A STYLE TO THE SETTINGS: what picking [style] for [screen] writes. Home
 * styles say which tabs there are, Now Playing ones the cover's shape and the player's buttons, and
 * either can bring a layout of blocks.
 */
internal fun AppSettings.withStartStyle(screen: ScreenId, style: StartStyle): AppSettings {
    val laid = withLayout(screen, style.layout)
    return when (screen) {
        ScreenId.Home -> laid.copy(tabs = style.tabs ?: DefaultTabs)
        ScreenId.NowPlaying -> laid.copy(coverShape = style.coverShape ?: CoverShape.Rounded, playerButtons = style.buttons ?: DefaultButtons)
        else -> laid
    }
}

/** The style [screen] has now, or null if the user's made it their own. */
internal fun AppSettings.startStyle(screen: ScreenId): StartStyle? = StartingStyles[screen]?.firstOrNull { withStartStyle(screen, it) == this }
