@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.player

import com.rigatoni534.pastaplayer.ui.travelAt
import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.popWhen
import com.rigatoni534.pastaplayer.ui.leans
import com.rigatoni534.pastaplayer.ui.bouncy
import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.rigatoni534.pastaplayer.settings.ButtonShape
import com.rigatoni534.pastaplayer.settings.PlayerButton
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.LocalLiquidGlass
import com.rigatoni534.pastaplayer.ui.glass.glassFill
import com.rigatoni534.pastaplayer.ui.glass.glassActive
import com.rigatoni534.pastaplayer.ui.glassOver
import com.rigatoni534.pastaplayer.ui.rounded
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Pressed, and for a moment after even the quickest tap, so the press always shows. */
@Composable
internal fun rememberHeld(source: InteractionSource): State<Boolean> {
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
@Composable
private fun <T> pressSpring() = bouncy<T>(0.58f, 480f)

/**
 * Previous, play and next, sharing one row. The one you press grows long and its corners tighten,
 * pushing the other two aside and squeezing them narrower; let go and they all spring back. A mouse
 * over one does the same, a little less.
 *
 * [order] says which there are and where; [scale] and [shape] are the ones picked for the player's
 * buttons; [compact] is for when there's little room.
 */
@Composable
internal fun PlaybackControls(
    modifier: Modifier = Modifier,
    order: List<PlayerButton> = listOf(PlayerButton.Previous, PlayerButton.Play, PlayerButton.Next),
    scale: Float = 1f,
    shape: ButtonShape = ButtonShape.Standard,
    compact: Boolean = false,
) {
    val playing = PlayerController.isPlaying
    val haptics = rememberHaptics()
    val sources = remember { PlayerButton.entries.associateWith { MutableInteractionSource() } }
    val held = order.map { key(it) { rememberHeld(sources.getValue(it)) } }
    val over = order.map { key(it) { sources.getValue(it).collectIsHoveredAsState() } }
    // These keep to their own width; the others share the row out between them.
    val even = shape == ButtonShape.Circle || shape == ButtonShape.Square || shape == ButtonShape.Cookie
    // Calm, they stay the width they are.
    val far = travelAt(LocalMotion.current)
    val shares = order.mapIndexed { i, b ->
        val rest = if (b == PlayerButton.Play) 1.28f else 1f
        key(b) { animateFloatAsState(rest * if (held[i].value) 1f + 0.6f * far else if (over[i].value) 1f + 0.35f * far else 1f, pressSpring(), label = "share") }
    }
    val c = MaterialTheme.colorScheme
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val gap = 8.dp
        val natural = (maxWidth * 0.235f).coerceIn(60.dp, 80.dp) * scale
        val height = if (compact) minOf(natural, 56.dp) else natural
        val row = maxWidth * scale.coerceIn(0.6f, 1f)
        val room = row - gap * (order.size - 1)
        val total = shares.sumOf { it.value.toDouble() }.toFloat()
        fun width(i: Int): Dp {
            if (!even) return room * (shares[i].value / total)
            val rest = if (order[i] == PlayerButton.Play) 1.28f else 1f
            // Round, square or cookie at rest; longer under a finger.
            return minOf(height, room / order.size) * (shares[i].value / rest).coerceAtLeast(0.5f)
        }
        Row(Modifier.width(row), Arrangement.spacedBy(if (even) 16.dp else gap, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            order.forEachIndexed { i, b ->
                key(b) {
                    val play = b == PlayerButton.Play
                    val down = held[i].value
                    val hover = over[i].value
                    val corner = when (shape) {
                        ButtonShape.Standard ->
                            // Round while paused; squarer while it plays.
                            if (play) (if (hover) 20.dp.rounded() else if (playing) 28.dp.rounded() else height / 2)
                            else (if (hover) 18.dp else 26.dp).rounded()
                        ButtonShape.Square -> 10.dp.rounded()
                        else -> height / 2
                    }
                    val pressed = when (shape) {
                        ButtonShape.Standard -> (if (play) 14.dp else 10.dp).rounded()
                        ButtonShape.Square -> height / 2
                        else -> 14.dp.rounded()
                    }
                    val click = {
                        haptics.tap()
                        when (b) {
                            PlayerButton.Previous -> PlayerController.previous()
                            PlayerButton.Next -> PlayerController.next()
                            else -> PlayerController.toggle()
                        }
                    }
                    SquishButton(
                        sources.getValue(b), down, width(i), height, corner, pressed,
                        if (play) c.primary else c.secondaryContainer, if (play) 0.82f else 0.6f, if (play) c.onPrimary else c.onSecondaryContainer,
                        if (shape == ButtonShape.Cookie) pickedShape(shape, down, height) else null,
                        click,
                        // The skip buttons kick the way they go.
                        when (b) {
                            PlayerButton.Previous -> Modifier.leans(-1)
                            PlayerButton.Next -> Modifier.leans(1)
                            else -> Modifier
                        },
                    ) {
                        when (b) {
                            PlayerButton.Previous -> Icon(painterResource(R.drawable.ms_skip_previous_fill), "Previous song", Modifier.size(32.dp * scale))
                            PlayerButton.Next -> Icon(painterResource(R.drawable.ms_skip_next_fill), "Next song", Modifier.size(32.dp * scale))
                            else -> PlayPauseIcon(playing, 44.dp * scale)
                        }
                    }
                }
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
    /** A shape of its own instead of the rounded one. */
    other: Shape?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    val round by animateDpAsState(if (held) pressedCorner else corner, pressSpring(), label = "corner")
    val shape = other ?: androidx.compose.foundation.shape.RoundedCornerShape(round.coerceAtLeast(0.dp))
    Box(
        modifier
            .requiredWidth(width)
            .height(height)
            .then(if (glassActive()) Modifier.glassFill(shape, color, strength, refraction = 14.dp) else Modifier.background(color, shape))
            .clip(shape)
            .clickable(source, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { CompositionLocalProvider(LocalContentColor provides content, content = icon) }
}

/**
 * Shuffle and repeat, in the top corners of the controls: small drops of liquid glass that bend
 * what's behind them, and fill with the song's colour when they're on.
 */
@Composable
internal fun GlassModeButton(
    @DrawableRes icon: Int,
    label: String,
    on: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    scale: Float = 1f,
    picked: ButtonShape = ButtonShape.Standard,
) {
    val haptics = rememberHaptics()
    val size = 48.dp * scale
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val held by rememberHeld(source)
    val lift by animateFloatAsState(if (held) 1f else 0f, pressSpring(), label = "modeLift")
    // Round when off, squarer when on, tighter still under your finger.
    val corner by animateDpAsState((if (held) 11.dp.rounded() else if (on) 16.dp.rounded() else 24.dp) * scale, pressSpring(), label = "modeCorner")
    val tint by animateColorAsState(if (on) c.onPrimary else c.onSurface, label = "modeTint")
    val fill by animateColorAsState(if (on) c.primary else c.surfaceContainerHighest, label = "modeFill")
    val shape: Shape =
        if (picked == ButtonShape.Standard) androidx.compose.foundation.shape.RoundedCornerShape(corner.coerceAtLeast(0.dp))
        else pickedShape(picked, held, size)
    val backdrop = LocalLiquidGlass.current
    Box(
        modifier
            .size(if (picked == ButtonShape.Pill) size * 1.3f else size, size)
            .then(
                when {
                    backdrop != null -> Modifier.glassOver(
                        backdrop, shape, fill, tintAlpha = if (on) 0.72f else 0.3f, blur = 4.dp, refraction = 20.dp * (1f + 0.6f * lift),
                        highlight = Highlight(alpha = 0.45f), respectClarity = !on,
                    )
                    else -> Modifier.background(fill.copy(alpha = if (on) 1f else 0.8f), shape)
                },
            )
            .clip(shape)
            .semantics {
                role = Role.Switch
                toggleableState = ToggleableState(on)
            }
            .clickable(source, androidx.compose.foundation.LocalIndication.current) {
                haptics.tap()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), label, Modifier.size(24.dp * scale).popWhen(if (on) icon else 0, pops = on), tint = tint) }
}

@Composable
internal fun ShuffleButton(modifier: Modifier = Modifier, scale: Float = 1f, shape: ButtonShape = ButtonShape.Standard) =
    GlassModeButton(R.drawable.ms_shuffle, "Shuffle", PlayerController.shuffle, PlayerController::toggleShuffle, modifier, scale, shape)

/** What the repeat button says. */
internal fun repeatLabel(repeat: Int): String = when (repeat) {
    Player.REPEAT_MODE_ONE -> "Repeating this song"
    Player.REPEAT_MODE_ALL -> "Repeating all"
    else -> "Repeat off"
}

@Composable
internal fun RepeatButton(modifier: Modifier = Modifier, scale: Float = 1f, shape: ButtonShape = ButtonShape.Standard) {
    val repeat = PlayerController.repeat
    GlassModeButton(
        if (repeat == Player.REPEAT_MODE_ONE) R.drawable.ms_repeat_one else R.drawable.ms_repeat,
        repeatLabel(repeat),
        repeat != Player.REPEAT_MODE_OFF,
        PlayerController::cycleRepeat,
        modifier,
        scale,
        shape,
    )
}
