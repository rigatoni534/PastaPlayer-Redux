package com.rigatoni534.pastaplayer.lyrics

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SeekableByteChannel
import java.nio.charset.Charset

/**
 * Finds lyrics stored inside a song file, without decoding any audio. Knows ID3v2 (MP3, and FLAC
 * or WAV files that carry one up front), FLAC and Ogg (Vorbis, Opus) comments, and MP4 / M4A.
 * Reads only the tag areas, skipping over cover art and audio.
 */
object LyricsTags {
    /** Tag fields that hold lyrics, besides ID3's own frames. */
    private val lyricKeys = setOf("LYRICS", "UNSYNCEDLYRICS", "SYNCEDLYRICS", "UNSYNCED LYRICS", "LYRIC")

    /** The best lyrics in [file], synced ones first, or null if it has none. */
    fun read(file: SeekableByteChannel): Lyrics? {
        val found = runCatching { candidates(file) }.getOrDefault(emptyList())
        val parsed = found.mapNotNull { it() }
        return parsed.firstOrNull { it.synced } ?: parsed.firstOrNull()
    }

    /** Each candidate parses lazily, so a broken one doesn't spoil the rest. */
    private fun candidates(f: SeekableByteChannel): List<() -> Lyrics?> {
        val head = f.readAt(0, 12) ?: return emptyList()
        val out = ArrayList<() -> Lyrics?>()
        var audioStart = 0L
        if (head.ascii(0, 3) == "ID3") {
            val end = id3(f, out)
            audioStart = end
        }
        val next = if (audioStart == 0L) head else f.readAt(audioStart, 12) ?: return out
        when {
            next.ascii(0, 4) == "fLaC" -> flac(f, audioStart + 4, out)
            next.ascii(0, 4) == "OggS" -> ogg(f, audioStart, out)
            next.ascii(4, 4) == "ftyp" -> mp4(f, audioStart, f.size(), out)
        }
        return out
    }

    private fun text(s: String): () -> Lyrics? = { LrcParser.parse(s, LyricsSource.Embedded) }

    // ---- ID3v2 ---------------------------------------------------------------------------

    /** Collects lyrics frames; returns where the tag ends. */
    private fun id3(f: SeekableByteChannel, out: MutableList<() -> Lyrics?>): Long {
        val h = f.readAt(0, 10) ?: return 0
        val major = h[3].toInt()
        val flags = h[5].toInt()
        val size = synchsafe(h, 6)
        val end = 10L + size + if (flags and 0x10 != 0) 10 else 0
        if (major !in 2..4) return end
        val tagUnsync = flags and 0x80 != 0
        var pos = 10L
        if (flags and 0x40 != 0 && major >= 3) {
            val ext = f.readAt(pos, 4) ?: return end
            pos += if (major == 4) synchsafe(ext, 0) else 4 + ext.int(0)
        }
        val idLen = if (major == 2) 3 else 4
        val headLen = if (major == 2) 6 else 10
        val tagEnd = 10L + size
        fun plainSize(fh: ByteArray) = if (major == 2) ((fh[3].toInt() and 0xFF) shl 16) or ((fh[4].toInt() and 0xFF) shl 8) or (fh[5].toInt() and 0xFF) else fh.int(4)
        // ID3v2.4 sizes are "synchsafe", but plenty of taggers (iTunes among them) write them the
        // v2.3 way. Read them both ways and keep whichever walks the tag cleanly.
        val plain = major != 4 || (!walks(f, pos, tagEnd, headLen, idLen) { synchsafe(it, 4) } && walks(f, pos, tagEnd, headLen, idLen, ::plainSize))
        while (pos + headLen <= tagEnd) {
            val fh = f.readAt(pos, headLen) ?: break
            val id = fh.ascii(0, idLen)
            if (!validId(id)) break
            val len = if (plain) plainSize(fh) else synchsafe(fh, 4)
            if (len <= 0 || pos + headLen + len > tagEnd + 10) break
            val wanted = id in setOf("USLT", "ULT", "SYLT", "SLT", "TXXX", "TXX")
            // Lyrics are text; anything this big is a picture or junk.
            if (wanted && len < 2_000_000) {
                val fflags = if (major >= 3) ((fh[8].toInt() and 0xFF) shl 8) or (fh[9].toInt() and 0xFF) else 0
                var data = f.readAt(pos + headLen, len)
                val compressed = if (major == 4) fflags and 0x0008 != 0 else fflags and 0x0080 != 0
                val encrypted = if (major == 4) fflags and 0x0004 != 0 else fflags and 0x0040 != 0
                if (data != null && !compressed && !encrypted) {
                    if (major == 4 && fflags and 0x0001 != 0 && data.size > 4) data = data.copyOfRange(4, data.size)
                    if (tagUnsync || (major == 4 && fflags and 0x0002 != 0)) data = resync(data)
                    val d = data
                    when (id) {
                        "USLT", "ULT" -> out += { uslt(d)?.let { LrcParser.parse(it, LyricsSource.Embedded) } }
                        "SYLT", "SLT" -> out.add(0) { sylt(d) { mpegFrameMs(f, end) } }
                        else -> txxx(d)?.let { out += text(it) }
                    }
                }
            }
            pos += headLen + len
        }
        return end
    }

