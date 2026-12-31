package com.rigatoni534.pastaplayer.lyrics

import com.rigatoni534.pastaplayer.playback.SoundFile
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.abs

/** args: jam <dir> | lrc <dir> [name filter]. Prints how far words (jam) or hidden lines (lrc) are from where they should be. */
class Song(val name: String, val file: File, val lines: List<Triple<Long, Long, String>>, val truth: List<Long>?)

fun hearing(f: File): Pair<Hearing, Long> {
    keptHearing(f)?.let { return it }
    var ear: VoiceEar? = null
    var n = 0L
    var rate = 1
    SoundFile(f).use { s ->
        s.startSound()
        rate = s.rate
        val e = VoiceEar(rate).also { ear = it }
        while (s.read()) {
            if (n == 0L) { val w = (s.atUs * rate / 1_000_000).coerceIn(0, rate.toLong()).toInt(); if (w > 0) e.hear(FloatArray(w), FloatArray(w), w) }
            e.hear(s.left, s.right, s.count)
            n += s.count
        }
    }
    return (ear!!.finish() to n * 1000 / rate).also { keepHearing(f, it) }
}

fun jam(dir: File) = File(dir, "mp3").listFiles()!!.filter { it.extension == "mp3" }.sorted().map { f ->
    val b = f.nameWithoutExtension
    val t = File(dir, "words/$b.csv").readLines().drop(1).filter { it.isNotBlank() }.map { (it.substringBefore(',').toDouble() * 1000).toLong() }
    val l = File(dir, "lines/$b.csv").readLines().drop(1).filter { it.isNotBlank() }.map { r -> r.split(',', limit = 3).let { Triple((it[0].toDouble() * 1000).toLong(), (it[1].toDouble() * 1000).toLong(), it[2].trim().removeSurrounding("\"").replace("\"\"", "\"")) } }
    Song(b, f, l, t)
}

fun lrc(dir: File, only: Regex) = dir.walk().filter { it.extension == "mp3" && only.containsMatchIn(it.path) && File(it.path.dropLast(4) + ".lrc").exists() }.sorted().mapNotNull { f ->
    val ly = LrcParser.parse(File(f.path.dropLast(4) + ".lrc").readText(), LyricsSource.Embedded) ?: return@mapNotNull null
    if (!ly.synced) return@mapNotNull null
    val l = ly.lines.indices.filter { !ly.lines[it].isBreak }.map { i -> Triple(ly.lines[i].startMs, ly.endOf(i, 0), ly.lines[i].text) }
    if (l.size < 8) null else Song(f.nameWithoutExtension, f, l, null)
}.toList()

fun q(l: List<Long>, p: Double) = if (l.isEmpty()) -1 else l.sorted()[((l.size - 1) * p).toInt()]
fun pct(l: List<Long>, ms: Long) = if (l.isEmpty()) 0 else (100.0 * l.count { it <= ms } / l.size).toInt()
fun stamp(ms: Long) = "[%02d:%02d.%02d]".format(java.util.Locale.ROOT, ms / 60000, ms / 1000 % 60, ms / 10 % 100)

