package com.rigatoni534.pastaplayer.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * While this is there, the app has the whole display: the phone turns on its side, the system's bars
 * are away (swipe from an edge to see them), and the screen stays on. On a PC the window fills the screen.
 */
@Composable
fun WholeScreen() {
    val view = LocalView.current
    DisposableEffect(view) {
        val activity = view.context.activity() ?: return@DisposableEffect onDispose { }
        val bars = WindowCompat.getInsetsController(activity.window, view)
        val before = activity.requestedOrientation
        // Either way up, even if the phone's locked to portrait.
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            bars.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = before
        }
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
