package com.rigatoni534.pastaplayer.settings

import androidx.annotation.DrawableRes
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.extras.SuperstormFrom
import com.rigatoni534.pastaplayer.ui.theme.FlexName

/* Every setting there is, page by page. The words here are the words on every device. */

private fun item(
    id: String,
    title: String,
    @DrawableRes icon: Int,
    control: Control,
    about: String = "",
    on: Set<Where> = Everywhere,
    keys: List<String> = emptyList(),
    words: String = "",
    shown: (AppSettings, Here) -> Boolean = { _, _ -> true },
    enabled: (AppSettings, Here) -> Boolean = { _, _ -> true },
    findable: Boolean = true,
    says: ((AppSettings, Here) -> String)? = null,
) = SettingItem(id, title, icon, control, on, says ?: { _, _ -> about }, shown, enabled, keys, words, findable)

private fun toggle(get: (AppSettings) -> Boolean, confirm: Confirm? = null, set: (AppSettings, Boolean) -> AppSettings) = Control.Toggle(get, set, confirm)

private fun slide(
    get: (AppSettings) -> Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    says: (Float) -> String,
    tvTop: Float = range.endInclusive,
    set: (AppSettings, Float) -> AppSettings,
) = Control.Slide(get, set, range, step, says, tvTop)

private fun <T> choice(values: List<T>, name: (T) -> String, get: (AppSettings) -> T, set: (AppSettings, T) -> AppSettings) =
    Control.Choice({ values.map(name) }, { values.indexOf(get(it)) }, { s, i -> set(s, values[i]) })

private fun percent(v: Float) = "${(v * 100).toInt()}%"
private fun times(v: Float) = "${"%.1f".format(v)}×"

private fun section(title: String?, vararg items: SettingItem) = SettingsSection(title, items.toList())

// ---- What some of them depend on ----------------------------------------------------------------

private val AppSettings.liquid get() = liquidGlass
private val AppSettings.frost get() = frostedGlass && !liquidGlass
private val AppSettings.glassOff get() = !liquid && !frost
private val AppSettings.tunable get() = liquid && !faithfulGlass

private fun ownColors(s: AppSettings, here: Here) = !s.dynamicColor || !here.materialYou

private fun snowing(s: AppSettings, here: Here) = here.season && s.snowfall
private fun piling(s: AppSettings, here: Here) = snowing(s, here) && s.snowPile

/** A TV only offers snow in season; the others show when it comes back. */
private fun snowShown(s: AppSettings, here: Here) = here.where != Where.Tv || here.season

/** With [preset]'s colors, as the row of themes picks them. */
internal fun AppSettings.withTheme(preset: ThemePreset): AppSettings = copy(
    dynamicColor = false,
    seedColor = preset.seed,
    colorStyle = preset.style,
    amoled = preset.amoled,
    themeMode = if (preset.amoled) ThemeMode.Dark else themeMode,
)

internal fun AppSettings.themeAt(): Int =
    if (dynamicColor) -1 else ThemePresets.indexOfFirst { it.seed == seedColor && it.style == colorStyle && it.amoled == amoled }

/** The lyrics' colors: the usual, white, and a few soft ones that read on a cover's colors. */
internal val LyricsSwatches: List<Int?> = listOf(null) +
    listOf(0xFFFFFFFF, 0xFFFFD54F, 0xFFFFAB91, 0xFFF48FB1, 0xFFCE93D8, 0xFF90CAF9, 0xFF80CBC4, 0xFFA5D6A7).map { it.toInt() }

/** A font as a choice: the app's own (null), the device's, the suggested ones, and one that was typed in. */
private fun fontChoice(app: String, get: (AppSettings) -> String?, set: (AppSettings, String?) -> AppSettings): Control.Choice {
    fun all(s: AppSettings): List<String?> {
        val usual = listOf<String?>(null, "System font") + SuggestedFonts
        return if (get(s) in usual) usual else usual + get(s)
    }
    return Control.Choice({ s -> all(s).map { it ?: app } }, { all(it).indexOf(get(it)) }, { s, i -> set(s, all(s)[i]) })
}

private val Weights: List<Int?> = listOf(null, 300, 400, 500, 600, 700, 800, 900)

private val TabNames = AppTab.entries

// ---- The pages -----------------------------------------------------------------------------------

