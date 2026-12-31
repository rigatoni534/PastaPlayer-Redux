package com.rigatoni534.pastaplayer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer

private class SqueezeEntry<T>(value: T, val key: Any?, val id: Long, first: Boolean) {
    var value by mutableStateOf(value)
    var leaving by mutableStateOf(false)
    var direction by mutableStateOf(1)
    val enter = Animatable(if (first) 1f else 0f)
    val exit = Animatable(0f)
}

/**
 * How things change with the song, everywhere: the old one slides off to the left and is squeezed
 * narrow as it goes, and the new one springs into its place from the right. Going back a song it's
 * the other way round. Nothing moves unless [key] of the new [target] is different, so an album,
 * a title or an artist that stays the same stays put.
 *
 * [travel] is how far things slide, in their own widths.
 */
@Composable
fun <T> SlideSqueeze(
    target: T,
    key: (T) -> Any?,
    direction: Int,
    modifier: Modifier = Modifier,
    travel: Float = 1f,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable (T) -> Unit,
) {
    val entries = remember { mutableStateListOf(SqueezeEntry(target, key(target), 0L, first = true)) }
    val latest = entries.last()
    val motion = LocalMotion.current
    val calm = isCalm(motion)
    val now = key(target)
    LaunchedEffect(now) {
        if (latest.key != now) {
            // However fast you skip, only the last two on their way out are kept.
            while (entries.size > 2) entries.removeAt(0)
            for (e in entries) {
                if (!e.leaving) e.direction = direction
                e.leaving = true
            }
            entries += SqueezeEntry(target, now, latest.id + 1, first = false).also { it.direction = direction }
        }
    }
    // The same song with newer details (its cover turning up, say).
    if (latest.key == now && latest.value != target) latest.value = target
    Box(modifier, contentAlignment = contentAlignment) {
        for (e in entries) key(e.id) {
            LaunchedEffect(e.leaving) {
                if (e.leaving) {
                    e.exit.animateTo(1f, tween(if (calm) 150 else 300, easing = FastOutLinearInEasing))
                    entries.remove(e)
                } else e.enter.animateTo(1f, if (calm) tween(200) else springAt(motion, 0.7f, 260f))
            }
            Box(
                Modifier.graphicsLayer {
                    val i = e.enter.value
                    val o = e.exit.value
                    if (i == 1f && o == 0f) return@graphicsLayer
                    if (calm) {
                        alpha = i.coerceIn(0f, 1f) * (1f - o)
                        return@graphicsLayer
                    }
                    val d = e.direction
                    translationX = size.width * travel * d * ((1f - i) * 0.9f - o * 0.75f)
                    scaleX = ((0.55f + 0.45f * i) * (1f - 0.7f * o)).coerceAtLeast(0.01f)
                    // Squeezed toward the side it's going to, or coming from.
                    transformOrigin = TransformOrigin(if (o > 0f) (if (d > 0) 0f else 1f) else 0.5f, 0.5f)
                    alpha = (i * 2.2f).coerceIn(0f, 1f) * (1f - o * o)
                },
                contentAlignment = contentAlignment,
            ) { content(e.value) }
        }
    }
}
