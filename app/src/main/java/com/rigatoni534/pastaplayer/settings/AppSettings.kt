package com.rigatoni534.pastaplayer.settings

import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.playback.Equalizer
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

enum class ThemeMode { System, Light, Dark }

/** What's behind the whole app while a song plays. */
/** The shape of the big cover on the Now Playing screen. */
enum class CoverShape(val label: String) { Rounded("Rounded"), Circle("Circle"), Square("Square") }

enum class SongBackground(val label: String) {
    /** The cover, blurred and stretched to fill the screen. */
    Cover("Album art"),
    /** A soft gradient of the cover's colours, laid out like the cover. */
    Gradient("Gradient"),
    Off("Off"),
}

/** Subset of MaterialKolor palette styles. The names mirror [com.materialkolor.PaletteStyle]. */
enum class ColorStyle(val label: String) {
    Expressive("Expressive"),
    TonalSpot("Calm"),
    Vibrant("Vibrant"),
    Fidelity("Faithful"),
    Neutral("Neutral"),
    Rainbow("Rainbow"),
    FruitSalad("Fruit salad"),
    Monochrome("Monochrome"),
}

/** One-tap themes: a seed color plus a palette style (and pure black for AMOLED screens). */
data class ThemePreset(val name: String, val seed: Int, val style: ColorStyle, val amoled: Boolean = false)

val ThemePresets = listOf(
    ThemePreset("Lavender", 0xFF6750A4.toInt(), ColorStyle.Expressive),
    ThemePreset("Ocean", 0xFF0277BD.toInt(), ColorStyle.Vibrant),
    ThemePreset("Forest", 0xFF2E7D32.toInt(), ColorStyle.TonalSpot),
    ThemePreset("Sunset", 0xFFFF7043.toInt(), ColorStyle.Expressive),
    ThemePreset("Cherry", 0xFFD81B60.toInt(), ColorStyle.Vibrant),
    ThemePreset("Rainbow", 0xFF4A6CF7.toInt(), ColorStyle.Rainbow),
    ThemePreset("Fruit salad", 0xFFF9A825.toInt(), ColorStyle.FruitSalad),
    ThemePreset("Graphite", 0xFF607D8B.toInt(), ColorStyle.Monochrome),
    ThemePreset("Midnight", 0xFF3949AB.toInt(), ColorStyle.TonalSpot, amoled = true),
    ThemePreset("Pure black", 0xFF9E9E9E.toInt(), ColorStyle.Monochrome, amoled = true),
    ThemePreset("Mint", 0xFF26A69A.toInt(), ColorStyle.TonalSpot),
    ThemePreset("Lemon", 0xFFFDD835.toInt(), ColorStyle.Vibrant),
    ThemePreset("Coral", 0xFFFF6F61.toInt(), ColorStyle.TonalSpot),
    ThemePreset("Grape", 0xFF8E24AA.toInt(), ColorStyle.Vibrant),
    ThemePreset("Sky", 0xFF64B5F6.toInt(), ColorStyle.TonalSpot),
    ThemePreset("Sakura", 0xFFF48FB1.toInt(), ColorStyle.Expressive),
    ThemePreset("Mocha", 0xFF795548.toInt(), ColorStyle.Fidelity),
    ThemePreset("Sand", 0xFFD7B98E.toInt(), ColorStyle.Neutral),
    ThemePreset("Ruby", 0xFFB71C1C.toInt(), ColorStyle.Fidelity),
    ThemePreset("Lime", 0xFF9CCC65.toInt(), ColorStyle.FruitSalad),
    ThemePreset("Deep sea", 0xFF006064.toInt(), ColorStyle.Expressive, amoled = true),
    ThemePreset("Neon", 0xFF00E676.toInt(), ColorStyle.Vibrant, amoled = true),
    ThemePreset("Ember", 0xFFFF3D00.toInt(), ColorStyle.Fidelity, amoled = true),
    ThemePreset("Aurora", 0xFF7C4DFF.toInt(), ColorStyle.Rainbow, amoled = true),
)

