package com.rigatoni534.pastaplayer

import androidx.compose.ui.semantics.getOrNull
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.media3.common.Player
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.settings.AppSettings
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import javax.swing.SwingUtilities

/**
 * Pictures of any screen, taken without a window or a sound, to look at while working on one. They're
 * only taken when the SHOTS environment variable is set, and land in the folder it names.
 */
object Shots {
    val folder: File? get() = System.getenv("SHOTS")?.let(::File)

    /** Skips the test unless pictures are asked for. */
    fun only() = assumeTrue(folder != null)

    fun <T> ui(block: () -> T): T {
        if (SwingUtilities.isEventDispatchThread()) return block()
        var out: Result<T>? = null
        SwingUtilities.invokeAndWait { out = runCatching(block) }
        return out!!.getOrThrow()
    }

    /** Waits for the Pasta Collection to be the library. */
    fun library(): LibraryState.Ready {
        ui { MusicLibrary.refresh(Context.app) }
        val until = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < until) {
            (MusicLibrary.state.value as? LibraryState.Ready)?.takeIf { it.songs.isNotEmpty() }?.let { return it }
            Thread.sleep(50)
        }
        error("No library")
    }

    /** Puts a song on, paused, [ms] into it, with the rest of the library after it. Nothing sounds. */
    fun song(titled: String? = null, ms: Long = 30_000) {
        val songs = library().songs
        val at = songs.indexOfFirst { it.title.equals(titled, ignoreCase = true) }.coerceAtLeast(0)
        ui {
            PlayerController.connect(Context.app)
            PlayerController.playItems(songs.map(PlayerController::itemOf), at, ms, Player.REPEAT_MODE_OFF, play = false)
        }
        Thread.sleep(500)
    }

    /** A screen that can be looked at again and again as time goes on: see [frame] and [save]. */
    class Scene(private val width: Int, private val height: Int, density: Float, content: @Composable () -> Unit) : AutoCloseable {
        private val scene = ui { ImageComposeScene(width, height, Density(density), content = content) }
        private var time = 0L

        /** Lets [ms] go by, frame by frame, with time for pictures and files to load. */
        fun frame(ms: Long = 16) = repeat((ms / 16).toInt().coerceAtLeast(1)) {
            time += 16_000_000
            ui {
                Snapshot.sendApplyNotifications()
                scene.render(time).close()
            }
            Thread.sleep(4)
        }

        fun save(name: String): File = ui {
            Snapshot.sendApplyNotifications()
            val image = scene.render(time)
            File(folder!!, "$name.png").apply { parentFile.mkdirs(); writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }.also { image.close() }
        }

        /** A press and release at a place, in pixels. */
        fun tap(x: Float, y: Float) {
            val at = androidx.compose.ui.geometry.Offset(x, y)
            ui {
                scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, at)
                scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, at, button = androidx.compose.ui.input.pointer.PointerButton.Primary)
            }
            frame(64)
            ui { scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, at, button = androidx.compose.ui.input.pointer.PointerButton.Primary) }
            frame(600)
        }

        /** A tap that doesn't wait for what follows, for pictures taken on the way. */
        fun click(x: Float, y: Float) {
            val at = androidx.compose.ui.geometry.Offset(x, y)
            ui {
                scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, at)
                scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, at, button = androidx.compose.ui.input.pointer.PointerButton.Primary)
            }
            frame(32)
            ui { scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, at, button = androidx.compose.ui.input.pointer.PointerButton.Primary) }
        }

        /**
         * The middle of the lowest (or [highest]) thing on screen that says one of [names] (its words or its
         * description), in pixels, or null if nothing does.
         */
        @OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
        fun find(vararg names: String, highest: Boolean = false): androidx.compose.ui.geometry.Offset? = ui {
            fun all(node: androidx.compose.ui.semantics.SemanticsNode): Sequence<androidx.compose.ui.semantics.SemanticsNode> =
                sequenceOf(node) + node.children.asSequence().flatMap { all(it) }
            scene.semanticsOwners.asSequence().flatMap { all(it.unmergedRootSemanticsNode) }.filter { node ->
                val described = node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription).orEmpty()
                val written = node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty().map { it.text }
                (described + written).any { it in names }
            }.map { it.boundsInRoot }
                .filter { it.width > 0f && it.height > 0f && it.center.x in 0f..width.toFloat() && it.center.y in 0f..height.toFloat() }
                .sortedBy { it.center.y }.toList().let { if (highest) it.firstOrNull() else it.lastOrNull() }?.center
        }

        /** A [click] on what [find] finds, failing if there's nothing by that name. */
        fun clickOn(vararg names: String, highest: Boolean = false) {
            val at = checkNotNull(find(*names, highest = highest)) { "Nothing on screen says ${names.joinToString()}" }
            click(at.x, at.y)
        }

        /** A key pressed and let go. */
        @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
        fun press(key: androidx.compose.ui.input.key.Key) {
            ui {
                scene.sendKeyEvent(androidx.compose.ui.input.key.KeyEvent(key, androidx.compose.ui.input.key.KeyEventType.KeyDown))
                scene.sendKeyEvent(androidx.compose.ui.input.key.KeyEvent(key, androidx.compose.ui.input.key.KeyEventType.KeyUp))
            }
        }

        override fun close() = ui { scene.close() }
    }

    /** The whole app at a phone's size (411 x 891 dp). */
    fun phone(settings: AppSettings, density: Float = 2f) = app(settings, 411, 891, density)

    /** The whole app at a PC window's size. */
    fun pc(settings: AppSettings) = app(settings, 1400, 860, 1f)

    /** The whole app, with settings that can be changed in it. */
    fun app(settings: AppSettings, widthDp: Int, heightDp: Int, density: Float): Scene {
        // The question it asks now and then isn't part of what's looked at.
        var now by mutableStateOf(settings.copy(feedback = false))
        return Scene((widthDp * density).toInt(), (heightDp * density).toInt(), density) { PastaPlayerApp(now) { change -> now = change(now) } }
    }
}

/** A look at the app as it is. */
class AppShots {
    private val settings = AppSettings(setupDone = true, dynamicColor = false)

    @Test fun app() {
        Shots.only()
        Shots.song()
        Shots.phone(settings).use {
            it.frame(1_500)
            it.save("phone-home")
            it.tap(300f, 1640f)
            it.save("phone-player")
        }
        Shots.pc(settings).use {
            it.frame(1_500)
            it.save("pc-home")
        }
    }
}
