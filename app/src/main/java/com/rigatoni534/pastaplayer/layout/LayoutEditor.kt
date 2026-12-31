@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.layout

import com.rigatoni534.pastaplayer.ui.appears
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.ui.LocalBottomBarSpace
import com.rigatoni534.pastaplayer.ui.LocalSolidSurface
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.ui.TitleBar
import com.rigatoni534.pastaplayer.ui.expressiveItem
import com.rigatoni534.pastaplayer.ui.glass.Button
import com.rigatoni534.pastaplayer.ui.glass.FilterChip
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.Switch
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.reorderHandle
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rememberReorder
import com.rigatoni534.pastaplayer.ui.reordered
import com.rigatoni534.pastaplayer.ui.rounded

/** The small button a screen shows to open its [LayoutEditor]. */
@Composable
fun EditLayoutButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) { Icon(painterResource(R.drawable.ms_edit), "Edit layout") }
}

/**
 * Edits any screen's layout: drag the blocks into order, show or hide them, and pick their sizes
 * and choices. It fills the room it's given, so put it over (or instead of) the screen. [layout]
 * should already be fitted to [specs] (see [layout]); every change is passed to [onChange] at once.
 */
@Composable
fun LayoutEditor(
    layout: ScreenLayout,
    specs: List<BlockSpec>,
    onChange: (ScreenLayout) -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Edit layout",
    preview: (@Composable (ScreenLayout) -> Unit)? = null,
) {
    BackHandler(onBack = onDone)
    // What's on screen changes at once; storing it takes a moment.
    var shown by remember(layout) { mutableStateOf(layout) }
    val change by rememberUpdatedState(onChange)
    fun set(next: ScreenLayout) {
        shown = next
        change(next)
    }
    val bySpec = remember(specs) { specs.associateBy { it.kind } }
    val list = rememberLazyListState()
    val haptics = rememberHaptics()
    val reorder = rememberReorder(
        list,
        order = { shown.blocks.map { it.kind } },
        onMove = { from, to ->
            shown = shown.move(from, to)
            haptics.tick()
        },
        onDrop = { change(shown) },
    )
    val solid = LocalSolidSurface.current.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.surface
    val wide = LocalWide.current

    Column(
        modifier
            .appears(rise = 24.dp)
            .fillMaxSize()
            .background(solid)
            // Nothing underneath should get taps.
            .pointerInput(Unit) {}
            .statusBarsPadding()
            .padding(top = TitleBar.height),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.headlineSmallEmphasized, modifier = Modifier.weight(1f))
            TextButton(onClick = onReset) { Text("Reset") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = onDone) { Text("Done") }
        }

        @Composable
        fun Preview(modifier: Modifier) {
            if (preview != null) Box(modifier.clip(rounded(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).clipToBounds()) { preview(shown) }
        }

        @Composable
        fun Blocks(modifier: Modifier) {
            LazyColumn(
                state = list,
                modifier = modifier,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp + LocalBottomBarSpace.current),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(shown.blocks, key = { it.kind }) { block ->
                    val spec = bySpec[block.kind] ?: return@items
                    val dragged = reorder.dragging == block.kind
                    BlockCard(
                        block, spec,
                        lifted = dragged,
                        handle = Modifier.reorderHandle(reorder, block.kind),
                        onChange = { next -> set(shown.change(block.kind) { next }) },
                        modifier = if (dragged) Modifier.reordered(reorder) else expressiveItem(),
                    )
                }
            }
        }

        if (wide && preview != null) Row(Modifier.fillMaxSize().navigationBarsPadding()) {
            Preview(Modifier.weight(1f).fillMaxHeight().padding(start = 24.dp, bottom = 24.dp))
            Blocks(Modifier.weight(1f).fillMaxHeight())
        } else {
            Preview(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp).fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState()))
            Box(Modifier.fillMaxSize().navigationBarsPadding(), contentAlignment = Alignment.TopCenter) {
                Blocks(Modifier.widthIn(max = 640.dp).fillMaxSize())
            }
        }
    }
}

@Composable
private fun BlockCard(block: Block, spec: BlockSpec, lifted: Boolean, handle: Modifier, onChange: (Block) -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val height by animateDpAsState(if (lifted) 10.dp else 0.dp, motion.fastSpatialSpec(), label = "lift")
    val corner by animateDpAsState(if (lifted) 32.dp else 20.dp, motion.fastSpatialSpec(), label = "liftCorner")
    val faded by animateFloatAsState(if (block.on) 1f else 0.5f, motion.defaultEffectsSpec(), label = "faded")
    val shape = rounded(corner.coerceAtLeast(0.dp))
    Column(
        modifier
            .fillMaxWidth()
            .shadow(height.coerceAtLeast(0.dp), shape)
            .clip(shape)
            .background(if (lifted) c.surfaceContainerHighest else c.surfaceContainer)
            .animateContentSize(motion.defaultSpatialSpec())
            .padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(handle.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ms_drag_handle), "Drag to move ${spec.label}", tint = c.onSurfaceVariant)
            }
            Icon(painterResource(spec.icon), null, Modifier.size(22.dp).graphicsLayer { alpha = faded }, tint = c.primary)
            Text(
                spec.label,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp).graphicsLayer { alpha = faded },
            )
            if (spec.canHide) Switch(block.on, onCheckedChange = { onChange(block.copy(on = it)) })
        }
        if (block.on) Column(Modifier.padding(start = 48.dp)) {
            if (spec.sizes.size > 1) Chips(null, spec.sizes.map { it.name to it.label }, block.size.name) { picked ->
                onChange(block.copy(size = BlockSize.valueOf(picked)))
            }
            if (spec.half) Chips("Width", listOf("full" to "Full", HalfWidth to "Half"), if (block.isHalf) HalfWidth else "full") {
                onChange(block.copy(options = block.options + (WidthOption to it)))
            }
            for (choice in spec.choices) Chips(choice.label, choice.options, block.option(choice)) {
                onChange(block.copy(options = block.options + (choice.key to it)))
            }
        }
    }
}

@Composable
private fun Chips(label: String?, options: List<Pair<String, String>>, picked: String, onPick: (String) -> Unit) {
    if (label != null) Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, name) in options) FilterChip(selected = value == picked, onClick = { onPick(value) }, label = { Text(name) })
    }
}