/**
 * The app's settings: Material 3 Expressive theming, liquid glass, the song background and
 * seasonal snow. The theme, glass and snow ones are the same (and stored under the same names)
 * as Pastaboard's, minus the keyboard ones.
 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val dynamicColor: Boolean = true,
    val seedColor: Int = SeedColors.first(),
    val colorStyle: ColorStyle = ColorStyle.Expressive,
    /** Google Fonts family name, "System font" for the device's own, or null for the one the app comes with. */
    val fontName: String? = null,
    /** Pure black backgrounds in dark mode (saves battery on OLED screens). */
    val amoled: Boolean = false,
    /** 0 = standard, 0.5 = medium, 1 = high contrast (custom colors only). */
    val contrast: Float = 0f,
    /** Everything gets bouncier, bolder and shapier. */
    val ultraExpressive: Boolean = false,
    /** Secret: toggle Ultra Expressive 5 times quickly. Everything becomes far too expressive. */
    val ultraMax: Boolean = false,
    /** Animations follow what you tapped: it swells into the page it opens. */
    val smartExpressive: Boolean = false,
    /** Liquid glass: the app turns to bendy, see-through glass. */
    val liquidGlass: Boolean = false,
    /** Frosted glass: Google Material 3 Expressive matte frosted glass. */
    val frostedGlass: Boolean = false,
    /** Faithful frosted glass: only controls and navigation are frosted; songs and cards stay solid. */
    val faithfulFrost: Boolean = false,
    /** How strongly a frosted surface keeps its own tint (0 = airy, 1 = solid-ish). */
    val frostTint: Float = 0.22f,
    /** Blur multiplier for frosted glass. */
    val frostBlur: Float = 1.2f,
    /** Subtle satin micro-grain texture on frosted surfaces. */
    val frostGrain: Boolean = true,
    /** How heavy the milky satin matte haze feels (0 = clear, 1 = thick matte). */
    val frostMatte: Float = 0.23f,
    /** How strong the fine micro-grain texture is (0 = smooth, 1 = coarse sandblasted). */
    val frostGrainStrength: Float = 0.29f,
    /** Whisper-thin light line along frosted glass edges. */
    val frostEdge: Boolean = true,
    /** How crisp and bright the rim highlight is (0 = off, 1 = bright glass edge). */
    val frostEdgeStrength: Float = 0.40f,
    /** High-quality full-resolution blur for frosted and liquid glass (heavier on GPU/battery). */
    val hqBlur: Boolean = false,
    /** 0 = frosted, 1 = nearly clear. */
    val glassClarity: Float = 0.5f,
    /** Glass blur multiplier. */
    val glassBlur: Float = 1f,
    /** How much the glass bends at its edges (multiplier). */
    val glassBend: Float = 1f,
    /** Rainbow fringes where the glass bends. */
    val glassRainbow: Boolean = false,
    /** The scatter of Material shapes behind the glass (off: a plain background). */
    val glassShapes: Boolean = true,
    /** Liquid glass on Home (cards over the bouncing shapes). */
    val glassHome: Boolean = true,
    /** Liquid glass on every other page (Library, More, Settings, albums, artists). */
    val glassPages: Boolean = true,
    /** The floating glass tab bar (off: the usual navigation bar). */
    val glassTabBar: Boolean = true,
    /** Dialogs, sheets and menus as glass. */
    val glassPopups: Boolean = true,
    /** The thin shine along glass edges (the tab bar and mini player always keep theirs). */
    val glassHighlights: Boolean = true,
    /** Liquid glass the way Apple does it: glass only for controls and navigation, content stays solid. */
    val faithfulGlass: Boolean = false,
    /** Material 3 Expressive by the book: the stock motion and type, none of PastaPlayer's extras. */
    val faithfulExpressive: Boolean = false,
    /** The background of the whole app follows the song that's playing. */
    val songBackground: SongBackground = SongBackground.Cover,
    /** How strongly the song background shows through (0 = faint, 1 = bold). */
    val songBackgroundStrength: Float = 0.5f,
    /** Keep the bouncing Expressive shapes drifting behind every page, not just Home. */
    val liveBackgroundEverywhere: Boolean = false,
    /** The whole app takes its colours from the cover of the song that's playing. */
    val songColors: Boolean = true,
    /** Look up lyrics on LRCLIB when a song has none of its own (sends its title, artist, album and length). */
    val lyricsOnline: Boolean = false,
    /** Lines further from the one being sung blur out. */
    val lyricsBlur: Boolean = true,
    /** The line being sung glows softly in the song's colour. */
    val lyricsGlow: Boolean = true,
    /** Full screen lyrics put on a show: posters, scenery and sparks. Off, they look as they do on Now Playing. */
    val lyricsEffects: Boolean = true,
    /** Lyrics text size (multiplier). */
    val lyricsSize: Float = 1f,
    /** The folder the user picked for .lrc files (a document tree URI), if any. */
    val lyricsFolder: String? = null,
    /** The line being sung shows over the cover while the lyrics are closed. */
    val lyricsOnCover: Boolean = true,
    /** Carbonara-Sync listens to songs, on the phone, to find when each word is sung. */
    val lyricsListen: Boolean = true,
    /** The seek bar's squiggle moves at the speed of the song's beat. */
    val squiggleBeat: Boolean = false,
    /** PC: a notification saying what's come on, while the window isn't in front. */
    val songNotices: Boolean = false,
    /** The Now Playing screen: the cover's shape, whether the seek bar squiggles, and whether it has a volume bar. */
    val coverShape: CoverShape = CoverShape.Rounded,
    val wavySeek: Boolean = true,
    val playerVolume: Boolean = true,
    /** PastaPlayer's own equalizer. */
    val equalizer: Boolean = false,
    /** How far each of its bands is up or down, in dB (see Equalizer.Bands). */
    val eqGains: List<Float> = Equalizer.Flat,
    /** The last ones that were the user's own, to come back to after trying a preset. */
    val eqOwn: List<Float>? = null,
    /** What separates several artists in a song's tag (see ArtistSeparator). */
    val artistSeparators: String = ArtistNames.DefaultSeparators,
    /** Better Together: tell Pastaboard (the keyboard) which song is playing, for its Song colors and Share Song. */
    val coolNowPlaying: Boolean = true,
    /** Snow falls over the app (only in season, Dec 1 – Feb 1). */
    val snowfall: Boolean = false,
    /** Snow piles up at the bottom of the screen. */
    val snowPile: Boolean = true,
    /** Snow on the ground is still there next time you open the app. */
    val snowKeep: Boolean = false,
    /** Nothing removes the snow on the ground (it still slides when you tilt). */
    val snowStick: Boolean = false,
    /** How fast snow falls (multiplier). */
    val snowSpeed: Float = 1f,
    /** How much snow falls (multiplier). */
    val snowRate: Float = 1f,
    /** TV: Play here, Devices, Home and Settings are small round buttons on the album's cover, rather than beside it. */
    val tvCoverButtons: Boolean = true,
    /** TV: cards are frosted glass, rather than solid. */
    val tvFrost: Boolean = true,
    /** TV: the bouncing shapes drift behind Now Playing too. */
    val tvPlayerShapes: Boolean = false,
    /** The user's own layout for each screen that has one, as text (see the layout package). Per device. */
    val layouts: Map<ScreenId, String> = emptyMap(),
    /** The tabs, in order, and which are shown. Per device. */
    val tabs: List<TabChoice> = DefaultTabs,
    /** The tab the app opens on (see [openTab]). Per device. */
    val startTab: AppTab = AppTab.Home,
    /** The player's buttons, in order, and which are shown. */
    val playerButtons: List<ButtonChoice> = DefaultButtons,
    /** How big the player's buttons are (multiplier). */
    val playerButtonSize: Float = 1f,
    val playerButtonShape: ButtonShape = ButtonShape.Standard,
    /** What swiping, double tapping and holding the cover do. */
    val coverSwipe: GestureAction = GestureAction.Skip,
    val coverDoubleTap: GestureAction = GestureAction.None,
    val coverHold: GestureAction = GestureAction.None,
    /** How round corners are: 0 = square, 1 = as designed, 2 = very round. */
    val roundness: Float = 1f,
    /** How things move: 0 = calm, 1 = as designed, 2 = very bouncy. */
    val motion: Float = 1f,
    /** How strong vibrations are (0 = none, 1 = strongest), and what makes them. Per device. */
    val vibration: Float = 0.35f,
    val vibrateButtons: Boolean = true,
    val vibrateLongPress: Boolean = true,
    val vibrateSliders: Boolean = true,
    val vibrateLyrics: Boolean = false,
    val lyricsAlign: LyricsAlign = LyricsAlign.Start,
    /** Space between lyrics lines (multiplier). */
    val lyricsSpacing: Float = 1f,
    /** The lyrics' own Google Fonts family (or "System font"); null for the app's. */
    val lyricsFont: String? = null,
    /** The lyrics' own font weight (100 to 900); null for the usual. */
    val lyricsWeight: Int? = null,
    val lyricsWordStyle: LyricsWordStyle = LyricsWordStyle.Fill,
    /** Colours (ARGB) for sung words, ones still to come and backing vocals; null for the usual. */
    val lyricsSungColor: Int? = null,
    val lyricsUpcomingColor: Int? = null,
    val lyricsBackingColor: Int? = null,
    val libraryView: LibraryView = LibraryView.List,
    /** Columns in the Library's grid; 0 picks by the screen's width. */
    val libraryColumns: Int = 0,
    val libraryDensity: LibraryDensity = LibraryDensity.Normal,
    /** What song rows show besides the title. */
    val rowShows: Set<RowPart> = DefaultRowParts,
    /** What swiping a song does. */
    val swipeRight: SwipeAction = SwipeAction.None,
    val swipeLeft: SwipeAction = SwipeAction.None,
    /** Shuffle brings favorites up more often, and more scattered. */
    val favoriteShuffle: Boolean = false,
    /** Suggest favoriting songs played a lot, and hearing skipped ones less. */
    val suggestions: Boolean = true,
    /** Songs the user agreed to hear less come up less. */
    val rarer: Boolean = true,
    /** The first-time setup is done, or was never needed. Per device. */
    val setupDone: Boolean = false,
    /** Ask now and then how the user likes the app. */
    val feedback: Boolean = true,
    /** When that was last asked (milliseconds), 0 for never. Per device. */
    val feedbackAskedAt: Long = 0L,
)

