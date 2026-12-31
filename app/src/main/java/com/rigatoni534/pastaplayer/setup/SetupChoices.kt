@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.setup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.lyrics.CarbonaraLine
import com.rigatoni534.pastaplayer.lyrics.WordTiming
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.settings.ThemeMode
import com.rigatoni534.pastaplayer.settings.ThemePreset
import com.rigatoni534.pastaplayer.settings.ThemePresets
import com.rigatoni534.pastaplayer.sync.AskWhenOn
import com.rigatoni534.pastaplayer.sync.PairAnother
import com.rigatoni534.pastaplayer.sync.Paired
import com.rigatoni534.pastaplayer.sync.Sync
import com.rigatoni534.pastaplayer.sync.Trouble
import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.frosted
import com.rigatoni534.pastaplayer.ui.glassOver
import com.rigatoni534.pastaplayer.ui.keepMoving
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.rememberSpin
import com.rigatoni534.pastaplayer.ui.rounded
import com.rigatoni534.pastaplayer.ui.springAt
import kotlin.math.roundToInt

/** A few big options side by side; the picked one swells and fills. */
@Composable
private fun <T> Choice(label: String, options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    val c = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val haptics = rememberHaptics()
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (value, name) ->
                val on = value == selected
                val weight by animateFloatAsState(if (on) 1.3f else 1f, motion.defaultSpatialSpec(), label = "choiceWeight")
                val corner by animateDpAsState(if (on) 28.dp else 12.dp, motion.defaultSpatialSpec(), label = "choiceCorner")
                Box(
                    Modifier
                        .weight(weight.coerceAtLeast(0.1f))
                        .heightIn(min = 56.dp)
                        .clip(rounded(corner.coerceAtLeast(0.dp)))
                        .background(if (on) c.primary else c.surfaceContainerHigh)
                        .selectable(on, role = Role.RadioButton) {
                            haptics.tap()
                            onPick(value)
                        }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(name, style = MaterialTheme.typography.titleSmallEmphasized, color = if (on) c.onPrimary else c.onSurface, textAlign = TextAlign.Center) }
            }
        }
    }
}

