@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.rigatoni534.pastaplayer.tv

import com.rigatoni534.pastaplayer.ui.focusPop
import com.rigatoni534.pastaplayer.ui.bouncy
import com.rigatoni534.pastaplayer.ui.rounded
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.rigatoni534.pastaplayer.R
import com.rigatoni534.pastaplayer.stats.BarChart
import com.rigatoni534.pastaplayer.stats.Few
import com.rigatoni534.pastaplayer.stats.ListeningStats
import com.rigatoni534.pastaplayer.stats.RangeStats
import com.rigatoni534.pastaplayer.stats.RankRow
import com.rigatoni534.pastaplayer.stats.SongStat
import com.rigatoni534.pastaplayer.stats.StatsRange
import com.rigatoni534.pastaplayer.stats.barName
import com.rigatoni534.pastaplayer.stats.firstDay
import com.rigatoni534.pastaplayer.stats.listeningTime
import com.rigatoni534.pastaplayer.ui.frosted
import java.time.LocalDate
import java.time.LocalDateTime

private val TimeWidth = 420.dp
private val Between = 12.dp

/** The phone's statistics page, for a remote: the time on the left, and the leaderboards on the right. */
@Composable
internal fun TvStats(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    // Not blurring what's behind: a TV can't do that and scroll the leaderboards at the same time.
    Row(
        Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp).frosted(null, SideBySide, MaterialTheme.colorScheme.surfaceContainer, plain = 0.92f),
        horizontalArrangement = Arrangement.spacedBy(Between),
    ) {
        ListeningTime(Modifier.width(TimeWidth).fillMaxHeight().padding(24.dp))
        Leaderboards(Modifier.weight(1f).fillMaxHeight().clip(rounded(32.dp)))
    }
}

/** The two halves of the page. */
private object SideBySide : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = with(density) {
        val round = CornerRadius(32.dp.rounded().toPx())
        val left = TimeWidth.toPx()
        Outline.Generic(Path().apply {
            addRoundRect(RoundRect(Rect(0f, 0f, left, size.height), round))
            addRoundRect(RoundRect(Rect(left + Between.toPx(), 0f, size.width, size.height), round))
        })
    }
}

@Composable
private fun ListeningTime(modifier: Modifier) {
    val context = LocalContext.current
    val version = ListeningStats.version
    var range by remember { mutableStateOf(StatsRange.Week) }
    val stats by produceState<Pair<StatsRange, RangeStats>?>(null, range, version) {
        value = runCatching { range to ListeningStats.range(context, range, firstDay()) }.getOrNull()
    }
    val shown = stats?.takeIf { it.first == range }?.second
    val bars = shown?.bars ?: List(range.bars(LocalDate.now())) { 0L }
    var picked by remember(range) { mutableStateOf<Int?>(null) }
    val at = picked?.takeIf { it in bars.indices }
    val buttons = remember { StatsRange.entries.associateWith { FocusRequester() } }
    LaunchedEffect(Unit) { runCatching { buttons.getValue(range).requestFocus() } }
    Column(modifier) {
        Text("Statistics", style = MaterialTheme.typography.headlineMediumEmphasized, fontWeight = FontWeight.SemiBold)
        Row(
            // Coming back up to them doesn't change which one it's on.
            Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 20.dp).focusProperties { onEnter = { buttons.getValue(range).requestFocus() } }.focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (r in StatsRange.entries) RangeButton(r.label, r == range, Modifier.focusRequester(buttons.getValue(r))) { range = r }
        }
        Text(if (at != null) barName(range, at) else range.title, style = MaterialTheme.typography.titleMedium, color = Soft)
        Text(
            shown?.let { listeningTime(if (at != null) it.bars[at] else it.totalMs) } ?: " ",
            style = MaterialTheme.typography.displayMediumEmphasized, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        // Left and right go from bar to bar, and past the last one on to the leaderboards.
        val source = remember { MutableInteractionSource() }
        val focused by source.collectIsFocusedAsState()
        val shape = rounded(20.dp)
        Box(
            Modifier.fillMaxWidth()
                .onFocusChanged {
                    val now = LocalDateTime.now()
                    picked = if (it.isFocused) picked ?: range.barOf(now, range.start(now, firstDay())) else null
                }
                .onKeyEvent { e ->
                    val to = (at ?: return@onKeyEvent false) + when (e.key) {
                        Key.DirectionLeft -> -1
                        Key.DirectionRight -> 1
                        else -> return@onKeyEvent false
                    }
                    if (to > bars.lastIndex) return@onKeyEvent false
                    if (e.type == KeyEventType.KeyDown) picked = to.coerceAtLeast(0)
                    true
                }
                .focusPop(focused, 0.98f).picked(focused, shape).focusable(interactionSource = source).padding(12.dp),
        ) { BarChart(range, bars, at, height = 150.dp) {} }
    }
}

