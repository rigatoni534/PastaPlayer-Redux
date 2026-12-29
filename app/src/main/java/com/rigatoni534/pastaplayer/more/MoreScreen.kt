@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.more

import com.rigatoni534.pastaplayer.ui.LocalWide
import com.rigatoni534.pastaplayer.Device
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.saveable.rememberSaveable
import com.rigatoni534.pastaplayer.extras.snowSeason
import com.rigatoni534.pastaplayer.ui.theme.accentCard
import com.rigatoni534.pastaplayer.ui.theme.onAccentCard
import com.rigatoni534.pastaplayer.settings.AppSettings
import com.rigatoni534.pastaplayer.settings.SettingsChange
import com.rigatoni534.pastaplayer.settings.SettingsPageScaffold
import com.rigatoni534.pastaplayer.settings.snowPage
import com.rigatoni534.pastaplayer.stats.listeningTime
import com.rigatoni534.pastaplayer.stats.rememberListeningSummary
import com.rigatoni534.pastaplayer.stats.statsPage
import com.rigatoni534.pastaplayer.ui.PredictiveBackHost
import com.rigatoni534.pastaplayer.ui.SmartMotion
import com.rigatoni534.pastaplayer.ui.screenSlide
import com.rigatoni534.pastaplayer.update.UpdateCard
import androidx.compose.material3.Surface
import com.rigatoni534.pastaplayer.lyrics.LyricsSync
import com.rigatoni534.pastaplayer.settings.springIn
import com.rigatoni534.pastaplayer.settings.rememberEntrance
import com.rigatoni534.pastaplayer.ui.glass.glassBackground
import com.rigatoni534.pastaplayer.ui.LiquidGlassShapes
import com.rigatoni534.pastaplayer.ui.glassColor
import kotlin.math.roundToInt
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import com.rigatoni534.pastaplayer.ui.pressedCorner
import com.rigatoni534.pastaplayer.ui.pressSquish
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.rigatoni534.pastaplayer.AppChannel
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.MusicLibrary
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.playback.PlaybackService
import com.rigatoni534.pastaplayer.settings.CategoryRow
import com.rigatoni534.pastaplayer.settings.GroupPosition
import com.rigatoni534.pastaplayer.settings.SectionHeader
import com.rigatoni534.pastaplayer.ui.TabPage
import com.rigatoni534.pastaplayer.ui.rememberSpin
import kotlinx.coroutines.delay

private const val Website = "https://rigatoni534.github.io/PastaPlayer-Redux/"
private const val GitHub = "https://github.com/rigatoni534/PastaPlayer-Redux"

/** Asks More to open a page of its own (the statistics, from Home). */
object MoreRequests {
    var stats by mutableStateOf(false)
}

private enum class MorePage(val title: String) { Snow("Snow"), Stats("Statistics") }

/** More: about the app and its updates, then the extras, tools for your music, and your statistics. */
@Composable
fun MoreScreen(settings: AppSettings, onChange: SettingsChange) {
    var pageName by rememberSaveable { mutableStateOf<String?>(null) }
    val page = MorePage.entries.firstOrNull { it.name == pageName }
    val motion = MaterialTheme.motionScheme
    val asked = MoreRequests.stats
    LaunchedEffect(asked) {
        if (asked) {
            pageName = MorePage.Stats.name
            MoreRequests.stats = false
        }
    }
    PredictiveBackHost(
        current = page,
        backTarget = null,
        enabled = page != null,
        onBack = { pageName = null },
        label = "morePage",
        transitionSpec = {
            val forward = targetState != null
            with(SmartMotion) { smartTransform(forward, motion) } ?: screenSlide(forward, motion)
        },
    ) { p ->
        if (p == null) MoreHome(settings) {
            SmartMotion.open()
            pageName = it.name
        } else SettingsPageScaffold(p.title, onBack = { pageName = null }) {
            when (p) {
                MorePage.Snow -> snowPage(settings, onChange)
                MorePage.Stats -> {
                    statsPage()
                    item { SectionHeader("Your library") }
                    item { (rememberLibrary() as? LibraryState.Ready)?.let { LibraryStats(it) } }
                }
            }
        }
    }
}

