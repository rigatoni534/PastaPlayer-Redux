package com.rigatoni534.pastaplayer.ui

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions

/**
 * Takes the title bar off a window, and nothing else: Windows still draws its shadow and its round
 * corners, resizes it by its edges, and snaps it to the sides of the screen.
 *
 * Windows 10 has no round corners, and a frame that would show around ours. There the window is
 * [bare]: it starts out with nothing of Windows' at all, and only gets back what makes it snap,
 * resize and animate like any other.
 */
internal class WindowsFrame private constructor(private val window: Pointer, private val bare: Boolean) {
    @Suppress("FunctionName")
    private interface User32 : StdCallLibrary {
        fun SetWindowLongPtrW(window: Pointer, what: Int, proc: Proc): Pointer?
        fun SetWindowLongPtrW(window: Pointer, what: Int, value: Pointer): Pointer?
        fun GetWindowLongPtrW(window: Pointer, what: Int): Pointer?
        fun CallWindowProcW(proc: Pointer?, window: Pointer, message: Int, w: Pointer?, l: Pointer?): Pointer?
        fun SendMessageW(window: Pointer, message: Int, w: Pointer?, l: Pointer?): Pointer?
        fun PostMessageW(window: Pointer, message: Int, w: Pointer?, l: Pointer?): Boolean
        fun SetWindowPos(window: Pointer, after: Pointer?, x: Int, y: Int, width: Int, height: Int, flags: Int): Boolean
        fun GetSystemMetricsForDpi(what: Int, dpi: Int): Int
        fun GetDpiForWindow(window: Pointer): Int
        fun IsZoomed(window: Pointer): Boolean
        fun GetCapture(): Pointer?
        fun ReleaseCapture(): Boolean
        fun GetCursorPos(point: IntArray): Boolean
        fun MonitorFromWindow(window: Pointer, otherwise: Int): Pointer?
        fun GetMonitorInfoW(monitor: Pointer?, info: IntArray): Boolean
    }

    @Suppress("FunctionName")
    private interface Dwm : StdCallLibrary {
        fun DwmSetWindowAttribute(window: Pointer, what: Int, value: IntArray, size: Int): Int
    }

    private fun interface Proc : StdCallLibrary.StdCallCallback {
        fun callback(window: Pointer, message: Int, w: Pointer?, l: Pointer?): Pointer?
    }

    private var before: Pointer? = null

    /** Held on to for as long as the window is: Windows calls it, but doesn't count as using it. */
    private val proc = Proc { w, message, wParam, lParam ->
        when (message) {
            // All of it is ours.
            NC_CALC_SIZE if bare && wParam != null -> null
            NC_PAINT if bare -> null
            NC_ACTIVATE if bare -> user.CallWindowProcW(before, w, message, wParam, Pointer(-1))
            MOVING if bare && lParam != null -> {
                val said = user.CallWindowProcW(before, w, message, wParam, lParam)
                if (user.IsZoomed(w) && hasTitle()) fitScreen(lParam)
                said
            }
            NC_CALC_SIZE if wParam != null && lParam != null && hasTitle() -> {
                // The rectangle's second number: where the window's inside starts, from the top.
                val top = lParam.getInt(4)
                val said = user.CallWindowProcW(before, w, message, wParam, lParam)
                // Maximized, a window is a little bigger than the screen on every side.
                lParam.setInt(4, if (user.IsZoomed(w)) top + edge() else top)
                said
            }
            GRAB -> {
                grab(wParam)
                null
            }
            else -> user.CallWindowProcW(before, w, message, wParam, lParam)
        }
    }

    /** Not in full screen. */
    private fun hasTitle() = Pointer.nativeValue(user.GetWindowLongPtrW(window, STYLE)) and CAPTION == CAPTION

