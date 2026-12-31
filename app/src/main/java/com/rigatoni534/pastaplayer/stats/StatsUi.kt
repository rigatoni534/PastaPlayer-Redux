@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.stats

import com.rigatoni534.pastaplayer.ui.rounded
import com.rigatoni534.pastaplayer.Device
import com.rigatoni534.pastaplayer.sync.Sync
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ButtonGroupDefaults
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.music.AlbumArt
import com.rigatoni534.pastaplayer.music.ArtistNames
import com.rigatoni534.pastaplayer.music.LibraryState
import com.rigatoni534.pastaplayer.music.Song
import com.rigatoni534.pastaplayer.music.rememberLibrary
import com.rigatoni534.pastaplayer.playback.PlayerController
import com.rigatoni534.pastaplayer.settings.Group
import com.rigatoni534.pastaplayer.settings.GroupPosition
import com.rigatoni534.pastaplayer.settings.SectionHeader
import com.rigatoni534.pastaplayer.settings.SettingSubtitle
import com.rigatoni534.pastaplayer.settings.SettingTitle
import com.rigatoni534.pastaplayer.ui.glass.AlertDialog
import com.rigatoni534.pastaplayer.ui.glass.FilledTonalButton
import com.rigatoni534.pastaplayer.ui.glass.TextButton
import com.rigatoni534.pastaplayer.ui.glass.ToggleButton
import com.rigatoni534.pastaplayer.ui.glass.glassBackground
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

internal fun firstDay(): DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek

/** The listening summary, kept up to date. Null until it's loaded. */
@Composable
fun rememberListeningSummary(): ListeningSummary? {
    val context = LocalContext.current
    val version = ListeningStats.version
    val summary by produceState<ListeningSummary?>(null, version) {
        value = runCatching { ListeningStats.summary(context, firstDay()) }.getOrNull() ?: value
    }
    return summary
}

/** The statistics page: listening time over a day, week, month or year, then the leaderboards. */
internal fun LazyListScope.statsPage() {
    item { ListeningTimeCard() }
    item { SectionHeader("Most played") }
    item {
        Leaderboard("songs you've played the most", R.drawable.ms_play_arrow_fill, { ListeningStats.mostPlayed(it) }) {
            if (it.plays == 1) "1 play" else "${it.plays} plays"
        }
    }
    item { SectionHeader("Most listened to") }
    item { Leaderboard("songs you've spent the most time with", R.drawable.ms_schedule, { ListeningStats.mostListened(it) }) { listeningTime(it.listenedMs) } }
    item { SectionHeader("Most skipped") }
    item {
        Leaderboard("songs you skip before they're half over", R.drawable.ms_skip_next_fill, { ListeningStats.mostSkipped(it) }) {
            if (it.skips == 1) "1 skip" else "${it.skips} skips"
        }
    }
    item { SectionHeader("About these") }
    item { ClearStats() }
}

