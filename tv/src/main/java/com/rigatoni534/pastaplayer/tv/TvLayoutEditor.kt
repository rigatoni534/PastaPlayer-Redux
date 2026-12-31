@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.tv

import com.rigatoni534.pastaplayer.ui.slidesToPlace
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.layout.Arrow
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.layout.BlockSpec
import com.rigatoni534.pastaplayer.layout.LeftSide
import com.rigatoni534.pastaplayer.layout.RightSide
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.layout.ScreenLayout
import com.rigatoni534.pastaplayer.layout.SideOption
import com.rigatoni534.pastaplayer.layout.TvNowPlaying
import com.rigatoni534.pastaplayer.layout.TvReady
import com.rigatoni534.pastaplayer.layout.layout
import com.rigatoni534.pastaplayer.layout.nudge
import com.rigatoni534.pastaplayer.layout.ordered
import com.rigatoni534.pastaplayer.layout.setLayout
import com.rigatoni534.pastaplayer.layout.shows
import com.rigatoni534.pastaplayer.layout.side
import com.rigatoni534.pastaplayer.layout.size
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.ui.frosted
import com.rigatoni534.pastaplayer.ui.rounded

/**
 * The TV's layout editor, for a remote: what's on a screen in a list beside a small picture of it.
 * OK picks a block up, the arrows move it and OK drops it; its switch hides it.
 */
