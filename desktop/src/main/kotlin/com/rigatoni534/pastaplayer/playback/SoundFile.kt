package com.rigatoni534.pastaplayer.playback

import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVInputFormat
import org.bytedeco.ffmpeg.avutil.AVChannelLayout
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.global.avcodec.av_packet_alloc
import org.bytedeco.ffmpeg.global.avcodec.av_packet_free
import org.bytedeco.ffmpeg.global.avcodec.av_packet_unref
import org.bytedeco.ffmpeg.global.avcodec.avcodec_alloc_context3
import org.bytedeco.ffmpeg.global.avcodec.avcodec_find_decoder
import org.bytedeco.ffmpeg.global.avcodec.avcodec_flush_buffers
import org.bytedeco.ffmpeg.global.avcodec.avcodec_free_context
import org.bytedeco.ffmpeg.global.avcodec.avcodec_open2
import org.bytedeco.ffmpeg.global.avcodec.avcodec_parameters_to_context
import org.bytedeco.ffmpeg.global.avcodec.avcodec_receive_frame
import org.bytedeco.ffmpeg.global.avcodec.avcodec_send_packet
import org.bytedeco.ffmpeg.global.avformat.AVSEEK_FLAG_BACKWARD
import org.bytedeco.ffmpeg.global.avformat.AV_DISPOSITION_ATTACHED_PIC
import org.bytedeco.ffmpeg.global.avformat.av_read_frame
import org.bytedeco.ffmpeg.global.avformat.av_seek_frame
import org.bytedeco.ffmpeg.global.avformat.avformat_close_input
import org.bytedeco.ffmpeg.global.avformat.avformat_find_stream_info
import org.bytedeco.ffmpeg.global.avformat.avformat_open_input
import org.bytedeco.ffmpeg.global.avutil.AVMEDIA_TYPE_AUDIO
import org.bytedeco.ffmpeg.global.avutil.AV_DICT_IGNORE_SUFFIX
import org.bytedeco.ffmpeg.global.avutil.AV_LOG_ERROR
import org.bytedeco.ffmpeg.global.avutil.AV_NOPTS_VALUE
import org.bytedeco.ffmpeg.global.avutil.AV_SAMPLE_FMT_FLTP
import org.bytedeco.ffmpeg.global.avutil.av_channel_layout_default
import org.bytedeco.ffmpeg.global.avutil.av_dict_get
import org.bytedeco.ffmpeg.global.avutil.av_frame_alloc
import org.bytedeco.ffmpeg.global.avutil.av_frame_free
import org.bytedeco.ffmpeg.global.avutil.av_log_set_level
import org.bytedeco.ffmpeg.global.swresample.swr_alloc_set_opts2
import org.bytedeco.ffmpeg.global.swresample.swr_convert
import org.bytedeco.ffmpeg.global.swresample.swr_free
import org.bytedeco.ffmpeg.global.swresample.swr_get_out_samples
import org.bytedeco.ffmpeg.global.swresample.swr_init
import org.bytedeco.ffmpeg.swresample.SwrContext
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.FloatPointer
import org.bytedeco.javacpp.Pointer
import org.bytedeco.javacpp.PointerPointer
import java.io.File
import java.io.IOException

/**
 * A music file, read with FFmpeg: its tags, its cover, and (after [startSound]) its sound. Only for
 * one thread at a time. Close it when done.
 */
class SoundFile(private val file: File) : AutoCloseable {
    private val format = AVFormatContext(null)
    private val streams: IntRange
    private val stream: Int
    private var codec: AVCodecContext? = null
    private var swr: SwrContext? = null
    private val packet = av_packet_alloc()
    private val frame = av_frame_alloc()
    private var sent = false
    private var closed = false

