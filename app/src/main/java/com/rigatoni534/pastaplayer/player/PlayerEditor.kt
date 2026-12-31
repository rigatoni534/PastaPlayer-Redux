@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.layout.LayoutEditor
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.layout.ScreenLayout
import com.rigatoni534.pastaplayer.layout.layout
import com.rigatoni534.pastaplayer.layout.setLayout
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.ButtonShape
import com.rigatoni534.pastaplayer.settings.DefaultButtons
import com.rigatoni534.pastaplayer.settings.FontSheet
import com.rigatoni534.pastaplayer.settings.GestureAction
import com.rigatoni534.pastaplayer.settings.LyricsAlign
import com.rigatoni534.pastaplayer.settings.LyricsWordStyle
import com.rigatoni534.pastaplayer.settings.PlayerButton
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.FilterChip
import com.rigatoni534.pastaplayer.ui.glass.ModalBottomSheet
import com.rigatoni534.pastaplayer.ui.glass.Slider
import com.rigatoni534.pastaplayer.ui.glass.Switch
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rememberReorder
import com.rigatoni534.pastaplayer.ui.reorderHandle
import com.rigatoni534.pastaplayer.ui.reordered
import com.rigatoni534.pastaplayer.ui.rounded
import kotlin.math.roundToInt

private enum class Options { Buttons, Gestures, Text }

/**
 * The layout editor for the player, or for its lyrics screen: the blocks, a few layouts to start
 * from, a little picture of the result, and the options that go with that screen.
 */
@Composable
internal fun PlayerEditor(lyrics: Boolean, settings: AppSettings, change: SettingsChange, onDone: () -> Unit) {
    val screen = if (lyrics) ScreenId.Lyrics else ScreenId.NowPlaying
    val specs = if (lyrics) LyricsBlocks else PlayerBlocks
    val default = if (lyrics) DefaultLyricsScreen else DefaultPlayer
    val starts = if (lyrics) LyricsStarts else PlayerStarts
    val layout = settings.layout(screen, specs, default)
    var options by remember { mutableStateOf<Options?>(null) }
    LayoutEditor(
        layout, specs,
        onChange = { change.setLayout(screen, it) },
        onReset = { change.setLayout(screen, null) },
        onDone = onDone,
        title = if (lyrics) "Edit lyrics screen" else "Edit player",
        preview = { shown ->
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Miniature(shown, lyrics)
                Column(Modifier.weight(1f)) {
                    Text("Start from", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (start in starts) FilterChip(
                            selected = shown == (start.layout ?: default).fit(specs, default),
                            onClick = { change.setLayout(screen, start.layout) },
                            label = { Text(start.name) },
                        )
                    }
                    FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (lyrics) FilledTonalButton(onClick = { options = Options.Text }) { Text("Text style") }
                        else {
                            FilledTonalButton(onClick = { options = Options.Buttons }) { Text("Buttons") }
                            FilledTonalButton(onClick = { options = Options.Gestures }) { Text("Gestures") }
                        }
                    }
                }
            }
        },
    )
    val which = options ?: return
    ModalBottomSheet(onDismissRequest = { options = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        when (which) {
            Options.Buttons -> ButtonOptions(settings, change)
            Options.Gestures -> GestureOptions(settings, change)
            Options.Text -> LyricsOptions(settings, change)
        }
    }
}

