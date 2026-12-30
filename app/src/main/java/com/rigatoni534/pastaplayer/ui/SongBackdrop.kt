package com.rigatoni534.pastaplayer.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.settings.SongBackground
import com.rigatoni534.pastaplayer.music.coverPixels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * What's painted behind the whole app for the song that's on: its cover, blurred and cropped to
 * the screen, or a soft gradient of its colours. Fades from song to song.
 */
class SongBackdrop internal constructor() {
    internal var mode by mutableStateOf(SongBackground.Off)
    internal var strength by mutableFloatStateOf(0.5f)
    internal var current by mutableStateOf<ImageBitmap?>(null)
    internal var previous by mutableStateOf<ImageBitmap?>(null)
    internal val fade = Animatable(1f)

    /** A song's backdrop is on screen (pages should let it show through). */
    val showing: Boolean get() = mode != SongBackground.Off && (current != null || previous != null)
}

val LocalSongBackdrop = compositionLocalOf<SongBackdrop?> { null }

/** The theme's real surface colour, even where the theme's own surface is see-through. */
val LocalSolidSurface = compositionLocalOf { Color.Unspecified }

/** Keeps the backdrop in step with the song that's on ([cover]) and the user's [mode]. */
@Composable
fun rememberSongBackdrop(mode: SongBackground, strength: Float, cover: Uri?): SongBackdrop {
    val backdrop = remember { SongBackdrop() }
    backdrop.mode = mode
    backdrop.strength = strength
    val context = LocalContext.current
    val spec = tween<Float>(1_400, easing = FastOutSlowInEasing)
    LaunchedEffect(cover, mode) {
        val next = if (mode == SongBackground.Off || cover == null) null
        else runCatching { CoverBackdrops.load(context, cover, mode) }.getOrNull()
        if (next === backdrop.current) return@LaunchedEffect
        // The old picture stays underneath while the new one fades in over it (or fades away).
        backdrop.previous = backdrop.current
        backdrop.current = next
        backdrop.fade.snapTo(0f)
        backdrop.fade.animateTo(1f, spec)
        backdrop.previous = null
    }
    return backdrop
}

/**
 * Paints the song's backdrop (if any) behind this element, over [LocalSolidSurface], with a veil
 * of the surface colour on top so text stays easy to read.
 */
@Composable
fun Modifier.songBackdrop(): Modifier = songBackdropLook()?.let { drawBehind(it) } ?: this

@Composable
fun songBackdropLook(): (DrawScope.() -> Unit)? {
    val backdrop = LocalSongBackdrop.current ?: return null
    val floor = LocalSolidSurface.current.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.surface
    val still = remember { Still() }
    // A blur has nothing sharp in it to lose. Cache once settled; while crossfading, draw
    // directly on the GPU so we don't allocate and upload a new CPU bitmap every frame (a TV's
    // graphics chip can't take that).
    return {
        if (backdrop.current != null || backdrop.previous != null) {
            if (!Device.isTv && backdrop.fade.value < 1f && backdrop.previous != null) {
                drawSongBackdrop(backdrop, floor)
            } else {
                still.draw(
                    this, listOf(backdrop.current, backdrop.previous, backdrop.fade.value, backdrop.mode, backdrop.strength, floor), scale = 0.25f,
                ) { drawSongBackdrop(backdrop, floor) }
            }
        }
    }
}

/**
 * The solid floor of a full-screen page: the surface colour, the song's backdrop and (in glass
 * mode) the shapes wallpaper, all lined up with the app's own so pages blend into each other.
 */
@Composable
fun Modifier.pageFloor(): Modifier {
    if (LocalLiveBackground.current && LocalLiquidGlass.current != null) return this
    val glassBase = LocalGlassBase.current
    val solid = LocalSolidSurface.current.takeIf { it != Color.Unspecified }
        ?: glassBase.takeIf { it != Color.Transparent } ?: MaterialTheme.colorScheme.surface
    return background(solid).songBackdrop().then(if (glassBase != Color.Transparent) Modifier.glassWallpaper() else Modifier)
}

