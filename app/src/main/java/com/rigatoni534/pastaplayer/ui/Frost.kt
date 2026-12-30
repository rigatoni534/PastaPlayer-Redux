package com.rigatoni534.pastaplayer.ui

import kotlin.random.Random
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithCache
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy

/*
 * Frosted glass for the usual Material look: what floats over something (the mini player, the bars,
 * the player's controls) shows it through, blurred. Unlike liquid glass, it neither bends nor shines.
 */

/** Whether things may be frosted. Not in Faithful Expressive, which is Material by the book. */
val LocalFrost = compositionLocalOf { false }

/** How much of its own colour a frosted surface keeps by default (airy Material 3 Expressive look). */
const val FrostTint = 0.22f

/** Live frosted glass preferences, mirrored from settings so non-composable modifiers update immediately. */
object FrostPrefs {
    var tint by mutableFloatStateOf(FrostTint)
    var blur by mutableFloatStateOf(1.2f)
    var grain by mutableStateOf(true)
    var matte by mutableFloatStateOf(0.23f)
    var grainStrength by mutableFloatStateOf(0.29f)
    var edge by mutableStateOf(true)
    var edgeStrength by mutableFloatStateOf(0.40f)
    var hqBlur by mutableStateOf(false)
}

private val FrostLook = GlassStyle(bend = 0f, highlights = false)

/**
 * What's under something frosted, to be recorded with `layerBackdrop`, or null where nothing's to be frosted: liquid
 * glass has its own ways, and phones before Android 12 can't blur.
 */
@Composable
fun rememberFrost(): LayerBackdrop? =
    if (LocalFrost.current && LocalLiquidGlass.current == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rememberLayerBackdrop() else null

/** A surface of [color] in [shape], frosted over [under]. Without that it's just [color], [plain] strong. With
 * [grain] it's still finished like frosted glass, for where what's under it is a blur already. */
fun Modifier.frosted(under: Backdrop?, shape: Shape, color: Color, plain: Float = 1f, blur: Dp = 36.dp, grain: Boolean = under != null): Modifier {
    val activeTint = FrostPrefs.tint.coerceIn(0.08f, 0.85f)
    val rawBlur = blur.value * FrostPrefs.blur.coerceIn(0.25f, 2.5f)
    val activeBlur = (if (FrostPrefs.hqBlur) rawBlur * 1.3f else rawBlur.coerceAtMost(32f)).dp
    if (under == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        val fill = background(color.copy(alpha = color.alpha * plain), shape)
        return if (grain) fill.frostFinish(shape) else fill
    }
    val tint = color.copy(alpha = color.alpha * activeTint)
    quickGlass(under, shape, tint, activeBlur, 0.dp, FrostLook, null, null)?.let { return it.frostFinish(shape) }
    return drawBackdrop(
        backdrop = under,
        shape = { shape },
        effects = {
            vibrancy()
            blur(activeBlur.toPx())
            // Nothing's past the edges of the screen: with that blurred in, a bar there would be see-through.
            padding = 0f
        },
        highlight = null,
        shadow = null,
        onDrawSurface = { drawRect(tint) },
    ).frostFinish(shape)
}

/** What makes a tinted blur read as Material 3 Expressive frosted glass: delicate satin haze, fine grain, and a whisper-thin rim highlight. */
fun Modifier.frostFinish(shape: Shape): Modifier = drawWithCache {
    val matte = FrostPrefs.matte.coerceIn(0f, 1f)
    val grainAmt = if (FrostPrefs.grain) FrostPrefs.grainStrength.coerceIn(0f, 1f) else 0f
    val edgeAmt = if (FrostPrefs.edge) FrostPrefs.edgeStrength.coerceIn(0f, 1f) else 0f
    val outline = shape.createOutline(size, layoutDirection, this)
    val speckles = if (grainAmt > 0.02f) grainOf(density.toInt().coerceIn(1, 2), (grainAmt * 10f).toInt().coerceIn(1, 10)) else null
    val sheen = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f * matte), Color.White.copy(alpha = 0.025f * matte)))
    val light = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f * edgeAmt), Color.White.copy(alpha = 0.08f * edgeAmt), Color.White.copy(alpha = 0.18f * edgeAmt)))
    val line = Stroke((0.55f + 0.75f * edgeAmt).dp.toPx())
    onDrawBehind {
        if (matte > 0.02f) drawOutline(outline, sheen)
        if (speckles != null) drawOutline(outline, speckles)
        // A bar has the screen's edges for most of its own: nothing to catch the light there.
        if (edgeAmt > 0.02f && shape != RectangleShape) drawOutline(outline, light, style = line)
    }
}

private val grains = HashMap<Long, Brush>()

/** Fine satin specks of light and dark [speck] pixels across, scaled by [level] (1..10). */
private fun grainOf(speck: Int, level: Int): Brush = grains.getOrPut((speck.toLong() shl 8) or level.toLong()) {
    val side = 96
    val tile = ImageBitmap(side * speck, side * speck)
    val canvas = Canvas(tile)
    val paint = Paint()
    val random = Random(7)
    val maxAlpha = 0.008f * level
    for (x in 0 until side) for (y in 0 until side) {
        paint.color = (if (random.nextBoolean()) Color.White else Color.Black).copy(alpha = random.nextFloat() * maxAlpha)
        canvas.drawRect((x * speck).toFloat(), (y * speck).toFloat(), ((x + 1) * speck).toFloat(), ((y + 1) * speck).toFloat(), paint)
    }
    ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
}