@Composable
private fun ListeningTimeCard() {
    val context = LocalContext.current
    val version = ListeningStats.version
    var range by rememberSaveable { mutableStateOf(StatsRange.Week) }
    val stats by produceState<Pair<StatsRange, RangeStats>?>(null, range, version) {
        value = runCatching { range to ListeningStats.range(context, range, firstDay()) }.getOrNull()
    }
    // Which bar is picked, to read its exact time.
    var picked by remember(range) { mutableStateOf<Int?>(null) }
    Group(GroupPosition.Single) {
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            StatsRange.entries.forEachIndexed { i, r ->
                ToggleButton(
                    checked = r == range,
                    onCheckedChange = { range = r },
                    modifier = Modifier.weight(1f),
                    shapes = when (i) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        StatsRange.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                ) { Text(r.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible) }
            }
        }
        Spacer(Modifier.height(18.dp))
        val shown = stats?.takeIf { it.first == range }?.second
        val at = picked?.takeIf { shown != null && it in shown.bars.indices }
        Text(
            if (at != null) barName(range, at) else range.title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            shown?.let { listeningTime(if (at != null) it.bars[at] else it.totalMs) } ?: " ",
            style = MaterialTheme.typography.displaySmallEmphasized,
        )
        Spacer(Modifier.height(14.dp))
        BarChart(range, shown?.bars ?: List(range.bars(LocalDate.now())) { 0L }, at) { picked = if (picked == it) null else it }
        if (shown != null && shown.totalMs == 0L) {
            Text(
                "Nothing yet. Play some music and it'll add up here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

/** What a bar stands for, in full. */
internal fun barName(range: StatsRange, i: Int): String {
    val now = LocalDateTime.now()
    val start = range.start(now, firstDay()).toLocalDate()
    return when (range) {
        StatsRange.Day -> "%d:00 – %d:00".format(i, i + 1)
        StatsRange.Week -> start.plusDays(i.toLong()).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        StatsRange.Month -> start.month.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " ${i + 1}"
        StatsRange.Year -> Month.of(i + 1).getDisplayName(TextStyle.FULL, Locale.getDefault())
    }
}

/** The few labels along the bottom: which bars get one, and what it says. */
private fun barLabel(range: StatsRange, i: Int): String? = when (range) {
    StatsRange.Day -> if (i % 6 == 0) "$i:00" else null
    StatsRange.Week -> firstDay().plus(i.toLong()).getDisplayName(TextStyle.SHORT, Locale.getDefault())
    StatsRange.Month -> if (i == 0 || (i + 1) % 7 == 0) "${i + 1}" else null
    StatsRange.Year -> if (i % 2 == 0) Month.of(i + 1).getDisplayName(TextStyle.SHORT, Locale.getDefault()) else null
}

/**
 * Listening time as bars in one colour, growing from the ground when they change. Tap one (or slide
 * across them) to read it; the others fade back.
 */
@Composable
internal fun BarChart(range: StatsRange, bars: List<Long>, picked: Int?, height: Dp = 132.dp, onPick: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val grow = remember(range) { Animatable(0f) }
    LaunchedEffect(range, bars.sum() > 0) { grow.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) }
    val most = bars.max().coerceAtLeast(1L)
    val pick by androidx.compose.runtime.rememberUpdatedState(onPick)
    val current by androidx.compose.runtime.rememberUpdatedState(picked)
    val said = bars.withIndex().filter { it.value > 0 }.joinToString { "${barName(range, it.index)}: ${listeningTime(it.value)}" }
    Column(Modifier.semantics { contentDescription = "Listening time. " + said.ifEmpty { "Nothing yet" } }) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .pointerInput(range) { detectTapGestures { pick((it.x / size.width * bars.size).toInt().coerceIn(bars.indices)) } }
                .pointerInput(range) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val i = (change.position.x / size.width * bars.size).toInt().coerceIn(bars.indices)
                        if (i != current) pick(i)
                    }
                },
        ) {
            val slot = size.width / bars.size
            val gap = maxOf(2.dp.toPx(), slot * 0.28f)
            val w = (slot - gap).coerceAtMost(32.dp.toPx())
            val ground = size.height - 1.dp.toPx()
            drawLine(c.outlineVariant, Offset(0f, ground), Offset(size.width, ground), 1.dp.toPx())
            bars.forEachIndexed { i, v ->
                if (v <= 0) return@forEachIndexed
                // Bars rise one after another, from the left.
                val t = (grow.value * 1.5f - 0.5f * i / bars.size).coerceIn(0f, 1f)
                val h = ((ground * v / most) * t).coerceAtLeast(3.dp.toPx())
                val x = slot * i + (slot - w) / 2
                val r = CornerRadius(minOf(4.dp.rounded().toPx(), w / 2))
                val bar = Path().apply { addRoundRect(RoundRect(Rect(x, ground - h, x + w, ground), topLeft = r, topRight = r)) }
                drawPath(bar, c.primary, alpha = if (picked == null || picked == i) 1f else 0.35f)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            // Each label is centred under its bar, and may be wider than it.
            bars.indices.forEach { i ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    barLabel(range, i)?.let {
                        Text(
                            it, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, maxLines = 1, softWrap = false,
                            overflow = TextOverflow.Visible, modifier = Modifier.overhang(first = i == 0),
                        )
                    }
                }
            }
        }
    }
}

