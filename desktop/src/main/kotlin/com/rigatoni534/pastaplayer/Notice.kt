package com.rigatoni534.pastaplayer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberDialogState
import androidx.media3.common.MediaItem
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.player.PlayerBackground
import com.rigatoni534.pastaplayer.player.artist
import com.rigatoni534.pastaplayer.player.cover
import com.rigatoni534.pastaplayer.player.rememberCoverSeed
import com.rigatoni534.pastaplayer.player.title
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.ui.FrostTint
import com.rigatoni534.pastaplayer.ui.MarqueeText
import com.rigatoni534.pastaplayer.ui.expressiveSwap
import com.rigatoni534.pastaplayer.ui.frostFinish
import com.rigatoni534.pastaplayer.ui.theme.PastaPlayerTheme
import com.sun.jna.NativeLibrary
import com.sun.jna.ptr.IntByReference
import kotlinx.coroutines.delay
import java.awt.GraphicsConfiguration
import java.awt.GraphicsEnvironment
import java.awt.Insets
import java.awt.Point
import java.awt.Rectangle
import java.awt.Toolkit

/** The card that pops up in the corner when a new song comes on: whether it's there, what it says, and where. */
class NoticeState {
    var open by mutableStateOf(false)
        private set
    internal var song by mutableStateOf<MediaItem?>(null)
        private set
    internal var at by mutableStateOf(Point())
        private set
    /** The screen PastaPlayer's window is on, or was last on. */
    var screen: GraphicsConfiguration? = null

    fun show(song: MediaItem) {
        if (busy()) return
        val screens = GraphicsEnvironment.getLocalGraphicsEnvironment()
        val on = screen?.takeIf { it.device in screens.screenDevices } ?: screens.defaultScreenDevice.defaultConfiguration
        at = corner(on.bounds, Toolkit.getDefaultToolkit().getScreenInsets(on), NoticeWidth, NoticeHeight)
        this.song = song
        open = true
    }

    fun close() {
        open = false
    }

    /** Whether Windows says to stay out of the way: a game or video has the whole screen, a presentation is on, or nobody's there. */
    private fun busy(): Boolean = PcFiles.windows && runCatching {
        val answer = IntByReference()
        NativeLibrary.getInstance("shell32").getFunction("SHQueryUserNotificationState").invokeInt(arrayOf(answer)) == 0 && answer.value in 1..4
    }.getOrDefault(false)
}

internal const val NoticeWidth = 384
internal const val NoticeHeight = 144

/** The bottom right of a screen, above its taskbar (or Dock). The card's own margin keeps it off the edges. */
internal fun corner(screen: Rectangle, edges: Insets, width: Int, height: Int) =
    Point(screen.x + screen.width - edges.right - width, screen.y + screen.height - edges.bottom - height)

/** The card's window. It never takes the focus, and goes away by itself unless the mouse is on it. */
@Composable
fun NoticeWindow(state: NoticeState, settings: AppSettings, onOpenApp: () -> Unit) {
    val there = remember { MutableTransitionState(false) }
    there.targetState = state.open
    if (!there.targetState && !there.currentState && there.isIdle) return
    val song = state.song ?: return
    val dialog = rememberDialogState(size = DpSize(NoticeWidth.dp, NoticeHeight.dp), position = WindowPosition(state.at.x.dp, state.at.y.dp))
    LaunchedEffect(state.at) { dialog.position = WindowPosition(state.at.x.dp, state.at.y.dp) }
    DialogWindow(
        onCloseRequest = state::close, state = dialog, title = "PastaPlayer", undecorated = true, transparent = true, resizable = false,
        focusable = false, alwaysOnTop = true,
    ) {
        val interaction = remember { MutableInteractionSource() }
        val over by interaction.collectIsHoveredAsState()
        LaunchedEffect(song, over) {
            if (over) return@LaunchedEffect
            delay(5000)
            state.close()
        }
        PastaPlayerTheme(settings, rememberCoverSeed(if (settings.songColors) song.cover else null)) {
            val motion = MaterialTheme.motionScheme
            AnimatedVisibility(
                there, Modifier.fillMaxSize(),
                enter = slideInHorizontally(motion.fastSpatialSpec()) { it / 2 } + fadeIn(tween(160)),
                exit = slideOutHorizontally(tween(160)) { it / 3 } + fadeOut(tween(140)),
            ) {
                Notice(song, PlayerController.isPlaying, interaction, onOpenApp = { state.close(); onOpenApp() })
            }
        }
    }
}

/** What's in it, dressed like the mini player. Clicking it opens PastaPlayer. */
@Composable
internal fun Notice(song: MediaItem, playing: Boolean, interaction: MutableInteractionSource, onOpenApp: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val outerShape = RoundedCornerShape(32.dp)
    val panelShape = RoundedCornerShape(24.dp)
    Surface(
        onClick = onOpenApp,
        modifier = Modifier.fillMaxSize().padding(12.dp).shadow(14.dp, outerShape, clip = false),
        shape = outerShape,
        color = c.surfaceContainerLow,
        tonalElevation = 6.dp,
        border = BorderStroke(1.dp, c.outlineVariant.copy(alpha = 0.45f)),
        interactionSource = interaction,
    ) {
        Box(Modifier.fillMaxSize().clip(outerShape)) {
            PlayerBackground(song.cover, playing)
            CompositionLocalProvider(LocalContentColor provides c.onSurface) {
                Surface(
                    modifier = Modifier.fillMaxSize().padding(10.dp).frostFinish(panelShape),
                    shape = panelShape,
                    color = c.surfaceContainerHigh.copy(alpha = FrostTint),
                    tonalElevation = 2.dp,
                ) {
                    Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        val motion = MaterialTheme.motionScheme
                        AnimatedContent(song, contentKey = { it.cover ?: it.mediaId }, transitionSpec = { expressiveSwap(motion) }, label = "cover") {
                            AlbumArt(it.cover, Modifier.size(80.dp), RoundedCornerShape(20.dp), iconSize = 34.dp)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Now playing", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                            MarqueeText(song.title, style = MaterialTheme.typography.titleLargeEmphasized, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth(), align = TextAlign.Start)
                            MarqueeText(song.artist, style = MaterialTheme.typography.titleSmall, color = c.primary, modifier = Modifier.fillMaxWidth(), align = TextAlign.Start)
                        }
                    }
                }
            }
        }
    }
}