private fun look() = listOf(
    section(
        "Theme",
        item("look.mode", "Mode", R.drawable.ms_dark_mode,
            choice(ThemeMode.entries, { it.name }, { it.themeMode }) { s, v -> s.copy(themeMode = v) },
            on = NotTv, keys = listOf("themeMode"), words = "light dark system"),
        item("look.themes", "Themes", R.drawable.ms_palette,
            Control.Choice({ ThemePresets.map { it.name } }, { it.themeAt() }, { s, i -> s.withTheme(ThemePresets[i]) }),
            keys = listOf("dynamicColor", "seedColor", "colorStyle", "amoled", "themeMode"), words = "color colour preset"),
        item("look.dynamic", "Wallpaper colors", R.drawable.ms_palette,
            toggle({ it.dynamicColor }) { s, v -> s.copy(dynamicColor = v) },
            keys = listOf("dynamicColor"), words = "material you windows accent colour",
            shown = { _, here -> here.materialYou },
            says = { _, here -> if (here.where == Where.Pc) "Match the accent color you picked in Windows" else "Match your wallpaper with Material You" }),
        item("look.seed", "Custom color", R.drawable.ms_palette,
            Control.Colour({ it.seedColor }, { s, v -> s.copy(seedColor = v ?: SeedColors.first()) }, SeedColors),
            keys = listOf("seedColor"), words = "colour hue accent", shown = ::ownColors),
        item("look.style", "Palette style", R.drawable.ms_palette,
            choice(ColorStyle.entries, { it.label }, { it.colorStyle }) { s, v -> s.copy(colorStyle = v) },
            keys = listOf("colorStyle"), words = "colour vibrant calm neutral", shown = ::ownColors),
        item("look.contrast", "Contrast", R.drawable.ms_brightness_auto,
            choice(listOf(0f, 0.5f, 1f), { if (it == 0f) "Standard" else if (it == 1f) "High" else "Medium" }, { it.contrast }) { s, v -> s.copy(contrast = v) },
            keys = listOf("contrast"), words = "accessibility", shown = ::ownColors),
        item("look.amoled", "Pure black", R.drawable.ms_dark_mode,
            toggle({ it.amoled }) { s, v -> s.copy(amoled = v) },
            "Black background in dark mode, easier on OLED batteries", keys = listOf("amoled"), words = "amoled oled dark"),
    ),
    section(
        "Text",
        item("look.font", "Font", R.drawable.ms_text_fields,
            fontChoice(FlexName, { it.fontName }) { s, v -> s.copy(fontName = v) },
            keys = listOf("fontName"), words = "typeface type google"),
    ),
    section(
        "Shape & motion",
        item("look.roundness", "Corner roundness", R.drawable.ms_interests,
            slide({ it.roundness }, 0f..2f, 0.1f, { when { it < 0.05f -> "Square"; it in 0.95f..1.05f -> "As designed"; else -> percent(it) } }) { s, v -> s.copy(roundness = v) },
            "From square to very round", keys = listOf("roundness"), words = "radius shape"),
        item("look.motion", "Motion", R.drawable.ms_auto_awesome,
            slide({ it.motion }, 0f..2f, 0.1f, { when { it < 0.05f -> "Calm"; it in 0.95f..1.05f -> "As designed"; it > 1.95f -> "Very bouncy"; else -> percent(it) } }) { s, v -> s.copy(motion = v) },
            "From calm to very bouncy", keys = listOf("motion"), words = "animation bounce speed reduce"),
    ),
    section(
        "Expressive",
        item("look.faithful", "Faithful Expressive", R.drawable.ms_verified,
            toggle({ it.faithfulExpressive }) { s, v -> s.copy(faithfulExpressive = v) },
            "Material 3 Expressive by the book: the standard motion springs, type and colors. Ultra Expressive and Smart Expressive stay off while this is on.",
            keys = listOf("faithfulExpressive")),
        item("look.ultra", "Ultra Expressive", R.drawable.ms_auto_awesome,
            toggle({ it.ultraExpressive || it.ultraMax }) { s, v -> if (v) s.copy(ultraExpressive = true) else s.copy(ultraExpressive = false, ultraMax = false) },
            "Bouncier motion and bolder colors everywhere", keys = listOf("ultraExpressive", "ultraMax"),
            enabled = { s, _ -> !s.faithfulExpressive }),
        item("look.smart", "Smart Expressive", R.drawable.ms_auto_awesome,
            toggle({ it.smartExpressive && !it.faithfulExpressive }) { s, v -> s.copy(smartExpressive = v) },
            "Animations follow what you tap: it swells up and melts into the page it opens, and back shrinks the page into where it came from",
            on = NotTv, keys = listOf("smartExpressive"), enabled = { s, _ -> !s.faithfulExpressive }),
    ),
    section(
        "Backgrounds",
        item("look.songBackground", "Song background", R.drawable.ms_album,
            choice(SongBackground.entries, { it.label }, { it.songBackground }) { s, v -> s.copy(songBackground = v) },
            "Behind the whole app while a song plays", on = NotTv, keys = listOf("songBackground"), words = "album art gradient cover"),
        item("look.songStrength", "Background strength", R.drawable.ms_visibility,
            slide({ it.songBackgroundStrength }, 0f..1f, 0.1f, { when { it < 0.25f -> "Subtle"; it < 0.6f -> "Balanced"; it < 0.85f -> "Bold"; else -> "Vivid" } }) { s, v -> s.copy(songBackgroundStrength = v) },
            on = NotTv, keys = listOf("songBackgroundStrength"), enabled = { s, _ -> s.songBackground != SongBackground.Off }),
        item("look.songColors", "Song colors", R.drawable.ms_palette,
            toggle({ it.songColors }) { s, v -> s.copy(songColors = v) },
            "The whole app takes its colors from the album cover, in your palette style. Off: only the player does.",
            on = NotTv, keys = listOf("songColors"), words = "colour cover"),
        item("look.liveEverywhere", "Live background everywhere", R.drawable.ms_auto_awesome,
            toggle({ it.liveBackgroundEverywhere }) { s, v -> s.copy(liveBackgroundEverywhere = v) },
            on = NotTv, keys = listOf("liveBackgroundEverywhere"), words = "shapes", enabled = { s, _ -> !s.faithfulExpressive },
            says = { s, _ ->
                if (s.faithfulExpressive) "Unavailable while Faithful Expressive is on"
                else "Keep the drifting Expressive shapes behind every page — they get shoved around when you switch tabs!"
            }),
        item("look.tvShapes", "Bouncing shapes", R.drawable.ms_interests,
            toggle({ it.tvPlayerShapes }) { s, v -> s.copy(tvPlayerShapes = v) },
            "Shapes drift behind Now Playing too", on = TvOnly, keys = listOf("tvPlayerShapes")),
    ),
)

private fun presets() = listOf(
    section(null, item("presets.list", "Presets", R.drawable.ms_auto_awesome, Control.Custom,
        "Save the whole look under a name, share it, or try one of ours", words = "theme save share import code file")),
)

private val HqConfirm = Confirm(
    "Enable high-quality blur?",
    "High-quality blur renders at a much higher resolution with no blur radius cap. It looks smoother and creamier behind frosted and liquid glass, but it uses noticeably more GPU power and may cause lag, stutter, or higher battery drain.",
    "I understand, turn on",
)