    private fun validId(id: String) = id.isNotEmpty() && id.all { it in 'A'..'Z' || it in '0'..'9' }

    /** True if frames sized by [sizeOf] lead cleanly from [start] to the padding or the end of the tag. */
    private fun walks(f: SeekableByteChannel, start: Long, end: Long, headLen: Int, idLen: Int, sizeOf: (ByteArray) -> Int): Boolean {
        var pos = start
        var frames = 0
        while (pos + headLen <= end) {
            val fh = f.readAt(pos, headLen) ?: return false
            if (fh[0] == 0.toByte()) {
                // Padding runs to the end of the tag and is all zeros; zeros inside a picture aren't padding.
                val rest = f.readAt(pos, minOf(end - pos, 1_000_000L).toInt()) ?: return false
                return frames > 0 && rest.all { it == 0.toByte() }
            }
            if (!validId(fh.ascii(0, idLen))) return false
            val len = sizeOf(fh)
            if (len <= 0 || pos + headLen + len > end) return false
            pos += headLen + len
            frames++
        }
        return frames > 0 && pos <= end
    }

    /**
     * Lyrics from one tag frame as the player's own reader hands it over: ID3 USLT / SYLT data,
     * or a text field (TXXX, Vorbis comment, MP4) whose name says it's lyrics.
     */
    fun fromFrame(id: String, data: ByteArray): Lyrics? = runCatching {
        when (id) {
            "USLT", "ULT" -> uslt(data)?.let { LrcParser.parse(it, LyricsSource.Embedded) }
            "SYLT", "SLT" -> sylt(data)
            else -> null
        }
    }.getOrNull()

    fun fromText(name: String?, text: String?): Lyrics? =
        if (text.isNullOrBlank() || name == null || name.trim().uppercase() !in lyricKeys + "USLT") null
        else LrcParser.parse(text, LyricsSource.Embedded)

    private fun uslt(d: ByteArray): String? {
        if (d.size < 5) return null
        val enc = d[0].toInt()
        // encoding, 3-letter language, a description, then the lyrics.
        val (_, after) = terminated(d, 4, enc)
        return decode(d, after, d.size, enc).trimEnd('\u0000')
    }

    private fun txxx(d: ByteArray): String? {
        if (d.size < 2) return null
        val enc = d[0].toInt()
        val (desc, after) = terminated(d, 1, enc)
        if (desc.trim().uppercase() !in lyricKeys) return null
        return decode(d, after, d.size, enc).trimEnd('\u0000')
    }

    /** Synchronised lyrics: text pieces each with a time in milliseconds. */
    /**
     * [frameMs] is how long one MPEG audio frame lasts, for lyrics timed in frames instead of
     * milliseconds (some lyrics apps write them that way); null when it can't be worked out.
     */
    private fun sylt(d: ByteArray, frameMs: () -> Double? = { null }): Lyrics? {
        if (d.size < 7) return null
        val enc = d[0].toInt()
        // Times in milliseconds (2), or in MPEG frames (1), which need the frame length.
        val scale = when (d[4].toInt()) {
            2 -> 1.0
            1 -> frameMs() ?: return null
            else -> return null
        }
        var (_, pos) = terminated(d, 6, enc)
        val pieces = ArrayList<LyricWord>()
        while (pos < d.size) {
            val (t, after) = terminated(d, pos, enc)
            if (after + 4 > d.size) break
            pieces += LyricWord(((d.int(after).toLong() and 0xFFFFFFFFL) * scale).toLong(), t)
            pos = after + 4
        }
        if (pieces.isEmpty()) return null
        // Either one piece per line, or syllables where a newline starts each line.
        val grouped = pieces.any { it.text.startsWith("\n") || it.text.startsWith("\r") }
        val lines = if (!grouped) pieces.map { LyricLine(it.startMs, it.text.trim()) }
        else buildList {
            var cur = ArrayList<LyricWord>()
            fun flush() {
                if (cur.isNotEmpty()) add(LyricLine(cur.first().startMs, cur.joinToString("") { it.text }.trim(), cur.toList()))
                cur = ArrayList()
            }
            for (p in pieces) {
                if (p.text.startsWith("\n") || p.text.startsWith("\r")) flush()
                cur += p.copy(text = p.text.trimStart('\n', '\r'))
            }
            flush()
        }
        val lrc = lines.joinToString("\n") { "[${stamp(it.startMs)}]${it.text}" }
        // Re-run through the parser for its break handling, then put the word timings back.
        val parsed = LrcParser.parse(lrc, LyricsSource.Embedded) ?: return null
        val byStart = lines.groupBy { it.startMs }
        return parsed.copy(lines = parsed.lines.map { l -> byStart[l.startMs]?.firstOrNull { it.text == l.text }?.let { l.copy(words = it.words) } ?: l })
    }

