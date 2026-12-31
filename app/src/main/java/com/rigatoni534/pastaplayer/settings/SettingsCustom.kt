@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import com.rigatoni534.pastaplayer.AppChannel
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.extras.PastaSongs
import com.rigatoni534.pastaplayer.extras.SnowBus
import com.rigatoni534.pastaplayer.integrations.CoolIntegrations
import com.rigatoni534.pastaplayer.integrations.PastaboardDetails
import com.rigatoni534.pastaplayer.integrations.PastaboardStatus
import com.rigatoni534.pastaplayer.integrations.Together
import com.rigatoni534.pastaplayer.integrations.TogetherPerks
import com.rigatoni534.pastaplayer.integrations.WidgetPreview
import com.rigatoni534.pastaplayer.lyrics.CarbonaraEar
import com.rigatoni534.pastaplayer.lyrics.LyricsFolder
import com.rigatoni534.pastaplayer.lyrics.LyricsPrefs
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.music.ArtistSeparator
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.playback.PlaybackService
import com.rigatoni534.pastaplayer.stats.HeardLess
import com.rigatoni534.pastaplayer.stats.HearLess
import com.rigatoni534.pastaplayer.ui.MorphShape
import com.rigatoni534.pastaplayer.ui.ThemePresetRow
import com.rigatoni534.pastaplayer.ui.glass.FilterChip
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.Slider
import com.rigatoni534.pastaplayer.ui.glass.Surface
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.rememberBuzzer
import com.rigatoni534.pastaplayer.ui.rememberHaptics
import com.rigatoni534.pastaplayer.ui.Buzz
import com.rigatoni534.pastaplayer.ui.rounded
import com.rigatoni534.pastaplayer.ui.theme.FlexName
import com.rigatoni534.pastaplayer.update.UpdateCard
import kotlinx.coroutines.launch

/** One item of the [Catalog], as the phone and the PC show it. */
@Composable
internal fun SettingRow(
    item: SettingItem,
    position: GroupPosition,
    settings: AppSettings,
    onChange: SettingsChange,
    here: Here,
    open: (String) -> Unit,
) {
    val enabled = item.enabled(settings, here)
    val about = item.about(settings, here)
    // The ones with a look of their own.
    when (item.id) {
        "look.mode" -> return Group(position) {
            SettingTitle(item.icon, item.title)
            Spacer(Modifier.height(12.dp))
            ThemeModeButtons(settings.themeMode) { mode -> onChange { it.copy(themeMode = mode) } }
        }
        "look.themes" -> return Group(position) {
            SettingTitle(item.icon, item.title)
            Spacer(Modifier.height(8.dp))
            ThemePresetRow(settings, onChange)
        }
        "look.seed" -> return Group(position) {
            SettingTitle(item.icon, item.title)
            Spacer(Modifier.height(12.dp))
            ColorSwatches(settings.seedColor) { c -> onChange { it.copy(seedColor = c) } }
            Spacer(Modifier.height(12.dp))
            SettingSubtitle("Or any hue")
            HueSlider(settings.seedColor) { c -> onChange { it.copy(seedColor = c) } }
        }
        "look.font" -> return FontItem(position, item, settings.fontName, FlexName) { name -> onChange { it.copy(fontName = name) } }
        "lyrics.font" -> return FontItem(position, item, settings.lyricsFont, "The app's") { name -> onChange { it.copy(lyricsFont = name) } }
        "look.ultra" -> return UltraCard(settings, onChange, enabled)
        "lyrics.learned" -> return LearnedRow(position)
        "lyrics.folder" -> return LyricsFolderRow(position, settings.lyricsFolder) { f -> onChange { it.copy(lyricsFolder = f) } }
        "library.separators" -> return SeparatorsRow(position, item, about, settings, onChange)
        "library.pasta" -> return PastaSongsRow()
        "library.heardLess" -> return HeardLessItem()
        "snow.clear" -> return ClearSnowRow(position, item, about, enabled)
        "about.updates" -> return UpdateCard(AppChannel.displayVersion)
        "player.buttonsPreview" -> return ButtonsPreview(settings)
        "lyrics.preview" -> return LyricsPreview(settings)
        "library.preview" -> return RowPreview(settings)
    }
    when (val c = item.control) {
        is Control.Toggle -> ToggleRow(position, enabled, item.icon, item.title, about, c.get(settings), c.confirm) { v -> onChange { c.set(it, v) } }
        is Control.Slide -> {
            val buzz = rememberBuzzer()
            val strength = item.id == "notifications.strength"
            val preview: (@Composable (Float) -> Unit)? = when (item.id) {
                "look.roundness" -> { v -> CornersPreview(v) }
                "look.motion" -> { v -> MotionPreview(v) }
                else -> null
            }
            // The strength is felt as it's slid, at the strength under the finger.
            SliderRow(position, enabled, item.icon, item.title, about, c, c.get(settings), if (strength) ({ v -> buzz(Buzz.Tick, v) }) else null, preview) { v ->
                onChange { c.set(it, v) }
                if (strength && v > 0f) buzz(Buzz.Tap, v)
            }
        }
        is Control.Choice -> ChoiceRow(position, enabled, item.icon, item.title, about, c.names(settings), c.picked(settings)) { i -> onChange { c.pick(it, i) } }
        is Control.Many -> ManyRow(position, item.icon, item.title, about, c.names, { c.has(settings, it) }) { i -> onChange { c.flip(it, i) } }
        is Control.Colour -> ColourRow(position, item.icon, item.title, c.swatches, c.get(settings)) { v -> onChange { c.set(it, v) } }
        is Control.Reset -> ResetButton(item.title) { onChange(c.apply) }
        is Control.Link -> LinkRow(position, item.icon, item.title, about) { open(item.id) }
        is Control.Note -> if (item.id == "connections.widgets") Group(position) {
            SettingTitle(item.icon, item.title)
            SettingSubtitle(about)
        } else Text(
            about,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp, top = 14.dp, end = 8.dp),
        )
        is Control.Custom -> Unit
    }
}