/** The same as [pageFloor], for glass to bend. */
@Composable
fun pageFloorLook(): DrawScope.() -> Unit {
    val glassBase = LocalGlassBase.current
    val solid = LocalSolidSurface.current.takeIf { it != Color.Unspecified }
        ?: glassBase.takeIf { it != Color.Transparent } ?: MaterialTheme.colorScheme.surface
    val song = songBackdropLook()
    val spots = if (LocalLiveBackground.current) null else glassWallpaperLook()
    return {
        drawRect(solid)
        song?.invoke(this)
        spots?.invoke(this)
    }
}

private fun Modifier.background(color: Color): Modifier = drawBehind { drawRect(color) }

private fun DrawScope.drawSongBackdrop(b: SongBackdrop, floor: Color) {
    val f = b.fade.value
    val veil = when (b.mode) {
        SongBackground.Gradient -> 0.72f - 0.6f * b.strength
        else -> 0.86f - 0.56f * b.strength
    }
    val crop = b.mode == SongBackground.Cover
    val prev = b.previous
    val cur = b.current
    // From one album to the next the two pictures swirl the same way round while they cross over:
    // the old one winds away and the new one unwinds into place.
    if (cur != null) {
        prev?.let { swirl(35f * f) { drawLook(it, 1f, veil, floor, crop) } }
        swirl(if (prev != null) -55f * (1f - f) else 0f) { drawLook(cur, f, veil, floor, crop) }
    } else if (prev != null) {
        drawLook(prev, 1f - f, veil, floor, crop)
    }
}

/** Draws [block] turned by [degrees], grown just enough to still cover the whole screen. */
private inline fun DrawScope.swirl(degrees: Float, block: DrawScope.() -> Unit) {
    if (degrees == 0f || size.minDimension <= 0f) return block()
    val a = Math.toRadians(kotlin.math.abs(degrees).toDouble())
    val c = kotlin.math.cos(a).toFloat()
    val s = kotlin.math.sin(a).toFloat()
    val grow = max(c + s * size.height / size.width, c + s * size.width / size.height)
    clipRect {
        withTransform({
            rotate(degrees)
            scale(grow, grow)
        }) { block() }
    }
}

private fun DrawScope.drawLook(image: ImageBitmap, alpha: Float, veil: Float, floor: Color, crop: Boolean) {
    if (alpha <= 0.001f) return
    val src = Size(image.width.toFloat(), image.height.toFloat())
    val (offset, size) = if (crop) {
        // Cover the screen like ContentScale.Crop: the middle of the cover, cut to the screen's shape.
        val scale = max(this.size.width / src.width, this.size.height / src.height)
        val w = this.size.width / scale
        val h = this.size.height / scale
        IntOffset(((src.width - w) / 2).roundToInt(), ((src.height - h) / 2).roundToInt()) to
            IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
    } else {
        IntOffset.Zero to IntSize(image.width, image.height)
    }
    drawImage(
        image, srcOffset = offset, srcSize = size,
        dstOffset = IntOffset.Zero, dstSize = IntSize(this.size.width.roundToInt(), this.size.height.roundToInt()),
        alpha = alpha, filterQuality = FilterQuality.Low,
    )
    drawRect(floor.copy(alpha = veil * alpha), Offset.Zero, this.size)
}

/**
 * In normal (not glass) mode, makes the theme's surface and background see-through while a song's
 * backdrop is showing, so pages let it through. Cards, bars and menus keep their own colours.
 */
@Composable
fun SeeThroughSurfaces(enabled: Boolean, content: @Composable () -> Unit) {
    // Always the same wrapper (only the colours change), so nothing inside is rebuilt when it flips.
    val scheme = MaterialTheme.colorScheme
    MaterialTheme(
        colorScheme = if (enabled) scheme.copy(surface = Color.Transparent, background = Color.Transparent) else scheme,
        motionScheme = MaterialTheme.motionScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
        content = content,
    )
}

/**
 * Five colours from [cover], each the average of its own part of the picture: the corners (going
 * round) and the middle. Null when it can't be read.
 */
