package com.rigatoni534.pastaplayer.widgets

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.glance.color.ColorProviders
import androidx.glance.material3.ColorProviders
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.ktx.themeColorOrNull
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.ColorStyle
import com.rigatoni534.pastaplayer.settings.ThemeMode

/**
 * The widgets' colours, picked as the app picks its own: from the cover when Song colors is on,
 * otherwise the wallpaper's or the picked one, light or dark as the app is set.
 * Null means the system's own dynamic colours, which widgets have by themselves.
 */
internal fun widgetColors(context: Context, settings: AppSettings, cover: Bitmap?): ColorProviders? {
    val seed = if (settings.songColors) cover?.let { it.asImageBitmap().themeColorOrNull() } else null
    val dynamic = seed == null && settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val mode = settings.themeMode
    if (dynamic && mode == ThemeMode.System && !settings.amoled) return null
    fun scheme(dark: Boolean): ColorScheme {
        val made = if (dynamic) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            dynamicColorScheme(
                seedColor = seed ?: Color(settings.seedColor),
                isDark = dark,
                style = style(settings.colorStyle, seed != null),
                contrastLevel = settings.contrast.toDouble(),
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
            )
        }
        return if (dark && settings.amoled) made.copy(surface = Color.Black, background = Color.Black) else made
    }
    return ColorProviders(light = scheme(mode == ThemeMode.Dark), dark = scheme(mode != ThemeMode.Light))
}

/** The same choice of style as the app's theme makes. */
private fun style(picked: ColorStyle, fromCover: Boolean): PaletteStyle = when {
    picked == ColorStyle.Monochrome -> PaletteStyle.Monochrome
    picked == ColorStyle.Neutral -> PaletteStyle.Neutral
    fromCover -> PaletteStyle.Content
    else -> when (picked) {
        ColorStyle.TonalSpot -> PaletteStyle.TonalSpot
        ColorStyle.Vibrant -> PaletteStyle.Vibrant
        ColorStyle.Fidelity -> PaletteStyle.Fidelity
        ColorStyle.Rainbow -> PaletteStyle.Rainbow
        ColorStyle.FruitSalad -> PaletteStyle.FruitSalad
        else -> PaletteStyle.Expressive
    }
}
