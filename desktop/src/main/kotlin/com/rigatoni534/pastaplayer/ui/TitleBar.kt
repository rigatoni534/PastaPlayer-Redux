package com.rigatoni534.pastaplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import java.awt.Cursor

/** The top of the window, where the app draws its own title bar (on Windows). */
object TitleBar {
    private var window: ComposeWindow? = null
    private var state by mutableStateOf<WindowState?>(null)
    private var frame: WindowsFrame? = null
    internal var close: () -> Unit = {}
    internal var hide: () -> Unit = {}

    /** Whether the window has to round its own corners. Windows 11 does it, and shows a shadow with it. */
    val roundsItself: Boolean = System.getProperty("os.name") == "Windows 10" || System.getProperty("pastaplayer.titlebar") == "round"

    internal val round: Boolean get() = roundsItself && state?.placement == WindowPlacement.Floating && !MainWindow.full

    internal val on: Boolean get() = state != null && !MainWindow.full
    internal val maximized: Boolean get() = state?.placement == WindowPlacement.Maximized

    /** How tall it is; 0 when there isn't one. */
    val height: Dp get() = if (on) 52.dp else 0.dp

    /** The room its buttons take on the right. */
    val buttons: Dp get() = if (on) 146.dp else 0.dp

    /** Takes over from the title bar of [window], where that's possible. [hide] puts it in the tray. */
    fun takeOver(window: ComposeWindow, state: WindowState, close: () -> Unit, hide: () -> Unit) {
        this.window = window
        this.close = close
        this.hide = hide
        if (System.getProperty("os.name").startsWith("Windows")) frame = WindowsFrame.of(window.windowHandle, roundsItself)
        if (frame != null || roundsItself || System.getProperty("pastaplayer.titlebar") != null) this.state = state
    }

    /** Makes the window fill the screen, or go back. False if that's not up to us. */
    internal fun fill(on: Boolean): Boolean = frame?.fill(on) == true

    /**
     * Whether Shift is held, going by what the window heard of it ([said]) and what Windows says: Shift let go of while
     * the window was away still counts as held here, and closing would put it back in the tray.
     */
    internal fun shift(said: Boolean): Boolean = said && (frame == null || WindowsFrame.shiftHeld() != false)

    internal fun minimize() {
        window?.isMinimized = true
    }

    internal fun toggleMaximized() {
        state?.let { it.placement = if (maximized) WindowPlacement.Floating else WindowPlacement.Maximized }
    }

    internal fun drag(part: Int = WindowsFrame.TITLE) {
        frame?.drag(part)
    }
}

/**
 * Dragging what's empty here moves the window, just as far down as the title bar goes; or, with
 * [everywhere], dragging anything here (clicks still go to the buttons).
 */
fun Modifier.movesWindow(everywhere: Boolean = false): Modifier = pointerInput(everywhere) {
    var last = 0L
    awaitEachGesture {
        // Buttons and the like have already taken theirs.
        val down = awaitFirstDown(requireUnconsumed = !everywhere)
        val button = down.isConsumed
        if (!TitleBar.on || !currentEvent.buttons.isPrimaryPressed || (!everywhere && down.position.y > TitleBar.height.toPx())) return@awaitEachGesture
        // Not for the page under this too.
        down.consume()
        if (!button && down.uptimeMillis - last < viewConfiguration.doubleTapTimeoutMillis) {
            last = 0
            TitleBar.toggleMaximized()
            // The window's just moved under the mouse. To the page that looks like it's being dragged, until the button's let go.
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
            return@awaitEachGesture
        }
        last = if (button) 0 else down.uptimeMillis
        while (true) {
            // Before the page under it gets to scroll by it.
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed || change.isConsumed) break
            if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop / 3) {
                change.consume()
                last = 0
                TitleBar.drag()
                break
            }
        }
    }
}

