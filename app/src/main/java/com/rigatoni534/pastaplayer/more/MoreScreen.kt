@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.rigatoni534.pastaplayer.more

import com.rigatoni534.pastaplayer.ui.isCalm
import com.rigatoni534.pastaplayer.ui.LocalMotion
import com.rigatoni534.pastaplayer.ui.springIn
import com.rigatoni534.pastaplayer.ui.rememberEntrance
import com.rigatoni534.pastaplayer.ui.rounded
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
import com.rigatoni534.pastaplayer.ui.PredictiveBackHost
import com.rigatoni534.pastaplayer.ui.SmartMotion
import com.rigatoni534.pastaplayer.ui.screenSlide
import com.rigatoni534.pastaplayer.update.UpdateCard
import com.rigatoni534.pastaplayer.lyrics.LyricsSync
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
import com.rigatoni534.pastaplayer.settings.CategoryRow
import com.rigatoni534.pastaplayer.settings.GroupPosition
import com.rigatoni534.pastaplayer.settings.SectionHeader
import com.rigatoni534.pastaplayer.ui.TabPage
import com.rigatoni534.pastaplayer.ui.rememberSpin
import kotlinx.coroutines.delay
import androidx.compose.ui.text.style.TextOverflow
import com.rigatoni534.pastaplayer.layout.Block
import com.rigatoni534.pastaplayer.layout.BlockSize
import com.rigatoni534.pastaplayer.layout.BlockSpec
import com.rigatoni534.pastaplayer.layout.EditLayoutButton
import com.rigatoni534.pastaplayer.layout.HalfRow
import com.rigatoni534.pastaplayer.layout.ScreenEditor
import com.rigatoni534.pastaplayer.layout.ScreenId
import com.rigatoni534.pastaplayer.layout.ScreenLayout
import com.rigatoni534.pastaplayer.layout.Sketch
import com.rigatoni534.pastaplayer.layout.layout
import com.rigatoni534.pastaplayer.stats.StatsScreen
import com.rigatoni534.pastaplayer.ui.glass.Surface as GlassSurface
import androidx.compose.material3.Surface
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.rememberHaptics

private const val Website = "https://rigatoni534.github.io/PastaPlayer-Redux/"
private const val GitHub = "https://github.com/rigatoni534/PastaPlayer-Redux"

/** Asks More to open a page of its own (the statistics, from Home). */
object MoreRequests {
    var stats by mutableStateOf(false)
}

private enum class MorePage(val title: String) { Snow("Snow"), Stats("Statistics") }

/** The More tab's blocks. Ones with a section get its name over them, and join into a group with their neighbours. */
internal object MoreLayout {
    val specs = listOf(
        BlockSpec("about", "About PastaPlayer", R.drawable.ms_info, listOf(BlockSize.Small, BlockSize.Normal)),
        BlockSpec("updates", "Updates", R.drawable.ms_download, canHide = false),
        BlockSpec("snow", "Snow", R.drawable.ms_ac_unit, half = true),
        BlockSpec("lyricsSync", "Get synced lyrics", R.drawable.ms_lyrics, half = true),
        BlockSpec("rescan", "Look for music", R.drawable.ms_sync, half = true),
        BlockSpec("stats", "Your listening", R.drawable.ms_bar_chart, half = true),
        BlockSpec("library", "Your library", R.drawable.ms_library_music),
    )

    val default = ScreenLayout(
        listOf(Block("about"), Block("updates"), Block("snow"), Block("lyricsSync"), Block("rescan"), Block("stats"), Block("library", on = false)),
    )

    fun section(kind: String): String? = when (kind) {
        "snow" -> "Extras"
        "lyricsSync", "rescan" -> "Music management"
        "stats" -> "Statistics"
        else -> null
    }

    /** The column a block goes in, in a wide window: the app and its extras on the left, the tools on the right. */
    fun left(kind: String) = kind == "about" || kind == "snow" || kind == "library"

    fun sketch(block: Block): Sketch = when (block.kind) {
        "about" -> if (block.size == BlockSize.Small) Sketch.Card else Sketch.Hero
        "library" -> Sketch.Tiles
        else -> Sketch.Card
    }
}