@Composable
private fun MoreHome(settings: AppSettings, onOpen: (MorePage) -> Unit) {
    val library = rememberLibrary()
    val context = LocalContext.current
    val entrance = rememberEntrance()
    val ready = (library as? LibraryState.Ready)?.takeIf { it.songs.isNotEmpty() }
    val listening = rememberListeningSummary()
    val snow = @Composable {
        CategoryRow(
            position = GroupPosition.Single,
            icon = R.drawable.ms_ac_unit,
            shape = MaterialShapes.Flower,
            title = "Snow",
            summary = when {
                !snowSeason() -> "Comes back on December 1"
                settings.snowfall -> "It's snowing, over the app and the player"
                else -> "Seasonal snowfall over the app"
            },
            index = 1,
        ) { onOpen(MorePage.Snow) }
    }
    val rescan = @Composable {
        CategoryRow(
            position = GroupPosition.Last,
            icon = R.drawable.ms_sync,
            shape = MaterialShapes.Clover4Leaf,
            title = "Look for music",
            summary = "PastaPlayer notices new songs by itself, but you can check now",
            index = 4,
        ) {
            MusicLibrary.refresh(context)
            Toast.makeText(context, "Looking for new music", Toast.LENGTH_SHORT).show()
        }
    }
    val stats = @Composable {
        CategoryRow(
            position = GroupPosition.Single,
            icon = R.drawable.ms_bar_chart,
            shape = MaterialShapes.Cookie12Sided,
            title = "Your listening",
            summary = listening?.takeIf { it.allMs > 0 }?.let { "${listeningTime(it.allMs)} so far. See your top songs and more" }
                ?: "Top songs, listening time and skips",
            index = 5,
        ) { onOpen(MorePage.Stats) }
    }
    val wide = LocalWide.current
    TabPage("More", "Tools and the little extras") {
        if (wide) item(key = "wide") {
            // Two columns: the app and its extras, and the tools.
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) {
                    Box(Modifier.springIn(entrance, 0)) { AboutCard(ready) }
                    Box(Modifier.springIn(entrance, 2)) { SectionHeader("Extras") }
                    Box(Modifier.springIn(entrance, 3)) { snow() }
                }
                Column(Modifier.weight(1f)) {
                    Box(Modifier.springIn(entrance, 1)) { UpdateCard(AppChannel.displayVersion) }
                    Box(Modifier.springIn(entrance, 4)) { SectionHeader("Music management") }
                    if (ready != null) Box(Modifier.springIn(entrance, 5)) { SyncLyricsRow(ready, GroupPosition.First) }
                    Box(Modifier.springIn(entrance, 6)) { rescan() }
                    Box(Modifier.springIn(entrance, 7)) { SectionHeader("Statistics") }
                    Box(Modifier.springIn(entrance, 8)) { stats() }
                }
            }
        } else {
            item(key = "about") { Box(Modifier.springIn(entrance, 0)) { AboutCard(ready) } }
            item(key = "updates") { Box(Modifier.springIn(entrance, 1)) { UpdateCard(AppChannel.displayVersion) } }
            item(key = "extras") { Box(Modifier.springIn(entrance, 2)) { SectionHeader("Extras") } }
            item(key = "snow") { Box(Modifier.springIn(entrance, 3)) {
                snow()
            } }
            item(key = "music") { Box(Modifier.springIn(entrance, 4)) { SectionHeader("Music management") } }
            // PCs have no equalizer of their own to open.
            if (!Device.isPc) item(key = "eq") { Box(Modifier.springIn(entrance, 5)) {
                CategoryRow(
                    position = GroupPosition.First,
                    icon = R.drawable.ms_equalizer,
                    shape = MaterialShapes.Cookie6Sided,
                    title = "Equalizer",
                    summary = "Tune the sound with your phone's equalizer",
                    index = 2,
                ) { openEqualizer(context) }
            } }
            if (ready != null) item(key = "lyricsSync") { Box(Modifier.springIn(entrance, 6)) { SyncLyricsRow(ready, if (Device.isPc) GroupPosition.First else GroupPosition.Middle) } }
            item(key = "rescan") { Box(Modifier.springIn(entrance, 7)) {
                rescan()
            } }
            item(key = "statistics") { Box(Modifier.springIn(entrance, 8)) { SectionHeader("Statistics") } }
            item(key = "stats") { Box(Modifier.springIn(entrance, 9)) {
                stats()
            } }
        }
        item(key = "footer") {
            Text(
                "Best with rigatoni carbonara.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            )
        }
    }
}

/**
 * Songs, albums and artists as three tiles (like Pastaboard's typing stats): the numbers count up
 * and each shape pops in with a little turn. Under them, the total time.
 */
@Composable
private fun LibraryStats(ready: LibraryState.Ready) {
    val hours = ready.songs.sumOf { it.durationMs } / 3_600_000.0
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(ready.songs.size, "songs", MaterialShapes.Cookie9Sided, R.drawable.ms_music_note, 0, Modifier.weight(1f))
            StatTile(ready.albums.size, "albums", MaterialShapes.Sunny, R.drawable.ms_album, 1, Modifier.weight(1f))
            StatTile(ready.artists.size, "artists", MaterialShapes.Clover4Leaf, R.drawable.ms_person, 2, Modifier.weight(1f))
        }
        Text(
            when {
                hours >= 2 -> "About ${hours.toInt()} hours of music"
                hours >= 1 -> "About an hour of music"
                else -> "About ${(hours * 60).toInt().coerceAtLeast(1)} minutes of music"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp),
        )
    }
}

/** A number that counts up from zero when it first shows, then rolls to each new value. */
@Composable
private fun rememberCountUp(target: Int, delayMillis: Long): Int {
    val value = remember { Animatable(0f) }
    LaunchedEffect(target) {
        if (value.value == 0f && delayMillis > 0) delay(delayMillis)
        value.animateTo(target.toFloat(), tween(900, easing = FastOutSlowInEasing))
    }
    return value.value.roundToInt()
}

