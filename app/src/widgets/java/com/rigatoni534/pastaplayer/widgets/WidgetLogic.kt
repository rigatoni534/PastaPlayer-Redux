package com.rigatoni534.pastaplayer.widgets

/** What the widgets show and how it's laid out, with nothing of Android in it (so it can be tested). */

/** A song as a widget keeps it: enough to show it, with the app closed too. */
data class Track(
    val id: String,
    val title: String,
    /** As people read it. */
    val artist: String,
    /** As the file says it, which is what favorites go by. */
    val artistTag: String,
    val album: String,
    val durationMs: Long,
    /** The cover's address, if it has one. */
    val art: String?,
)

/** What was last playing: the song, what's after it, and the queue, to pick it all up again. */
data class Saved(
    val track: Track,
    val upNext: List<Track> = emptyList(),
    /** Library ids, in the order they play. */
    val queue: List<Long> = emptyList(),
    val positionMs: Long = 0,
    val shuffle: Boolean = false,
    val repeat: Int = 0,
)

/** What the player widgets have to show. */
sealed interface NowView {
    /** Not allowed to read music yet: tapping opens the app. */
    data object NoPermission : NowView
    /** Nothing has played: tapping shuffles everything. */
    data object Empty : NowView
    data class Song(val saved: Saved, val playing: Boolean, val favorite: Boolean) : NowView
}

fun nowView(allowed: Boolean, saved: Saved?, playing: Boolean, favorite: Boolean): NowView = when {
    !allowed -> NowView.NoPermission
    saved == null -> NowView.Empty
    else -> NowView.Song(saved, playing, favorite)
}

/** The Now Playing widget's layouts, smallest first. */
enum class NowLayout {
    /** Cover and play (2x1). */
    Tiny,
    /** Cover, names and buttons in a row (4x1). */
    Strip,
    /** The cover, with play in its corner (2x2). */
    Square,
    /** Cover beside the names and buttons (4x2). */
    Card,
    /** A big cover, then the names, what's next and the buttons (4x4). */
    Big,
}

/** How much bigger than usual text gets in a widget, however big the system's font is: there's only so much room. */
const val MostFontScale = 1.3f

/** What a text size is multiplied by, so it grows with the system's font only up to [MostFontScale]. */
fun textScale(fontScale: Float): Float = if (fontScale <= MostFontScale) 1f else MostFontScale / fontScale

/** Which layout fits [width] x [height] dp. Bigger text needs more room, so it counts against the size. */
fun nowLayout(width: Float, height: Float, fontScale: Float = 1f): NowLayout {
    val grown = fontScale.coerceIn(1f, MostFontScale)
    val w = width / grown
    val h = height / grown
    return when {
        h < 130 -> if (w < 220) NowLayout.Tiny else NowLayout.Strip
        w < 220 -> NowLayout.Square
        h < 300 -> NowLayout.Card
        else -> NowLayout.Big
    }
}

enum class Control { Favorite, Previous, Play, Next }

/** The buttons that fit in [width] dp, [each] dp apiece: play first, then skipping, then the heart. */
fun controls(width: Float, each: Float = 48f): List<Control> = when ((width / each).toInt()) {
    0, 1 -> listOf(Control.Play)
    2 -> listOf(Control.Play, Control.Next)
    3 -> listOf(Control.Previous, Control.Play, Control.Next)
    else -> listOf(Control.Favorite, Control.Previous, Control.Play, Control.Next)
}

/** How many Up next rows of [row] dp fit under a [header] dp heading in [height] dp. */
fun queueRows(height: Float, fontScale: Float, header: Float = 40f, row: Float = 48f): Int {
    val grown = fontScale.coerceIn(1f, MostFontScale)
    return ((height - header * grown) / (row * grown)).toInt().coerceIn(1, MostUpNext)
}

/** A widget's column holds ten things, heading and all. */
const val MostUpNext = 8

/** The next [count] places after [at] in the play [order]; repeating all goes round to the start again. */
fun <T> upNext(order: List<T>, at: Int, count: Int, repeatAll: Boolean): List<T> {
    if (at !in order.indices) return emptyList()
    val after = order.subList(at + 1, order.size)
    return (if (repeatAll) after + order.subList(0, at) else after).take(count)
}

/** Which part of a long queue is kept: a little of what's been, and much of what's coming. */
fun queueWindow(size: Int, at: Int, most: Int = 1000): IntRange {
    if (size <= most) return 0 until size
    val from = (at - most / 10).coerceIn(0, size - most)
    return from until from + most
}

/**
 * Where to carry on in a saved [queue] of which only some songs are still on the phone ([there]):
 * the songs to put on and which of them to start at. The one asked for ([start]) if it's there,
 * otherwise the first one after it that is.
 */
fun resume(queue: List<Long>, start: Long?, there: Set<Long>): Pair<List<Long>, Int>? {
    val kept = queue.filter { it in there }
    if (kept.isEmpty()) return null
    val from = queue.indexOf(start).coerceAtLeast(0)
    val next = queue.drop(from).firstOrNull { it in there }
    return kept to if (next == null) 0 else kept.indexOf(next)
}

/** One of Quick play's tiles. */
data class Tile(val kind: Kind, val id: String, val title: String, val art: String? = null) {
    enum class Kind { Shuffle, Favorites, Playlist, Album }
}

/** How many tiles across and down fit in [width] x [height] dp. */
fun tileGrid(width: Float, height: Float, fontScale: Float = 1f): Pair<Int, Int> {
    val grown = fontScale.coerceIn(1f, MostFontScale)
    return (width / (80f * grown)).toInt().coerceIn(2, 5) to (height / (88f * grown)).toInt().coerceIn(1, 4)
}

/** Shuffle all and Favorites, then recent playlists and albums turn about. */
fun quickTiles(shuffle: Tile, favorites: Tile?, playlists: List<Tile>, albums: List<Tile>, most: Int): List<Tile> {
    val recent = (0 until maxOf(playlists.size, albums.size)).flatMap { listOfNotNull(playlists.getOrNull(it), albums.getOrNull(it)) }
    return (listOfNotNull(shuffle, favorites) + recent).take(most)
}
