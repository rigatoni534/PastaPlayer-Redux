package com.rigatoni534.pastaplayer.share

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import com.rigatoni534.pastaplayer.PcFiles
import com.rigatoni534.pastaplayer.music.MusicSource
import com.rigatoni534.pastaplayer.playback.SoundFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.io.File
import java.io.IOException

/** Makes the pictures and videos for sharing on a computer: into Pictures and Videos, and shown there. */
object ShareExport {
    fun decode(bytes: ByteArray): ImageBitmap? = runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()

    fun hasSound(@Suppress("UNUSED_PARAMETER") context: Context, song: Uri) = MusicSource.file(song) != null

    suspend fun picture(@Suppress("UNUSED_PARAMETER") context: Context, name: String, content: @Composable () -> Unit): String? =
        withContext(Dispatchers.Default) {
            val scene = ImageComposeScene(1080, 1920, Density(3f), content = content)
            val file = try {
                var time = 0L
                repeat(20) { scene.render(time); time += 33_000_000 }
                val png = scene.render(time).encodeToData(EncodedImageFormat.PNG) ?: throw IOException("Couldn't make the picture")
                file("Pictures", name, "png").apply { writeBytes(png.bytes) }
            } finally {
                scene.close()
            }
            reveal(file)
            "Saved in ${file.parent}"
        }

    suspend fun video(
        @Suppress("UNUSED_PARAMETER") context: Context,
        name: String,
        song: Uri,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit,
        content: @Composable (State<Long>) -> Unit,
    ): String? = withContext(Dispatchers.Default) {
        val source = MusicSource.file(song) ?: throw IOException("The song's file isn't here")
        val file = file(if (PcFiles.mac) "Movies" else "Videos", name, "mp4")
        write(file, source, startMs, endMs, { ensureActive(); onProgress(it) }, content)
        reveal(file)
        "Saved in ${file.parent}"
    }

    internal fun write(file: File, song: File, startMs: Long, endMs: Long, onProgress: (Float) -> Unit, content: @Composable (State<Long>) -> Unit) {
        val position = mutableLongStateOf(startMs)
        val scene = ImageComposeScene(720, 1280, Density(2f)) { content(position) }
        var whole = false
        try {
            var time = 0L
            // Everything settles into place before the first frame that's kept.
            repeat(45) { scene.render(time); time += 1_000_000_000L / VideoWriter.Fps }
            val bitmap = Bitmap()
            bitmap.allocPixels(ImageInfo(720, 1280, ColorType.RGBA_8888, ColorAlphaType.PREMUL))
            val (left, right) = sound(song, startMs, endMs)
            VideoWriter(file, 720, 1280, left, right).use { video ->
                val frames = ((endMs - startMs) * VideoWriter.Fps / 1000).toInt()
                for (i in 0 until frames) {
                    position.longValue = startMs + i * 1000L / VideoWriter.Fps
                    Snapshot.sendApplyNotifications()
                    val image = scene.render(time)
                    time += 1_000_000_000L / VideoWriter.Fps
                    check(image.readPixels(bitmap)) { "Couldn't read a frame" }
                    video.frame(bitmap.readPixels()!!)
                    image.close()
                    if (i % 15 == 0) onProgress(i.toFloat() / frames)
                }
                video.finish()
            }
            bitmap.close()
            whole = true
        } finally {
            scene.close()
            if (!whole) file.delete()
        }
    }

    /** The song from [startMs] to [endMs], its ends faded. */
    private fun sound(song: File, startMs: Long, endMs: Long): Pair<FloatArray, FloatArray> {
        val rate = VideoWriter.SoundRate
        val size = ((endMs - startMs) * rate / 1000).toInt()
        val left = FloatArray(size)
        val right = FloatArray(size)
        var n = 0
        SoundFile(song).use { s ->
            s.startSound(rate)
            s.seek(startMs * 1000)
            while (n < size && s.read()) {
                val take = minOf(s.count, size - n)
                s.left.copyInto(left, n, 0, take)
                s.right.copyInto(right, n, 0, take)
                n += take
            }
        }
        val fade = minOf(rate / 5, size / 4)
        for (i in 0 until fade) {
            val f = i.toFloat() / fade
            left[i] *= f
            right[i] *= f
            left[size - 1 - i] *= f
            right[size - 1 - i] *= f
        }
        return left to right
    }

    private fun file(folder: String, name: String, kind: String): File {
        val into = File(File(System.getProperty("user.home"), folder), "PastaPlayer").apply { mkdirs() }
        return generateSequence(1) { it + 1 }.map { File(into, if (it == 1) "$name.$kind" else "$name ($it).$kind") }.first { !it.exists() }
    }

    private fun reveal(file: File) {
        runCatching {
            ProcessBuilder(
                when {
                    PcFiles.windows -> listOf("explorer.exe", "/select,", file.path)
                    PcFiles.mac -> listOf("open", "-R", file.path)
                    else -> listOf("xdg-open", file.parent)
                },
            ).start()
        }
    }
}
