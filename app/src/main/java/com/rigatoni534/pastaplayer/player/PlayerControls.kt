@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.player

import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.kyant.backdrop.highlight.Highlight
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.ui.LocalLiquidGlass
import com.rigatoni534.pastaplayer.ui.glass.glassFill
import com.rigatoni534.pastaplayer.ui.glass.glassActive
import com.rigatoni534.pastaplayer.ui.glassOver
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Pressed, and for a moment after even the quickest tap, so the press always shows. */
@Composable
private fun rememberHeld(source: InteractionSource): State<Boolean> {
    val held = remember { mutableStateOf(false) }
    LaunchedEffect(source) {
        var since = 0L
        source.interactions.collectLatest { i ->
            when (i) {
                is PressInteraction.Press -> {
                    since = SystemClock.uptimeMillis()
                    held.value = true
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    delay((150 - (SystemClock.uptimeMillis() - since)).coerceAtLeast(0))
                    held.value = false
                }
            }
        }
    }
    return held
}

/** How the three buttons move when pressed: quick to answer, with a little give at the end. */
private fun <T> pressSpring() = spring<T>(dampingRatio = 0.58f, stiffness = 480f)

/**
 * Previous, play and next, sharing one row. The one you press grows long and its corners tighten,
 * pushing the other two aside and squeezing them narrower; let go and they all spring back.
 */
@Composable
internal fun PlaybackControls(modifier: Modifier = Modifier) {
    val playing = PlayerController.isPlaying
    val sources = remember { List(3) { MutableInteractionSource() } }
    val held = sources.map { rememberHeld(it) }
    val rest = floatArrayOf(1f, 1.28f, 1f)
    val shares = held.mapIndexed { i, h -> animateFloatAsState(rest[i] * if (h.value) 1.6f else 1f, pressSpring(), label = "share") }
    val c = MaterialTheme.colorScheme
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = 8.dp
        val height = (maxWidth * 0.235f).coerceIn(60.dp, 80.dp)
        val room = maxWidth - gap * 2
        val total = shares.sumOf { it.value.toDouble() }.toFloat()
        fun width(i: Int) = room * (shares[i].value / total)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            SquishButton(sources[0], held[0].value, width(0), height, 26.dp, 10.dp, c.secondaryContainer, 0.6f, c.onSecondaryContainer, PlayerController::previous) {
                Icon(painterResource(R.drawable.ms_skip_previous_fill), "Previous song", Modifier.size(32.dp))
            }
            // Round while paused; squarer while it plays.
            SquishButton(sources[1], held[1].value, width(1), height, if (playing) 28.dp else height / 2, 14.dp, c.primary, 0.82f, c.onPrimary, PlayerController::toggle) {
                PlayPauseIcon(playing, 44.dp)
            }
            SquishButton(sources[2], held[2].value, width(2), height, 26.dp, 10.dp, c.secondaryContainer, 0.6f, c.onSecondaryContainer, PlayerController::next) {
                Icon(painterResource(R.drawable.ms_skip_next_fill), "Next song", Modifier.size(32.dp))
            }
        }
    }
}

@Composable
private fun RowScope.SquishButton(
    source: MutableInteractionSource,
    held: Boolean,
    width: Dp,
    height: Dp,
    corner: Dp,
    pressedCorner: Dp,
    color: Color,
    strength: Float,
    content: Color,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val round by animateDpAsState(if (held) pressedCorner else corner, pressSpring(), label = "corner")
    val shape = RoundedCornerShape(round.coerceAtLeast(0.dp))
    Box(
        Modifier
            .requiredWidth(width)
            .height(height)
            .then(if (glassActive()) Modifier.glassFill(shape, color, strength, refraction = 14.dp) else Modifier.background(color, shape))
            .clip(shape)
            .clickable(source, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { CompositionLocalProvider(LocalContentColor provides content, content = icon) }
}

/** A soft light around [shape]'s place, in [color]: the aura of the player's glass. Goes behind it. */
internal fun Modifier.aura(color: Color, strength: () -> Float, reach: Dp = 14.dp): Modifier = drawBehind {
    val s = strength()
    if (s <= 0.01f) return@drawBehind
    val r = reach.toPx()
    // Rings of a rounded rectangle, each a little bigger and fainter, add up to a soft edge.
    // (closer together near the shape, so it's brightest there and fades to nothing).
    val rings = 14
    for (i in rings downTo 1) {
        val g = r * (i / rings.toFloat()).let { it * it }
        drawRoundRect(
            color,
            topLeft = Offset(-g, -g),
            size = androidx.compose.ui.geometry.Size(size.width + 2 * g, size.height + 2 * g),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.minDimension / 2 + g),
            alpha = (0.03f * s).coerceIn(0f, 1f),
        )
    }
}

/**
 * Shuffle and repeat, in the top corners of the controls: small drops of liquid glass that bend
 * what's behind them, and light up with an aura of the song's colour when they're on.
 */
@Composable
internal fun GlassModeButton(@DrawableRes icon: Int, label: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val held by rememberHeld(source)
    val lit = animateFloatAsState(if (on) 1f else 0f, spring(0.7f, 200f), label = "modeLit")
    val lift by animateFloatAsState(if (held) 1f else 0f, pressSpring(), label = "modeLift")
    // Round when off, squarer when on, tighter still under your finger.
    val corner by animateDpAsState(if (held) 11.dp else if (on) 16.dp else 24.dp, pressSpring(), label = "modeCorner")
    val tint by animateColorAsState(if (on) c.onPrimary else c.onSurface, label = "modeTint")
    val fill by animateColorAsState(if (on) c.primary else c.surfaceContainerHighest, label = "modeFill")
    val shape: Shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
    val backdrop = LocalLiquidGlass.current
    Box(
        modifier
            .size(48.dp)
            .aura(c.primary, { lit.value * 1.3f + 0.5f * lift }, 16.dp)
            .then(
                when {
                    backdrop != null -> Modifier.glassOver(
                        backdrop, shape, fill, tintAlpha = if (on) 0.72f else 0.3f, blur = 4.dp, refraction = 20.dp * (1f + 0.6f * lift),
                        highlight = Highlight(alpha = 0.45f + 0.3f * lift), respectClarity = !on,
                    )
                    else -> Modifier.background(fill.copy(alpha = if (on) 1f else 0.8f), shape)
                },
            )
            .clip(shape)
            .semantics {
                role = Role.Switch
                toggleableState = ToggleableState(on)
            }
            .clickable(source, androidx.compose.foundation.LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), label, tint = tint) }
}

@Composable
internal fun ShuffleButton(modifier: Modifier = Modifier) =
    GlassModeButton(R.drawable.ms_shuffle, "Shuffle", PlayerController.shuffle, PlayerController::toggleShuffle, modifier)

@Composable
internal fun RepeatButton(modifier: Modifier = Modifier) {
    val repeat = PlayerController.repeat
    GlassModeButton(
        if (repeat == Player.REPEAT_MODE_ONE) R.drawable.ms_repeat_one else R.drawable.ms_repeat,
        when (repeat) {
            Player.REPEAT_MODE_ONE -> "Repeating this song"
            Player.REPEAT_MODE_ALL -> "Repeating all"
            else -> "Repeat off"
        },
        repeat != Player.REPEAT_MODE_OFF,
        PlayerController::cycleRepeat,
        modifier,
    )
}