@Composable
internal fun TvLayoutEditor(screen: ScreenId, settings: AppSettings, change: SettingsChange, shapes: Backdrop?, onDone: () -> Unit) {
    val player = screen == ScreenId.NowPlaying
    val specs = if (player) TvNowPlaying.specs else TvReady.specs
    val default = if (player) TvNowPlaying.default else TvReady.default
    val group = if (player) TvNowPlaying.Buttons else TvReady.Buttons
    // Kept here too: the remote can be quicker than the settings are written.
    var layout by remember(screen) { mutableStateOf(settings.layout(screen, specs, default)) }
    var held by remember { mutableStateOf<String?>(null) }
    fun set(new: ScreenLayout) {
        layout = new
        change.setLayout(screen, new)
    }
    BackHandler { if (held != null) held = null else onDone() }
    val rows = remember { specs.associate { it.kind to FocusRequester() } }
    LaunchedEffect(Unit) { layout.blocks.firstOrNull()?.let { runCatching { rows.getValue(it.kind).requestFocus() } } }
    // The remote goes with the one that's been moved.
    LaunchedEffect(layout) {
        val kind = held ?: return@LaunchedEffect
        withFrameNanos {}
        runCatching { rows.getValue(kind).requestFocus() }
    }
    val c = MaterialTheme.colorScheme
    val card = rounded(38.dp)
    val plain = if (settings.tvFrost) 0.92f else 1f
    Row(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(
            Modifier.width(400.dp).fillMaxHeight().frosted(shapes, card, c.surfaceContainer, plain = plain).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(if (player) "Now Playing" else "Ready screen", Modifier.padding(start = 10.dp, top = 4.dp), style = MaterialTheme.typography.headlineSmallEmphasized, fontWeight = FontWeight.SemiBold)
            Text(if (held != null) "Arrows move it, OK drops it" else "OK picks one up to move it", Modifier.padding(start = 10.dp, bottom = 6.dp), style = MaterialTheme.typography.bodySmall, color = Soft)
            for (block in layout.blocks) key(block.kind) { Column(Modifier.slidesToPlace(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val spec = specs.first { it.kind == block.kind }
                val sided = spec.choices.any { it.key == SideOption }
                val movable = sided || block.kind in group
                BlockRow(
                    spec, block.on,
                    says = when {
                        sided -> if (layout.side(block.kind, spec.choices.first().default) == LeftSide) "Left" else "Right"
                        block.kind in group -> "${layout.blocks.filter { it.kind in group }.indexOfFirst { it.kind == block.kind } + 1}"
                        else -> ""
                    },
                    held = held == block.kind,
                    focus = rows.getValue(block.kind),
                    onOk = {
                        if (movable) held = if (held == block.kind) null else block.kind
                        else if (spec.canHide) set(layout.change(block.kind) { it.copy(on = !it.on) })
                    },
                    onMove = { set(layout.nudge(block.kind, it, group, spec)) },
                    onSwitch = { set(layout.change(block.kind) { it.copy(on = !it.on) }) },
                )
                if (spec.sizes.size > 1) SizeRow(block.size) { by ->
                    val next = spec.sizes[(spec.sizes.indexOf(block.size) + by).coerceIn(spec.sizes.indices)]
                    set(layout.change(block.kind) { it.copy(size = next) })
                }
            } }
            Row(Modifier.padding(top = 10.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvButton(R.drawable.ms_history, "Reset", height = 36.dp) {
                    held = null
                    layout = default.fit(specs, default)
                    change.setLayout(screen, null)
                }
                TvButton(R.drawable.ms_check, "Done", height = 36.dp, onClick = onDone)
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color(0xFF0B0A0A), rounded(24.dp)).border(1.dp, c.outlineVariant, rounded(24.dp)).padding(16.dp)) {
                if (player) PlayerPicture(layout, settings.tvCoverButtons) else ReadyPicture(layout)
            }
        }
    }
}

@Composable
private fun BlockRow(
    spec: BlockSpec, on: Boolean, says: String, held: Boolean, focus: FocusRequester,
    onOk: () -> Unit, onMove: (Arrow) -> Unit, onSwitch: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.weight(1f)) {
            Pick(
                onOk,
                Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent { e ->
                    if (!held) return@onPreviewKeyEvent false
                    val way = when (e.key) {
                        Key.DirectionUp -> Arrow.Up
                        Key.DirectionDown -> Arrow.Down
                        Key.DirectionLeft -> Arrow.Left
                        Key.DirectionRight -> Arrow.Right
                        else -> return@onPreviewKeyEvent false
                    }
                    if (e.type == KeyEventType.KeyDown) onMove(way)
                    true
                },
            ) {
                Row(Modifier.fillMaxWidth().background(if (held) c.primaryContainer else Color.Transparent).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(spec.icon), null, Modifier.size(18.dp), tint = if (on) c.primary else Soft)
                    Text(spec.label, Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.titleSmall, color = if (on) Color.White else Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(says, style = MaterialTheme.typography.labelMedium, color = Soft)
                }
            }
        }
        Box(Modifier.width(72.dp)) {
            if (spec.canHide) Pick(onSwitch, Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().padding(vertical = 3.dp), contentAlignment = Alignment.Center) {
                    // The row's what's pressed; this shows which way it is.
                    Switch(on, onCheckedChange = null, Modifier.focusProperties { canFocus = false })
                }
            }
        }
    }
}