/** Any colour for the theme, by its hue. It's taken on when let go, so the app isn't recoloured all the way along. */
@Composable
private fun HueSlider(seed: Int, onPick: (Int) -> Unit) {
    val r = (seed shr 16 and 255) / 255f
    val g = (seed shr 8 and 255) / 255f
    val b = (seed and 255) / 255f
    val top = maxOf(r, g, b)
    val spread = top - minOf(r, g, b)
    val now = when {
        spread == 0f -> 0f
        top == r -> ((g - b) / spread).mod(6f)
        top == g -> (b - r) / spread + 2
        else -> (r - g) / spread + 4
    } * 60
    var hue by remember(seed) { mutableFloatStateOf(now) }
    Row(Modifier.padding(start = 34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(32.dp).background(Color.hsv(hue.coerceIn(0f, 359f), 0.7f, 0.85f), CircleShape))
        Slider(hue, { hue = it }, Modifier.weight(1f), valueRange = 0f..359f, onValueChangeFinished = { onPick(Color.hsv(hue.coerceIn(0f, 359f), 0.7f, 0.85f).toArgb()) })
    }
}

@Composable
private fun FontItem(position: GroupPosition, item: SettingItem, font: String?, usual: String, onPick: (String?) -> Unit) {
    var showFonts by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberHaptics()
    Group(position = position, onClick = {
        haptics.tap()
        showFonts = true
    }) {
        SettingTitle(item.icon, item.title)
        SettingSubtitle(font ?: usual)
    }
    if (showFonts) FontSheet(font, onDismiss = { showFonts = false }) { name ->
        onPick(name)
        showFonts = false
    }
}

/** The featured Ultra Expressive switch: a hero shape that morphs and spins when it's on. */
@Composable
private fun UltraCard(settings: AppSettings, onChange: SettingsChange, enabled: Boolean = true) {
    val on = (settings.ultraExpressive || settings.ultraMax) && enabled
    val max = settings.ultraMax && enabled
    val context = LocalContext.current
    val haptics = rememberHaptics()
    // Five toggles within a few seconds unlocks ULTRAEXPRESSIVE.
    val toggles = remember { ArrayList<Long>() }
    val onToggle: (Boolean) -> Unit = { v ->
        haptics.tap()
        val now = System.currentTimeMillis()
        toggles.removeAll { now - it > 6000 }
        toggles += now
        when {
            !v && max -> onChange { it.copy(ultraExpressive = false, ultraMax = false) }
            toggles.size >= 5 && !max -> {
                toggles.clear()
                onChange { it.copy(ultraExpressive = true, ultraMax = true) }
                Toast.makeText(context, "ULTRAEXPRESSIVE", Toast.LENGTH_LONG).show()
            }
            else -> onChange { it.copy(ultraExpressive = v) }
        }
    }
    val colors = MaterialTheme.colorScheme
    val morph = remember { Morph(MaterialShapes.Cookie9Sided, MaterialShapes.SoftBurst) }
    val transition = rememberInfiniteTransition(label = "ultra")
    val wobble by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "ultraWobble",
    )
    val spin by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "ultraSpin")
    val progress by animateFloatAsState(if (on) wobble else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "ultraProgress")
    Surface(
        onClick = { onToggle(!on) },
        enabled = enabled,
        shape = rounded(28.dp),
        color = if (on) colors.tertiaryContainer else colors.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).alpha(if (enabled) 1f else 0.5f),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(MorphShape(morph, progress, if (on) spin else 0f))
                    .background(if (on) colors.tertiary else colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ms_auto_awesome_fill),
                    null,
                    tint = if (on) colors.onTertiary else colors.onPrimaryContainer,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(if (max) "ULTRAEXPRESSIVE" else "Ultra Expressive", style = MaterialTheme.typography.titleLargeEmphasized)
                Text(
                    if (max) "You asked for this. Everything is far too expressive now. Turn it off to calm down."
                    else "Bouncier motion and bolder colors everywhere",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (on) colors.onTertiaryContainer else colors.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            ExpressiveSwitch(on, onToggle.takeIf { enabled }, enabled)
        }
    }
}

