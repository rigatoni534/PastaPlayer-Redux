package com.rigatoni534.pastaplayer.share

import org.bytedeco.ffmpeg.avcodec.AVCodec
import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVIOContext
import org.bytedeco.ffmpeg.avformat.AVOutputFormat
import org.bytedeco.ffmpeg.avformat.AVStream
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.avutil.AVFrame
import org.bytedeco.ffmpeg.global.avcodec.AV_CODEC_FLAG_GLOBAL_HEADER
import org.bytedeco.ffmpeg.global.avcodec.AV_CODEC_ID_AAC
import org.bytedeco.ffmpeg.global.avcodec.AV_CODEC_ID_MPEG4
import org.bytedeco.ffmpeg.global.avcodec.av_packet_alloc
import org.bytedeco.ffmpeg.global.avcodec.av_packet_free
import org.bytedeco.ffmpeg.global.avcodec.av_packet_rescale_ts
import org.bytedeco.ffmpeg.global.avcodec.avcodec_alloc_context3
import org.bytedeco.ffmpeg.global.avcodec.avcodec_find_encoder
import org.bytedeco.ffmpeg.global.avcodec.avcodec_find_encoder_by_name
import org.bytedeco.ffmpeg.global.avcodec.avcodec_free_context
import org.bytedeco.ffmpeg.global.avcodec.avcodec_open2
import org.bytedeco.ffmpeg.global.avcodec.avcodec_parameters_from_context
import org.bytedeco.ffmpeg.global.avcodec.avcodec_receive_packet
import org.bytedeco.ffmpeg.global.avcodec.avcodec_send_frame
import org.bytedeco.ffmpeg.global.avformat.AVFMT_GLOBALHEADER
import org.bytedeco.ffmpeg.global.avformat.AVIO_FLAG_WRITE
import org.bytedeco.ffmpeg.global.avformat.av_interleaved_write_frame
import org.bytedeco.ffmpeg.global.avformat.av_write_trailer
import org.bytedeco.ffmpeg.global.avformat.avformat_alloc_output_context2
import org.bytedeco.ffmpeg.global.avformat.avformat_free_context
import org.bytedeco.ffmpeg.global.avformat.avformat_new_stream
import org.bytedeco.ffmpeg.global.avformat.avformat_write_header
import org.bytedeco.ffmpeg.global.avformat.avio_close
import org.bytedeco.ffmpeg.global.avformat.avio_open
import org.bytedeco.ffmpeg.global.avutil.AVCOL_PRI_BT709
import org.bytedeco.ffmpeg.global.avutil.AVCOL_RANGE_MPEG
import org.bytedeco.ffmpeg.global.avutil.AVCOL_SPC_BT709
import org.bytedeco.ffmpeg.global.avutil.AVCOL_TRC_BT709
import org.bytedeco.ffmpeg.global.avutil.AV_PIX_FMT_YUV420P
import org.bytedeco.ffmpeg.global.avutil.AV_SAMPLE_FMT_FLTP
import org.bytedeco.ffmpeg.global.avutil.av_channel_layout_default
import org.bytedeco.ffmpeg.global.avutil.av_frame_alloc
import org.bytedeco.ffmpeg.global.avutil.av_frame_free
import org.bytedeco.ffmpeg.global.avutil.av_frame_get_buffer
import org.bytedeco.ffmpeg.global.avutil.av_frame_make_writable
import org.bytedeco.ffmpeg.global.avutil.av_make_q
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.FloatPointer
import org.bytedeco.javacpp.PointerPointer
import java.io.File
import java.io.IOException

/**
 * An MP4 made with FFmpeg: the pictures handed to [frame], with the sound in [left] and [right] beneath them.
 */
internal class VideoWriter(file: File, private val width: Int, private val height: Int, private val left: FloatArray, private val right: FloatArray) : AutoCloseable {
    private val out = AVFormatContext(null)
    private val pictures: AVCodecContext
    private val sounds: AVCodecContext
    private val pictureStream: AVStream
    private val soundStream: AVStream
    private val picture: AVFrame = av_frame_alloc()
    private val sound: AVFrame = av_frame_alloc()
    private val packet = av_packet_alloc()
    private val luma = ByteArray(width * height)
    private val blue = ByteArray(width * height / 4)
    private val red = ByteArray(width * height / 4)
    private var frames = 0L
    private var samples = 0

