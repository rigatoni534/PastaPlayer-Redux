package com.rigatoni534.pastaplayer.ui.theme

import com.rigatoni534.pastaplayer.ui.LocalLyricsScheme
import com.rigatoni534.pastaplayer.ui.gliding
import androidx.compose.ui.graphics.luminance
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.rigatoni534.pastaplayer.settings.ColorStyle
import com.rigatoni534.pastaplayer.ui.Corners
import com.rigatoni534.pastaplayer.ui.HapticPrefs
import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.at
import com.rigatoni534.pastaplayer.ui.scaled
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.ThemeMode

/**
 * Material 3 Expressive theme driven by the user's settings: Material You wallpaper colors or a
 * picked seed color (generated with the 2025 color spec), light/dark mode, and font family.
 * With a [songSeed] (the main colour of the playing song's cover) the colours come from the song
 * instead, in the user's palette style, and fade over as the songs change.
 */
@Composable
fun PastaPlayerTheme(
    settings: AppSettings = AppSettings(),
    songSeed: Color? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dark = when (settings.themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val useDynamic = settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val amoled = settings.amoled && dark
    // Faithful Expressive: Material 3 Expressive by the book, none of PastaPlayer's own extras.
    val byTheBook = settings.faithfulExpressive
    val ultraMax = settings.ultraMax && !byTheBook
    // (Once the new cover's in place: see [afterSongChange].)
    val seed = afterSongChange(songSeed)
    val targetScheme: ColorScheme = remember(useDynamic, dark, amoled, settings.seedColor, settings.colorStyle, settings.contrast, ultraMax, seed) {
        val base = if (seed != null) {
            dynamicColorScheme(
                seedColor = seed,
                isDark = dark,
                style = songStyle(settings, ultraMax),
                contrastLevel = settings.contrast.toDouble(),
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
            )
        } else if (useDynamic && !ultraMax) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            dynamicColorScheme(
                seedColor = Color(settings.seedColor),
                isDark = dark,
                style = if (ultraMax) PaletteStyle.Rainbow else settings.colorStyle.toPaletteStyle(),
                contrastLevel = settings.contrast.toDouble(),
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
            )
        }
        if (amoled) base.pureBlack() else base
    }
    // Song changes (and theme changes) fade from one set of colours to the next.
    val colorScheme = blendInto(targetScheme)
    val picked = settings.fontName
    val font = if (picked == null || picked == SystemFontName) SystemFontFamily else rememberGoogleFont(picked)
    val typography = remember(font, picked == null) {
        if (picked == null) FlexTypography else font?.let { Typography(fontFamily = it) } ?: Typography()
    }

    val ultra = (settings.ultraExpressive || settings.ultraMax) && !byTheBook
    com.rigatoni534.pastaplayer.ui.SmartMotion.enabled = settings.smartExpressive && !byTheBook && !com.rigatoni534.pastaplayer.ui.isCalm(settings.motion)
    val roundness = flowInto(settings.roundness)
    Corners.round = roundness
    HapticPrefs.strength = settings.vibration
    HapticPrefs.buttons = settings.vibrateButtons
    HapticPrefs.longPress = settings.vibrateLongPress
    HapticPrefs.sliders = settings.vibrateSliders
    HapticPrefs.lyrics = settings.vibrateLyrics
    val baseMotion = when {
        ultraMax -> UltraMaxMotionScheme
        ultra -> UltraMotionScheme
        else -> MotionScheme.expressive()
    }
    val motionScheme = remember(baseMotion, settings.motion) { baseMotion.at(settings.motion) }
    val lyrics = remember(baseMotion, settings.motion) { if (com.rigatoni534.pastaplayer.ui.isCalm(settings.motion)) baseMotion.gliding() else null }
    // As designed, the theme's own shapes are left alone.
    val shapes = remember(roundness) { if (roundness == 1f) null else Shapes().scaled(roundness) }
    // Faithful Liquid Glass: Apple's "regular" glass, always the same, no rainbow fringes.
    // Frosted glass: Material 3 Expressive matte frosted glass everywhere by default, or only controls/nav when faithful.
    com.rigatoni534.pastaplayer.ui.GlassLook.style = when {
        settings.frostedGlass && !settings.liquidGlass && !settings.faithfulExpressive ->
            com.rigatoni534.pastaplayer.ui.GlassStyle(
                clarity = (1f - settings.frostTint).coerceIn(0f, 1f),
                blur = settings.frostBlur.coerceIn(0.25f, 2.5f),
                bend = 0f,
                rainbow = false,
                faithful = settings.faithfulFrost,
                shapes = settings.glassShapes,
                popups = settings.glassPopups,
                highlights = settings.frostEdge && settings.frostEdgeStrength > 0.02f,
                frosted = true,
                hqBlur = settings.hqBlur,
            )
        settings.faithfulGlass ->
            com.rigatoni534.pastaplayer.ui.GlassStyle(clarity = 0.45f, blur = 1.2f, bend = 1f, rainbow = false, faithful = true, shapes = settings.glassShapes, popups = settings.glassPopups, highlights = settings.glassHighlights, hqBlur = settings.hqBlur)
        else ->
            com.rigatoni534.pastaplayer.ui.GlassStyle(settings.glassClarity, settings.glassBlur, settings.glassBend, settings.glassRainbow, shapes = settings.glassShapes, popups = settings.glassPopups, highlights = settings.glassHighlights, hqBlur = settings.hqBlur)
    }
    CompositionLocalProvider(LocalUltraExpressive provides ultra, LocalUltraMax provides ultraMax, LocalMotion provides settings.motion, LocalLyricsScheme provides lyrics) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = motionScheme,
            shapes = shapes,
            typography = if (ultraMax) typography.allEmphasized() else typography,
            content = content,
        )
    }
}

