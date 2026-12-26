package com.rigatoni534.pastaplayer.playback

import android.content.Context
import android.net.Uri
import android.os.Process
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * How a song hits, all the way through: its [kicks] (the drum and the bass, each a jump to 1 that
 * dies away again) and its [energy] (how full it is there, from its quietest part to its loudest),
 * [Pulse.StepMs] apart.
 */
class PulseMap internal constructor(private val kicks: ByteArray, private val energy: ByteArray) {
    /** How hard the beat's hitting at [ms], 0..1. */
    fun kick(ms: Long): Float = at(kicks, ms)

    /** How much is going on around [ms], 0..1. */
    fun energy(ms: Long): Float = at(energy, ms)

    private fun at(a: ByteArray, ms: Long): Float {
        val i = (ms / Pulse.StepMs).toInt()
        if (ms < 0 || i >= a.size) return 0f
        val x = (a[i].toInt() and 255) / 255f
        val y = (a[minOf(i + 1, a.size - 1)].toInt() and 255) / 255f
        return x + (y - x) * (ms % Pulse.StepMs) / Pulse.StepMs
    }

    fun energy(from: Long, to: Long): Float = average(from, to, ::energy)

    /** How much of a beat there is between [from] and [to], 0..1: hard hits a couple of times a second are a 1. */
    fun drive(from: Long, to: Long): Float {
        var hits = 0f
        var last = 1f
        for (ms in from..max(from, to) step Pulse.StepMs) {
            val k = kick(ms)
            if (k > last + 0.15f) hits += k
            last = k
        }
        return (hits / ((to - from).coerceAtLeast(500) / 1000f) / 1.7f).coerceIn(0f, 1f)
    }

    private fun average(from: Long, to: Long, of: (Long) -> Float): Float {
        var sum = 0f
        var n = 0
        for (ms in from..max(from, to) step 100L) {
            sum += of(ms)
            n++
        }
        return sum / n
    }

    internal fun toBytes(): ByteArray = byteArrayOf(Version) + kicks + energy

    internal companion object {
        const val Version: Byte = 1

        fun fromBytes(b: ByteArray): PulseMap? {
            if (b.size < 3 || b[0] != Version || b.size % 2 == 0) return null
            val n = b.size / 2
            return PulseMap(b.copyOfRange(1, 1 + n), b.copyOfRange(1 + n, 1 + 2 * n))
        }
    }
}

/** Feels a song's pulse ahead of time, by listening to its file, for what moves with the music. */
object Pulse {
    const val StepMs = 20L
    private const val Keep = 300

    private val memory = LruCache<String, PulseMap>(8)

    /** One song at a time, on a thread that gets out of the music's way. */
    private val thread = Executors.newSingleThreadExecutor { work ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            work.run()
        }, "pasta-pulse").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    fun known(mediaId: String): PulseMap? = memory.get(mediaId)

    /** The pulse of the song at [uri], or null if it can't be read. Takes a moment the first time. */
    suspend fun of(context: Context, mediaId: String, uri: Uri): PulseMap? = memory.get(mediaId) ?: withContext(thread) {
        memory.get(mediaId)?.let { return@withContext it }
        val dir = File(context.cacheDir, "pulse")
        val file = File(dir, mediaId.filter { it.isLetterOrDigit() || it == '-' })
        val kept = runCatching { if (file.exists()) PulseMap.fromBytes(file.readBytes()) else null }.getOrNull()
        val map = kept ?: try {
            feel(context, uri)?.also { p ->
                runCatching {
                    dir.mkdirs()
                    file.writeBytes(p.toBytes())
                    val all = dir.listFiles().orEmpty()
                    if (all.size > Keep) all.sortedBy { it.lastModified() }.take(all.size - Keep).forEach { it.delete() }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.i("Pulse", "Couldn't feel the song's pulse", e)
            null
        }
        map?.also { memory.put(mediaId, it) }
    }

    private suspend fun feel(context: Context, uri: Uri): PulseMap? {
        val low = ArrayList<Float>()
        val all = ArrayList<Float>()
        var a = 0f
        var b = 0f
        var sumLow = 0.0
        var sumAll = 0.0
        var count = 0
        val ok = SongDecoder.decode(context, uri) { chunk ->
            val window = (chunk.rate * StepMs / 1000).toInt().coerceAtLeast(1)
            // Two one-pole filters at 130 Hz: the kick and the bass, and not much else.
            val k = 1f - exp(-2f * Math.PI.toFloat() * 130f / chunk.rate)
            if (low.isEmpty() && count == 0) repeat((chunk.atUs / 1000 / StepMs).coerceIn(0, 50).toInt()) {
                low += 0f
                all += 0f
            }
            for (i in 0 until chunk.count) {
                val v = (chunk.left[i] + chunk.right[i]) / 2
                a += (v - a) * k
                b += (a - b) * k
                sumLow += b * b
                sumAll += v * v
                if (++count >= window) {
                    low += sqrt(sumLow / window).toFloat()
                    all += sqrt(sumAll / window).toFloat()
                    sumLow = 0.0
                    sumAll = 0.0
                    count = 0
                }
            }
            // Nobody reads along to a two-hour mix.
            low.size < 20 * 60 * 1000 / StepMs
        }
        if (!ok || low.size < 50) return null
        return measure(low.toFloatArray(), all.toFloatArray())
    }

    /** Works out the kicks and the energy from how loud the [low] end and [all] of it are, [StepMs] apart. */
    internal fun measure(low: FloatArray, all: FloatArray): PulseMap {
        val n = low.size
        // A hit is a sudden rise, next to how loud the low end gets around there (2 s either way).
        val top = FloatArray(n)
        var peak = 0f
        val fall = exp(-1f / 100f)
        for (i in 0 until n) { peak = max(low[i], peak * fall); top[i] = peak }
        peak = 0f
        for (i in n - 1 downTo 0) { peak = max(low[i], peak * fall); top[i] = max(top[i], peak) }
        val floor = (low.maxOrNull() ?: 0f) * 0.12f
        val kicks = ByteArray(n)
        var level = 0f
        for (i in 0 until n) {
            val before = minOf(low[max(i - 1, 0)], low[max(i - 2, 0)], low[max(i - 3, 0)])
            val rise = (low[i] - before) / max(top[i], floor).coerceAtLeast(1e-6f)
            val hit = ((rise - 0.12f) * 1.6f).coerceIn(0f, 1f)
            level = max(hit, level * 0.87f)
            kicks[i] = (level * 255).roundToInt().toByte()
        }
        // Loudness over a second and a half, between the song's quietest tenth and its loudest.
        val half = 38
        val sums = DoubleArray(n + 1)
        for (i in 0 until n) sums[i + 1] = sums[i] + all[i].toDouble() * all[i]
        val db = FloatArray(n) { i ->
            val from = max(0, i - half)
            val to = minOf(n, i + half)
            (10 * log10((sums[to] - sums[from]) / (to - from) + 1e-9)).toFloat()
        }
        val sorted = db.sortedArray()
        val high = sorted[(n * 0.95f).toInt().coerceAtMost(n - 1)]
        // A song that's as loud all through is just loud: small differences aren't quiet parts.
        val quiet = minOf(sorted[n / 10], high - 12f)
        val energy = ByteArray(n) { i -> (((db[i] - quiet) / (high - quiet)).coerceIn(0f, 1f) * 255).roundToInt().toByte() }
        return PulseMap(kicks, energy)
    }
}
