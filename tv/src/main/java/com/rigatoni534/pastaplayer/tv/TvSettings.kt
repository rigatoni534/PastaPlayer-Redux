@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.tv

import androidx.compose.ui.graphics.graphicsLayer
import com.rigatoni534.pastaplayer.ui.focusPop
import com.rigatoni534.pastaplayer.ui.grows
import com.rigatoni534.pastaplayer.ui.appears
import com.rigatoni534.pastaplayer.ui.rounded
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.rigatoni534.pastaplayer.playback.Equalizer
import com.rigatoni534.pastaplayer.sync.Group
import android.os.Build
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import com.rigatoni534.pastaplayer.AppChannel
import com.rigatoni534.pastaplayer.settings.BuiltInPresets
import com.rigatoni534.pastaplayer.settings.Control
import com.rigatoni534.pastaplayer.settings.Here
import com.rigatoni534.pastaplayer.settings.PageId
import com.rigatoni534.pastaplayer.settings.Preset
import com.rigatoni534.pastaplayer.settings.Presets
import com.rigatoni534.pastaplayer.settings.SettingItem
import com.rigatoni534.pastaplayer.settings.Where
import com.rigatoni534.pastaplayer.settings.pagesFor
import com.rigatoni534.pastaplayer.settings.sectionsOf
import com.rigatoni534.pastaplayer.update.UpdateNotice
import kotlinx.coroutines.launch
import com.rigatoni534.pastaplayer.sync.Sync
import kotlin.math.roundToInt
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.extras.snowSeason
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.ui.frosted

/** Each page gets its own Material shape, the same as on the phone and the PC where they're drawn. */
@Composable
private fun PageId.tvShape(): Shape = when (this) {
    PageId.Look -> MaterialShapes.Cookie9Sided
    PageId.Presets -> MaterialShapes.Sunny
    PageId.Glass -> MaterialShapes.Clover4Leaf
    PageId.Layouts -> MaterialShapes.Cookie4Sided
    PageId.Snow -> MaterialShapes.SoftBurst
    PageId.Player -> MaterialShapes.Cookie6Sided
    PageId.Lyrics -> MaterialShapes.Puffy
    PageId.Library -> MaterialShapes.Cookie12Sided
    PageId.Sound -> MaterialShapes.Flower
    PageId.Devices -> MaterialShapes.Clover8Leaf
    PageId.Connections -> MaterialShapes.Pentagon
    PageId.Notifications -> MaterialShapes.Cookie7Sided
    PageId.About -> MaterialShapes.Gem
}.toShape()

/**
 * The TV's settings: the pages on the left, and the one the remote's on open beside them, as the
 * PC does it in a wide window. Right goes into a page, and back comes out of it. What's on the pages
 * is the same list the phone and the PC show, with the parts a TV has no use for left out.
 */
