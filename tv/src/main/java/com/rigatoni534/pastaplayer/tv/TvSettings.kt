@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.tv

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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.ui.frosted

/** The TV's settings: how it looks, one switch to a row. */
@Composable
internal fun TvSettings(settings: AppSettings, change: SettingsChange, shapes: Backdrop?, onBack: () -> Unit) {
    var equalizing by remember { mutableStateOf(false) }
    if (equalizing) return TvEqualizer(settings, change, shapes) { equalizing = false }
    BackHandler(onBack = onBack)
    val peers by Sync.node.peers.collectAsState()
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(600.dp).frosted(shapes, RoundedCornerShape(38.dp), c.surfaceContainer, plain = if (settings.tvFrost) 0.92f else 1f).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Settings", Modifier.padding(start = 12.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineLargeEmphasized, fontWeight = FontWeight.SemiBold)
            Toggle(R.drawable.ms_album, "Buttons on the cover", "Circles on the album art, with what's up next underneath", settings.tvCoverButtons, first = true) {
                change { it.copy(tvCoverButtons = !it.tvCoverButtons) }
            }
            Toggle(R.drawable.ms_water_drop, "Frosted glass", "See-through, blurred cards. Off is solid, and lighter on the TV", settings.tvFrost) {
                change { it.copy(tvFrost = !it.tvFrost) }
            }
            // Only offered in season, as on the phone. The next three are the same on all your devices.
            if (snowSeason()) Toggle(R.drawable.ms_ac_unit, "Snow", "Falls over the screen. Also on your other devices", settings.snowfall) {
                change { it.copy(snowfall = !it.snowfall) }
            }
            Toggle(R.drawable.ms_lyrics, "Lyrics glow", "Words light up as they're sung. Also on your other devices", settings.lyricsGlow) {
                change { it.copy(lyricsGlow = !it.lyricsGlow) }
            }
            Toggle(R.drawable.ms_visibility, "Blur other lines", "Only the line being sung is sharp. Also on your other devices", settings.lyricsBlur) {
                change { it.copy(lyricsBlur = !it.lyricsBlur) }
            }
            Choice(R.drawable.ms_graphic_eq, "Equalizer", if (settings.equalizer) presetName(settings) else "Off", onClick = { equalizing = true }) {
                Icon(painterResource(R.drawable.ms_arrow_forward), null, tint = Soft)
            }
            Toggle(R.drawable.ms_sync, "Sync group", "One Now Playing with your other devices that have this on", Group.on) { Group.turn(!Group.on) }
            if (Group.on) {
                val devices = listOf(Sync.node.id to "this TV") + peers.filter { Sync.around[it.id]?.here == true }.map { it.id to it.name }
                val all = devices.map { it.first }.toSet()
                for ((id, name) in devices) {
                    val picked = Group.outputs?.let { id in it } != false
                    Toggle(R.drawable.ms_speaker, "Play on $name", "Whether the group's music comes out there", picked) {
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
        }
    }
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
    val shape = RoundedCornerShape(24.dp)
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
private fun TvEqualizer(settings: AppSettings, change: SettingsChange, shapes: Backdrop?, onBack: () -> Unit) {
    var held by remember { mutableStateOf(-1) }
    BackHandler { if (held >= 0) held = -1 else onBack() }
    val c = MaterialTheme.colorScheme
    val gains = Equalizer.tidy(settings.eqGains)
    fun step(by: Int) {
        val all = Equalizer.Presets.map { it.gains } + listOfNotNull(settings.eqOwn)
        val at = all.indexOf(gains)
        val next = all[Math.floorMod(if (at < 0) 0 else at + by, all.size)]
        change { it.copy(equalizer = true, eqGains = next) }
    }
    Box(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(760.dp).frosted(shapes, RoundedCornerShape(38.dp), c.surfaceContainer, plain = if (settings.tvFrost) 0.92f else 1f).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Equalizer", Modifier.padding(start = 12.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineLargeEmphasized, fontWeight = FontWeight.SemiBold)
            Toggle(R.drawable.ms_graphic_eq, "Equalizer", "Shapes the sound of what this TV plays", settings.equalizer, first = true) {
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
                    val shape = RoundedCornerShape(20.dp)
                    val db = gains[i]
                    fun move(by: Float) {
                        val next = gains.toMutableList().also { it[i] = (db + by).coerceIn(-Equalizer.Most, Equalizer.Most) }
                        change { it.copy(equalizer = true, eqGains = next, eqOwn = next) }
                    }
                    Column(
                        Modifier.width(62.dp).onPreviewKeyEvent { e ->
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
                        Box(Modifier.padding(vertical = 8.dp).width(10.dp).height(150.dp).background(c.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.TopCenter) {
                            val at = (Equalizer.Most - db) / (2 * Equalizer.Most)
                            Box(Modifier.offset(y = 132.dp * at).size(18.dp).background(c.primary, CircleShape))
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
    }
}
