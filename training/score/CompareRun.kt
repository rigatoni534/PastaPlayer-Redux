package com.rigatoni534.pastaplayer.lyrics

import java.io.File
import java.nio.file.Files
import java.util.Random
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * Runs Carbonara-Sync on the comparison test cases and writes every word start it finds, for
 * score.py to score next to the other lyric syncers. Args: out.tsv jamDir songsDir.
 *
 * Lines are `key <TAB> index <TAB> startMs`, with the same cases as cases.py:
 * jam_words|song (index = word), jam_hidden|song (index = hidden target), pasta|pattern|song (index = word).
 */
fun main(args: Array<String>) {
    val out = File(args[0])
    val jamDir = File(args[1])
    val songsDir = File(args[2])
    val threads = System.getProperty("threads", "4").toInt()
    val pool = Executors.newFixedThreadPool(threads)
    val rows = ArrayList<String>()
    fun emit(key: String, index: Int, startMs: Long) {
        rows += "$key\t$index\t$startMs"
    }

    // ---- JamendoLyrics, whole lines and hidden lines, as SyncBench.kt builds them ----
    val songs = jam(jamDir)
    val setup = bench(songs, pool)
    val jam = songs.map { s ->
        pool.submit(Callable {
            val (h, ms) = hearing(s.file)
            val rnd = Random(s.name.hashCode().toLong())
            fun lyricsOf(l: List<Pair<Long, String>>, end: Long) =
                LrcParser.parse(l.joinToString("\n") { stamp(it.first.coerceAtLeast(0)) + it.second } + "\n" + stamp(end), LyricsSource.Embedded)!!
            val last = s.lines.last().second

            val given = s.lines.map { (it.first - 50 + rnd.nextGaussian() * 100).toLong() to it.third }
            val ly = lyricsOf(given, last)
            val sync = CarbonaraSync(ly.lines, setup(h, ly, ms, s.name)) { ly.endOf(it, ms) }
            var n = 0
            for (i in ly.lines.indices) if (!ly.lines[i].isBreak) {
                val all = sync.words(i)
                val want = ly.lines[i].text.split(' ').filter { it.isNotBlank() }.size
                if (all.size == want) all.forEachIndexed { k, w -> emit("jam_words|${s.name}", n + k, w.startMs) }
                n += want
            }

            val merged = ArrayList<Pair<Long, String>>()
            val hidden = ArrayList<Pair<Int, Int>>()
            var i = 0
            while (i < s.lines.size) {
                val a = s.lines[i]
                val b = s.lines.getOrNull(i + 1)
                if (b != null && b.first - a.first in 600..12_000 && '(' !in a.third && '(' !in b.third && CarbonaraSync.words(a.third).isNotEmpty() && CarbonaraSync.words(b.third).isNotEmpty()) {
                    hidden += merged.size to CarbonaraSync.words(a.third).size
                    merged += a.first to a.third.trimEnd(',', '.') + ", " + b.third
                    i += 2
                } else { merged += a.first to a.third; i++ }
            }
            val hl = lyricsOf(merged, last)
            val hs = CarbonaraSync(hl.lines, setup(h, hl, ms, s.name)) { hl.endOf(it, ms) }
            val of = hl.lines.indices.filter { !hl.lines[it].isBreak }
            hidden.forEachIndexed { k, (l, w) ->
                of.getOrNull(l)?.let { hs.words(it).getOrNull(w) }?.let { emit("jam_hidden|${s.name}", k, it.startMs) }
            }
        })
    }
    jam.forEach { it.get() }

    // ---- Pasta Collection, every knock, as OffBench.kt builds them ----
    val songsP = pool.submit(Callable {
        songsDir.listFiles()!!.filter { it.extension == "mp3" }.sorted().mapNotNull { f ->
            Files.newByteChannel(f.toPath()).use(LyricsTags::read)?.takeIf { it.synced }?.let { f to it }
        }
    }).get()
    val heard = songsP.map { (f, _) -> pool.submit(Callable { hearing(f) }) }.map { it.get() }
    val tasks = ArrayList<Callable<Unit>>()
    for ((name, wrong) in wrongs) for ((k, pair) in songsP.withIndex()) {
        tasks += Callable {
            val (f, true_) = pair
            val (h, ms) = heard[k]
            val dice = Random(f.name.hashCode().toLong())
            val lines = true_.lines.filter { !it.isBreak && it.words.isNotEmpty() && '(' !in it.text }
            var last = 0L
            val given = lines.mapIndexed { li, l ->
                last = maxOf(last + 200, (l.startMs + wrong(l.startMs.toDouble() / ms, li / 4, dice)).toLong())
                last to l
            }
            val text = given.joinToString("\n") { (t, l) -> stamp(t) + l.text } + "\n" + stamp(minOf(ms, last + 6_000))
            val ly = LrcParser.parse(text, LyricsSource.Embedded)!!
            val sync = CarbonaraSync(ly.lines, CarbonaraSync.listen(ly.lines, h, { ly.endOf(it, ms) })) { ly.endOf(it, ms) }
            val found = ly.lines.indices.filter { !ly.lines[it].isBreak }
            var n = 0
            lines.forEachIndexed { li, l ->
                val got = sync.words(found[li])
                got.forEachIndexed { wi, w -> if (wi < l.words.size) emit("pasta|$name|${f.nameWithoutExtension}", n + wi, w.startMs) }
                n += l.words.size
            }
        }
    }
    pool.invokeAll(tasks).forEach { it.get() }
    pool.shutdown()

    val map = java.util.TreeMap<String, MutableList<Pair<Int, Long>>>()
    for (row in rows) {
        val p = row.split('\t')
        map.getOrPut(p[0]) { ArrayList() } += p[1].toInt() to p[2].toLong()
    }
    out.parentFile?.mkdirs()
    out.bufferedWriter().use { w ->
        for ((key, list) in map) for ((i, ms) in list) w.write("$key\t$i\t$ms\n")
    }
    println("wrote ${rows.size} word starts to ${out.path}")
}
