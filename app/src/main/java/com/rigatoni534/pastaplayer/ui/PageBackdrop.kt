package com.rigatoni534.pastaplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.highlight.Highlight

/*
 * A page's background, for the glass on it to bend. On a phone it's recorded from the screen. The
 * PC version has its own of this file, with all of a pane of glass drawn in one go.
 */

/** The background that [draw] paints. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun rememberPageBackdrop(draw: DrawScope.() -> Unit): Backdrop = rememberLayerBackdrop()

/** Whether [this] only knows the background itself, and not what's on it (a cover, words). */
@Suppress("UnusedReceiverParameter")
val Backdrop.isSoft: Boolean get() = false

/** This is where [backdrop] is on screen. */
fun Modifier.pageBackdrop(backdrop: Backdrop): Modifier = if (backdrop is LayerBackdrop) layerBackdrop(backdrop) else this

/** A pane of glass over [backdrop], if there's a quicker way to draw it than the usual. */
@Suppress("UNUSED_PARAMETER", "UnusedReceiverParameter")
internal fun Modifier.quickGlass(
    backdrop: Backdrop, shape: Shape, tint: Color, blur: Dp, refraction: Dp, look: GlassStyle, highlight: Highlight?, layerBlock: (GraphicsLayerScope.() -> Unit)?,
): Modifier? = null
