package com.rigatoni534.pastaplayer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.ui.glass.glassActive

/**
 * A row's shape in a grouped list (Android 16 style): big corners at the outside ends of the
 * group, small ones where rows meet.
 */
fun groupedShape(index: Int, count: Int, big: Dp = 24.dp, small: Dp = 6.dp): Shape = when {
    count <= 1 -> RoundedCornerShape(big)
    index == 0 -> RoundedCornerShape(big, big, small, small)
    index == count - 1 -> RoundedCornerShape(small, small, big, big)
    else -> RoundedCornerShape(small)
}

/**
 * In liquid glass mode, a pane of glass in [shape] (clipped to it); otherwise nothing. In Faithful
 * Liquid Glass, content stays solid, so the pane is a plain card instead.
 */
@Composable
fun Modifier.glassPane(shape: Shape): Modifier = when {
    !glassActive() -> this
    GlassLook.style.faithful -> clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
    else -> with(LiquidGlassShapes) { this@glassPane.glass(shape) }.clip(shape)
}

/** A box that's a pane of glass in liquid glass mode, and plain otherwise. */
@Composable
fun GlassPane(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(32.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.glassPane(shape), content = content)
}