    /** How long one frame of the MP3 after the tag lasts, from its first frame header. */
    private fun mpegFrameMs(f: SeekableByteChannel, audioStart: Long): Double? {
        val buf = f.readAt(audioStart, minOf(65_536L, f.size() - audioStart).toInt().coerceAtLeast(0)) ?: return null
        for (i in 0 until buf.size - 3) {
            val b1 = buf[i].toInt() and 0xFF
            val b2 = buf[i + 1].toInt() and 0xFF
            if (b1 != 0xFF || b2 and 0xE0 != 0xE0) continue
            val version = (b2 shr 3) and 3 // 3 = MPEG-1, 2 = MPEG-2, 0 = MPEG-2.5
            val layer = (b2 shr 1) and 3 // 1 = III, 2 = II, 3 = I
            val rateIndex = ((buf[i + 2].toInt() and 0xFF) shr 2) and 3
            if (version == 1 || layer == 0 || rateIndex == 3) continue
            val base = intArrayOf(44_100, 48_000, 32_000)[rateIndex]
            val rate = when (version) { 3 -> base; 2 -> base / 2; else -> base / 4 }
            val samples = when (layer) { 3 -> 384; 2 -> 1152; else -> if (version == 3) 1152 else 576 }
            return samples * 1000.0 / rate
        }
        return null
    }

    private fun stamp(ms: Long) = "%02d:%02d.%03d".format(ms / 60_000, ms / 1000 % 60, ms % 1000)

    private fun resync(d: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(d.size)
        var i = 0
        while (i < d.size) {
            out.write(d[i].toInt())
            if (d[i] == 0xFF.toByte() && i + 1 < d.size && d[i + 1] == 0.toByte()) i++
            i++
        }
        return out.toByteArray()
    }

    private fun charset(enc: Int): Charset = when (enc) {
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> Charsets.ISO_8859_1
    }

    private fun decode(d: ByteArray, from: Int, to: Int, enc: Int): String =
        if (from >= to) "" else String(d, from, to - from, charset(enc))

    /** A null-terminated string at [from] and where the data after it starts. */
    private fun terminated(d: ByteArray, from: Int, enc: Int): Pair<String, Int> {
        val wide = enc == 1 || enc == 2
        var i = from
        if (wide) {
            while (i + 1 < d.size && !(d[i] == 0.toByte() && d[i + 1] == 0.toByte())) i += 2
            return decode(d, from, minOf(i, d.size), enc) to minOf(i + 2, d.size)
        }
        while (i < d.size && d[i] != 0.toByte()) i++
        return decode(d, from, i, enc) to minOf(i + 1, d.size)
    }

    private fun synchsafe(b: ByteArray, at: Int): Int =
        ((b[at].toInt() and 0x7F) shl 21) or ((b[at + 1].toInt() and 0x7F) shl 14) or
            ((b[at + 2].toInt() and 0x7F) shl 7) or (b[at + 3].toInt() and 0x7F)

    // ---- Vorbis comments (FLAC, Ogg) ---------------------------------------------------

