package com.rigatoni534.pastaplayer.settings

import androidx.annotation.DrawableRes
import com.rigatoni534.pastaplayer.R

/*
 * What Settings is made of, for every device: pages of sections of items, said once. The phone and
 * the PC draw it with their rows, the TV with rows for a remote. Nothing here draws anything.
 */

enum class Where { Phone, Pc, Tv }

internal val Everywhere = setOf(Where.Phone, Where.Pc, Where.Tv)
internal val NotTv = setOf(Where.Phone, Where.Pc)
internal val PhoneOnly = setOf(Where.Phone)
internal val PcOnly = setOf(Where.Pc)
internal val TvOnly = setOf(Where.Tv)

/** The device asking, and what it has. */
data class Here(
    val where: Where,
    /** What to call it: "on your phone". */
    val device: String = when (where) { Where.Phone -> "phone"; Where.Pc -> "PC"; Where.Tv -> "TV" },
    /** Snow's only offered in season. */
    val season: Boolean = true,
    /** Whether the system has colors of its own to borrow. */
    val materialYou: Boolean = true,
    val discord: Boolean = true,
)

enum class PageGroup(val title: String) { Appearance("Appearance"), Music("Music"), Connected("Connected"), App("App") }

/** The pages, in the order every device lists them. */
enum class PageId(val title: String, val summary: String, @param:DrawableRes val icon: Int, val group: PageGroup) {
    Look("Look", "Themes, colors, font, corners and motion", R.drawable.ms_palette, PageGroup.Appearance),
    Presets("Presets", "Save a whole look, and switch in one tap", R.drawable.ms_auto_awesome, PageGroup.Appearance),
    Glass("Glass", "Liquid glass or frosted glass", R.drawable.ms_water_drop, PageGroup.Appearance),
    Layouts("Home & layouts", "What's on each screen, and the tabs", R.drawable.ms_home, PageGroup.Appearance),
    Snow("Snow", "Seasonal snowfall", R.drawable.ms_ac_unit, PageGroup.Appearance),
    Player("Player", "Cover, seek bar, buttons and gestures", R.drawable.ms_play_arrow_fill, PageGroup.Music),
    Lyrics("Lyrics", "Synced lyrics, how they look, and finding them", R.drawable.ms_lyrics, PageGroup.Music),
    Library("Library", "Rows, swipes, shuffle and your music", R.drawable.ms_library_music, PageGroup.Music),
    Sound("Sound", "Equalizer and where it plays", R.drawable.ms_equalizer, PageGroup.Music),
    Devices("Devices & sync", "Your phone, PC and TV, all the same", R.drawable.ms_devices, PageGroup.Connected),
    // Better Together used to be called Cool Integrations.
    Connections("Connections", "Better Together, widgets and Discord", R.drawable.ms_interests, PageGroup.Connected),
    Notifications("Notifications & vibration", "What pops up, and what you feel", R.drawable.ms_chat_bubble, PageGroup.App),
    About("About & updates", "Version, updates and the setup", R.drawable.ms_info, PageGroup.App),
}

/** A question before something that costs is turned on. */
data class Confirm(val title: String, val text: String, val yes: String)

/** What can be done with an item. */
sealed interface Control {
    class Toggle(val get: (AppSettings) -> Boolean, val set: (AppSettings, Boolean) -> AppSettings, val confirm: Confirm? = null) : Control

    /** [step] is one press of a remote, and one tick under a finger. */
    class Slide(
        val get: (AppSettings) -> Float,
        val set: (AppSettings, Float) -> AppSettings,
        val range: ClosedFloatingPointRange<Float>,
        val step: Float,
        val says: (Float) -> String,
        /** A TV draws less than the others can. */
        val tvTop: Float = range.endInclusive,
    ) : Control

    /** One of several, by place. */
    class Choice(
        val names: (AppSettings) -> List<String>,
        val picked: (AppSettings) -> Int,
        val pick: (AppSettings, Int) -> AppSettings,
    ) : Control

    /** Any number of several. */
    class Many(val names: List<String>, val has: (AppSettings, Int) -> Boolean, val flip: (AppSettings, Int) -> AppSettings) : Control

    /** A color (ARGB), or null for the usual. */
    class Colour(val get: (AppSettings) -> Int?, val set: (AppSettings, Int?) -> AppSettings, val swatches: List<Int?>) : Control

    /** Puts something back: a button. */
    class Reset(val apply: (AppSettings) -> AppSettings) : Control

    /** Opens something of the device's own (an editor, a sheet), known by the item's id. */
    data object Link : Control

    /** Something to read. */
    data object Note : Control

    /** A part with a look of its own on each device, known by the item's id. */
    data object Custom : Control
}

class SettingItem(
    val id: String,
    val title: String,
    @param:DrawableRes val icon: Int,
    val control: Control,
    val on: Set<Where>,
    val about: (AppSettings, Here) -> String,
    /** Whether it's there at all. */
    val shown: (AppSettings, Here) -> Boolean,
    /** Whether it does anything right now; greyed out if not. */
    val enabled: (AppSettings, Here) -> Boolean,
    /** The AppSettings fields it changes. */
    val keys: List<String>,
    /** More words to find it by. */
    val words: String,
    /** A part that only shows something isn't a search result. */
    val findable: Boolean,
)

class SettingsSection(val title: String?, val items: List<SettingItem>)

/** The fields of AppSettings that no page changes, and why. */
internal val Elsewhere: Map<String, String> = mapOf(
    "setupDone" to "The setup finishes it; About & updates has Redo setup",
    "feedbackAskedAt" to "Noted whenever it asks",
)

/** A page as it is on this device right now: empty sections and items that don't belong are gone. */
fun sectionsOf(page: PageId, settings: AppSettings, here: Here): List<SettingsSection> =
    Catalog.getValue(page).mapNotNull { section ->
        val items = section.items.filter { here.where in it.on && it.shown(settings, here) }
        if (items.isEmpty()) null else SettingsSection(section.title, items)
    }

/** The pages this device has anything on. */
fun pagesFor(settings: AppSettings, here: Here): List<PageId> = PageId.entries.filter { sectionsOf(it, settings, here).isNotEmpty() }
