@file:Suppress("UNUSED_PARAMETER", "unused")

package android.view

object Surface {
    const val ROTATION_0 = 0
    const val ROTATION_90 = 1
    const val ROTATION_180 = 2
    const val ROTATION_270 = 3
}

class Display { val rotation = Surface.ROTATION_0 }

class View {
    val display: Display? = null
    val parent: Any? = null
}

object WindowManager {
    class LayoutParams {
        var blurBehindRadius = 0

        companion object { const val FLAG_BLUR_BEHIND = 4 }
    }
}

class Window {
    var attributes = WindowManager.LayoutParams()
    fun addFlags(flags: Int) = Unit
}
