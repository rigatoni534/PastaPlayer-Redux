package com.rigatoni534.pastaplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** The kinds of little buzz: how long each lasts, and how strong it is next to the others. */
internal enum class Buzz(val millis: Long, val weight: Float) {
    Tap(12, 0.7f),
    Hold(30, 1f),
    Tick(8, 0.45f),
    Beat(18, 0.6f),
}

/** What Settings says about vibration. Set by the theme. */
object HapticPrefs {
    var strength = 0.35f
    var buttons = true
    var longPress = true
    var sliders = true
    var lyrics = false
}

/** Little vibrations under the finger, on phones. On a PC or TV these do nothing. */
class Haptics internal constructor(private val buzz: (Buzz, Float) -> Unit) {
    private fun play(kind: Buzz, wanted: Boolean) {
        val strength = HapticPrefs.strength
        if (wanted && strength > 0f) buzz(kind, strength.coerceAtMost(1f))
    }

    /** A button was pressed. */
    fun tap() = play(Buzz.Tap, HapticPrefs.buttons)

    /** Something was long pressed, or picked up to drag. */
    fun hold() = play(Buzz.Hold, HapticPrefs.longPress)

    /** A slider or a dragged thing passed a step. */
    fun tick() = play(Buzz.Tick, HapticPrefs.sliders)

    /** A beat or a word in the lyrics. */
    fun beat() = play(Buzz.Beat, HapticPrefs.lyrics)
}

@Composable
fun rememberHaptics(): Haptics {
    val buzz = rememberBuzzer()
    return remember(buzz) { Haptics(buzz) }
}