/**
 * How song colours are made. Content is the style made for colours taken from pictures: its
 * accents stay close to the cover's own colours, where the others can rotate them far away (a
 * purple cover with lime buttons). The quiet styles are kept as chosen, and Ultra Max stays Rainbow.
 */
private fun songStyle(settings: AppSettings, ultraMax: Boolean): PaletteStyle = when {
    ultraMax -> PaletteStyle.Rainbow
    settings.colorStyle == ColorStyle.Monochrome -> PaletteStyle.Monochrome
    settings.colorStyle == ColorStyle.Neutral -> PaletteStyle.Neutral
    else -> PaletteStyle.Content
}

private fun ColorStyle.toPaletteStyle(): PaletteStyle = when (this) {
    ColorStyle.Expressive -> PaletteStyle.Expressive
    ColorStyle.TonalSpot -> PaletteStyle.TonalSpot
    ColorStyle.Vibrant -> PaletteStyle.Vibrant
    ColorStyle.Fidelity -> PaletteStyle.Fidelity
    ColorStyle.Neutral -> PaletteStyle.Neutral
    ColorStyle.Rainbow -> PaletteStyle.Rainbow
    ColorStyle.FruitSalad -> PaletteStyle.FruitSalad
    ColorStyle.Monochrome -> PaletteStyle.Monochrome
}

/** AMOLED: black background, with containers stepped up just enough to keep cards visible. */
private fun ColorScheme.pureBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0B0B0B),
    surfaceContainer = Color(0xFF0B0B0B),
    surfaceContainerHigh = Color(0xFF161616),
    surfaceContainerHighest = Color(0xFF202020),
)

/**
 * A highlighted card's color. The tertiary container in light themes; in dark themes (where that
 * container can be very bright) a dark surface tinted with the tertiary accent, so the card stands
 * out without glaring. Pair it with [onAccentCard].
 */
val ColorScheme.accentCard: Color
    get() = if (isDarkScheme) androidx.compose.ui.graphics.lerp(surfaceContainerHigh, tertiary, 0.14f) else tertiaryContainer

val ColorScheme.onAccentCard: Color
    get() = if (isDarkScheme) onSurface else onTertiaryContainer

/** Dark colours (judged by the text colour, since the surface can be see-through). */
val ColorScheme.isDarkScheme: Boolean get() = onSurface.luminance() > 0.5f