private fun glassSlide(
    id: String, title: String, @DrawableRes icon: Int, key: String, shown: (AppSettings) -> Boolean, enabled: (AppSettings) -> Boolean,
    control: Control.Slide, more: List<String> = emptyList(),
) = item(id, title, icon, control, on = NotTv, keys = listOf(key) + more, words = "glass", shown = { s, _ -> shown(s) }, enabled = { s, _ -> enabled(s) })

private fun glass() = listOf(
    section(
        null,
        item("glass.liquid", "Liquid glass", R.drawable.ms_water_drop,
            toggle({ it.liquidGlass }) { s, v -> s.copy(liquidGlass = v, frostedGlass = if (v) false else s.frostedGlass) },
            on = NotTv, keys = listOf("liquidGlass", "frostedGlass"), enabled = { s, _ -> !s.frost },
            says = { _, here ->
                "Cards, bars, buttons and popups turn to glass that bends and blurs what's behind it." +
                    if (here.where == Where.Pc) "" else " Bending needs Android 13 or newer."
            }),
        item("glass.frosted", "Frosted glass", R.drawable.ms_cloud,
            toggle({ it.frost }) { s, v -> s.copy(frostedGlass = v, liquidGlass = if (v) false else s.liquidGlass) },
            on = NotTv, keys = listOf("frostedGlass", "liquidGlass"), enabled = { s, _ -> !s.liquid && !s.faithfulExpressive },
            says = { s, _ ->
                if (s.faithfulExpressive) "Unavailable while Faithful Expressive is on"
                else "Smooth Material 3 Expressive matte blur for floating bars and player controls — no bending or glossy shine"
            }),
        item("glass.tvFrost", "Frosted glass", R.drawable.ms_water_drop,
            toggle({ it.tvFrost }) { s, v -> s.copy(tvFrost = v) },
            "Off is solid, and lighter on the TV", on = TvOnly, keys = listOf("tvFrost")),
        item("glass.pick", "Glass", R.drawable.ms_info, Control.Note,
            "Pick Liquid glass or Frosted glass above to see its settings. Only one can be on at a time.",
            on = NotTv, shown = { s, _ -> s.glassOff }, findable = false),
    ),
    section(
        "Style",
        item("glass.faithful", "Faithful Liquid Glass", R.drawable.ms_verified,
            toggle({ it.faithfulGlass }) { s, v -> s.copy(faithfulGlass = v) },
            "Like Apple does it: glass only for navigation and controls, songs and cards stay solid, with Apple's look instead of the sliders below",
            on = NotTv, keys = listOf("faithfulGlass"), shown = { s, _ -> s.liquid }),
        item("glass.faithfulFrost", "Faithful Frosted Glass", R.drawable.ms_verified,
            toggle({ it.faithfulFrost }) { s, v -> s.copy(faithfulFrost = v) },
            "Only navigation and controls are frosted; songs and cards stay solid, like Material 3 Expressive",
            on = NotTv, keys = listOf("faithfulFrost"), shown = { s, _ -> s.frost }),
    ),
    section(
        "Where",
        item("glass.home", "Glass on Home", R.drawable.ms_home,
            toggle({ it.glassHome }) { s, v -> s.copy(glassHome = v) },
            "Glass cards over the bouncing shapes", on = NotTv, keys = listOf("glassHome"), shown = { s, _ -> s.liquid }),
        item("glass.pages", "Glass on other pages", R.drawable.ms_library_music,
            toggle({ it.glassPages }) { s, v -> s.copy(glassPages = v) },
            "Library, More, Settings, albums and artists. Off, they're the usual solid Material 3, without the shapes behind",
            on = NotTv, keys = listOf("glassPages"), shown = { s, _ -> s.liquid }),
        item("glass.shapes", "Shapes behind pages", R.drawable.ms_interests,
            toggle({ it.glassShapes }) { s, v -> s.copy(glassShapes = v) },
            on = NotTv, keys = listOf("glassShapes"), shown = { s, _ -> !s.glassOff },
            enabled = { s, _ -> if (s.liquid) s.glassPages && !s.faithfulGlass else !s.faithfulFrost && !s.liveBackgroundEverywhere },
            says = { s, _ ->
                if (s.liquid) "Still Material shapes behind the other pages, so the glass always has something to bend"
                else if (s.liveBackgroundEverywhere) "Replaced by Live background everywhere"
                else "Still Material shapes behind pages, so frosted surfaces always have soft color to diffuse"
            }),
        item("glass.tabBar", "Glass tab bar", R.drawable.ms_more_horiz,
            toggle({ it.glassTabBar }) { s, v -> s.copy(glassTabBar = v) },
            "A floating glass capsule. Off, it's the usual navigation bar", on = NotTv, keys = listOf("glassTabBar"), shown = { s, _ -> s.liquid }),
        item("glass.popups", "Glass popups", R.drawable.ms_chat_bubble,
            toggle({ it.glassPopups }) { s, v -> s.copy(glassPopups = v) },
            on = NotTv, keys = listOf("glassPopups"), shown = { s, _ -> !s.glassOff },
            says = { s, _ -> if (s.liquid) "Dialogs, sheets and menus as glass" else "Dialogs, sheets and menus as frosted glass" }),
    ),
    section(
        "Glass look",
        glassSlide("glass.clarity", "Clarity", R.drawable.ms_visibility, "glassClarity", { it.liquid }, { it.tunable },
            slide({ it.glassClarity }, 0f..1f, 0.05f, { when { it < 0.25f -> "Frosted"; it < 0.6f -> "Balanced"; it < 0.85f -> "Clear"; else -> "Crystal" } }) { s, v -> s.copy(glassClarity = v) }),
        glassSlide("glass.blur", "Glass blur", R.drawable.ms_cloud, "glassBlur", { it.liquid }, { it.tunable },
            slide({ it.glassBlur }, 0f..3f, 0.1f, { if (it < 0.05f) "None" else times(it) }) { s, v -> s.copy(glassBlur = v) }),
        glassSlide("glass.bend", "Refraction", R.drawable.ms_brightness_auto, "glassBend", { it.liquid }, { it.tunable },
            slide({ it.glassBend }, 0f..2.5f, 0.1f, { if (it < 0.05f) "Flat" else times(it) }) { s, v -> s.copy(glassBend = v) }),
        item("glass.rainbow", "Rainbow edges", R.drawable.ms_palette,
            toggle({ it.glassRainbow }) { s, v -> s.copy(glassRainbow = v) },
            "Colors split a little where the glass bends, like a real lens", on = NotTv, keys = listOf("glassRainbow"),
            shown = { s, _ -> s.liquid }, enabled = { s, _ -> s.tunable }),
        item("glass.highlights", "Edge highlights", R.drawable.ms_light_mode,
            toggle({ it.glassHighlights }) { s, v -> s.copy(glassHighlights = v) },
            "A thin shine along the edges of glass, like light catching it. Off, only the tab bar and the mini player keep theirs",
            on = NotTv, keys = listOf("glassHighlights"), shown = { s, _ -> s.liquid }),
        glassSlide("glass.tint", "Tint", R.drawable.ms_visibility, "frostTint", { it.frost }, { true },
            slide({ it.frostTint }, 0.12f..0.72f, 0.05f, { when { it < 0.28f -> "Airy"; it < 0.45f -> "Balanced"; it < 0.6f -> "Matte"; else -> "Heavy" } }) { s, v -> s.copy(frostTint = v) }),
        glassSlide("glass.frostBlur", "Frost blur", R.drawable.ms_cloud, "frostBlur", { it.frost }, { true },
            slide({ it.frostBlur }, 0.25f..2.5f, 0.1f, ::times) { s, v -> s.copy(frostBlur = v) }),
        glassSlide("glass.matte", "Matte haze", R.drawable.ms_auto_awesome, "frostMatte", { it.frost }, { true },
            slide({ it.frostMatte }, 0f..1f, 0.05f, { when { it < 0.05f -> "Clear"; it < 0.4f -> "Satin"; it < 0.75f -> "Milky"; else -> "Thick" } }) { s, v -> s.copy(frostMatte = v) }),
        glassSlide("glass.grain", "Grain", R.drawable.ms_interests, "frostGrainStrength", { it.frost }, { true },
            slide({ it.frostGrainStrength }, 0f..1f, 0.05f, { when { it < 0.05f -> "Smooth"; it < 0.35f -> "Fine"; it < 0.7f -> "Etched"; else -> "Coarse" } }) { s, v -> s.copy(frostGrainStrength = v, frostGrain = v > 0.02f) },
            listOf("frostGrain")),
        glassSlide("glass.edge", "Edge highlight", R.drawable.ms_light_mode, "frostEdgeStrength", { it.frost }, { true },
            slide({ it.frostEdgeStrength }, 0f..1f, 0.05f, { when { it < 0.05f -> "Off"; it < 0.35f -> "Soft"; it < 0.7f -> "Crisp"; else -> "Bright" } }) { s, v -> s.copy(frostEdgeStrength = v, frostEdge = v > 0.02f) },
            listOf("frostEdge")),
    ),
    section(
        "Performance",
        item("glass.hqBlur", "High-quality blur", R.drawable.ms_verified,
            toggle({ it.hqBlur }, HqConfirm) { s, v -> s.copy(hqBlur = v) },
            "Full-resolution, uncapped blur for frosted and liquid glass. May cause lag or higher battery use.",
            on = NotTv, keys = listOf("hqBlur"), shown = { s, _ -> !s.glassOff }),
        item("glass.reset", "Reset liquid glass defaults", R.drawable.ms_auto_awesome,
            Control.Reset { s ->
                val d = AppSettings()
                s.copy(glassClarity = d.glassClarity, glassBlur = d.glassBlur, glassBend = d.glassBend, glassRainbow = d.glassRainbow, glassHighlights = d.glassHighlights)
            },
            on = NotTv, shown = { s, _ -> s.liquid }),
        item("glass.resetFrost", "Reset frosted glass defaults", R.drawable.ms_auto_awesome,
            Control.Reset { s ->
                val d = AppSettings()
                s.copy(
                    frostTint = d.frostTint, frostBlur = d.frostBlur, frostMatte = d.frostMatte, frostGrain = d.frostGrain,
                    frostGrainStrength = d.frostGrainStrength, frostEdge = d.frostEdge, frostEdgeStrength = d.frostEdgeStrength,
                )
            },
            on = NotTv, shown = { s, _ -> s.frost }),
        item("glass.android", "Android version", R.drawable.ms_info, Control.Note, on = PhoneOnly, shown = { s, _ -> !s.glassOff }, findable = false,
            says = { s, _ ->
                if (s.liquid) "Bending and blurring what's behind the glass needs Android 13 or newer. On older versions the glass is a flat tint."
                else "Blurring what's behind frosted surfaces needs Android 12 or newer. On older versions they fall back to a flat tint."
            }),
    ),
)

