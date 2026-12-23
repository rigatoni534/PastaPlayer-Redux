package com.rigatoni534.pastaplayer.playback

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.nio.ByteOrder

/** Turns a song's file into sound, to listen to it (not to play it). */
object SongDecoder {
    /** A piece of the song: [count] samples of each side, [rate] a second. Used again for the next piece. */
    class Chunk {
        var left = FloatArray(0)
        var right = FloatArray(0)
        var count = 0
        var rate = 0
        /** When its first sample plays, in microseconds from the start of the song. */
        var atUs = 0L
    }

    /**
     * Decodes the song at [uri] from [startAt] (given the song's length, both in microseconds), a
     * piece at a time, until it ends or [hear] returns false. False if there's nothing to decode.
     */
    suspend fun decode(context: Context, uri: Uri, startAt: (Long) -> Long = { 0L }, hear: (Chunk) -> Boolean): Boolean {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return false
            val format = extractor.getTrackFormat(track)
            extractor.selectTrack(track)
            val from = startAt(if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L)
            if (from > 0) extractor.seekTo(from, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val c = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).also { codec = it }
            c.configure(format, null, null, 0)
            c.start()
            val chunk = Chunk()
            chunk.rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var float = false
            val info = MediaCodec.BufferInfo()
            var fed = false
            while (true) {
                currentCoroutineContext().ensureActive()
                if (!fed) {
                    val i = c.dequeueInputBuffer(5_000)
                    if (i >= 0) {
                        val n = extractor.readSampleData(c.getInputBuffer(i)!!, 0)
                        if (n < 0) {
                            c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            fed = true
                        } else {
                            c.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 5_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = c.outputFormat
                    chunk.rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    float = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                }
                if (o < 0) continue
                val buffer = c.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                buffer.position(info.offset).limit(info.offset + info.size)
                val n = info.size / ((if (float) 4 else 2) * channels)
                if (chunk.left.size < n) {
                    chunk.left = FloatArray(n)
                    chunk.right = FloatArray(n)
                }
                chunk.count = n
                chunk.atUs = info.presentationTimeUs
                val second = if (channels > 1) 1 else 0
                if (float) {
                    val f = buffer.asFloatBuffer()
                    for (i in 0 until n) {
                        chunk.left[i] = f.get(i * channels)
                        chunk.right[i] = f.get(i * channels + second)
                    }
                } else {
                    val s = buffer.asShortBuffer()
                    for (i in 0 until n) {
                        chunk.left[i] = s.get(i * channels) / 32768f
                        chunk.right[i] = s.get(i * channels + second) / 32768f
                    }
                }
                val more = n == 0 || hear(chunk)
                c.releaseOutputBuffer(o, false)
                if (!more || info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
            }
        } finally {
            runCatching { codec?.stop() }
            codec?.release()
            extractor.release()
        }
    }
}
