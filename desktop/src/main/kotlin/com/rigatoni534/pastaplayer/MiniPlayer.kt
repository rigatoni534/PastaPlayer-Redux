package com.rigatoni534.pastaplayer

import com.rigatoni534.pastaplayer.ui.rounded
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberDialogState
import androidx.media3.common.MediaItem
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.formatDuration
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.player.artist
import com.rigatoni534.pastaplayer.player.cover
import com.rigatoni534.pastaplayer.player.title
import com.rigatoni534.pastaplayer.player.PlaybackControls
import com.rigatoni534.pastaplayer.player.PlayerBackground
import com.rigatoni534.pastaplayer.player.PlayerLook
import com.rigatoni534.pastaplayer.playlists.FavoriteButton
import com.rigatoni534.pastaplayer.player.rememberCoverSeed
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.ui.FrostTint
import com.rigatoni534.pastaplayer.ui.MarqueeText
import com.rigatoni534.pastaplayer.ui.WavySeekBar
import com.rigatoni534.pastaplayer.ui.expressiveSwap
import com.rigatoni534.pastaplayer.ui.frostFinish
import com.rigatoni534.pastaplayer.ui.theme.PastaPlayerTheme
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent

/** The little player over the tray icon: whether it's there, and where. */
class MiniPlayerState {
    var open by mutableStateOf(false)
        private set
    internal var at by mutableStateOf(Point())
        private set
    /** Whether the popup opened from a bar near the top of the screen (macOS menu bar). */
    internal var fromTop by mutableStateOf(false)
        private set
    private var closedAt = 0L

    fun close() {
        if (open) closedAt = System.nanoTime()
        open = false
    }

    /** For a click on the icon, where the mouse is now. */
    fun toggle() {
        // That click took the focus from it first, which has just closed it.
        if (open || System.nanoTime() - closedAt < 350_000_000) return close()
        val mouse = MouseInfo.getPointerInfo()
        val screen = mouse?.device?.defaultConfiguration ?: GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
        val edges = Toolkit.getDefaultToolkit().getScreenInsets(screen)
        val all = screen.bounds
        val room = Rectangle(all.x + edges.left, all.y + edges.top, all.width - edges.left - edges.right, all.height - edges.top - edges.bottom)
        val click = mouse?.location ?: Point(all.x + all.width, all.y + all.height)
        fromTop = click.y < room.y + room.height / 2
        at = besides(click, room, MiniWidth, MiniHeight)
        open = true
    }
}

internal const val MiniWidth = 384
internal const val MiniHeight = 372

/** Where something [width] by [height] goes for a click at [click]: centred over it, and all of it inside [room]. */
internal fun besides(click: Point, room: Rectangle, width: Int, height: Int) = Point(
    (click.x - width / 2).coerceIn(room.x, maxOf(room.x, room.x + room.width - width)),
    // Taskbars can be at the top, too.
    if (click.y < room.y + room.height / 2) room.y else maxOf(room.y, room.y + room.height - height),
)

/** The mini player's window. It goes away as soon as something else is clicked, like the ones of Windows itself. */
@Composable
fun MiniPlayerWindow(state: MiniPlayerState, settings: AppSettings, onOpenApp: () -> Unit, onQuit: () -> Unit = {}) {
    val there = remember { MutableTransitionState(false) }
    there.targetState = state.open
    if (!there.targetState && !there.currentState && there.isIdle) return
    val dialog = rememberDialogState(size = DpSize(MiniWidth.dp, MiniHeight.dp), position = WindowPosition(state.at.x.dp, state.at.y.dp))
    DialogWindow(
        onCloseRequest = state::close, state = dialog, title = "PastaPlayer", undecorated = true, transparent = true, resizable = false, alwaysOnTop = true,
        onKeyEvent = { e ->
            if (e.type != KeyEventType.KeyDown) false
            else when (e.key) {
                Key.Escape -> { state.close(); true }
                Key.Spacebar -> { PlayerController.toggle(); true }
                else -> false
            }
        },
    ) {
        val close by rememberUpdatedState(state::close)
        DisposableEffect(Unit) {
            val openedAt = System.nanoTime()
            val away = object : WindowAdapter() {
                override fun windowLostFocus(e: WindowEvent) {
                    // Ignore transient focus loss immediately after opening from the menu bar.
                    if (System.nanoTime() - openedAt < 300_000_000L) return
                    close()
                }
            }
            window.addWindowFocusListener(away)
            if (PcFiles.mac) runCatching {
                if (java.awt.Desktop.isDesktopSupported()) java.awt.Desktop.getDesktop().requestForeground(true)
            }
            window.toFront()
            window.requestFocus()
            onDispose { window.removeWindowFocusListener(away) }
        }
        val song = PlayerController.current
        PastaPlayerTheme(settings, rememberCoverSeed(if (settings.songColors) song?.cover else null)) {
            val motion = MaterialTheme.motionScheme
            val origin = TransformOrigin(0.5f, if (state.fromTop) 0f else 1f)
            AnimatedVisibility(
                there, Modifier.fillMaxSize(),
                enter = scaleIn(motion.fastSpatialSpec(), 0.86f, origin) + fadeIn(tween(140)),
                exit = scaleOut(tween(120), 0.92f, origin) + fadeOut(tween(110)),
            ) { MiniPlayer(song, onOpenApp, onQuit) }
        }
    }
}