@Composable
private fun Swatch(preset: ThemePreset?, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val scheme = remember(preset) {
        preset?.let {
            dynamicColorScheme(
                seedColor = Color(it.seed), isDark = it.amoled, style = PaletteStyle.valueOf(it.style.name),
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
            )
        }
    }
    val size by animateDpAsState(if (selected) 56.dp else 44.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "swatch")
    val name = preset?.name ?: if (Device.isPc) "From the song" else "Song and wallpaper"
    Box(
        Modifier.size(60.dp).selectable(selected, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        val shape = if (selected) MaterialShapes.Cookie9Sided.toShape() else CircleShape
        val fill = if (scheme == null) Brush.sweepGradient(listOf(Color(0xFFFF6F61), Color(0xFFFDD835), Color(0xFF26A69A), Color(0xFF4A6CF7), Color(0xFFD81B60), Color(0xFFFF6F61)))
        else Brush.linearGradient(listOf(scheme.primary, scheme.tertiary))
        Box(Modifier.size(size.coerceAtLeast(1.dp)).clip(shape).background(fill), contentAlignment = Alignment.Center) {
            if (scheme == null) Icon(painterResource(R.drawable.ms_music_note), null, Modifier.size(22.dp), tint = Color.White)
            else if (selected) Icon(painterResource(R.drawable.ms_check), null, Modifier.size(24.dp), tint = scheme.onPrimary)
        }
    }
}

@Composable
private fun Swatches(wide: Boolean, settings: AppSettings, change: SettingsChange) {
    val haptics = rememberHaptics()
    val all = listOf<ThemePreset?>(null) + ThemePresets
    val one: @Composable (ThemePreset?) -> Unit = { preset ->
        Swatch(preset, settings.hasSetupColors(preset)) {
            haptics.tap()
            change { it.withSetupColors(preset) }
        }
    }
    Column(Modifier.fillMaxWidth()) {
        val picked = all.firstOrNull { settings.hasSetupColors(it) }
        val name = when {
            settings.hasSetupColors(null) -> if (Device.isPc) "from the song" else "from the song and wallpaper"
            else -> picked?.name ?: "your own"
        }
        Text("Colors: $name", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // A mouse can't drag a row along, so a wide window shows them all.
        if (wide) FlowRow(Modifier.fillMaxWidth().selectableGroup()) { all.forEach { one(it) } }
        else LazyRow(Modifier.fillMaxWidth().selectableGroup()) { items(all.size) { one(all[it]) } }
    }
}

@Composable
private fun Amount(label: String, low: String, high: String, value: Float, onChange: (Float) -> Unit) {
    val haptics = rememberHaptics()
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
            Text(
                when {
                    value < 0.5f -> low
                    value > 1.5f -> high
                    else -> ""
                },
                style = MaterialTheme.typography.labelLarge, color = c.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = { v ->
                val step = (v * 10).roundToInt() / 10f
                if (step != value) {
                    haptics.tick()
                    onChange(step)
                }
            },
            valueRange = 0f..2f,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

/** The player in little, over some shapes, in whatever look is picked. */
@Composable
private fun LookPreview(settings: AppSettings, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val backdrop = rememberLayerBackdrop()
    val spin = rememberSpin(motion > 0f, periodMillis = 40_000)
    // Whatever's changed, the play button gives a hop to show how bouncy it is now.
    val hop = remember { Animatable(1f) }
    LaunchedEffect(settings.motion, settings.roundness, settings.liquidGlass, settings.frostedGlass, settings.seedColor, settings.themeMode) {
        hop.snapTo(if (settings.motion > 0f) 0.6f else 1f)
        hop.animateTo(1f, springAt(settings.motion, 0.45f, 300f))
    }
    BoxWithConstraints(modifier.widthIn(max = 460.dp).heightIn(max = 520.dp).fillMaxSize().clip(rounded(40.dp)).clearAndSetSemantics { contentDescription = "Preview of the player" }) {
        val w = maxWidth
        val h = maxHeight
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop).background(c.surfaceContainerLow)) {
            Box(
                Modifier.align(Alignment.TopStart).size(h * 0.7f).graphicsLayer { rotationZ = spin.value; translationX = -size.width * 0.2f; translationY = -size.height * 0.15f }
                    .clip(MaterialShapes.Cookie9Sided.toShape()).background(c.primary),
            )
            Box(
                Modifier.align(Alignment.BottomEnd).size(h * 0.75f).graphicsLayer { rotationZ = -spin.value; translationX = size.width * 0.2f; translationY = size.height * 0.2f }
                    .clip(MaterialShapes.Cookie7Sided.toShape()).background(c.tertiary),
            )
        }
        val shape = rounded(32.dp)
        val pane = when (settings.setupLook) {
            SetupLook.Liquid -> Modifier.glassOver(backdrop, shape, c.surfaceContainer, 0.45f, blur = 4.dp, refraction = 18.dp)
            SetupLook.Frosted -> Modifier.frosted(backdrop, shape, c.surfaceContainer)
            SetupLook.Solid -> Modifier.background(c.surfaceContainer, shape)
        }
        val cover = min(w * 0.34f, h * 0.42f)
        Column(
            Modifier.align(Alignment.Center).width(min(w * 0.82f, 340.dp)).then(pane).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(cover).clip(rounded(28.dp)).background(Brush.linearGradient(listOf(c.primaryContainer, c.tertiaryContainer))), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ms_music_note), null, Modifier.size(cover * 0.4f), tint = c.onPrimaryContainer)
            }
            Text("Your favorite song", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
            Box(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(c.surfaceContainerHighest)) {
                Box(Modifier.fillMaxWidth(0.55f).height(8.dp).clip(CircleShape).background(c.primary))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Small(R.drawable.ms_skip_previous_fill)
                Box(
                    Modifier.size(width = 76.dp, height = 52.dp).graphicsLayer { scaleX = hop.value; scaleY = hop.value }.clip(rounded(20.dp)).background(c.primary),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(R.drawable.ms_play_arrow_fill), null, Modifier.size(28.dp), tint = c.onPrimary) }
                Small(R.drawable.ms_skip_next_fill)
            }
        }
    }
}

