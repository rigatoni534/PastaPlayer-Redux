package com.rigatoni534.pastaplayer.player

import android.content.Context
import android.net.Uri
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
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.ktx.animateColorScheme
import com.materialkolor.ktx.themeColorOrNull
import com.rigatoni534.pastaplayer.ui.LocalGlassBase
import com.rigatoni534.pastaplayer.ui.LocalSolidSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** The main colour of each cover, worked out once per cover. */
private object CoverColors {
    private val known = ConcurrentHashMap<Uri, Int>()
    private const val None = 0

    suspend fun of(context: Context, uri: Uri): Color? {
        known[uri]?.let { return if (it == None) null else Color(it) }
        val color = withContext(Dispatchers.IO) {
            val request = ImageRequest.Builder(context).data(uri).size(112).allowHardware(false).build()
            val bitmap = (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap() ?: return@withContext null
            withContext(Dispatchers.Default) { bitmap.asImageBitmap().themeColorOrNull() }
        }
        known[uri] = color?.copy(alpha = 1f)?.toArgb() ?: None
        return color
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

/**
 * The app's colours, re-made from the main colour of [cover] (as Material You does from a
 * wallpaper), so the player matches the album. Light or dark, pure black and liquid glass stay
 * as the user set them. Changes fade over when the song changes.
 */
@Composable
fun rememberCoverScheme(cover: Uri?): ColorScheme {
    val base = MaterialTheme.colorScheme
    val glassBase = LocalGlassBase.current
    val glass = glassBase != Color.Transparent
    // The real surface colour (the theme's own may be see-through over a song backdrop).
    val floor = LocalSolidSurface.current.takeIf { it != Color.Unspecified } ?: if (glass) glassBase else base.surface
    val see = base.surface == Color.Transparent
    val dark = floor.luminance() < 0.5f
    val amoled = floor == Color.Black
    val seed = rememberCoverSeed(cover)
    val scheme = remember(seed, dark, amoled, glass, see, base) {
        val s = seed ?: return@remember base
        val made = dynamicColorScheme(
            seedColor = s,
            isDark = dark,
            style = PaletteStyle.TonalSpot,
            specVersion = ColorSpec.SpecVersion.SPEC_2025,
        )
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
    return animateColorScheme(scheme)
}