/** What's in it: a Material 3 Expressive popup with the song, progress, controls, and volume. */
@Composable
internal fun MiniPlayer(song: MediaItem?, onOpenApp: () -> Unit, onQuit: () -> Unit = {}) {
    val c = MaterialTheme.colorScheme
    val outerShape = rounded(32.dp)
    val panelShape = rounded(24.dp)
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .shadow(14.dp, outerShape, clip = false),
        shape = outerShape,
        color = c.surfaceContainerLow,
        tonalElevation = 6.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, c.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Box(Modifier.fillMaxSize().clip(outerShape)) {
            if (song != null) PlayerBackground(song.cover, PlayerController.isPlaying)
            CompositionLocalProvider(LocalContentColor provides c.onSurface) {
                Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (song != null) {
                            val motion = MaterialTheme.motionScheme
                            AnimatedContent(song, contentKey = { it.cover ?: it.mediaId }, transitionSpec = { expressiveSwap(motion) }, label = "cover") {
                                AlbumArt(it.cover, Modifier.size(84.dp), rounded(22.dp), iconSize = 34.dp)
                            }
                        } else {
                            Box(Modifier.size(84.dp).background(c.primaryContainer, MaterialShapes.Flower.toShape()), contentAlignment = Alignment.Center) {
                                Icon(painterResource(R.drawable.ms_music_note_fill), null, Modifier.size(34.dp), tint = c.onPrimaryContainer)
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                            Text(if (song != null) "Now playing" else "PastaPlayer", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                            if (song == null) Text("Ready when you are", style = MaterialTheme.typography.titleLargeEmphasized)
                            else MarqueeText(song.title, style = MaterialTheme.typography.titleLargeEmphasized, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth(), align = TextAlign.Start)
                            if (song != null) MarqueeText(song.artist, style = MaterialTheme.typography.titleSmall, color = c.primary, modifier = Modifier.fillMaxWidth(), align = TextAlign.Start)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            FilledTonalIconButton(
                                onOpenApp, IconButtonDefaults.shapes(), Modifier.size(40.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(c.secondaryContainer.copy(alpha = 0.92f), c.onSecondaryContainer),
                            ) { Icon(painterResource(R.drawable.ms_arrow_outward), "Open PastaPlayer", Modifier.size(20.dp)) }
                            FilledTonalIconButton(
                                onQuit, IconButtonDefaults.shapes(), Modifier.size(34.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(c.surfaceContainerHighest.copy(alpha = 0.9f), c.onSurfaceVariant),
                            ) { Icon(painterResource(R.drawable.ms_close), "Quit PastaPlayer", Modifier.size(18.dp)) }
                        }
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth().weight(1f).then(if (song != null) Modifier.frostFinish(panelShape) else Modifier),
                        shape = panelShape,
                        color = c.surfaceContainerHigh.copy(alpha = if (song != null) FrostTint else 0.95f),
                        tonalElevation = 2.dp,
                    ) {
                        Column(
                            Modifier.fillMaxSize().padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            if (song != null) {
                                MiniSeekBar()
                                PlaybackControls()
                                VolumeBar(Modifier.fillMaxWidth())
                            } else Nothing()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniSeekBar() {
    val position by PlayerController.rememberPosition()
    val duration = PlayerController.duration.coerceAtLeast(1L)
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = dragging ?: (position.toFloat() / duration).coerceIn(0f, 1f)
    Column {
        WavySeekBar(fraction, PlayerController.isPlaying && dragging == null, onDrag = { dragging = it }, onSeek = {
            PlayerController.seekTo((it * duration).toLong())
            dragging = null
        }, modifier = Modifier.height(34.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val style = MaterialTheme.typography.labelMedium
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Text(formatDuration((fraction * duration).toLong()), Modifier.weight(1f), style = style, color = muted)
            val song = PlayerController.current
            if (song != null && PlayerLook.favorite) FavoriteButton(song, muted, iconSize = 22.dp, height = 28.dp)
            Text(formatDuration(PlayerController.duration), Modifier.weight(1f), style = style, color = muted, textAlign = TextAlign.End)
        }
    }
}

/** Nothing's on: something to put on. */
@Composable
private fun Nothing() {
    val songs = (rememberLibrary() as? LibraryState.Ready)?.songs.orEmpty()
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (songs.isEmpty()) "Copy some music into your Music folder and it'll be here." else "${songs.size} songs, in a random order?",
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (songs.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Button({ PlayerController.play(songs, shuffled = true) }, Modifier.height(56.dp)) {
                Icon(painterResource(R.drawable.ms_shuffle), null, Modifier.size(22.dp))
                Text("Shuffle all", Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleMediumEmphasized)
            }
        }
    }
}