/** More: about the app and its updates, then the extras, tools for your music, and your statistics. */
@Composable
fun MoreScreen(settings: AppSettings, onChange: SettingsChange) {
    var pageName by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val page = MorePage.entries.firstOrNull { it.name == pageName }
    val motion = MaterialTheme.motionScheme
    val level = LocalMotion.current
    val layout = settings.layout(ScreenId.More, MoreLayout.specs, MoreLayout.default)
    val asked = MoreRequests.stats
    LaunchedEffect(asked) {
        if (asked) {
            editing = false
            pageName = MorePage.Stats.name
            MoreRequests.stats = false
        }
    }
    Box(Modifier.fillMaxSize()) {
        PredictiveBackHost(
            current = page,
            backTarget = null,
            enabled = page != null,
            onBack = { pageName = null },
            modifier = Modifier.fillMaxSize(),
            label = "morePage",
            transitionSpec = {
                val forward = targetState != null
                with(SmartMotion) { smartTransform(forward, motion) } ?: screenSlide(forward, motion, level)
            },
        ) { p ->
            when (p) {
                null -> MoreHome(settings, layout, onEdit = { editing = true }) {
                    SmartMotion.open()
                    pageName = it.name
                }
                MorePage.Snow -> SettingsPageScaffold(MorePage.Snow.title, onBack = { pageName = null }) { snowPage(settings, onChange) }
                MorePage.Stats -> StatsScreen(settings, onChange, onBack = { pageName = null })
            }
        }
        if (editing && page == null) ScreenEditor(ScreenId.More, layout, MoreLayout.specs, onChange, { editing = false }, "Your More page", MoreLayout::sketch)
    }
}

@Composable
private fun MoreHome(settings: AppSettings, layout: ScreenLayout, onEdit: () -> Unit, onOpen: (MorePage) -> Unit) {
    val library = rememberLibrary()
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val entrance = rememberEntrance()
    val ready = (library as? LibraryState.Ready)?.takeIf { it.songs.isNotEmpty() }
    val listening = rememberListeningSummary()
    // Without music there are no lyrics to get.
    val rows = ScreenLayout(layout.blocks.filter { ready != null || it.kind != "lyricsSync" && it.kind != "library" }).rows()

    /** A row, or half as wide, a tile. */
    @Composable
    fun Tool(block: Block, position: GroupPosition, @DrawableRes icon: Int, shape: RoundedPolygon, title: String, summary: String, index: Int, onClick: () -> Unit) {
        val press = { haptics.tap(); onClick() }
        if (block.isHalf) ToolTile(icon, shape, title, summary, press)
        else CategoryRow(position, icon, shape, title, summary, index = index, onClick = press)
    }

    @Composable
    fun Content(block: Block, position: GroupPosition) {
        when (block.kind) {
            "about" -> AboutCard(ready, small = block.size == BlockSize.Small)
            "updates" -> UpdateCard(AppChannel.displayVersion)
            "snow" -> Tool(
                block, position, R.drawable.ms_ac_unit, MaterialShapes.Flower, "Snow",
                when {
                    !snowSeason() -> "Comes back on December 1"
                    settings.snowfall -> "It's snowing, over the app and the player"
                    else -> "Seasonal snowfall over the app"
                },
                1,
            ) { onOpen(MorePage.Snow) }
            "lyricsSync" -> ready?.let { SyncLyrics(it) { title, summary, onClick -> Tool(block, position, R.drawable.ms_lyrics, MaterialShapes.Sunny, title, summary, 3, onClick) } }
            "rescan" -> Tool(
                block, position, R.drawable.ms_sync, MaterialShapes.Clover4Leaf, "Look for music",
                "PastaPlayer notices new songs by itself, but you can check now", 4,
            ) {
                MusicLibrary.refresh(context)
                Toast.makeText(context, "Looking for new music", Toast.LENGTH_SHORT).show()
            }
            "stats" -> Tool(
                block, position, R.drawable.ms_bar_chart, MaterialShapes.Cookie12Sided, "Your listening",
                listening?.takeIf { it.allMs > 0 }?.let { "${listeningTime(it.allMs)} so far. See your top songs and more" } ?: "Top songs, listening time and skips",
                5,
            ) { onOpen(MorePage.Stats) }
            "library" -> ready?.let { LibraryStats(it) }
        }
    }

    /** Some of the rows, with each section's name where it begins. */
    @Composable
    fun Rows(part: List<List<Block>>) {
        part.forEachIndexed { i, row ->
            androidx.compose.runtime.key(row[0].kind) {
                val section = MoreLayout.section(row[0].kind)
                val before = i > 0 && MoreLayout.section(part[i - 1][0].kind) == section && section != null
                val after = i < part.lastIndex && MoreLayout.section(part[i + 1][0].kind) == section && section != null
                val position = when {
                    before && after -> GroupPosition.Middle
                    before -> GroupPosition.Last
                    after -> GroupPosition.First
                    else -> GroupPosition.Single
                }
                Column(Modifier.springIn(entrance, i)) {
                    if (!before) {
                        if (section != null) SectionHeader(section) else if (i > 0) Spacer(Modifier.height(8.dp))
                    }
                    if (row.size == 1) Content(row[0], position)
                    else HalfRow(row) { Content(it, GroupPosition.Single) }
                }
            }
        }
    }

    val wide = LocalWide.current
    TabPage("More", "Tools and the little extras", stagger = false, actions = { if (!Device.isTv) EditLayoutButton({ haptics.tap(); onEdit() }) }) {
        val (left, right) = rows.partition { MoreLayout.left(it[0].kind) }
        if (wide && left.isNotEmpty() && right.isNotEmpty()) item(key = "wide") {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) { Rows(left) }
                Column(Modifier.weight(1f)) { Rows(right) }
            }
        } else item(key = "rows") { Column { Rows(rows) } }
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

