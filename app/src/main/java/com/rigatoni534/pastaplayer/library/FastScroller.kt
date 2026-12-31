package com.rigatoni534.pastaplayer.library

import androidx.compose.animation.core.animateDpAsState
import com.rigatoni534.pastaplayer.ui.popWhen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val ThumbHeight = 52.dp

/**
 * A handle at the side of a long list to fly through it with, showing the letter (or month, or count)
 * it's at. It comes out while the list moves. The list's rows start at item [first] and hold [perRow]
 * entries each; [label] says what entry number i is filed under.
 */
@Composable
internal fun FastScroller(
    list: LazyListState,
    first: Int,
    count: Int,
    perRow: Int,
    label: (Int) -> String,
    modifier: Modifier = Modifier,
) {
    val rows = (count + perRow - 1) / perRow.coerceAtLeast(1)
    if (rows <= 40) return
    var dragging by remember { mutableStateOf(false) }
    var out by remember { mutableStateOf(false) }
    val moving = list.isScrollInProgress || dragging
    LaunchedEffect(moving) {
        if (moving) {
            out = true
        } else {
            delay(1_500)
            out = false
        }
    }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val latestLabel by rememberUpdatedState(label)
    val latestFirst by rememberUpdatedState(first)
    val motion = MaterialTheme.motionScheme
    BoxWithConstraints(modifier.fillMaxHeight().width(220.dp)) {
        val density = LocalDensity.current
        val track = with(density) { (maxHeight - ThumbHeight).toPx() }.coerceAtLeast(1f)
        // Where the finger has it; while it's let go, where the list is.
        var held by remember { mutableStateOf(0f) }
        val scrolled by remember(list, rows) {
            derivedStateOf {
                val visible = list.layoutInfo.visibleItemsInfo.size
                val last = (rows - visible + 1).coerceAtLeast(1)
                ((list.firstVisibleItemIndex - latestFirst).toFloat() / last).coerceIn(0f, 1f)
            }
        }
        fun at() = if (dragging) held else scrolled
        fun entry(fraction: Float) = (fraction * (rows - 1)).roundToInt() * perRow
        AnimatedVisibility(
            out,
            Modifier.align(Alignment.TopEnd),
            enter = slideInHorizontally(motion.fastSpatialSpec()) { it } + fadeIn(motion.fastEffectsSpec()),
            exit = slideOutHorizontally(motion.fastSpatialSpec()) { it } + fadeOut(motion.slowEffectsSpec()),
        ) {
            val c = MaterialTheme.colorScheme
            Box(
                Modifier
                    .offset { IntOffset(0, (at() * track).roundToInt()) }
                    .size(width = 32.dp, height = ThumbHeight)
                    .semantics { contentDescription = "Fast scroll" }
                    .pointerInput(list, rows, perRow, track) {
                        var said = ""
                        detectVerticalDragGestures(
                            onDragStart = {
                                held = scrolled
                                dragging = true
                                haptics.hold()
                            },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                        ) { change, dy ->
                            change.consume()
                            held = (held + dy / track).coerceIn(0f, 1f)
                            val i = entry(held)
                            val now = latestLabel(i)
                            if (now != said) {
                                said = now
                                haptics.tick()
                            }
                            scope.launch { list.scrollToItem(latestFirst + i / perRow) }
                        }
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                val thick by animateDpAsState(if (dragging) 10.dp else 6.dp, motion.fastSpatialSpec(), label = "thumb")
                Box(Modifier.width(thick.coerceAtLeast(2.dp)).height(ThumbHeight).clip(CircleShape).background(c.primary))
            }
        }
        // The letter, big, beside the finger.
        AnimatedVisibility(
            dragging,
            Modifier.align(Alignment.TopEnd).padding(end = 40.dp),
            enter = fadeIn(motion.fastEffectsSpec()),
            exit = fadeOut(motion.fastEffectsSpec()),
        ) {
            val c = MaterialTheme.colorScheme
            val text by remember { derivedStateOf { latestLabel(entry(held)) } }
            Box(
                Modifier
                    .offset { IntOffset(0, (held * track).roundToInt()) }
                    // Each new letter lands with a little bounce.
                    .popWhen(text, from = 0.85f)
                    .height(ThumbHeight)
                    .widthIn(min = ThumbHeight)
                    .clip(CircleShape)
                    .background(c.primaryContainer)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) { Text(text, style = MaterialTheme.typography.titleLargeEmphasized, color = c.onPrimaryContainer, maxLines = 1) }
        }
    }
}
