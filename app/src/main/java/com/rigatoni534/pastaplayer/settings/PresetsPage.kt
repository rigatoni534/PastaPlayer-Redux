@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.home.HomeLayout
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.layout.layout
import com.rigatoni534.pastaplayer.playlists.NameDialog
import com.rigatoni534.pastaplayer.share.PresetFiles
import com.rigatoni534.pastaplayer.share.rememberPresetOpener
import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.ui.glass.AlertDialog
import com.rigatoni534.pastaplayer.ui.glass.Button
import com.rigatoni534.pastaplayer.ui.glass.DropdownMenu
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.IconButton
import com.rigatoni534.pastaplayer.ui.glass.OutlinedTextField
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rounded
import kotlinx.coroutines.launch

private const val NotAPreset = "That doesn't look like a PastaPlayer preset. Check you copied all of it."

/** The presets page: saving the look, the user's saved ones, and the ones PastaPlayer comes with. */
internal fun LazyListScope.presetsItems(settings: AppSettings, onChange: SettingsChange) {
    item(key = "presets.actions") { PresetActions() }
    item(key = "presets.mine.header") { SectionHeader("Yours") }
    item(key = "presets.mine") { Saved(settings, onChange) }
    item(key = "presets.ours.header") { SectionHeader("To start from") }
    item(key = "presets.ours") { PresetGrid(BuiltInPresets.all, settings, onChange, saved = false) }
}

/** Save how it looks now, or add one from a code or a file. */
@Composable
private fun PresetActions() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var saving by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    FlowRow(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            haptics.tap()
            saving = true
        }) {
            Icon(painterResource(R.drawable.ms_add), null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Save this look")
        }
        FilledTonalButton(onClick = {
            haptics.tap()
            adding = true
        }) {
            Icon(painterResource(R.drawable.ms_download), null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Add one")
        }
    }
    if (saving) NameDialog("Save this look", "", "Save", { saving = false }) { name ->
        scope.launch {
            Presets.save(context, name)
            Toast.makeText(context, "Saved “$name”", Toast.LENGTH_SHORT).show()
        }
    }
    if (adding) AddPreset { adding = false }
}

