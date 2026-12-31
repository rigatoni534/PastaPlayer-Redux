package com.rigatoni534.pastaplayer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/** Moves rows of a list by dragging them. The rows are known by their keys. */
class Reorder(private val list: LazyListState) {
    internal var order: () -> List<Any> = { emptyList() }
    internal var onMove: (Int, Int) -> Unit = { _, _ -> }
    internal var onDrop: () -> Unit = {}

    /** The row being dragged. */
    var dragging by mutableStateOf<Any?>(null)
        private set
    /** Where its top is, whatever slot it's in and however the list scrolls. */
    private var top by mutableFloatStateOf(0f)

    private fun row(key: Any?): LazyListItemInfo? = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    internal fun shift(): Float = row(dragging)?.let { top - it.offset } ?: 0f

    internal fun start(key: Any) {
        top = (row(key) ?: return).offset.toFloat()
        dragging = key
    }

    internal fun drag(by: Float) {
        top += by
        swap()
    }

    private fun swap() {
        val me = row(dragging) ?: return
        val keys = order()
        val from = keys.indexOf(me.key)
        val middle = top + me.size / 2f
        val other = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key != me.key && middle >= it.offset && middle < it.offset + it.size } ?: return
        val to = keys.indexOf(other.key)
        // The list may not have drawn the last move yet.
        if (from < 0 || to < 0 || (from < to) != (me.index < other.index)) return
        // A list holds on to its first row; here it's the place that should stay, not the row.
        if (minOf(me.index, other.index) <= list.firstVisibleItemIndex) list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        onMove(from, to)
    }

    internal fun end() {
        if (dragging == null) return
        dragging = null
        onDrop()
    }

    /** Near the top or bottom, the list scrolls along. */
    internal suspend fun follow(edge: Float) {
        while (true) {
            withFrameNanos { }
            val me = row(dragging) ?: continue
            val info = list.layoutInfo
            val above = edge - top
            val below = top + me.size - (info.viewportEndOffset - info.afterContentPadding - edge)
            val by = if (above > 0) -above else if (below > 0) below else continue
            list.scrollBy((by / 8f).coerceIn(-edge / 3, edge / 3))
            swap()
        }
    }
}

@Composable
fun rememberReorder(list: LazyListState, order: () -> List<Any>, onMove: (from: Int, to: Int) -> Unit, onDrop: () -> Unit): Reorder {
    val r = remember(list) { Reorder(list) }
    r.order = rememberUpdatedState(order).value
    r.onMove = onMove
    r.onDrop = onDrop
    val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 48.dp.toPx() }
    if (r.dragging != null) LaunchedEffect(r) { r.follow(edge) }
    return r
}

/** For a row that's being dragged: lifted over the others, where the finger is. */
@Composable
fun Modifier.reordered(r: Reorder): Modifier {
    val motion = LocalMotion.current
    val lift = remember { Animatable(0f) }
    LaunchedEffect(Unit) { lift.animateTo(1f, springAt(motion, 0.55f, 600f)) }
    return zIndex(1f).graphicsLayer {
        translationY = r.shift()
        val size = 1f + 0.02f * lift.value * travelAt(motion)
        scaleX = size
        scaleY = size
    }
}

/** For the part of row [key] that drags it. */
fun Modifier.reorderHandle(r: Reorder, key: Any): Modifier = pointerInput(r, key) {
    detectVerticalDragGestures(onDragStart = { r.start(key) }, onDragEnd = r::end, onDragCancel = r::end) { change, by ->
        change.consume()
        r.drag(by)
    }
}