    init {
        BytePointer(file.path, "UTF-8").use { path ->
            if (avformat_open_input(format, path, null as AVInputFormat?, null as AVDictionary?) < 0) {
                freeFrames()
                throw IOException("Can't read ${file.name}")
            }
        }
        if (avformat_find_stream_info(format, null as PointerPointer<*>?) < 0) fail("Can't make sense of ${file.name}")
        streams = 0 until format.nb_streams()
        stream = streams.firstOrNull { format.streams(it).codecpar().codec_type() == AVMEDIA_TYPE_AUDIO } ?: fail("No sound in ${file.name}")
    }

    private fun fail(why: String): Nothing {
        close()
        throw IOException(why)
    }

    val durationMs: Long = format.duration().let { if (it > 0) it / 1000 else 0L }

    /** Samples a second, as they are in the file. */
    val rate: Int = format.streams(stream).codecpar().sample_rate()

    /** Every tag, by its name in lowercase. */
    val tags: Map<String, String> by lazy {
        val out = LinkedHashMap<String, String>()
        for (d in listOf(format.streams(stream).metadata(), format.metadata())) {
            if (d == null || d.isNull) continue
            BytePointer("").use { all ->
                var e = av_dict_get(d, all, null, AV_DICT_IGNORE_SUFFIX)
                while (e != null && !e.isNull) {
                    e.value().getString(Charsets.UTF_8).trim('\u0000', ' ').takeIf { it.isNotEmpty() }?.let { out[e!!.key().getString(Charsets.UTF_8).lowercase()] = it }
                    e = av_dict_get(d, all, e, AV_DICT_IGNORE_SUFFIX)
                }
            }
        }
        out
    }

    /** The cover inside the file, as it's stored (JPEG, PNG…), or null. */
    fun picture(): ByteArray? {
        for (i in streams) {
            val s = format.streams(i)
            if (s.disposition() and AV_DISPOSITION_ATTACHED_PIC == 0) continue
            val p = s.attached_pic()
            if (p.size() > 0) return ByteArray(p.size()).also { p.data().position(0).get(it) }
        }
        return null
    }

    // ---- Sound ----

    private var outRate = 0
    private var skipTo = 0L

    /** Two channels; [count] samples of each in [left] and [right]. */
    var left = FloatArray(0)
        private set
    var right = FloatArray(0)
        private set
    var count = 0
        private set

    /** When the first of them plays, in microseconds from the start of the song. */
    var atUs = 0L
        private set

    /** Gets ready to give its sound at [rate] samples a second. */
    fun startSound(rate: Int = this.rate) {
        outRate = rate
        val par = format.streams(stream).codecpar()
        val decoder = avcodec_find_decoder(par.codec_id())
        if (decoder == null || decoder.isNull) throw IOException("Unknown kind of sound in ${file.name}")
        val c = avcodec_alloc_context3(decoder)
        codec = c
        avcodec_parameters_to_context(c, par)
        c.pkt_timebase(format.streams(stream).time_base())
        if (avcodec_open2(c, decoder, null as AVDictionary?) < 0) throw IOException("Can't play ${file.name}")
    }

    /** The resampler, made from the first piece of sound (some files only say what they are there). */
    private fun converter(): SwrContext = swr ?: AVChannelLayout().use { two ->
        AVChannelLayout().use { unnamed ->
            av_channel_layout_default(two, 2)
            // Channels without an order given: the usual one for that many.
            val from = frame.ch_layout().let { l -> if (l.order() == 0) unnamed.also { av_channel_layout_default(it, l.nb_channels()) } else l }
            val s = SwrContext(null)
            if (swr_alloc_set_opts2(s, two, AV_SAMPLE_FMT_FLTP, outRate, from, frame.format(), frame.sample_rate(), 0, null) < 0 || swr_init(s) < 0) {
                throw IOException("Can't convert ${file.name}")
            }
            // One channel becomes two just as loud (FFmpeg would make them quieter).
            mono = from.nb_channels() == 1
            s
        }
    }.also { swr = it }

    private var mono = false

    private val first: Long get() = format.streams(stream).start_time().let { if (it == AV_NOPTS_VALUE) 0L else it }

