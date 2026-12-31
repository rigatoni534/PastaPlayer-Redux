@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import com.rigatoni534.pastaplayer.settings.ButtonShape
import com.rigatoni534.pastaplayer.settings.CoverShape
import com.rigatoni534.pastaplayer.ui.MorphShape
import com.rigatoni534.pastaplayer.ui.rounded

/**
 * What the player's settings say, for things outside the player that look like it: the mini players
 * and the "Playing on" card. Set by the player.
 */
object PlayerLook {
    var coverShape by mutableStateOf(CoverShape.Rounded)

    /** Whether there's a favorite button at all. */
    var favorite by mutableStateOf(true)
}

/** The "Playing on" card: as round as the album's cover is. */
@Composable
fun playingOnShape(cover: CoverShape = PlayerLook.coverShape): Shape = when (cover) {
    CoverShape.Rounded -> rounded(36.dp)
    // A card can't be a circle: it gets ends that are.
    CoverShape.Circle -> RoundedCornerShape(48.dp)
    CoverShape.Square -> rounded(6.dp)
}

/** The little cover on that card. */
@Composable
fun playingOnArtShape(cover: CoverShape = PlayerLook.coverShape): Shape = when (cover) {
    CoverShape.Rounded -> rounded(16.dp)
    CoverShape.Circle -> CircleShape
    CoverShape.Square -> rounded(4.dp)
}

/**
 * A button's shape when one's been picked, [size] tall. It morphs while [held]: round ones turn
 * squarer, square ones rounder, and a cookie smooths out into a circle.
 */
@Composable
internal fun pickedShape(shape: ButtonShape, held: Boolean, size: Dp): Shape {
    val press by animateFloatAsState(if (held) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "shapePress")
    val t = press.coerceIn(0f, 1f)
    val half = size / 2
    fun between(from: Dp, to: Dp) = RoundedCornerShape((from + (to - from) * t).coerceAtLeast(0.dp))
    return when (shape) {
        ButtonShape.Cookie -> {
            val morph = remember { Morph(MaterialShapes.Cookie9Sided, MaterialShapes.Circle) }
            MorphShape(morph, t)
        }
        ButtonShape.Square -> between(8.dp.rounded(), half)
        ButtonShape.Circle, ButtonShape.Pill, ButtonShape.Standard -> between(half, size * 0.28f)
    }
}

/** A round-the-app button in the shape picked: an icon on a soft fill. */
@Composable
internal fun ShapedButton(
    shape: ButtonShape,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    fill: Color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
    icon: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val held by rememberHeld(source)
    val outline = if (shape == ButtonShape.Standard) CircleShape else pickedShape(shape, held, size)
    Box(
        modifier
            .size(if (shape == ButtonShape.Pill) size * 1.3f else size, size)
            .clip(outline)
            .background(if (shape == ButtonShape.Standard) Color.Transparent else fill)
            .clickable(source, androidx.compose.foundation.LocalIndication.current, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { icon() }
}