/** A small picture of the screen: a bar, and a block for each block. */
@Composable
private fun Miniature(layout: ScreenLayout, lyrics: Boolean) {
    val c = MaterialTheme.colorScheme
    val (above, below) = panes(layout)
    val cover = layout.blocks.firstOrNull { it.kind == CoverKind && it.on }
    fun height(kind: String) = when (kind) {
        "title" -> 14
        "controls" -> 18
        "seek" -> 8
        "details", "lyric" -> 6
        else -> 10
    }.dp

    @Composable
    fun Pane(kinds: List<String>) {
        if (kinds.isEmpty()) return
        Column(Modifier.fillMaxWidth().clip(rounded(10.dp)).background(c.surfaceContainerHighest).padding(4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for (kind in kinds) Box(
                Modifier.fillMaxWidth(if (kind == "seek" || kind == "controls") 1f else 0.75f).align(Alignment.CenterHorizontally).height(height(kind))
                    .clip(CircleShape).background(if (kind == "controls") c.primary else c.onSurfaceVariant.copy(alpha = 0.4f)),
            )
        }
    }

    Column(
        Modifier.width(92.dp).height(188.dp).clip(rounded(16.dp)).background(c.surfaceContainer).border(1.dp, c.outlineVariant, rounded(16.dp)).padding(5.dp)
            .semantics { contentDescription = "Preview" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.fillMaxWidth(0.5f).height(5.dp).clip(CircleShape).background(c.onSurfaceVariant.copy(alpha = 0.4f)))
        Pane(above.map { it.kind })
        Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            val side = when (cover?.size) {
                BlockSize.Small -> 40
                BlockSize.Large -> 76
                else -> 62
            }.dp
            if (lyrics) {
                if (cover != null) Box(Modifier.size(side / 2).clip(rounded(6.dp)).background(c.primaryContainer))
                for (w in listOf(0.9f, 0.7f, 0.8f, 0.5f)) Box(Modifier.padding(top = 4.dp).fillMaxWidth(w).height(5.dp).clip(CircleShape).background(c.primary.copy(alpha = 0.6f)))
            } else if (cover != null) Box(Modifier.size(side).clip(rounded(10.dp)).background(c.primaryContainer))
        }
        Pane(below.map { it.kind })
    }
}

/** Which buttons the player has, their order, size and shape. */
@Composable
internal fun ButtonOptions(settings: AppSettings, change: SettingsChange) {
    // Moves at once; stored when it's let go.
    var shown by remember(settings.playerButtons) { mutableStateOf(settings.playerButtons) }
    var size by remember(settings.playerButtonSize) { mutableFloatStateOf(settings.playerButtonSize) }
    val list = rememberLazyListState()
    val haptics = rememberHaptics()
    val reorder = rememberReorder(
        list,
        order = { shown.map { it.button } },
        onMove = { from, to ->
            shown = shown.toMutableList().apply { add(to, removeAt(from)) }
            haptics.tick()
        },
        onDrop = { change { it.copy(playerButtons = shown) } },
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).navigationBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Buttons", style = MaterialTheme.typography.headlineSmallEmphasized, modifier = Modifier.weight(1f))
            TextButton(onClick = { change { it.copy(playerButtons = DefaultButtons, playerButtonSize = 1f, playerButtonShape = ButtonShape.Standard) } }) { Text("Reset") }
        }
        Text("Size ${(size * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
        Slider(
            value = size, onValueChange = { size = (it * 20).roundToInt() / 20f }, valueRange = 0.5f..1.6f,
            onValueChangeFinished = { change { it.copy(playerButtonSize = size) } },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (shape in ButtonShape.entries) FilterChip(
                selected = settings.playerButtonShape == shape,
                onClick = { change { it.copy(playerButtonShape = shape) } },
                label = { Text(shape.label) },
            )
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), state = list) {
            items(shown, key = { it.button }) { choice ->
                Row(
                    (if (reorder.dragging == choice.button) Modifier.reordered(reorder) else Modifier).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.reorderHandle(reorder, choice.button).size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ms_drag_handle), "Drag to move ${choice.button.label}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(choice.button.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (choice.button != PlayerButton.Play) Switch(choice.on, onCheckedChange = { on ->
                        shown = shown.map { if (it.button == choice.button) it.copy(on = on) else it }
                        change { it.copy(playerButtons = shown) }
                    })
                }
            }
        }
    }
}

