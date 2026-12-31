@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

/** How bouncy things move (Settings), from 0 (calm) through 1 (as designed) to 2 (very bouncy). Set by the theme. */
val LocalMotion = compositionLocalOf { 1f }

/** A spring's damping at [motion]: none of the bounce at 0, [damping] itself at 1, much more at 2. */
fun motionDamping(damping: Float, motion: Float): Float = when {
    motion == 1f -> damping
    motion < 1f -> maxOf(1f, damping) + (damping - maxOf(1f, damping)) * motion.coerceAtLeast(0f)
    else -> (damping * (1f - 0.45f * (motion.coerceAtMost(2f) - 1f))).coerceAtLeast(minOf(damping, 0.2f))
}

/** A spring's stiffness at [motion]: a little softer when calm, a little quicker when bouncy, and at 0 all but instant. */
fun motionStiffness(stiffness: Float, motion: Float): Float {
    val m = motion.coerceIn(0f, 2f)
    // All the way down, things are simply there: a spring too stiff to be seen moving.
    if (m < 0.05f) return 10_000f
    return stiffness * if (m < 1f) 0.8f + 0.2f * m else 1f + 0.1f * (m - 1f)
}

/** A spring as bouncy as [motion] says, for code that isn't composable. */
fun <T> springAt(motion: Float, dampingRatio: Float, stiffness: Float, visibilityThreshold: T? = null): SpringSpec<T> =
    spring(motionDamping(dampingRatio, motion), motionStiffness(stiffness, motion), visibilityThreshold)

/** A hand-written spring that follows the motion picked in Settings. For things that move, not for colours or fading. */
@Composable
fun <T> bouncy(dampingRatio: Float, stiffness: Float, visibilityThreshold: T? = null): SpringSpec<T> =
    springAt(LocalMotion.current, dampingRatio, stiffness, visibilityThreshold)

/** The theme's motion at [motion]. Only what moves changes: colours and fading never overshoot. At 1 it's itself. */
fun MotionScheme.at(motion: Float): MotionScheme = if (motion == 1f) this else moved { springAt(motion, it.dampingRatio, it.stiffness, it.visibilityThreshold) }

/** The motion the lyrics keep at 0: without bounce, but still gliding rather than [at] once. */
fun MotionScheme.gliding(): MotionScheme =
    moved { spring(motionDamping(it.dampingRatio, 0f), it.stiffness * 0.8f, it.visibilityThreshold) }

/** The lyrics' own scheme while the theme's is all but instant, else null. */
internal val LocalLyricsScheme = staticCompositionLocalOf<MotionScheme?> { null }

/** Puts the lyrics in [content] on the motion they've always had, whatever the rest of the app does at 0. */
@Composable
fun LyricsMotion(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        motionScheme = LocalLyricsScheme.current ?: MaterialTheme.motionScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
        content = content,
    )
}

private fun MotionScheme.moved(spatial: (SpringSpec<Any?>) -> SpringSpec<Any?>): MotionScheme {
    val base = this
    @Suppress("UNCHECKED_CAST")
    fun <T> FiniteAnimationSpec<T>.changed(): FiniteAnimationSpec<T> =
        if (this is SpringSpec<T>) spatial(this as SpringSpec<Any?>) as SpringSpec<T> else this
    return object : MotionScheme {
        override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = base.defaultSpatialSpec<T>().changed()
        override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = base.fastSpatialSpec<T>().changed()
        override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = base.slowSpatialSpec<T>().changed()
        override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = base.defaultEffectsSpec()
        override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = base.fastEffectsSpec()
        override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = base.slowEffectsSpec()
    }
}
