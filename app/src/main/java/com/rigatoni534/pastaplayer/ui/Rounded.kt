package com.rigatoni534.pastaplayer.ui

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Shapes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How round the app's corners are (Settings), from 0 (square) through 1 (as designed) to 2 (very round). Set by the theme. */
object Corners {
    var round by mutableFloatStateOf(1f)
}

/** This corner size at the roundness picked in Settings. Circles shouldn't go through this: they stay circles. */
fun Dp.rounded(): Dp = this * Corners.round

/** [RoundedCornerShape], at the roundness picked in Settings. */
fun rounded(all: Dp): RoundedCornerShape = RoundedCornerShape(all.rounded())

fun rounded(topStart: Dp = 0.dp, topEnd: Dp = 0.dp, bottomEnd: Dp = 0.dp, bottomStart: Dp = 0.dp): RoundedCornerShape =
    RoundedCornerShape(topStart.rounded(), topEnd.rounded(), bottomEnd.rounded(), bottomStart.rounded())

private data class ScaledCorner(val corner: CornerSize, val by: Float) : CornerSize {
    override fun toPx(shapeSize: Size, density: Density): Float = corner.toPx(shapeSize, density) * by
}

private fun CornerBasedShape.scaled(by: Float): CornerBasedShape =
    copy(ScaledCorner(topStart, by), ScaledCorner(topEnd, by), ScaledCorner(bottomEnd, by), ScaledCorner(bottomStart, by))

/** The theme's shapes, [by] times as round. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun Shapes.scaled(by: Float): Shapes = copy(
    extraSmall = extraSmall.scaled(by),
    small = small.scaled(by),
    medium = medium.scaled(by),
    large = large.scaled(by),
    extraLarge = extraLarge.scaled(by),
    largeIncreased = largeIncreased.scaled(by),
    extraLargeIncreased = extraLargeIncreased.scaled(by),
    extraExtraLarge = extraExtraLarge.scaled(by),
)