private fun editor(id: String, title: String, @DrawableRes icon: Int, about: String, on: Set<Where>) =
    item(id, title, icon, Control.Link, about, on = on, keys = listOf("layouts"), words = "edit layout blocks move hide customize")

private fun layouts() = listOf(
    section(
        "Screens",
        editor("layouts.home", "Home layout", R.drawable.ms_home, "Which cards Home has, in what order and size", NotTv),
        editor("layouts.player", "Now Playing layout", R.drawable.ms_album, "Move and hide what's on it", Everywhere),
        editor("layouts.lyrics", "Lyrics layout", R.drawable.ms_lyrics, "What's around the words", NotTv),
        editor("layouts.library", "Library layout", R.drawable.ms_library_music, "The search bar, the filters and what's under them", NotTv),
        editor("layouts.more", "More layout", R.drawable.ms_more_horiz, "The cards on the More tab", NotTv),
        editor("layouts.stats", "Statistics layout", R.drawable.ms_bar_chart, "What your statistics show first", NotTv),
        editor("layouts.ready", "Ready screen layout", R.drawable.ms_home, "What it shows, and on which side", TvOnly),
    ),
    section(
        "Tabs",
        item("layouts.tabs", "Tabs", R.drawable.ms_drag_handle, Control.Link, on = NotTv, keys = listOf("tabs"), words = "bottom bar reorder show hide",
            says = { s, _ -> s.shownTabs.joinToString(", ") { it.label } }),
        item("layouts.startTab", "Start tab", R.drawable.ms_play_arrow_fill,
            Control.Choice(
                { s -> s.shownTabs.map { it.label } },
                { s -> s.shownTabs.indexOf(s.openTab) },
                { s, i -> s.copy(startTab = s.shownTabs.getOrElse(i) { TabNames.first() }) },
            ),
            "The tab PastaPlayer opens on", on = NotTv, keys = listOf("startTab"), words = "open launch first"),
    ),
)