/** Shows its range as soon as the remote's on it, and grows like the player's buttons do. */
@Composable
private fun RowScope.RangeButton(label: String, on: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val spring = bouncy<Float>(0.58f, 480f)
    val wide by animateFloatAsState(if (focused) 1.3f else 1f, spring, label = "share")
    val round by animateFloatAsState(if (on) 22f else 12f, spring, label = "corner")
    val fill by animateColorAsState(if (focused) c.primary else if (on) c.primaryContainer else c.secondaryContainer, label = "fill")
    val ink by animateColorAsState(if (focused) c.onPrimary else if (on) c.onPrimaryContainer else c.onSecondaryContainer, label = "ink")
    val shape = rounded(round.coerceAtLeast(0f).dp)
    Box(
        Modifier.weight(wide.coerceAtLeast(0.1f)).height(44.dp).background(fill, shape).picked(focused, shape).clip(shape)
            .onFocusChanged { if (it.isFocused) onPick() }.then(modifier).clickable(source, null, onClick = onPick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = ink, style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible) }
}

private class Board(val title: String, val load: suspend (Context) -> List<SongStat>, val number: (SongStat) -> String)

private val Boards = listOf(
    Board("Most played", { ListeningStats.mostPlayed(it) }) { if (it.plays == 1) "1 play" else "${it.plays} plays" },
    Board("Most listened to", { ListeningStats.mostListened(it) }) { listeningTime(it.listenedMs) },
    Board("Most skipped", { ListeningStats.mostSkipped(it) }) { if (it.skips == 1) "1 skip" else "${it.skips} skips" },
)

@Composable
private fun Leaderboards(modifier: Modifier) {
    val context = LocalContext.current
    val version = ListeningStats.version
    val lists by produceState<List<List<SongStat>>?>(null, version) {
        value = Boards.map { b -> runCatching { b.load(context) }.getOrDefault(emptyList()) }
    }
    val opened = remember { mutableStateSetOf<Int>() }
    val more = remember { Boards.map { FocusRequester() } }
    var last by remember { mutableStateOf<Int?>(null) }
    // On to the first of the ones that weren't there yet.
    LaunchedEffect(last) { last?.let { runCatching { more[it].requestFocus() } } }
    LazyColumn(modifier, contentPadding = PaddingValues(20.dp)) {
        lists.orEmpty().forEachIndexed { b, list ->
            item(key = "title $b") {
                Text(
                    Boards[b].title, Modifier.padding(start = 8.dp, top = if (b == 0) 4.dp else 22.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.titleLargeEmphasized, fontWeight = FontWeight.SemiBold,
                )
            }
            if (list.isEmpty()) item(key = "none $b") { Text("Nothing here yet", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyLarge, color = Soft) }
            val all = b in opened
            for ((i, s) in list.take(if (all) list.size else Few).withIndex()) item(key = "$b $i") {
                val source = remember { MutableInteractionSource() }
                val focused by source.collectIsFocusedAsState()
                val shape = rounded(18.dp)
                Box(
                    Modifier.fillMaxWidth().then(if (i == Few) Modifier.focusRequester(more[b]) else Modifier)
                        .background(Color.White.copy(alpha = if (focused) 0.1f else 0f), shape).focusPop(focused, 0.97f).picked(focused, shape).focusable(interactionSource = source).padding(horizontal = 8.dp),
                ) { RankRow(i, s, Boards[b].number(s), null) }
            }
            if (list.size > Few && !all) item(key = "more $b") {
                Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                    TvButton(R.drawable.ms_bar_chart, "Show all ${list.size}", height = 40.dp) {
                        opened += b
                        last = b
                    }
                }
            }
        }
    }
}
