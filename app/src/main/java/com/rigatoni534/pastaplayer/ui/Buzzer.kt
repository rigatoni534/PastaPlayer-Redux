package com.rigatoni534.pastaplayer.ui

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import com.rigatoni534.pastaplayer.Device
import kotlin.math.roundToInt

private class Buzzer(private val view: View) : (Buzz, Float) -> Unit {
    @Suppress("DEPRECATION")
    private val vibrator: Vibrator? = (
        if (Build.VERSION.SDK_INT >= 31) view.context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else view.context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        )?.takeIf { it.hasVibrator() }
    private var ticked = 0L

    override fun invoke(kind: Buzz, strength: Float) {
        // A slider dragged quickly would otherwise buzz without a break.
        if (kind == Buzz.Tick) {
            val now = SystemClock.uptimeMillis()
            if (now - ticked < 40) return
            ticked = now
        }
        val v = vibrator ?: return
        if (v.hasAmplitudeControl()) {
            val effect = VibrationEffect.createOneShot(kind.millis, (strength * kind.weight * 255).roundToInt().coerceIn(1, 255))
            // As touch feedback, so the phone's own setting for that is respected.
            if (Build.VERSION.SDK_INT >= 33) v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
            else v.vibrate(effect)
        } else {
            // No say over how strong: the phone's own feel for it.
            view.performHapticFeedback(
                when (kind) {
                    Buzz.Hold -> HapticFeedbackConstants.LONG_PRESS
                    Buzz.Tick -> HapticFeedbackConstants.CLOCK_TICK
                    Buzz.Tap, Buzz.Beat -> HapticFeedbackConstants.KEYBOARD_TAP
                },
            )
        }
    }
}

private val None: (Buzz, Float) -> Unit = { _, _ -> }

@Composable
internal fun rememberBuzzer(): (Buzz, Float) -> Unit {
    val view = LocalView.current
    return remember(view) { if (Device.isTv) None else Buzzer(view) }
}
