package androidx.compose.material3

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.rigatoni534.pastaplayer.PcColors

/** Material You on a PC: the palette comes from the accent colour picked in Windows. */
fun dynamicLightColorScheme(@Suppress("UNUSED_PARAMETER") context: Context) = accentScheme(false)

fun dynamicDarkColorScheme(@Suppress("UNUSED_PARAMETER") context: Context) = accentScheme(true)

private fun accentScheme(dark: Boolean): ColorScheme =
    dynamicColorScheme(seedColor = Color(PcColors.accent), isDark = dark, style = PaletteStyle.TonalSpot, specVersion = ColorSpec.SpecVersion.SPEC_2025)
