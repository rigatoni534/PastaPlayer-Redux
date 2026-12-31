@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.rigatoni534.pastaplayer.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.home.HomeLayout
import com.rigatoni534.pastaplayer.layout.LayoutEditor
import com.rigatoni534.pastaplayer.layout.ScreenEditor
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.layout.layout
import com.rigatoni534.pastaplayer.layout.setLayout
import com.rigatoni534.pastaplayer.library.LibraryDefault
import com.rigatoni534.pastaplayer.library.LibrarySpecs
import com.rigatoni534.pastaplayer.more.MoreLayout
import com.rigatoni534.pastaplayer.player.ButtonOptions
import com.rigatoni534.pastaplayer.player.PlayerEditor
import com.rigatoni534.pastaplayer.stats.StatsLayout
import com.rigatoni534.pastaplayer.sync.PlayOnSheet
import com.rigatoni534.pastaplayer.ui.LocalPageSides
import com.rigatoni534.pastaplayer.ui.LocalSolidSurface
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.ui.glass.ModalBottomSheet
import com.rigatoni534.pastaplayer.ui.glass.Switch
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rememberReorder
import com.rigatoni534.pastaplayer.ui.reorderHandle
import com.rigatoni534.pastaplayer.ui.reordered

/** What a [Control.Link] opens over Settings: a screen's layout editor, or a sheet. */
@Composable
internal fun SettingsOverlay(id: String, settings: AppSettings, onChange: SettingsChange, onDone: () -> Unit) {
    when (id) {
        "layouts.home" -> ScreenEditor(ScreenId.Home, settings.layout(ScreenId.Home, HomeLayout.specs, HomeLayout.default), HomeLayout.specs, onChange, onDone, "Your Home", HomeLayout::sketch)
        "layouts.more" -> ScreenEditor(ScreenId.More, settings.layout(ScreenId.More, MoreLayout.specs, MoreLayout.default), MoreLayout.specs, onChange, onDone, "Your More page", MoreLayout::sketch)
        "layouts.stats" -> ScreenEditor(ScreenId.Stats, settings.layout(ScreenId.Stats, StatsLayout.specs, StatsLayout.default), StatsLayout.specs, onChange, onDone, "Your statistics", StatsLayout::sketch)
        "layouts.library" -> Over {
            LayoutEditor(
                settings.layout(ScreenId.Library, LibrarySpecs, LibraryDefault), LibrarySpecs,
                onChange = { onChange.setLayout(ScreenId.Library, it) },
                onReset = { onChange.setLayout(ScreenId.Library, null) },
                onDone = onDone,
                title = "Your Library",
            )
        }
        "layouts.player" -> Over { PlayerEditor(false, settings, onChange, onDone) }
        "layouts.lyrics" -> Over { PlayerEditor(true, settings, onChange, onDone) }
        "layouts.tabs" -> Sheet(onDone) { TabOptions(settings, onChange) }
        "player.buttons" -> Sheet(onDone) { ButtonOptions(settings, onChange) }
        "sound.output" -> PlayOnSheet(onDone)
    }
}

/** An editor over all of Settings, clear of the tabs down the side of a wide window. */
@Composable
private fun Over(content: @Composable () -> Unit) {
    val solid = LocalSolidSurface.current.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.surface
    val sides = LocalPageSides.current
    val wide = LocalWide.current
    Box(Modifier.fillMaxSize().background(solid).pointerInput(Unit) {}) {
        Box(if (wide) Modifier.padding(start = (sides.start - 24.dp).coerceAtLeast(0.dp), end = (sides.end - 24.dp).coerceAtLeast(0.dp)) else Modifier) {
            content()
        }
    }
}

@Composable
private fun Sheet(onDone: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDone, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) { content() }
}

/** Which tabs there are, and their order. Settings is always one of them. */
@Composable
internal fun TabOptions(settings: AppSettings, change: SettingsChange) {
    // Moves at once; stored when it's let go.
    var shown by remember(settings.tabs) { mutableStateOf(settings.tabs) }
    val list = rememberLazyListState()
    val haptics = rememberHaptics()
    val reorder = rememberReorder(
        list,
        order = { shown.map { it.tab } },
        onMove = { from, to ->
            shown = shown.toMutableList().apply { add(to, removeAt(from)) }
            haptics.tick()
        },
        onDrop = { change { it.copy(tabs = shown) } },
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp).navigationBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tabs", style = MaterialTheme.typography.headlineSmallEmphasized, modifier = Modifier.weight(1f))
            TextButton(onClick = { change { it.copy(tabs = DefaultTabs) } }) { Text("Reset") }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), state = list) {
            items(shown, key = { it.tab }) { choice ->
                Row(
                    (if (reorder.dragging == choice.tab) Modifier.reordered(reorder) else Modifier).fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.reorderHandle(reorder, choice.tab).size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ms_drag_handle), "Drag to move ${choice.tab.label}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(choice.tab.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (choice.tab != AppTab.Settings) Switch(choice.on, onCheckedChange = { on ->
                        haptics.tap()
                        shown = shown.map { if (it.tab == choice.tab) it.copy(on = on) else it }
                        change { it.copy(tabs = shown) }
                    })
                }
            }
        }
    }
}