    /** Goes to [us] microseconds from the start, exactly. */
    fun seek(us: Long) {
        val c = codec ?: return
        val base = format.streams(stream).time_base()
        val at = us * base.den() / base.num() / 1_000_000 + first
        // MP3s remember some of what came before, so start a little early and drop that.
        val early = (at - base.den().toLong() / base.num() / 10).coerceAtLeast(first)
        av_seek_frame(format, stream, early, AVSEEK_FLAG_BACKWARD)
        avcodec_flush_buffers(c)
        swr?.let { swr_free(it) }
        swr = null
        sent = false
        rested = false
        skipTo = us
    }

    /** Reads the next piece into [left] and [right]. False when the song's over. */
    fun read(): Boolean {
        val c = codec ?: return false
        while (true) {
            if (avcodec_receive_frame(c, frame) == 0) {
                if (convert()) return true
                continue
            }
            if (sent) return rest()
            while (true) {
                val r = av_read_frame(format, packet)
                if (r < 0) {
                    avcodec_send_packet(c, null)
                    sent = true
                    break
                }
                val ours = packet.stream_index() == stream
                // A damaged piece is skipped; the rest of the song still plays.
                if (ours) avcodec_send_packet(c, packet)
                av_packet_unref(packet)
                if (ours) break
            }
        }
    }

    private var planes: Array<FloatPointer>? = null
    private var room = 0

    /** The last few samples, still in the resampler: without them there'd be a tick between songs. */
    private fun rest(): Boolean {
        val s = swr ?: return false
        if (rested || skipTo > 0) return false
        rested = true
        val end = atUs + count * 1_000_000L / outRate
        val got = pull(s, null, 0)
        if (got <= 0) return false
        count = got
        atUs = end
        return true
    }

    private var rested = false

    /** Runs [n] samples through the resampler, into [left] and [right]. */
    private fun pull(s: SwrContext, from: PointerPointer<*>?, n: Int): Int {
        val most = swr_get_out_samples(s, n)
        if (most <= 0) return 0
        if (room < most) {
            planes?.forEach { it.close() }
            planes = Array(2) { FloatPointer(most.toLong()) }
            room = most
        }
        val out = planes!!
        val got = PointerPointer<Pointer>(2).use { p ->
            p.put(0, out[0]).put(1, out[1])
            swr_convert(s, p, most, from, n)
        }
        if (got <= 0) return 0
        if (left.size < got) {
            left = FloatArray(got)
            right = FloatArray(got)
        }
        out[0].position(0).get(left, 0, got)
        out[1].position(0).get(right, 0, got)
        if (mono) for (i in 0 until got) { left[i] *= Even; right[i] *= Even }
        return got
    }

    private fun convert(): Boolean {
        val got = pull(converter(), frame.extended_data(), frame.nb_samples())
        if (got <= 0) return false
        count = got
        val base = format.streams(stream).time_base()
        val pts = frame.best_effort_timestamp()
        atUs = if (pts == AV_NOPTS_VALUE) atUs else (pts - first) * 1_000_000 * base.num() / base.den()
        // Straight after a jump: drop what's before the place that was asked for.
        if (skipTo > 0) {
            val drop = ((skipTo - atUs) * outRate / 1_000_000).coerceAtLeast(0)
            if (drop >= got) return false
            if (drop > 0) {
                left.copyInto(left, 0, drop.toInt(), got)
                right.copyInto(right, 0, drop.toInt(), got)
                count = got - drop.toInt()
                atUs = skipTo
            }
            skipTo = 0
        }
        return true
    }

    private fun freeFrames() {
        av_packet_free(packet)
        av_frame_free(frame)
    }

    override fun close() {
        if (closed) return
        closed = true
        planes?.forEach { it.close() }
        swr?.let { swr_free(it) }
        codec?.let { avcodec_free_context(it) }
        freeFrames()
        avformat_close_input(format)
    }

    companion object {
        /** FFmpeg turns a single channel down by 3 dB on its way to two. */
        private const val Even = 1.4142135f

        init {
            av_log_set_level(AV_LOG_ERROR - 8)
        }
    }
}
