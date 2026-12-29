package com.rigatoni534.pastaplayer.share

import android.app.Activity
import android.app.Presentation
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioFormat
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Makes the pictures and videos for sharing, and hands them to the app the person picks. What's in them is
 * drawn on a screen of its own that nobody sees, so the lyrics move just as they do in the player.
 */
object ShareExport {
    fun decode(bytes: ByteArray): ImageBitmap? = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()

    /** Whether the song's sound can be had for a video. */
    fun hasSound(@Suppress("UNUSED_PARAMETER") context: Context, @Suppress("UNUSED_PARAMETER") song: Uri) = true

    suspend fun picture(context: Context, name: String, content: @Composable () -> Unit): String? {
        val file = file(context, "$name.png")
        offscreen(context, 1080, 1920, 480, content) { _, reader ->
            delay(700)
            val image = reader.acquireLatestImage() ?: throw IOException("Nothing was drawn")
            withContext(Dispatchers.IO) {
                val plane = image.use { it.planes[0].let { p -> Triple(copy(p.buffer), p.rowStride, p.pixelStride) } }
                val (pixels, row, pixel) = plane
                // Rows may be longer than the picture is wide.
                val wide = Bitmap.createBitmap(row / pixel, 1920, Bitmap.Config.ARGB_8888)
                wide.copyPixelsFromBuffer(pixels)
                file.outputStream().use { Bitmap.createBitmap(wide, 0, 0, 1080, 1920).compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        send(context, file, "image/png")
        return null
    }

    private fun copy(from: ByteBuffer): ByteBuffer = ByteBuffer.allocateDirect(from.remaining()).put(from).apply { rewind() }

    /** A video of [content] with the song's sound from [startMs] to [endMs]. It takes as long to make as it runs. */
    suspend fun video(
        context: Context,
        name: String,
        song: Uri,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit,
        content: @Composable (State<Long>) -> Unit,
    ): String? {
        val file = file(context, "$name.mp4")
        val lengthMs = endMs - startMs
        val sound = withContext(Dispatchers.Default) { sound(context, song, startMs * 1000, endMs * 1000) }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var whole = false
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 720, 1280).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 6_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 30)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000)
                setFloat("max-fps-to-encoder", 30f)
            }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val input = codec.createInputSurface()
            codec.start()
            var going by mutableStateOf(false)
            val position = mutableLongStateOf(startMs)
            val clocked: @Composable () -> Unit = {
                LaunchedEffect(going) {
                    var first = -1L
                    while (going) withFrameMillis {
                        if (first < 0) first = it
                        position.longValue = (startMs + it - first).coerceAtMost(endMs)
                    }
                }
                content(position)
            }
            offscreen(context, 720, 1280, 320, clocked) { display, _ ->
                // Everything settles into place before the first frame that's kept.
                delay(900)
                coroutineScope {
                    val written = async(Dispatchers.IO) { write(codec, muxer, sound, lengthMs * 1000) }
                    display.surface = input
                    going = true
                    var waited = 0L
                    while (waited < lengthMs) {
                        delay(200)
                        waited += 200
                        onProgress((waited.toFloat() / lengthMs).coerceAtMost(1f))
                    }
                    display.surface = null
                    codec.signalEndOfInputStream()
                    written.await()
                }
            }
            muxer.stop()
            whole = true
        } finally {
            runCatching { codec.stop() }
            codec.release()
            runCatching { muxer.release() }
            if (!whole) file.delete()
        }
        send(context, file, "video/mp4")
        return null
    }

    /** Puts the encoder's pictures and the [sound] into one file. */
    private suspend fun write(codec: MediaCodec, muxer: MediaMuxer, sound: Sound, lengthUs: Long): Unit = coroutineScope {
        val info = MediaCodec.BufferInfo()
        var picture = -1
        var first = -1L
        var quiet = 0
        while (true) {
            ensureActive()
            val at = codec.dequeueOutputBuffer(info, 20_000)
            if (at == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                picture = muxer.addTrack(codec.outputFormat)
                val track = muxer.addTrack(sound.format)
                muxer.start()
                sound.pieces.forEach { (bytes, its) -> muxer.writeSampleData(track, ByteBuffer.wrap(bytes), its) }
            } else if (at >= 0) {
                quiet = 0
                val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                if (!config && info.size > 0 && picture >= 0) {
                    if (first < 0) first = info.presentationTimeUs
                    info.presentationTimeUs -= first
                    if (info.presentationTimeUs in 0..lengthUs) muxer.writeSampleData(picture, codec.getOutputBuffer(at)!!, info)
                }
                val end = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                codec.releaseOutputBuffer(at, false)
                if (end) break
            } else if (++quiet > (lengthUs / 20_000 + 500)) throw IOException("The video encoder stopped")
        }
        if (first < 0) throw IOException("Nothing was drawn")
    }

    /** Some of a song, ready to go in a video. */
    private class Sound(val format: MediaFormat, val pieces: List<Pair<ByteArray, MediaCodec.BufferInfo>>)

    private fun sound(context: Context, song: Uri, fromUs: Long, toUs: Long): Sound {
        val (samples, rate) = pcm(context, song, fromUs, toUs)
        // The ends fade, so it doesn't start or stop with a click.
        val fade = minOf(rate / 5, samples.size / 4)
        for (i in 0 until fade) {
            val f = i.toFloat() / fade
            for (c in 0..1) {
                samples[i * 2 + c] = (samples[i * 2 + c] * f).toInt().toShort()
                val back = samples.size - 2 - i * 2 + c
                samples[back] = (samples[back] * f).toInt().toShort()
            }
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        try {
            val want = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 2).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }
            encoder.configure(want, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            val info = MediaCodec.BufferInfo()
            val pieces = ArrayList<Pair<ByteArray, MediaCodec.BufferInfo>>()
            var format: MediaFormat? = null
            var sent = 0
            var told = false
            var quiet = 0
            while (true) {
                if (!told) {
                    val into = encoder.dequeueInputBuffer(5_000)
                    if (into >= 0) {
                        val buffer = encoder.getInputBuffer(into)!!.order(ByteOrder.nativeOrder())
                        val n = minOf(buffer.remaining() / 2, samples.size - sent) / 2 * 2
                        buffer.asShortBuffer().put(samples, sent, n)
                        told = n == 0
                        encoder.queueInputBuffer(into, 0, n * 2, sent / 2 * 1_000_000L / rate, if (told) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        sent += n
                    }
                }
                val at = encoder.dequeueOutputBuffer(info, 5_000)
                if (at == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) format = encoder.outputFormat
                else if (at >= 0) {
                    quiet = 0
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        val bytes = ByteArray(info.size)
                        encoder.getOutputBuffer(at)!!.apply { position(info.offset) }.get(bytes)
                        pieces += bytes to MediaCodec.BufferInfo().apply { set(0, bytes.size, info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv()) }
                    }
                    val end = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    encoder.releaseOutputBuffer(at, false)
                    if (end) break
                } else if (told && ++quiet > 1_000) throw IOException("The sound encoder stopped")
            }
            return Sound(format ?: throw IOException("No sound came out"), pieces)
        } finally {
            runCatching { encoder.stop() }
            encoder.release()
        }
    }

    /** The song from [fromUs] to [toUs], as two channels of 16 bits, and how many samples a second they are. */
    private fun pcm(context: Context, song: Uri, fromUs: Long, toUs: Long): Pair<ShortArray, Int> {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, song, null)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?: throw IOException("No sound in the file")
            val format = extractor.getTrackFormat(track)
            extractor.selectTrack(track)
            extractor.seekTo(fromUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val d = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).also { decoder = it }
            d.configure(format, null, null, 0)
            d.start()
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var floats = false
            val out = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var fed = false
            var quiet = 0
            while (true) {
                if (!fed) {
                    val into = d.dequeueInputBuffer(5_000)
                    if (into >= 0) {
                        val n = extractor.readSampleData(d.getInputBuffer(into)!!, 0)
                        fed = n < 0 || extractor.sampleTime > toUs
                        d.queueInputBuffer(into, 0, if (fed) 0 else n, if (fed) 0 else extractor.sampleTime, if (fed) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        if (!fed) extractor.advance()
                    }
                }
                val at = d.dequeueOutputBuffer(info, 5_000)
                if (at == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val now = d.outputFormat
                    rate = now.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = now.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    floats = now.containsKey(MediaFormat.KEY_PCM_ENCODING) && now.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                } else if (at >= 0) {
                    quiet = 0
                    val buffer = d.getOutputBuffer(at)!!.order(ByteOrder.nativeOrder())
                    buffer.position(info.offset).limit(info.offset + info.size)
                    val size = if (floats) 4 else 2
                    val frames = info.size / (size * channels)
                    // Sound the encoder can't take (96 kHz) keeps every other sample or so.
                    val step = (rate + 47_999) / 48_000
                    val two = ByteBuffer.allocate((frames / step + 1) * 4).order(ByteOrder.nativeOrder())
                    var i = 0
                    while (i < frames) {
                        val us = info.presentationTimeUs + i * 1_000_000L / rate
                        if (us in fromUs until toUs) for (c in 0..1) {
                            val place = info.offset + (i * channels + minOf(c, channels - 1)) * size
                            two.putShort(if (floats) (buffer.getFloat(place) * 32767).toInt().coerceIn(-32768, 32767).toShort() else buffer.getShort(place))
                        }
                        i += step
                    }
                    out.write(two.array(), 0, two.position())
                    val end = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || info.presentationTimeUs > toUs
                    d.releaseOutputBuffer(at, false)
                    if (end) break
                } else if (fed && ++quiet > 400) break
            }
            val bytes = out.toByteArray()
            if (bytes.isEmpty()) throw IOException("Couldn't read the song")
            val samples = ShortArray(bytes.size / 2)
            ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder()).asShortBuffer().get(samples)
            return samples to rate / ((rate + 47_999) / 48_000)
        } finally {
            decoder?.let { runCatching { it.stop() }; it.release() }
            extractor.release()
        }
    }

    /** Shows [content] on a screen nobody sees, [width] by [height], for as long as [use] takes. */
    private suspend fun offscreen(
        context: Context,
        width: Int,
        height: Int,
        dpi: Int,
        content: @Composable () -> Unit,
        use: suspend (VirtualDisplay, ImageReader) -> Unit,
    ) = withContext(Dispatchers.Main) {
        var activity: Context? = context
        while (activity is ContextWrapper && activity !is Activity) activity = activity.baseContext
        val screen = (activity as? Activity)?.window
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        val display = context.getSystemService(DisplayManager::class.java).createVirtualDisplay(
            "PastaPlayer share", width, height, dpi, reader.surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
        )
        val owner = Shown()
        val window = Presentation(activity ?: context, display.display)
        // Nothing's drawn once the phone's screen goes off.
        screen?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        try {
            window.setContentView(ComposeView(window.context).apply { setContent(content) })
            window.window!!.decorView.apply {
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
            }
            window.show()
            use(display, reader)
        } finally {
            screen?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.dismiss()
            display.release()
            reader.close()
            owner.end()
        }
    }

    /** What Compose wants to know about the unseen screen: that it's on show. */
    private class Shown : SavedStateRegistryOwner {
        private val life = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = life
        override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

        init {
            saved.performAttach()
            saved.performRestore(null)
            life.currentState = Lifecycle.State.RESUMED
        }

        fun end() {
            life.currentState = Lifecycle.State.DESTROYED
        }
    }

    /** Only the last one made is kept. */
    private fun file(context: Context, name: String): File {
        val folder = File(context.cacheDir, "share")
        folder.deleteRecursively()
        folder.mkdirs()
        return File(folder, name)
    }

    private fun send(context: Context, file: File, type: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
        val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // For the preview in the list of apps.
        send.clipData = ClipData.newRawUri("", uri)
        context.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