val SeedColors = listOf(
    0xFF6750A4.toInt(), // violet
    0xFF4A6CF7.toInt(), // blue
    0xFF00897B.toInt(), // teal
    0xFF4CAF50.toInt(), // green
    0xFFF9A825.toInt(), // amber
    0xFFFF7043.toInt(), // orange
    0xFFE53935.toInt(), // red
    0xFFEC407A.toInt(), // pink
    0xFF8D6E63.toInt(), // brown
    0xFF607D8B.toInt(), // slate
)

/** Fonts offered in the picker; any other Google Fonts family can be typed in by name. */
val SuggestedFonts = listOf(
    "Roboto Flex", "Inter", "Nunito", "Lexend", "Outfit", "Figtree", "DM Sans", "Manrope",
    "Rubik", "Quicksand", "Poppins", "Space Grotesk", "Comfortaa", "Atkinson Hyperlegible",
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** A setting as other devices get it: its name, what it is (null: nothing picked) and when it was last changed. */
data class SyncedSetting(val name: String, val value: Any?, val changed: Long)

/** The settings, as they're stored. [installedBefore] says whether the app was here before this install or update. */
class SettingsStore(private val data: DataStore<Preferences>, installedBefore: () -> Boolean = { false }) {
    /** Asked once, the first time it's needed. */
    private val wasHere by lazy(installedBefore)

    private val THEME = stringPreferencesKey("theme_mode")
    private val DYNAMIC = booleanPreferencesKey("dynamic_color")
    private val SEED = intPreferencesKey("seed_color")
    private val STYLE = stringPreferencesKey("color_style")
    private val FONT = stringPreferencesKey("font_name")
    private val AMOLED = booleanPreferencesKey("amoled")
    private val CONTRAST = floatPreferencesKey("contrast")
    private val ULTRA = booleanPreferencesKey("ultra_expressive")
    private val ULTRA_MAX = booleanPreferencesKey("ultra_max")
    private val SMART_EXPRESSIVE = booleanPreferencesKey("smart_expressive")
    private val LIQUID_GLASS = booleanPreferencesKey("liquid_glass")
    private val FROSTED_GLASS = booleanPreferencesKey("frosted_glass")
    private val FAITHFUL_FROST = booleanPreferencesKey("faithful_frost")
    private val FROST_TINT = floatPreferencesKey("frost_tint")
    private val FROST_BLUR = floatPreferencesKey("frost_blur")
    private val FROST_GRAIN = booleanPreferencesKey("frost_grain")
    private val FROST_MATTE = floatPreferencesKey("frost_matte")
    private val FROST_GRAIN_STRENGTH = floatPreferencesKey("frost_grain_strength")
    private val FROST_EDGE = booleanPreferencesKey("frost_edge")
    private val FROST_EDGE_STRENGTH = floatPreferencesKey("frost_edge_strength")
    private val HQ_BLUR = booleanPreferencesKey("hq_blur")
    private val GLASS_CLARITY = floatPreferencesKey("glass_clarity")
    private val GLASS_BLUR = floatPreferencesKey("glass_blur")
    private val GLASS_BEND = floatPreferencesKey("glass_bend")
    private val GLASS_RAINBOW = booleanPreferencesKey("glass_rainbow")
    private val GLASS_SHAPES = booleanPreferencesKey("glass_shapes")
    private val GLASS_HOME = booleanPreferencesKey("glass_home")
    private val GLASS_PAGES = booleanPreferencesKey("glass_pages")
    private val GLASS_TAB_BAR = booleanPreferencesKey("glass_tab_bar")
    private val GLASS_POPUPS = booleanPreferencesKey("glass_popups")
    private val GLASS_HIGHLIGHTS = booleanPreferencesKey("glass_highlights")
    private val FAITHFUL_GLASS = booleanPreferencesKey("faithful_glass")
    private val FAITHFUL_EXPRESSIVE = booleanPreferencesKey("faithful_expressive")
    private val SONG_BACKGROUND = stringPreferencesKey("song_background")
    private val SONG_BACKGROUND_STRENGTH = floatPreferencesKey("song_background_strength")
    private val LIVE_BACKGROUND_EVERYWHERE = booleanPreferencesKey("live_background_everywhere")
    private val SONG_COLORS = booleanPreferencesKey("song_colors")
    private val LYRICS_ONLINE = booleanPreferencesKey("lyrics_online")
    private val LYRICS_BLUR = booleanPreferencesKey("lyrics_blur")
    private val LYRICS_GLOW = booleanPreferencesKey("lyrics_glow")
    private val LYRICS_EFFECTS = booleanPreferencesKey("lyrics_effects")
    private val LYRICS_SIZE = floatPreferencesKey("lyrics_size")
    private val LYRICS_FOLDER = stringPreferencesKey("lyrics_folder")
    private val LYRICS_ON_COVER = booleanPreferencesKey("lyrics_on_cover")
    private val LYRICS_LISTEN = booleanPreferencesKey("lyrics_listen")
    private val SQUIGGLE_BEAT = booleanPreferencesKey("squiggle_beat")
    private val SONG_NOTICES = booleanPreferencesKey("song_notices")
    private val COVER_SHAPE = stringPreferencesKey("cover_shape")
    private val WAVY_SEEK = booleanPreferencesKey("wavy_seek")
    private val PLAYER_VOLUME = booleanPreferencesKey("player_volume")
    private val EQUALIZER = booleanPreferencesKey("equalizer")
    private val EQ_GAINS = stringPreferencesKey("eq_gains")
    private val EQ_OWN = stringPreferencesKey("eq_own")
    private val ARTIST_SEPARATORS = stringPreferencesKey("artist_separators")
    private val COOL_NOW_PLAYING = booleanPreferencesKey("cool_now_playing")
    private val SNOWFALL = booleanPreferencesKey("snowfall")
    private val SNOW_PILE = booleanPreferencesKey("snow_pile")
    private val SNOW_KEEP = booleanPreferencesKey("snow_keep")
    private val SNOW_STICK = booleanPreferencesKey("snow_stick")
    private val SNOW_SPEED = floatPreferencesKey("snow_speed")
    private val SNOW_RATE = floatPreferencesKey("snow_rate")
    private val TV_COVER_BUTTONS = booleanPreferencesKey("tv_cover_buttons")
    private val TV_FROST = booleanPreferencesKey("tv_frost")
    private val TV_PLAYER_SHAPES = booleanPreferencesKey("tv_player_shapes")
    private val LAYOUTS = ScreenId.entries.associateWith { stringPreferencesKey("layout_" + it.name.lowercase()) }
    private val TABS = stringPreferencesKey("tabs")
    private val START_TAB = stringPreferencesKey("start_tab")
    private val PLAYER_BUTTONS = stringPreferencesKey("player_buttons")
    private val PLAYER_BUTTON_SIZE = floatPreferencesKey("player_button_size")
    private val PLAYER_BUTTON_SHAPE = stringPreferencesKey("player_button_shape")
    private val COVER_SWIPE = stringPreferencesKey("cover_swipe")
    private val COVER_DOUBLE_TAP = stringPreferencesKey("cover_double_tap")
    private val COVER_HOLD = stringPreferencesKey("cover_hold")
    private val ROUNDNESS = floatPreferencesKey("roundness")
    private val MOTION = floatPreferencesKey("motion")
    private val VIBRATION = floatPreferencesKey("vibration")
    private val VIBRATE_BUTTONS = booleanPreferencesKey("vibrate_buttons")
    private val VIBRATE_LONG_PRESS = booleanPreferencesKey("vibrate_long_press")
    private val VIBRATE_SLIDERS = booleanPreferencesKey("vibrate_sliders")
    private val VIBRATE_LYRICS = booleanPreferencesKey("vibrate_lyrics")
    private val LYRICS_ALIGN = stringPreferencesKey("lyrics_align")
    private val LYRICS_SPACING = floatPreferencesKey("lyrics_spacing")
    private val LYRICS_FONT = stringPreferencesKey("lyrics_font")
    private val LYRICS_WEIGHT = intPreferencesKey("lyrics_weight")
    private val LYRICS_WORD_STYLE = stringPreferencesKey("lyrics_word_style")
    private val LYRICS_SUNG_COLOR = intPreferencesKey("lyrics_sung_color")
    private val LYRICS_UPCOMING_COLOR = intPreferencesKey("lyrics_upcoming_color")
    private val LYRICS_BACKING_COLOR = intPreferencesKey("lyrics_backing_color")
    private val LIBRARY_VIEW = stringPreferencesKey("library_view")
    private val LIBRARY_COLUMNS = intPreferencesKey("library_columns")
    private val LIBRARY_DENSITY = stringPreferencesKey("library_density")
    private val ROW_SHOWS = stringPreferencesKey("row_shows")
    private val SWIPE_RIGHT = stringPreferencesKey("swipe_right")
    private val SWIPE_LEFT = stringPreferencesKey("swipe_left")
    private val FAVORITE_SHUFFLE = booleanPreferencesKey("favorite_shuffle")
    private val SUGGESTIONS = booleanPreferencesKey("suggestions")
    private val RARER = booleanPreferencesKey("rarer")
    private val SETUP_DONE = booleanPreferencesKey("setup_done")
    private val FEEDBACK = booleanPreferencesKey("feedback")
    private val FEEDBACK_ASKED_AT = longPreferencesKey("feedback_asked_at")

    /** Settings that are simply not stored when nothing's picked. */
    private val OptionalText = listOf<Preferences.Key<*>>(FONT, LYRICS_FONT)
    private val OptionalNumbers = listOf<Preferences.Key<*>>(LYRICS_WEIGHT, LYRICS_SUNG_COLOR, LYRICS_UPCOMING_COLOR, LYRICS_BACKING_COLOR)

    private inline fun <reified T : Enum<T>> Preferences.pick(key: Preferences.Key<String>, otherwise: T): T =
        this[key]?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: otherwise

    private fun Preferences.within(key: Preferences.Key<Float>, range: ClosedFloatingPointRange<Float>, otherwise: Float): Float =
        this[key]?.takeIf { it.isFinite() }?.coerceIn(range) ?: otherwise

    /** An install from before this was noted: something was stored by then, or the app was here already. */
    private fun setupDone(p: Preferences): Boolean = p[SETUP_DONE] ?: (p.asMap().isNotEmpty() || wasHere)

    private fun read(p: Preferences): AppSettings {
        val d = AppSettings()
        return AppSettings(
            themeMode = p[THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: d.themeMode,
            dynamicColor = p[DYNAMIC] ?: d.dynamicColor,
            seedColor = p[SEED] ?: d.seedColor,
            colorStyle = p[STYLE]?.let { runCatching { ColorStyle.valueOf(it) }.getOrNull() } ?: d.colorStyle,
            fontName = p[FONT]?.takeIf { it.isNotBlank() },
            amoled = p[AMOLED] ?: d.amoled,
            contrast = p[CONTRAST] ?: d.contrast,
            ultraExpressive = p[ULTRA] ?: d.ultraExpressive,
            ultraMax = p[ULTRA_MAX] ?: d.ultraMax,
            smartExpressive = p[SMART_EXPRESSIVE] ?: d.smartExpressive,
            liquidGlass = p[LIQUID_GLASS] ?: d.liquidGlass,
            frostedGlass = p[FROSTED_GLASS] ?: d.frostedGlass,
            faithfulFrost = p[FAITHFUL_FROST] ?: d.faithfulFrost,
            frostTint = p[FROST_TINT] ?: d.frostTint,
            frostBlur = p[FROST_BLUR] ?: d.frostBlur,
            frostGrain = p[FROST_GRAIN] ?: d.frostGrain,
            frostMatte = p[FROST_MATTE] ?: d.frostMatte,
            frostGrainStrength = p[FROST_GRAIN_STRENGTH] ?: d.frostGrainStrength,
            frostEdge = p[FROST_EDGE] ?: d.frostEdge,
            frostEdgeStrength = p[FROST_EDGE_STRENGTH] ?: d.frostEdgeStrength,
            hqBlur = p[HQ_BLUR] ?: d.hqBlur,
            glassClarity = p[GLASS_CLARITY] ?: d.glassClarity,
            glassBlur = p[GLASS_BLUR] ?: d.glassBlur,
            glassBend = p[GLASS_BEND] ?: d.glassBend,
            glassRainbow = p[GLASS_RAINBOW] ?: d.glassRainbow,
            glassShapes = p[GLASS_SHAPES] ?: d.glassShapes,
            glassHome = p[GLASS_HOME] ?: d.glassHome,
            glassPages = p[GLASS_PAGES] ?: d.glassPages,
            glassTabBar = p[GLASS_TAB_BAR] ?: d.glassTabBar,
            glassPopups = p[GLASS_POPUPS] ?: d.glassPopups,
            glassHighlights = p[GLASS_HIGHLIGHTS] ?: d.glassHighlights,
            faithfulGlass = p[FAITHFUL_GLASS] ?: d.faithfulGlass,
            faithfulExpressive = p[FAITHFUL_EXPRESSIVE] ?: d.faithfulExpressive,
            songBackground = p[SONG_BACKGROUND]?.let { runCatching { SongBackground.valueOf(it) }.getOrNull() } ?: d.songBackground,
            songBackgroundStrength = p[SONG_BACKGROUND_STRENGTH] ?: d.songBackgroundStrength,
            liveBackgroundEverywhere = p[LIVE_BACKGROUND_EVERYWHERE] ?: d.liveBackgroundEverywhere,
            songColors = p[SONG_COLORS] ?: d.songColors,
            lyricsOnline = p[LYRICS_ONLINE] ?: d.lyricsOnline,
            lyricsBlur = p[LYRICS_BLUR] ?: d.lyricsBlur,
            lyricsGlow = p[LYRICS_GLOW] ?: d.lyricsGlow,
            lyricsEffects = p[LYRICS_EFFECTS] ?: d.lyricsEffects,
            lyricsSize = p[LYRICS_SIZE] ?: d.lyricsSize,
            lyricsFolder = p[LYRICS_FOLDER]?.takeIf { it.isNotEmpty() },
            lyricsOnCover = p[LYRICS_ON_COVER] ?: d.lyricsOnCover,
            lyricsListen = p[LYRICS_LISTEN] ?: d.lyricsListen,
            squiggleBeat = p[SQUIGGLE_BEAT] ?: d.squiggleBeat,
            songNotices = p[SONG_NOTICES] ?: d.songNotices,
            coverShape = CoverShape.entries.firstOrNull { it.name == p[COVER_SHAPE] } ?: d.coverShape,
            wavySeek = p[WAVY_SEEK] ?: d.wavySeek,
            playerVolume = p[PLAYER_VOLUME] ?: d.playerVolume,
            equalizer = p[EQUALIZER] ?: d.equalizer,
            eqGains = p[EQ_GAINS]?.let(Equalizer::read) ?: d.eqGains,
            eqOwn = p[EQ_OWN]?.let(Equalizer::read),
            artistSeparators = p[ARTIST_SEPARATORS] ?: d.artistSeparators,
            coolNowPlaying = p[COOL_NOW_PLAYING] ?: d.coolNowPlaying,
            snowfall = p[SNOWFALL] ?: d.snowfall,
            snowPile = p[SNOW_PILE] ?: d.snowPile,
            snowKeep = p[SNOW_KEEP] ?: d.snowKeep,
            snowStick = p[SNOW_STICK] ?: d.snowStick,
            snowSpeed = p[SNOW_SPEED] ?: d.snowSpeed,
            snowRate = p[SNOW_RATE] ?: d.snowRate,
            tvCoverButtons = p[TV_COVER_BUTTONS] ?: d.tvCoverButtons,
            tvFrost = p[TV_FROST] ?: d.tvFrost,
            tvPlayerShapes = p[TV_PLAYER_SHAPES] ?: d.tvPlayerShapes,
            layouts = buildMap { for ((screen, key) in LAYOUTS) p[key]?.let { put(screen, it) } },
            tabs = p[TABS]?.let(::readTabs) ?: d.tabs,
            startTab = p.pick(START_TAB, d.startTab),
            playerButtons = p[PLAYER_BUTTONS]?.let(::readButtons) ?: d.playerButtons,
            playerButtonSize = p.within(PLAYER_BUTTON_SIZE, 0.5f..1.6f, d.playerButtonSize),
            playerButtonShape = p.pick(PLAYER_BUTTON_SHAPE, d.playerButtonShape),
            coverSwipe = p.pick(COVER_SWIPE, d.coverSwipe),
            coverDoubleTap = p.pick(COVER_DOUBLE_TAP, d.coverDoubleTap),
            coverHold = p.pick(COVER_HOLD, d.coverHold),
            roundness = p.within(ROUNDNESS, 0f..2f, d.roundness),
            motion = p.within(MOTION, 0f..2f, d.motion),
            vibration = p.within(VIBRATION, 0f..1f, d.vibration),
            vibrateButtons = p[VIBRATE_BUTTONS] ?: d.vibrateButtons,
            vibrateLongPress = p[VIBRATE_LONG_PRESS] ?: d.vibrateLongPress,
            vibrateSliders = p[VIBRATE_SLIDERS] ?: d.vibrateSliders,
            vibrateLyrics = p[VIBRATE_LYRICS] ?: d.vibrateLyrics,
            lyricsAlign = p.pick(LYRICS_ALIGN, d.lyricsAlign),
            lyricsSpacing = p.within(LYRICS_SPACING, 0.5f..2.5f, d.lyricsSpacing),
            lyricsFont = p[LYRICS_FONT]?.takeIf { it.isNotBlank() },
            lyricsWeight = p[LYRICS_WEIGHT]?.coerceIn(100, 900),
            lyricsWordStyle = p.pick(LYRICS_WORD_STYLE, d.lyricsWordStyle),
            lyricsSungColor = p[LYRICS_SUNG_COLOR],
            lyricsUpcomingColor = p[LYRICS_UPCOMING_COLOR],
            lyricsBackingColor = p[LYRICS_BACKING_COLOR],
            libraryView = p.pick(LIBRARY_VIEW, d.libraryView),
            libraryColumns = p[LIBRARY_COLUMNS]?.coerceIn(0, 12) ?: d.libraryColumns,
            libraryDensity = p.pick(LIBRARY_DENSITY, d.libraryDensity),
            rowShows = p[ROW_SHOWS]?.let(::readRowParts) ?: d.rowShows,
            swipeRight = p.pick(SWIPE_RIGHT, d.swipeRight),
            swipeLeft = p.pick(SWIPE_LEFT, d.swipeLeft),
            favoriteShuffle = p[FAVORITE_SHUFFLE] ?: d.favoriteShuffle,
            suggestions = p[SUGGESTIONS] ?: d.suggestions,
            rarer = p[RARER] ?: d.rarer,
            setupDone = setupDone(p),
            feedback = p[FEEDBACK] ?: d.feedback,
            feedbackAskedAt = p[FEEDBACK_ASKED_AT] ?: d.feedbackAskedAt,
        )
    }

    val flow: Flow<AppSettings> get() = data.data.map(::read).distinctUntilChanged()

    /** Notes, once, whether this install needs the first-time setup; later it couldn't be told. */
    suspend fun settle() {
        if (data.data.first()[SETUP_DONE] == null) data.edit { it[SETUP_DONE] = setupDone(it) }
    }

    suspend fun update(now: Long = System.currentTimeMillis(), transform: (AppSettings) -> AppSettings) {
        data.edit { p ->
            val old = read(p)
            val new = transform(old)
            val before = mutablePreferencesOf().also { write(it, old) }
            write(p, new)
            for (k in Synced) if (p[k] != before[k]) p[changedKey(k)] = maxOf(now, (p[changedKey(k)] ?: 0L) + 1)
        }
    }

    /** Everything that other devices should have too. */
    suspend fun synced(): List<SyncedSetting> {
        val p = data.data.first()
        val all = mutablePreferencesOf().also { write(it, read(p)) }
        return Synced.map { SyncedSetting(it.name, all[it], p.changed(it, all[it])) }
    }

    /** Takes in another device's settings: whichever was changed last wins. Says whether anything changed here. */
    suspend fun merge(theirs: List<SyncedSetting>): Boolean {
        var news = false
        data.edit { p ->
            // Before anything of theirs is here to be taken for an earlier use of the app.
            p[SETUP_DONE] = setupDone(p)
            val mine = mutablePreferencesOf().also { write(it, read(p)) }
            for (s in theirs) {
                val key = Synced.firstOrNull { it.name == s.name } ?: continue
                if (s.changed <= p.changed(key, mine[key]) || !p.put(key, s.value)) continue
                p[changedKey(key)] = s.changed
                news = true
            }
        }
        return news
    }

    /** From before changes were noted: anything that isn't the way it came was picked at some point. */
    private fun Preferences.changed(key: Preferences.Key<*>, value: Any?): Long = this[changedKey(key)] ?: if (value != Defaults[key]) 1L else 0L

    private fun changedKey(key: Preferences.Key<*>) = longPreferencesKey("changed:" + key.name)

    /** Sets [key] to a [value] of the kind it should be; false if it's something else. */
    @Suppress("UNCHECKED_CAST")
    private fun MutablePreferences.put(key: Preferences.Key<*>, value: Any?): Boolean {
        val same = Defaults[key]
        when {
            value == null -> if (key in OptionalText || key in OptionalNumbers) remove(key) else return false
            same is Boolean && value is Boolean -> this[key as Preferences.Key<Boolean>] = value
            (same is Int || key in OptionalNumbers) && value is Number -> this[key as Preferences.Key<Int>] = value.toInt()
            same is Float && value is Number && value.toFloat().isFinite() -> this[key as Preferences.Key<Float>] = value.toFloat()
            (same is String || key in OptionalText) && value is String -> this[key as Preferences.Key<String>] = value
            else -> return false
        }
        return true
    }

    private val Defaults = mutablePreferencesOf().also { write(it, AppSettings()) }

    /**
     * What belongs to one device: a folder on it, what makes its own speakers or headphones sound
     * right, how the TV looks, how its screens and tabs are laid out (a phone's don't suit a PC),
     * how it vibrates, whether it's been set up and when it last asked for feedback.
     */
    private val Here: Set<Preferences.Key<*>> = setOf<Preferences.Key<*>>(
        LYRICS_FOLDER, EQUALIZER, EQ_GAINS, EQ_OWN, TV_COVER_BUTTONS, TV_FROST, TV_PLAYER_SHAPES,
        TABS, START_TAB, VIBRATION, VIBRATE_BUTTONS, VIBRATE_LONG_PRESS, VIBRATE_SLIDERS, VIBRATE_LYRICS, SETUP_DONE, FEEDBACK_ASKED_AT,
    ) + LAYOUTS.values

    private val Synced: List<Preferences.Key<*>> = Defaults.asMap().keys.filter { it !in Here } + OptionalText + OptionalNumbers

    private fun write(p: MutablePreferences, new: AppSettings) {
        p[THEME] = new.themeMode.name
        p[DYNAMIC] = new.dynamicColor
        p[SEED] = new.seedColor
        p[STYLE] = new.colorStyle.name
        if (new.fontName == null) p.remove(FONT) else p[FONT] = new.fontName
        p[AMOLED] = new.amoled
        p[CONTRAST] = new.contrast
        p[ULTRA] = new.ultraExpressive
        p[ULTRA_MAX] = new.ultraMax
        p[SMART_EXPRESSIVE] = new.smartExpressive
        p[LIQUID_GLASS] = new.liquidGlass
        p[FROSTED_GLASS] = new.frostedGlass
        p[FAITHFUL_FROST] = new.faithfulFrost
        p[FROST_TINT] = new.frostTint
        p[FROST_BLUR] = new.frostBlur
        p[FROST_GRAIN] = new.frostGrain
        p[FROST_MATTE] = new.frostMatte
        p[FROST_GRAIN_STRENGTH] = new.frostGrainStrength
        p[FROST_EDGE] = new.frostEdge
        p[FROST_EDGE_STRENGTH] = new.frostEdgeStrength
        p[HQ_BLUR] = new.hqBlur
        p[GLASS_CLARITY] = new.glassClarity
        p[GLASS_BLUR] = new.glassBlur
        p[GLASS_BEND] = new.glassBend
        p[GLASS_RAINBOW] = new.glassRainbow
        p[GLASS_SHAPES] = new.glassShapes
        p[GLASS_HOME] = new.glassHome
        p[GLASS_PAGES] = new.glassPages
        p[GLASS_TAB_BAR] = new.glassTabBar
        p[GLASS_POPUPS] = new.glassPopups
        p[GLASS_HIGHLIGHTS] = new.glassHighlights
        p[FAITHFUL_GLASS] = new.faithfulGlass
        p[FAITHFUL_EXPRESSIVE] = new.faithfulExpressive
        p[SONG_BACKGROUND] = new.songBackground.name
        p[SONG_BACKGROUND_STRENGTH] = new.songBackgroundStrength
        p[LIVE_BACKGROUND_EVERYWHERE] = new.liveBackgroundEverywhere
        p[SONG_COLORS] = new.songColors
        p[LYRICS_ONLINE] = new.lyricsOnline
        p[LYRICS_BLUR] = new.lyricsBlur
        p[LYRICS_GLOW] = new.lyricsGlow
        p[LYRICS_EFFECTS] = new.lyricsEffects
        p[LYRICS_SIZE] = new.lyricsSize
        if (new.lyricsFolder != null) p[LYRICS_FOLDER] = new.lyricsFolder else p.remove(LYRICS_FOLDER)
        p[LYRICS_ON_COVER] = new.lyricsOnCover
        p[LYRICS_LISTEN] = new.lyricsListen
        p[SQUIGGLE_BEAT] = new.squiggleBeat
        p[SONG_NOTICES] = new.songNotices
        p[COVER_SHAPE] = new.coverShape.name
        p[WAVY_SEEK] = new.wavySeek
        p[PLAYER_VOLUME] = new.playerVolume
        p[EQUALIZER] = new.equalizer
        p[EQ_GAINS] = Equalizer.write(new.eqGains)
        if (new.eqOwn != null) p[EQ_OWN] = Equalizer.write(new.eqOwn) else p.remove(EQ_OWN)
        p[ARTIST_SEPARATORS] = new.artistSeparators
        p[COOL_NOW_PLAYING] = new.coolNowPlaying
        p[SNOWFALL] = new.snowfall
        p[SNOW_PILE] = new.snowPile
        p[SNOW_KEEP] = new.snowKeep
        p[SNOW_STICK] = new.snowStick
        p[SNOW_SPEED] = new.snowSpeed
        p[SNOW_RATE] = new.snowRate
        p[TV_COVER_BUTTONS] = new.tvCoverButtons
        p[TV_FROST] = new.tvFrost
        p[TV_PLAYER_SHAPES] = new.tvPlayerShapes
        for ((screen, key) in LAYOUTS) p.keep(key, new.layouts[screen])
        p[TABS] = writeTabs(new.tabs)
        p[START_TAB] = new.startTab.name
        p[PLAYER_BUTTONS] = writeButtons(new.playerButtons)
        p[PLAYER_BUTTON_SIZE] = new.playerButtonSize
        p[PLAYER_BUTTON_SHAPE] = new.playerButtonShape.name
        p[COVER_SWIPE] = new.coverSwipe.name
        p[COVER_DOUBLE_TAP] = new.coverDoubleTap.name
        p[COVER_HOLD] = new.coverHold.name
        p[ROUNDNESS] = new.roundness
        p[MOTION] = new.motion
        p[VIBRATION] = new.vibration
        p[VIBRATE_BUTTONS] = new.vibrateButtons
        p[VIBRATE_LONG_PRESS] = new.vibrateLongPress
        p[VIBRATE_SLIDERS] = new.vibrateSliders
        p[VIBRATE_LYRICS] = new.vibrateLyrics
        p[LYRICS_ALIGN] = new.lyricsAlign.name
        p[LYRICS_SPACING] = new.lyricsSpacing
        p.keep(LYRICS_FONT, new.lyricsFont)
        p.keep(LYRICS_WEIGHT, new.lyricsWeight)
        p[LYRICS_WORD_STYLE] = new.lyricsWordStyle.name
        p.keep(LYRICS_SUNG_COLOR, new.lyricsSungColor)
        p.keep(LYRICS_UPCOMING_COLOR, new.lyricsUpcomingColor)
        p.keep(LYRICS_BACKING_COLOR, new.lyricsBackingColor)
        p[LIBRARY_VIEW] = new.libraryView.name
        p[LIBRARY_COLUMNS] = new.libraryColumns
        p[LIBRARY_DENSITY] = new.libraryDensity.name
        p[ROW_SHOWS] = writeRowParts(new.rowShows)
        p[SWIPE_RIGHT] = new.swipeRight.name
        p[SWIPE_LEFT] = new.swipeLeft.name
        p[FAVORITE_SHUFFLE] = new.favoriteShuffle
        p[SUGGESTIONS] = new.suggestions
        p[RARER] = new.rarer
        p[SETUP_DONE] = new.setupDone
        p[FEEDBACK] = new.feedback
        p[FEEDBACK_ASKED_AT] = new.feedbackAskedAt
    }

    private fun <T> MutablePreferences.keep(key: Preferences.Key<T>, value: T?) {
        if (value != null) this[key] = value else remove(key)
    }

    // ---- Presets ----

    /** What a preset takes along: the look and the layout, nothing about this device's files, sound, network or privacy. */
    private val Look: List<Preferences.Key<*>> = listOf(
        THEME, DYNAMIC, SEED, STYLE, FONT, AMOLED, CONTRAST, ULTRA, ULTRA_MAX, SMART_EXPRESSIVE,
        LIQUID_GLASS, FROSTED_GLASS, FAITHFUL_FROST, FROST_TINT, FROST_BLUR, FROST_GRAIN, FROST_MATTE, FROST_GRAIN_STRENGTH,
        FROST_EDGE, FROST_EDGE_STRENGTH, HQ_BLUR, GLASS_CLARITY, GLASS_BLUR, GLASS_BEND, GLASS_RAINBOW, GLASS_SHAPES,
        GLASS_HOME, GLASS_PAGES, GLASS_TAB_BAR, GLASS_POPUPS, GLASS_HIGHLIGHTS, FAITHFUL_GLASS, FAITHFUL_EXPRESSIVE,
        SONG_BACKGROUND, SONG_BACKGROUND_STRENGTH, LIVE_BACKGROUND_EVERYWHERE, SONG_COLORS,
        LYRICS_BLUR, LYRICS_GLOW, LYRICS_EFFECTS, LYRICS_SIZE, LYRICS_ON_COVER, LYRICS_ALIGN, LYRICS_SPACING, LYRICS_FONT,
        LYRICS_WEIGHT, LYRICS_WORD_STYLE, LYRICS_SUNG_COLOR, LYRICS_UPCOMING_COLOR, LYRICS_BACKING_COLOR,
        SQUIGGLE_BEAT, COVER_SHAPE, WAVY_SEEK, PLAYER_VOLUME, SNOWFALL, SNOW_PILE, SNOW_KEEP, SNOW_STICK, SNOW_SPEED, SNOW_RATE,
        TV_COVER_BUTTONS, TV_FROST, TV_PLAYER_SHAPES,
        TABS, START_TAB, PLAYER_BUTTONS, PLAYER_BUTTON_SIZE, PLAYER_BUTTON_SHAPE, COVER_SWIPE, COVER_DOUBLE_TAP, COVER_HOLD,
        ROUNDNESS, MOTION, LIBRARY_VIEW, LIBRARY_COLUMNS, LIBRARY_DENSITY, ROW_SHOWS, SWIPE_RIGHT, SWIPE_LEFT,
    ) + LAYOUTS.values

    /** The look of [settings], by stored name; null for what isn't set. */
    internal fun look(settings: AppSettings): Map<String, Any?> {
        val p = mutablePreferencesOf().also { write(it, settings) }
        return Look.associate { it.name to p[it] }
    }

    /** What a preset's [text] says the value called [name] is, or null if that isn't part of a look or doesn't make sense. */
    internal fun lookValue(name: String, text: String): Any? {
        val key = Look.firstOrNull { it.name == name } ?: return null
        val same = Defaults[key]
        return when {
            same is Boolean -> text.toBooleanStrictOrNull()
            same is Int || key in OptionalNumbers -> text.toIntOrNull()
            same is Float -> text.toFloatOrNull()?.takeIf { it.isFinite() && it in -10f..10f }
            else -> text.takeIf { it.length <= MaxText }
        }
    }

    /** Whether a preset may leave [name] unset. */
    internal fun lookOptional(name: String): Boolean =
        (OptionalText + OptionalNumbers + LAYOUTS.values).any { it.name == name }

    /** [settings] with the look in [values] (from [lookValue]; null unsets). Anything else stays. */
    internal fun withLook(settings: AppSettings, values: Map<String, Any?>): AppSettings {
        val p = mutablePreferencesOf().also { write(it, settings) }
        for (key in Look) {
            if (key.name !in values) continue
            val value = values[key.name]
            if (key in LAYOUTS.values) {
                @Suppress("UNCHECKED_CAST")
                p.keep(key as Preferences.Key<String>, value as? String)
            } else p.put(key, value)
        }
        return read(p)
    }

    private val PRESETS = stringPreferencesKey("presets")

    /** The saved presets' text. */
    internal val presets: Flow<String> get() = data.data.map { it[PRESETS] ?: "" }.distinctUntilChanged()

    internal suspend fun editPresets(change: (String) -> String) {
        data.edit { p ->
            p[SETUP_DONE] = setupDone(p)
            p[PRESETS] = change(p[PRESETS] ?: "")
        }
    }

    private companion object {
        const val MaxText = 4_000
    }
}

object SettingsRepository {
    @Volatile private var store: SettingsStore? = null

    fun store(context: Context): SettingsStore = store ?: synchronized(this) {
        store ?: context.applicationContext.let { app -> SettingsStore(app.dataStore) { installedBefore(app) } }.also { store = it }
    }

    fun flow(context: Context): Flow<AppSettings> = store(context).let { s -> s.flow.onStart { s.settle() } }

    suspend fun current(context: Context): AppSettings = flow(context).first()

    suspend fun update(context: Context, transform: (AppSettings) -> AppSettings) {
        store(context).update(transform = transform)
        com.rigatoni534.pastaplayer.sync.Sync.nudge()
    }
}
