package com.rigatoni534.pastaplayer

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.rigatoni534.pastaplayer.playback.PlayerController
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent

internal val hasTray: Boolean by lazy { runCatching { SystemTray.isSupported() }.getOrDefault(false) }

/** PastaPlayer's icon by the clock, while its window is away. Clicking it brings the window back. */
@Composable
internal fun PcTray(onOpen: () -> Unit, onQuit: () -> Unit) {
    val open by rememberUpdatedState(onOpen)
    val quit by rememberUpdatedState(onQuit)
    val picture = appIcon()
    val play = remember { MenuItem("Play") }
    val icon = remember {
        val size = SystemTray.getSystemTray().trayIconSize
        // Twice as big, for screens that are.
        val image = picture.toAwtImage(Density(1f), LayoutDirection.Ltr, Size(size.width * 2f, size.height * 2f))
        fun item(name: String, does: () -> Unit) = MenuItem(name).apply { addActionListener { does() } }
        play.addActionListener { PlayerController.toggle() }
        TrayIcon(image, "PastaPlayer").apply {
            isImageAutoSize = true
            popupMenu = PopupMenu().apply {
                add(item("Open PastaPlayer") { open() })
                addSeparator()
                add(play)
                add(item("Next") { PlayerController.next() })
                add(item("Previous") { PlayerController.previous() })
                addSeparator()
                add(item("Quit") { quit() })
            }
            addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    if (e.button == MouseEvent.BUTTON1) open()
                }
            })
        }
    }
    DisposableEffect(icon) {
        // Without an icon there'd be no way back.
        if (runCatching { SystemTray.getSystemTray().add(icon) }.isFailure) open()
        else {
            // Windows tucks new icons away behind an arrow, so say where it went, once.
            val prefs = Context.app.getSharedPreferences("window", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("trayTold", false)) {
                prefs.edit().putBoolean("trayTold", true).apply()
                icon.displayMessage("PastaPlayer is still here", "Click its icon by the clock to open it again.", TrayIcon.MessageType.NONE)
            }
        }
        onDispose { SystemTray.getSystemTray().remove(icon) }
    }
    val song = PlayerController.current?.mediaMetadata?.title?.toString()
    val playing = PlayerController.isPlaying
    LaunchedEffect(song, playing) {
        play.label = if (playing) "Pause" else "Play"
        // Windows has room for this much.
        icon.toolTip = (if (song != null) "$song · PastaPlayer" else "PastaPlayer").let { if (it.length > 120) it.take(119) + "…" else it }
    }
}