@Composable
private fun StatTile(count: Int, label: String, shape: RoundedPolygon, @DrawableRes icon: Int, index: Int, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val shown = rememberCountUp(count, 150L + index * 90L)
    // The icon's shape pops in and settles with a little turn.
    val pop = remember { Animatable(0f) }
    val spatial = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        delay(100L + index * 90L)
        pop.animateTo(1f, spatial)
    }
    val tile = RoundedCornerShape(24.dp)
    val iconShape = shape.toShape()
    Surface(
        shape = tile,
        color = glassColor(c.surfaceContainer),
        modifier = modifier.then(with(LiquidGlassShapes) { Modifier.glass(tile) }),
    ) {
        Column(Modifier.padding(vertical = 18.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(44.dp)
                    .graphicsLayer {
                        scaleX = 0.4f + 0.6f * pop.value
                        scaleY = 0.4f + 0.6f * pop.value
                        rotationZ = (1f - pop.value) * -60f
                    }
                    .clip(iconShape)
                    .glassBackground(c.primaryContainer, iconShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(icon), null, tint = c.onPrimaryContainer, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text("$shown", style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 1, textAlign = TextAlign.Center)
            Text(label, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/** The app itself: its icon turning slowly, what version this is, and where to find more. */
@Composable
private fun AboutCard(ready: LibraryState.Ready?) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val spin = rememberSpin(true, periodMillis = 40_000)
    Surface(shape = RoundedCornerShape(32.dp), color = c.accentCard, contentColor = c.onAccentCard, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Column(Modifier.padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(96.dp).clip(MaterialShapes.Cookie12Sided.toShape()).graphicsLayer { rotationZ = spin.value }) {
                    Image(painterResource(R.mipmap.ic_launcher_background), null, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f })
                    Image(painterResource(R.mipmap.ic_launcher_foreground), null, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f })
                }
                Spacer(Modifier.width(20.dp))
                Column {
                    Text("PastaPlayer", style = MaterialTheme.typography.headlineMediumEmphasized)
                    Text((if (AppChannel.experimental) "Experimental " else "Version ") + AppChannel.displayVersion, style = MaterialTheme.typography.titleMedium)
                    Text("A music player that's all about expression", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Fact(if (AppChannel.experimental) "Experimental channel" else "Stable channel")
                Fact(Device.system)
                if (ready != null) Fact(if (ready.songs.size == 1) "1 song" else "${ready.songs.size} songs")
                Fact("Contributor: WeWaffles")
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LinkTile(R.drawable.ms_new_releases, "What's new", MaterialShapes.Sunny, Modifier.weight(1f)) { open(context, "$GitHub/releases") }
                LinkTile(R.drawable.ms_language, "Website", MaterialShapes.Cookie9Sided, Modifier.weight(1f)) { open(context, Website) }
                LinkTile(R.drawable.ms_code, "Source", MaterialShapes.Clover4Leaf, Modifier.weight(1f)) { open(context, GitHub) }
            }
        }
    }
}

@Composable
private fun Fact(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelMedium,
    modifier = Modifier.clip(RoundedCornerShape(50)).background(LocalContentColor.current.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 6.dp),
)

/** A link as an icon in a shape over its name; squishes when pressed. */
@Composable
private fun LinkTile(@DrawableRes icon: Int, label: String, shape: RoundedPolygon, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressSquish(press, 0.92f)
            .clip(RoundedCornerShape(pressedCorner(press, 16.dp, 28.dp)))
            .clickable(interactionSource = press, indication = LocalIndication.current, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(48.dp).clip(shape.toShape()).background(c.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, tint = c.onSecondaryContainer, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

private fun open(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No browser found to open $url", Toast.LENGTH_LONG).show()
    }
}

private fun openEqualizer(context: Context) {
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

/**
 * Fetches synced lyrics for every song that doesn't have them. While it runs the row shows how far
 * it's got, and tapping it stops.
 */
@Composable
private fun SyncLyricsRow(ready: LibraryState.Ready, position: GroupPosition) {
    val context = LocalContext.current
    val p = LyricsSync.progress
    val summary = when {
        p == null -> "Find timed lyrics online for every song that doesn't have them yet"
        p.running -> "Song ${p.done} of ${p.total} · ${p.synced} synced. Tap to stop"
        else -> "${p.synced} of ${p.total} songs have synced lyrics. Tap to check again"
    }
    CategoryRow(
        position = position,
        icon = R.drawable.ms_lyrics,
        shape = MaterialShapes.Sunny,
        title = if (p?.running == true) "Getting synced lyrics…" else "Get synced lyrics",
        summary = summary,
        index = 3,
    ) {
        if (p?.running == true) LyricsSync.stop() else LyricsSync.start(context, ready.songs)
    }
}
