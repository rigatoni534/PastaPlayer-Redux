package com.rigatoni534.pastaplayer.ui.theme

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay

/** How long after a song change the colours wait, so the cover and the titles can move first. */
const val ColorsAfterMs = 420L

/**
 * [target], blended into from the colours before it.
 *
 * A new colour scheme rebuilds everything that's drawn with it. Doing that on every frame (as a
 * normal colour animation does) is what makes phones stutter, so this goes over in just a few
 * steps, too close together to see.
 */
@Composable
fun blendInto(target: ColorScheme): ColorScheme {
    var shown by remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        val from = shown
        if (from === target) return@LaunchedEffect
        for (step in 1 until Steps) {
            shown = blend(from, target, step / Steps.toFloat())
            delay(StepMs)
        }
        shown = target
    }
    return shown
}

/** [target], reached in the same few steps as the colours, so corners and colours change over in one move. */
@Composable
fun flowInto(target: Float): Float {
    var shown by remember { mutableFloatStateOf(target) }
    LaunchedEffect(target) {
        val from = shown
        if (from == target) return@LaunchedEffect
        for (step in 1 until Steps) {
            shown = from + (target - from) * step / Steps
            delay(StepMs)
        }
        shown = target
    }
    return shown
}

/** [seed], but a change from one song's colour to the next only comes through once things have stopped moving. */
@Composable
fun afterSongChange(seed: Color?): Color? {
    var settled by remember { mutableStateOf(seed) }
    LaunchedEffect(seed) {
        if (settled != null && seed != settled) delay(ColorsAfterMs)
        settled = seed
    }
    return settled
}

private const val Steps = 4
private const val StepMs = 48L

private fun blend(a: ColorScheme, b: ColorScheme, t: Float): ColorScheme {
    fun mix(x: Color, y: Color) = if (x == y) y else androidx.compose.ui.graphics.lerp(x, y, t)
    return b.copy(
        background = mix(a.background, b.background),
        error = mix(a.error, b.error),
        errorContainer = mix(a.errorContainer, b.errorContainer),
        inverseOnSurface = mix(a.inverseOnSurface, b.inverseOnSurface),
        inversePrimary = mix(a.inversePrimary, b.inversePrimary),
        inverseSurface = mix(a.inverseSurface, b.inverseSurface),
        onBackground = mix(a.onBackground, b.onBackground),
        onError = mix(a.onError, b.onError),
        onErrorContainer = mix(a.onErrorContainer, b.onErrorContainer),
        onPrimary = mix(a.onPrimary, b.onPrimary),
        onPrimaryContainer = mix(a.onPrimaryContainer, b.onPrimaryContainer),
        onPrimaryFixed = mix(a.onPrimaryFixed, b.onPrimaryFixed),
        onPrimaryFixedVariant = mix(a.onPrimaryFixedVariant, b.onPrimaryFixedVariant),
        onSecondary = mix(a.onSecondary, b.onSecondary),
        onSecondaryContainer = mix(a.onSecondaryContainer, b.onSecondaryContainer),
        onSecondaryFixed = mix(a.onSecondaryFixed, b.onSecondaryFixed),
        onSecondaryFixedVariant = mix(a.onSecondaryFixedVariant, b.onSecondaryFixedVariant),
        onSurface = mix(a.onSurface, b.onSurface),
        onSurfaceVariant = mix(a.onSurfaceVariant, b.onSurfaceVariant),
        onTertiary = mix(a.onTertiary, b.onTertiary),
        onTertiaryContainer = mix(a.onTertiaryContainer, b.onTertiaryContainer),
        onTertiaryFixed = mix(a.onTertiaryFixed, b.onTertiaryFixed),
        onTertiaryFixedVariant = mix(a.onTertiaryFixedVariant, b.onTertiaryFixedVariant),
        outline = mix(a.outline, b.outline),
        outlineVariant = mix(a.outlineVariant, b.outlineVariant),
        primary = mix(a.primary, b.primary),
        primaryContainer = mix(a.primaryContainer, b.primaryContainer),
        primaryFixed = mix(a.primaryFixed, b.primaryFixed),
        primaryFixedDim = mix(a.primaryFixedDim, b.primaryFixedDim),
        scrim = mix(a.scrim, b.scrim),
        secondary = mix(a.secondary, b.secondary),
        secondaryContainer = mix(a.secondaryContainer, b.secondaryContainer),
        secondaryFixed = mix(a.secondaryFixed, b.secondaryFixed),
        secondaryFixedDim = mix(a.secondaryFixedDim, b.secondaryFixedDim),
        surface = mix(a.surface, b.surface),
        surfaceBright = mix(a.surfaceBright, b.surfaceBright),
        surfaceContainer = mix(a.surfaceContainer, b.surfaceContainer),
        surfaceContainerHigh = mix(a.surfaceContainerHigh, b.surfaceContainerHigh),
        surfaceContainerHighest = mix(a.surfaceContainerHighest, b.surfaceContainerHighest),
        surfaceContainerLow = mix(a.surfaceContainerLow, b.surfaceContainerLow),
        surfaceContainerLowest = mix(a.surfaceContainerLowest, b.surfaceContainerLowest),
        surfaceDim = mix(a.surfaceDim, b.surfaceDim),
        surfaceTint = mix(a.surfaceTint, b.surfaceTint),
        surfaceVariant = mix(a.surfaceVariant, b.surfaceVariant),
        tertiary = mix(a.tertiary, b.tertiary),
        tertiaryContainer = mix(a.tertiaryContainer, b.tertiaryContainer),
        tertiaryFixed = mix(a.tertiaryFixed, b.tertiaryFixed),
        tertiaryFixedDim = mix(a.tertiaryFixedDim, b.tertiaryFixedDim),
    )
}