    /** Maximized, a window is a little bigger than the screen, to put its frame out of sight. This one has none. [place] is a WINDOWPOS. */
    private fun fitScreen(place: Pointer) {
        // Only when it's getting a size.
        if (place.getInt(32) and KEEP_SIZE != 0) return
        // Its size, the screen, and the screen without the taskbar: left, top, right, bottom.
        val info = IntArray(10).also { it[0] = 40 }
        if (!user.GetMonitorInfoW(user.MonitorFromWindow(window, NEAREST), info)) return
        val whole = info[5] == info[1] && info[6] == info[2] && info[7] == info[3] && info[8] == info[4]
        place.setInt(16, info[5])
        place.setInt(20, info[6])
        place.setInt(24, info[7] - info[5])
        // A taskbar that hides itself needs a sliver to come back from.
        place.setInt(28, info[8] - info[6] - if (whole) 1 else 0)
    }

    private fun edge(): Int {
        val dpi = user.GetDpiForWindow(window)
        return user.GetSystemMetricsForDpi(SIZE_FRAME, dpi) + user.GetSystemMetricsForDpi(PADDED_BORDER, dpi)
    }

    /** Hands the mouse to Windows, as if it had been pressed on the title bar (or an edge) there used to be. */
    private fun grab(part: Pointer?) {
        val held = user.GetCapture()
        user.ReleaseCapture()
        val at = IntArray(2).also(user::GetCursorPos)
        user.SendMessageW(window, NC_LEFT_DOWN, part, Pointer(((at[1] and 0xFFFF).toLong() shl 16) or (at[0] and 0xFFFF).toLong()))
        // It's been let go of by now, which only Windows knows.
        if (held != null) user.PostMessageW(held, LEFT_UP, null, Pointer(-1))
    }

    /** Windows moves (or resizes) the window until the mouse is let go of. */
    fun drag(part: Int = TITLE) {
        user.PostMessageW(window, GRAB, Pointer(part.toLong()), null)
    }

    private fun install() {
        before = user.SetWindowLongPtrW(window, PROC, proc)
        if (bare) user.SetWindowLongPtrW(window, STYLE, Pointer(Pointer.nativeValue(user.GetWindowLongPtrW(window, STYLE)) or LIKE_ANY_OTHER))
        // Only Windows 11 knows this one.
        else runCatching { Native.load("dwmapi", Dwm::class.java).DwmSetWindowAttribute(window, CORNERS, intArrayOf(ROUND), 4) }
        // Twice: Java measures the window's borders as they were before each.
        repeat(2) { user.SetWindowPos(window, null, 0, 0, 0, 0, KEEP_SIZE or KEEP_PLACE or KEEP_ORDER or KEEP_FOCUS or FRAME_CHANGED) }
    }

    companion object {
        const val TITLE = 2
        const val LEFT = 10
        const val RIGHT = 11
        const val TOP = 12
        const val TOP_LEFT = 13
        const val TOP_RIGHT = 14
        const val BOTTOM = 15
        const val BOTTOM_LEFT = 16
        const val BOTTOM_RIGHT = 17

        private const val PROC = -4
        private const val STYLE = -16
        private const val CAPTION = 0x00C00000L
        // Caption, edges to resize by, menu, minimize and maximize.
        private const val LIKE_ANY_OTHER = 0x00CF0000L
        private const val CORNERS = 33
        private const val ROUND = 2
        private const val NEAREST = 2
        private const val MOVING = 0x46
        private const val NC_PAINT = 0x85
        private const val NC_ACTIVATE = 0x86
        private const val NC_CALC_SIZE = 0x83
        private const val NC_LEFT_DOWN = 0xA1
        private const val LEFT_UP = 0x202
        private const val GRAB = 0x8000 + 0x534
        private const val SIZE_FRAME = 33
        private const val PADDED_BORDER = 92
        private const val KEEP_SIZE = 0x1
        private const val KEEP_PLACE = 0x2
        private const val KEEP_ORDER = 0x4
        private const val KEEP_FOCUS = 0x10
        private const val FRAME_CHANGED = 0x20

        private val user: User32 by lazy { Native.load("user32", User32::class.java, W32APIOptions.DEFAULT_OPTIONS) }

        /** Takes the title bar off [handle]'s window, or leaves it be (null) if that doesn't work out. */
        fun of(handle: Long, bare: Boolean): WindowsFrame? = runCatching { WindowsFrame(Pointer(handle), bare).also { it.install() } }
            .onFailure { System.err.println("The window keeps its title bar: $it") }.getOrNull()
    }
}