/** A code pasted in, or a file opened. */
@Composable
private fun AddPreset(onDone: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf<String?>(null) }
    fun add(text: String) {
        val preset = presetIn(text)
        if (preset == null) {
            wrong = NotAPreset
            return
        }
        scope.launch {
            val added = Presets.add(context, preset)
            Toast.makeText(context, "Added “${added.name}”. Tap it to use it", Toast.LENGTH_SHORT).show()
            onDone()
        }
    }
    val open = rememberPresetOpener { text -> if (text == null) wrong = "Couldn't read that file." else add(text) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Add a preset") },
        text = {
            Column {
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it
                        wrong = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Preset code") },
                    singleLine = true,
                    isError = wrong != null,
                    supportingText = wrong?.let { { Text(it) } },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        code = clipboard.getText()?.text.orEmpty()
                        wrong = null
                    }) { Text("Paste") }
                    TextButton(onClick = open) { Text("Open a file") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { add(code) }, enabled = code.isNotBlank()) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

@Composable
private fun Saved(settings: AppSettings, onChange: SettingsChange) {
    val context = LocalContext.current
    val saved by remember { Presets.list(context) }.collectAsState(emptyList())
    if (saved.isEmpty()) Group(GroupPosition.Single) {
        SettingTitle(R.drawable.ms_auto_awesome, "Nothing saved yet")
        SettingSubtitle("Set PastaPlayer up the way you like it, then save it here to come back to it, or to send to someone")
    } else PresetGrid(saved, settings, onChange, saved = true)
}

/** Cards side by side, each a small picture of its look. */
@Composable
private fun PresetGrid(presets: List<Preset>, settings: AppSettings, onChange: SettingsChange, saved: Boolean) {
    val columns = if (LocalWide.current) 3 else 2
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in presets.chunked(columns)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (preset in row) Box(Modifier.weight(1f)) { PresetCard(preset, settings, onChange, saved) }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun PresetCard(preset: Preset, settings: AppSettings, onChange: SettingsChange, saved: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val snackbar = LocalSnackbar.current
    val clipboard = LocalClipboardManager.current
    val now by rememberUpdatedState(settings)
    val look = remember(preset) { Presets.apply(preset, AppSettings()) }
    val used = remember(preset, settings) { Presets.apply(preset, settings) == settings }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme

    fun takeOn() {
        haptics.tap()
        // How it looked, to go back to.
        val before = Presets.of("Before", now)
        onChange { Presets.apply(preset, it) }
        scope.launch {
            snackbar?.currentSnackbarData?.dismiss()
            val pressed = snackbar?.showSnackbar("Using “${preset.name}”", "Undo", duration = SnackbarDuration.Long)
            if (pressed == SnackbarResult.ActionPerformed) onChange { Presets.apply(before, it) }
        }
    }

    Surface(
        onClick = ::takeOn,
        modifier = Modifier.fillMaxWidth(),
        shape = rounded(24.dp),
        color = if (used) c.secondaryContainer else c.surfaceContainer,
    ) {
        Column(Modifier.padding(10.dp)) {
            PresetPicture(look)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(preset.name, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (used) Icon(painterResource(R.drawable.ms_check), "In use", Modifier.padding(end = 4.dp).size(18.dp), tint = c.primary)
                if (saved) Box {
                    IconButton(onClick = { menu = true }) { Icon(painterResource(R.drawable.ms_more_vert), "More for ${preset.name}") }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        fun pick(then: () -> Unit) {
                            menu = false
                            then()
                        }
                        DropdownMenuItem({ Text("Copy the code") }, onClick = {
                            pick {
                                clipboard.setText(AnnotatedString(preset.encode()))
                                Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
                            }
                        })
                        DropdownMenuItem({ Text("Share as a file") }, onClick = {
                            pick { PresetFiles.share(context, preset.name, preset.encode())?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }
                        })
                        DropdownMenuItem({ Text("Rename") }, onClick = { pick { renaming = true } })
                        DropdownMenuItem({ Text("Delete") }, onClick = { pick { deleting = true } })
                    }
                }
            }
        }
    }
    if (renaming) NameDialog("Rename preset", preset.name, "Rename", { renaming = false }) { name ->
        scope.launch {
            if (!Presets.rename(context, preset.name, name)) Toast.makeText(context, "There's already one called that", Toast.LENGTH_SHORT).show()
        }
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete “${preset.name}”?") },
        text = { Text("The look you're using stays as it is.") },
        confirmButton = {
            TextButton(onClick = {
                deleting = false
                scope.launch { Presets.delete(context, preset.name) }
            }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
    )
}

/** A tiny screen in the look: its colors, glass, corners, Home's blocks, a player button and the tabs. */
@Composable
internal fun PresetPicture(look: AppSettings) {
    val app = MaterialTheme.colorScheme
    val dark = when (look.themeMode) {
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
        ThemeMode.System -> isSystemInDarkTheme()
    }
    val own = remember(look.seedColor, look.colorStyle, dark) {
        dynamicColorScheme(
            seedColor = Color(look.seedColor),
            isDark = dark,
            style = PaletteStyle.valueOf(look.colorStyle.name),
            specVersion = ColorSpec.SpecVersion.SPEC_2025,
        )
    }
    // Wallpaper colors are whatever the app's wearing.
    val scheme = if (look.dynamicColor) app else own
    val floor = if (look.amoled && dark) Color.Black else scheme.surface
    val glass = look.liquidGlass || look.frostedGlass
    // Not through rounded(): these are the preset's corners, not the app's.
    fun corner(dp: Int) = RoundedCornerShape((dp * look.roundness).dp)
    val card = if (glass) scheme.surfaceContainerHighest.copy(alpha = if (look.liquidGlass) 0.45f else 0.75f) else scheme.surfaceContainerHigh

    @Composable
    fun Piece(modifier: Modifier, color: Color, shape: RoundedCornerShape = corner(8)) {
        Box(modifier.clip(shape).background(color).then(if (look.liquidGlass) Modifier.border(1.dp, Color.White.copy(alpha = 0.35f), shape) else Modifier))
    }

    Box(Modifier.fillMaxWidth().height(150.dp).clip(corner(16)).background(floor)) {
        if (look.songBackground != SongBackground.Off) {
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(scheme.primaryContainer.copy(alpha = 0.7f), Color.Transparent))))
        }
        if (glass || look.liveBackgroundEverywhere) {
            // Something behind the glass for it to show.
            Box(Modifier.offset(x = (-12).dp, y = 34.dp).size(64.dp).background(scheme.tertiary.copy(alpha = 0.55f), MaterialShapes.Cookie9Sided.toShape()))
            Box(Modifier.align(Alignment.CenterEnd).offset(x = 14.dp).size(58.dp).background(scheme.primary.copy(alpha = 0.55f), MaterialShapes.Sunny.toShape()))
        }
        Column(Modifier.matchParentSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.width(48.dp).height(7.dp).background(scheme.onSurface, CircleShape))
            val rows = remember(look.layouts) { look.layout(ScreenId.Home, HomeLayout.specs, HomeLayout.default).rows().filter { it[0].kind != "devices" }.take(3) }
            rows.forEachIndexed { i, row ->
                Row(Modifier.fillMaxWidth().height(if (i == 0) 34.dp else 20.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (block in row) Piece(Modifier.weight(1f).height(if (i == 0) 34.dp else 20.dp), if (i == 0) scheme.primaryContainer.copy(alpha = if (glass) 0.7f else 1f) else card, corner(if (i == 0) 12 else 8))
                }
            }
            Spacer(Modifier.weight(1f))
            // The player, with the cover's shape and the play button's.
            Row(Modifier.fillMaxWidth().clip(corner(12)).background(card).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                val cover = when (look.coverShape) {
                    CoverShape.Circle -> CircleShape
                    CoverShape.Square -> RoundedCornerShape(2.dp)
                    CoverShape.Rounded -> corner(6)
                }
                Box(Modifier.size(18.dp).background(scheme.tertiary, cover))
                Box(Modifier.weight(1f).padding(horizontal = 6.dp).height(4.dp).background(scheme.onSurfaceVariant.copy(alpha = 0.6f), CircleShape))
                val play = when (look.playerButtonShape) {
                    ButtonShape.Square -> corner(4)
                    ButtonShape.Cookie -> MaterialShapes.Cookie9Sided.toShape()
                    ButtonShape.Standard -> corner(8)
                    else -> CircleShape
                }
                Box(Modifier.width(if (look.playerButtonShape == ButtonShape.Pill) 26.dp else 18.dp).height(18.dp).background(scheme.primary, play))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (i in look.shownTabs.indices) Box(Modifier.width(if (i == 0) 14.dp else 6.dp).height(6.dp).background(if (i == 0) scheme.primary else scheme.outline, CircleShape))
            }
        }
    }
}