fun main(args: Array<String>) {
    val dir = File(args[1])
    if (args[0] == "pasta") return pasta(dir)
    val only = System.getProperty("only")?.let { Regex(it) }
    val songs = (if (args[0] == "jam") jam(dir) else lrc(dir, Regex(args.getOrElse(2) { "." }))).filter { only == null || only.containsMatchIn(it.name) }
    val threads = System.getProperty("threads", "4").toInt()
    val pool = Executors.newFixedThreadPool(threads)
    val t0 = System.nanoTime()
    val verbose = System.getProperty("v") != null
    val setup = bench(songs, pool)
    val out = songs.map { s ->
        pool.submit(Callable {
            val (h, ms) = hearing(s.file)
            val rnd = java.util.Random(s.name.hashCode().toLong())
            // Whole lines, as they'd really come.
            fun lyricsOf(l: List<Pair<Long, String>>, end: Long) = LrcParser.parse(l.joinToString("\n") { stamp(it.first.coerceAtLeast(0)) + it.second } + "\n" + stamp(end), LyricsSource.Embedded)!!
            val last = s.lines.last().second
            val words = ArrayList<Long>()
            val sb = StringBuilder()
            if (s.truth != null) {
                val given = s.lines.map { (it.first - 50 + rnd.nextGaussian() * 100).toLong() to it.third }
                val ly = lyricsOf(given, last)
                val p = setup(h, ly, ms, s.name)
                val sync = CarbonaraSync(ly.lines, p) { ly.endOf(it, ms) }
                var n = 0
                for (i in ly.lines.indices) if (!ly.lines[i].isBreak) {
                    val all = (sync.words(i).map { it.startMs to 0 } + sync.backing(i).map { it.startMs to 1 })
                    val want = ly.lines[i].text.split(' ').filter { it.isNotBlank() }.size
                    if (all.size == want) all.forEachIndexed { k, w -> if (n + k < s.truth.size) words += abs(w.first - s.truth[n + k]) }
                    else sb.append("  ? ${ly.lines[i].text} ${all.size}\n")
                    if (verbose) sb.append("  ${ly.lines[i].text}: " + all.mapIndexed { k, w -> w.first - s.truth.getOrElse(n + k) { 0 } }.joinToString(" ") + "\n")
                    n += want
                }
            }
            // Every other line hidden in the one before it.
            val merged = ArrayList<Pair<Long, String>>()
            val hidden = ArrayList<Triple<Int, Int, Long>>()
            var i = 0
            while (i < s.lines.size) {
                val a = s.lines[i]
                val b = s.lines.getOrNull(i + 1)
                if (b != null && b.first - a.first in 600..12_000 && '(' !in a.third && '(' !in b.third && CarbonaraSync.words(a.third).isNotEmpty() && CarbonaraSync.words(b.third).isNotEmpty()) {
                    hidden += Triple(merged.size, CarbonaraSync.words(a.third).size, b.first)
                    merged += a.first to a.third.trimEnd(',', '.') + ", " + b.third
                    i += 2
                } else { merged += a.first to a.third; i++ }
            }
            val ly = lyricsOf(merged, last)
            val sync = CarbonaraSync(ly.lines, setup(h, ly, ms, s.name)) { ly.endOf(it, ms) }
            val of = ly.lines.indices.filter { !ly.lines[it].isBreak }
            val off = hidden.mapNotNull { (l, w, t) -> of.getOrNull(l)?.let { sync.words(it).getOrNull(w) }?.let { it.startMs - t } }
            val mid = q(off, .5)
            val hid = off.map { abs(it - mid) }
            val guess = CarbonaraSync(ly.lines, null) { ly.endOf(it, ms) }
            val gOff = hidden.mapNotNull { (l, w, t) -> of.getOrNull(l)?.let { guess.words(it).getOrNull(w) }?.let { it.startMs - t } }
            println("%-34s %s hidden n%d mid %d bias %d <200 %d%% <300 %d%% >1s %d%% (guess <300 %d%%)".format(s.name.takeLast(34),
                if (words.isEmpty()) "" else "words avg %d mid %d <100 %d%% <300 %d%% |".format(words.average().toLong(), q(words, .5), pct(words, 100), pct(words, 300)),
                off.size, q(hid, .5), mid, pct(hid, 200), pct(hid, 300), 100 - pct(hid, 1000), pct(gOff.map { abs(it - q(gOff, .5)) }, 300)) + (if (sb.isEmpty()) "" else "\n" + sb))
            Pair(words, hid)
        })
    }.map { it.get() }
    val w = out.flatMap { it.first }
    val hd = out.flatMap { it.second }
    fun avg(f: (Pair<List<Long>, List<Long>>) -> Double) = out.map(f).average()
    if (w.isNotEmpty()) println("WORDS per song: AAE %.0f mid %.0f <100 %.1f%% <300 %.1f%%".format(avg { it.first.average() }, avg { q(it.first, .5).toDouble() }, avg { 100.0 * it.first.count { e -> e <= 100 } / it.first.size }, avg { 100.0 * it.first.count { e -> e <= 300 } / it.first.size }))
    println("HIDDEN all: mid ${q(hd, .5)} avg ${hd.average().toInt()} <100 ${pct(hd, 100)}% <200 ${pct(hd, 200)}% <300 ${pct(hd, 300)}% >1s ${100 - pct(hd, 1000)}%  (${hd.size}) in ${(System.nanoTime() - t0) / 1_000_000_000}s")
    pool.shutdown()
}