private fun snow() = listOf(
    section(
        "Seasonal",
        item("snow.fall", "Snowfall", R.drawable.ms_ac_unit,
            toggle({ it.snowfall }) { s, v -> s.copy(snowfall = v) },
            keys = listOf("snowfall"), words = "winter seasonal", shown = ::snowShown, enabled = { _, here -> here.season },
            says = { _, here ->
                if (!here.season) "Only available from December 1 to February 1"
                else when (here.where) {
                    Where.Phone -> "Snow falls over the app, and settles on the cover in the player. Tilt your phone and it follows; shake it to send the snow flying."
                    Where.Pc -> "Snow falls over the app, and settles on the cover in the player."
                    Where.Tv -> "Falls over the screen. Also on your other devices"
                }
            }),
        item("snow.speed", "Snowfall speed", R.drawable.ms_timer,
            slide({ it.snowSpeed }, 0.3f..2.5f, 0.1f, ::times) { s, v -> s.copy(snowSpeed = v) },
            keys = listOf("snowSpeed"), shown = ::snowShown, enabled = ::snowing),
        item("snow.rate", "Snowfall rate", R.drawable.ms_cloud,
            slide({ it.snowRate }, 0.2f..2.3f, 0.1f, { when { it < 0.5f -> "A few flakes"; it < 0.9f -> "Light"; it < 1.3f -> "Normal"; it < 1.7f -> "Heavy"; it < SuperstormFrom -> "Blizzard"; else -> "Superstorm" } }, tvTop = 2f) { s, v -> s.copy(snowRate = v) },
            keys = listOf("snowRate"), words = "amount how much", shown = ::snowShown, enabled = ::snowing),
    ),
    section(
        "Snow on the ground",
        item("snow.pile", "Let it pile up", R.drawable.ms_height,
            toggle({ it.snowPile }) { s, v -> s.copy(snowPile = v) },
            keys = listOf("snowPile"), shown = ::snowShown, enabled = ::snowing,
            says = { _, here ->
                if (here.where == Where.Tv) "Collects along the bottom"
                else "Snow builds up along the bottom" + (if (here.where == Where.Pc) "" else " and slides around when you tilt") + ". With Keep it between visits on, it never stops piling up"
            }),
        item("snow.keep", "Keep it between visits", R.drawable.ms_history,
            toggle({ it.snowKeep }) { s, v -> s.copy(snowKeep = v) },
            "The snow is still there next time. It can build up anywhere, as high as it likes, and slides wherever gravity pulls it",
            on = NotTv, keys = listOf("snowKeep"), enabled = ::piling),
        item("snow.stick", "Snow stays put", R.drawable.ms_lock,
            toggle({ it.snowStick }) { s, v -> s.copy(snowStick = v) },
            "Shaking or turning the phone over won't get rid of it. It still slides around when you tilt.",
            on = PhoneOnly, keys = listOf("snowStick"), enabled = ::piling),
        item("snow.clear", "Clear snow", R.drawable.ms_delete, Control.Custom, "Sweep away all the snow on the ground", on = NotTv, enabled = ::piling),
    ),
)

private fun gesture(id: String, title: String, key: String, get: (AppSettings) -> GestureAction, set: (AppSettings, GestureAction) -> AppSettings) =
    item(id, title, R.drawable.ms_album, choice(GestureAction.entries, { it.label }, get, set), on = NotTv, keys = listOf(key), words = "gesture cover")