/** What swiping, double tapping and holding the cover do. */
@Composable
internal fun GestureOptions(settings: AppSettings, change: SettingsChange) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
        Text("On the cover", style = MaterialTheme.typography.headlineSmallEmphasized)
        Picker("Swipe sideways", GestureAction.entries, settings.coverSwipe, { it.label }) { v -> change { it.copy(coverSwipe = v) } }
        // Tapped or held rather than swiped, Skip only goes on to the next song.
        Picker("Double tap", GestureAction.entries, settings.coverDoubleTap, { it.label }) { v -> change { it.copy(coverDoubleTap = v) } }
        Picker("Hold", GestureAction.entries, settings.coverHold, { it.label }) { v -> change { it.copy(coverHold = v) } }
    }
}

/** The usual colour, then white and a few soft ones that read on a cover's colours. */
private val Swatches: List<Int?> = listOf(null) +
    listOf(0xFFFFFFFF, 0xFFFFD54F, 0xFFFFAB91, 0xFFF48FB1, 0xFFCE93D8, 0xFF90CAF9, 0xFF80CBC4, 0xFFA5D6A7).map { it.toInt() }

/** How the words look: where they sit, their type, how they light up and their colours. */
@Composable
internal fun LyricsOptions(settings: AppSettings, change: SettingsChange) {
    var spacing by remember(settings.lyricsSpacing) { mutableFloatStateOf(settings.lyricsSpacing) }
    var fonts by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 24.dp).navigationBarsPadding()) {
        item {
            Text("Lyrics text", style = MaterialTheme.typography.headlineSmallEmphasized)
            Picker("Alignment", LyricsAlign.entries, settings.lyricsAlign, { it.label }) { v -> change { it.copy(lyricsAlign = v) } }
            Picker("Words light up", LyricsWordStyle.entries, settings.lyricsWordStyle, { it.label }) { v -> change { it.copy(lyricsWordStyle = v) } }
            Text("Space between lines ${(spacing * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
            Slider(
                value = spacing, onValueChange = { spacing = (it * 10).roundToInt() / 10f }, valueRange = 0.5f..2.5f,
                onValueChangeFinished = { change { it.copy(lyricsSpacing = spacing) } },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Font", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { fonts = true }) { Text(settings.lyricsFont ?: "The app's") }
            }
            Picker("Weight", listOf(null, 300, 400, 500, 600, 700, 800, 900), settings.lyricsWeight, { it?.toString() ?: "Usual" }) { v -> change { it.copy(lyricsWeight = v) } }
            Colors("Sung words", settings.lyricsSungColor) { v -> change { it.copy(lyricsSungColor = v) } }
            Colors("Words to come", settings.lyricsUpcomingColor) { v -> change { it.copy(lyricsUpcomingColor = v) } }
            Colors("Backing vocals", settings.lyricsBackingColor) { v -> change { it.copy(lyricsBackingColor = v) } }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (fonts) FontSheet(settings.lyricsFont, onDismiss = { fonts = false }) { name ->
        change { it.copy(lyricsFont = name) }
        fonts = false
    }
}

@Composable
private fun <T> Picker(label: String, all: List<T>, picked: T, name: (T) -> String, onPick: (T) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (value in all) FilterChip(selected = value == picked, onClick = { onPick(value) }, label = { Text(name(value)) })
    }
}

@Composable
private fun Colors(label: String, picked: Int?, onPick: (Int?) -> Unit) {
    val c = MaterialTheme.colorScheme
    Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (argb in Swatches) {
            val on = argb == picked
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(argb?.let { Color(it) } ?: c.surfaceContainerHighest)
                    .border(if (on) 3.dp else 1.dp, if (on) c.primary else c.outlineVariant, CircleShape)
                    .clickable(onClickLabel = if (argb == null) "Usual colour" else "Pick colour") { onPick(argb) }
                    .semantics { contentDescription = if (argb == null) "Usual" else "Colour ${Swatches.indexOf(argb)}" },
                contentAlignment = Alignment.Center,
            ) {
                if (argb == null) Icon(painterResource(R.drawable.ms_close), null, Modifier.size(16.dp), tint = c.onSurfaceVariant)
            }
        }
    }
}
