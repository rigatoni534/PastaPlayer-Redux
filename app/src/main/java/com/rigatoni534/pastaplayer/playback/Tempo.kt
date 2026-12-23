package com.rigatoni534.pastaplayer.playback

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/** How fast songs are, in beats per minute: from their tags, or worked out from the sound. */
@OptIn(UnstableApi::class)
object Tempo {
    /** Known tempos by media id (0: couldn't be worked out). Compose state. */
    private val known = mutableStateMapOf<String, Float>()
    private val one = Mutex()

    fun of(mediaId: String): Float? = known[mediaId]?.takeIf { it > 0f }

    /** A BPM tag the player read as it opened the song (ID3 TBPM, Vorbis BPM). Main thread. */
    fun fromPlayer(mediaId: String?, tracks: Tracks) {
        mediaId ?: return
        for (group in tracks.groups) for (i in 0 until group.length) {
            val meta = group.getTrackFormat(i).metadata ?: continue
            for (k in 0 until meta.length()) {
                val text = when (val e = meta.get(k)) {
                    is TextInformationFrame -> if (e.id == "TBPM" || e.id == "TBP") e.values.firstOrNull() else null
                    is VorbisComment -> if (e.key.equals("BPM", true) || e.key.equals("TEMPO", true)) e.value else null
                    else -> null
                }
                tagged(text)?.let {
                    known[mediaId] = it
                    return
                }
            }
        }
    }

    internal fun tagged(text: String?): Float? = text?.trim()?.replace(',', '.')?.toFloatOrNull()?.takeIf { it in 30f..300f }

    /** Works out the tempo of the song at [uri] if it isn't known, by listening to half a minute of it. */
    suspend fun find(context: Context, mediaId: String, uri: Uri) {
        if (mediaId in known) return
        val prefs = context.getSharedPreferences("tempo", Context.MODE_PRIVATE)
        one.withLock {
            if (mediaId in known) return
            val saved = withContext(Dispatchers.IO) { prefs.getFloat(mediaId, -1f) }
            val bpm = if (saved >= 0f) saved else withContext(Dispatchers.Default) {
                runCatching { listen(context, uri) }.onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    Log.i("Tempo", "Couldn't work out the tempo", it)
                }.getOrNull() ?: 0f
            }
            if (saved < 0f) prefs.edit().putFloat(mediaId, bpm).apply()
            if (mediaId !in known) known[mediaId] = bpm
        }
    }

    /** Listens to ~30 s from a third of the way in, down to how loud each hundredth of a second is. */
    private suspend fun listen(context: Context, uri: Uri): Float? {
        val envelope = ArrayList<Float>()
        var sum = 0.0
        var count = 0
        var low = 0f
        val heard = SongDecoder.decode(context, uri, startAt = { if (it > 60_000_000L) it / 3 else 0L }) { chunk ->
            val window = chunk.rate / Rate
            // Mostly the low end (a one-pole filter around 200 Hz): that's where the beat is.
            val k = (1f - exp(-2f * Math.PI.toFloat() * 200f / chunk.rate))
            for (i in 0 until chunk.count) {
                val v = chunk.left[i]
                low += (v - low) * k
                sum += low * low + 0.15f * v * v
                if (++count == window) {
                    envelope += (sum / window).toFloat()
                    sum = 0.0
                    count = 0
                }
            }
            envelope.size < 30 * Rate
        }
        return if (heard) estimate(envelope.toFloatArray(), Rate.toFloat()) else null
    }

    private const val Rate = 100

    /**
     * The tempo of a loudness curve sampled [rate] times a second, or null if there's no steady beat.
     * Takes the sudden rises (drum hits), finds the spacing at which they line up with themselves
     * best, and leans toward 120 BPM to choose between a tempo and its half or double.
     */
    fun estimate(energy: FloatArray, rate: Float): Float? {
        if (energy.size < rate * 8) return null
        val sharp = FloatArray(energy.size)
        for (i in 1 until energy.size) sharp[i] = (ln(1e-6f + energy[i]) - ln(1e-6f + energy[i - 1])).coerceIn(0f, 4f) * kotlin.math.sqrt(energy[i])
        // Softened a little: beats rarely land exactly on a sample, and would miss each other.
        val rise = FloatArray(energy.size) { i -> (sharp[maxOf(i - 1, 0)] + 2 * sharp[i] + sharp[minOf(i + 1, sharp.lastIndex)]) / 4f }
        val mean = rise.average().toFloat()
        if (mean <= 0f) return null
        for (i in rise.indices) rise[i] -= mean
        fun match(lag: Int): Float {
            var s = 0f
            for (i in lag until rise.size) s += rise[i] * rise[i - lag]
            return s / (rise.size - lag)
        }
        val self = match(0)
        if (self <= 0f) return null
        val from = (rate * 60f / 200f).toInt()
        val to = (rate * 60f / 60f).toInt()
        val corr = FloatArray(to * 2 + 3) { if (it >= from - 1) match(it) / self else 0f }
        var best = 0
        var bestScore = 0f
        for (lag in from..to) {
            val bpm = 60f * rate / lag
            val octaves = ln(bpm / 120f) / ln(2f)
            // Beats also line up two beats apart (either side, as the lag is rounded).
            val twice = maxOf(corr[lag * 2 - 1], corr[lag * 2], corr[lag * 2 + 1])
            val score = (corr[lag] + 0.5f * twice) * exp(-0.5f * (octaves / 0.8f) * (octaves / 0.8f))
            if (score > bestScore) {
                bestScore = score
                best = lag
            }
        }
        if (best == 0 || bestScore < 0.08f) return null
        // Just as strong at half the spacing: those are beats too, and the song is twice as fast.
        val half = (best / 2 - 1..best / 2 + 1).filter { it >= from }.maxByOrNull { corr[it] }
        if (half != null && corr[half] >= 0.75f * corr[best]) best = half
        // The peak between samples, for a finer answer.
        val a = corr[best - 1]
        val b = corr[best]
        val d = corr[best + 1]
        val bend = a - 2 * b + d
        val shift = if (abs(bend) > 1e-9f) (0.5f * (a - d) / bend).coerceIn(-0.5f, 0.5f) else 0f
        return 60f * rate / (best + shift)
    }
}
