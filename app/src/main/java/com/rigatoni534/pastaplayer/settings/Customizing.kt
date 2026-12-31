package com.rigatoni534.pastaplayer.settings

/** The tabs there are to choose from. */
enum class AppTab(val label: String) {
    Home("Home"), Library("Library"), Favorites("Favorites"), Playlists("Playlists"), Stats("Stats"), Settings("Settings"), More("More"),
}

/** A tab in its place, shown or not. */
data class TabChoice(val tab: AppTab, val on: Boolean = true)

/** The player's buttons. */
enum class PlayerButton(val label: String) {
    Shuffle("Shuffle"), Previous("Previous"), Play("Play"), Next("Next"), Repeat("Repeat"), Favorite("Favorite"),
    Lyrics("Lyrics"), Queue("Up next"), Output("Play on"), SleepTimer("Sleep timer"), Share("Share"), Equalizer("Equalizer"),
}

/** A player button in its place, shown or not. */
data class ButtonChoice(val button: PlayerButton, val on: Boolean = true)

enum class ButtonShape(val label: String) {
    /** Each button the way it was designed. */
    Standard("Standard"),
    Circle("Circle"),
    Square("Square"),
    Cookie("Cookie"),
    Pill("Pill"),
}

/** What a swipe, double tap or hold on the cover does. */
enum class GestureAction(val label: String) {
    None("Nothing"),
    /** Swiping: left for the next song, right for the one before. */
    Skip("Skip"),
    Favorite("Favorite"),
    Lyrics("Lyrics"),
    FullLyrics("Full screen lyrics"),
    UpNext("Up next"),
    PlayPause("Play or pause"),
    AddToPlaylist("Add to playlist"),
    SleepTimer("Sleep timer"),
    Share("Share"),
}

enum class LyricsAlign(val label: String) {
    /** As designed: on the left, with a second singer's lines on the right. */
    Start("Left"),
    Center("Center"),
    End("Right"),
}

/** How words light up as they're sung. */
enum class LyricsWordStyle(val label: String) { Fill("Fill"), Bounce("Bounce"), Fade("Fade"), Plain("Plain") }

enum class LibraryView(val label: String) { List("List"), Grid("Grid") }

enum class LibraryDensity(val label: String) { Compact("Compact"), Normal("Normal"), Roomy("Roomy") }

/** What a song's row can show besides its title. */
enum class RowPart(val label: String) {
    Cover("Cover"),
    Artist("Artist"),
    /** The album's name next to the artist's. */
    Album("Album"),
    Length("Length"),
    Plays("Plays"),
    Favorite("Favorite"),
    /** The album in a column of its own, which only a wide window has room for. */
    AlbumColumn("Album column"),
}

enum class SwipeAction(val label: String) {
    None("Nothing"), Queue("Add to queue"), PlayNext("Play next"), Favorite("Favorite"), Playlist("Add to playlist"), Delete("Delete"),
}

val DefaultTabs: List<TabChoice> = AppTab.entries.map { TabChoice(it, it == AppTab.Home || it == AppTab.Library || it == AppTab.Settings || it == AppTab.More) }
val DefaultButtons: List<ButtonChoice> = PlayerButton.entries.map { ButtonChoice(it, it != PlayerButton.Equalizer) }
val DefaultRowParts: Set<RowPart> = setOf(RowPart.Cover, RowPart.Artist, RowPart.Length, RowPart.AlbumColumn)

/**
 * A stored order of things ("A,-B,C", a minus for one that's off) put right: unknown and repeated
 * names go, ones that are new since go in where they are in [defaults], and [always] stay on.
 */
private fun <T : Enum<T>> readOrder(text: String, all: List<T>, defaults: List<Pair<T, Boolean>>, always: T): List<Pair<T, Boolean>> {
    val out = ArrayList<Pair<T, Boolean>>()
    for (part in text.split(',')) {
        val item = all.firstOrNull { it.name == part.removePrefix("-") } ?: continue
        if (out.none { it.first == item }) out.add(item to (!part.startsWith("-") || item == always))
    }
    for ((i, d) in defaults.withIndex()) {
        if (out.any { it.first == d.first }) continue
        // After whatever comes before it by default.
        val before = defaults.take(i).map { it.first }
        out.add(out.indexOfLast { it.first in before } + 1, d)
    }
    return out
}

internal fun readTabs(text: String): List<TabChoice> =
    readOrder(text, AppTab.entries, DefaultTabs.map { it.tab to it.on }, AppTab.Settings).map { TabChoice(it.first, it.second) }

internal fun writeTabs(tabs: List<TabChoice>): String = tabs.joinToString(",") { (if (it.on) "" else "-") + it.tab.name }

internal fun readButtons(text: String): List<ButtonChoice> =
    readOrder(text, PlayerButton.entries, DefaultButtons.map { it.button to it.on }, PlayerButton.Play).map { ButtonChoice(it.first, it.second) }

internal fun writeButtons(buttons: List<ButtonChoice>): String = buttons.joinToString(",") { (if (it.on) "" else "-") + it.button.name }

internal fun readRowParts(text: String): Set<RowPart> = text.split(',').mapNotNull { n -> RowPart.entries.firstOrNull { it.name == n } }.toSet()

internal fun writeRowParts(parts: Set<RowPart>): String = RowPart.entries.filter { it in parts }.joinToString(",") { it.name }

/** The tabs to show, in order. */
val AppSettings.shownTabs: List<AppTab> get() = tabs.filter { it.on }.map { it.tab }

/** The tab to open on: [AppSettings.startTab], or the first one if that one's hidden. */
val AppSettings.openTab: AppTab get() = shownTabs.let { if (startTab in it) startTab else it.firstOrNull() ?: AppTab.Settings }

/** Whether a player button is shown. */
fun AppSettings.shows(button: PlayerButton): Boolean = playerButtons.any { it.button == button && it.on }