/** A block's size: left and right change it. */
@Composable
private fun SizeRow(size: BlockSize, step: (Int) -> Unit) {
    Pick(
        { step(if (size == BlockSize.Large) -2 else 1) },
        Modifier.fillMaxWidth().padding(end = 78.dp).onPreviewKeyEvent { e ->
            val by = when (e.key) {
                Key.DirectionLeft -> -1
                Key.DirectionRight -> 1
                else -> return@onPreviewKeyEvent false
            }
            if (e.type == KeyEventType.KeyDown) step(by)
            true
        },
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 42.dp, end = 12.dp, top = 7.dp, bottom = 7.dp)) {
            Text("Size", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text("‹  ${size.label}  ›", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** A part of the small picture. */
@Composable
private fun PicturePart(label: String, modifier: Modifier, content: @Composable () -> Unit = {}) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier.background(c.secondaryContainer, rounded(10.dp)).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (label.isNotEmpty()) Text(label, style = MaterialTheme.typography.labelSmall, color = c.onSecondaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
        content()
    }
}

@Composable
private fun Icons(layout: ScreenLayout, specs: List<BlockSpec>, kinds: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (kind in layout.ordered(kinds)) {
            val spec = specs.first { it.kind == kind }
            Box(Modifier.size(16.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(spec.icon), spec.label, Modifier.size(11.dp), tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

@Composable
private fun BoxScope.Corner(layout: ScreenLayout, kind: String, default: String, says: String) {
    if (layout.shows(kind)) Text(
        says,
        Modifier.align(if (layout.side(kind, default) == LeftSide) Alignment.TopStart else Alignment.TopEnd),
        style = MaterialTheme.typography.labelSmall, color = Soft,
    )
}

@Composable
private fun BoxScope.PlayerPicture(layout: ScreenLayout, coverButtons: Boolean) {
    val right = layout.side(TvNowPlaying.Cover, LeftSide) == RightSide
    val cover = when (layout.size(TvNowPlaying.Cover)) {
        BlockSize.Small -> 74.dp
        BlockSize.Normal -> 88.dp
        BlockSize.Large -> 102.dp
    }
    val specs = TvNowPlaying.specs
    @Composable
    fun RowScope.Words() {
        if (layout.shows(TvNowPlaying.Lyrics)) PicturePart("Lyrics", Modifier.weight(1f).height(150.dp))
    }
    Row(Modifier.fillMaxSize().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        if (right) Words()
        val width = if (coverButtons) 200.dp else 160.dp
        Column(Modifier.width(width), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.Bottom) {
                PicturePart("Cover", Modifier.size(cover)) {
                    if (coverButtons) Icons(layout, specs, TvNowPlaying.Buttons)
                    Icons(layout, specs, listOf(TvNowPlaying.Favorite))
                }
                if (coverButtons) {
                    if (layout.shows(TvNowPlaying.UpNext)) PicturePart("Up next", Modifier.weight(1f).height(cover))
                } else PicturePart("", Modifier.weight(1f).height(cover)) {
                    for (kind in layout.ordered(TvNowPlaying.Buttons)) Text(specs.first { it.kind == kind }.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
            PicturePart("Song", Modifier.fillMaxWidth()) { Icons(layout, specs, listOf(TvNowPlaying.Shuffle, TvNowPlaying.Repeat)) }
        }
        if (!right) Words()
    }
    Corner(layout, TvNowPlaying.Clock, RightSide, "12:00")
    // Out of the clock's way when they share a corner.
    if (layout.shows(TvNowPlaying.Stats)) {
        val left = layout.side(TvNowPlaying.Stats, LeftSide) == LeftSide
        val shared = layout.shows(TvNowPlaying.Clock) && (layout.side(TvNowPlaying.Clock, RightSide) == LeftSide) == left
        Text(
            "Today 40m",
            Modifier.align(if (left) Alignment.TopStart else Alignment.TopEnd)
                .padding(start = if (shared && left) 40.dp else 0.dp, end = if (shared && !left) 40.dp else 0.dp),
            style = MaterialTheme.typography.labelSmall, color = Soft,
        )
    }
}

@Composable
private fun BoxScope.ReadyPicture(layout: ScreenLayout) {
    val statsLeft = layout.side(TvReady.Stats, RightSide) == LeftSide
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (layout.shows(TvReady.Stats) && statsLeft) PicturePart("Statistics", Modifier.width(150.dp).height(150.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (layout.shows(TvReady.Title)) Text("Ready\nwhen\nyou are", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (layout.shows(TvReady.Status)) Text("What's going on", style = MaterialTheme.typography.labelSmall, color = Soft)
            Icons(layout, TvReady.specs, TvReady.Buttons)
        }
        if (layout.shows(TvReady.Stats) && !statsLeft) PicturePart("Statistics", Modifier.width(150.dp).height(150.dp))
    }
    Corner(layout, TvReady.Clock, RightSide, "12:00")
}
