package com.rigatoni534.pastaplayer.sync

import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** The device answered, and had no cover to give. */
class NoCover : IOException("No cover")

/**
 * How long before a cover that didn't come is asked for again, after [failures] tries in a row.
 * [missing]: its device said it has none, which can be so only for a moment. [here]: its device is
 * answering; while it isn't, there's little point (and it's asked again as soon as it is).
 */
fun coverWait(failures: Int, missing: Boolean, here: Boolean): Long = when {
    missing -> if (failures <= 1) 5_000L else if (failures == 2) 30_000L else 5 * 60_000L
    !here -> 60_000L
    else -> (1_000L shl (failures - 1).coerceIn(0, 5)).coerceAtMost(30_000L)
}

/** Stops a device that isn't answering from being asked over and over: after each failure, longer. */
class CoverGate(private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private class Shut(val times: Int, val until: Long)

    private val shut = ConcurrentHashMap<String, Shut>()

    fun blocked(device: String): Boolean = shut[device]?.let { now() < it.until } == true

    fun failed(device: String) {
        // Several asked at once and all failed: that's one failure.
        if (blocked(device)) return
        val times = (shut[device]?.times ?: 0) + 1
        shut[device] = Shut(times, now() + (1_000L shl times.coerceAtMost(6)).coerceAtMost(60_000L))
    }

    fun worked(device: String) {
        shut.remove(device)
    }
}

/** Covers kept on disk, the longest unused going first once there's more than [limit] bytes. */
class CoverCache(private val dir: File, private val limit: Long = 48L * 1024 * 1024) {
    private fun file(name: String) = File(dir, name.replace(Regex("[^A-Za-z0-9-]"), "_"))

    @Synchronized
    fun get(name: String): ByteArray? {
        val f = file(name)
        if (!f.isFile) return null
        f.setLastModified(System.currentTimeMillis())
        return runCatching { f.readBytes() }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    @Synchronized
    fun put(name: String, bytes: ByteArray) {
        if (bytes.size > limit / 4) return
        runCatching {
            dir.mkdirs()
            file(name).writeBytes(bytes)
            val files = dir.listFiles().orEmpty().sortedBy { it.lastModified() }
            var all = files.sumOf { it.length() }
            for (f in files) {
                if (all <= limit) break
                all -= f.length()
                f.delete()
            }
        }
    }
}

/**
 * Covers from other devices: from the disk if they've come before, or else a few at a time, in the
 * order they were asked for. Ones that scroll away before their turn are cancelled, so what's on
 * screen comes first.
 */
class Covers(private val cache: CoverCache, val gate: CoverGate = CoverGate(), atOnce: Int = 3) {
    private val line = Semaphore(atOnce)

    /** [name]'s cover from [device], which [ask] fetches (null: it has none). */
    suspend fun get(device: String, name: String, ask: () -> ByteArray?): ByteArray {
        cache.get(name)?.let { return it }
        return line.withPermit {
            cache.get(name) ?: run {
                if (gate.blocked(device)) throw IOException("Not answering")
                val bytes = try {
                    ask()
                } catch (e: IOException) {
                    gate.failed(device)
                    throw e
                }
                gate.worked(device)
                (bytes ?: throw NoCover()).also { cache.put(name, it) }
            }
        }
    }
}