private fun player() = listOf(
    section(
        "Now Playing screen",
        item("player.coverShape", "Cover shape", R.drawable.ms_album,
            choice(CoverShape.entries, { it.label }, { it.coverShape }) { s, v -> s.copy(coverShape = v) },
            on = NotTv, keys = listOf("coverShape"), words = "album art circle square"),
        item("player.volume", "Volume bar", R.drawable.ms_volume_up,
            toggle({ it.playerVolume }) { s, v -> s.copy(playerVolume = v) },
            "A slider for the volume under the controls", on = NotTv, keys = listOf("playerVolume")),
        item("player.wavy", "Squiggly seek bar", R.drawable.ms_graphic_eq,
            toggle({ it.wavySeek }) { s, v -> s.copy(wavySeek = v) },
            "Off, it's a straight line", on = NotTv, keys = listOf("wavySeek"), words = "wavy progress"),
        item("player.beat", "Squiggle to the beat", R.drawable.ms_graphic_eq,
            toggle({ it.squiggleBeat }) { s, v -> s.copy(squiggleBeat = v) },
            "The squiggle moves at the speed of the song: a crest or a dip for every beat. The tempo comes from the song's BPM tag, or " +
                "PastaPlayer works it out from the sound. Off, it drifts along slowly",
            on = NotTv, keys = listOf("squiggleBeat"), words = "seek bar tempo", enabled = { s, _ -> s.wavySeek }),
        item("player.tvCoverButtons", "Buttons on the cover", R.drawable.ms_album,
            toggle({ it.tvCoverButtons }) { s, v -> s.copy(tvCoverButtons = v) },
            "Circles on the art, with Up next beside it", on = TvOnly, keys = listOf("tvCoverButtons")),
    ),
    section(
        "Buttons",
        item("player.buttonsPreview", "Buttons preview", R.drawable.ms_play_arrow_fill, Control.Custom, on = NotTv, findable = false),
        item("player.buttonSize", "Button size", R.drawable.ms_height,
            slide({ it.playerButtonSize }, 0.5f..1.6f, 0.05f, ::percent) { s, v -> s.copy(playerButtonSize = v) },
            on = NotTv, keys = listOf("playerButtonSize"), words = "player buttons bigger smaller"),
        item("player.buttonShape", "Button shape", R.drawable.ms_interests,
            choice(ButtonShape.entries, { it.label }, { it.playerButtonShape }) { s, v -> s.copy(playerButtonShape = v) },
            on = NotTv, keys = listOf("playerButtonShape"), words = "player buttons circle cookie pill"),
        item("player.buttons", "Buttons and their order", R.drawable.ms_drag_handle, Control.Link,
            "Which buttons the player has, and where", on = NotTv, keys = listOf("playerButtons"),
            words = "shuffle repeat favorite lyrics queue sleep share equalizer reorder hide"),
    ),
    section(
        "Gestures on the cover",
        gesture("player.swipe", "Swipe the cover sideways", "coverSwipe", { it.coverSwipe }) { s, v -> s.copy(coverSwipe = v) },
        gesture("player.doubleTap", "Double tap the cover", "coverDoubleTap", { it.coverDoubleTap }) { s, v -> s.copy(coverDoubleTap = v) },
        gesture("player.hold", "Hold the cover", "coverHold", { it.coverHold }) { s, v -> s.copy(coverHold = v) },
    ),
)

private fun lyricsColour(id: String, title: String, key: String, get: (AppSettings) -> Int?, set: (AppSettings, Int?) -> AppSettings) =
    item(id, title, R.drawable.ms_palette, Control.Colour(get, set, LyricsSwatches), keys = listOf(key), words = "lyrics color colour")

private fun lyrics() = listOf(
    section(
        "Carbonara-Sync 3.0",
        item("lyrics.listen", "Listen for the words", R.drawable.ms_graphic_eq,
            toggle({ it.lyricsListen }) { s, v -> s.copy(lyricsListen = v) },
            on = NotTv, keys = listOf("lyricsListen"), words = "carbonara sync timing",
            says = { _, here ->
                "PastaPlayer listens to each song to find where every word is really sung, holds notes as long as the singer does, and " +
                    "fixes lyrics that run early or late, and puts lines that are each off by themselves closer to where they're sung. It takes a few seconds, once per song, and stays on your ${here.device}. Off, it estimates from the words alone"
            }),
        item("lyrics.learned", "What it's learned", R.drawable.ms_auto_awesome, Control.Custom, on = NotTv, words = "carbonara reset forget"),
    ),
    section(
        "Finding lyrics",
        item("lyrics.folder", "Lyrics folder", R.drawable.ms_library_music, Control.Custom, on = NotTv, keys = listOf("lyricsFolder"), words = "lrc files"),
        item("lyrics.online", "Look them up online", R.drawable.ms_language,
            toggle({ it.lyricsOnline }) { s, v -> s.copy(lyricsOnline = v) },
            "When a song has no lyrics of its own (in the file or your lyrics folder), ask LRCLIB, a free lyrics library. " +
                "This sends the song's title, artist, album and length to lrclib.net. Off, you can still search for one song from the player",
            keys = listOf("lyricsOnline"), words = "lrclib internet"),
    ),
    section(
        "Effects",
        item("lyrics.blur", "Blur faraway lines", R.drawable.ms_water_drop,
            toggle({ it.lyricsBlur }) { s, v -> s.copy(lyricsBlur = v) },
            keys = listOf("lyricsBlur"),
            says = { _, here -> "Lines further from the one being sung go out of focus" + if (here.where == Where.Phone) ". Needs Android 12 or later" else "" }),
        item("lyrics.glow", "Glow", R.drawable.ms_light_mode,
            toggle({ it.lyricsGlow }) { s, v -> s.copy(lyricsGlow = v) },
            "In the lyrics, words glow in the song's color, as strongly as the singer sings them", keys = listOf("lyricsGlow")),
        item("lyrics.effects", "Full screen effects", R.drawable.ms_auto_awesome,
            toggle({ it.lyricsEffects }) { s, v -> s.copy(lyricsEffects = v) },
            "Posters, scenery and sparks in full screen lyrics. Off, they look as they do on Now Playing", keys = listOf("lyricsEffects")),
        item("lyrics.onCover", "On the cover", R.drawable.ms_album,
            toggle({ it.lyricsOnCover }) { s, v -> s.copy(lyricsOnCover = v) },
            "With the lyrics closed, the line being sung shows over the album cover (for songs with synced lyrics)",
            on = NotTv, keys = listOf("lyricsOnCover")),
    ),
    section(
        "Text",
        item("lyrics.preview", "Lyrics preview", R.drawable.ms_lyrics, Control.Custom, on = NotTv, findable = false),
        item("lyrics.size", "Text size", R.drawable.ms_text_fields,
            slide({ it.lyricsSize }, 0.8f..1.4f, 0.05f, ::percent) { s, v -> s.copy(lyricsSize = v) },
            keys = listOf("lyricsSize"), words = "lyrics bigger smaller"),
        item("lyrics.align", "Alignment", R.drawable.ms_lyrics,
            choice(LyricsAlign.entries, { it.label }, { it.lyricsAlign }) { s, v -> s.copy(lyricsAlign = v) },
            keys = listOf("lyricsAlign"), words = "lyrics left center right"),
        item("lyrics.spacing", "Space between lines", R.drawable.ms_height,
            slide({ it.lyricsSpacing }, 0.5f..2.5f, 0.1f, ::percent) { s, v -> s.copy(lyricsSpacing = v) },
            keys = listOf("lyricsSpacing"), words = "lyrics line spacing"),
        item("lyrics.font", "Lyrics font", R.drawable.ms_text_fields,
            fontChoice("The app's", { it.lyricsFont }) { s, v -> s.copy(lyricsFont = v) },
            keys = listOf("lyricsFont"), words = "typeface"),
        item("lyrics.weight", "Lyrics weight", R.drawable.ms_text_fields,
            choice(Weights, { it?.toString() ?: "Usual" }, { it.lyricsWeight }) { s, v -> s.copy(lyricsWeight = v) },
            keys = listOf("lyricsWeight"), words = "bold thin"),
        item("lyrics.wordStyle", "Words light up", R.drawable.ms_auto_awesome,
            choice(LyricsWordStyle.entries, { it.label }, { it.lyricsWordStyle }) { s, v -> s.copy(lyricsWordStyle = v) },
            keys = listOf("lyricsWordStyle"), words = "lyrics word style fill bounce fade plain animation"),
    ),
    section(
        "Colors",
        lyricsColour("lyrics.sung", "Sung words", "lyricsSungColor", { it.lyricsSungColor }) { s, v -> s.copy(lyricsSungColor = v) },
        lyricsColour("lyrics.upcoming", "Words to come", "lyricsUpcomingColor", { it.lyricsUpcomingColor }) { s, v -> s.copy(lyricsUpcomingColor = v) },
        lyricsColour("lyrics.backing", "Backing vocals", "lyricsBackingColor", { it.lyricsBackingColor }) { s, v -> s.copy(lyricsBackingColor = v) },
    ),
)