/** How much Carbonara-Sync has learned, and a way to start it over. */
@Composable
private fun LearnedRow(position: GroupPosition) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val songs = CarbonaraEar.learned
    LaunchedEffect(Unit) { CarbonaraEar.remember(context) }
    Group(position = position) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SettingTitle(
                    R.drawable.ms_auto_awesome,
                    when (songs) {
                        null, 0 -> "Nothing learned yet"
                        1 -> "Learned from 1 song"
                        else -> "Learned from $songs songs"
                    },
                )
                SettingSubtitle(
                    "It already knows what words sound like, and every song with synced lyrics teaches it more about the voices you listen to. " +
                        "Songs it heard early on get another listen once it knows more",
                )
            }
            if (songs != null && songs > 0) {
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { scope.launch { CarbonaraEar.forget(context) } }) { Text("Reset") }
            }
        }
    }
}

/**
 * Where the .lrc files are. Android won't let a music app read them by itself, so the user picks the
 * folder once and PastaPlayer keeps access to it.
 */
@Composable
private fun LyricsFolderRow(position: GroupPosition, folder: String?, onPick: (String?) -> Unit) {
    val context = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            LyricsFolder.keep(context, uri)
            onPick(uri.toString())
        }
    }
    Group(position = position, onClick = { pick.launch(folder?.let(Uri::parse) ?: LyricsFolder.musicFolder) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SettingTitle(R.drawable.ms_library_music, "Lyrics folder")
                SettingSubtitle(
                    if (folder == null && Device.isPc) "Lyrics right next to a song are found by themselves. If your .lrc files are somewhere else, choose that folder"
                    else if (folder == null) "Got .lrc files? Android doesn't let music apps see them on their own. Choose the folder " +
                        "they're in (like Music) and PastaPlayer finds the one for each song by its name"
                    else "${LyricsFolder.label(folder)}. Files are matched to songs by name, in any folder inside it",
                )
            }
            if (folder != null) {
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = {
                    runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(folder), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    LyricsFolder.forget()
                    onPick(null)
                }) { Text("Remove") }
            }
        }
    }
}

@Composable
private fun SeparatorsRow(position: GroupPosition, item: SettingItem, about: String, settings: AppSettings, onChange: SettingsChange) {
    Group(position) {
        SettingTitle(item.icon, item.title)
        SettingSubtitle(about)
        FlowRow(Modifier.padding(start = 34.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ArtistSeparator.entries.forEach { sep ->
                val on = sep.id in settings.artistSeparators
                FilterChip(
                    selected = on,
                    onClick = {
                        onChange {
                            val now = it.artistSeparators
                            it.copy(artistSeparators = if (sep.id in now) now.filter { c -> c != sep.id } else now + sep.id)
                        }
                    },
                    label = { Text(sep.label) },
                )
            }
        }
        Text(
            "“${ArtistNames.display("Artist One; Artist Two; Artist Three", settings.artistSeparators)}”",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 34.dp, top = 8.dp),
        )
        if (settings.artistSeparators.any { it != ';' }) {
            SettingSubtitle("Slashes, commas and bars are in some artists' own names too, so a few might get split by mistake.")
        }
    }
}

