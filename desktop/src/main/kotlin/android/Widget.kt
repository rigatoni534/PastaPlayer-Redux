package android.widget

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import javax.swing.SwingUtilities

/** A few words at the bottom of the window for a moment (drawn by PcToasts). */
class Toast private constructor(val text: String, val long: Boolean) {
    fun show() = SwingUtilities.invokeLater { now = this }

    companion object {
        const val LENGTH_SHORT = 0
        const val LENGTH_LONG = 1

        var now by mutableStateOf<Toast?>(null)

        fun makeText(@Suppress("UNUSED_PARAMETER") context: Context, text: CharSequence, length: Int) = Toast(text.toString(), length == LENGTH_LONG)
    }
}