/** Minimize, maximize and close, in the top right corner. Shift turns closing into going to the tray. */
@Composable
fun WindowButtons(modifier: Modifier = Modifier) {
    if (!TitleBar.on) return
    val c = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier.align(Alignment.TopEnd).height(TitleBar.height).padding(end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            WindowButton("Minimize", c.onSurface.copy(alpha = 0.1f), c.onSurface, TitleBar::minimize) { color, s ->
                drawLine(color, Offset(center.x - s, center.y), Offset(center.x + s, center.y), 1.9.dp.toPx(), StrokeCap.Round)
            }
            val full = TitleBar.maximized
            WindowButton(if (full) "Restore" else "Maximize", c.onSurface.copy(alpha = 0.1f), c.onSurface, TitleBar::toggleMaximized) { color, s ->
                val line = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round)
                val round = CornerRadius(2.5.dp.toPx())
                if (full) {
                    // Two windows, one behind the other.
                    val off = 3.5.dp.toPx()
                    drawRoundRect(color, Offset(center.x - s, center.y - s + off), Size(2 * s - off, 2 * s - off), round, style = line)
                    drawLine(color, Offset(center.x - s + off * 1.6f, center.y - s), Offset(center.x + s - off / 2, center.y - s), line.width, StrokeCap.Round)
                    drawLine(color, Offset(center.x + s, center.y - s + off / 2), Offset(center.x + s, center.y + s - off * 1.6f), line.width, StrokeCap.Round)
                } else drawRoundRect(color, Offset(center.x - s, center.y - s), Size(2 * s, 2 * s), round, style = line)
            }
            val keys = LocalWindowInfo.current
            // Looked at again when the window comes back.
            val tray = remember(keys.keyboardModifiers, keys.isWindowFocused) { TitleBar.shift(keys.keyboardModifiers.isShiftPressed) }
            WindowButton(
                if (tray) "Hide in the tray" else "Close", if (tray) c.primary else Color(0xFFC42B1C), if (tray) c.onPrimary else Color.White,
                { if (TitleBar.shift(keys.keyboardModifiers.isShiftPressed)) TitleBar.hide() else TitleBar.close() },
            ) { color, s ->
                val line = 1.9.dp.toPx()
                if (tray) {
                    // Down into a tray.
                    drawLine(color, center - Offset(0f, s), center + Offset(0f, s * 0.35f), line, StrokeCap.Round)
                    drawLine(color, center + Offset(-s * 0.55f, -s * 0.2f), center + Offset(0f, s * 0.35f), line, StrokeCap.Round)
                    drawLine(color, center + Offset(s * 0.55f, -s * 0.2f), center + Offset(0f, s * 0.35f), line, StrokeCap.Round)
                    drawLine(color, center + Offset(-s, s), center + Offset(s, s), line, StrokeCap.Round)
                } else {
                    drawLine(color, center - Offset(s, s), center + Offset(s, s), line, StrokeCap.Round)
                    drawLine(color, center + Offset(s, -s), center + Offset(-s, s), line, StrokeCap.Round)
                }
            }
        }
    }
}

/** The window's edges, to resize it by: all of them, or only the top where Windows does the rest. */
@Composable
internal fun WindowEdges() {
    if (!TitleBar.on || TitleBar.maximized) return
    Box(Modifier.fillMaxSize()) {
        val sideways = PointerIcon(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR))
        val upright = PointerIcon(Cursor.getPredefinedCursor(Cursor.N_RESIZE_CURSOR))
        if (TitleBar.roundsItself) {
            Edge(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(EdgeWidth), sideways, WindowsFrame.TOP_LEFT, WindowsFrame.LEFT, WindowsFrame.BOTTOM_LEFT)
            Edge(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(EdgeWidth), sideways, WindowsFrame.TOP_RIGHT, WindowsFrame.RIGHT, WindowsFrame.BOTTOM_RIGHT)
            Edge(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(EdgeWidth), upright, WindowsFrame.BOTTOM_LEFT, WindowsFrame.BOTTOM, WindowsFrame.BOTTOM_RIGHT)
        }
        Edge(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(EdgeWidth), upright, WindowsFrame.TOP_LEFT, WindowsFrame.TOP, WindowsFrame.TOP_RIGHT)
    }
}

private val EdgeWidth = 4.dp

/** One edge; grabbing it near an end takes the corner there. */
@Composable
private fun Edge(modifier: Modifier, icon: PointerIcon, first: Int, middle: Int, last: Int) = Box(
    modifier.pointerHoverIcon(icon).pointerInput(first, middle, last) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            val along = if (size.width > size.height) down.position.x else down.position.y
            val corner = 16.dp.toPx()
            TitleBar.drag(if (along < corner) first else if (along > maxOf(size.width, size.height) - corner) last else middle)
        }
    },
)

/** Cuts the window's corners round, with a thin line around it to tell it from what's behind. */
@Composable
internal fun Modifier.roundWindow(): Modifier {
    if (!TitleBar.round) return this
    val line = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    return drawWithCache {
        val r = 12.dp.toPx()
        val all = Path().apply { addRect(Rect(Offset.Zero, size)) }
        val kept = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(r))) }
        val corners = Path.combine(PathOperation.Difference, all, kept)
        onDrawWithContent {
            drawContent()
            drawRoundRect(line, Offset(0.5f, 0.5f), Size(size.width - 1f, size.height - 1f), CornerRadius(r - 0.5f), style = Stroke(1f))
            drawPath(corners, Color.Black, blendMode = BlendMode.Clear)
        }
    }
}

@Composable
private fun WindowButton(name: String, under: Color, lit: Color, onClick: () -> Unit, icon: DrawScope.(Color, Float) -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val over by touch.collectIsHoveredAsState()
    val pressed by touch.collectIsPressedAsState()
    val color = if (over) lit else MaterialTheme.colorScheme.onSurface
    Box(
        Modifier
            // As big as the app's own round buttons, which they're next to on the player.
            .size(40.dp)
            .clip(CircleShape)
            .background(if (!over) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f) else if (pressed) under.copy(alpha = under.alpha * 0.7f) else under)
            .hoverable(touch)
            // Not something to reach with the keyboard: Windows has its own keys for these.
            .focusProperties { canFocus = false }
            .clickable(touch, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { Canvas(Modifier.size(24.dp)) { icon(color, 6.5.dp.toPx()) } }
}
