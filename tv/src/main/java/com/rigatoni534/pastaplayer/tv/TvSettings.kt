@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.tv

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

/** The pages of the settings, under the same headings as on the phone and the PC. */
private enum class Page(val title: String, val heading: String, @param:DrawableRes val icon: Int) {
    Look("Look & feel", "Appearance", R.drawable.ms_palette),
    Snow("Snow", "Appearance", R.drawable.ms_ac_unit),
    Lyrics("Lyrics", "Music", R.drawable.ms_lyrics),
    Equalizer("Equalizer", "Music", R.drawable.ms_equalizer),
    Sync("Sync group", "Connected", R.drawable.ms_sync),
}

/** Each page gets its own Material shape. */
@Composable
private fun Page.shape(): Shape = when (this) {
    Page.Look -> MaterialShapes.Cookie9Sided
    Page.Snow -> MaterialShapes.Clover4Leaf
    Page.Lyrics -> MaterialShapes.Puffy
    Page.Equalizer -> MaterialShapes.Flower
    Page.Sync -> MaterialShapes.Clover8Leaf
}.toShape()

/**
 * The TV's settings: the pages on the left, and the one the remote's on open beside them, as the
 * PC does it in a wide window. Right goes into a page, and back comes out of it.
 */
@Composable
internal fun TvSettings(settings: AppSettings, change: SettingsChange, shapes: Backdrop?, onBack: () -> Unit) {
    // Snow's only offered in season, as on the phone.
    val pages = Page.entries.filter { it != Page.Snow || snowSeason() }
    var page by remember { mutableStateOf(Page.Look) }
    var inside by remember { mutableStateOf(false) }
    val rows = remember { Page.entries.associateWith { FocusRequester() } }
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
                if (i == 0 || pages[i - 1].heading != p.heading) {
                    Text(p.heading, Modifier.padding(start = 12.dp, top = 12.dp, bottom = 2.dp), style = MaterialTheme.typography.labelLarge, color = c.primary)
                }
                Category(p, p == page, rows.getValue(p)) { page = p }
            }
        }
        Column(
            Modifier.weight(1f).fillMaxHeight().frosted(shapes, card, c.surfaceContainer, plain = plain)
                .onFocusChanged { inside = it.hasFocus }.focusGroup()
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(page.title, Modifier.padding(start = 12.dp, bottom = 6.dp), style = MaterialTheme.typography.headlineSmallEmphasized, fontWeight = FontWeight.SemiBold)
            when (page) {
                Page.Look -> LookPage(settings, change) { editing = it }
                Page.Snow -> SnowPage(settings, change)
                Page.Lyrics -> LyricsPage(settings, change)
                Page.Equalizer -> EqualizerPage(settings, change)
                Page.Sync -> SyncPage()
            }
        }
    }
}