@Composable
internal fun TvSettings(settings: AppSettings, change: SettingsChange, shapes: Backdrop?, onBack: () -> Unit) {
    val here = Here(Where.Tv, "TV", season = snowSeason(), materialYou = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S, discord = false)
    val pages = pagesFor(settings, here)
    var page by remember { mutableStateOf(PageId.Look) }
    var inside by remember { mutableStateOf(false) }
    val rows = remember { PageId.entries.associateWith { FocusRequester() } }
    // Laying out a screen takes over until it's done.
    var editing by remember { mutableStateOf<ScreenId?>(null) }
    val laying = editing
    if (laying != null) {
        TvLayoutEditor(laying, settings, change, shapes) { editing = null }
        return
    }
    LaunchedEffect(Unit) { runCatching { rows.getValue(page).requestFocus() } }
    BackHandler { if (inside) runCatching { rows.getValue(page).requestFocus() } else onBack() }
    val c = MaterialTheme.colorScheme
    val card = rounded(38.dp)
    val plain = if (settings.tvFrost) 0.92f else 1f
    Row(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(
            Modifier.width(250.dp).fillMaxHeight().frosted(shapes, card, c.surfaceContainer, plain = plain)
                // Coming back from a page lands on that page's row, not on whichever is level with where you were.
                .focusProperties { onEnter = { rows.getValue(page).requestFocus() } }.focusGroup()
                .verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("Settings", Modifier.padding(start = 10.dp, top = 4.dp), style = MaterialTheme.typography.headlineMediumEmphasized, fontWeight = FontWeight.SemiBold)
            pages.forEachIndexed { i, p ->
                if (i == 0 || pages[i - 1].group != p.group) {
                    Text(p.group.title, Modifier.padding(start = 12.dp, top = 12.dp, bottom = 2.dp), style = MaterialTheme.typography.labelLarge, color = c.primary)
                }
                Category(p, p == page, rows.getValue(p)) { page = p }
            }
        }
        // Each page starts at its top.
        val scroll = remember(page) { androidx.compose.foundation.ScrollState(0) }
        Column(
            Modifier.weight(1f).fillMaxHeight().frosted(shapes, card, c.surfaceContainer, plain = plain)
                .onFocusChanged { inside = it.hasFocus }.focusGroup()
                .verticalScroll(scroll).appears(page, rise = 8.dp).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(page.title, Modifier.padding(start = 12.dp, bottom = 6.dp), style = MaterialTheme.typography.headlineSmallEmphasized, fontWeight = FontWeight.SemiBold)
            for (section in sectionsOf(page, settings, here)) {
                section.title?.let { Text(it, Modifier.padding(start = 14.dp, top = 10.dp, bottom = 2.dp), style = MaterialTheme.typography.labelLarge, color = c.primary) }
                for (item in section.items) {
                    androidx.compose.runtime.key(item.id) { Item(item, settings, change, here) { editing = it } }
                }
            }
        }
    }
}

/** One setting, with a row a remote can work. */
@Composable
private fun Item(item: SettingItem, settings: AppSettings, change: SettingsChange, here: Here, edit: (ScreenId) -> Unit) {
    when (item.id) {
        "presets.list" -> return PresetRows(settings, change)
        "sound.equalizer" -> return EqualizerPage(settings, change)
        "devices.sync" -> return SyncRows()
        "about.updates" -> return UpdateRow()
    }
    val about = item.about(settings, here)
    val enabled = item.enabled(settings, here)
    when (val control = item.control) {
        is Control.Toggle -> {
            val on = control.get(settings)
            Toggle(item.icon, item.title, about, on, enabled = enabled) { change { control.set(it, !on) } }
        }
        is Control.Slide -> {
            val value = control.get(settings)
            Slide(item.icon, item.title, control.says(value), value, control.range.start, control.tvTop, control.step, enabled) { v -> change { control.set(it, v) } }
        }
        is Control.Choice -> {
            val names = control.names(settings)
            val at = control.picked(settings)
            Step(item.icon, item.title, about, names.getOrNull(at) ?: "Your own", enabled) { by ->
                change { control.pick(it, if (at < 0) 0 else Math.floorMod(at + by, names.size)) }
            }
        }
        is Control.Colour -> {
            val now = control.get(settings)
            val at = control.swatches.indexOf(now)
            fun step(by: Int) = change { control.set(it, control.swatches[if (at < 0) 0 else Math.floorMod(at + by, control.swatches.size)]) }
            Choice(item.icon, item.title, "Left and right to step through them", onClick = { if (enabled) step(1) }, modifier = Modifier.sideways(enabled, ::step), enabled = enabled) {
                if (now == null) Text("‹  Usual  ›", style = MaterialTheme.typography.titleMedium)
                else Box(Modifier.size(28.dp).background(Color(now), CircleShape))
            }
        }
        is Control.Link -> {
            val screen = when (item.id) {
                "layouts.player" -> ScreenId.NowPlaying
                "layouts.ready" -> ScreenId.Home
                else -> return
            }
            Choice(item.icon, item.title, about, onClick = { edit(screen) }) { Icon(painterResource(R.drawable.ms_arrow_right), null) }
        }
        is Control.Note -> Note(about)
        is Control.Reset -> Choice(item.icon, item.title, about, onClick = { change(control.apply) }) {}
        is Control.Many, is Control.Custom -> Unit
    }
}

