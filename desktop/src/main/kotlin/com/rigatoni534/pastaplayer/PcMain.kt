package com.rigatoni534.pastaplayer

import kotlinx.coroutines.flow.filterNotNull
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import android.content.Context
import android.widget.Toast
import androidx.activity.PcBack
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import com.rigatoni534.pastaplayer.library.LibrarySearch
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.music.setUpCovers
import com.rigatoni534.pastaplayer.playback.Volume
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.sync.Sync
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsRepository
import com.rigatoni534.pastaplayer.ui.Beat
import com.rigatoni534.pastaplayer.ui.MainWindow
import com.rigatoni534.pastaplayer.ui.TitleBar
import com.rigatoni534.pastaplayer.ui.WindowEdges
import com.rigatoni534.pastaplayer.ui.roundWindow
import com.rigatoni534.pastaplayer.ui.theme.FlexBody
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.awt.AWTEvent
import java.awt.Desktop
import java.awt.Dimension
import java.awt.EventQueue
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.desktop.AppReopenedListener
import java.awt.event.AWTEventListener
import java.awt.event.MouseEvent
import kotlin.math.roundToInt

/** The PC version: the phone app's screens in a 16:9 window. */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    if (PcFiles.mac) {
        System.setProperty("apple.awt.application.name", "PastaPlayer")
        System.setProperty("apple.awt.application.appearance", "system")
        System.setProperty("apple.laf.useScreenMenuBar", "true")
    }
    Native.settle()
    if (OnlyOne.isOpen()) return
    setUpCovers()
    val app = Context.app
    // Read before the window opens, so it opens in the right colours.
    val first = runBlocking { SettingsRepository.current(app) }
    MusicLibrary.refresh(app)
    com.rigatoni534.pastaplayer.stats.ListeningStats.wake()
    PlayerController.connect(app)
    // For as long as the app is open, in the tray too.
    EventQueue.invokeLater { Sync.hold(app, "app") }
    application {
        PcFiles.quit = ::exitApplication
        val window = remember { WindowMemory.load() }
        LaunchedEffect(window) { snapshotFlow { Triple(window.size, window.position, window.placement) }.collectLatest { delay(500); WindowMemory.save(window) } }
        val scope = rememberCoroutineScope()
        val settings by remember { SettingsRepository.flow(app) }.collectAsState(first)
        // Shift and the close button put the window in the tray, with the music still going.
        var shown by remember { mutableStateOf(true) }
        val mini = remember { MiniPlayerState() }
        val notice = remember { NoticeState() }
        val openApp = {
            mini.close()
            notice.close()
            shown = true
            window.isMinimized = false
            MainWindow.comeForward()
        }
        if (hasTray) {
            PcTray(away = !shown, onMini = mini::toggle, onOpen = openApp, onQuit = ::exitApplication)
            MiniPlayerWindow(mini, settings, onOpenApp = openApp, onQuit = ::exitApplication)
        }
        NoticeWindow(notice, settings, onOpenApp = openApp)
        Window(
            onCloseRequest = ::exitApplication, state = window, visible = shown, title = "PastaPlayer", icon = appIcon(),
            decoration = if (TitleBar.roundsItself) WindowDecoration.Undecorated(resizerThickness = 0.dp) else WindowDecoration.SystemDefault,
            transparent = TitleBar.roundsItself, onKeyEvent = { shortcut(it) },
        ) {
            // Nothing needs to move in a window that's put away.
            LaunchedEffect(window.isMinimized, shown, mini.open, notice.open) { Beat.seen = shown && !window.isMinimized || mini.open || notice.open }
            // The card for a new song goes to whichever screen this window was last seen on.
            DisposableEffect(Unit) {
                val w = this@Window.window
                fun note() {
                    if (w.isShowing && w.extendedState and java.awt.Frame.ICONIFIED == 0 && w.x > -30000) notice.screen = w.graphicsConfiguration
                }
                val moves = object : java.awt.event.ComponentAdapter() {
                    override fun componentShown(e: java.awt.event.ComponentEvent) = note()
                    override fun componentMoved(e: java.awt.event.ComponentEvent) = note()
                    override fun componentResized(e: java.awt.event.ComponentEvent) = note()
                }
                w.addComponentListener(moves)
                note()
                onDispose { w.removeComponentListener(moves) }
            }
            // Settings → Player → Say what's playing.
            LaunchedEffect(settings.songNotices) {
                if (!settings.songNotices) return@LaunchedEffect
                var told: String? = null
                snapshotFlow { PlayerController.current?.takeIf { PlayerController.isPlaying } }.filterNotNull().collectLatest { song ->
                    if (song.mediaId == told) return@collectLatest
                    // Not for songs that are only being skipped past.
                    delay(900)
                    told = song.mediaId
                    if (this@Window.window.isFocused && shown && !window.isMinimized) return@collectLatest
                    notice.show(song)
                }
            }
            LaunchedEffect(shown) {
                if (shown) this@Window.window.toFront()
            }
            LaunchedEffect(window.placement) {
                // Java makes a window solid for full screen, and leaves it so.
                val w = this@Window.window
                if (!TitleBar.roundsItself || window.placement == WindowPlacement.Fullscreen) return@LaunchedEffect
                while (w.graphicsConfiguration?.device?.fullScreenWindow != null) delay(30)
                if (w.background?.alpha != 0) w.background = java.awt.Color(0, 0, 0, 0)
            }
            LaunchedEffect(Unit) {
                MainWindow.state = window
                this@Window.window.minimumSize = Dimension(420, 560)
                TitleBar.takeOver(this@Window.window, window, close = ::exitApplication, hide = { if (hasTray) shown = false else window.isMinimized = true })
                MainWindow.comeForward = {
                    EventQueue.invokeLater {
                        val w = this@Window.window
                        if (PcFiles.mac) {
                            runCatching { if (Desktop.isDesktopSupported()) Desktop.getDesktop().requestForeground(true) }
                            w.toFront()
                        } else {
                            // Windows only lets another app's window come forward like this.
                            w.isAlwaysOnTop = true
                            w.toFront()
                            w.isAlwaysOnTop = false
                        }
                    }
                }
                if (PcFiles.mac && Desktop.isDesktopSupported()) {
                    runCatching {
                        Desktop.getDesktop().addAppEventListener(AppReopenedListener { EventQueue.invokeLater { openApp() } })
                    }
                }
                OnlyOne.onAgain = { EventQueue.invokeLater { openApp() } }
                // The mouse's back button.
                Toolkit.getDefaultToolkit().addAWTEventListener(MouseBack, AWTEvent.MOUSE_EVENT_MASK)
            }
            PcApp(settings) { change -> scope.launch { SettingsRepository.update(app, change) } }
        }
    }
}