@Composable
private fun Small(icon: Int) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.size(44.dp).clip(rounded(16.dp)).background(c.secondaryContainer), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = c.onSecondaryContainer)
    }
}

@Composable
internal fun LookStep(wide: Boolean, settings: AppSettings, change: SettingsChange, onCode: () -> Unit) {
    StepPage(wide, "Make it yours", "Watch it change. Settings has much more.", share = 0.37f, stage = { LookPreview(settings) }) {
        Swatches(wide, settings, change)
        Choice("Theme", listOf(ThemeMode.System to "Auto", ThemeMode.Light to "Light", ThemeMode.Dark to "Dark"), settings.themeMode) { mode ->
            change { it.withSetupTheme(mode) }
        }
        Choice("Look", SetupLook.entries.map { it to it.label }, settings.setupLook) { look -> change { it.withSetupLook(look) } }
        Amount("Corners", "Square", "Very round", settings.roundness) { v -> change { it.copy(roundness = v) } }
        Amount("Bounce", "Calm", "Very bouncy", settings.motion) { v -> change { it.copy(motion = v) } }
        TextButton(onClick = onCode) { Text("I have a preset code") }
    }
}

@Composable
private fun StylePicker(title: String, screen: ScreenId, settings: AppSettings, change: SettingsChange) {
    val c = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val haptics = rememberHaptics()
    val picked = settings.startStyle(screen)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StartingStyles[screen].orEmpty().forEach { style ->
                val on = style == picked
                val lift by animateFloatAsState(if (on) 1f else 0.93f, motion.defaultSpatialSpec(), label = "styleLift")
                Column(Modifier.weight(1f).widthIn(max = 116.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = rounded(if (on) 32.dp else 20.dp),
                        color = if (on) c.surfaceContainerHighest else c.surfaceContainer,
                        border = if (on) BorderStroke(4.dp, c.primary) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { scaleX = lift; scaleY = lift }
                            .selectable(on, role = Role.RadioButton) {
                                haptics.tap()
                                change { it.withStartStyle(screen, style) }
                            }
                            .semantics { contentDescription = "$title: ${style.label}" },
                    ) { SketchPicture(style.sketch, Modifier.fillMaxWidth().height(170.dp)) }
                    Text(
                        style.label,
                        Modifier.padding(top = 4.dp).clearAndSetSemantics { },
                        style = MaterialTheme.typography.labelLarge, color = if (on) c.primary else c.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
internal fun LayoutStep(wide: Boolean, settings: AppSettings, change: SettingsChange) {
    val pickers: @Composable () -> Unit = {
        Column(Modifier.widthIn(max = 380.dp)) {
            StylePicker("Home", ScreenId.Home, settings, change)
            StylePicker("Now Playing", ScreenId.NowPlaying, settings, change)
        }
    }
    StepPage(
        wide, "Your layout", "Pick where to start. Every screen can be rearranged later.",
        stage = if (wide) ({
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(Modifier.verticalScroll(rememberScrollState())) { pickers() }
            }
        }) else null,
    ) { if (!wide) pickers() }
}

/** Two lines of our own, with when each word is sung. */
private class Sample(val text: String, val words: List<WordTiming>)

private fun sample(start: Long, vararg words: Pair<String, Long>): Sample {
    var at = 0
    var time = start
    val timed = words.map { (word, ms) ->
        WordTiming(at, at + word.length, time, time + ms).also {
            at += word.length + 1
            time += ms
        }
    }
    return Sample(words.joinToString(" ") { it.first }, timed)
}

private val First = sample(500, "Steam" to 520, "is" to 240, "rising" to 620, "off" to 300, "the" to 220, "stove" to 900)
private val Second = sample(3600, "and" to 280, "every" to 500, "window" to 620, "starts" to 420, "to" to 220, "sing" to 1100)
private const val Loop = 7600L

@Composable
private fun LyricsSample(modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    var now by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        var first = 0L
        keepMoving(smooth = true) { t ->
            if (first == 0L) first = t
            now = (t - first) / 1_000_000 % Loop
        }
    }
    Column(
        modifier.widthIn(max = 520.dp).fillMaxWidth().background(c.surfaceContainer, rounded(40.dp)).padding(horizontal = 12.dp, vertical = 24.dp)
            .clearAndSetSemantics { contentDescription = "Sample: lyrics lighting up word by word" },
    ) {
        listOf(First, Second).forEachIndexed { i, line ->
            val active = (now >= Second.words.first().startMs - 200) == (i == 1)
            val on by animateFloatAsState(if (active) 1f else 0f, label = "sampleLine")
            CarbonaraLine(
                line.text, line.words,
                now = { now },
                lit = { on },
                style = MaterialTheme.typography.headlineMediumEmphasized,
                color = c.onSurface,
                glow = c.primary,
                textLayer = { alpha = 0.4f + 0.6f * on },
                padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** A switch with what it does, the whole row to press. */
@Composable
private fun BigSwitch(title: String, about: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth().clip(rounded(28.dp)).background(c.surfaceContainerHigh)
            .toggleable(on, role = Role.Switch) {
                haptics.tap()
                onChange(it)
            }
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
            Text(about, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
        Switch(on, onCheckedChange = null)
    }
}

@Composable
internal fun LyricsStep(wide: Boolean, settings: AppSettings, change: SettingsChange) {
    StepPage(wide, "Sing along", "Lyrics light up word by word. Yours come from your song files and .lrc files.", share = 0.38f, stage = { LyricsSample() }) {
        BigSwitch(
            "Look up lyrics online",
            "For songs with none of their own, sends the title, artist, album and length to LRCLIB, a free lyrics library.",
            settings.lyricsOnline,
        ) { v -> change { it.copy(lyricsOnline = v) } }
    }
}

/** Sync's own switch, and pairing once it's on. */
@Composable
private fun SyncControls(about: String) {
    AskWhenOn()
    BigSwitch("Sync my devices", about, Sync.on, Sync::turn)
    if (Sync.on) Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Trouble()
        val peers by Sync.node.peers.collectAsState()
        if (peers.isNotEmpty()) Paired()
        PairAnother()
    }
}

@Composable
internal fun DevicesStep(wide: Boolean) {
    StepPage(wide, "Your devices", "One music life on your phone, PC and TV.", share = 0.34f, stage = { DevicesPicture(Sync.on, Modifier.fillMaxSize()) }) {
        SyncControls("Playlists, stats and settings travel straight over your own Wi-Fi, encrypted. No account.")
    }
}

@Composable
internal fun RestoreStep(wide: Boolean, onCode: () -> Unit) {
    StepPage(wide, "Welcome back", "Pair the device you already use, and your things come over.", share = 0.28f, stage = { DevicesPicture(Sync.on, Modifier.fillMaxSize()) }) {
        SyncControls("Turn this on here and on your other device, then pair them.")
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onCode) { Text("Or paste a preset code") }
    }
}

@Composable
internal fun DoneStep(wide: Boolean) {
    StepPage(
        wide, "All set", "Enjoy your music.", share = 0.5f,
        stage = { Burst() },
    ) { Spacer(Modifier.height(1.dp)) }
}

/** The shapes collected on the way, flying out of a big tick. */
@Composable
private fun Burst() {
    val motion = LocalMotion.current
    val out = remember { Animatable(if (motion > 0f) 0f else 1f) }
    LaunchedEffect(Unit) { out.animateTo(1f, springAt(motion, 0.55f, 60f)) }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val reach = min(maxWidth, maxHeight)
        val steps = SetupStep.entries.filter { it != SetupStep.Welcome && it != SetupStep.Done && it != SetupStep.Restore }
        steps.forEachIndexed { i, step ->
            val angle = i / steps.size.toFloat() * 6.2832f - 1.5708f
            Box(
                Modifier.size(reach * 0.14f).graphicsLayer {
                    val r = (reach * 0.4f).toPx() * out.value
                    translationX = kotlin.math.cos(angle) * r
                    translationY = kotlin.math.sin(angle) * r
                    rotationZ = out.value * 240f
                }.clip(stepShape(step).toShape()).background(stepColor(step)),
            )
        }
        ShapeBadge(MaterialShapes.Cookie12Sided, R.drawable.ms_check, size = reach * 0.5f)
    }
}