private fun swipe(id: String, title: String, key: String, get: (AppSettings) -> SwipeAction, set: (AppSettings, SwipeAction) -> AppSettings) =
    item(id, title, R.drawable.ms_queue_music, choice(SwipeAction.entries, { it.label }, get, set), on = NotTv, keys = listOf(key), words = "swipe gesture row")

private fun library() = listOf(
    section(
        "View",
        item("library.preview", "Row preview", R.drawable.ms_library_music, Control.Custom, on = NotTv, findable = false),
        item("library.view", "Show as", R.drawable.ms_library_music,
            choice(LibraryView.entries, { it.label }, { it.libraryView }) { s, v -> s.copy(libraryView = v) },
            on = NotTv, keys = listOf("libraryView"), words = "list grid view"),
        item("library.columns", "Columns", R.drawable.ms_library_music,
            choice(listOf(0, 2, 3, 4, 5, 6), { if (it == 0) "Auto" else "$it" }, { it.libraryColumns }) { s, v -> s.copy(libraryColumns = v) },
            on = NotTv, keys = listOf("libraryColumns"), words = "grid", shown = { s, _ -> s.libraryView == LibraryView.Grid }),
        item("library.density", "Row spacing", R.drawable.ms_height,
            choice(LibraryDensity.entries, { it.label }, { it.libraryDensity }) { s, v -> s.copy(libraryDensity = v) },
            on = NotTv, keys = listOf("libraryDensity"), words = "density compact roomy"),
        item("library.rows", "Song rows show", R.drawable.ms_music_note,
            Control.Many(
                RowPart.entries.map { it.label },
                { s, i -> RowPart.entries[i] in s.rowShows },
                { s, i -> RowPart.entries[i].let { p -> s.copy(rowShows = if (p in s.rowShows) s.rowShows - p else s.rowShows + p) } },
            ),
            on = NotTv, keys = listOf("rowShows"), words = "cover artist album length plays favorite column"),
    ),
    section(
        "Swipes",
        swipe("library.swipeRight", "Swipe a song right", "swipeRight", { it.swipeRight }) { s, v -> s.copy(swipeRight = v) },
        swipe("library.swipeLeft", "Swipe a song left", "swipeLeft", { it.swipeLeft }) { s, v -> s.copy(swipeLeft = v) },
    ),
    section(
        "Shuffle",
        item("library.favoriteShuffle", "Favorite shuffle", R.drawable.ms_favorite,
            toggle({ it.favoriteShuffle }) { s, v -> s.copy(favoriteShuffle = v) },
            "Shuffle brings your favorites up more often, and more scattered", keys = listOf("favoriteShuffle"), words = "weighted"),
    ),
    section(
        "Suggestions",
        item("library.suggestions", "Suggestions", R.drawable.ms_auto_awesome,
            toggle({ it.suggestions }) { s, v -> s.copy(suggestions = v) },
            "Suggest favoriting songs you play a lot, and hearing ones you skip less", on = NotTv, keys = listOf("suggestions")),
        item("library.rarer", "Hear skipped songs less", R.drawable.ms_volume_down,
            toggle({ it.rarer }) { s, v -> s.copy(rarer = v) },
            "Songs you've agreed to hear less come up less", on = NotTv, keys = listOf("rarer"), words = "shuffle rare"),
        item("library.heardLess", "Heard less", R.drawable.ms_volume_down, Control.Custom, on = NotTv, words = "songs list bring back"),
    ),
    section(
        "Artists",
        item("library.separators", "Several artists on one song", R.drawable.ms_person, Control.Custom,
            "Which characters separate artists in your files' tags. They're shown as “One, Two, and Three”, and each gets the song on their page.",
            on = NotTv, keys = listOf("artistSeparators"), words = "split semicolon slash comma"),
    ),
    section(null, item("library.places", "Where your music is", R.drawable.ms_library_music, Control.Custom, on = PcOnly, words = "folder add")),
    section(
        "Something to play",
        item("library.pasta", "The Pasta Collection", R.drawable.ms_music_note, Control.Custom, on = NotTv, words = "demo songs download"),
    ),
)