    init {
        BytePointer(file.path, "UTF-8").use { path ->
            check(avformat_alloc_output_context2(out, null as AVOutputFormat?, BytePointer("mp4"), path) >= 0) { "Can't make an MP4" }
            val h264 = avcodec_find_encoder_by_name("libopenh264")?.takeUnless { it.isNull } ?: avcodec_find_encoder(AV_CODEC_ID_MPEG4)
            pictures = avcodec_alloc_context3(h264)
            pictures.width(width).height(height).pix_fmt(AV_PIX_FMT_YUV420P).bit_rate(6_000_000).gop_size(Fps).max_b_frames(0)
            pictures.time_base(av_make_q(1, Fps)).framerate(av_make_q(Fps, 1))
            pictures.color_range(AVCOL_RANGE_MPEG).colorspace(AVCOL_SPC_BT709).color_primaries(AVCOL_PRI_BT709).color_trc(AVCOL_TRC_BT709)
            pictureStream = stream(pictures, h264)
            val aac = avcodec_find_encoder(AV_CODEC_ID_AAC)
            sounds = avcodec_alloc_context3(aac)
            sounds.sample_fmt(AV_SAMPLE_FMT_FLTP).sample_rate(SoundRate).bit_rate(192_000)
            av_channel_layout_default(sounds.ch_layout(), 2)
            sounds.time_base(av_make_q(1, SoundRate))
            soundStream = stream(sounds, aac)
            val io = AVIOContext(null)
            if (avio_open(io, path, AVIO_FLAG_WRITE) < 0) throw IOException("Can't write ${file.name}")
            out.pb(io)
        }
        check(avformat_write_header(out, null as AVDictionary?) >= 0) { "Can't start the video" }
        picture.format(AV_PIX_FMT_YUV420P).width(width).height(height)
        check(av_frame_get_buffer(picture, 0) >= 0)
        sound.format(AV_SAMPLE_FMT_FLTP).nb_samples(sounds.frame_size()).sample_rate(SoundRate)
        av_channel_layout_default(sound.ch_layout(), 2)
        check(av_frame_get_buffer(sound, 0) >= 0)
    }

    private fun stream(context: AVCodecContext, codec: AVCodec): AVStream {
        if (out.oformat().flags() and AVFMT_GLOBALHEADER != 0) context.flags(context.flags() or AV_CODEC_FLAG_GLOBAL_HEADER)
        if (avcodec_open2(context, codec, null as AVDictionary?) < 0) throw IOException("Can't encode video on this computer")
        val s = avformat_new_stream(out, codec)
        avcodec_parameters_from_context(s.codecpar(), context)
        s.time_base(context.time_base())
        return s
    }

    /** The next picture, four bytes to a pixel: red, green, blue and one that's ignored. */
    fun frame(pixels: ByteArray) {
        // To brightness and two colours, at half the size for the colours (BT.709).
        for (y in 0 until height) for (x in 0 until width) {
            val i = (y * width + x) * 4
            val r = pixels[i].toInt() and 255
            val g = pixels[i + 1].toInt() and 255
            val b = pixels[i + 2].toInt() and 255
            luma[y * width + x] = (16 + (11966 * r + 40254 * g + 4064 * b + 32768 shr 16)).toByte()
            if (x and 1 == 0 && y and 1 == 0) {
                val at = y / 2 * (width / 2) + x / 2
                blue[at] = (128 + (-6596 * r - 22189 * g + 28784 * b + 32768 shr 16)).toByte()
                red[at] = (128 + (28784 * r - 26145 * g - 2639 * b + 32768 shr 16)).toByte()
            }
        }
        check(av_frame_make_writable(picture) >= 0)
        plane(0, luma, width, height)
        plane(1, blue, width / 2, height / 2)
        plane(2, red, width / 2, height / 2)
        picture.pts(frames++)
        encode(pictures, picture, pictureStream)
        // The sound up to here, so the two stay side by side in the file.
        soundUpTo((frames * SoundRate / Fps).toInt())
    }

    private fun plane(n: Int, from: ByteArray, wide: Int, high: Int) {
        val into = picture.data(n)
        val line = picture.linesize(n)
        for (y in 0 until high) into.position((y * line).toLong()).put(from, y * wide, wide)
        into.position(0)
    }

    private fun soundUpTo(end: Int) {
        val size = sounds.frame_size()
        while (samples < minOf(end, left.size)) {
            check(av_frame_make_writable(sound) >= 0)
            val n = minOf(size, left.size - samples)
            for ((channel, from) in listOf(left, right).withIndex()) {
                val into = FloatPointer(sound.data(channel))
                into.put(FloatArray(size).also { from.copyInto(it, 0, samples, samples + n) }, 0, size)
            }
            sound.pts(samples.toLong())
            samples += n
            encode(sounds, sound, soundStream)
        }
    }

    private fun encode(context: AVCodecContext, frame: AVFrame?, stream: AVStream) {
        check(avcodec_send_frame(context, frame) >= 0) { "Couldn't encode" }
        while (avcodec_receive_packet(context, packet) == 0) {
            av_packet_rescale_ts(packet, context.time_base(), stream.time_base())
            packet.stream_index(stream.index())
            check(av_interleaved_write_frame(out, packet) >= 0) { "Couldn't write the video" }
        }
    }

    fun finish() {
        soundUpTo(left.size)
        encode(pictures, null, pictureStream)
        encode(sounds, null, soundStream)
        check(av_write_trailer(out) >= 0) { "Couldn't finish the video" }
    }

    override fun close() {
        out.pb()?.let { avio_close(it) }
        out.pb(null)
        avcodec_free_context(pictures)
        avcodec_free_context(sounds)
        av_frame_free(picture)
        av_frame_free(sound)
        av_packet_free(packet)
        avformat_free_context(out)
    }

    companion object {
        const val Fps = 30
        const val SoundRate = 48_000
    }
}
