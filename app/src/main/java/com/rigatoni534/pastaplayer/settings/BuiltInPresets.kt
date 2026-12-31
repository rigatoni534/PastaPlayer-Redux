package com.rigatoni534.pastaplayer.settings

/**
 * The looks PastaPlayer comes with. They change the theme, glass, shapes, motion, player, lyrics and
 * library rows, and leave alone what's the user's own: tabs, screen layouts, gestures, swipes, snow
 * and the TV's screens.
 */
internal object BuiltInPresets {
    private val Theirs = setOf(
        "tabs", "start_tab", "cover_swipe", "cover_double_tap", "cover_hold", "swipe_right", "swipe_left",
        "snowfall", "snow_pile", "snow_keep", "snow_stick", "snow_speed", "snow_rate",
        "tv_cover_buttons", "tv_frost", "tv_player_shapes", "hq_blur",
    )

    private fun of(name: String, change: AppSettings.() -> AppSettings): Preset {
        val all = Presets.of(name, AppSettings().change())
        val kept = all.text.split('\n').filter { line ->
            val key = line.substringBefore('=')
            key !in Theirs && !(key.startsWith("layout_") && '=' !in line)
        }
        return Preset(all.name, kept.joinToString("\n"))
    }

    private fun AppSettings.colors(seed: Long, style: ColorStyle) =
        copy(dynamicColor = false, songColors = false, seedColor = seed.toInt(), colorStyle = style)

    val all: List<Preset> by lazy {
        listOf(
            of("Classic") { this },
            of("Midnight glass") {
                colors(0xFF3949AB, ColorStyle.TonalSpot).copy(
                    themeMode = ThemeMode.Dark, amoled = true, liquidGlass = true, glassClarity = 0.65f, glassRainbow = true,
                    songColors = true, songBackgroundStrength = 0.7f, roundness = 1.3f, lyricsAlign = LyricsAlign.Center,
                )
            },
            of("Paper") {
                colors(0xFFD7B98E, ColorStyle.Neutral).copy(
                    themeMode = ThemeMode.Light, songBackground = SongBackground.Off, roundness = 0.4f, motion = 0.4f,
                    coverShape = CoverShape.Square, wavySeek = false, playerButtonShape = ButtonShape.Square,
                    lyricsWordStyle = LyricsWordStyle.Fade, lyricsWeight = 500, lyricsSpacing = 1.4f, libraryDensity = LibraryDensity.Roomy,
                )
            },
            of("Bubblegum") {
                colors(0xFFF48FB1, ColorStyle.Expressive).copy(
                    themeMode = ThemeMode.Light, roundness = 1.8f, motion = 1.7f, ultraExpressive = true,
                    coverShape = CoverShape.Circle, playerButtonShape = ButtonShape.Cookie, playerButtonSize = 1.15f,
                    lyricsWordStyle = LyricsWordStyle.Bounce, lyricsAlign = LyricsAlign.Center, liveBackgroundEverywhere = true,
                )
            },
            of("Arcade") {
                colors(0xFF00E676, ColorStyle.Vibrant).copy(
                    themeMode = ThemeMode.Dark, amoled = true, roundness = 0f, motion = 1.4f, coverShape = CoverShape.Square,
                    playerButtonShape = ButtonShape.Square, songBackground = SongBackground.Gradient,
                    libraryView = LibraryView.Grid, libraryDensity = LibraryDensity.Compact,
                )
            },
            of("Sea glass") {
                colors(0xFF26A69A, ColorStyle.TonalSpot).copy(
                    frostedGlass = true, roundness = 1.5f, motion = 0.8f, songBackground = SongBackground.Gradient,
                    playerButtonShape = ButtonShape.Pill,
                )
            },
        )
    }
}

/** The preset code in what was pasted or opened, even with other words around it; null if there's none. */
internal fun presetIn(text: String): Preset? =
    Regex("PASTA1:[A-Za-z0-9_\\-]+").find(text)?.let { Preset.decode(it.value) }