/** One page's row in the list. Just being on it opens the page. */
@Composable
private fun Category(page: Page, open: Boolean, focus: FocusRequester, onOpen: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) onOpen() }
    val fill by animateColorAsState(if (focused) c.secondaryContainer else if (open) c.surfaceContainerHighest else Color.Transparent, label = "fill")
    val shape = rounded(20.dp)
    Row(
        Modifier.fillMaxWidth().focusRequester(focus).background(fill, shape).picked(focused, shape).clip(shape)
            .clickable(source, null, onClick = onOpen).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(end = 12.dp).size(34.dp).background(c.primaryContainer, page.shape()), contentAlignment = Alignment.Center) {
            Icon(painterResource(page.icon), null, Modifier.size(18.dp), tint = c.onPrimaryContainer)
        }
        Text(page.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun LookPage(settings: AppSettings, change: SettingsChange, edit: (ScreenId) -> Unit) {
    Toggle(R.drawable.ms_album, "Buttons on the cover", "Circles on the art, with Up next beside it", settings.tvCoverButtons) {
        change { it.copy(tvCoverButtons = !it.tvCoverButtons) }
    }
    Toggle(R.drawable.ms_water_drop, "Frosted glass", "Off is solid, and lighter on the TV", settings.tvFrost) {
        change { it.copy(tvFrost = !it.tvFrost) }
    }
    Toggle(R.drawable.ms_interests, "Bouncing shapes", "Shapes drift behind Now Playing too", settings.tvPlayerShapes) {
        change { it.copy(tvPlayerShapes = !it.tvPlayerShapes) }
    }
    Choice(R.drawable.ms_edit, "Now Playing layout", "Move and hide what's on it", onClick = { edit(ScreenId.NowPlaying) }) {
        Icon(painterResource(R.drawable.ms_arrow_right), null)
    }
    Choice(R.drawable.ms_home, "Ready screen layout", "What it shows, and on which side", onClick = { edit(ScreenId.Home) }) {
        Icon(painterResource(R.drawable.ms_arrow_right), null)
    }
}

/** The same settings as the phone's and the PC's, and shared with them. */
@Composable
private fun SnowPage(settings: AppSettings, change: SettingsChange) {
    Toggle(R.drawable.ms_ac_unit, "Snow", "Falls over the screen. Also on your other devices", settings.snowfall) {
        change { it.copy(snowfall = !it.snowfall) }
    }
    Toggle(R.drawable.ms_ac_unit, "Snow on the ground", "Collects along the bottom", settings.snowPile) {
        change { it.copy(snowPile = !it.snowPile) }
    }
    // The TV draws no more than twice the usual, however much the others are set to.
    Slide(R.drawable.ms_cloud, "How much falls", amount(settings.snowRate), settings.snowRate, 0.2f, 2f) { v -> change { it.copy(snowRate = v) } }
    Slide(R.drawable.ms_timer, "How fast it falls", "${"%.1f".format(settings.snowSpeed)}×", settings.snowSpeed, 0.3f, 2.5f) { v -> change { it.copy(snowSpeed = v) } }
}

private fun amount(rate: Float) = when {
    rate < 0.5f -> "A few flakes"
    rate < 0.9f -> "Light"
    rate < 1.3f -> "Normal"
    rate < 1.7f -> "Heavy"
    else -> "Blizzard"
}

/** A slider with a remote: left and right move it. */
@Composable
private fun Slide(@DrawableRes icon: Int, title: String, says: String, value: Float, from: Float, to: Float, set: (Float) -> Unit) {
    val c = MaterialTheme.colorScheme
    Choice(
        icon, title, says, onClick = {},
        modifier = Modifier.onPreviewKeyEvent { e ->
            val by = when (e.key) {
                Key.DirectionLeft -> -0.1f
                Key.DirectionRight -> 0.1f
                else -> return@onPreviewKeyEvent false
            }
            if (e.type == KeyEventType.KeyDown) set((((value + by) * 10).roundToInt() / 10f).coerceIn(from, to))
            true
        },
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
private fun LyricsPage(settings: AppSettings, change: SettingsChange) {
    Toggle(R.drawable.ms_light_mode, "Glow", "Words light up as they're sung", settings.lyricsGlow) {
        change { it.copy(lyricsGlow = !it.lyricsGlow) }
    }
    Toggle(R.drawable.ms_visibility, "Blur other lines", "Only the line being sung is sharp", settings.lyricsBlur) {
        change { it.copy(lyricsBlur = !it.lyricsBlur) }
    }
    Toggle(R.drawable.ms_auto_awesome, "Full screen effects", "Posters and scenery in full screen", settings.lyricsEffects) {
        change { it.copy(lyricsEffects = !it.lyricsEffects) }
    }
    Text("These are the same on all your devices.", Modifier.padding(start = 14.dp, top = 6.dp), style = MaterialTheme.typography.bodySmall, color = Soft)
}

@Composable
private fun SyncPage() {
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
private fun Toggle(@DrawableRes icon: Int, title: String, text: String, on: Boolean, first: Boolean = false, flip: () -> Unit) {
    Choice(icon, title, text, onClick = flip, first = first) {
        // The row's what's pressed; this shows which way it is.
        Switch(on, onCheckedChange = null, Modifier.focusProperties { canFocus = false })
    }
}

/** A row of the settings, with [end] showing where it stands. */
@Composable
private fun Choice(
    @DrawableRes icon: Int, title: String, text: String, onClick: () -> Unit, modifier: Modifier = Modifier, first: Boolean = false,
    end: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    if (first) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val grow by animateFloatAsState(if (focused) 1.02f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "choice")
    val fill by animateColorAsState(if (focused) c.secondaryContainer else Color.Transparent, label = "fill")
    val shape = rounded(24.dp)
    Row(
        modifier.fillMaxWidth().scale(grow).focusRequester(focus).background(fill, shape).picked(focused, shape).clip(shape)
            .clickable(source, null, onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(end = 16.dp).size(40.dp).background(c.primaryContainer, MaterialShapes.Cookie9Sided.toShape()), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(20.dp), tint = c.onPrimaryContainer)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(text, style = MaterialTheme.typography.bodySmall, color = Soft, maxLines = 1)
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
                    .picked(focused, shape).clip(shape).clickable(source, null) { held = if (grabbed) -1 else i }.padding(vertical = 10.dp),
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
