package com.rigatoni534.pastaplayer.lyrics

import java.io.File
import java.nio.file.Files
import java.util.Random
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * SCORE_KIND=pasta: the Pasta Collection, whose words are timed exactly, with its lines' times knocked off
 * the way bad .lrc files are. Prints how far words end up from where they're sung.
 */
internal val wrongs: List<Pair<String, (Double, Int, Random) -> Double>> = listOf(
    // How far through the song (0..1), which verse, and the song's own dice -> how many ms off.
    "right" to { _, _, r -> r.nextGaussian() * 100 },
    "3s late" to { _, _, r -> 3000 + r.nextGaussian() * 150 },
    "3s early" to { _, _, r -> -3000 + r.nextGaussian() * 150 },
    "runs to 4s late" to { at, _, r -> at * 4000 + r.nextGaussian() * 150 },
    "runs to 4s early" to { at, _, r -> at * -4000 + r.nextGaussian() * 150 },
    "off and back 3s" to { at, _, r -> sin(at * PI * 2) * 3000 + r.nextGaussian() * 150 },
    "verses by 2.5s" to { _, verse, r -> Random(verse * 7919L + 13).let { it.nextInt(); it.nextDouble() * 5000 - 2500 } + r.nextGaussian() * 150 },
    "every line by 1s" to { _, _, r -> r.nextGaussian() * 1000 },
)

fun pasta(dir: File) {
    val pool = Executors.newFixedThreadPool(System.getProperty("threads", "4").toInt())
    val songs = dir.listFiles()!!.filter { it.extension == "mp3" }.sorted().mapNotNull { f ->
        Files.newByteChannel(f.toPath()).use(LyricsTags::read)?.takeIf { it.synced }?.let { f to it }
    }
    val heard = songs.map { (f, _) -> pool.submit(Callable { hearing(f) }) }.map { it.get() }
    println("%-18s".format("") + songs.joinToString("") { "%9s".format(it.first.nameWithoutExtension.take(8)) } + "      avg    >1s")
    for ((name, wrong) in wrongs) {
        val offs = songs.mapIndexed { k, (f, true_) ->
            pool.submit(Callable {
                val (h, ms) = heard[k]
                val dice = Random(f.name.hashCode().toLong())
                val lines = true_.lines.filter { !it.isBreak && it.words.isNotEmpty() && '(' !in it.text }
                var last = 0L
                val given = lines.mapIndexed { i, l ->
                    last = maxOf(last + 200, (l.startMs + wrong(l.startMs.toDouble() / ms, i / 4, dice)).toLong())
                    last to l
                }
                val text = given.joinToString("\n") { (t, l) -> stamp(t) + l.text } + "\n" + stamp(minOf(ms, last + 6_000))
                val ly = LrcParser.parse(text, LyricsSource.Embedded)!!
                val sync = CarbonaraSync(ly.lines, CarbonaraSync.listen(ly.lines, h, { ly.endOf(it, ms) })) { ly.endOf(it, ms) }
                val found = ly.lines.indices.filter { !ly.lines[it].isBreak }
                val errs = lines.flatMapIndexed { i, l ->
                    val got = sync.words(found[i])
                    if (got.size == l.words.size) got.indices.map { got[it].startMs - l.words[it].startMs } else emptyList()
                }
                errs.map { abs(it) } to errs
            })
        }.map { it.get() }
        val all = offs.flatMap { it.first }
        val line = "%-18s".format(name) + offs.joinToString("") { "%9d".format(it.first.average().toLong()) } + "%9d %5.1f%%".format(all.average().toLong(), 100.0 * all.count { it > 1000 } / all.size)
        // Where the errors fall (early or late), for the one with times that should be right.
        if (name == "right") {
            val signed = offs.flatMap { it.second }.sorted()
            println(line + " signed %+5d".format(signed.getOrElse(signed.size / 2) { 0 }))
        } else println(line)
    }
    pool.shutdown()
}