@Composable
private fun Note(text: String) {
    Text(text, Modifier.padding(start = 14.dp, top = 6.dp), style = MaterialTheme.typography.bodySmall, color = Soft)
}

/** Left and right on the remote, as steps back and on. */
private fun Modifier.sideways(enabled: Boolean, step: (Int) -> Unit): Modifier = onPreviewKeyEvent { e ->
    val by = when (e.key) {
        Key.DirectionLeft -> -1
        Key.DirectionRight -> 1
        else -> return@onPreviewKeyEvent false
    }
    // Off, left still goes back to the list of pages.
    if (!enabled) return@onPreviewKeyEvent false
    if (e.type == KeyEventType.KeyDown) step(by)
    true
}

/** One of several: left, right and OK step through them. */
@Composable
private fun Step(@DrawableRes icon: Int, title: String, text: String, now: String, enabled: Boolean = true, step: (Int) -> Unit) {
    Choice(icon, title, text.ifEmpty { "Left and right to change it" }, onClick = { if (enabled) step(1) }, modifier = Modifier.sideways(enabled, step), enabled = enabled) {
        Text("‹  $now  ›", style = MaterialTheme.typography.titleMedium)
    }
}

/** The presets to use. Saving, renaming and sharing them is for the phone and the PC, which have keyboards. */
@Composable
private fun PresetRows(settings: AppSettings, change: SettingsChange) {
    val context = LocalContext.current
    val saved by remember { Presets.list(context) }.collectAsState(emptyList())
    var before by remember { mutableStateOf<Preset?>(null) }

    @Composable
    fun row(preset: Preset) {
        val used = remember(preset, settings) { Presets.apply(preset, settings) == settings }
        val seed = remember(preset) { Presets.apply(preset, AppSettings()).seedColor }
        Choice(R.drawable.ms_auto_awesome, preset.name, if (used) "In use" else "Press OK to use it", onClick = {
            before = Presets.of("Before", settings)
            change { Presets.apply(preset, it) }
        }) {
            Box(Modifier.size(28.dp).background(Color(seed), CircleShape))
        }
    }
    before?.let { old ->
        Choice(R.drawable.ms_history, "Undo", "Back to how it looked", onClick = {
            change { Presets.apply(old, it) }
            before = null
        }) {}
    }
    if (saved.isNotEmpty()) {
        Note("Yours")
        for (preset in saved) androidx.compose.runtime.key("mine", preset.name) { row(preset) }
    }
    Note("To start from")
    for (preset in BuiltInPresets.all) androidx.compose.runtime.key("ours", preset.name) { row(preset) }
}

/** The version, and a newer one if there is one. */
@Composable
private fun UpdateRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var says by remember { mutableStateOf<String?>(null) }
    val release = UpdateNotice.release
    val progress = UpdateNotice.progress
    val version = AppChannel.displayVersion
    Choice(
        R.drawable.ms_download, "Updates",
        when {
            progress != null -> "Downloading… ${(progress * 100).toInt()}%"
            UpdateNotice.error != null -> UpdateNotice.error.orEmpty()
            release != null -> "Version ${release.version} is here. Press OK to get it"
            else -> says ?: "You're on $version. Press OK to check"
        },
        onClick = {
            if (release != null) UpdateNotice.install(context, release)
            else scope.launch {
                says = "Checking for updates…"
                says = when (UpdateNotice.checkNow(version)) {
                    null -> "Couldn't check for updates. Check your connection."
                    true -> null
                    false -> "You're up to date ($version)"
                }
            }
        },
    ) {}
}

