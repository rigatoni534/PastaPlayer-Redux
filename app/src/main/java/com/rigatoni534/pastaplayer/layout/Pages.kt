@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.layout

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.ui.LocalPageSides
import com.rigatoni534.pastaplayer.ui.LocalSolidSurface
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.rounded

/** A block's name over it, big, with an optional button on the right. */
@Composable
fun BlockHeading(text: String, action: String? = null, @DrawableRes icon: Int = 0, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (action != null) TextButton(onClick = onAction) {
            if (icon != 0) {
                Icon(painterResource(icon), null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(action)
        }
    }
}

/** What a block looks like, roughly, in the editor's little picture of the screen. */
enum class Sketch { Hero, Card, Tiles, Grid, Rows, Chips, Circles }

/** The screen in miniature, changing along with the layout. */
@Composable
fun MiniScreen(layout: ScreenLayout, specs: List<BlockSpec>, sketch: (Block) -> Sketch) {
    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 220.dp).fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            for (row in layout.rows()) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (block in row) {
                    val spec = specs.firstOrNull { it.kind == block.kind } ?: continue
                    MiniBlock(block, spec, sketch(block), Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MiniBlock(block: Block, spec: BlockSpec, sketch: Sketch, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val scale = when (block.size) {
        BlockSize.Small -> 0.7f
        BlockSize.Normal -> 1f
        BlockSize.Large -> 1.45f
    }
    val ink = c.onSurfaceVariant.copy(alpha = 0.28f)
    Column(
        modifier.clip(rounded(12.dp)).background(if (sketch == Sketch.Hero) c.primaryContainer else c.surfaceContainerHighest).padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(spec.icon), null, Modifier.size(11.dp), tint = c.primary)
            Spacer(Modifier.width(4.dp))
            Text(spec.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        @Composable
        fun bar(height: Int, mod: Modifier = Modifier.fillMaxWidth()) = Box(mod.height((height * scale).dp).clip(rounded(5.dp)).background(ink))
        when (sketch) {
            Sketch.Hero -> {
                bar(44)
                bar(8, Modifier.fillMaxWidth(0.6f))
            }
            Sketch.Card -> bar(20)
            Sketch.Tiles -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(4) { bar(26, Modifier.weight(1f)) } }
            Sketch.Grid -> repeat(2) { Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { bar(18, Modifier.weight(1f)) } } }
            Sketch.Rows -> repeat(3) { bar(7) }
            Sketch.Chips -> repeat(2) { Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(2) { bar(11, Modifier.weight(1f)) } } }
            Sketch.Circles -> Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(5) { Box(Modifier.size((18 * scale).dp).clip(CircleShape).background(ink)) }
            }
        }
    }
}

/**
 * The [LayoutEditor] for a screen, over all of it: put it last in a full-screen Box. In a wide window
 * it keeps clear of the tabs down the side.
 */
@Composable
fun ScreenEditor(
    screen: ScreenId,
    layout: ScreenLayout,
    specs: List<BlockSpec>,
    onChange: SettingsChange,
    onDone: () -> Unit,
    title: String,
    sketch: (Block) -> Sketch,
) {
    val solid = LocalSolidSurface.current.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.surface
    val sides = LocalPageSides.current
    val wide = LocalWide.current
    Box(Modifier.fillMaxSize().background(solid).pointerInput(Unit) {}) {
        LayoutEditor(
            layout, specs,
            onChange = { onChange.setLayout(screen, it) },
            onReset = { onChange.setLayout(screen, null) },
            onDone = onDone,
            modifier = if (wide) Modifier.padding(start = (sides.start - 24.dp).coerceAtLeast(0.dp), end = (sides.end - 24.dp).coerceAtLeast(0.dp)) else Modifier,
            title = title,
            preview = { MiniScreen(it, specs, sketch) },
        )
    }
}
