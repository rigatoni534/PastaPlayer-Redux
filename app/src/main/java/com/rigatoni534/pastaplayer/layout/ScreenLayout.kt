package com.rigatoni534.pastaplayer.layout

import androidx.annotation.DrawableRes

/** The screens that are built from blocks. */
enum class ScreenId { Home, NowPlaying, Lyrics, Library, More, Stats, Album, Artist, Playlist }

enum class BlockSize(val label: String) { Small("Small"), Normal("Normal"), Large("Large") }

/** A part of a screen, as the user has it. */
data class Block(
    val kind: String,
    val on: Boolean = true,
    val size: BlockSize = BlockSize.Normal,
    val options: Map<String, String> = emptyMap(),
) {
    /** What was picked for [choice], or its default. */
    fun option(choice: BlockChoice): String = options[choice.key] ?: choice.default

    /** Whether it asks for half the width. */
    val isHalf: Boolean get() = options[WidthOption] == HalfWidth
}

/** The option that lets two neighbouring blocks share a row. */
const val WidthOption = "width"
const val HalfWidth = "half"

/** Something to pick for a block: [options] are pairs of the stored value and what it's called. */
data class BlockChoice(val key: String, val label: String, val options: List<Pair<String, String>>, val default: String)

/** What a block is and what can be changed about it. */
class BlockSpec(
    val kind: String,
    val label: String,
    @param:DrawableRes val icon: Int,
    val sizes: List<BlockSize> = listOf(BlockSize.Normal),
    val canHide: Boolean = true,
    val choices: List<BlockChoice> = emptyList(),
    /** Whether it can be half as wide, next to another. */
    val half: Boolean = false,
)

/** A screen's blocks, top to bottom. */
data class ScreenLayout(val blocks: List<Block>) {
    /** Its text form, for storing (see [readLayout]). */
    fun write(): String = Header + blocks.joinToString(";") { b ->
        val fields = listOf(escape(b.kind, Marks), if (b.on) "1" else "0", b.size.name.take(1)) +
            b.options.map { (k, v) -> escape(k, Marks) + "=" + escape(v, Marks) }
        fields.joinToString(",")
    }

    /**
     * This layout made to suit this version: unknown blocks and options go, blocks that are new
     * since it was made go in where [default] has them, and those that can't be hidden are on.
     */
    fun fit(specs: List<BlockSpec>, default: ScreenLayout): ScreenLayout {
        val bySpec = specs.associateBy { it.kind }
        val out = ArrayList(blocks.filter { it.kind in bySpec }.distinctBy { it.kind })
        for ((i, d) in default.blocks.withIndex()) {
            if (d.kind !in bySpec || out.any { it.kind == d.kind }) continue
            // After whatever comes before it by default.
            val before = default.blocks.take(i).map { it.kind }
            out.add(out.indexOfLast { it.kind in before } + 1, d)
        }
        // Ones the default doesn't mention are there to be turned on.
        for (s in specs) if (out.none { it.kind == s.kind }) out.add(Block(s.kind, on = !s.canHide))
        return ScreenLayout(out.map { it.suit(bySpec.getValue(it.kind)) })
    }

    private fun Block.suit(spec: BlockSpec): Block = Block(
        kind,
        on || !spec.canHide,
        if (size in spec.sizes) size else if (BlockSize.Normal in spec.sizes) BlockSize.Normal else spec.sizes.firstOrNull() ?: BlockSize.Normal,
        options.filter { (k, v) ->
            if (k == WidthOption && spec.half) v == HalfWidth || v == "full"
            else spec.choices.any { c -> c.key == k && c.options.any { it.first == v } }
        },
    )

    /** The block of [kind] replaced by what [change] makes of it. */
    fun change(kind: String, change: (Block) -> Block): ScreenLayout = ScreenLayout(blocks.map { if (it.kind == kind) change(it) else it })

    /** The block at [from] moved to [to]. */
    fun move(from: Int, to: Int): ScreenLayout =
        if (from !in blocks.indices || to !in blocks.indices) this
        else ScreenLayout(blocks.toMutableList().apply { add(to, removeAt(from)) })

    /** The blocks to show, row by row: two neighbouring half-width ones share a row. */
    fun rows(): List<List<Block>> {
        val shown = blocks.filter { it.on }
        val rows = ArrayList<List<Block>>()
        var i = 0
        while (i < shown.size) {
            val pair = shown[i].isHalf && shown.getOrNull(i + 1)?.isHalf == true
            rows.add(if (pair) listOf(shown[i], shown[i + 1]) else listOf(shown[i]))
            i += if (pair) 2 else 1
        }
        return rows
    }
}

private const val Header = "L1:"
private const val Marks = ";,="

/** Reads [ScreenLayout.write]'s text; broken blocks are left out. Null if it isn't a layout at all. */
fun readLayout(text: String): ScreenLayout? {
    if (!text.startsWith(Header)) return null
    val blocks = splitEscaped(text.removePrefix(Header), ';').mapNotNull { part ->
        val fields = splitEscaped(part, ',')
        val kind = unescape(fields[0])
        if (kind.isEmpty()) return@mapNotNull null
        val options = LinkedHashMap<String, String>()
        for (f in fields.drop(3)) {
            val pair = splitEscaped(f, '=')
            if (pair.size == 2 && pair[0].isNotEmpty()) options[unescape(pair[0])] = unescape(pair[1])
        }
        val size = BlockSize.entries.firstOrNull { it.name.take(1) == fields.getOrNull(2) } ?: BlockSize.Normal
        Block(kind, fields.getOrNull(1) != "0", size, options)
    }
    return ScreenLayout(blocks)
}
