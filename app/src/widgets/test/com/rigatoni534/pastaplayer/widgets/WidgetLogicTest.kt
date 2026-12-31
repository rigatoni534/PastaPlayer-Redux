package com.rigatoni534.pastaplayer.widgets

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetLogicTest {
    private val saved = Saved(Track("1", "One", "Someone", "Someone", "Album", 1000, null))

    @Test
    fun whatShows() {
        assertEquals(NowView.NoPermission, nowView(allowed = false, saved = saved, playing = true, favorite = true))
        assertEquals(NowView.Empty, nowView(allowed = true, saved = null, playing = false, favorite = false))
        assertEquals(NowView.Song(saved, playing = true, favorite = false), nowView(allowed = true, saved = saved, playing = true, favorite = false))
    }

    @Test
    fun layoutForEachSize() {
        assertEquals(NowLayout.Tiny, nowLayout(110f, 40f))
        assertEquals(NowLayout.Tiny, nowLayout(180f, 100f))
        assertEquals(NowLayout.Strip, nowLayout(360f, 100f))
        assertEquals(NowLayout.Square, nowLayout(180f, 220f))
        assertEquals(NowLayout.Card, nowLayout(360f, 220f))
        assertEquals(NowLayout.Big, nowLayout(360f, 450f))
    }

    @Test
    fun bigTextGetsASimplerLayoutAndStopsGrowing() {
        assertEquals(NowLayout.Strip, nowLayout(250f, 90f))
        assertEquals(NowLayout.Tiny, nowLayout(250f, 90f, fontScale = 2f))
        assertEquals(1f, textScale(1.15f))
        assertEquals(1.3f, textScale(2f) * 2f, 0.001f)
    }

    @Test
    fun buttonsThatFit() {
        assertEquals(listOf(Control.Play), controls(20f))
        assertEquals(listOf(Control.Play, Control.Next), controls(100f))
        assertEquals(listOf(Control.Previous, Control.Play, Control.Next), controls(150f))
        assertEquals(Control.entries, controls(400f))
    }

    @Test
    fun rowsThatFit() {
        assertEquals(1, queueRows(60f, 1f))
        assertEquals(3, queueRows(190f, 1f))
        assertEquals(2, queueRows(190f, 1.3f))
        assertEquals(MostUpNext, queueRows(900f, 1f))
    }

    @Test
    fun upNextFollowsThePlayOrder() {
        val order = listOf(3, 0, 2, 1)
        assertEquals(listOf(2, 1), upNext(order, 1, 5, repeatAll = false))
        assertEquals(listOf(2, 1, 3), upNext(order, 1, 5, repeatAll = true))
        assertEquals(emptyList(), upNext(order, -1, 5, repeatAll = true))
    }

    @Test
    fun longQueuesAreCutAroundTheSong() {
        assertEquals(0 until 10, queueWindow(10, 4))
        assertEquals(1900 until 2900, queueWindow(5000, 2000))
        assertEquals(4000 until 5000, queueWindow(5000, 4999))
        assertEquals(0 until 1000, queueWindow(5000, 0))
    }

    @Test
    fun resumingSkipsSongsThatAreGone() {
        val queue = listOf(1L, 2L, 3L, 4L)
        assertEquals(listOf(1L, 3L, 4L) to 1, resume(queue, start = 3, there = setOf(1L, 3L, 4L)))
        // The song itself is gone: on to the one after it.
        assertEquals(listOf(1L, 3L, 4L) to 1, resume(queue, start = 2, there = setOf(1L, 3L, 4L)))
        assertEquals(listOf(1L) to 0, resume(queue, start = 4, there = setOf(1L)))
        assertNull(resume(queue, start = 1, there = emptySet()))
    }

    @Test
    fun quickPlayTiles() {
        fun tile(kind: Tile.Kind, id: String) = Tile(kind, id, id)
        val shuffle = tile(Tile.Kind.Shuffle, "s")
        val favorites = tile(Tile.Kind.Favorites, "f")
        val playlists = listOf(tile(Tile.Kind.Playlist, "p1"), tile(Tile.Kind.Playlist, "p2"), tile(Tile.Kind.Playlist, "p3"))
        val albums = listOf(tile(Tile.Kind.Album, "a1"))
        assertEquals(listOf("s", "f", "p1", "a1", "p2", "p3"), quickTiles(shuffle, favorites, playlists, albums, 10).map { it.id })
        assertEquals(listOf("s", "p1"), quickTiles(shuffle, null, playlists, albums, 2).map { it.id })
        val (across, down) = tileGrid(320f, 180f)
        assertTrue(across == 4 && down == 2)
    }
}
