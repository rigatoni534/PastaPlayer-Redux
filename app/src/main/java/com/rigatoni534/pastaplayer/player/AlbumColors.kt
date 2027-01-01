package com.rigatoni534.pastaplayer.player

import android.content.Context
import android.net.Uri
import android.util.LruCache
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.ktx.themeColorOrNull
import com.rigatoni534.pastaplayer.music.coverPixels
import com.rigatoni534.pastaplayer.ui.LocalGlassBase
import com.rigatoni534.pastaplayer.ui.LocalSolidSurface
import com.rigatoni534.pastaplayer.ui.coverColors
import com.rigatoni534.pastaplayer.ui.theme.afterSongChange
import com.rigatoni534.pastaplayer.ui.theme.blendInto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** The main colour of each cover, worked out once per cover. */
private object CoverColors {
    private val known = ConcurrentHashMap<Uri, Int>()
    private const val None = 0

    suspend fun of(context: Context, uri: Uri): Color? {
        known[uri]?.let { return if (it == None) null else Color(it) }
        return withContext(Dispatchers.IO) {
            // One that couldn't be read just now gets another go next time.
            val bitmap = coverPixels(context, uri, 112) ?: return@withContext null
            val found = withContext(Dispatchers.Default) { bitmap.asImageBitmap().themeColorOrNull() }
            known[uri] = found?.copy(alpha = 1f)?.toArgb() ?: None
            found
        }
    }
}

/** The main colour of [cover], once it's worked out (null until then, or if there's no cover). */
@Composable
fun rememberCoverSeed(cover: Uri?): Color? {
    val context = LocalContext.current
    val seed by produceState<Color?>(null, cover) {
        value = cover?.let { runCatching { CoverColors.of(context, it) }.getOrNull() }
    }
    return seed
}

/** Finds [cover]'s colours ahead of time, so they're there when its song comes on. */
suspend fun prepareCoverColors(context: Context, cover: Uri) {
    runCatching {
        CoverColors.of(context, cover)
        coverColors(context, cover)
    }
}

/**
 * The app's colours, re-made from the main colour of [cover] (as Material You does from a
 * wallpaper), so the player matches the album. Light or dark, pure black and liquid glass stay
 * as the user set them. Changes fade over when the song changes.
 */
@Composable
fun rememberCoverScheme(cover: Uri?): ColorScheme {
    val base = MaterialTheme.colorScheme
    // The theme already follows the song (or shouldn't).
    if (cover == null) return base
    val glassBase = LocalGlassBase.current
    val glass = glassBase != Color.Transparent
    // The real surface colour (the theme's own may be see-through over a song backdrop).
    val floor = LocalSolidSurface.current.takeIf { it != Color.Unspecified } ?: if (glass) glassBase else base.surface
    val see = base.surface == Color.Transparent
    val dark = floor.luminance() < 0.5f
    val amoled = floor == Color.Black
    val seed = afterSongChange(rememberCoverSeed(cover))
    // Working out a whole scheme takes a few milliseconds, so not in the middle of a frame.
    val fresh by produceState(SongSchemes.known(seed, dark), seed, dark) { value = seed?.let { SongSchemes.of(it, dark) } }
    val made = fresh
    val scheme = remember(made, amoled, glass, see, base) {
        if (made == null) return@remember base
        when {
            // Glass shows the wallpaper through see-through surfaces; keep them clear.
            glass || see -> made.copy(surface = Color.Transparent, background = Color.Transparent)
            amoled -> made.copy(
                surface = base.surface, background = base.background,
                surfaceContainerLowest = base.surfaceContainerLowest, surfaceContainerLow = base.surfaceContainerLow,
                surfaceContainer = base.surfaceContainer, surfaceContainerHigh = base.surfaceContainerHigh,
                surfaceContainerHighest = base.surfaceContainerHighest,
            )
            else -> made
        }
    }
    return blendInto(scheme)
}

/** The dark colours of [cover], whatever the app's own are: for the full screen lyrics, which are like a stage. */
@Composable
fun rememberStageScheme(cover: Uri?): ColorScheme {
    val seed = rememberCoverSeed(cover) ?: MaterialTheme.colorScheme.primary
    val made by produceState(SongSchemes.known(seed, true), seed) { value = SongSchemes.of(seed, true) }
    return blendInto(made ?: MaterialTheme.colorScheme)
}

/** Colour schemes made for songs, light and dark. */
private object SongSchemes {
    private val cache = LruCache<Pair<Color, Boolean>, ColorScheme>(24)

    fun known(seed: Color?, dark: Boolean): ColorScheme? = seed?.let { cache.get(it to dark) }

    suspend fun of(seed: Color, dark: Boolean): ColorScheme = known(seed, dark) ?: withContext(Dispatchers.Default) {
        dynamicColorScheme(seedColor = seed, isDark = dark, style = PaletteStyle.Content, specVersion = ColorSpec.SpecVersion.SPEC_2025)
    }.also { cache.put(seed to dark, it) }
}