private fun sound() = listOf(
    section(null, item("sound.equalizer", "Equalizer", R.drawable.ms_equalizer, Control.Custom,
        "Shapes the sound of everything PastaPlayer plays on this device", keys = listOf("equalizer", "eqGains", "eqOwn"), words = "bass treble bands")),
    section(
        "Output",
        item("sound.output", "Where it plays", R.drawable.ms_speaker, Control.Link, "Speakers, headphones and your other devices",
            on = NotTv, words = "output bluetooth"),
    ),
)

private fun devices() = listOf(
    section(null, item("devices.sync", "Sync your devices", R.drawable.ms_sync, Control.Custom,
        "Playlists, statistics and settings, the same on your phone, PC and TV", words = "pair sync group tv timing code wifi")),
)

private fun connections() = listOf(
    section(
        null,
        item("connections.together", "Better Together", R.drawable.ms_interests, Control.Custom, "Your home screen and keyboard, joined in",
            on = PhoneOnly, keys = listOf("coolNowPlaying"), words = "pastaboard keyboard cool integrations widget"),
    ),
    section(
        "Home widgets",
        item("connections.widgets", "Home screen widgets", R.drawable.ms_home, Control.Note,
            "PastaPlayer has widgets of its own. Hold an empty spot on your home screen, pick Widgets, then PastaPlayer.", on = PhoneOnly),
    ),
    section(
        null,
        item("connections.discord", "Discord", R.drawable.ms_headphones, Control.Custom, "Show friends what you're listening to",
            on = NotTv, words = "status presence", shown = { _, here -> here.discord }),
    ),
)

private fun notifications() = listOf(
    section(
        "Notifications",
        item("notifications.song", "Say what's playing", R.drawable.ms_music_note_fill,
            toggle({ it.songNotices }) { s, v -> s.copy(songNotices = v) },
            "A card with the cover pops up in the screen's bottom corner when a new song comes on and PastaPlayer isn't the window you're in. It makes no sound",
            on = PcOnly, keys = listOf("songNotices"), words = "notification popup"),
    ),
    section(
        "Vibration",
        item("notifications.strength", "Vibration strength", R.drawable.ms_graphic_eq,
            slide({ it.vibration }, 0f..1f, 0.05f, { if (it < 0.01f) "Off" else percent(it) }) { s, v -> s.copy(vibration = v) },
            "Slide to feel it", on = PhoneOnly, keys = listOf("vibration"), words = "haptics buzz"),
        item("notifications.buttons", "On buttons", R.drawable.ms_play_arrow_fill,
            toggle({ it.vibrateButtons }) { s, v -> s.copy(vibrateButtons = v) },
            "A tap when a button is pressed", on = PhoneOnly, keys = listOf("vibrateButtons"), words = "vibration haptics",
            enabled = { s, _ -> s.vibration > 0f }),
        item("notifications.longPress", "On long press", R.drawable.ms_timer,
            toggle({ it.vibrateLongPress }) { s, v -> s.copy(vibrateLongPress = v) },
            "When you hold something", on = PhoneOnly, keys = listOf("vibrateLongPress"), words = "vibration haptics",
            enabled = { s, _ -> s.vibration > 0f }),
        item("notifications.sliders", "On sliders", R.drawable.ms_drag_handle,
            toggle({ it.vibrateSliders }) { s, v -> s.copy(vibrateSliders = v) },
            "Ticks as you slide and drag", on = PhoneOnly, keys = listOf("vibrateSliders"), words = "vibration haptics",
            enabled = { s, _ -> s.vibration > 0f }),
        item("notifications.lyrics", "With the lyrics", R.drawable.ms_lyrics,
            toggle({ it.vibrateLyrics }) { s, v -> s.copy(vibrateLyrics = v) },
            "A little beat as the words are sung", on = PhoneOnly, keys = listOf("vibrateLyrics"), words = "vibration haptics",
            enabled = { s, _ -> s.vibration > 0f }),
    ),
)

private fun about() = listOf(
    section(null, item("about.updates", "Updates", R.drawable.ms_download, Control.Custom, "The version you have, and newer ones", words = "version check new about")),
    section(
        "Setup",
        item("about.setup", "Redo setup", R.drawable.ms_auto_awesome, Control.Link, "Go through the setup again. Your music and playlists stay as they are",
            on = NotTv, words = "welcome onboarding first run"),
    ),
    section(
        "Feedback",
        item("about.feedback", "Ask how it's going", R.drawable.ms_favorite,
            toggle({ it.feedback }) { s, v -> s.copy(feedback = v) },
            "About twice a month, for bugs and ideas", keys = listOf("feedback"), words = "popup issue bug report feature request github enjoying"),
    ),
)

internal val Catalog: Map<PageId, List<SettingsSection>> by lazy {
    PageId.entries.associateWith { page ->
        when (page) {
            PageId.Look -> look()
            PageId.Presets -> presets()
            PageId.Glass -> glass()
            PageId.Layouts -> layouts()
            PageId.Snow -> snow()
            PageId.Player -> player()
            PageId.Lyrics -> lyrics()
            PageId.Library -> library()
            PageId.Sound -> sound()
            PageId.Devices -> devices()
            PageId.Connections -> connections()
            PageId.Notifications -> notifications()
            PageId.About -> about()
        }
    }
}