    private fun flac(f: SeekableByteChannel, start: Long, out: MutableList<() -> Lyrics?>) {
        var pos = start
        repeat(64) {
            val h = f.readAt(pos, 4) ?: return
            val last = h[0].toInt() and 0x80 != 0
            val type = h[0].toInt() and 0x7F
            val len = ((h[1].toInt() and 0xFF) shl 16) or ((h[2].toInt() and 0xFF) shl 8) or (h[3].toInt() and 0xFF)
            if (type == 4) {
                f.readAt(pos + 4, len)?.let { comments(it, 0, out) }
                return
            }
            if (last) return
            pos += 4 + len
        }
    }

    private fun comments(d: ByteArray, from: Int, out: MutableList<() -> Lyrics?>) {
        val b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN)
        b.position(from)
        val vendor = b.int
        if (vendor < 0 || vendor > b.remaining()) return
        b.position(b.position() + vendor)
        val count = b.int
        repeat(count.coerceIn(0, 10_000)) {
            if (b.remaining() < 4) return
            val len = b.int
            if (len < 0 || len > b.remaining()) return
            val s = String(d, b.position(), len, Charsets.UTF_8)
            b.position(b.position() + len)
            val eq = s.indexOf('=')
            if (eq > 0 && s.substring(0, eq).uppercase() in lyricKeys) out += text(s.substring(eq + 1))
        }
    }

    /** Puts the second Ogg packet (the comment header) back together from its pages. */
    private fun ogg(f: SeekableByteChannel, start: Long, out: MutableList<() -> Lyrics?>) {
        var pos = start
        var packets = 0
        val packet = java.io.ByteArrayOutputStream()
        repeat(4096) {
            val h = f.readAt(pos, 27) ?: return
            if (h.ascii(0, 4) != "OggS") return
            val segs = h[26].toInt() and 0xFF
            val table = f.readAt(pos + 27, segs) ?: return
            var dataPos = pos + 27 + segs
            for (s in table) {
                val len = s.toInt() and 0xFF
                if (packets == 1) {
                    f.readAt(dataPos, len)?.let { packet.write(it) } ?: return
                    if (packet.size() > 16_000_000) return
                }
                dataPos += len
                if (len < 255) {
                    packets++
                    if (packets == 2) {
                        val p = packet.toByteArray()
                        when {
                            p.size > 7 && p[0] == 3.toByte() && p.ascii(1, 6) == "vorbis" -> comments(p, 7, out)
                            p.size > 8 && p.ascii(0, 8) == "OpusTags" -> comments(p, 8, out)
                        }
                        return
                    }
                }
            }
            pos = dataPos
        }
    }

    // ---- MP4 / M4A ---------------------------------------------------------------------

    private fun mp4(f: SeekableByteChannel, from: Long, to: Long, out: MutableList<() -> Lyrics?>) {
        var pos = from
        while (pos + 8 <= to) {
            val h = f.readAt(pos, 8) ?: return
            var size = h.int(0).toLong() and 0xFFFFFFFFL
            val type = h.ascii(4, 4)
            var header = 8L
            if (size == 1L) {
                size = ByteBuffer.wrap(f.readAt(pos + 8, 8) ?: return).long
                header = 16
            } else if (size == 0L) size = to - pos
            if (size < header) return
            when (type) {
                "moov", "udta", "ilst" -> mp4(f, pos + header, pos + size, out)
                "meta" -> mp4(f, pos + header + 4, pos + size, out) // a "full" box: 4 bytes of version and flags
                "\u00A9lyr" -> {
                    // Inside: a "data" box with type and locale words, then the text.
                    val d = f.readAt(pos + header, (size - header).toInt().coerceAtMost(4_000_000))
                    if (d != null && d.size > 16 && d.ascii(4, 4) == "data") {
                        val s = String(d, 16, d.size - 16, Charsets.UTF_8)
                        out += text(s)
                    }
                }
            }
            pos += size
        }
    }

    // ---- bits --------------------------------------------------------------------------

    private fun SeekableByteChannel.readAt(pos: Long, len: Int): ByteArray? {
        if (len < 0 || pos < 0 || pos + len > size()) return null
        val b = ByteBuffer.allocate(len)
        position(pos)
        while (b.hasRemaining()) if (read(b) <= 0) return null
        return b.array()
    }

    private fun ByteArray.ascii(at: Int, len: Int): String =
        if (at + len > size) "" else String(this, at, len, Charsets.ISO_8859_1)

    private fun ByteArray.int(at: Int): Int =
        ((this[at].toInt() and 0xFF) shl 24) or ((this[at + 1].toInt() and 0xFF) shl 16) or
            ((this[at + 2].toInt() and 0xFF) shl 8) or (this[at + 3].toInt() and 0xFF)
}