/** Lets a label be wider than its slot, centred on it (or starting at it, for the first one). */
private fun Modifier.overhang(first: Boolean): Modifier = layout { measurable, constraints ->
    val label = measurable.measure(Constraints())
    val slot = constraints.maxWidth
    layout(slot, label.height) { label.place(if (first && label.width > slot) 0 else (slot - label.width) / 2, 0) }
}

internal const val Few = 5

/** One leaderboard: the top five, and the rest when asked. Tap a song to play it. */
@Composable
private fun Leaderboard(what: String, @DrawableRes icon: Int, load: suspend (Context) -> List<SongStat>, number: (SongStat) -> String) {
    val context = LocalContext.current
    val version = ListeningStats.version
    val songs by produceState<List<SongStat>?>(null, version) {
        this.value = runCatching { load(context) }.getOrDefault(emptyList())
    }
    var all by rememberSaveable { mutableStateOf(false) }
    val library = rememberLibrary()
    val here = remember(library) { (library as? LibraryState.Ready)?.songs?.associateBy { it.title to it.artist }.orEmpty() }
    Group(GroupPosition.Single) {
        val list = songs ?: return@Group Spacer(Modifier.height(56.dp))
        if (list.isEmpty()) {
            SettingTitle(icon, "Nothing here yet")
            SettingSubtitle("The $what will show up here.")
            return@Group
        }
        Column(Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
            list.take(if (all) list.size else Few).forEachIndexed { i, s -> RankRow(i, s, number(s), here[s.title to s.artist]) }
            if (list.size > Few) {
                TextButton(onClick = { all = !all }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(if (all) "Show fewer" else "Show all ${list.size}")
                }
            }
        }
    }
}

@Composable
internal fun RankRow(index: Int, s: SongStat, value: String, song: Song?) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(rounded(16.dp))
            .then(if (song != null) Modifier.clickable { PlayerController.play(listOf(song), 0) } else Modifier)
            .padding(top = 6.dp, bottom = 6.dp, end = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // First place gets a sunburst, second and third a cookie, the rest just their number.
        val shape = when (index) {
            0 -> MaterialShapes.Sunny.toShape()
            1, 2 -> MaterialShapes.Cookie9Sided.toShape()
            else -> null
        }
        Box(
            Modifier.size(34.dp).then(
                if (shape != null) Modifier.clip(shape).glassBackground(if (index == 0) c.primary else c.secondaryContainer, shape) else Modifier,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${index + 1}",
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = when (index) { 0 -> c.onPrimary; 1, 2 -> c.onSecondaryContainer; else -> c.onSurfaceVariant },
            )
        }
        Spacer(Modifier.width(10.dp))
        AlbumArt(s.art(rememberLibrary()), Modifier.size(44.dp), rounded(12.dp), iconSize = 20.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(ArtistNames.display(s.artist), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Text(value, style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1)
    }
}

@Composable
private fun ClearStats() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    Group(GroupPosition.Single) {
        SettingTitle(R.drawable.ms_lock, if (Sync.on) "Only on your own devices" else "Only on this ${Device.name}")
        SettingSubtitle(
            "PastaPlayer counts from version 0.7.0 on, and " + (if (Sync.on) "only the devices you paired get any of it" else "nothing leaves your ${Device.name}") + ". A play is 30 seconds or more of a song; " +
                "a skip is moving on before it's half over.",
        )
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End) {
            FilledTonalButton(onClick = { asking = true }) { Text("Clear statistics") }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Clear all statistics?") },
        text = { Text("Your leaderboards and listening time start over from zero. This can't be undone.") },
        confirmButton = {
            TextButton(onClick = {
                asking = false
                scope.launch { ListeningStats.clear(context) }
            }) { Text("Clear") }
        },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Keep them") } },
    )
}