suspend fun coverColors(context: Context, cover: Uri): List<Color>? {
    val grid = CoverBackdrops.load(context, cover, SongBackground.Gradient) ?: return null
    val px = IntArray(9)
    grid.asAndroidBitmap().getPixels(px, 0, 3, 0, 0, 3, 3)
    return listOf(px[0], px[2], px[8], px[6], px[4]).map { Color(it) }
}

/** Makes (and remembers) the small pictures the backdrop is drawn from. */
private object CoverBackdrops {
    private val cache = LruCache<String, ImageBitmap>(12)

    suspend fun load(context: Context, uri: Uri, mode: SongBackground): ImageBitmap? {
        val key = "$mode|$uri"
        cache.get(key)?.let { return it }
        val source = withContext(Dispatchers.IO) {
            coverPixels(context, uri, 96)
        } ?: return null
        val made = withContext(Dispatchers.Default) {
            val small = Bitmap.createScaledBitmap(source.copy(Bitmap.Config.ARGB_8888, false), 72, 72, true)
            when (mode) {
                SongBackground.Gradient -> colorGrid(small, 3)
                else -> blurred(small, radius = 5, passes = 3)
            }
        }.asImageBitmap()
        cache.put(key, made)
        return made
    }

    /** A soft blur (a few box blurs in a row look like a Gaussian). Upscaled smoothly, it fills the screen. */
    private fun blurred(bitmap: Bitmap, radius: Int, passes: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        val tmp = IntArray(w * h)
        repeat(passes) {
            boxBlur(px, tmp, w, h, radius, horizontal = true)
            boxBlur(tmp, px, w, h, radius, horizontal = false)
        }
        // A touch more colour, so the blur doesn't go grey.
        val out = IntArray(w * h) { saturate(px[it], 1.2f) }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun boxBlur(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        for (line in 0 until lines) {
            fun at(i: Int): Int {
                val c = i.coerceIn(0, len - 1)
                return if (horizontal) src[line * w + c] else src[c * w + line]
            }
            var rs = 0; var gs = 0; var bs = 0
            for (i in -r..r) {
                val c = at(i); rs += (c shr 16) and 0xFF; gs += (c shr 8) and 0xFF; bs += c and 0xFF
            }
            val n = 2 * r + 1
            for (i in 0 until len) {
                val out = (0xFF shl 24) or ((rs / n) shl 16) or ((gs / n) shl 8) or (bs / n)
                if (horizontal) dst[line * w + i] = out else dst[i * w + line] = out
                val add = at(i + r + 1)
                val sub = at(i - r)
                rs += ((add shr 16) and 0xFF) - ((sub shr 16) and 0xFF)
                gs += ((add shr 8) and 0xFF) - ((sub shr 8) and 0xFF)
                bs += (add and 0xFF) - (sub and 0xFF)
            }
        }
    }

    /** The cover's average colour in each cell of a [cells] × [cells] grid, brightened up a little. */
    private fun colorGrid(bitmap: Bitmap, cells: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        val out = IntArray(cells * cells)
        for (cy in 0 until cells) for (cx in 0 until cells) {
            var rs = 0L; var gs = 0L; var bs = 0L; var n = 0
            for (y in cy * h / cells until (cy + 1) * h / cells) for (x in cx * w / cells until (cx + 1) * w / cells) {
                val c = px[y * w + x]; rs += (c shr 16) and 0xFF; gs += (c shr 8) and 0xFF; bs += c and 0xFF; n++
            }
            val avg = (0xFF shl 24) or ((rs / n).toInt() shl 16) or ((gs / n).toInt() shl 8) or (bs / n).toInt()
            out[cy * cells + cx] = saturate(avg, 1.45f)
        }
        return Bitmap.createBitmap(out, cells, cells, Bitmap.Config.ARGB_8888)
    }

    private fun saturate(color: Int, amount: Float): Int {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color, hsv)
        hsv[1] = (hsv[1] * amount).coerceAtMost(1f)
        return android.graphics.Color.HSVToColor(hsv)
    }
}