/** Adds the songs from PastaPlayer's screenshots to the phone's music, or takes them out again. */
@Composable
private fun PastaSongsRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val here = PastaSongs.here
    val progress = PastaSongs.progress
    LaunchedEffect(Unit) { PastaSongs.check(context) }
    // Android may ask before deleting; once that's allowed, look again if everything's gone.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) scope.launch { PastaSongs.remove(context) }
        else scope.launch { PastaSongs.check(context) }
    }
    val on = progress != null || (here ?: 0) > 0
    val some = progress == null && here != null && here in 1 until PastaSongs.count
    fun change(v: Boolean) {
        if (v) PastaSongs.add(context)
        else scope.launch { PastaSongs.remove(context)?.let { ask.launch(IntentSenderRequest.Builder(it).build()) } }
    }
    Group(position = GroupPosition.Single, onClick = if (here != null) ({ change(!on) }) else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SettingTitle(R.drawable.ms_music_note, "The Pasta Collection")
                SettingSubtitle(
                    when {
                        progress != null -> "Getting song ${PastaSongs.current.coerceAtLeast(1)} of ${PastaSongs.count}"
                        PastaSongs.problem != null -> PastaSongs.problem!!
                        some -> "$here of ${PastaSongs.count} songs are on your ${Device.name}"
                        on -> "${PastaSongs.count} songs, in Music/PastaPlayer. Turn off to delete them from your ${Device.name}"
                        else -> "The songs from PastaPlayer's screenshots, made for real: ${PastaSongs.count} originals with covers, " +
                            "seven of them with synced lyrics. Downloads ${PastaSongs.megabytes}\u00A0MB to your Music folder"
                    },
                )
            }
            if (some) {
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { change(true) }) { Text("Get the rest") }
            }
            Spacer(Modifier.width(12.dp))
            ExpressiveSwitch(on, ::change, here != null)
        }
        if (progress != null) {
            LinearWavyProgressIndicator(
                progress = { PastaSongs.progress ?: 1f },
                modifier = Modifier.fillMaxWidth().padding(start = 34.dp, top = 12.dp),
            )
        }
    }
}

/** The songs set to be heard less, each with a way back. */
@Composable
private fun HeardLessItem() {
    val context = LocalContext.current
    val library = rememberLibrary()
    LaunchedEffect(Unit) { HearLess.load(context) }
    if (HearLess.less.isEmpty()) Group(GroupPosition.Single) {
        SettingTitle(R.drawable.ms_volume_down, "Heard less")
        SettingSubtitle("Songs you agree to hear less are listed here, to bring back")
    } else HeardLess(HearLess.less, library as? LibraryState.Ready)
}

@Composable
private fun ClearSnowRow(position: GroupPosition, item: SettingItem, about: String, enabled: Boolean) {
    val context = LocalContext.current
    Group(position = position, onClick = if (enabled) ({ SnowBus.clearAll(context) }) else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).alpha(if (enabled) 1f else 0.5f)) {
                SettingTitle(item.icon, item.title)
                SettingSubtitle(about)
            }
            FilledTonalButton(onClick = { SnowBus.clearAll(context) }, enabled = enabled) { Text("Clear") }
        }
    }
}

/** Better Together (Cool Integrations in the code and the protocol). */
internal fun LazyListScope.togetherItems(settings: AppSettings, onChange: SettingsChange) {
    item { SectionHeader("On your home screen") }
    item {
        WidgetPreview(
            settings.coolNowPlaying,
            LyricsPrefs(online = settings.lyricsOnline, folder = settings.lyricsFolder, listen = settings.lyricsListen),
        )
    }
    item { SectionHeader("What they do together") }
    item {
        val context = LocalContext.current
        ToggleRow(GroupPosition.First, true, R.drawable.ms_interests, "Play together",
            "Widgets get the lyrics, and Pastaboard hears what's playing once you allow PastaPlayer there.",
            settings.coolNowPlaying) { v ->
            onChange { it.copy(coolNowPlaying = v) }
            // On: say hello (so PastaPlayer shows up in Pastaboard). Off: the keyboard forgets the song now.
            if (v) CoolIntegrations.helloLater(context) else CoolIntegrations.clearLater(context)
        }
    }
    item { TogetherPerks(settings.coolNowPlaying) }
    item { SectionHeader("Your keyboard") }
    item { PastaboardStatus(settings.coolNowPlaying) }
    item { PastaboardDetails(settings.coolNowPlaying) }
    item {
        val context = LocalContext.current
        LaunchedEffect(Unit) { Together.load(context) }
        val songs = Together.songs
        // "Cool Integrations" is what Pastaboard itself calls it.
        Text(
            (if (songs > 1) "$songs songs played with your keyboard so far. " else "") +
                "Pastaboard keeps what PastaPlayer sends in memory only, and only uses it on your phone. You can turn PastaPlayer " +
                "off there at any time (in Pastaboard: More → Experimental → Cool Integrations → Apps).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

/** Opens the equalizer that came with the phone. */
internal fun openPhonesEqualizer(context: Context) {
    val intent = PlaybackService.equalizerIntent(context.packageName)
    if (intent == null) {
        Toast.makeText(context, "Play something first, then open the equalizer", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "This phone doesn't have an equalizer", Toast.LENGTH_SHORT).show()
    }
}
