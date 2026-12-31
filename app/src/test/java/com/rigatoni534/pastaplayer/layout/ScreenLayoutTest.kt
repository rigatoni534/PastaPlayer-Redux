package com.rigatoni534.pastaplayer.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenLayoutTest {
    private val size = BlockChoice("style", "Style", listOf("a" to "A", "b" to "B"), "a")
    private val specs = listOf(
        BlockSpec("cover", "Cover", 0, sizes = BlockSize.entries, canHide = false),
        BlockSpec("shuffle", "Shuffle", 0, half = true, choices = listOf(size)),
        BlockSpec("stats", "Stats", 0, half = true),
        BlockSpec("recent", "Recent", 0),
        BlockSpec("extra", "Extra", 0),
    )
    private val default = ScreenLayout(listOf(Block("cover"), Block("shuffle"), Block("stats"), Block("recent", on = false)))
    private val half = mapOf(WidthOption to HalfWidth)

    @Test fun whatIsWrittenReadsBack() {
        val layout = ScreenLayout(
            listOf(
                Block("odd;kind,=\\\n", on = false, size = BlockSize.Large, options = mapOf("k=;," to "v\\;,=\nx", "empty" to "")),
                Block("plain", size = BlockSize.Small),
            ),
        )
        assertEquals(layout, readLayout(layout.write()))
        assertEquals(ScreenLayout(emptyList()), readLayout(ScreenLayout(emptyList()).write()))
    }

    @Test fun brokenPartsAreLeftOut() {
        assertNull(readLayout(""))
        assertNull(readLayout("rubbish"))
        assertEquals(
            ScreenLayout(listOf(Block("a"), Block("b", size = BlockSize.Normal, options = mapOf("k" to "v")))),
            readLayout("L1:a;;,1,N;b,yes,Q,nonsense,=x,k=v\\"
                .removeSuffix("\\")),
        )
    }

    @Test fun fitSuitsThisVersion() {
        val stored = ScreenLayout(
            listOf(
                Block("gone"),
                Block("recent", on = false, size = BlockSize.Large, options = half + ("style" to "b")),
                Block("cover", on = false, size = BlockSize.Large),
                Block("cover"),
                Block("shuffle", options = half + ("style" to "zz")),
            ),
        )
        assertEquals(
            ScreenLayout(
                listOf(
                    Block("recent", on = false),
                    Block("cover", size = BlockSize.Large),
                    Block("shuffle", options = half),
                    // New since: after the block that comes before it by default.
                    Block("stats"),
                    // Not in the default: there to be turned on.
                    Block("extra", on = false),
                ),
            ),
            stored.fit(specs, default),
        )
    }

    @Test fun aNewFirstBlockGoesFirst() {
        val fitted = ScreenLayout(listOf(Block("shuffle"))).fit(specs.take(2), default)
        assertEquals(listOf("cover", "shuffle"), fitted.blocks.map { it.kind })
    }

    @Test fun neighbouringHalvesShareARow() {
        val layout = ScreenLayout(
            listOf(
                Block("a", options = half), Block("hidden", on = false), Block("b", options = half), Block("c", options = half),
                Block("d"), Block("e", options = half),
            ),
        )
        assertEquals(listOf(listOf("a", "b"), listOf("c"), listOf("d"), listOf("e")), layout.rows().map { row -> row.map { it.kind } })
    }

    @Test fun movingBlocks() {
        val layout = ScreenLayout(listOf(Block("a"), Block("b"), Block("c")))
        assertEquals(listOf("b", "c", "a"), layout.move(0, 2).blocks.map { it.kind })
        assertEquals(layout, layout.move(0, 5))
    }
}