/** Everything in the window. */
@Composable
fun PcApp(settings: AppSettings, change: ((AppSettings) -> AppSettings) -> Unit) {
    // On a big screen everything grows a little, instead of leaving most of it empty.
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    val grow = (minOf(window.width / 1400f, window.height / 780f) / density.density).coerceIn(1f, 2f)
    CompositionLocalProvider(LocalDensity provides Density(density.density * grow, density.fontScale)) {
        Box(Modifier.fillMaxSize().roundWindow()) {
            PastaPlayerApp(settings, change)
            WindowEdges()
            PcToasts(Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** Android's little messages, drawn like Android does. */
@Composable
private fun PcToasts(modifier: Modifier) {
    val toast = Toast.now
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(if (toast.long) 3_500 else 2_000)
            if (Toast.now === toast) Toast.now = null
        }
    }
    val last = remember { arrayOfNulls<String>(1) }
    toast?.let { last[0] = it.text }
    AnimatedVisibility(toast != null, modifier.padding(bottom = 96.dp), enter = fadeIn(), exit = fadeOut()) {
        Text(
            last[0].orEmpty(), color = Color.White, fontSize = 14.sp, fontFamily = FlexBody,
            modifier = Modifier.background(Color(0xF02B2B2B), CircleShape).padding(horizontal = 20.dp, vertical = 12.dp),
        )
    }
}

/** Keys that work anywhere nothing else (like a text box) has taken them. */
private fun shortcut(e: KeyEvent): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    val command = if (PcFiles.mac) e.isMetaPressed else e.isCtrlPressed
    when (e.key) {
        Key.Escape -> if (!PcBack.press()) {
            if (!MainWindow.full) return false
            MainWindow.fill(false)
        }
        Key.F11 -> MainWindow.fill(!MainWindow.full)
        Key.F -> if (PcFiles.mac && e.isCtrlPressed && e.isMetaPressed) MainWindow.fill(!MainWindow.full) else if (command) LibrarySearch.ask() else return false
        Key.Slash -> LibrarySearch.ask()
        Key.Spacebar, Key.MediaPlayPause -> PlayerController.toggle()
        Key.MediaNext -> PlayerController.next()
        Key.MediaPrevious -> PlayerController.previous()
        Key.DirectionRight -> if (command) PlayerController.next() else return false
        Key.DirectionLeft -> if (command) PlayerController.previous() else return false
        Key.DirectionUp -> if (command) volume(0.05f) else return false
        Key.DirectionDown -> if (command) volume(-0.05f) else return false
        else -> return false
    }
    return true
}

private fun volume(by: Float) {
    Volume.set(Volume.level + by)
    Toast.makeText(Context.app, "Volume ${(Volume.level * 100).roundToInt()}%", Toast.LENGTH_SHORT).show()
}

private object MouseBack : AWTEventListener {
    override fun eventDispatched(event: AWTEvent) {
        if (event is MouseEvent && event.id == MouseEvent.MOUSE_PRESSED && event.button == 4) PcBack.press()
    }
}

/** The window opens where and how big it was left (16:9 the first time). */
private object WindowMemory {
    private val prefs get() = Context.app.getSharedPreferences("window", Context.MODE_PRIVATE)

    fun load(): WindowState {
        val screen = runCatching { Toolkit.getDefaultToolkit().screenSize }.getOrDefault(Dimension(1920, 1080))
        // As big as fits comfortably, up to 1280 × 720.
        val w = minOf(1280f, screen.width * 0.85f, screen.height * 0.85f * 16 / 9)
        val size = DpSize(prefs.getFloat("w", w).dp, prefs.getFloat("h", w * 9 / 16).dp)
        val x = prefs.getFloat("x", Float.NaN)
        val y = prefs.getFloat("y", Float.NaN)
        // On any of the screens, but not on one that's gone: enough of the title bar to grab has to show.
        val screens = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds } }.getOrDefault(listOf(Rectangle(screen)))
        val seen = !x.isNaN() && !y.isNaN() && screens.any { it.contains((x + size.width.value / 2).toInt(), (y + 20).toInt()) }
        return WindowState(
            placement = if (prefs.getBoolean("max", false)) WindowPlacement.Maximized else WindowPlacement.Floating,
            position = if (seen) WindowPosition(x.dp, y.dp) else WindowPosition(Alignment.Center), size = size,
        )
    }

    fun save(s: WindowState) {
        // Full screen isn't how it was left.
        if (MainWindow.full) return
        val e = prefs.edit().putBoolean("max", s.placement == WindowPlacement.Maximized)
        if (s.placement == WindowPlacement.Floating) {
            e.putFloat("w", s.size.width.value).putFloat("h", s.size.height.value)
            (s.position as? WindowPosition.Absolute)?.let { e.putFloat("x", it.x.value).putFloat("y", it.y.value) }
        }
        e.apply()
    }
}
