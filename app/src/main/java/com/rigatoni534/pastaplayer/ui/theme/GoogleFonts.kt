package com.rigatoni534.pastaplayer.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import com.rigatoni534.pastaplayer.R

val GoogleFontsProvider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

/** Downloads the family from Google Fonts on demand (system font is used until it arrives). */
private fun googleFontFamily(name: String): FontFamily {
    val font = GoogleFont(name)
    return FontFamily(
        Font(font, GoogleFontsProvider, FontWeight.Normal),
        Font(font, GoogleFontsProvider, FontWeight.Medium),
        Font(font, GoogleFontsProvider, FontWeight.SemiBold),
        Font(font, GoogleFontsProvider, FontWeight.Bold),
    )
}

@Composable
fun rememberGoogleFont(name: String): FontFamily = remember(name) { googleFontFamily(name) }

/** The family used when none is picked: the phone's own. */
val DefaultFontFamily: FontFamily? = null