/** One page's row in the list. Just being on it opens the page. */
@Composable
private fun Category(page: PageId, open: Boolean, focus: FocusRequester, onOpen: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) onOpen() }
    val fill by animateColorAsState(if (focused) c.secondaryContainer else if (open) c.surfaceContainerHighest else Color.Transparent, label = "fill")
    val shape = rounded(20.dp)
    Row(
        Modifier.fillMaxWidth().focusRequester(focus).focusPop(focused, 0.96f).background(fill, shape).picked(focused, shape).clip(shape)
            .clickable(source, null, onClick = onOpen).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(end = 12.dp).size(34.dp).background(c.primaryContainer, page.tvShape()), contentAlignment = Alignment.Center) {
            Icon(painterResource(page.icon), null, Modifier.size(18.dp), tint = c.onPrimaryContainer)
        }
        Text(page.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** A slider with a remote: left and right move it. */
@Composable
private fun Slide(@DrawableRes icon: Int, title: String, says: String, value: Float, from: Float, to: Float, step: Float, enabled: Boolean, set: (Float) -> Unit) {
    val c = MaterialTheme.colorScheme
    Choice(
        icon, title, says, onClick = {}, enabled = enabled,
        modifier = Modifier.sideways(enabled) { by -> set((((value + by * step) / step).roundToInt() * step).coerceIn(from, to)) },
    ) {
        val at = ((value - from) / (to - from)).coerceIn(0f, 1f)
        Box(Modifier.width(150.dp).height(18.dp), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.fillMaxWidth().height(8.dp).background(c.surfaceContainerHighest, CircleShape))
            Box(Modifier.width(150.dp * at).height(8.dp).background(c.primary, CircleShape))
            Box(Modifier.offset(x = 132.dp * at).size(18.dp).background(c.primary, CircleShape))
        }
    }
}

@Composable
private fun SyncRows() {
    val peers by Sync.node.peers.collectAsState()
    Toggle(R.drawable.ms_sync, "Sync group", "One Now Playing with your other devices", Group.on) { Group.turn(!Group.on) }
    if (!Group.on) {
        Text("Turn it on on each device that should share it.", Modifier.padding(start = 14.dp, top = 6.dp), style = MaterialTheme.typography.bodySmall, color = Soft)
        return
    }
    val devices = listOf(Sync.node.id to "this TV") + peers.filter { Sync.around[it.id]?.here == true }.map { it.id to it.name }
    val all = devices.map { it.first }.toSet()
    for ((id, name) in devices) {
        val picked = Group.outputs?.let { id in it } != false
        Toggle(R.drawable.ms_speaker, "Play on $name", "Whether the music comes out there", picked) {
            val next = (Group.outputs ?: all).let { if (picked) it - id else it + id }
            if (next.isNotEmpty()) Group.choose(if (next.containsAll(all)) null else next)
        }
    }
    Choice(
        R.drawable.ms_timer, "TV timing", "If the TV sounds behind, press right", onClick = {},
        modifier = Modifier.onPreviewKeyEvent { e ->
            val step = when (e.key) {
                Key.DirectionLeft -> -25
                Key.DirectionRight -> 25
                else -> return@onPreviewKeyEvent false
            }
            if (e.type == KeyEventType.KeyDown) Group.setTiming(Group.timingMs + step)
            true
        },
    ) { Text("‹  ${if (Group.timingMs > 0) "+" else ""}${Group.timingMs} ms  ›", style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun Toggle(@DrawableRes icon: Int, title: String, text: String, on: Boolean, first: Boolean = false, enabled: Boolean = true, flip: () -> Unit) {
    Choice(icon, title, text, onClick = { if (enabled) flip() }, first = first, enabled = enabled) {
        // The row's what's pressed; this shows which way it is.
        Switch(on, onCheckedChange = null, Modifier.focusProperties { canFocus = false })
    }
}

/** A row of the settings, with [end] showing where it stands. */
@Composable
private fun Choice(
    @DrawableRes icon: Int, title: String, text: String, onClick: () -> Unit, modifier: Modifier = Modifier, first: Boolean = false, enabled: Boolean = true,
    end: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    if (first) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val grow by animateFloatAsState(if (focused) 1.02f else 1f, grows(), label = "choice")
    val fill by animateColorAsState(if (focused) c.secondaryContainer else Color.Transparent, label = "fill")
    val shape = rounded(24.dp)
    Row(
        modifier.fillMaxWidth().graphicsLayer { scaleX = grow; scaleY = grow }.focusRequester(focus).background(fill, shape).picked(focused, shape).clip(shape)
            .clickable(source, null, onClick = onClick).alpha(if (enabled) 1f else 0.5f).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(end = 16.dp).size(40.dp).background(c.primaryContainer, MaterialShapes.Cookie9Sided.toShape()), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(20.dp), tint = c.onPrimaryContainer)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodySmall, color = Soft, maxLines = 2)
        }
        Box(Modifier.padding(start = 16.dp)) { end() }
    }
}

