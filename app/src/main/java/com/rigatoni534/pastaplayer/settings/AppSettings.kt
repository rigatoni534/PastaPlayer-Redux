package com.rigatoni534.pastaplayer.settings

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

/** The settings, as they're stored. */
class SettingsStore(private val data: DataStore<Preferences>) {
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
        )
    }

    val flow: Flow<AppSettings> get() = data.data.map(::read).distinctUntilChanged()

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
            value == null -> if (key == FONT) remove(key) else return false
            same is Boolean && value is Boolean -> this[key as Preferences.Key<Boolean>] = value
            same is Int && value is Number -> this[key as Preferences.Key<Int>] = value.toInt()
            same is Float && value is Number -> this[key as Preferences.Key<Float>] = value.toFloat()
            (same is String || key == FONT) && value is String -> this[key as Preferences.Key<String>] = value
            else -> return false
        }
        return true
    }

    private val Defaults = mutablePreferencesOf().also { write(it, AppSettings()) }

    /** What belongs to one device: a folder on it, what makes its own speakers or headphones sound right, and how the TV looks. */
    private val Here = setOf<Preferences.Key<*>>(LYRICS_FOLDER, EQUALIZER, EQ_GAINS, EQ_OWN, TV_COVER_BUTTONS, TV_FROST, TV_PLAYER_SHAPES)

    private val Synced: List<Preferences.Key<*>> = Defaults.asMap().keys.filter { it !in Here } + FONT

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
    }
}

object SettingsRepository {
    @Volatile private var store: SettingsStore? = null

    fun store(context: Context): SettingsStore = store ?: synchronized(this) { store ?: SettingsStore(context.applicationContext.dataStore).also { store = it } }

    fun flow(context: Context): Flow<AppSettings> = store(context).flow

    suspend fun current(context: Context): AppSettings = flow(context).first()

    suspend fun update(context: Context, transform: (AppSettings) -> AppSettings) {
        store(context).update(transform = transform)
        com.rigatoni534.pastaplayer.sync.Sync.nudge()
    }
}
