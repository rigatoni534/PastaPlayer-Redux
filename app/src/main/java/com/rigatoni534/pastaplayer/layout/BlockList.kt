package com.rigatoni534.pastaplayer.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A layout's shown blocks in a lazy list. A block on a row of its own gets [content], which adds
 * however many items it likes (give them keys that start with the block's kind). Two half-width
 * neighbours share one item, side by side, each drawn by [half].
 */
fun LazyListScope.blocks(
    layout: ScreenLayout,
    half: @Composable (Block) -> Unit,
    content: LazyListScope.(Block) -> Unit,
) {
    for (row in layout.rows()) {
        if (row.size == 1) content(row[0])
        else item(key = "halves:" + row.joinToString("+") { it.kind }) { HalfRow(row, block = half) }
    }
}

/** Blocks side by side, equally wide. */
@Composable
fun HalfRow(row: List<Block>, modifier: Modifier = Modifier, gap: Dp = 12.dp, block: @Composable (Block) -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
        for (b in row) Box(Modifier.weight(1f)) { block(b) }
    }
}
