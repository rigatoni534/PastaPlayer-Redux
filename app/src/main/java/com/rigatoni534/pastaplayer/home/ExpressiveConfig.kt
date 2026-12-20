package com.rigatoni534.pastaplayer.home

import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.graphics.shapes.toPath
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** How the Expressive shapes move. */
enum class ShapeMotion(val id: String) {
    /** Drift around and bump off the edges and each other (Home's background). */
    Float("float"),
    /** Gravity pulls them down and they bounce up off the floor. */
    Bounce("bounce"),
    /** Each one spins at its own pace while it drifts. */
    Spin("spin"),
    /** They wake up as you type: every key press nudges them. */
    React("react"),
}

/** The shapes the Expressive backgrounds use, in the same order as the drawing code's list. */
object ShapeCatalog {
    val names = listOf(
        "Cookie", "Clover", "Sunny", "Soft burst", "Flower", "Hex cookie",
        "Pentagon", "Puffy", "Square cookie", "Gem", "Big clover", "Burst",
    )
    val size get() = names.size
    const val All = (1 shl 12) - 1
}

/** A nudge for the React style: where it was (in the window). Pastaboard pulses it on key presses. */
object ShapeReact {
    /** Goes up by one on every key press. */
    var count by mutableIntStateOf(0)
        private set
    var rootX = 0f
        private set
    var rootY = 0f
        private set

    fun pulse(x: Float, y: Float) {
        rootX = x
        rootY = y
        count++
    }
}

/**
 * How one Expressive background is tuned. Each style keeps its own, so Bounce can be slow and
 * jiggly while React is fast and stiff.
 */
data class ExpressiveConfig(
    /** How jelly-like the shapes are: 0 = rigid, 1 = the usual, 2 = very wobbly. */
    val jelly: Float = 1f,
    /** How many shapes (1-24). */
    val count: Int = 9,
    /** Multiplies how fast everything moves. */
    val speed: Float = 1f,
    /** Multiplies how big the shapes are. */
    val size: Float = 1f,
    /** How solid the shapes look. */
    val opacity: Float = 1f,
    /** Bounce: bounciness. Spin: spin pace. React: how hard they react. (Float has none.) */
    val extra: Float = 1f,
    /** Which shapes are on: bit i is shape i of [ShapeCatalog]. */
    val shapes: Int = ShapeCatalog.All,
) {
    /** Indices of the shapes that are switched on (all of them if somehow none are). */
    fun enabledShapes(): List<Int> =
        (0 until ShapeCatalog.size).filter { shapes and (1 shl it) != 0 }.ifEmpty { (0 until ShapeCatalog.size).toList() }

    fun isOn(index: Int) = shapes and (1 shl index) != 0

    /** Flips shape [index], but never turns the last one off. */
    fun toggled(index: Int): ExpressiveConfig {
        val next = shapes xor (1 shl index)
        return if (next and ShapeCatalog.All == 0) this else copy(shapes = next and ShapeCatalog.All)
    }

    fun encode(): String = "$jelly,$count,$speed,$size,$opacity,$extra,$shapes"

    companion object {
        /** Home's background: 7 big and 4 small shapes. */
        val Home = ExpressiveConfig(count = 11)

        val JellyRange = 0f..2f
        const val MinCount = 1
        const val MaxCount = 24
        val SpeedRange = 0.2f..3f
        val SizeRange = 0.5f..1.6f
        val OpacityRange = 0.2f..1.5f

        /** The range of [extra] for each style, and what it's called. */
        fun extraRange(motion: ShapeMotion): ClosedFloatingPointRange<Float>? = when (motion) {
            ShapeMotion.Float -> null
            ShapeMotion.Bounce -> 0.3f..1.8f
            ShapeMotion.Spin -> 0.2f..3f
            ShapeMotion.React -> 0.3f..2f
        }

        fun extraLabel(motion: ShapeMotion): String? = when (motion) {
            ShapeMotion.Float -> null
            ShapeMotion.Bounce -> "Bounciness"
            ShapeMotion.Spin -> "Spin pace"
            ShapeMotion.React -> "Reaction"
        }

        fun decode(text: String?): ExpressiveConfig {
            val p = text?.split(',') ?: return ExpressiveConfig()
            val d = ExpressiveConfig()
            fun f(i: Int, def: Float, r: ClosedFloatingPointRange<Float>) = p.getOrNull(i)?.toFloatOrNull()?.coerceIn(r) ?: def
            val mask = (p.getOrNull(6)?.toIntOrNull() ?: ShapeCatalog.All) and ShapeCatalog.All
            return ExpressiveConfig(
                jelly = f(0, d.jelly, JellyRange),
                count = (p.getOrNull(1)?.toIntOrNull() ?: d.count).coerceIn(MinCount, MaxCount),
                speed = f(2, d.speed, SpeedRange),
                size = f(3, d.size, SizeRange),
                opacity = f(4, d.opacity, OpacityRange),
                extra = f(5, d.extra, 0.2f..3f),
                shapes = if (mask == 0) ShapeCatalog.All else mask,
            )
        }
    }
}
