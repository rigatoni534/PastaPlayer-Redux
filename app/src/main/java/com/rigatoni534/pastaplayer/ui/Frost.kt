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

/** How much of its own colour a frosted surface keeps. */
const val FrostTint = 0.58f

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
fun Modifier.frosted(under: Backdrop?, shape: Shape, color: Color, plain: Float = 1f, blur: Dp = 28.dp, grain: Boolean = under != null): Modifier {
    if (under == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        val fill = background(color.copy(alpha = color.alpha * plain), shape)
        return if (grain) fill.frostFinish(shape) else fill
    }
    val tint = color.copy(alpha = color.alpha * FrostTint)
    quickGlass(under, shape, tint, blur, 0.dp, FrostLook, null, null)?.let { return it.frostFinish(shape) }
    return drawBackdrop(
        backdrop = under,
        shape = { shape },
        effects = {
            vibrancy()
            blur(blur.toPx())
            // Nothing's past the edges of the screen: with that blurred in, a bar there would be see-through.
            padding = 0f
        },
        highlight = null,
        shadow = null,
        onDrawSurface = { drawRect(tint) },
    ).frostFinish(shape)
}

/** What makes a tinted blur read as frosted glass: its grain, and light caught along its edge. */
fun Modifier.frostFinish(shape: Shape): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val speckles = grainOf(density.toInt().coerceIn(1, 2))
    val light = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.11f)))
    val line = Stroke(1.dp.toPx())
    onDrawBehind {
        drawOutline(outline, speckles)
        // A bar has the screen's edges for most of its own: nothing to catch the light there.
        if (shape != RectangleShape) drawOutline(outline, light, style = line)
    }
}

private val grains = HashMap<Int, Brush>()

/** Specks of light and dark [speck] pixels across, too small to see as dots. */
private fun grainOf(speck: Int): Brush = grains.getOrPut(speck) {
    val side = 96
    val tile = ImageBitmap(side * speck, side * speck)
    val canvas = Canvas(tile)
    val paint = Paint()
    val random = Random(7)
    for (x in 0 until side) for (y in 0 until side) {
        paint.color = (if (random.nextBoolean()) Color.White else Color.Black).copy(alpha = random.nextFloat() * 0.07f)
        canvas.drawRect((x * speck).toFloat(), (y * speck).toFloat(), ((x + 1) * speck).toFloat(), ((y + 1) * speck).toFloat(), paint)
    }
    ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
}
