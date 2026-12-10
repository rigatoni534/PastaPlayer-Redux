package com.rigatoni534.pastaplayer.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.staticCompositionLocalOf

/** True when Ultra Expressive is on: bouncier motion, bolder colors, shape-morphing keys. */
val LocalUltraExpressive = staticCompositionLocalOf { false }

/** ULTRAEXPRESSIVE (the secret level): everything is far too expressive. */
val LocalUltraMax = staticCompositionLocalOf { false }

/** Barely damped springs: everything wobbles for a long time. */
object UltraMaxMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.22f, stiffness = 300f)
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.2f, stiffness = 700f)
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.25f, stiffness = 120f)
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 900f)
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 1600f)
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 300f)
}

/** Every text style swapped for its emphasized (bolder) version. */
fun Typography.allEmphasized(): Typography = Typography(
    displayLarge = displayLargeEmphasized, displayMedium = displayMediumEmphasized, displaySmall = displaySmallEmphasized,
    headlineLarge = headlineLargeEmphasized, headlineMedium = headlineMediumEmphasized, headlineSmall = headlineSmallEmphasized,
    titleLarge = titleLargeEmphasized, titleMedium = titleMediumEmphasized, titleSmall = titleSmallEmphasized,
    bodyLarge = bodyLargeEmphasized, bodyMedium = bodyMediumEmphasized, bodySmall = bodySmallEmphasized,
    labelLarge = labelLargeEmphasized, labelMedium = labelMediumEmphasized, labelSmall = labelSmallEmphasized,
    displayLargeEmphasized = displayLargeEmphasized, displayMediumEmphasized = displayMediumEmphasized,
    displaySmallEmphasized = displaySmallEmphasized, headlineLargeEmphasized = headlineLargeEmphasized,
    headlineMediumEmphasized = headlineMediumEmphasized, headlineSmallEmphasized = headlineSmallEmphasized,
    titleLargeEmphasized = titleLargeEmphasized, titleMediumEmphasized = titleMediumEmphasized,
    titleSmallEmphasized = titleSmallEmphasized, bodyLargeEmphasized = bodyLargeEmphasized,
    bodyMediumEmphasized = bodyMediumEmphasized, bodySmallEmphasized = bodySmallEmphasized,
    labelLargeEmphasized = labelLargeEmphasized, labelMediumEmphasized = labelMediumEmphasized,
    labelSmallEmphasized = labelSmallEmphasized,
)

/**
 * Ultra Expressive motion: the Material 3 Expressive springs, but with much less damping, so
 * movement overshoots and wobbles. Fades (effects) stay smooth so nothing flickers.
 */
object UltraMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.45f, stiffness = 420f)
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.4f, stiffness = 1100f)
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.5f, stiffness = 170f)
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 900f)
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 1600f)
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 300f)
}
