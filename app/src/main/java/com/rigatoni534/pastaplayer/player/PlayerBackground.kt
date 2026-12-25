package com.rigatoni534.pastaplayer.player

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.rigatoni534.pastaplayer.ui.coverColors
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.rigatoni534.pastaplayer.ui.Look
import com.rigatoni534.pastaplayer.ui.Still
import com.rigatoni534.pastaplayer.ui.keepMoving
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val Pools = 5

/**
 * The full player's background: five soft pools of the cover's own colours, each from its part of
 * the picture, drifting slowly round one another while the song plays. When the album changes the
 * pools swirl most of the way round and turn into the new album's colours one after another, so the
 * old picture is stirred into the new one.
 */
@Composable
fun PlayerBackground(cover: Uri?, playing: Boolean, modifier: Modifier = Modifier, look: Look? = null) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val plain = listOf(c.primaryContainer, c.tertiaryContainer, c.secondaryContainer, c.primaryContainer, c.tertiaryContainer)
    var from by remember { mutableStateOf<List<Color>?>(null) }
    var to by remember { mutableStateOf<List<Color>?>(null) }
    val mix = remember { Animatable(1f) }
    val swirl = remember { Animatable(0f) }

    // The colour of pool [i] as it is right now: each one starts changing a little after the last.
    fun colorOf(i: Int): Color {
        val b = (to ?: plain)[i]
        val a = (from ?: return b)[i]
        val t = (mix.value * 1.6f - i * 0.15f).coerceIn(0f, 1f)
        return lerp(a, b, t * t * (3 - 2 * t))
    }

    LaunchedEffect(cover) {
        val next = cover?.let { runCatching { coverColors(context, it) }.getOrNull() }
        if (next == to) return@LaunchedEffect
        if (to == null && from == null) {
            // Just opened: nothing to change from.
            to = next
            return@LaunchedEffect
        }
        // Skipping again before it's done carries on from the colours on screen.
        from = List(Pools) { colorOf(it) }
        to = next
        mix.snapTo(0f)
        mix.animateTo(1f, tween(1_500, easing = LinearEasing))
    }
    LaunchedEffect(to) {
        if (from != null) swirl.animateTo(swirl.targetValue + 0.8f, tween(2_200, easing = FastOutSlowInEasing))
    }
    // Slow enough that twenty steps a second look smooth, and cost next to nothing.
    var drift by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        var last = 0L
        if (playing) keepMoving { t ->
            if (last == 0L) last = t
            if (t - last >= 45_000_000) {
                drift += (t - last).coerceAtMost(100_000_000) / 1e9f / 80f
                last = t
            }
        }
    }
    val dark = c.onSurface.luminanceIsLight()
    val still = remember { Still() }
    val draw: DrawScope.() -> Unit = {
        still.draw(this, listOf(swirl.value, drift, mix.value, from, to, dark, plain), scale = 0.125f) {
            val turn = (swirl.value + drift) * 2 * PI.toFloat()
            // Mid-swirl the pools draw in toward the middle, like water going round.
            val stirring = sin((mix.value.coerceIn(0f, 1f)) * PI.toFloat())
            val w = size.width
            val h = size.height
            // Circles stretched to the screen's shape, so they reach the corners on a tall phone.
            val reach = w * (0.52f - 0.2f * stirring)
            scale(1f, h / w, Offset(w / 2, h / 2)) {
                for (i in 0 until Pools) {
                    val color = colorOf(i)
                    val a = turn + i * 2 * PI.toFloat() / (Pools - 1)
                    val middle = i == Pools - 1
                    val at = if (middle) Offset(w / 2 + cos(-turn * 2) * w * 0.12f, h / 2 + sin(-turn * 2) * w * 0.12f)
                    else Offset(w / 2 + cos(a - PI.toFloat() * 0.75f) * reach, h / 2 + sin(a - PI.toFloat() * 0.75f) * reach)
                    val r = w * (if (middle) 0.5f else 0.72f)
                    drawCircle(
                        Brush.radialGradient(
                            0f to color.copy(alpha = if (dark) 0.62f else 0.5f), 0.45f to color.copy(alpha = if (dark) 0.36f else 0.3f), 1f to color.copy(alpha = 0f),
                            center = at, radius = r,
                        ),
                        r, at,
                    )
                }
            }
            // Calmer and darker (or lighter) toward the bottom, for the controls.
            val floor = if (dark) Color.Black else Color.White
            drawRect(Brush.verticalGradient(listOf(floor.copy(alpha = if (dark) 0.18f else 0.22f), floor.copy(alpha = if (dark) 0.42f else 0.4f))))
        }
    }
    if (look != null) SideEffect { look.draw = draw }
    Spacer(modifier.fillMaxSize().drawBehind(draw))
}

private fun Color.luminanceIsLight() = red * 0.299f + green * 0.587f + blue * 0.114f > 0.5f