/** A tool as a squarish card, for half a row. */
@Composable
private fun ToolTile(@DrawableRes icon: Int, shape: RoundedPolygon, title: String, summary: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    GlassSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp).pressSquish(press, 0.96f),
        shape = rounded(pressedCorner(press, 28.dp, 44.dp)),
        interactionSource = press,
        color = c.surfaceContainer,
    ) {
        Column(Modifier.height(168.dp).padding(16.dp)) {
            val badge = shape.toShape()
            Box(Modifier.size(44.dp).clip(badge).background(c.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), null, Modifier.size(22.dp), tint = c.onPrimaryContainer)
            }
            Spacer(Modifier.weight(1f))
            Text(title, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 2)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Songs, albums and artists as three tiles (like Pastaboard's typing stats): the numbers count up
 * and each shape pops in with a little turn. Under them, the total time.
 */
@Composable
internal fun LibraryStats(ready: LibraryState.Ready) {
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
    val calm = isCalm(LocalMotion.current)
    // Counted up the first time only; coming back, the number is just there.
    var counted by rememberSaveable { mutableStateOf(false) }
    val value = remember { Animatable(if (counted) target.toFloat() else 0f) }
    LaunchedEffect(target) {
        if (target > 0) counted = true
        if (calm) {
            value.snapTo(target.toFloat())
            return@LaunchedEffect
        }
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
    val tile = rounded(24.dp)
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
private fun AboutCard(ready: LibraryState.Ready?, small: Boolean) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val spin = rememberSpin(true, periodMillis = 40_000)
    Surface(shape = rounded(32.dp), color = c.accentCard, contentColor = c.onAccentCard, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        if (small) Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("PastaPlayer", style = MaterialTheme.typography.titleLargeEmphasized)
                Text("Version " + AppChannel.displayVersion + " · by rigatoni534", style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = { openLink(context, "$GitHub/releases") }) { Text("What's new") }
        } else Column(Modifier.padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(96.dp).clip(MaterialShapes.Cookie12Sided.toShape()).graphicsLayer { rotationZ = spin.value }) {
                    Image(painterResource(R.mipmap.ic_launcher_background), null, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f })
                    Image(painterResource(R.mipmap.ic_launcher_foreground), null, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f })
                }
                Spacer(Modifier.width(20.dp))
                Column {
                    Text("PastaPlayer", style = MaterialTheme.typography.headlineMediumEmphasized)
                    Text("Version " + AppChannel.displayVersion, style = MaterialTheme.typography.titleMedium)
                    Text("Made by rigatoni534", style = MaterialTheme.typography.titleSmall)
                    Text("A music player that's all about expression", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Fact(Device.system)
                if (ready != null) Fact(if (ready.songs.size == 1) "1 song" else "${ready.songs.size} songs")
                Fact("Contributor: WeWaffles")
                Fact("Contributor: eggdog")
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LinkTile(R.drawable.ms_new_releases, "What's new", MaterialShapes.Sunny, Modifier.weight(1f)) { openLink(context, "$GitHub/releases") }
                LinkTile(R.drawable.ms_language, "Website", MaterialShapes.Cookie9Sided, Modifier.weight(1f)) { openLink(context, Website) }
                LinkTile(R.drawable.ms_code, "Source", MaterialShapes.Clover4Leaf, Modifier.weight(1f)) { openLink(context, GitHub) }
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
            .clip(rounded(pressedCorner(press, 16.dp, 28.dp)))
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

/** Opens [url] in the browser. */
internal fun openLink(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No browser found to open $url", Toast.LENGTH_LONG).show()
    }
}

/**
 * Fetches synced lyrics for every song that doesn't have them. While it runs, what [show] draws says
 * how far it's got, and tapping it stops.
 */
@Composable
private fun SyncLyrics(ready: LibraryState.Ready, show: @Composable (title: String, summary: String, onClick: () -> Unit) -> Unit) {
    val context = LocalContext.current
    val p = LyricsSync.progress
    val summary = when {
        p == null -> "Find timed lyrics online for every song that doesn't have them yet"
        p.running -> "Song ${p.done} of ${p.total} · ${p.synced} synced. Tap to stop"
        else -> "${p.synced} of ${p.total} songs have synced lyrics. Tap to check again"
    }
    show(if (p?.running == true) "Getting synced lyrics…" else "Get synced lyrics", summary) {
        if (p?.running == true) LyricsSync.stop() else LyricsSync.start(context, ready.songs)
    }
}