private fun presetName(settings: AppSettings) = Equalizer.Presets.firstOrNull { it.gains == settings.eqGains }?.name ?: "Your own"

/**
 * The equalizer with a remote: a preset to step through, and the bands. Press OK on a band to take
 * hold of it, move it up and down, and press OK or back to let go.
 */
@Composable
private fun EqualizerPage(settings: AppSettings, change: SettingsChange) {
    var held by remember { mutableStateOf(-1) }
    BackHandler(held >= 0) { held = -1 }
    val c = MaterialTheme.colorScheme
    val gains = Equalizer.tidy(settings.eqGains)
    fun step(by: Int) {
        val all = Equalizer.Presets.map { it.gains } + listOfNotNull(settings.eqOwn)
        val at = all.indexOf(gains)
        val next = all[Math.floorMod(if (at < 0) 0 else at + by, all.size)]
        change { it.copy(equalizer = true, eqGains = next) }
    }
    Toggle(R.drawable.ms_graphic_eq, "Equalizer", "Shapes the sound of what this TV plays", settings.equalizer) {
        change { it.copy(equalizer = !it.equalizer) }
    }
    Choice(
        R.drawable.ms_album, "Preset", "Left and right to step through them", onClick = { step(1) },
        modifier = Modifier.onPreviewKeyEvent { e ->
            val by = when (e.key) {
                Key.DirectionLeft -> -1
                Key.DirectionRight -> 1
                else -> return@onPreviewKeyEvent false
            }
            if (e.type == KeyEventType.KeyDown) step(by)
            true
        },
    ) { Text("‹  ${presetName(settings)}  ›", style = MaterialTheme.typography.titleMedium) }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        for ((i, hz) in Equalizer.Bands.withIndex()) {
            val source = remember { MutableInteractionSource() }
            val focused by source.collectIsFocusedAsState()
            val grabbed = held == i
            val shape = rounded(20.dp)
            val db = gains[i]
            fun move(by: Float) {
                val next = gains.toMutableList().also { it[i] = (db + by).coerceIn(-Equalizer.Most, Equalizer.Most) }
                change { it.copy(equalizer = true, eqGains = next, eqOwn = next) }
            }
            Column(
                Modifier.width(50.dp).onPreviewKeyEvent { e ->
                    if (!grabbed) return@onPreviewKeyEvent false
                    val by = when (e.key) {
                        Key.DirectionUp -> 1f
                        Key.DirectionDown -> -1f
                        Key.DirectionLeft, Key.DirectionRight -> 0f
                        else -> return@onPreviewKeyEvent false
                    }
                    if (e.type == KeyEventType.KeyDown && by != 0f) move(by)
                    true
                }
                    .background(if (grabbed) c.primaryContainer else if (focused) c.secondaryContainer else Color.Transparent, shape)
                    .focusPop(focused).picked(focused, shape).clip(shape).clickable(source, null) { held = if (grabbed) -1 else i }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("${if (db > 0) "+" else ""}${db.roundToInt()}", style = MaterialTheme.typography.labelLarge)
                Box(Modifier.padding(vertical = 8.dp).width(10.dp).height(140.dp).background(c.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.TopCenter) {
                    val at = (Equalizer.Most - db) / (2 * Equalizer.Most)
                    Box(Modifier.offset(y = 122.dp * at).size(18.dp).background(c.primary, CircleShape))
                }
                Text(if (hz >= 1_000) "${hz / 1_000}k" else "$hz", style = MaterialTheme.typography.labelMedium, color = Soft)
            }
        }
    }
    Text(
        if (held >= 0) "Up and down to move it, OK when done" else "Press OK on a band to move it",
        Modifier.padding(start = 12.dp, top = 8.dp), style = MaterialTheme.typography.bodySmall, color = Soft,
    )
}
