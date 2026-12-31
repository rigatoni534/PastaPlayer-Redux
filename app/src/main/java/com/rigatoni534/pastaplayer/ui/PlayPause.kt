package com.rigatoni534.pastaplayer.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.rigatoni534.pastaplayer.R

// The corners of the two halves, in the icons' own 960 units: the pause's bars, and the play
// triangle cut down the middle. Each goes top left, top right, bottom right, bottom left.
private val Bars = floatArrayOf(
    270f, 230f, 370f, 230f, 370f, 730f, 270f, 730f,
    590f, 230f, 690f, 230f, 690f, 730f, 590f, 730f,
)
private val Triangle = floatArrayOf(
    350f, 268f, 520f, 376f, 520f, 584f, 350f, 692f,
    520f, 376f, 690f, 480f, 690f, 480f, 520f, 584f,
)

/** Where each corner is, [playing] of the way from the play triangle to the pause bars. */
fun playPauseCorners(playing: Float): FloatArray = FloatArray(Bars.size) { Triangle[it] + (Bars[it] - Triangle[it]) * playing }

/**
 * Play and pause as one shape that turns from each into the other. At rest it's the usual icon;
 * in between the triangle splits into the two bars.
 */
@Composable
fun PlayPauseGlyph(playing: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    val calm = isCalm(motion)
    val turn = animateFloatAsState(
        if (playing) 1f else 0f,
        if (calm) tween(160) else springAt(motion, 0.65f, 500f, 0.001f),
        label = "playPause",
    )
    // 0 resting on play, 1 resting on pause, 2 on the way.
    val at by remember { derivedStateOf { if (turn.value == 0f) 0 else if (turn.value == 1f) 1 else 2 } }
    val said = if (playing) "Pause" else "Play"
    val color = LocalContentColor.current
    Box(modifier.size(size).semantics { contentDescription = said }) {
        when {
            at != 2 -> Icon(painterResource(if (at == 1) R.drawable.ms_pause_fill else R.drawable.ms_play_arrow_fill), null, Modifier.fillMaxSize())
            calm -> {
                Icon(painterResource(R.drawable.ms_play_arrow_fill), null, Modifier.fillMaxSize().graphicsLayer { alpha = 1f - turn.value })
                Icon(painterResource(R.drawable.ms_pause_fill), null, Modifier.fillMaxSize().graphicsLayer { alpha = turn.value })
            }
            else -> {
                val path = remember { Path() }
                Canvas(Modifier.fillMaxSize()) {
                    val unit = this.size.minDimension / 960f
                    val c = playPauseCorners(turn.value)
                    path.reset()
                    for (half in 0..1) {
                        val i = half * 8
                        path.moveTo(c[i] * unit, c[i + 1] * unit)
                        for (corner in 1..3) path.lineTo(c[i + corner * 2] * unit, c[i + corner * 2 + 1] * unit)
                        path.close()
                    }
                    drawPath(path, color)
                    // The icons' rounded corners.
                    drawPath(path, color, style = Stroke(60f * unit, join = StrokeJoin.Round))
                }
            }
        }
    }
}

/**
 * A round play button's shape while it changes over: it squares off as the icon turns, and rounds
 * out again. Null when it's at rest, which leaves the button exactly as it is.
 */
@Composable
fun turningShape(playing: Boolean, size: Dp): Shape? {
    val motion = LocalMotion.current
    val square = remember { Animatable(0f) }
    val was = remember { booleanArrayOf(playing) }
    LaunchedEffect(playing) {
        val changed = was[0] != playing
        was[0] = playing
        if (changed && !isCalm(motion)) {
            square.animateTo(1f, springAt(motion, 1f, 1800f))
            square.animateTo(0f, springAt(motion, 0.55f, 420f))
        } else square.snapTo(0f)
    }
    val dip = square.value
    if (dip == 0f) return null
    return RoundedCornerShape((size / 2 * (1f - 0.55f * dip * travelAt(motion))).coerceIn(0.dp, size / 2))
}
