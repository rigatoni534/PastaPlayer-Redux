package androidx.compose.ui.window

import android.view.Window

/** On Android a dialog is its own window. Here it's part of the app's. */
interface DialogWindowProvider { val window: Window }
